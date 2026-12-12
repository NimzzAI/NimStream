package com.nimzz.nimstream.ui.streak

import com.nimzz.nimstream.ui.icons.Fa
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nimzz.nimstream.R
import com.nimzz.nimstream.ui.theme.NimExtra
import com.nimzz.nimstream.util.epochDay
import com.nimzz.nimstream.util.nimViewModel
import java.text.DateFormatSymbols
import java.util.Calendar

/** Home card with the daily streak. Owns its ViewModel so any list can drop it in as one item. */
@Composable
fun StreakCard(modifier: Modifier = Modifier) {
    val vm: StreakViewModel = nimViewModel { c, _ -> StreakViewModel(c.libraryRepository, c.mangaLibrary) }
    val state by vm.state.collectAsStateWithLifecycle()
    StreakCardContent(state, modifier)
}

/** Dark ink that reads on the ember gradient. */
private val EmberInk = Color(0xFF3B1500)
private val EmberCream = Color(0xFFFFF3E0)

@Composable
fun StreakCardContent(state: StreakState, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val alive = state.current > 0 || state.activeToday
    val summary = stringResource(R.string.streak_cd, state.current, state.best)
    val onCard = if (alive) EmberInk else colors.onSurface
    val onCardVariant = if (alive) EmberInk.copy(alpha = 0.78f) else colors.onSurfaceVariant
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .clip(shape)
            .background(
                if (alive) Brush.linearGradient(listOf(Color(0xFFFFB45C), Color(0xFFFF8A3D), Color(0xFFE8501C)), start = Offset(0f, 0f), end = Offset(1200f, 900f))
                else Brush.linearGradient(listOf(colors.surfaceContainerHigh, colors.surfaceContainerHigh)),
            )
            .semantics(mergeDescendants = true) { contentDescription = summary },
    ) {
        if (!alive) {
            // A faint warm glow while the flame is out, so the card still invites the first day.
            Box(
                Modifier.matchParentSize().background(
                    Brush.radialGradient(listOf(NimExtra.Ember.copy(alpha = 0.14f), Color.Transparent), center = Offset(0f, 0f), radius = 760f),
                ),
            )
        }
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(56.dp).clip(CircleShape).background(if (alive) EmberInk else colors.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Fa.LocalFireDepartment, null, tint = if (alive) EmberCream else NimExtra.Ember, modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            state.current.toString(),
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 44.sp, lineHeight = 48.sp),
                            color = onCard,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.streak_label),
                            style = MaterialTheme.typography.titleMedium,
                            color = onCard,
                            modifier = Modifier.padding(bottom = 7.dp),
                        )
                    }
                    Text(
                        stringResource(
                            when {
                                state.current == 0 && !state.activeToday -> R.string.streak_msg_zero
                                state.atRisk -> R.string.streak_msg_risk
                                else -> R.string.streak_msg_done
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = onCardVariant,
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            WeekDots(state, alive)
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.streak_best, state.best), style = MaterialTheme.typography.labelLarge, color = onCardVariant)
                Spacer(Modifier.weight(1f))
                state.nextMilestone?.let { Text(stringResource(R.string.streak_next, it), style = MaterialTheme.typography.labelLarge, color = onCardVariant) }
            }
            state.nextMilestone?.let { next ->
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(if (alive) Color.White.copy(alpha = 0.35f) else colors.surfaceVariant)) {
                    Box(
                        Modifier.fillMaxWidth((state.current.toFloat() / next).coerceIn(0f, 1f)).height(8.dp)
                            .clip(CircleShape).background(if (alive) SolidColor(EmberInk) else NimExtra.EmberBrush),
                    )
                }
            }
        }
    }
}

/** Seven day markers, oldest first; today carries an outline even while empty. */
@Composable
private fun WeekDots(state: StreakState, onEmber: Boolean) {
    val colors = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    val today = remember { epochDay(System.currentTimeMillis()) }
    val symbols = remember(locale) { DateFormatSymbols.getInstance(locale).shortWeekdays }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        state.week.forEachIndexed { i, active ->
            val day = today - 6 + i
            val monIndex = Math.floorMod(day + 3, 7)
            val label = symbols[if (monIndex == 6) Calendar.SUNDAY else monIndex + Calendar.MONDAY].let { if (locale.language == "zh") it.takeLast(1) else it.take(1).uppercase(locale) }
            val isToday = i == 6
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape)
                        .then(
                            when {
                                active && onEmber -> Modifier.background(EmberInk)
                                active -> Modifier.background(NimExtra.EmberBrush)
                                onEmber -> Modifier.background(Color.White.copy(alpha = 0.3f))
                                else -> Modifier.background(colors.surfaceContainerHighest)
                            },
                        )
                        .then(if (isToday && !active) Modifier.border(BorderStroke(2.dp, if (onEmber) EmberInk else NimExtra.Ember), CircleShape) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    if (active) Icon(Fa.Check, null, tint = if (onEmber) EmberCream else Color.White, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isToday) FontWeight.Bold else null,
                    color = when {
                        onEmber -> EmberInk
                        isToday -> colors.onSurface
                        else -> colors.onSurfaceVariant
                    },
                )
            }
        }
    }
}