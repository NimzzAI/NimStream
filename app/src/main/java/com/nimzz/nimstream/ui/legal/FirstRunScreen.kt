package com.nimzz.nimstream.ui.legal

import com.nimzz.nimstream.ui.icons.Fa
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nimzz.nimstream.R
import com.nimzz.nimstream.data.backup.BackupWorker
import com.nimzz.nimstream.data.local.SettingsStore
import com.nimzz.nimstream.ui.settings.folderName
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Shown once on a fresh install, after the age gate: content preference, backup folder, notifications.
 * Every step can be skipped; step 3 owns the notification permission request, so it is asked once.
 */
@Composable
fun FirstRunScreen(store: SettingsStore, onFinish: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableStateOf(0) }
    val state = FirstRunState(step)
    var hideMature by rememberSaveable { mutableStateOf(true) }
    var backupFolder by rememberSaveable { mutableStateOf<String?>(null) }
    var backupFailed by rememberSaveable { mutableStateOf(false) }
    fun notifyGranted() = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    var notifications by remember { mutableStateOf(notifyGranted()) }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        // Same path as Settings: keep access across reboots or the daily worker loses the folder.
        val granted = runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }.isSuccess
        backupFailed = !granted
        if (!granted) return@rememberLauncherForActivityResult
        backupFolder = uri.toString()
        scope.launch {
            store.setBackupTree(uri.toString())
            if (store.backup.first().auto) BackupWorker.schedule(context)
        }
    }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifications = it }

    val advance: () -> Unit = {
        if (step == 0) scope.launch { store.setHideMature(hideMature) }
        if (state.isLast) onFinish() else step = state.next().step
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxSize()
                    .statusBarsPadding().navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        if (step > 0) {
                            IconButton(onClick = { step = state.back().step }) {
                                Icon(Fa.ArrowBack, stringResource(R.string.mine_back))
                            }
                        }
                    }
                    StepBar(step, FirstRunState.STEPS, Modifier.weight(1f).padding(horizontal = 8.dp))
                    TextButton(onClick = { if (state.isLast) onFinish() else step = state.next().step }) {
                        Text(stringResource(R.string.firstrun_skip))
                    }
                }
                Spacer(Modifier.height(12.dp))
                OnboardingArt(step, Modifier.fillMaxWidth().height(184.dp))
                Spacer(Modifier.height(24.dp))
                Text(
                    stringResource(listOf(R.string.firstrun_title_content, R.string.firstrun_title_backup, R.string.firstrun_title_notify)[step]),
                    style = MaterialTheme.typography.headlineMedium,
                )
                Spacer(Modifier.height(8.dp))
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when (step) {
                        0 -> {
                            Muted(stringResource(R.string.firstrun_content_desc))
                            OptionCard(
                                icon = Fa.VisibilityOff,
                                title = stringResource(R.string.mine_hide_mature),
                                body = stringResource(R.string.mine_hide_mature_desc),
                                onClick = { hideMature = !hideMature },
                            ) { Switch(checked = hideMature, onCheckedChange = null) }
                        }
                        1 -> {
                            Muted(stringResource(R.string.firstrun_backup_desc))
                            val picked = backupFolder
                            OptionCard(
                                icon = Fa.FolderOpen,
                                title = if (picked != null) stringResource(R.string.firstrun_backup_picked, folderName(context.resources, Uri.parse(picked)))
                                else stringResource(R.string.firstrun_backup_pick),
                                body = null,
                                highlighted = picked != null,
                                onClick = { pickFolder.launch(null) },
                            ) { if (picked != null) Icon(Fa.Check, null, tint = MaterialTheme.colorScheme.primary) }
                            if (backupFailed) Text(stringResource(R.string.mine_backup_folder_unusable), color = MaterialTheme.colorScheme.error)
                        }
                        else -> {
                            Muted(stringResource(R.string.firstrun_notify_desc))
                            val needsAsk = Build.VERSION.SDK_INT >= 33 && !notifications
                            OptionCard(
                                icon = Fa.NotificationsActive,
                                title = stringResource(
                                    when {
                                        Build.VERSION.SDK_INT < 33 -> R.string.firstrun_notify_not_needed
                                        notifications -> R.string.firstrun_notify_granted
                                        else -> R.string.firstrun_notify_allow
                                    },
                                ),
                                body = null,
                                highlighted = !needsAsk,
                                onClick = if (needsAsk) ({ askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) }) else null,
                            ) { if (!needsAsk) Icon(Fa.Check, null, tint = MaterialTheme.colorScheme.primary) }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(onClick = advance, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text(stringResource(if (state.isLast) R.string.firstrun_done else R.string.firstrun_next), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun Muted(text: String) =
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** Three segments, filled up to the current step. The counter text stays as the accessibility label. */
@Composable
private fun StepBar(step: Int, steps: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val label = stringResource(R.string.firstrun_step_counter, step + 1, steps)
    Row(
        modifier.semantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(steps) { i ->
            Box(
                Modifier.weight(1f).height(6.dp).clip(CircleShape)
                    .background(if (i <= step) colors.primary else colors.surfaceVariant),
            )
        }
    }
}

/** A tappable row: icon, title, optional body and a trailing control. Not tappable when [onClick] is null. */
@Composable
private fun OptionCard(
    icon: ImageVector,
    title: String,
    body: String?,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val container = if (highlighted) colors.primaryContainer else colors.surfaceContainerHigh
    val content: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(colors.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = colors.primary)
            }
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = if (highlighted) colors.onPrimaryContainer else colors.onSurface)
                if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.size(8.dp))
            trailing()
        }
    }
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = container, content = content)
    } else {
        Surface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = container, content = content)
    }
}

