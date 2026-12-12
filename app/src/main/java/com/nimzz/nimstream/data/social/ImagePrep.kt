package com.nimzz.nimstream.data.social

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What a picture is for: output size in pixels and the byte cap of its storage bucket. */
enum class CropTarget(val outW: Int, val outH: Int, val maxBytes: Int) {
    /** 1:1, shown as a circle. Bucket limit in `supabase/schema.sql` is 300 KB, kept with a little margin. */
    AVATAR(384, 384, 290 * 1024),

    /** 3:1. Bucket limit is 800 KB, kept with a little margin. */
    BANNER(1200, 400, 780 * 1024),
}

/**
 * Two steps: [load] decodes the picked photo (upright, capped in size) so the user can frame it by hand,
 * then [render] cuts exactly that frame into the small JPEG that gets uploaded.
 */
object ImagePrep {
    /** Longest side of the bitmap shown in the crop screen; keeps memory around 12 MB. */
    const val PREVIEW_MAX_SIDE = 2048

    suspend fun load(resolver: ContentResolver, uri: Uri): Bitmap =
        withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            // With inJustDecodeBounds decodeStream always returns null: the size lands in [bounds], so the result must not be used as the "readable" signal.
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds); true } ?: throw IOException("unreadable")
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("not an image")

            val orientation = resolver.openInputStream(uri)?.use {
                runCatching { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }.getOrDefault(1)
            } ?: 1

            val opts = BitmapFactory.Options().apply { inSampleSize = loadSampleSize(bounds.outWidth, bounds.outHeight, PREVIEW_MAX_SIDE) }
            var src = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: throw IOException("decode failed")
            orientationMatrix(orientation)?.let { m ->
                val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
                if (rotated !== src) src.recycle()
                src = rotated
            }
            src
        }

    /**
     * Cuts the region [left],[top],[w],[h] (in [src] pixels) out of [src], scales it to the size of [target]
     * and encodes it as JPEG under the target's byte cap.
     */
    suspend fun render(src: Bitmap, left: Float, top: Float, w: Float, h: Float, target: CropTarget): ByteArray =
        withContext(Dispatchers.IO) {
            val cw = w.coerceIn(1f, src.width.toFloat())
            val ch = h.coerceIn(1f, src.height.toFloat())
            val cl = left.coerceIn(0f, src.width - cw)
            val ct = top.coerceIn(0f, src.height - ch)

            val out = Bitmap.createBitmap(target.outW, target.outH, Bitmap.Config.ARGB_8888)
            try {
                val m = Matrix().apply {
                    setRectToRect(RectF(cl, ct, cl + cw, ct + ch), RectF(0f, 0f, target.outW.toFloat(), target.outH.toFloat()), Matrix.ScaleToFit.FILL)
                }
                Canvas(out).apply {
                    drawColor(Color.WHITE) // JPEG has no alpha; transparent PNGs would otherwise turn black
                    drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
                }
                var quality = 88
                var bytes: ByteArray
                do {
                    bytes = ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
                    quality -= 8
                } while (bytes.size > target.maxBytes && quality >= 40)
                if (bytes.size > target.maxBytes) throw IOException("too large")
                bytes
            } finally {
                out.recycle()
            }
        }

    /** Power-of-two decode factor that keeps the longest side of the decoded image at or under [maxSide]. */
    internal fun loadSampleSize(srcW: Int, srcH: Int, maxSide: Int): Int {
        var s = 1
        while (maxOf(srcW, srcH) / s > maxSide) s *= 2
        return s
    }

    private fun orientationMatrix(orientation: Int): Matrix? {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> { m.setRotate(180f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.setRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> m.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.setRotate(-90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> m.setRotate(-90f)
            else -> return null
        }
        return m
    }
}
