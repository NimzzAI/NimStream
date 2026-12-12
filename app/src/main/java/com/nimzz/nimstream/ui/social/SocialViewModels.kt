package com.nimzz.nimstream.ui.social

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimzz.nimstream.data.social.ChatMessage
import com.nimzz.nimstream.data.social.Comment
import com.nimzz.nimstream.data.social.CropTarget
import com.nimzz.nimstream.data.social.ImagePrep
import com.nimzz.nimstream.data.social.SocialException
import com.nimzz.nimstream.data.social.SocialRepository
import com.nimzz.nimstream.data.social.SocialUser
import com.nimzz.nimstream.data.social.TargetLikes
import com.nimzz.nimstream.util.runSuspendCatching
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal fun Throwable.socialKind(): SocialException.Kind = when (this) {
    is SocialException -> kind
    is IOException -> SocialException.Kind.NETWORK
    else -> SocialException.Kind.SERVER
}

// ---- auth ---------------------------------------------------------------------------------------------------

enum class AuthMode { LOGIN, REGISTER, FORGOT }
enum class NameCheck { IDLE, CHECKING, FREE, TAKEN, INVALID }
enum class AuthNotice { CONFIRM_EMAIL, RESET_SENT }

data class AuthUi(
    val mode: AuthMode = AuthMode.LOGIN,
    val busy: Boolean = false,
    val error: SocialException.Kind? = null,
    val notice: AuthNotice? = null,
    val nameCheck: NameCheck = NameCheck.IDLE,
)

class AuthViewModel(private val repo: SocialRepository) : ViewModel() {
    private val _ui = MutableStateFlow(AuthUi())
    val ui: StateFlow<AuthUi> = _ui.asStateFlow()

    fun setMode(mode: AuthMode) = _ui.update { AuthUi(mode = mode) }

    fun clearError() = _ui.update { it.copy(error = null) }

    /** Called after the user paused typing; a newer call cancels this one through the caller's LaunchedEffect. */
    suspend fun checkName(name: String) {
        if (name.isEmpty()) { _ui.update { it.copy(nameCheck = NameCheck.IDLE) }; return }
        if (!com.nimzz.nimstream.data.social.isValidUsername(name)) { _ui.update { it.copy(nameCheck = NameCheck.INVALID) }; return }
        _ui.update { it.copy(nameCheck = NameCheck.CHECKING) }
        val free = runSuspendCatching { repo.usernameAvailable(name) }.getOrNull()
        _ui.update { it.copy(nameCheck = when (free) { true -> NameCheck.FREE; false -> NameCheck.TAKEN; null -> NameCheck.IDLE }) }
    }

    fun signIn(email: String, password: String) = submit {
        repo.signIn(email, password)
        null
    }

    fun signUp(email: String, password: String, username: String) = submit {
        if (repo.signUp(email, password, username)) AuthNotice.CONFIRM_EMAIL else null
    }

    fun recover(email: String) = submit {
        repo.recover(email)
        AuthNotice.RESET_SENT
    }

    private fun submit(block: suspend () -> AuthNotice?) {
        if (_ui.value.busy) return
        viewModelScope.launch {
            _ui.update { it.copy(busy = true, error = null, notice = null) }
            val result = runSuspendCatching { block() }
            _ui.update { state ->
                val notice = result.getOrNull()
                state.copy(
                    busy = false,
                    error = result.exceptionOrNull()?.socialKind(),
                    notice = notice,
                    // After "check your email" the next step is signing in.
                    mode = if (notice == AuthNotice.CONFIRM_EMAIL || notice == AuthNotice.RESET_SENT) AuthMode.LOGIN else state.mode,
                )
            }
        }
    }
}

// ---- community hub ------------------------------------------------------------------------------------------

data class Board(
    val users: List<SocialUser> = emptyList(),
    val loaded: Boolean = false,
    val error: SocialException.Kind? = null,
)

class CommunityViewModel(private val repo: SocialRepository) : ViewModel() {
    val configured: Boolean get() = repo.configured
    val session: StateFlow<com.nimzz.nimstream.data.social.SocialSession?> = repo.session
    val me: StateFlow<SocialUser?> = repo.me

