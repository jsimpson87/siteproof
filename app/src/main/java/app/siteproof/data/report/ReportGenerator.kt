package app.siteproof.data.report

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import app.siteproof.data.files.PhotoLoader
import app.siteproof.domain.report.ImageBox
import app.siteproof.domain.report.PageSize
import app.siteproof.domain.report.ReportDocument
import app.siteproof.domain.report.ReportLayout
import app.siteproof.domain.report.ReportPage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.util.UUID
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

/** A finished report file, ready to preview, share or save. */
data class GeneratedReport(
    val file: File,
    val pageSize: PageSize,
    val pages: List<ReportPage>,
) {
    val pageCount: Int get() = pages.size
    val sizeBytes: Long get() = file.length()
}

/**
 * Lays out, previews and writes client reports. Files go to a cache folder
 * (they can always be made again from the job) and are shared from there;
 * reports more than a day old are cleared out each time a new one is made.
 */
class ReportGenerator(
    private val style: ReportStyle,
    private val photoLoader: PhotoLoader,
    private val output: PdfOutput,
    private val outDir: File,
    private val clock: Clock,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val painter = ReportPainter(style)

    fun layout(document: ReportDocument, size: PageSize): List<ReportPage> = ReportLayout(size, style).layout(document)

    /**
     * Writes [document] as a PDF named [fileName].
     * @throws IOException if it could not be written; nothing is left behind.
     */
    suspend fun write(document: ReportDocument, size: PageSize, fileName: String, missingPhotoText: String): GeneratedReport =
        withContext(io) {
            clearOld()
            val pages = layout(document, size)
            val folder = File(outDir, UUID.randomUUID().toString())
            if (!folder.mkdirs()) throw IOException("Could not create $folder")
            val target = File(folder, fileName)
            val temp = File(folder, "$fileName.part")
            try {
                output.start(size).use { sink ->
                    pages.forEach { page ->
                        coroutineContext.ensureActive()
                        val photos = decode(page, PDF_PIXELS_PER_POINT)
                        try {
                            sink.addPage { canvas -> painter.draw(canvas, page, photos, missingPhotoText) }
                        } finally {
                            photos.values.forEach { it?.let(::release) }
                        }
                    }
                    temp.outputStream().use { out ->
                        sink.writeTo(out)
                        out.fd.sync()
                    }
                }
                if (!temp.renameTo(target)) throw IOException("Could not move report into place")
                GeneratedReport(target, size, pages)
            } catch (e: Throwable) {
                folder.deleteRecursively()
                throw e
            }
        }

    /** One page drawn [widthPx] wide, for the preview on the report screen. */
    suspend fun preview(page: ReportPage, size: PageSize, widthPx: Int, missingPhotoText: String): Bitmap = withContext(io) {
        val scale = widthPx / size.width
        val photos = decode(page, scale)
        try {
            createBitmap(widthPx, (size.height * scale).roundToInt()).also { bitmap ->
                val canvas = Canvas(bitmap)
                canvas.drawColor(Color.WHITE)
                canvas.scale(scale, scale)
                painter.draw(canvas, page, photos, missingPhotoText)
            }
        } finally {
            photos.values.forEach { it?.let(::release) }
        }
    }

    /** Deletes the cached report folder of [report]. */
    fun discard(report: GeneratedReport) {
        report.file.parentFile?.takeIf { it.parentFile == outDir }?.deleteRecursively()
    }

    private suspend fun decode(page: ReportPage, pixelsPerPoint: Float): Map<String, Bitmap?> =
        page.elements.filterIsInstance<ImageBox>().associate { box ->
            val target = ReportPainter.pixelsFor(maxOf(box.width, box.height), pixelsPerPoint)
            val loaded = photoLoader.load(box.relativePath, target)
            box.relativePath to loaded?.let { scaledCopy(it, target) }
        }

    /**
     * The loader decodes at up to twice the size asked for (and keeps that in
     * its cache), so each page gets its own copy at exactly the size needed:
     * that keeps the PDF small and lets the copy be released after the page.
     */
    private fun scaledCopy(bitmap: Bitmap, longSide: Int): Bitmap {
        val scale = longSide.toFloat() / maxOf(bitmap.width, bitmap.height)
        val w = (bitmap.width * minOf(scale, 1f)).roundToInt().coerceAtLeast(1)
        val h = (bitmap.height * minOf(scale, 1f)).roundToInt().coerceAtLeast(1)
        return bitmap.scale(w, h, filter = true).let { if (it === bitmap) bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false) else it }
    }

    private fun release(bitmap: Bitmap) = bitmap.recycle()

    private fun clearOld() {
        val cutoff = clock.millis() - MAX_AGE.toMillis()
        outDir.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.deleteRecursively() }
    }

    companion object {
        /** About 115 dpi: sharp on screen and in print at report sizes, without making huge files. */
        const val PDF_PIXELS_PER_POINT = 1.6f
        private val MAX_AGE: Duration = Duration.ofDays(1)
    }
}
