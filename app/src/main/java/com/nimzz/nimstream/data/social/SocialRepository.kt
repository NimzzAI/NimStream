package com.nimzz.nimstream.data.social

import com.nimzz.nimstream.util.epochDay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private const val USER_COLS = "id,username,display_name,avatar_seed,role,streak_current,streak_best,last_seen,banned,avatar_v,banner_v"
private const val EMBED_COLS = "id,username,display_name,avatar_seed,role,avatar_v,banner_v"

/** Everything the community screens ask of the server. Functions throw [SocialException]. */
class SocialRepository(private val client: SupabaseClient) {

    val configured: Boolean get() = client.configured
    val session: StateFlow<SocialSession?> = client.session

    private val _me = MutableStateFlow<SocialUser?>(null)
    val me: StateFlow<SocialUser?> = _me

    private fun myId(): String = client.session.value?.userId ?: throw SocialException(SocialException.Kind.SIGNED_OUT)

    // ---- account --------------------------------------------------------------------------------------------

    /** True when the project wants an email confirmation before the first sign-in. */
    suspend fun signUp(email: String, password: String, username: String): Boolean {
        val session = client.signUp(email.trim(), password, username)
        if (session != null) refreshMe()
        return session == null
    }

    suspend fun signIn(email: String, password: String) {
        client.signIn(email.trim(), password)
        refreshMe()
    }

    suspend fun recover(email: String) = client.recover(email.trim())

    suspend fun signOut() {
        client.signOut()
        _me.value = null
    }

    suspend fun usernameAvailable(username: String): Boolean =
        client.anonRpc("username_available", JSONObject().put("p_username", username)).body.trim() == "true"

    suspend fun refreshMe(): SocialUser? {
        val rows = JSONArray(client.rest("GET", "/rest/v1/profiles", mapOf("id" to "eq.${myId()}", "select" to USER_COLS)).body)
        return rows.mapObjects { it.toUser() }.firstOrNull().also { _me.value = it }
    }

    suspend fun updateDisplayName(name: String) {
        client.rest("PATCH", "/rest/v1/profiles", mapOf("id" to "eq.${myId()}"), JSONObject().put("display_name", name.trim().take(40)).toString(), prefer = "return=minimal")
        refreshMe()
    }

    // ---- profile pictures -----------------------------------------------------------------------------------

    /** [jpeg] is already cropped and compressed (see `ImagePrep`); the bucket rejects anything larger than 300 KB. */
    suspend fun setAvatar(jpeg: ByteArray) {
        client.putObject("avatars", "${myId()}/avatar.jpg", jpeg)
        patchMedia("avatar_v", (System.currentTimeMillis() / 1000).toInt())
    }

    suspend fun setBanner(jpeg: ByteArray) {
        client.putObject("banners", "${myId()}/banner.jpg", jpeg)
        patchMedia("banner_v", (System.currentTimeMillis() / 1000).toInt())
    }

    suspend fun clearAvatar() {
        patchMedia("avatar_v", 0)
        client.deleteObject("avatars", "${myId()}/avatar.jpg")
    }

    suspend fun clearBanner() {
        patchMedia("banner_v", 0)
        client.deleteObject("banners", "${myId()}/banner.jpg")
    }

    /** Staff: take down a member's avatar and banner. */
    suspend fun moderateMedia(userId: String) {
        client.rpc("moderate_media", JSONObject().put("p_user", userId))
    }

    private suspend fun patchMedia(column: String, version: Int) {
        client.rest("PATCH", "/rest/v1/profiles", mapOf("id" to "eq.${myId()}"), JSONObject().put(column, version).toString(), prefer = "return=minimal")
        refreshMe()
    }

    // ---- presence and streak --------------------------------------------------------------------------------

    suspend fun heartbeat() { client.rpc("touch_presence") }

    suspend fun reportDays(days: List<Int>) {
        client.rpc("report_days", JSONObject().put("p_days", JSONArray(days.takeLast(120))))
    }

    suspend fun onlineUsers(): List<SocialUser> = JSONArray(client.rpc("online_users").body).mapObjects { it.toUser() }

    suspend fun leaderboard(limit: Int = 50): List<SocialUser> =
        JSONArray(client.rpc("leaderboard", JSONObject().put("p_limit", limit)).body).mapObjects { it.toUser() }

