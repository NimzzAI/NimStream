package com.nimzz.nimstream.widget

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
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
import kotlinx.coroutines.flow.first

private val Ember = Color(0xFFFF8A3D)
private val OnEmber = Color(0xFF2B1200)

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

/** The ember card: a rounded tile on Android 12+, the drawable fallback below. */
@Composable
private fun GlanceModifier.emberCard(): GlanceModifier =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        background(ColorProvider(Ember)).cornerRadius(R.dimen.widget_radius_card)
    } else {
        background(ImageProvider(R.drawable.widget_bg_streak))
    }

@Composable
private fun StreakBody(context: Context, streak: StreakState) {
    val size = LocalSize.current
    val res = localizedContext(context).resources
    Box(
        GlanceModifier.fillMaxSize().appWidgetBackground().widgetSurface()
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

/** Seven markers, oldest first: filled when that day counted. */
private fun dots(streak: StreakState): String = streak.week.joinToString(" ") { if (it) "●" else "○" }

/** 2x2: the number on the ember tile. */
@Composable
private fun Small(streak: StreakState, res: Resources) {
    Column(GlanceModifier.fillMaxSize().padding(12.dp)) {
        WidgetHeader(res.getString(R.string.widget_streak_title), fontSize = 12.sp)
        Column(GlanceModifier.fillMaxWidth().defaultWeight().emberCard().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                streak.current.toString(),
                maxLines = 1,
                style = TextStyle(color = ColorProvider(OnEmber), fontSize = 30.sp, fontWeight = FontWeight.Bold),
            )
            Text(res.getString(R.string.widget_streak_unit), maxLines = 1, style = TextStyle(color = ColorProvider(OnEmber), fontSize = 10.sp))
        }
    }
}

/** 4x2: the ember tile beside the week and the message. */
@Composable
private fun Wide(streak: StreakState, res: Resources) {
    Column(GlanceModifier.fillMaxSize().padding(12.dp)) {
        WidgetHeader(res.getString(R.string.widget_streak_title))
        Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
            Column(GlanceModifier.defaultWeight().emberCard().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    streak.current.toString(),
                    maxLines = 1,
                    style = TextStyle(color = ColorProvider(OnEmber), fontSize = 28.sp, fontWeight = FontWeight.Bold),
                )
                Text(res.getString(R.string.widget_streak_unit), maxLines = 1, style = TextStyle(color = ColorProvider(OnEmber), fontSize = 10.sp))
            }
            Spacer(GlanceModifier.width(10.dp))
            Column(GlanceModifier.defaultWeight().padding(top = 2.dp)) {
                Text(dots(streak), maxLines = 1, style = TextStyle(color = ColorProvider(Ember), fontSize = 14.sp))
                Spacer(GlanceModifier.height(4.dp))
                Text(message(streak, res), maxLines = 3, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp))
            }
        }
    }
}

/** 4x4: the tile, the week, the best run and the next milestone. */
@Composable
private fun Tall(streak: StreakState, res: Resources) {
    Column(GlanceModifier.fillMaxSize().padding(12.dp)) {
        WidgetHeader(res.getString(R.string.widget_streak_title))
        Column(GlanceModifier.fillMaxWidth().emberCard().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                streak.current.toString(),
                maxLines = 1,
                style = TextStyle(color = ColorProvider(OnEmber), fontSize = 44.sp, fontWeight = FontWeight.Bold),
            )
            Text(res.getString(R.string.widget_streak_unit), maxLines = 1, style = TextStyle(color = ColorProvider(OnEmber), fontSize = 12.sp))
        }
        Spacer(GlanceModifier.height(10.dp))
        Text(dots(streak), maxLines = 1, style = TextStyle(color = ColorProvider(Ember), fontSize = 18.sp))
        Spacer(GlanceModifier.height(6.dp))
        Text(message(streak, res), maxLines = 3, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 12.sp))
        Spacer(GlanceModifier.defaultWeight())
        Row(GlanceModifier.fillMaxWidth()) {
            Text(
                res.getString(R.string.widget_streak_best, streak.best),
                maxLines = 1,
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Bold),
            )
            streak.nextMilestone?.let {
                Spacer(GlanceModifier.width(12.dp))
                Text(
                    res.getString(R.string.widget_streak_next, it),
                    maxLines = 1,
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
                )
            }
        }
    }
}