/** Panels as fractions of the art box: x, y, width, height, fill (0 tile, 1 raised tile, 2 accent wash, 3 accent outline). */
private val ArtLayouts: List<List<FloatArray>> = listOf(
    listOf(
        floatArrayOf(0.00f, 0.00f, 0.58f, 0.55f, 1f), floatArrayOf(0.58f, 0.00f, 0.42f, 0.30f, 0f),
        floatArrayOf(0.58f, 0.30f, 0.42f, 0.25f, 2f), floatArrayOf(0.00f, 0.55f, 0.35f, 0.45f, 0f),
        floatArrayOf(0.35f, 0.55f, 0.65f, 0.45f, 3f),
    ),
    listOf(
        floatArrayOf(0.00f, 0.00f, 0.34f, 1.00f, 1f), floatArrayOf(0.34f, 0.00f, 0.66f, 0.40f, 0f),
        floatArrayOf(0.34f, 0.40f, 0.33f, 0.60f, 2f), floatArrayOf(0.67f, 0.40f, 0.33f, 0.30f, 3f),
        floatArrayOf(0.67f, 0.70f, 0.33f, 0.30f, 0f),
    ),
    listOf(
        floatArrayOf(0.00f, 0.00f, 1.00f, 0.32f, 0f), floatArrayOf(0.00f, 0.32f, 0.45f, 0.68f, 1f),
        floatArrayOf(0.45f, 0.32f, 0.55f, 0.34f, 2f), floatArrayOf(0.45f, 0.66f, 0.27f, 0.34f, 3f),
        floatArrayOf(0.72f, 0.66f, 0.28f, 0.34f, 0f),
    ),
)

/** A manga page of panels for each step, with the step's icon in a cyan badge on top. */
@Composable
private fun OnboardingArt(step: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val icons = listOf(Fa.VisibilityOff, Fa.FolderOpen, Fa.NotificationsActive)
    Box(modifier.clip(RoundedCornerShape(28.dp)).background(colors.surfaceContainerLow), contentAlignment = Alignment.Center) {
        Crossfade(targetState = step, label = "onboarding-art", modifier = Modifier.fillMaxSize()) { s ->
            val tile = colors.surfaceContainerHigh
            val raised = colors.surfaceContainerHighest
            val accent = colors.primary
            Canvas(Modifier.fillMaxSize().padding(14.dp)) {
                val gap = 5.dp.toPx()
                val radius = CornerRadius(16.dp.toPx())
                ArtLayouts[s].forEach { p ->
                    val topLeft = Offset(p[0] * size.width + gap, p[1] * size.height + gap)
                    val panel = Size(p[2] * size.width - gap * 2, p[3] * size.height - gap * 2)
                    when (p[4].toInt()) {
                        0 -> drawRoundRect(tile, topLeft, panel, radius)
                        1 -> drawRoundRect(raised, topLeft, panel, radius)
                        2 -> drawRoundRect(accent.copy(alpha = 0.22f), topLeft, panel, radius)
                        else -> drawRoundRect(accent.copy(alpha = 0.7f), topLeft, panel, radius, style = Stroke(width = 2.dp.toPx()))
                    }
                }
            }
        }
        Box(Modifier.size(72.dp).clip(CircleShape).background(colors.primary), contentAlignment = Alignment.Center) {
            Crossfade(targetState = step, label = "onboarding-icon") { s ->
                Icon(icons[s], null, tint = colors.onPrimary, modifier = Modifier.size(34.dp))
            }
        }
    }
}
