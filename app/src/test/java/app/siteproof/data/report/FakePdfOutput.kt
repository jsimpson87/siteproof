package app.siteproof.data.report

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import app.siteproof.domain.report.PageSize
import java.io.IOException
import java.io.OutputStream
import kotlin.math.roundToInt

/**
 * Stands in for the platform PDF writer, which is native code that local tests
 * cannot run. Each page is drawn with the real painter into an image at
 * [scale], so drawing is exercised; the "PDF" written is a short text file
 * naming the page count. Counts photos drawn and documents written.
 */
class FakePdfOutput(private val scale: Float = 1f) : PdfOutput {
    @Volatile var failWith: IOException? = null
    @Volatile var documents = 0
        private set
    @Volatile var lastPages: List<Bitmap> = emptyList()
        private set
    /** Photos drawn on each page of the last document. */
    @Volatile var lastPhotosPerPage: List<Int> = emptyList()
        private set

    override fun start(size: PageSize): PdfSink = object : PdfSink {
        private val pages = mutableListOf<Bitmap>()
        private val photos = mutableListOf<Int>()

        override fun addPage(draw: (Canvas) -> Unit) {
            failWith?.let { throw it }
            val bitmap = Bitmap.createBitmap((size.width * scale).roundToInt(), (size.height * scale).roundToInt(), Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(android.graphics.Color.WHITE)
            val canvas = CountingCanvas(bitmap).apply { scale(this@FakePdfOutput.scale, this@FakePdfOutput.scale) }
            draw(canvas)
            pages += bitmap
            photos += canvas.bitmaps
        }

        override fun writeTo(out: OutputStream) {
            out.write("%PDF-fake pages=${pages.size}\n".toByteArray())
        }

        override fun close() {
            documents++
            lastPages = pages.toList()
            lastPhotosPerPage = photos.toList()
        }
    }

    private class CountingCanvas(bitmap: Bitmap) : Canvas(bitmap) {
        var bitmaps = 0
        override fun drawBitmap(bitmap: Bitmap, src: Rect?, dst: RectF, paint: Paint?) {
            bitmaps++
            super.drawBitmap(bitmap, src, dst, paint)
        }
    }
}
