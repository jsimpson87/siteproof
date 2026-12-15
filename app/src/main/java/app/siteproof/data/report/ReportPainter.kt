package app.siteproof.data.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.FontRes
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.withTranslation
import app.siteproof.R
import app.siteproof.domain.report.ImageBox
import app.siteproof.domain.report.ReportPage
import app.siteproof.domain.report.RuleLine
import app.siteproof.domain.report.TextBox
import app.siteproof.domain.report.TextMeasurer
import app.siteproof.domain.report.TextRole
import kotlin.math.ceil
import kotlin.math.max

/**
 * Fonts, sizes and colours of a client report, in PDF points. Reports are
 * always light (they are printed and forwarded), whatever the app's theme.
 * Measuring and drawing share one definition, so the layout matches the page.
 */
class ReportStyle(context: Context) : TextMeasurer {

    private val regular = font(context, R.font.inter_regular)
    private val medium = font(context, R.font.inter_medium)
    private val semibold = font(context, R.font.inter_semibold)
    private val display = font(context, R.font.inter_tight_bold)

    private val paints: Map<TextRole, Pair<TextPaint, Float>> = TextRole.entries.associateWith { role ->
        val (typeface, size, color) = when (role) {
            TextRole.BUSINESS -> Triple(semibold, 12f, INK)
            TextRole.CONTACT -> Triple(regular, 8.5f, INK_SECONDARY)
            TextRole.OVERLINE -> Triple(semibold, 8f, COPPER)
            TextRole.TITLE -> Triple(display, 22f, INK)
            TextRole.SUBTITLE -> Triple(regular, 11f, INK_SECONDARY)
            TextRole.META -> Triple(regular, 10f, INK_META)
            TextRole.SUMMARY -> Triple(medium, 10f, INK_SECONDARY)
            TextRole.HEADING -> Triple(semibold, 11f, INK)
            TextRole.TIME -> Triple(semibold, 9.5f, INK_SECONDARY)
            TextRole.BODY -> Triple(regular, 10.5f, INK)
            TextRole.LABEL -> Triple(regular, 10.5f, INK)
            TextRole.VALUE -> Triple(semibold, 10.5f, INK)
            TextRole.CAPTION -> Triple(regular, 9f, INK_META)
            TextRole.EMPTY -> Triple(regular, 11f, INK_META)
            TextRole.FOOTER -> Triple(regular, 8f, INK_META)
        }
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = size
            this.color = color
            if (role == TextRole.OVERLINE) letterSpacing = 0.08f
        }
        paint to if (role == TextRole.BODY) BODY_LINE_SPACING else 1.15f
    }

    override fun height(text: String, role: TextRole, width: Float): Float =
        staticLayout(text, role, width, alignEnd = false).height.toFloat()

    fun staticLayout(text: String, role: TextRole, width: Float, alignEnd: Boolean): StaticLayout {
        val (paint, spacing) = paints.getValue(role)
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, max(1, width.toInt()))
            .setAlignment(if (alignEnd) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, spacing)
            .setIncludePad(false)
            .build()
    }

    private fun font(context: Context, @FontRes id: Int): Typeface =
        runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: Typeface.DEFAULT

    companion object {
        const val INK = 0xFF16181B.toInt()
        const val INK_SECONDARY = 0xFF57534D.toInt()
        const val INK_META = 0xFF6B665F.toInt()
        const val COPPER = 0xFFB4470F.toInt()
        const val RULE = 0xFFE4E0D9.toInt()
        const val MISSING_FILL = 0xFFEFECE7.toInt()
        private const val BODY_LINE_SPACING = 1.3f
    }
}

/** Draws a laid-out [ReportPage] on a canvas measured in PDF points. */
class ReportPainter(private val style: ReportStyle) {

    private val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ReportStyle.RULE
        strokeWidth = 0.75f
    }
    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val missingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ReportStyle.MISSING_FILL }

    /**
     * Draws [page]. [photos] holds each photo decoded for this page; a missing
     * or unreadable one is drawn as a plain grey box with [missingText].
     */
    fun draw(canvas: Canvas, page: ReportPage, photos: Map<String, Bitmap?>, missingText: String) {
        page.elements.forEach { element ->
            when (element) {
                is RuleLine -> canvas.drawLine(element.x, element.y, element.x + element.width, element.y, rulePaint)
                is TextBox -> drawText(canvas, element.text, element.role, element.x, element.y, element.width, element.alignEnd)
                is ImageBox -> {
                    val box = RectF(element.x, element.y, element.x + element.width, element.y + element.height)
                    val bitmap = photos[element.relativePath]
                    if (bitmap != null) {
                        canvas.drawBitmap(bitmap, null, fitInside(bitmap, box), imagePaint)
                    } else if (element.showWhenMissing) {
                        canvas.drawRect(box, missingPaint)
                        val text = style.staticLayout(missingText, TextRole.CAPTION, box.width() - 16f, alignEnd = false)
                        drawText(canvas, missingText, TextRole.CAPTION, box.left + 8f, box.centerY() - text.height / 2f, box.width() - 16f, false)
                    }
                }
            }
        }
    }

    private fun drawText(canvas: Canvas, text: String, role: TextRole, x: Float, y: Float, width: Float, alignEnd: Boolean) {
        val layout = style.staticLayout(text, role, width, alignEnd)
        canvas.withTranslation(x, y) { layout.draw(this) }
    }

    companion object {
        /** The largest rectangle with the bitmap's shape centred inside [box]: photos are never cropped. */
        fun fitInside(bitmap: Bitmap, box: RectF): RectF {
            val scale = minOf(box.width() / bitmap.width, box.height() / bitmap.height)
            val w = bitmap.width * scale
            val h = bitmap.height * scale
            return RectF(box.centerX() - w / 2f, box.centerY() - h / 2f, box.centerX() + w / 2f, box.centerY() + h / 2f)
        }

        /** Pixels to decode for a photo drawn [points] long at [pixelsPerPoint]. */
        fun pixelsFor(points: Float, pixelsPerPoint: Float): Int = ceil(points * pixelsPerPoint).toInt().coerceAtLeast(1)
    }
}
