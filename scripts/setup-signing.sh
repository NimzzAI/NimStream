#!/usr/bin/env bash
# One-time release signing setup: generates the permanent keystore with a random password and
# uploads KEYSTORE_BASE64 / KEYSTORE_PASSWORD / KEY_ALIAS to the GitHub Actions secrets.
#
# Needs: keytool (JDK), openssl, and an authenticated GitHub CLI (`gh auth login`) with
# permission to write secrets on the repo.
#
#   scripts/setup-signing.sh                 # repo NimzzAI/NimStream
#   REPO=me/fork scripts/setup-signing.sh    # another repo
#   FORCE=true scripts/setup-signing.sh      # replace existing secrets (breaks in-place updates!)
set -euo pipefail

REPO="${REPO:-NimzzAI/NimStream}"
ALIAS="${KEY_ALIAS:-nimstream}"
BACKUP_DIR="${BACKUP_DIR:-$HOME/nimstream-keystore-backup}"

for bin in keytool openssl gh; do
  command -v "$bin" >/dev/null || { echo "Missing '$bin'. Install it first." >&2; exit 1; }
done

# Regenerating the key changes the APK certificate: installed copies could no longer update.
if gh secret list --repo "$REPO" --json name -q '.[].name' | grep -qx KEYSTORE_BASE64 && [ "${FORCE:-}" != "true" ]; then
  echo "KEYSTORE_BASE64 already exists in $REPO. Not touching it." >&2
  echo "Replacing it breaks in-place updates for every installed copy. Run with FORCE=true if you really mean it." >&2
  exit 1
fi

umask 077
mkdir -p "$BACKUP_DIR"
STAMP="$(date +%Y%m%d-%H%M%S)"
JKS="$BACKUP_DIR/nimstream-release-$STAMP.jks"
PASS="$(openssl rand -hex 16)"

keytool -genkeypair -keystore "$JKS" -storetype PKCS12 -alias "$ALIAS" \
  -keyalg RSA -keysize 4096 -validity 10000 \
  -storepass "$PASS" -keypass "$PASS" \
  -dname "CN=NimStream, O=NimzzAI, C=ID" >/dev/null

# Backup first, upload second: GitHub secrets can't be read back, so this copy is the only one.
printf 'repo=%s\nalias=%s\npassword=%s\n' "$REPO" "$ALIAS" "$PASS" > "${JKS%.jks}.txt"

base64 < "$JKS" | tr -d '\n' | gh secret set KEYSTORE_BASE64 --repo "$REPO"
printf '%s' "$PASS" | gh secret set KEYSTORE_PASSWORD --repo "$REPO"
printf '%s' "$ALIAS" | gh secret set KEY_ALIAS --repo "$REPO"

echo
echo "Done. Secrets set on $REPO."
echo "Backup (keep it safe, outside the repo):"
echo "  $JKS"
echo "  ${JKS%.jks}.txt"
keytool -list -keystore "$JKS" -storepass "$PASS" 2>/dev/null | grep -i fingerprint || true
