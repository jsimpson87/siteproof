package app.siteproof.data.report

import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import app.siteproof.domain.report.PageSize
import java.io.Closeable
import java.io.OutputStream
import kotlin.math.roundToInt

/**
 * Makes PDF files. Behind an interface because the platform's PdfDocument is
 * native code that does not run in local (Robolectric) tests; tests use a
 * stand-in that draws the same pages into images.
 */
fun interface PdfOutput {
    fun start(size: PageSize): PdfSink
}

interface PdfSink : Closeable {
    /** Adds a page and lets [draw] paint it, in PDF points from the top-left corner. */
    fun addPage(draw: (Canvas) -> Unit)
    fun writeTo(out: OutputStream)
}

/** The platform PDF writer (android.graphics.pdf.PdfDocument): no library, works on every supported Android version. */
object AndroidPdfOutput : PdfOutput {
    override fun start(size: PageSize): PdfSink = object : PdfSink {
        private val document = PdfDocument()
        private var pages = 0

        override fun addPage(draw: (Canvas) -> Unit) {
            pages++
            val info = PdfDocument.PageInfo.Builder(size.width.roundToInt(), size.height.roundToInt(), pages).create()
            val page = document.startPage(info)
            try {
                draw(page.canvas)
            } finally {
                document.finishPage(page)
            }
        }

        override fun writeTo(out: OutputStream) = document.writeTo(out)

        override fun close() = document.close()
    }
}
