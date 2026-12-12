package com.nimzz.nimstream.ui.social

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nimzz.nimstream.R
import com.nimzz.nimstream.data.social.CropMath
import com.nimzz.nimstream.data.social.CropTarget
import com.nimzz.nimstream.ui.icons.Fa
import kotlin.math.roundToInt

/**
 * Full-screen manual crop: drag to move, pinch to zoom, the picture always fills the frame.
 * [onConfirm] gets left, top, width, height in pixels of the bitmap (see [CropMath.rect]).
 */
@Composable
internal fun CropDialog(request: CropRequest, onConfirm: (FloatArray) -> Unit, onCancel: () -> Unit) {
    val target = request.target
    val bitmap = request.bitmap
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val iw = bitmap.width.toFloat()
    val ih = bitmap.height.toFloat()
    val round = target == CropTarget.AVATAR
    val scrim = Color.Black.copy(alpha = 0.66f)
    val density = LocalDensity.current
    val pad = with(density) { 20.dp.toPx() }
    val topBar = with(density) { 84.dp.toPx() }
    val bottomBar = with(density) { 112.dp.toPx() }
    val stroke = with(density) { 2.dp.toPx() }

    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            val boxW = constraints.maxWidth.toFloat()
            val boxH = constraints.maxHeight.toFloat()
            val aspect = target.outW.toFloat() / target.outH
            var fw = boxW - 2 * pad
            var fh = fw / aspect
            val availH = boxH - topBar - bottomBar
            if (fh > availH) { fh = availH; fw = fh * aspect }
            val ox = (boxW - fw) / 2f
            val oy = topBar + (availH - fh) / 2f

            var t by remember(bitmap, fw, fh) { mutableStateOf(CropMath.initial(iw, ih, fw, fh)) }

            Canvas(
                Modifier.fillMaxSize().pointerInput(bitmap, fw, fh) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        t = CropMath.apply(t, centroid.x - ox, centroid.y - oy, pan.x, pan.y, zoom, iw, ih, fw, fh)
                    }
                },
            ) {
                drawImage(
                    image,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(bitmap.width, bitmap.height),
                    dstOffset = IntOffset((ox + t.tx).roundToInt(), (oy + t.ty).roundToInt()),
                    dstSize = IntSize((iw * t.scale).roundToInt(), (ih * t.scale).roundToInt()),
                    filterQuality = FilterQuality.Medium,
                )
                val frame = Rect(ox, oy, ox + fw, oy + fh)
                val hole = Path().apply { if (round) addOval(frame) else addRect(frame) }
                val shade = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(0f, 0f, size.width, size.height))
                    addPath(hole)
                }
                drawPath(shade, scrim)
                drawPath(hole, Color.White, style = Stroke(stroke))
            }

            Column(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(if (round) R.string.crop_title_avatar else R.string.crop_title_banner),
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    stringResource(R.string.crop_hint),
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(Fa.Close, null, Modifier.size(18.dp), tint = Color.White)
                    Text(stringResource(R.string.crop_cancel), Modifier.padding(start = 8.dp), color = Color.White, maxLines = 1)
                }
                Button(onClick = { onConfirm(CropMath.rect(t, fw, fh)) }, modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(Fa.Check, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.crop_confirm), Modifier.padding(start = 8.dp), fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}
