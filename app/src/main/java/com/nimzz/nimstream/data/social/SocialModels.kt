package com.nimzz.nimstream.data.social

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import org.json.JSONArray
import org.json.JSONObject

enum class Role {
    USER, MODERATOR, OWNER;

    val isStaff: Boolean get() = this != USER

    companion object {
        fun parse(value: String?): Role = when (value) {
            "owner" -> OWNER
            "moderator" -> MODERATOR
            else -> USER
        }
    }
}

data class SocialUser(
    val id: String,
    val username: String,
    val displayName: String,
    val avatarSeed: Int,
    val role: Role,
    val streakCurrent: Int = 0,
    val streakBest: Int = 0,
    val lastSeenMs: Long = 0L,
    val banned: Boolean = false,
    /** Picture versions (unix seconds of the upload); 0 means the member has none. */
    val avatarV: Int = 0,
    val bannerV: Int = 0,
) {
    val name: String get() = displayName.ifBlank { username }
    val avatarUrl: String? get() = SocialMedia.url("avatars", id, "avatar.jpg", avatarV)
    val bannerUrl: String? get() = SocialMedia.url("banners", id, "banner.jpg", bannerV)
}

/**
 * Where profile pictures live. Profiles store only a version number, so the URL is always built from the
 * configured server and the member's own id; a profile can never point at an arbitrary host.
 */
object SocialMedia {
    @Volatile var base: String = ""

    fun url(bucket: String, userId: String, file: String, version: Int): String? =
        if (version <= 0 || base.isEmpty() || userId.isEmpty()) null else "$base/storage/v1/object/public/$bucket/$userId/$file?v=$version"
}

data class Comment(
    val id: Long,
    val target: String,
    val parentId: Long?,
    val body: String,
    val likeCount: Int,
    val createdAtMs: Long,
    val author: SocialUser,
    val likedByMe: Boolean = false,
)

data class ChatMessage(
    val id: Long,
    val body: String,
    val createdAtMs: Long,
    val sender: SocialUser,
    val receiverId: String?,
)

/** Likes on a title, episode or chapter itself. */
data class TargetLikes(val count: Int, val likedByMe: Boolean)

data class SocialSession(
    val accessToken: String,
    val refreshToken: String,
    /** Epoch seconds at which [accessToken] stops being valid. */
    val expiresAtSec: Long,
    val userId: String,
    val email: String,
)

/** Content keys comments and likes hang on. Ids come from the sources, so the key is clamped to the column limit. */
object ContentKey {
    fun anime(animeId: String) = clamp("anime:$animeId")
    fun episode(animeId: String, episodeId: String) = clamp("anime:$animeId:$episodeId")
    fun manga(mangaId: String) = clamp("manga:$mangaId")
    fun chapter(mangaId: String, chapterId: String) = clamp("manga:$mangaId:$chapterId")
    fun novel(slug: String) = clamp("novel:$slug")
    private fun clamp(key: String) = key.take(200)
}

/** PostgREST returns UTC timestamps such as `2026-12-10T05:20:00.123456+00:00`; only the second-level part is kept. */
fun parseIso(value: String?): Long {
    if (value.isNullOrBlank() || value.length < 19) return 0L
    return runCatching {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            .parse(value.take(19))?.time ?: 0L
    }.getOrDefault(0L)
}

/** A member counts as online when the server saw it in the last three minutes. */
const val ONLINE_WINDOW_MS = 3 * 60_000L

internal fun JSONObject.toUser(): SocialUser = SocialUser(
    id = optString("id"),
    username = optString("username"),
    displayName = optString("display_name"),
    avatarSeed = optInt("avatar_seed"),
    role = Role.parse(optString("role")),
    streakCurrent = optInt("streak_current"),
    streakBest = optInt("streak_best"),
    lastSeenMs = parseIso(optString("last_seen")),
    banned = optBoolean("banned"),
    avatarV = optInt("avatar_v"),
    bannerV = optInt("banner_v"),
)

internal inline fun <T> JSONArray.mapObjects(transform: (JSONObject) -> T): List<T> =
    (0 until length()).mapNotNull { optJSONObject(it) }.map(transform)

/** A client-side check that mirrors the table constraint, so the form can say what is wrong before a round trip. */
fun isValidUsername(value: String): Boolean = Regex("^[A-Za-z0-9_]{3,20}$").matches(value)

fun isPlausibleEmail(value: String): Boolean = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(value.trim())