    private val _online = MutableStateFlow(Board())
    val online: StateFlow<Board> = _online.asStateFlow()
    private val _leaders = MutableStateFlow(Board())
    val leaders: StateFlow<Board> = _leaders.asStateFlow()
    private val _friends = MutableStateFlow(Board())
    val friends: StateFlow<Board> = _friends.asStateFlow()
    private val _results = MutableStateFlow<List<SocialUser>>(emptyList())
    val results: StateFlow<List<SocialUser>> = _results.asStateFlow()

    val followingIds: StateFlow<Set<String>> = _friends
        .map { board -> board.users.map { it.id }.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private var searchJob: Job? = null

    fun refreshOnline() = load(_online) { repo.onlineUsers() }
    fun refreshLeaders() = load(_leaders) { repo.leaderboard() }
    fun refreshFriends() = load(_friends) { repo.following() }

    private fun load(target: MutableStateFlow<Board>, fetch: suspend () -> List<SocialUser>) {
        viewModelScope.launch {
            val result = runSuspendCatching { fetch() }
            target.update { old ->
                result.fold(
                    onSuccess = { Board(it, loaded = true) },
                    onFailure = { old.copy(loaded = true, error = it.socialKind()) },
                )
            }
        }
    }

    fun search(query: String) {
        searchJob?.cancel()
        if (query.trim().length < 2) { _results.value = emptyList(); return }
        searchJob = viewModelScope.launch {
            delay(350)
            _results.value = runSuspendCatching { repo.searchUsers(query) }.getOrDefault(emptyList())
        }
    }

    fun toggleFollow(user: SocialUser) {
        viewModelScope.launch {
            val following = user.id in followingIds.value
            runSuspendCatching { if (following) repo.unfollow(user.id) else repo.follow(user.id) }
            refreshFriends()
        }
    }

    fun signOut() {
        viewModelScope.launch { runSuspendCatching { repo.signOut() } }
    }

    /** Staff: remove a member's avatar and banner. */
    fun moderateMedia(user: SocialUser) {
        viewModelScope.launch {
            runSuspendCatching { repo.moderateMedia(user.id) }
            refreshOnline(); refreshLeaders(); refreshFriends()
        }
    }
}

// ---- own profile editing ------------------------------------------------------------------------------------

data class ProfileEditUi(
    val busy: Boolean = false,
    val error: SocialException.Kind? = null,
    /** The picked file could not be read or decoded as an image. */
    val imageFailed: Boolean = false,
)

/** A decoded photo waiting to be framed. The bitmap is left to the garbage collector: the crop dialog may still draw it for a frame after it closes. */
class CropRequest(val target: CropTarget, val bitmap: android.graphics.Bitmap)

class ProfileEditViewModel(private val repo: SocialRepository) : ViewModel() {
    val me: StateFlow<SocialUser?> = repo.me
    private val _ui = MutableStateFlow(ProfileEditUi())
    val ui: StateFlow<ProfileEditUi> = _ui.asStateFlow()

    /** The photo being framed by hand; null when the crop screen is closed. */
    private val _crop = MutableStateFlow<CropRequest?>(null)
    val crop: StateFlow<CropRequest?> = _crop.asStateFlow()

    /** Decodes the picked photo and opens the crop screen for it. */
    fun startCrop(target: CropTarget, resolver: android.content.ContentResolver, uri: android.net.Uri) {
        if (_ui.value.busy) return
        viewModelScope.launch {
            _ui.update { ProfileEditUi(busy = true) }
            val bitmap = runSuspendCatching { ImagePrep.load(resolver, uri) }.getOrElse {
                _ui.update { ProfileEditUi(imageFailed = true) }
                return@launch
            }
            _ui.update { ProfileEditUi() }
            _crop.value = CropRequest(target, bitmap)
        }
    }

    fun cancelCrop() { _crop.value = null }

