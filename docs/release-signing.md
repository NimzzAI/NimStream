# Release signing

Every public NimStream build must be signed with the same permanent key. Android refuses
to update an installed app whose certificate changed, so the CI build fails instead of
falling back to the debug key.

## Create the key once (automatic)

```bash
gh auth login            # once, if the GitHub CLI isn't logged in yet
scripts/setup-signing.sh
```

The script generates a 4096-bit key with a random password, saves a backup in
`~/nimstream-keystore-backup/` (outside the repo) and uploads the three secrets below to
`NimzzAI/NimStream`. It refuses to run if the secrets already exist, because a new key
breaks in-place updates; `FORCE=true` overrides that. `REPO=owner/name` targets a fork.

**Back up the files in `~/nimstream-keystore-backup/`.** GitHub secrets cannot be read back,
so if that backup and the secrets are both lost, installed copies can no longer be updated.

The keystore itself is **not** committed. The secrets stored in GitHub Actions:

| Secret | Purpose |
| --- | --- |
| `KEYSTORE_BASE64` | Base64 of the `.jks` file |
| `KEYSTORE_PASSWORD` | Store and key password |
| `KEY_ALIAS` | `nimstream` |

Manual alternative: `keytool -genkeypair -v -keystore nimstream-release.jks -alias nimstream
-keyalg RSA -keysize 4096 -validity 10000`, then set the secrets by hand
(`base64 -w0 nimstream-release.jks` for `KEYSTORE_BASE64`).

## Automatic releases

Every push to `main` runs `release.yml`, which tags and publishes a GitHub Release.
The version bump comes from the commit messages since the last tag:

| Commit message | Bump |
| --- | --- |
| `feat!: ...` or `BREAKING CHANGE` | major |
| `feat: ...` / `feat(scope): ...` | minor |
| anything else (`fix:`, `chore:`, ...) | patch |

Put `[skip release]` in the commit message to skip a release. Pushes that only touch
`docs/**`, `*.md` or `LICENSE` never trigger one. Manual runs (`workflow_dispatch`, with a
dry-run option) and `v*` tags still work.

## Local release build

```bash
export KEYSTORE_PATH=/secure/path/nimstream-release.jks
export KEYSTORE_PASSWORD='…'
export KEY_ALIAS=nimstream
gradle assembleRelease -PabiSplits=false
```

Without those variables the release task fails with a clear message; debug builds are
unaffected.
