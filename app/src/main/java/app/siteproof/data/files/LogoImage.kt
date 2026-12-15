package app.siteproof.data.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import kotlin.math.roundToInt

/** Why a chosen picture could not be used as a logo. */
enum class LogoProblem {
    /** Not a picture Android can read. */
    NOT_AN_IMAGE,

    /** Larger than [LogoImage.MAX_INPUT_BYTES]. */
    TOO_LARGE,

    /** The file could not be read or the logo could not be saved. */
    UNREADABLE,
}

class LogoException(val problem: LogoProblem, cause: Throwable? = null) : IOException(problem.name, cause)

/** A logo ready to store: PNG bytes (transparency kept) and its shape. */
class PreparedLogo(val png: ByteArray, val width: Int, val height: Int) {
    val aspect: Float get() = width.toFloat() / height
}

/**
 * Turns a picture the user chose into a small upright PNG. A logo is drawn
 * about 2 cm tall on a report, so [MAX_SIDE] pixels is plenty and keeps it small.
 */
object LogoImage {
    const val MAX_SIDE = 600
    const val MAX_INPUT_BYTES = 25L * 1024 * 1024

    /** @throws LogoException when [input] cannot be used. */
    fun prepare(input: InputStream): PreparedLogo {
        val bytes = readLimited(input)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw LogoException(LogoProblem.NOT_AN_IMAGE)
        val options = BitmapFactory.Options().apply {
            inSampleSize = PhotoLoader.sampleSize(maxOf(bounds.outWidth, bounds.outHeight), MAX_SIDE)
        }
        val decoded = try {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        } catch (e: OutOfMemoryError) {
            throw LogoException(LogoProblem.TOO_LARGE, e)
        } ?: throw LogoException(LogoProblem.NOT_AN_IMAGE)

        val upright = rotate(decoded, rotationDegrees(bytes))
        val scaled = scaleDown(upright)
        try {
            val out = ByteArrayOutputStream()
            if (!scaled.compress(Bitmap.CompressFormat.PNG, 100, out)) throw LogoException(LogoProblem.UNREADABLE)
            return PreparedLogo(out.toByteArray(), scaled.width, scaled.height)
        } finally {
            scaled.recycle()
            if (upright !== scaled) upright.recycle()
            if (decoded !== upright) decoded.recycle()
        }
    }

    private fun readLimited(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        try {
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_INPUT_BYTES) throw LogoException(LogoProblem.TOO_LARGE)
                out.write(buffer, 0, read)
            }
        } catch (e: LogoException) {
            throw e
        } catch (e: IOException) {
            throw LogoException(LogoProblem.UNREADABLE, e)
        }
        return out.toByteArray()
    }

    private fun rotationDegrees(bytes: ByteArray): Int = try {
        ExifInterface(ByteArrayInputStream(bytes)).rotationDegrees
    } catch (_: Exception) {
        0
    }

    private fun rotate(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDown(bitmap: Bitmap): Bitmap {
        val long = maxOf(bitmap.width, bitmap.height)
        if (long <= MAX_SIDE) return bitmap
        val scale = MAX_SIDE.toFloat() / long
        val w = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val h = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return bitmap.scale(w, h, filter = true)
    }
}
