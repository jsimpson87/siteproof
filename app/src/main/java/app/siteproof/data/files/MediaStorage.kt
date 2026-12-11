package app.siteproof.data.files

import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import app.siteproof.domain.model.InvalidPhotoException
import java.io.File
import java.io.IOException
import java.security.DigestInputStream
import java.security.MessageDigest

/** What [MediaStorage.store] wrote. */
data class StoredFile(val relativePath: String, val sizeBytes: Long, val sha256: String)

/** Pixel size of an image as displayed, i.e. with its EXIF rotation applied. */
data class ImageSize(val width: Int, val height: Int)

/**
 * The app-private folder holding photos (and later audio and reports). Files
 * are addressed by a path relative to [root] so backups restore on any phone.
 * Paths are checked so a stored or restored path can never point outside it.
 */
class MediaStorage(val root: File) {

    /** The file for [relativePath]. @throws IllegalArgumentException for unsafe paths. */
    fun resolve(relativePath: String): File {
        require(isSafe(relativePath)) { "Unsafe media path: $relativePath" }
        return File(root, relativePath)
    }

    /**
     * Copies [source] to [relativePath], computing its SHA-256 on the way. The
     * copy is written to a temporary file and renamed into place, so a failure
     * (e.g. a full disk) never leaves a half-written file under the final name.
     * @throws IOException if it could not be written; nothing is left behind.
     */
    fun store(source: File, relativePath: String): StoredFile {
        val target = resolve(relativePath)
        val parent = target.parentFile ?: throw IOException("No folder for $relativePath")
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("Could not create $parent")
        if (target.exists()) throw IOException("$relativePath already exists")
        val temp = File(parent, target.name + PART_SUFFIX)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            DigestInputStream(source.inputStream().buffered(), digest).use { input ->
                temp.outputStream().use { output ->
                    input.copyTo(output)
                    output.fd.sync() // on disk before the database says it exists
                }
            }
            if (!temp.renameTo(target)) throw IOException("Could not move photo into place")
            return StoredFile(relativePath, target.length(), digest.digest().toHex())
        } catch (e: IOException) {
            temp.delete()
            throw e
        }
    }

    /** Deletes the file if present; true if it is gone afterwards. */
    fun delete(relativePath: String): Boolean {
        val file = resolve(relativePath)
        return !file.exists() || file.delete()
    }

    /**
     * Reads the size of an image file without loading its pixels.
     * @throws InvalidPhotoException if it is not an image Android can read.
     */
    fun imageSize(file: File): ImageSize {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) throw InvalidPhotoException("Not a readable image")
        val quarterTurn = rotationDegrees(file) % 180 != 0
        return if (quarterTurn) ImageSize(options.outHeight, options.outWidth) else ImageSize(options.outWidth, options.outHeight)
    }

    companion object {
        private const val PART_SUFFIX = ".part"
        private val SEGMENT = Regex("^[A-Za-z0-9_][A-Za-z0-9_.-]*$")

        /** Relative, forward slashes, no empty, "." or ".." segments, no hidden or odd characters. */
        fun isSafe(relativePath: String): Boolean =
            relativePath.isNotEmpty() &&
                relativePath.length <= 255 &&
                relativePath.split('/').all { SEGMENT.matches(it) && it != "." && it != ".." }

        /** Clockwise rotation the camera recorded in the file's EXIF data (0 if none or unreadable). */
        fun rotationDegrees(file: File): Int = try {
            ExifInterface(file).rotationDegrees
        } catch (_: IOException) {
            0
        }

        private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
    }
}
