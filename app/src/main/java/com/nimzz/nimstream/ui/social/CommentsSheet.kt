package com.nimzz.nimstream.ui.social

import com.nimzz.nimstream.ui.icons.Fa
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nimzz.nimstream.NimApp
import com.nimzz.nimstream.R
import com.nimzz.nimstream.data.social.Comment
import com.nimzz.nimstream.data.social.Role
import com.nimzz.nimstream.data.social.groupThreads
import com.nimzz.nimstream.ui.components.MessageState
import com.nimzz.nimstream.util.nimViewModel
import kotlinx.coroutines.delay

/** Set by the nav host so any screen can send the member to sign in without threading a callback through. */
val LocalOpenCommunity = androidx.compose.runtime.staticCompositionLocalOf<() -> Unit> { {} }

/**
 * A "Komentar" button that opens the comment sheet for [target] (see `ContentKey`). It draws nothing in builds
 * without a community server, so the rest of the screen stays exactly as it was.
 */
@Composable
fun CommentsEntry(target: String, title: String, modifier: Modifier = Modifier) {
    val onOpenCommunity = LocalOpenCommunity.current
    val configured = (LocalContext.current.applicationContext as NimApp).container.social.configured
    if (!configured) return
    var open by rememberSaveable(target) { mutableStateOf(false) }
    FilledTonalButton(onClick = { open = true }, modifier) {
        Icon(Fa.Forum, null, Modifier.size(18.dp))
        Text(stringResource(R.string.comment_title), Modifier.padding(start = 8.dp))
    }
    if (open) CommentsSheet(target, title, onDismiss = { open = false }, onOpenCommunity = { open = false; onOpenCommunity() })
}