    /** [rect] is left, top, width, height in pixels of the bitmap that was shown (see [CropMath.rect]). */
    fun confirmCrop(rect: FloatArray) {
        val request = _crop.value ?: return
        _crop.value = null
        pick({ ImagePrep.render(request.bitmap, rect[0], rect[1], rect[2], rect[3], request.target) }) {
            if (request.target == CropTarget.AVATAR) repo.setAvatar(it) else repo.setBanner(it)
        }
    }

    fun removeAvatar() = launchBusy({ repo.clearAvatar() })
    fun removeBanner() = launchBusy({ repo.clearBanner() })

    fun saveName(name: String, onDone: () -> Unit) = launchBusy({ repo.updateDisplayName(name) }, onDone)

    fun clearMessages() = _ui.update { it.copy(error = null, imageFailed = false) }

    private fun pick(prepare: suspend () -> ByteArray, upload: suspend (ByteArray) -> Unit) {
        if (_ui.value.busy) return
        viewModelScope.launch {
            _ui.update { ProfileEditUi(busy = true) }
            val bytes = runSuspendCatching { prepare() }.getOrElse {
                _ui.update { ProfileEditUi(imageFailed = true) }
                return@launch
            }
            val result = runSuspendCatching { upload(bytes) }
            _ui.update { ProfileEditUi(error = result.exceptionOrNull()?.socialKind()) }
        }
    }

    private fun launchBusy(block: suspend () -> Unit, onDone: () -> Unit = {}) {
        if (_ui.value.busy) return
        viewModelScope.launch {
            _ui.update { ProfileEditUi(busy = true) }
            val result = runSuspendCatching { block() }
            _ui.update { ProfileEditUi(error = result.exceptionOrNull()?.socialKind()) }
            if (result.isSuccess) onDone()
        }
    }
}

// ---- chat ---------------------------------------------------------------------------------------------------

data class ChatUi(
    val messages: List<ChatMessage> = emptyList(),
    val loaded: Boolean = false,
    val error: SocialException.Kind? = null,
    val sending: Boolean = false,
    val sendError: SocialException.Kind? = null,
)

/** One conversation: the public lobby when [otherId] is null, otherwise a direct chat. */
class ChatViewModel(private val repo: SocialRepository, private val otherId: String?) : ViewModel() {
    private val _ui = MutableStateFlow(ChatUi())
    val ui: StateFlow<ChatUi> = _ui.asStateFlow()

    /** Polls until the caller's scope is cancelled (the screen is no longer started). */
    suspend fun pollForever() {
        while (true) {
            poll()
            delay(3_000)
        }
    }

    private suspend fun poll() {
        val after = _ui.value.messages.lastOrNull()?.id ?: 0L
        val result = runSuspendCatching { if (otherId == null) repo.lobby(after) else repo.direct(otherId, after) }
        _ui.update { state ->
            result.fold(
                onSuccess = { fresh -> state.copy(messages = (state.messages + fresh).distinctBy { it.id }.takeLast(300), loaded = true, error = null) },
                onFailure = { state.copy(loaded = true, error = it.socialKind()) },
            )
        }
    }

    fun send(text: String, onSent: () -> Unit) {
        val body = text.trim()
        if (body.isEmpty() || _ui.value.sending) return
        viewModelScope.launch {
            _ui.update { it.copy(sending = true, sendError = null) }
            val result = runSuspendCatching { repo.sendMessage(body, otherId) }
            _ui.update { it.copy(sending = false, sendError = result.exceptionOrNull()?.socialKind()) }
            if (result.isSuccess) { onSent(); poll() }
        }
    }

    fun delete(message: ChatMessage) {
        viewModelScope.launch {
            if (runSuspendCatching { repo.deleteMessage(message.id) }.isSuccess) {
                _ui.update { s -> s.copy(messages = s.messages.filterNot { it.id == message.id }) }
            }
        }
    }

