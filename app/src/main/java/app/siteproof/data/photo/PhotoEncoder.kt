package app.siteproof.data.photo

import android.graphics.Bitmap
import android.graphics.Matrix
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/** A photo ready to store: JPEG bytes and the size of the upright image. */
class EncodedPhoto(val jpeg: ByteArray, val widthPx: Int, val heightPx: Int)

/**
 * Turns a camera frame into the stored JPEG: rotated upright, scaled down so
 * the long side is at most [MAX_EDGE_PX], re-encoded at [JPEG_QUALITY].
 * Re-encoding from pixels means the file carries no EXIF at all: no GPS
 * position, no device details.
 */
object PhotoEncoder {
    /** Enough to read a serial plate across a room; about 1 MB per photo. */
    const val MAX_EDGE_PX = 3000
    const val JPEG_QUALITY = 88

    /** Upright output size for a [width]×[height] frame turned by [rotationDegrees]. */
    fun targetSize(width: Int, height: Int, rotationDegrees: Int, maxEdge: Int = MAX_EDGE_PX): Pair<Int, Int> {
        require(width > 0 && height > 0) { "Empty image" }
        val quarterTurn = ((rotationDegrees % 360) + 360) % 180 == 90
        val (w, h) = if (quarterTurn) height to width else width to height
        val scale = minOf(1f, maxEdge.toFloat() / max(w, h))
        return max(1, (w * scale).roundToInt()) to max(1, (h * scale).roundToInt())
    }

    fun encode(source: Bitmap, rotationDegrees: Int, maxEdge: Int = MAX_EDGE_PX): EncodedPhoto {
        val (targetW, targetH) = targetSize(source.width, source.height, rotationDegrees, maxEdge)
        val quarterTurn = ((rotationDegrees % 360) + 360) % 180 == 90
        val scale = if (quarterTurn) targetW.toFloat() / source.height else targetW.toFloat() / source.width
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(rotationDegrees.toFloat())
        }
        val upright = if (rotationDegrees % 360 == 0 && scale == 1f) {
            source
        } else {
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        }
        try {
            val out = ByteArrayOutputStream(512 * 1024)
            check(upright.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) { "JPEG encoding failed" }
            return EncodedPhoto(out.toByteArray(), upright.width, upright.height)
        } finally {
            if (upright !== source) upright.recycle()
        }
    }
}
