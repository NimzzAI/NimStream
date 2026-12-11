package com.nimzz.nimstream.data.social

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Turns a picked photo into the small JPEG that gets uploaded: centre-cropped, scaled, under the bucket limit. */
object ImagePrep {
    const val AVATAR_SIZE = 384
    const val BANNER_W = 1200
    const val BANNER_H = 400

    /** Limits mirror the storage buckets in `supabase/schema.sql` (300 KB and 800 KB) with a little margin. */
    const val AVATAR_MAX_BYTES = 290 * 1024
    const val BANNER_MAX_BYTES = 780 * 1024

    suspend fun avatar(resolver: ContentResolver, uri: Uri): ByteArray =
        prepare(resolver, uri, AVATAR_SIZE, AVATAR_SIZE, AVATAR_MAX_BYTES)

    suspend fun banner(resolver: ContentResolver, uri: Uri): ByteArray =
        prepare(resolver, uri, BANNER_W, BANNER_H, BANNER_MAX_BYTES)

    private suspend fun prepare(resolver: ContentResolver, uri: Uri, outW: Int, outH: Int, maxBytes: Int): ByteArray =
        withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: throw IOException("unreadable")
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("not an image")

            val orientation = resolver.openInputStream(uri)?.use {
                runCatching { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }.getOrDefault(1)
            } ?: 1

            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, outW, outH) }
            var src = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: throw IOException("decode failed")
            orientationMatrix(orientation)?.let { m ->
                val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
                if (rotated !== src) src.recycle()
                src = rotated
            }

            val crop = cropRect(src.width, src.height, outW, outH)
            val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            Canvas(out).apply {
                drawColor(Color.WHITE) // JPEG has no alpha; transparent PNGs would otherwise turn black
                drawBitmap(src, Rect(crop[0], crop[1], crop[0] + crop[2], crop[1] + crop[3]), Rect(0, 0, outW, outH), Paint(Paint.FILTER_BITMAP_FLAG))
            }
            src.recycle()

            try {
                var quality = 88
                var bytes: ByteArray
                do {
                    bytes = ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
                    quality -= 8
                } while (bytes.size > maxBytes && quality >= 40)
                if (bytes.size > maxBytes) throw IOException("too large")
                bytes
            } finally {
                out.recycle()
            }
        }

    /** Power-of-two decode factor that keeps the decoded image at least as large as the target in both axes. */
    internal fun sampleSize(srcW: Int, srcH: Int, outW: Int, outH: Int): Int {
        var s = 1
        while (srcW / (s * 2) >= outW && srcH / (s * 2) >= outH) s *= 2
        return s
    }

    /** The centred region of a [srcW]x[srcH] image with the aspect ratio of [outW]x[outH]: left, top, width, height. */
    internal fun cropRect(srcW: Int, srcH: Int, outW: Int, outH: Int): IntArray {
        val targetAspect = outW.toFloat() / outH
        val srcAspect = srcW.toFloat() / srcH
        return if (srcAspect > targetAspect) {
            val w = (srcH * targetAspect).toInt().coerceIn(1, srcW)
            intArrayOf((srcW - w) / 2, 0, w, srcH)
        } else {
            val h = (srcW / targetAspect).toInt().coerceIn(1, srcH)
            intArrayOf(0, (srcH - h) / 2, srcW, h)
        }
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
