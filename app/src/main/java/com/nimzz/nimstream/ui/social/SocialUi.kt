package com.nimzz.nimstream.ui.social

import com.nimzz.nimstream.ui.icons.Fa
import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nimzz.nimstream.R
import com.nimzz.nimstream.data.social.Role
import com.nimzz.nimstream.data.social.SocialException
import com.nimzz.nimstream.data.social.SocialUser
import com.nimzz.nimstream.ui.motion.LocalReduceMotion
import com.nimzz.nimstream.ui.theme.NimExtra
import coil3.compose.AsyncImage

private val OnlineGreen = Color(0xFF3DDC84)
private val OnGold = Color(0xFF3B2A00)

/** A slow diagonal glint across the element; still when the system asked for no animations. Put it after `clip`. */
@Composable
fun Modifier.sheen(enabled: Boolean = true): Modifier {
    if (!enabled || LocalReduceMotion.current) return this
    val transition = rememberInfiniteTransition(label = "sheen")
    val progress by transition.animateFloat(
        initialValue = -1f,
        targetValue = 2.4f,
        animationSpec = infiniteRepeatable(tween(3400, easing = LinearEasing), RepeatMode.Restart),
        label = "sheenX",
    )
    return drawWithContent {
        drawContent()
        val band = size.width * 0.45f
        val x = progress * size.width
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.38f), Color.Transparent),
                start = Offset(x, 0f),
                end = Offset(x + band, size.height),
            ),
        )
    }
}

/** A coloured disc with the initial; the hue comes from the stored seed so a member looks the same everywhere. */
@Composable
fun Avatar(user: SocialUser, modifier: Modifier = Modifier, size: Dp = 40.dp, online: Boolean = false) {
    val hue = ((user.avatarSeed.toLong() * 47L).mod(360L)).toFloat()
    val base = Color.hsv(hue, 0.52f, 0.86f)
    val deep = Color.hsv((hue + 24f) % 360f, 0.62f, 0.62f)
    val owner = user.role == Role.OWNER
    Box(modifier.size(size).clearAndSetSemantics { }) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(base, deep)))
                .then(if (owner) Modifier.border(2.5.dp, NimExtra.GoldBrush, CircleShape) else Modifier)
                .sheen(owner),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                user.name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?",
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size.value * 0.42f).sp,
            )
            user.avatarUrl?.let { url ->
                AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            }
        }
        if (online) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * 0.3f)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(OnlineGreen),
            )
        }
    }
}

/** Gold crown pill for the owner, cyan shield pill for moderators, nothing for everyone else. */
@Composable
fun RoleBadge(role: Role, modifier: Modifier = Modifier) {
    when (role) {
        Role.USER -> Unit
        Role.OWNER -> Row(
            modifier
                .clip(RoundedCornerShape(50))
                .background(NimExtra.GoldBrush)
                .sheen()
                .padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(Fa.WorkspacePremium, null, Modifier.size(12.dp), tint = OnGold)
            Text(stringResource(R.string.social_role_owner), color = OnGold, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp, maxLines = 1)
        }
        Role.MODERATOR -> Row(
            modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(Fa.Shield, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(stringResource(R.string.social_role_mod), color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp, maxLines = 1)
        }
    }
}

/** Display name followed by the role badge; the owner's name is set in gold. */
@Composable
fun UserName(user: SocialUser, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.titleSmall) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            user.name,
            style = if (user.role == Role.OWNER) style.copy(brush = NimExtra.GoldBrush, fontWeight = FontWeight.ExtraBold) else style.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        RoleBadge(user.role)
    }
}

/** Card chrome for an item written by [role]: the owner's gets a gold hairline and a warm wash. */
@Composable
fun Modifier.roleCard(role: Role): Modifier {
    val shape = MaterialTheme.shapes.large
    return if (role == Role.OWNER) {
        this
            .clip(shape)
            .background(NimExtra.Gold.copy(alpha = 0.09f))
            .border(1.dp, NimExtra.GoldBrush, shape)
    } else {
        this.clip(shape).background(MaterialTheme.colorScheme.surfaceContainer)
    }
}

@Composable
fun relativeTime(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return DateUtils.getRelativeTimeSpanString(epochMs, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()
}

@StringRes
fun SocialException.Kind.messageRes(): Int = when (this) {
    SocialException.Kind.NOT_CONFIGURED -> R.string.social_err_not_configured
    SocialException.Kind.SIGNED_OUT -> R.string.social_err_signed_out
    SocialException.Kind.NETWORK -> R.string.social_err_network
    SocialException.Kind.INVALID_CREDENTIALS -> R.string.social_err_credentials
    SocialException.Kind.EMAIL_NOT_CONFIRMED -> R.string.social_err_unconfirmed
    SocialException.Kind.EMAIL_TAKEN -> R.string.social_err_email_taken
    SocialException.Kind.WEAK_PASSWORD -> R.string.social_err_weak_password
    SocialException.Kind.RATE_LIMIT -> R.string.social_err_rate_limit
    SocialException.Kind.FORBIDDEN -> R.string.social_err_forbidden
    SocialException.Kind.SERVER -> R.string.social_err_server
}
