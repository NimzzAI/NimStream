package com.nimzz.nimstream.data.social

import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

class SocialException(val kind: Kind, message: String? = null) : Exception(message) {
    enum class Kind { NOT_CONFIGURED, SIGNED_OUT, NETWORK, INVALID_CREDENTIALS, EMAIL_NOT_CONFIRMED, EMAIL_TAKEN, WEAK_PASSWORD, RATE_LIMIT, FORBIDDEN, SERVER }
}

/** Where the session lives: a private file in filesDir, excluded from backup and deleted by "Hapus semua data". */
class SocialSessionStore(private val file: File) {
    @Synchronized fun load(): SocialSession? = runCatching {
        val j = JSONObject(file.readText())
        SocialSession(j.getString("a"), j.getString("r"), j.getLong("e"), j.getString("u"), j.optString("m"))
    }.getOrNull()

    @Synchronized fun save(s: SocialSession) {
        file.parentFile?.mkdirs()
        file.writeText(JSONObject().put("a", s.accessToken).put("r", s.refreshToken).put("e", s.expiresAtSec).put("u", s.userId).put("m", s.email).toString())
    }

    @Synchronized fun clear() { file.delete() }
}

/** The raw answer of one HTTP call. */
class Raw(val code: Int, val body: String, val contentRange: String?)

/**
 * A small Supabase client over OkHttp: GoTrue for accounts, PostgREST for data. It never logs tokens, and a 401
 * triggers one token refresh and one retry.
 */
