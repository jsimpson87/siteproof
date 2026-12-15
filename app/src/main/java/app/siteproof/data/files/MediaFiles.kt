package app.siteproof.data.files

import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Size and checksum of a file just written. */
data class WrittenFile(val sizeBytes: Long, val sha256: String)

/**
 * App-private media storage. Every path the app stores is relative to [root]
 * (e.g. `photos/<jobId>/<mediaId>.jpg`) so a backup restores on any device.
 */
class MediaFiles(val root: File) {

    /** The file for a stored relative path. Refuses paths that would leave [root]. */
    fun fileFor(relativePath: String): File {
        require(isSafeRelativePath(relativePath)) { "Unsafe media path: $relativePath" }
        return File(root, relativePath)
    }

    /**
     * Writes [bytes] atomically: to a temporary file first, then renamed into
     * place, so a crash never leaves a half-written photo under its real name.
     */
    @Throws(IOException::class)
    fun write(relativePath: String, bytes: ByteArray): WrittenFile {
        val target = fileFor(relativePath)
        val dir = target.parentFile ?: throw IOException("No parent for $relativePath")
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Cannot create $dir")
        val temp = File(dir, "${target.name}.tmp")
        try {
            temp.outputStream().use { out ->
                out.write(bytes)
                out.fd.sync()
            }
            if (!temp.renameTo(target)) throw IOException("Cannot move photo into place: $relativePath")
        } catch (e: IOException) {
            temp.delete()
            throw e
        }
        return WrittenFile(bytes.size.toLong(), sha256Hex(bytes))
    }

    /** Deletes a stored file; true if it is gone afterwards (missing counts as gone). */
    fun delete(relativePath: String): Boolean {
        val file = fileFor(relativePath)
        return !file.exists() || file.delete()
    }

    companion object {
        /** Relative, no `..` segments, no backslashes or empty segments. */
        fun isSafeRelativePath(path: String): Boolean {
            if (path.isEmpty() || path.startsWith("/") || '\\' in path || '\u0000' in path) return false
            return path.split('/').none { it.isEmpty() || it == "." || it == ".." }
        }

        fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