    fun clearSendError() = _ui.update { it.copy(sendError = null) }
}

// ---- comments -----------------------------------------------------------------------------------------------

data class CommentsUi(
    val comments: List<Comment> = emptyList(),
    val loaded: Boolean = false,
    val error: SocialException.Kind? = null,
    val likes: TargetLikes = TargetLikes(0, false),
    val posting: Boolean = false,
    val postError: SocialException.Kind? = null,
    val replyTo: Comment? = null,
    /** Set after a report went through, so the sheet can say thanks once. */
    val reported: Boolean = false,
)

class CommentsViewModel(private val repo: SocialRepository, private val target: String) : ViewModel() {
    val signedIn: StateFlow<Boolean> = repo.session.map { it != null }.stateIn(viewModelScope, SharingStarted.Eagerly, repo.session.value != null)
    val me: StateFlow<SocialUser?> = repo.me
    private val _ui = MutableStateFlow(CommentsUi())
    val ui: StateFlow<CommentsUi> = _ui.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            val list = runSuspendCatching { repo.comments(target) }
            val likes = runSuspendCatching { repo.targetLikes(target) }
            _ui.update { s ->
                s.copy(
                    comments = list.getOrDefault(s.comments),
                    likes = likes.getOrDefault(s.likes),
                    loaded = true,
                    error = (list.exceptionOrNull() ?: likes.exceptionOrNull())?.socialKind(),
                )
            }
        }
    }

    fun setReplyTo(comment: Comment?) = _ui.update { it.copy(replyTo = comment) }

    fun post(text: String, onPosted: () -> Unit) {
        val body = text.trim()
        if (body.isEmpty() || _ui.value.posting) return
        val parent = _ui.value.replyTo
        // Replies hang on the thread root, so a reply to a reply still lands in the same thread.
        val parentId = parent?.parentId ?: parent?.id
        viewModelScope.launch {
            _ui.update { it.copy(posting = true, postError = null) }
            val result = runSuspendCatching { repo.postComment(target, body, parentId) }
            _ui.update { s ->
                result.fold(
                    onSuccess = { s.copy(posting = false, comments = listOf(it) + s.comments, replyTo = null) },
                    onFailure = { s.copy(posting = false, postError = it.socialKind()) },
                )
            }
            if (result.isSuccess) onPosted()
        }
    }

    fun toggleLike(comment: Comment) {
        val liked = !comment.likedByMe
        patch(comment.id) { it.copy(likedByMe = liked, likeCount = (it.likeCount + if (liked) 1 else -1).coerceAtLeast(0)) }
        viewModelScope.launch {
            if (runSuspendCatching { repo.setCommentLiked(comment.id, liked) }.isFailure) patch(comment.id) { comment }
        }
    }

    fun toggleTargetLike() {
        val old = _ui.value.likes
        val liked = !old.likedByMe
        _ui.update { it.copy(likes = TargetLikes((old.count + if (liked) 1 else -1).coerceAtLeast(0), liked)) }
        viewModelScope.launch {
            if (runSuspendCatching { repo.setTargetLiked(target, liked) }.isFailure) _ui.update { it.copy(likes = old) }
        }
    }

    fun delete(comment: Comment) {
        viewModelScope.launch {
            if (runSuspendCatching { repo.deleteComment(comment.id) }.isSuccess) {
                _ui.update { s -> s.copy(comments = s.comments.filterNot { it.id == comment.id || it.parentId == comment.id }) }
            }
        }
    }

    fun report(comment: Comment) {
        viewModelScope.launch {
            val ok = runSuspendCatching { repo.report("comment", comment.id.toString()) }.isSuccess
            if (ok) _ui.update { it.copy(reported = true) }
        }
    }

    fun ban(user: SocialUser) {
        viewModelScope.launch {
            if (runSuspendCatching { repo.setBanned(user.id, true) }.isSuccess) {
                _ui.update { s -> s.copy(comments = s.comments.filterNot { it.author.id == user.id }) }
            }
        }
    }

    fun consumeReported() = _ui.update { it.copy(reported = false) }
    fun clearPostError() = _ui.update { it.copy(postError = null) }

    private fun patch(id: Long, change: (Comment) -> Comment) =
        _ui.update { s -> s.copy(comments = s.comments.map { if (it.id == id) change(it) else it }) }
}
