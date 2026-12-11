package com.nimzz.nimstream.ui.social

import com.nimzz.nimstream.ui.icons.Fa
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.nimzz.nimstream.R
import com.nimzz.nimstream.data.social.ChatMessage
import com.nimzz.nimstream.data.social.ONLINE_WINDOW_MS
import com.nimzz.nimstream.data.social.Role
import com.nimzz.nimstream.data.social.SocialUser
import com.nimzz.nimstream.ui.components.MessageState
import com.nimzz.nimstream.ui.components.readableWidth
import com.nimzz.nimstream.ui.theme.NimExtra
import com.nimzz.nimstream.util.nimViewModel
import kotlinx.coroutines.delay

private const val TAB_ONLINE = 0
private const val TAB_LEADERS = 1
private const val TAB_FRIENDS = 2
private const val TAB_CHAT = 3

/** The community hub: who is online, streak ranking, friends and the public lobby. Sign-in happens in place. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityRoute(onBack: () -> Unit) {
    val vm: CommunityViewModel = nimViewModel { c, _ -> CommunityViewModel(c.social) }
    val session by vm.session.collectAsStateWithLifecycle()
    val me by vm.me.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.community_title), fontWeight = FontWeight.ExtraBold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Fa.ArrowBack, stringResource(R.string.mine_back)) } },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                !vm.configured -> MessageState(
                    Fa.CloudOff,
                    stringResource(R.string.community_not_configured_title),
                    message = stringResource(R.string.community_not_configured_body),
                )
                session == null -> AuthContent(Modifier.fillMaxSize())
                else -> Hub(vm, me)
            }
        }
    }
}

@Composable
private fun Hub(vm: CommunityViewModel, me: SocialUser?) {
    var tab by rememberSaveable { mutableIntStateOf(TAB_ONLINE) }
    var dmId by rememberSaveable { mutableStateOf<String?>(null) }
    var dmName by rememberSaveable { mutableStateOf("") }
    val openDm: (SocialUser) -> Unit = { user -> dmId = user.id; dmName = user.name }
    var profile by remember { mutableStateOf<SocialUser?>(null) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val following by vm.followingIds.collectAsStateWithLifecycle()
    BackHandler(enabled = dmId != null) { dmId = null }

    profile?.let { user ->
        UserProfileSheet(
            user = user,
            isMe = user.id == me?.id,
            following = user.id in following,
            canModerate = me?.role?.isStaff == true,
            onDismiss = { profile = null },
            onMessage = { profile = null; openDm(user) },
            onToggleFollow = { vm.toggleFollow(user) },
            onRemoveMedia = { vm.moderateMedia(user); profile = null },
        )
    }
    if (editing) EditProfileSheet(onDismiss = { editing = false })

    Column(Modifier.fillMaxSize().readableWidth()) {
        val id = dmId
        if (id != null) {
            ChatPane(otherId = id, title = stringResource(R.string.chat_dm_title, dmName), me = me, onClose = { dmId = null })
        } else {
            PrimaryTabRow(selectedTabIndex = tab) {
                listOf(R.string.community_tab_online, R.string.community_tab_leaders, R.string.community_tab_friends, R.string.community_tab_chat).forEachIndexed { i, label ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis) })
                }
            }
            when (tab) {
                TAB_ONLINE -> OnlineTab(vm, me, onEdit = { editing = true }, openProfile = { profile = it })
                TAB_LEADERS -> LeadersTab(vm, me) { profile = it }
                TAB_FRIENDS -> FriendsTab(vm) { profile = it }
                else -> ChatPane(otherId = null, title = stringResource(R.string.chat_lobby_title), me = me, onClose = null)
            }
        }
    }
}

@Composable
private fun ProfileHeader(me: SocialUser, onEdit: () -> Unit, onSignOut: () -> Unit) {
    ProfileCard(
        me,
        modifier = Modifier,
        subtitle = when (me.role) {
            Role.OWNER -> stringResource(R.string.community_owner_line)
            Role.MODERATOR -> stringResource(R.string.community_mod_line)
            Role.USER -> stringResource(R.string.community_member_line, me.username)
        },
        actions = {
            StreakChip(me.streakCurrent)
            IconButton(onClick = onEdit) { Icon(Fa.Edit, stringResource(R.string.profile_edit)) }
            IconButton(onClick = onSignOut) { Icon(Fa.Logout, stringResource(R.string.community_sign_out)) }
        },
    )
}

@Composable
internal fun StreakChip(days: Int) {
    if (days <= 0) return
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(NimExtra.Ember.copy(alpha = 0.16f)).padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(Fa.LocalFireDepartment, null, Modifier.size(16.dp), tint = NimExtra.EmberDeep)
        Text(days.toString(), fontWeight = FontWeight.ExtraBold, color = NimExtra.EmberDeep, style = MaterialTheme.typography.labelLarge)
    }
}

/** Reruns [refresh] every [everyMs] while the screen is visible. */
@Composable
private fun PollWhileVisible(key: Any, everyMs: Long, refresh: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(key, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                refresh()
                delay(everyMs)
            }
        }
    }
}

