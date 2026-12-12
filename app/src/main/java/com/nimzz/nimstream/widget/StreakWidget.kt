package com.nimzz.nimstream.widget

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.nimzz.nimstream.MainActivity
import com.nimzz.nimstream.NimApp
import com.nimzz.nimstream.R
import com.nimzz.nimstream.ui.streak.StreakState
import com.nimzz.nimstream.ui.streak.streakFlow
import com.nimzz.nimstream.util.localizedContext
import java.text.SimpleDateFormat
import java.util.Calendar
import kotlinx.coroutines.flow.first

private val Ink = Color(0xFF3B1500)
private val Cream = Color(0xFFFFF3E0)

/** Home-screen widget: the daily streak, computed by the same [streakFlow] as the Home card. */
class StreakWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(widgetSmall, widgetWide, widgetTall))
    override val stateDefinition: GlanceStateDefinition<*> = WidgetStateDefinition("streak")

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val container = (context.applicationContext as NimApp).container
        val flow = streakFlow(container.libraryRepository, container.mangaLibrary)
        val initial = flow.first()
        provideContent {
            // Collected inside the session so activity recorded while it is alive refreshes the number.
            val streak by flow.collectAsState(initial)
            WidgetTheme { StreakBody(context, streak) }
        }
    }
}

class StreakWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StreakWidget()
}

private fun openApp(context: Context) = Intent(context, MainActivity::class.java).apply {
    action = Intent.ACTION_VIEW
    data = Uri.parse("nimstream://widget/streak")
}

@Composable
private fun StreakBody(context: Context, streak: StreakState) {
    val size = LocalSize.current
    val res = localizedContext(context).resources
    // One ember card for the whole widget, drawn by a drawable so it looks the same on every Android version.
    Box(
        GlanceModifier.fillMaxSize().appWidgetBackground()
            .background(ImageProvider(R.drawable.widget_bg_streak_card))
            .clickable(actionStartActivity(openApp(context))),
    ) {
        when {
            size.width < widgetWide.width -> Small(streak, res)
            size.height >= widgetTall.height -> Tall(streak, res)
            else -> Wide(streak, res)
        }
    }
}

private fun message(streak: StreakState, res: Resources): String = res.getString(
    when {
        streak.current == 0 && !streak.activeToday -> R.string.widget_streak_zero
        streak.atRisk -> R.string.widget_streak_risk
        else -> R.string.widget_streak_done
    },
)

/** One-letter weekday names for the seven markers, oldest first, in the app's language. */
private fun weekLetters(res: Resources): List<String> {
    val locale = res.configuration.locales[0]
    val fmt = SimpleDateFormat("EEEEE", locale)
    val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -6) }
    return List(7) {
        val letter = fmt.format(cal.time).uppercase(locale).take(1)
        cal.add(Calendar.DAY_OF_YEAR, 1)
        letter
    }
}

@Composable
private fun DayDot(done: Boolean, today: Boolean, letter: String, cell: Dp) {
    val bg = when {
        done -> R.drawable.widget_dot_on
        today -> R.drawable.widget_dot_today
        else -> R.drawable.widget_dot_off
    }
    Box(GlanceModifier.size(cell).background(ImageProvider(bg)), contentAlignment = Alignment.Center) {
        Text(letter, maxLines = 1, style = TextStyle(color = ColorProvider(if (done) Cream else Ink), fontSize = 9.sp, fontWeight = FontWeight.Bold))
    }
}

/** Seven markers ending today: dark when the day counted, outlined for today, faint otherwise. */
@Composable
private fun Week(streak: StreakState, res: Resources, cell: Dp, gap: Dp = 3.dp) {
    val letters = weekLetters(res)
    Row(verticalAlignment = Alignment.CenterVertically) {
        streak.week.forEachIndexed { i, done ->
            if (i > 0) Spacer(GlanceModifier.width(gap))
            DayDot(done, i == streak.week.lastIndex, letters[i], cell)
        }
    }
}

@Composable
private fun Flame(size: Dp) {
    Image(ImageProvider(R.drawable.ic_widget_flame), contentDescription = null, modifier = GlanceModifier.size(size))
}

/** 2x2: flame, the number and the unit. */
@Composable
private fun Small(streak: StreakState, res: Resources) {
    Column(GlanceModifier.fillMaxSize().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
        Flame(24.dp)
        Text(streak.current.toString(), maxLines = 1, style = TextStyle(color = ColorProvider(Ink), fontSize = 40.sp, fontWeight = FontWeight.Bold))
        Text(res.getString(R.string.widget_streak_unit), maxLines = 1, style = TextStyle(color = ColorProvider(Ink), fontSize = 12.sp, fontWeight = FontWeight.Medium))
    }
}

/** 4x2: the number on the left, the week and the message on the right. */
@Composable
private fun Wide(streak: StreakState, res: Resources) {
    Row(GlanceModifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Flame(22.dp)
            Text(streak.current.toString(), maxLines = 1, style = TextStyle(color = ColorProvider(Ink), fontSize = 38.sp, fontWeight = FontWeight.Bold))
            Text(res.getString(R.string.widget_streak_unit), maxLines = 1, style = TextStyle(color = ColorProvider(Ink), fontSize = 11.sp, fontWeight = FontWeight.Medium))
        }
        Spacer(GlanceModifier.width(14.dp))
        Column(GlanceModifier.defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
            Week(streak, res, cell = 17.dp)
            Spacer(GlanceModifier.height(8.dp))
            Text(message(streak, res), maxLines = 2, style = TextStyle(color = ColorProvider(Ink), fontSize = 12.sp, fontWeight = FontWeight.Medium))
        }
    }
}

/** 4x4: the big number, the week, the message, the best run and the next milestone. */
@Composable
private fun Tall(streak: StreakState, res: Resources) {
    Column(GlanceModifier.fillMaxSize().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(GlanceModifier.defaultWeight())
        Flame(40.dp)
        Text(streak.current.toString(), maxLines = 1, style = TextStyle(color = ColorProvider(Ink), fontSize = 72.sp, fontWeight = FontWeight.Bold))
        Text(res.getString(R.string.widget_streak_unit), maxLines = 1, style = TextStyle(color = ColorProvider(Ink), fontSize = 14.sp, fontWeight = FontWeight.Medium))
        Spacer(GlanceModifier.height(14.dp))
        Week(streak, res, cell = 26.dp, gap = 5.dp)
        Spacer(GlanceModifier.height(10.dp))
        Text(message(streak, res), maxLines = 2, style = TextStyle(color = ColorProvider(Ink), fontSize = 13.sp, fontWeight = FontWeight.Medium))
        Spacer(GlanceModifier.defaultWeight())
        Row(GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(res.getString(R.string.widget_streak_best, streak.best), maxLines = 1, style = TextStyle(color = ColorProvider(Ink), fontSize = 12.sp, fontWeight = FontWeight.Bold))
            streak.nextMilestone?.let {
                Spacer(GlanceModifier.width(14.dp))
                Text(res.getString(R.string.widget_streak_next, it), maxLines = 1, style = TextStyle(color = ColorProvider(Ink), fontSize = 12.sp))
            }
        }
    }
}
