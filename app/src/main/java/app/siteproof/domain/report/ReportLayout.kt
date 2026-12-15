package app.siteproof.domain.report

import java.util.Locale
import kotlin.math.min

/** Paper size in PDF points (1/72 inch). */
data class PageSize(val width: Float, val height: Float) {
    companion object {
        val A4 = PageSize(595.28f, 841.89f)
        val LETTER = PageSize(612f, 792f)

        /** Countries that use US Letter paper; everywhere else uses A4. */
        private val LETTER_COUNTRIES = setOf("US", "CA", "MX", "PR", "PH", "CL", "CO", "VE", "CR", "GT", "PA", "DO", "SV", "NI")

        fun forLocale(locale: Locale): PageSize = if (locale.country.uppercase() in LETTER_COUNTRIES) LETTER else A4
    }
}

/** How a piece of text looks; the painter maps each role to a font, size and colour. */
enum class TextRole { BUSINESS, CONTACT, OVERLINE, TITLE, SUBTITLE, META, SUMMARY, HEADING, TIME, BODY, LABEL, VALUE, CAPTION, EMPTY, FOOTER }

/** Measures wrapped text the same way it will be drawn (StaticLayout on Android; a stand-in in tests). */
fun interface TextMeasurer {
    /** Height in points of [text] drawn in [role], wrapped to [width] points. */
    fun height(text: String, role: TextRole, width: Float): Float
}

/** Something drawn on a page, positioned in points from the page's top-left corner. */
sealed interface PageElement {
    val x: Float
    val y: Float
    val width: Float
    val height: Float
}

data class TextBox(
    override val x: Float,
    override val y: Float,
    override val width: Float,
    override val height: Float,
    val text: String,
    val role: TextRole,
    /** Right-aligned (values, page numbers). */
    val alignEnd: Boolean = false,
) : PageElement

/** A photo drawn whole (never cropped) inside this box. */
data class ImageBox(
    override val x: Float,
    override val y: Float,
    override val width: Float,
    override val height: Float,
    val relativePath: String,
    /** A missing photo shows a grey box saying so; a missing logo is simply left out. */
    val showWhenMissing: Boolean = true,
) : PageElement

/** A thin divider line. */
data class RuleLine(override val x: Float, override val y: Float, override val width: Float) : PageElement {
    override val height: Float get() = 0f
}

data class ReportPage(val number: Int, val elements: List<PageElement>)

/**
 * Lays a [ReportDocument] out on pages (pure, unit-tested). Content flows
 * top to bottom; a day heading always stays with what follows it, photos
 * are kept whole and never cropped, and long notes continue on the next page.
 */