@Composable
private fun UserRow(
    user: SocialUser,
    modifier: Modifier = Modifier,
    online: Boolean = false,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .roleCard(user.role)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke()
        Avatar(user, online = online)
        Column(Modifier.weight(1f)) {
            UserName(user)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

@Composable
private fun BoardState(board: Board, emptyText: String, onRetry: () -> Unit, content: @Composable () -> Unit) {
    when {
        !board.loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        board.error != null && board.users.isEmpty() -> MessageState(
            Fa.CloudOff,
            stringResource(board.error.messageRes()),
            actionLabel = stringResource(R.string.community_retry),
            onAction = onRetry,
        )
        board.users.isEmpty() -> MessageState(Fa.ChatBubbleOutline, emptyText)
        else -> content()
    }
}

// ---- tabs ---------------------------------------------------------------------------------------------------

@Composable
private fun OnlineTab(vm: CommunityViewModel, me: SocialUser?, onEdit: () -> Unit, openProfile: (SocialUser) -> Unit) {
    val board by vm.online.collectAsStateWithLifecycle()
    PollWhileVisible(TAB_ONLINE, 20_000L, vm::refreshOnline)
    LaunchedEffect(Unit) { vm.refreshFriends() }
    // The list is always shown so the member's own card (edit, sign out) stays reachable offline or when empty.
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (me != null) item(key = "me") { ProfileHeader(me, onEdit = onEdit, onSignOut = vm::signOut) }
        when {
            !board.loaded -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            board.error != null && board.users.isEmpty() -> item(key = "error") {
                Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(board.error!!.messageRes()), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = vm::refreshOnline) { Text(stringResource(R.string.community_retry)) }
                }
            }
            board.users.isEmpty() -> item(key = "empty") {
                Text(stringResource(R.string.community_online_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
            }
            else -> {
                item(key = "count") {
                    Text(stringResource(R.string.community_online_count, board.users.size), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                items(board.users, key = { it.id }) { user ->
                    UserRow(
                        user,
                        online = true,
                        subtitle = if (user.id == me?.id) stringResource(R.string.community_you) else null,
                        onClick = { openProfile(user) },
                    ) {
                        StreakChip(user.streakCurrent)
                    }
                }
            }
        }
    }
}

@Composable
private fun LeadersTab(vm: CommunityViewModel, me: SocialUser?, openProfile: (SocialUser) -> Unit) {
    val board by vm.leaders.collectAsStateWithLifecycle()
    PollWhileVisible(TAB_LEADERS, 60_000L, vm::refreshLeaders)
    BoardState(board, stringResource(R.string.community_leaders_empty), vm::refreshLeaders) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(board.users.withIndex().toList(), key = { it.value.id }) { (index, user) ->
                UserRow(
                    user,
                    subtitle = if (user.id == me?.id) stringResource(R.string.community_you) else null,
                    leading = { RankMedal(index + 1) },
                    onClick = { openProfile(user) },
                ) {
                    Text(
                        stringResource(R.string.community_leaders_days, user.streakCurrent),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = NimExtra.EmberDeep,
                    )
                }
            }
        }
    }
}

@Composable
private fun RankMedal(rank: Int) {
    val color = when (rank) {
        1 -> NimExtra.Gold
        2 -> Color(0xFFC0C7CF)
        3 -> Color(0xFFD08A57)
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    Box(Modifier.size(28.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        Text(rank.toString(), fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.labelLarge, color = if (rank <= 3) Color(0xFF2B2B2B) else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun FriendsTab(vm: CommunityViewModel, openProfile: (SocialUser) -> Unit) {
    val board by vm.friends.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val following by vm.followingIds.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.refreshFriends() }
    val now = System.currentTimeMillis()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(20); vm.search(it) },
                placeholder = { Text(stringResource(R.string.community_friends_search)) },
                leadingIcon = { Icon(Fa.Search, null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.trim().length >= 2) {
            items(results, key = { "r" + it.id }) { user -> FollowRow(user, following, vm, openProfile, now) }
        } else if (board.loaded && board.users.isEmpty()) {
            item(key = "empty") {
                Text(stringResource(R.string.community_friends_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
            }
        } else {
            if (board.users.isNotEmpty()) {
                item(key = "head") { Text(stringResource(R.string.community_following), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
            }
            items(board.users, key = { "f" + it.id }) { user -> FollowRow(user, following, vm, openProfile, now) }
        }
    }
}

@Composable
private fun FollowRow(user: SocialUser, following: Set<String>, vm: CommunityViewModel, openProfile: (SocialUser) -> Unit, now: Long) {
    val isFollowing = user.id in following
    val online = now - user.lastSeenMs < ONLINE_WINDOW_MS
    UserRow(
        user,
        online = online,
        subtitle = if (online) null else user.lastSeenMs.takeIf { it > 0 }?.let { stringResource(R.string.community_last_seen, relativeTime(it)) },
        onClick = { openProfile(user) },
    ) {
        IconButton(onClick = { vm.toggleFollow(user) }) {
            Icon(
                if (isFollowing) Fa.PersonRemove else Fa.PersonAdd,
                stringResource(if (isFollowing) R.string.community_unfollow else R.string.community_follow),
                tint = if (isFollowing) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            )
        }
    }
}

// ---- chat ---------------------------------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatPane(otherId: String?, title: String, me: SocialUser?, onClose: (() -> Unit)?) {
    val vm: ChatViewModel = nimViewModel(key = "chat:${otherId ?: "lobby"}") { c, _ -> ChatViewModel(c.social, otherId) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { vm.pollForever() } }

    val listState = rememberLazyListState()
    var draft by rememberSaveable(otherId) { mutableStateOf("") }
    val lastId = ui.messages.lastOrNull()?.id
    LaunchedEffect(lastId) {
        if (ui.messages.isNotEmpty()) listState.animateScrollToItem(ui.messages.lastIndex)
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        if (onClose != null) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Fa.Close, stringResource(R.string.chat_close)) }
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                !ui.loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                ui.messages.isEmpty() -> MessageState(
                    Fa.ChatBubbleOutline,
                    stringResource(ui.error?.messageRes() ?: R.string.chat_empty),
                )
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(ui.messages, key = { it.id }) { msg ->
                        MessageBubble(msg, mine = msg.sender.id == me?.id, canDelete = msg.sender.id == me?.id || me?.role?.isStaff == true, onDelete = { vm.delete(msg) })
                    }
                }
            }
        }
        ui.sendError?.let { Text(stringResource(it.messageRes()), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp)) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(500); vm.clearSendError() },
                placeholder = { Text(stringResource(R.string.chat_hint)) },
                maxLines = 4,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { vm.send(draft) { draft = "" } },
                enabled = draft.isNotBlank() && !ui.sending,
                modifier = Modifier.size(52.dp).clip(CircleShape).background(if (draft.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                Icon(Fa.Send, stringResource(R.string.chat_send), tint = if (draft.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(msg: ChatMessage, mine: Boolean, canDelete: Boolean, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top,
    ) {
        if (!mine) {
            Avatar(msg.sender, size = 32.dp)
            Spacer(Modifier.size(8.dp))
        }
        Box {
            Column(
                Modifier
                    .widthIn(max = 280.dp)
                    .let { base ->
                        if (msg.sender.role == Role.OWNER) base.roleCard(Role.OWNER)
                        else base.clip(RoundedCornerShape(18.dp)).background(if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                    }
                    .combinedClickable(onClick = {}, onLongClick = { if (canDelete) menu = true })
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                if (!mine) UserName(msg.sender, style = MaterialTheme.typography.labelLarge)
                Text(msg.body, style = MaterialTheme.typography.bodyMedium)
                Text(
                    relativeTime(msg.createdAtMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.End).padding(top = 2.dp),
                )
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.chat_delete)) }, onClick = { menu = false; onDelete() })
            }
        }
    }
}
