package com.nimzz.nimstream.ui.social

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nimzz.nimstream.R
import com.nimzz.nimstream.data.social.CropTarget
import com.nimzz.nimstream.data.social.Role
import com.nimzz.nimstream.data.social.SocialUser
import com.nimzz.nimstream.ui.icons.Fa
import com.nimzz.nimstream.ui.theme.NimExtra
import com.nimzz.nimstream.util.nimViewModel

/** The member's banner, or a gradient from their avatar colour (gold for the owner) when there is none. */
@Composable
fun ProfileBanner(user: SocialUser, modifier: Modifier = Modifier) =
    HeroBanner(user.bannerUrl, user.avatarSeed, user.role == Role.OWNER, modifier)

/** Banner picture over a seeded gradient; also used by the local profile screen, where there may be no member. */
@Composable
fun HeroBanner(bannerUrl: String?, seed: Int, gold: Boolean, modifier: Modifier = Modifier) {
    val hue = ((seed.toLong() * 47L).mod(360L)).toFloat()
    val fallback = if (gold) {
        Brush.linearGradient(listOf(Color(0xFF5C4300), NimExtra.Gold.copy(alpha = 0.85f), Color(0xFF7A5A00)))
    } else {
        Brush.linearGradient(listOf(Color.hsv(hue, 0.5f, 0.6f), Color.hsv((hue + 40f) % 360f, 0.55f, 0.3f)))
    }
    Box(modifier.background(fallback).sheen(gold && bannerUrl == null)) {
        bannerUrl?.let { url ->
            AsyncImage(model = url, contentDescription = stringResource(R.string.profile_banner_cd), contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        }
        // A soft fade at the bottom keeps the avatar ring and the name readable over any photo.
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f)))))
    }
}

/** Banner, overlapping avatar, name and badge. [actions] sits at the end of the name row. */
@Composable
fun ProfileCard(
    user: SocialUser,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable () -> Unit = {},
) {
    Column(modifier.fillMaxWidth().roleCard(user.role)) {
        Box(Modifier.fillMaxWidth().height(96.dp + 36.dp)) {
            ProfileBanner(user, Modifier.fillMaxWidth().height(96.dp))
            Box(
                Modifier.align(Alignment.BottomStart).padding(start = 16.dp).size(78.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer).padding(3.dp),
            ) { Avatar(user, size = 72.dp) }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                UserName(user, style = MaterialTheme.typography.titleMedium)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            actions()
        }
    }
}

/** Another member's profile: banner, streak, and the things you can do with them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileSheet(
    user: SocialUser,
    isMe: Boolean,
    following: Boolean,
    canModerate: Boolean,
    onDismiss: () -> Unit,
    onMessage: () -> Unit,
    onToggleFollow: () -> Unit,
    onRemoveMedia: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ProfileCard(
                user,
                subtitle = stringResource(R.string.community_member_line, user.username),
                actions = { StreakChip(user.streakCurrent) },
            )
            if (!isMe) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onMessage, Modifier.weight(1f)) {
                        Icon(Fa.Send, null, Modifier.size(18.dp))
                        Text(stringResource(R.string.profile_message), Modifier.padding(start = 8.dp), fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = onToggleFollow, Modifier.weight(1f)) {
                        Icon(if (following) Fa.PersonRemove else Fa.PersonAdd, null, Modifier.size(18.dp))
                        Text(stringResource(if (following) R.string.community_unfollow else R.string.community_follow), Modifier.padding(start = 8.dp), maxLines = 1)
                    }
                }
                if (canModerate && user.role != Role.OWNER && (user.avatarV > 0 || user.bannerV > 0)) {
                    TextButton(onClick = onRemoveMedia) { Text(stringResource(R.string.profile_remove_media), color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

/** Change photo, banner and display name. Pictures are cropped on the phone and uploaded as small JPEGs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileSheet(onDismiss: () -> Unit) {
    val vm: ProfileEditViewModel = nimViewModel { c, _ -> ProfileEditViewModel(c.social) }
    val me by vm.me.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val resolver = LocalContext.current.contentResolver
    val user = me ?: return
    var name by rememberSaveable { mutableStateOf(user.displayName) }

    val crop by vm.crop.collectAsStateWithLifecycle()
    val pickAvatar = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) vm.startCrop(CropTarget.AVATAR, resolver, uri) }
    val pickBanner = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) vm.startCrop(CropTarget.BANNER, resolver, uri) }
    val imageOnly = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(R.string.profile_edit), style = MaterialTheme.typography.titleLarge)
            if (ui.busy) LinearProgressIndicator(Modifier.fillMaxWidth())

            ProfileCard(user, subtitle = stringResource(R.string.profile_image_tip))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = { pickAvatar.launch(imageOnly) }, enabled = !ui.busy) {
                    Icon(Fa.PhotoCamera, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.profile_change_avatar), Modifier.padding(start = 8.dp), maxLines = 1)
                }
                if (user.avatarV > 0) TextButton(onClick = vm::removeAvatar, enabled = !ui.busy) { Text(stringResource(R.string.profile_remove)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = { pickBanner.launch(imageOnly) }, enabled = !ui.busy) {
                    Icon(Fa.PhotoCamera, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.profile_change_banner), Modifier.padding(start = 8.dp), maxLines = 1)
                }
                if (user.bannerV > 0) TextButton(onClick = vm::removeBanner, enabled = !ui.busy) { Text(stringResource(R.string.profile_remove)) }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40); vm.clearMessages() },
                label = { Text(stringResource(R.string.profile_display_name)) },
                supportingText = { Text(stringResource(R.string.profile_display_name_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (ui.imageFailed) Text(stringResource(R.string.profile_image_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            ui.error?.let { Text(stringResource(it.messageRes()), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            Button(
                onClick = { vm.saveName(name) { onDismiss() } },
                enabled = !ui.busy && name.trim() != user.displayName,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(stringResource(R.string.profile_save), fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(12.dp))
        }
    }

    crop?.let { CropDialog(it, onConfirm = vm::confirmCrop, onCancel = vm::cancelCrop) }
}