    /**
     * Keeps presence and the reported streak days current while the member is signed in. [foreground] gates the
     * heartbeat so a backgrounded app stops looking online.
     */
    fun startBackground(scope: CoroutineScope, activeDays: Flow<Set<Int>>, foreground: StateFlow<Boolean>) {
        scope.launch {
            client.session.map { it?.userId }.distinctUntilChanged().collectLatest { uid ->
                if (uid == null) {
                    _me.value = null
                    return@collectLatest
                }
                attempt { refreshMe() }
                coroutineScope {
                    launch {
                        while (true) {
                            if (foreground.value) attempt { heartbeat() }
                            delay(60_000)
                        }
                    }
                    launch {
                        // collectLatest + delay is a debounce: a burst of changes reports once.
                        activeDays.map { it.sorted() }.distinctUntilChanged().collectLatest { days ->
                            delay(5_000)
                            val recent = days.filter { it >= epochDay(System.currentTimeMillis()) - 120 }
                            if (recent.isNotEmpty()) attempt { reportDays(recent) }
                            attempt { refreshMe() }
                        }
                    }
                }
            }
        }
    }

    private suspend fun attempt(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Presence is best effort; the next tick tries again.
        }
    }

    // ---- friends --------------------------------------------------------------------------------------------

    /** People the member follows, each with the profile columns the list needs. */
    suspend fun following(): List<SocialUser> {
        val rows = JSONArray(
            client.rest(
                "GET", "/rest/v1/follows",
                mapOf("follower" to "eq.${myId()}", "select" to "profiles!follows_followee_fkey($USER_COLS)", "order" to "created_at.desc"),
            ).body,
        )
        return rows.mapObjects { it.optJSONObject("profiles") }.filterNotNull().map { it.toUser() }
    }

    suspend fun searchUsers(query: String): List<SocialUser> {
        val q = query.filter { it.isLetterOrDigit() || it == '_' }.take(20)
        if (q.length < 2) return emptyList()
        return JSONArray(
            client.rest("GET", "/rest/v1/profiles", mapOf("username" to "ilike.*$q*", "select" to USER_COLS, "limit" to "20")).body,
        ).mapObjects { it.toUser() }.filter { it.id != myId() }
    }

    suspend fun follow(userId: String) {
        client.rest("POST", "/rest/v1/follows", body = JSONObject().put("follower", myId()).put("followee", userId).toString(), prefer = "return=minimal,resolution=ignore-duplicates")
    }

    suspend fun unfollow(userId: String) {
        client.rest("DELETE", "/rest/v1/follows", mapOf("follower" to "eq.${myId()}", "followee" to "eq.$userId"))
    }

    // ---- chat -----------------------------------------------------------------------------------------------

    private fun parseMessages(body: String): List<ChatMessage> = JSONArray(body).mapObjects { o ->
        ChatMessage(
            id = o.optLong("id"),
            body = o.optString("body"),
            createdAtMs = parseIso(o.optString("created_at")),
            sender = o.optJSONObject("profiles")?.toUser() ?: SocialUser("", "?", "?", 0, Role.USER),
            receiverId = o.optString("receiver").takeIf { it.isNotBlank() && it != "null" },
        )
    }

    private val messageSelect = "id,body,created_at,receiver,profiles!messages_sender_fkey($EMBED_COLS)"

    /** The public lobby, oldest first. Pass the newest id already shown as [afterId] to fetch only what is new. */
    suspend fun lobby(afterId: Long = 0): List<ChatMessage> {
        val q = mutableMapOf("receiver" to "is.null", "select" to messageSelect)
        return if (afterId > 0) {
            q["id"] = "gt.$afterId"; q["order"] = "id.asc"; q["limit"] = "100"
            parseMessages(client.rest("GET", "/rest/v1/messages", q).body)
        } else {
            q["order"] = "id.desc"; q["limit"] = "60"
            parseMessages(client.rest("GET", "/rest/v1/messages", q).body).reversed()
        }
    }

    suspend fun direct(otherId: String, afterId: Long = 0): List<ChatMessage> {
        val me = myId()
        val pair = "(and(sender.eq.$me,receiver.eq.$otherId),and(sender.eq.$otherId,receiver.eq.$me))"
        val q = mutableMapOf("or" to pair, "select" to messageSelect)
        return if (afterId > 0) {
            q["id"] = "gt.$afterId"; q["order"] = "id.asc"; q["limit"] = "100"
            parseMessages(client.rest("GET", "/rest/v1/messages", q).body)
        } else {
            q["order"] = "id.desc"; q["limit"] = "60"
            parseMessages(client.rest("GET", "/rest/v1/messages", q).body).reversed()
        }
    }

    /** [toUserId] null posts to the lobby. */
    suspend fun sendMessage(body: String, toUserId: String? = null) {
        val j = JSONObject().put("sender", myId()).put("body", body.trim().take(500))
        if (toUserId != null) j.put("receiver", toUserId)
        client.rest("POST", "/rest/v1/messages", body = j.toString(), prefer = "return=minimal")
    }

    suspend fun deleteMessage(id: Long) { client.rest("DELETE", "/rest/v1/messages", mapOf("id" to "eq.$id")) }

    // ---- comments and likes ---------------------------------------------------------------------------------

    private val commentSelect = "id,target,parent_id,body,like_count,created_at,profiles!comments_user_id_fkey($EMBED_COLS)"

    private fun parseComments(body: String, liked: Set<Long>): List<Comment> = JSONArray(body).mapObjects { o ->
        val id = o.optLong("id")
        Comment(
            id = id,
            target = o.optString("target"),
            parentId = if (o.isNull("parent_id")) null else o.optLong("parent_id"),
            body = o.optString("body"),
            likeCount = o.optInt("like_count"),
            createdAtMs = parseIso(o.optString("created_at")),
            author = o.optJSONObject("profiles")?.toUser() ?: SocialUser("", "?", "?", 0, Role.USER),
            likedByMe = id in liked,
        )
    }

    /** Newest first, replies included; [CommentThreads] groups them for display. */
    suspend fun comments(target: String): List<Comment> {
        val raw = client.rest("GET", "/rest/v1/comments", mapOf("target" to "eq.$target", "select" to commentSelect, "order" to "id.desc", "limit" to "150")).body
        val ids = JSONArray(raw).mapObjects { it.optLong("id") }
        val liked: Set<Long> = if (ids.isEmpty()) emptySet() else JSONArray(
            client.rest("GET", "/rest/v1/comment_likes", mapOf("user_id" to "eq.${myId()}", "comment_id" to "in.(${ids.joinToString(",")})", "select" to "comment_id")).body,
        ).mapObjects { it.optLong("comment_id") }.toSet()
        return parseComments(raw, liked)
    }

    suspend fun postComment(target: String, body: String, parentId: Long? = null): Comment {
        val j = JSONObject().put("target", target).put("user_id", myId()).put("body", body.trim().take(1000))
        if (parentId != null) j.put("parent_id", parentId)
        val raw = client.rest("POST", "/rest/v1/comments", mapOf("select" to commentSelect), j.toString(), prefer = "return=representation").body
        return parseComments(raw, emptySet()).first()
    }

    suspend fun deleteComment(id: Long) { client.rest("DELETE", "/rest/v1/comments", mapOf("id" to "eq.$id")) }

    suspend fun setCommentLiked(id: Long, liked: Boolean) {
        if (liked) {
            client.rest("POST", "/rest/v1/comment_likes", body = JSONObject().put("comment_id", id).put("user_id", myId()).toString(), prefer = "return=minimal,resolution=ignore-duplicates")
        } else {
            client.rest("DELETE", "/rest/v1/comment_likes", mapOf("comment_id" to "eq.$id", "user_id" to "eq.${myId()}"))
        }
    }

    suspend fun targetLikes(target: String): TargetLikes {
        val head = client.rest("GET", "/rest/v1/target_likes", mapOf("target" to "eq.$target", "select" to "target"), prefer = "count=exact", range = "0-0")
        val count = head.contentRange?.substringAfter('/')?.toIntOrNull() ?: 0
        val mine = JSONArray(client.rest("GET", "/rest/v1/target_likes", mapOf("target" to "eq.$target", "user_id" to "eq.${myId()}", "select" to "target")).body).length() > 0
        return TargetLikes(count, mine)
    }

    suspend fun setTargetLiked(target: String, liked: Boolean) {
        if (liked) {
            client.rest("POST", "/rest/v1/target_likes", body = JSONObject().put("target", target).put("user_id", myId()).toString(), prefer = "return=minimal,resolution=ignore-duplicates")
        } else {
            client.rest("DELETE", "/rest/v1/target_likes", mapOf("target" to "eq.$target", "user_id" to "eq.${myId()}"))
        }
    }

    // ---- moderation -----------------------------------------------------------------------------------------

    suspend fun report(kind: String, ref: String, reason: String = "") {
        client.rest("POST", "/rest/v1/reports", body = JSONObject().put("reporter", myId()).put("kind", kind).put("ref", ref.take(200)).put("reason", reason.take(300)).toString(), prefer = "return=minimal")
    }

    suspend fun setBanned(userId: String, banned: Boolean) {
        client.rpc("set_banned", JSONObject().put("p_user", userId).put("p_banned", banned))
    }
}

/** A top-level comment with its replies (oldest reply first), for display. */
data class CommentThread(val root: Comment, val replies: List<Comment>)

/** Groups a newest-first list into threads; a reply whose parent is missing (deleted, or beyond the page) is shown as a root. */
fun groupThreads(comments: List<Comment>): List<CommentThread> {
    val ids = comments.mapTo(HashSet()) { it.id }
    val repliesByParent = comments.filter { it.parentId != null && it.parentId in ids }.groupBy { it.parentId }
    return comments.filter { it.parentId == null || it.parentId !in ids }
        .map { root -> CommentThread(root, repliesByParent[root.id].orEmpty().sortedBy { it.id }) }
}