/** A bare icon that opens the comment sheet, for toolbars (player, reader). Draws nothing without a community server. */
@Composable
fun CommentsIconButton(target: String, title: String, modifier: Modifier = Modifier, tint: androidx.compose.ui.graphics.Color = androidx.compose.material3.LocalContentColor.current) {
    val configured = (LocalContext.current.applicationContext as NimApp).container.social.configured
    if (!configured) return
    val onOpenCommunity = LocalOpenCommunity.current
    var open by rememberSaveable(target) { mutableStateOf(false) }
    com.nimzz.nimstream.ui.components.IconWithTooltip(stringResource(R.string.comment_title), Fa.Forum, { open = true }, modifier, tint = tint)
    if (open) CommentsSheet(target, title, onDismiss = { open = false }, onOpenCommunity = { open = false; onOpenCommunity() })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentsSheet(target: String, title: String, onDismiss: () -> Unit, onOpenCommunity: () -> Unit) {
    val vm: CommentsViewModel = nimViewModel(key = "comments:$target") { c, _ -> CommentsViewModel(c.social, target) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val signedIn by vm.signedIn.collectAsStateWithLifecycle()
    val me by vm.me.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by rememberSaveable(target) { mutableStateOf("") }

    LaunchedEffect(ui.reported) {
        if (ui.reported) { delay(2_500); vm.consumeReported() }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().heightIn(min = 320.dp).imePadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.comment_title), style = MaterialTheme.typography.titleLarge)
                    Text(title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                if (signedIn) {
                    TextButton(onClick = vm::toggleTargetLike) {
                        Icon(
                            if (ui.likes.likedByMe) Fa.Favorite else Fa.FavoriteBorder,
                            stringResource(R.string.comment_target_like),
                            Modifier.size(20.dp),
                            tint = if (ui.likes.likedByMe) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(ui.likes.count.toString(), Modifier.padding(start = 6.dp), fontWeight = FontWeight.Bold)
                    }
                }
                IconButton(onClick = onDismiss) { Icon(Fa.Close, stringResource(R.string.chat_close)) }
            }

            if (ui.reported) {
                Text(stringResource(R.string.comment_reported), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            }

            Box(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                when {
                    !signedIn -> MessageState(
                        Fa.Forum,
                        stringResource(R.string.comment_sign_in),
                        actionLabel = stringResource(R.string.comment_sign_in_action),
                        onAction = onOpenCommunity,
                    )
                    !ui.loaded -> Box(Modifier.fillMaxWidth().heightIn(min = 160.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    ui.comments.isEmpty() -> {
                        val err = ui.error
                        if (err != null) {
                            MessageState(Fa.CloudOff, stringResource(err.messageRes()), actionLabel = stringResource(R.string.community_retry), onAction = vm::refresh)
                        } else {
                            MessageState(Fa.Forum, stringResource(R.string.comment_empty))
                        }
                    }
                    else -> {
                        val threads = remember(ui.comments) { groupThreads(ui.comments) }
                        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            threads.forEach { thread ->
                                item(key = thread.root.id) { CommentItem(thread.root, vm, me?.id, me?.role?.isStaff == true, indent = false) }
                                items(thread.replies, key = { it.id }) { reply -> CommentItem(reply, vm, me?.id, me?.role?.isStaff == true, indent = true) }
                            }
                        }
                    }
                }
            }

            if (signedIn) {
                ui.replyTo?.let { replied ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.comment_reply_to, replied.author.name), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        IconButton(onClick = { vm.setReplyTo(null) }) { Icon(Fa.Close, stringResource(R.string.comment_cancel_reply)) }
                    }
                }
                ui.postError?.let { Text(stringResource(it.messageRes()), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)) }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(1000); vm.clearPostError() },
                        placeholder = { Text(stringResource(R.string.comment_hint)) },
                        maxLines = 4,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { vm.post(draft) { draft = "" } },
                        enabled = draft.isNotBlank() && !ui.posting,
                        modifier = Modifier.size(52.dp).clip(CircleShape).background(if (draft.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest),
                    ) {
                        Icon(Fa.Send, stringResource(R.string.comment_post), tint = if (draft.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentItem(comment: Comment, vm: CommentsViewModel, myId: String?, staff: Boolean, indent: Boolean) {
    var menu by remember { mutableStateOf(false) }
    val mine = comment.author.id == myId
    val canDelete = mine || staff
    val canBan = staff && !mine && comment.author.role != Role.OWNER
    Row(
        Modifier.fillMaxWidth().padding(start = if (indent) 36.dp else 0.dp).roleCard(comment.author.role).padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Avatar(comment.author, size = if (indent) 30.dp else 36.dp)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                UserName(comment.author, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge)
                Text(relativeTime(comment.createdAtMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(comment.body, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { vm.toggleLike(comment) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(
                        if (comment.likedByMe) Fa.Favorite else Fa.FavoriteBorder,
                        stringResource(if (comment.likedByMe) R.string.comment_unlike else R.string.comment_like),
                        Modifier.size(18.dp),
                        tint = if (comment.likedByMe) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (comment.likeCount > 0) Text(comment.likeCount.toString(), Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelMedium)
                }
                TextButton(onClick = { vm.setReplyTo(comment) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text(stringResource(R.string.comment_reply), style = MaterialTheme.typography.labelMedium)
                }
                Box {
                    IconButton(onClick = { menu = true }, Modifier.size(36.dp)) { Icon(Fa.MoreVert, stringResource(R.string.comment_more), Modifier.size(18.dp)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (canDelete) DropdownMenuItem(text = { Text(stringResource(R.string.comment_delete)) }, onClick = { menu = false; vm.delete(comment) })
                        if (!mine) DropdownMenuItem(text = { Text(stringResource(R.string.comment_report)) }, onClick = { menu = false; vm.report(comment) })
                        if (canBan) DropdownMenuItem(text = { Text(stringResource(R.string.comment_ban)) }, onClick = { menu = false; vm.ban(comment.author) })
                    }
                }
            }
        }
    }
}