class ReportLayout(
    private val page: PageSize,
    private val measurer: TextMeasurer,
) {
    private val left = MARGIN
    private val contentWidth = page.width - 2 * MARGIN
    private val bottom = page.height - BOTTOM_MARGIN

    fun layout(document: ReportDocument): List<ReportPage> {
        val pages = mutableListOf<MutableList<PageElement>>(mutableListOf())
        var y = MARGIN

        fun newPage() {
            pages += mutableListOf<PageElement>()
            y = MARGIN
        }
        fun place(row: Row) {
            row.elements.forEach { pages.last() += it.moveTo(it.y + y) }
            y += row.height
        }
        fun fits(height: Float) = y + height <= bottom
        val atTop = { y <= MARGIN }

        header(document).forEach(::place)

        if (document.isEmpty) {
            place(textRow(document.emptyText, TextRole.EMPTY, left, contentWidth))
        }

        document.sections.filter { it.items.isNotEmpty() }.forEachIndexed { sectionIndex, section ->
            if (sectionIndex > 0) y += SECTION_GAP
            // Times sit in a column on the left; a section with no times (job notes, or times switched off) uses the full width.
            val timeColumn = if (section.items.any { it.time != null }) TIME_COLUMN else 0f
            val itemX = left + timeColumn
            val itemWidth = contentWidth - timeColumn
            val heading = textRow(section.heading, TextRole.HEADING, left, contentWidth).padded(after = HEADING_GAP)
            var headingPending = true // a heading is never left alone at the foot of a page
            section.items.forEachIndexed { itemIndex, item ->
                val rows = rows(item, itemX, itemWidth).toMutableList()
                val time = item.time
                if (time != null) {
                    val labelWidth = timeColumn - TIME_GAP
                    rows[0] = rows[0].with(TextBox(left, 0f, labelWidth, measurer.height(time, TextRole.TIME, labelWidth), time, TextRole.TIME))
                }
                if (itemIndex > 0) y += ITEM_GAP
                var index = 0
                while (index < rows.size) {
                    val row = rows[index]
                    val headingHeight = if (headingPending) heading.height else 0f
                    if (!fits(row.height + headingHeight)) {
                        val split = row.splitToFit(bottom - y - headingHeight, atTop())
                        if (split != null) {
                            if (headingPending) place(heading)
                            headingPending = false
                            place(split.first)
                            rows[index] = split.second
                            newPage()
                            continue
                        }
                        if (!atTop()) newPage()
                    }
                    if (headingPending) place(heading)
                    headingPending = false
                    place(row)
                    index++
                }
            }
        }

        val count = pages.size
        return pages.mapIndexed { i, elements ->
            val footerY = page.height - FOOTER_FROM_BOTTOM
            val number = document.pageLabel(i + 1, count)
            val numberWidth = contentWidth * 0.25f
            ReportPage(
                number = i + 1,
                elements = elements + listOf(
                    TextBox(left, footerY, contentWidth - numberWidth - TIME_GAP, measurer.height(document.footer, TextRole.FOOTER, contentWidth - numberWidth - TIME_GAP), document.footer, TextRole.FOOTER),
                    TextBox(left + contentWidth - numberWidth, footerY, numberWidth, measurer.height(number, TextRole.FOOTER, numberWidth), number, TextRole.FOOTER, alignEnd = true),
                ),
            )
        }
    }

    private fun header(document: ReportDocument): List<Row> = buildList {
        document.business?.let { add(letterhead(it).padded(after = LETTERHEAD_GAP)) }
        add(textRow(document.overline, TextRole.OVERLINE, left, contentWidth).padded(after = 6f))
        add(textRow(document.title, TextRole.TITLE, left, contentWidth).padded(after = 6f))
        document.subtitle?.let { add(textRow(it, TextRole.SUBTITLE, left, contentWidth).padded(after = 3f)) }
        add(textRow(document.meta, TextRole.META, left, contentWidth).padded(after = 3f))
        document.summary?.let { add(textRow(it, TextRole.SUMMARY, left, contentWidth)) }
        add(Row(HEADER_GAP * 2, listOf(RuleLine(left, HEADER_GAP, contentWidth))))
    }

    /** Logo on the left; the business name and contact lines on the right. */
    private fun letterhead(business: ReportBusiness): Row {
        val elements = mutableListOf<PageElement>()
        var textX = left
        var logoHeight = 0f
        business.logo?.let { logo ->
            var h = LOGO_HEIGHT
            var w = h * logo.aspectRatio
            if (w > LOGO_MAX_WIDTH) {
                w = LOGO_MAX_WIDTH
                h = w / logo.aspectRatio
            }
            elements += ImageBox(left, 0f, w, h, logo.relativePath, showWhenMissing = false)
            logoHeight = h
            textX = left + w + LOGO_GAP
        }
        val textWidth = left + contentWidth - textX
        var y = 0f
        val texts = listOfNotNull(business.name?.let { it to TextRole.BUSINESS }) + business.lines.map { it to TextRole.CONTACT }
        texts.forEachIndexed { i, (text, role) ->
            if (i > 0) y += if (i == 1 && business.name != null) 3f else 1f
            val height = measurer.height(text, role, textWidth)
            elements += TextBox(textX, y, textWidth, height, text, role, alignEnd = true)
            y += height
        }
        return Row(maxOf(logoHeight, y), elements)
    }

    private fun rows(item: ReportItem, x: Float, width: Float): List<Row> = when (item) {
        is ReportItem.Text -> item.text.split('\n').map { it.trimEnd() }.map { paragraph ->
            if (paragraph.isEmpty()) Row(PARAGRAPH_GAP, emptyList()) else textRow(paragraph, TextRole.BODY, x, width).padded(after = PARAGRAPH_GAP)
        }.dropLastWhile { it.elements.isEmpty() }.let { rows ->
            rows.mapIndexed { i, row -> if (i == rows.lastIndex) row.padded(after = -PARAGRAPH_GAP) else row }
        }.ifEmpty { listOf(Row(0f, emptyList())) }

        is ReportItem.Measurement -> {
            val labelWidth = width * 0.62f
            val valueWidth = width - labelWidth - TIME_GAP
            val label = TextBox(x, 0f, labelWidth, measurer.height(item.label, TextRole.LABEL, labelWidth), item.label, TextRole.LABEL)
            val value = TextBox(x + labelWidth + TIME_GAP, 0f, valueWidth, measurer.height(item.value, TextRole.VALUE, valueWidth), item.value, TextRole.VALUE, alignEnd = true)
            listOf(Row(maxOf(label.height, value.height), listOf(label, value)))
        }

        is ReportItem.Photos -> item.photos.chunked(2).mapIndexed { i, pair ->
            photoRow(pair, x, width).let { if (i > 0) it.padded(before = PHOTO_GAP) else it }
        }
    }

    /** One or two photos side by side, the same height, as wide as the column allows. */
    private fun photoRow(photos: List<ReportPhoto>, x: Float, width: Float): Row {
        val gaps = PHOTO_GAP * (photos.size - 1)
        val cap = if (photos.size == 1) MAX_SINGLE_PHOTO_HEIGHT else MAX_PAIR_PHOTO_HEIGHT
        val height = min((width - gaps) / photos.sumOf { it.aspectRatio.toDouble() }.toFloat(), cap)
        val elements = mutableListOf<PageElement>()
        var captionHeight = 0f
        var cursor = x
        photos.forEach { photo ->
            val w = height * photo.aspectRatio
            elements += ImageBox(cursor, 0f, w, height, photo.relativePath)
            photo.caption?.let {
                val box = TextBox(cursor, height + CAPTION_GAP, w, measurer.height(it, TextRole.CAPTION, w), it, TextRole.CAPTION)
                captionHeight = maxOf(captionHeight, CAPTION_GAP + box.height)
                elements += box
            }
            cursor += w + PHOTO_GAP
        }
        return Row(height + captionHeight, elements)
    }

    private fun textRow(text: String, role: TextRole, x: Float, width: Float): Row {
        val height = measurer.height(text, role, width)
        return Row(height, listOf(TextBox(x, 0f, width, height, text, role)), splittable = role == TextRole.BODY)
    }

    /** A strip of the page, laid out from its own top (y = 0), placed whole unless [splittable]. */
    private inner class Row(
        val height: Float,
        val elements: List<PageElement>,
        val splittable: Boolean = false,
        private val after: Float = 0f,
    ) {
        fun padded(before: Float = 0f, after: Float = 0f): Row =
            Row(height + before + after, elements.map { it.moveTo(it.y + before) }, splittable, this.after + after)

        fun with(extra: PageElement): Row = Row(maxOf(height, extra.y + extra.height), elements + extra, splittable, after)

        /**
         * Splits a long paragraph so its first part fills [space]: always when it
         * could never fit on a page, otherwise only when at least a quarter of the
         * page is left (moving it to the next page would leave a large gap).
         */
        fun splitToFit(space: Float, atTop: Boolean): Pair<Row, Row>? {
            if (!splittable) return null
            val box = elements.filterIsInstance<TextBox>().singleOrNull { it.role == TextRole.BODY } ?: return null
            val tooTallForAnyPage = height > bottom - MARGIN
            if (!tooTallForAnyPage && (atTop || space < (bottom - MARGIN) / 4)) return null
            val words = box.text.split(' ')
            var lo = 0
            var hi = words.size - 1
            while (lo < hi) { // most words whose text still fits
                val mid = (lo + hi + 1) / 2
                if (measurer.height(words.take(mid).joinToString(" "), box.role, box.width) <= space) lo = mid else hi = mid - 1
            }
            if (lo == 0) return null
            val others = elements - box
            val firstText = words.take(lo).joinToString(" ")
            val restText = words.drop(lo).joinToString(" ")
            val firstHeight = measurer.height(firstText, box.role, box.width)
            val restHeight = measurer.height(restText, box.role, box.width)
            val first = Row(maxOf(firstHeight, others.maxOfOrNull { it.y + it.height } ?: 0f), others + box.copy(height = firstHeight, text = firstText))
            val rest = Row(restHeight + after, listOf(box.copy(y = 0f, height = restHeight, text = restText)), splittable = true, after = after)
            return first to rest
        }
    }

    private fun PageElement.moveTo(newY: Float): PageElement = when (this) {
        is TextBox -> copy(y = newY)
        is ImageBox -> copy(y = newY)
        is RuleLine -> copy(y = newY)
    }

    companion object {
        const val MARGIN = 48f
        const val LOGO_HEIGHT = 44f
        const val LOGO_MAX_WIDTH = 160f
        const val LOGO_GAP = 16f
        const val LETTERHEAD_GAP = 22f
        const val BOTTOM_MARGIN = 64f
        const val FOOTER_FROM_BOTTOM = 36f
        const val TIME_COLUMN = 56f
        const val TIME_GAP = 8f
        const val HEADER_GAP = 14f
        const val HEADING_GAP = 8f
        const val SECTION_GAP = 18f
        const val ITEM_GAP = 12f
        const val PARAGRAPH_GAP = 5f
        const val PHOTO_GAP = 6f
        const val CAPTION_GAP = 3f
        const val MAX_SINGLE_PHOTO_HEIGHT = 300f
        const val MAX_PAIR_PHOTO_HEIGHT = 240f
    }
}