class SupabaseClient(
    private val http: OkHttpClient,
    baseUrl: String,
    private val anonKey: String,
    private val store: SocialSessionStore,
) {
    private val base = baseUrl.trim().trimEnd('/')
    private val json = "application/json".toMediaType()
    private val refreshLock = Mutex()

    val configured: Boolean = base.startsWith("https://") && anonKey.isNotBlank()

    init {
        if (configured) SocialMedia.base = base
    }

    private val _session = MutableStateFlow(if (configured) store.load() else null)
    val session: StateFlow<SocialSession?> = _session

    // ---- accounts -------------------------------------------------------------------------------------------

    /** Null when the project asks for email confirmation first, the session when it does not. */
    suspend fun signUp(email: String, password: String, username: String): SocialSession? {
        val body = JSONObject().put("email", email).put("password", password)
            .put("data", JSONObject().put("username", username)).toString()
        val raw = send(Request.Builder().url("$base/auth/v1/signup").anonHeaders().post(body.toRequestBody(json)).build())
        if (raw.code !in 200..299) throw authError(raw)
        val j = JSONObject(raw.body)
        return if (j.has("access_token")) adopt(j) else null
    }

    suspend fun signIn(email: String, password: String): SocialSession {
        val body = JSONObject().put("email", email).put("password", password).toString()
        val raw = send(Request.Builder().url("$base/auth/v1/token?grant_type=password").anonHeaders().post(body.toRequestBody(json)).build())
        if (raw.code !in 200..299) throw authError(raw)
        return adopt(JSONObject(raw.body))
    }

    suspend fun recover(email: String) {
        val body = JSONObject().put("email", email).toString()
        val raw = send(Request.Builder().url("$base/auth/v1/recover").anonHeaders().post(body.toRequestBody(json)).build())
        if (raw.code !in 200..299) throw authError(raw)
    }

    /** Local sign-out always succeeds; the server call that revokes the refresh token is best effort. */
    suspend fun signOut() {
        val current = _session.value
        store.clear()
        _session.value = null
        if (current != null) {
            runCatching {
                send(Request.Builder().url("$base/auth/v1/logout").header("apikey", anonKey)
                    .header("Authorization", "Bearer ${current.accessToken}").post("{}".toRequestBody(json)).build())
            }
        }
    }

    private fun adopt(j: JSONObject): SocialSession {
        val user = j.getJSONObject("user")
        val session = SocialSession(
            accessToken = j.getString("access_token"),
            refreshToken = j.getString("refresh_token"),
            expiresAtSec = System.currentTimeMillis() / 1000 + j.optLong("expires_in", 3600),
            userId = user.getString("id"),
            email = user.optString("email"),
        )
        store.save(session)
        _session.value = session
        return session
    }

    /** Swaps the refresh token for a new session; a refresh token the server rejects ends the session. */
    private suspend fun refresh(stale: SocialSession): SocialSession = refreshLock.withLock {
        // Another caller may have refreshed while this one waited for the lock.
        _session.value?.takeIf { it.accessToken != stale.accessToken }?.let { return it }
        val body = JSONObject().put("refresh_token", stale.refreshToken).toString()
        val raw = send(Request.Builder().url("$base/auth/v1/token?grant_type=refresh_token").anonHeaders().post(body.toRequestBody(json)).build())
        if (raw.code in 400..401 || raw.code == 403) {
            store.clear()
            _session.value = null
            throw SocialException(SocialException.Kind.SIGNED_OUT)
        }
        if (raw.code !in 200..299) throw SocialException(SocialException.Kind.SERVER, "refresh ${raw.code}")
        adopt(JSONObject(raw.body))
    }

    // ---- data -----------------------------------------------------------------------------------------------

    /**
     * One PostgREST call as the signed-in member. [query] values are encoded by OkHttp; [prefer] maps to the
     * Prefer header (`return=representation`, `count=exact`).
     */
    suspend fun rest(
        method: String,
        path: String,
        query: Map<String, String> = emptyMap(),
        body: String? = null,
        prefer: String? = null,
        range: String? = null,
    ): Raw {
        if (!configured) throw SocialException(SocialException.Kind.NOT_CONFIGURED)
        var session = _session.value ?: throw SocialException(SocialException.Kind.SIGNED_OUT)
        if (session.expiresAtSec - 60 < System.currentTimeMillis() / 1000) session = refresh(session)
        var raw = call(session, method, path, query, body, prefer, range)
        if (raw.code == 401) {
            session = refresh(session)
            raw = call(session, method, path, query, body, prefer, range)
        }
        if (raw.code !in 200..299) throw dataError(raw)
        return raw
    }

    /** An RPC callable before sign-in (the registration form's username check). */
    suspend fun anonRpc(function: String, args: JSONObject): Raw {
        if (!configured) throw SocialException(SocialException.Kind.NOT_CONFIGURED)
        val raw = send(Request.Builder().url("$base/rest/v1/rpc/$function").anonHeaders().post(args.toString().toRequestBody(json)).build())
        if (raw.code !in 200..299) throw dataError(raw)
        return raw
    }

    suspend fun rpc(function: String, args: JSONObject = JSONObject()): Raw = rest("POST", "/rest/v1/rpc/$function", body = args.toString())

    /** Uploads (or replaces) one JPEG in a storage bucket as the signed-in member. */
    suspend fun putObject(bucket: String, path: String, jpeg: ByteArray) {
        val raw = authed { s ->
            Request.Builder().url("$base/storage/v1/object/$bucket/$path")
                .header("apikey", anonKey).header("Authorization", "Bearer ${s.accessToken}").header("x-upsert", "true")
                .post(jpeg.toRequestBody("image/jpeg".toMediaType())).build()
        }
        if (raw.code !in 200..299) throw dataError(raw)
    }

    /** Removes one object; one that is already gone counts as removed. */
    suspend fun deleteObject(bucket: String, path: String) {
        val raw = authed { s ->
            Request.Builder().url("$base/storage/v1/object/$bucket/$path")
                .header("apikey", anonKey).header("Authorization", "Bearer ${s.accessToken}").delete().build()
        }
        if (raw.code !in 200..299 && raw.code != 404) throw dataError(raw)
    }

    /** Runs a request as the signed-in member: refreshes an expiring token first and retries once on 401. */
    private suspend fun authed(build: (SocialSession) -> Request): Raw {
        if (!configured) throw SocialException(SocialException.Kind.NOT_CONFIGURED)
        var session = _session.value ?: throw SocialException(SocialException.Kind.SIGNED_OUT)
        if (session.expiresAtSec - 60 < System.currentTimeMillis() / 1000) session = refresh(session)
        var raw = send(build(session))
        if (raw.code == 401) {
            session = refresh(session)
            raw = send(build(session))
        }
        return raw
    }

    private suspend fun call(
        session: SocialSession, method: String, path: String, query: Map<String, String>,
        body: String?, prefer: String?, range: String?,
    ): Raw {
        val url = "$base$path".toHttpUrl().newBuilder().apply { query.forEach { (k, v) -> addQueryParameter(k, v) } }.build()
        val req = Request.Builder().url(url)
            .header("apikey", anonKey)
            .header("Authorization", "Bearer ${session.accessToken}")
            .header("Accept", "application/json")
            .apply {
                if (prefer != null) header("Prefer", prefer)
                if (range != null) { header("Range-Unit", "items"); header("Range", range) }
            }
            .method(method, if (method == "GET" || method == "DELETE") null else (body ?: "").toRequestBody(json))
            .build()
        return send(req)
    }

    private fun Request.Builder.anonHeaders() = header("apikey", anonKey).header("Authorization", "Bearer $anonKey").header("Accept", "application/json")

    private suspend fun send(req: Request): Raw = withContext(Dispatchers.IO) {
        try {
            http.newCall(req).execute().use { r -> Raw(r.code, r.body?.string().orEmpty(), r.header("Content-Range")) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            throw SocialException(SocialException.Kind.NETWORK, e.message)
        }
    }

    // ---- errors ---------------------------------------------------------------------------------------------

    private fun authError(raw: Raw): SocialException {
        val j = runCatching { JSONObject(raw.body) }.getOrNull()
        val code = j?.optString("error_code").orEmpty()
        val msg = listOf("msg", "error_description", "message").map { j?.optString(it).orEmpty() }.firstOrNull { it.isNotBlank() }.orEmpty().lowercase()
        val kind = when {
            code == "invalid_credentials" || "invalid login credentials" in msg -> SocialException.Kind.INVALID_CREDENTIALS
            code == "email_not_confirmed" || "email not confirmed" in msg -> SocialException.Kind.EMAIL_NOT_CONFIRMED
            code == "user_already_exists" || "already registered" in msg -> SocialException.Kind.EMAIL_TAKEN
            code == "weak_password" || "password should be" in msg -> SocialException.Kind.WEAK_PASSWORD
            raw.code == 429 || "rate_limit" in code -> SocialException.Kind.RATE_LIMIT
            else -> SocialException.Kind.SERVER
        }
        return SocialException(kind, msg.ifBlank { "HTTP ${raw.code}" })
    }

    private fun dataError(raw: Raw): SocialException {
        val j = runCatching { JSONObject(raw.body) }.getOrNull()
        val code = j?.optString("code").orEmpty()
        val msg = j?.optString("message").orEmpty()
        val kind = when {
            raw.code == 429 || msg.contains("slow down") || code == "P0001" -> SocialException.Kind.RATE_LIMIT
            raw.code == 403 || code == "42501" || msg.contains("row-level security") || msg.contains("forbidden") -> SocialException.Kind.FORBIDDEN
            raw.code == 401 -> SocialException.Kind.SIGNED_OUT
            else -> SocialException.Kind.SERVER
        }
        return SocialException(kind, msg.ifBlank { "HTTP ${raw.code}" })
    }
}
