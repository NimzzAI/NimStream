package com.nimzz.nimstream.data.social

import kotlin.math.max
import kotlin.math.min

/** Where the image sits inside the crop frame: [scale] screen pixels per image pixel, [tx]/[ty] = image top-left in frame coordinates. */
data class CropTransform(val scale: Float, val tx: Float, val ty: Float)

/**
 * Pure maths of the manual crop screen. The image must always cover the whole frame, so the transform is
 * clamped after every gesture: no empty edges and no zooming out past "cover".
 */
object CropMath {
    const val MAX_ZOOM = 8f

    /** Smallest scale at which an [iw]x[ih] image still covers an [fw]x[fh] frame. */
    fun minScale(iw: Float, ih: Float, fw: Float, fh: Float): Float = max(fw / iw, fh / ih)

    /** Image centred in the frame at the cover scale. */
    fun initial(iw: Float, ih: Float, fw: Float, fh: Float): CropTransform {
        val s = minScale(iw, ih, fw, fh)
        return CropTransform(s, (fw - iw * s) / 2f, (fh - ih * s) / 2f)
    }

    fun clamp(t: CropTransform, iw: Float, ih: Float, fw: Float, fh: Float): CropTransform {
        val lo = minScale(iw, ih, fw, fh)
        val s = t.scale.coerceIn(lo, lo * MAX_ZOOM)
        // min(..., 0f) guards against a tiny positive value from float rounding, which would make the range empty.
        val tx = t.tx.coerceIn(min(fw - iw * s, 0f), 0f)
        val ty = t.ty.coerceIn(min(fh - ih * s, 0f), 0f)
        return CropTransform(s, tx, ty)
    }

    /** One gesture step: zoom by [zoom] around ([cx],[cy]) (frame coordinates), then pan by ([panX],[panY]). */
    fun apply(t: CropTransform, cx: Float, cy: Float, panX: Float, panY: Float, zoom: Float, iw: Float, ih: Float, fw: Float, fh: Float): CropTransform {
        val lo = minScale(iw, ih, fw, fh)
        val s = (t.scale * zoom).coerceIn(lo, lo * MAX_ZOOM)
        val k = s / t.scale
        return clamp(CropTransform(s, cx - (cx - t.tx) * k + panX, cy - (cy - t.ty) * k + panY), iw, ih, fw, fh)
    }

    /** The part of the image inside the frame, in image pixels: left, top, width, height. */
    fun rect(t: CropTransform, fw: Float, fh: Float): FloatArray =
        floatArrayOf(-t.tx / t.scale, -t.ty / t.scale, fw / t.scale, fh / t.scale)
}
