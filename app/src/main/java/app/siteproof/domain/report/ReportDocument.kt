package app.siteproof.domain.report

import app.siteproof.domain.model.BusinessProfile
import app.siteproof.domain.model.EntryItem
import app.siteproof.domain.model.Job
import app.siteproof.domain.model.JobEntry
import app.siteproof.domain.model.JobStatus
import app.siteproof.domain.model.JobTimeline
import app.siteproof.domain.model.Measurement
import app.siteproof.domain.model.Note
import app.siteproof.domain.model.Photo
import app.siteproof.domain.model.PhotoBurst
import app.siteproof.domain.model.VoiceItem
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** What the user chose on the report screen. */
data class ReportOptions(
    val includePhotos: Boolean = true,
    val showTimes: Boolean = true,
)

/**
 * A client report's content, already in words: what goes on the pages,
 * before it is laid out. Voice recordings are never included (a PDF cannot
 * play them); their transcripts will be, once V-1 exists.
 */
data class ReportDocument(
    val overline: String,
    val title: String,
    /** Client and site address, either may be missing. */
    val subtitle: String?,
    /** Dates the work covers, and "Completed" when it is. */
    val meta: String,
    /** "12 photos · 3 notes · 1 measurement", or null when there is nothing. */
    val summary: String?,
    val sections: List<ReportSection>,
    /** Shown when no section has anything in it. */
    val emptyText: String,
    /** Left part of every page's footer. */
    val footer: String,
    /** Right part of every page's footer, from page number and page count. */
    val pageLabel: (page: Int, pages: Int) -> String,
    /** The tradesperson's business, at the top of the first page (S-1); null when no profile is set up. */
    val business: ReportBusiness? = null,
) {
    val isEmpty: Boolean get() = sections.all { it.items.isEmpty() }
}

/** A heading (a day, or "Job notes") and what happened under it. */
data class ReportSection(val heading: String, val items: List<ReportItem>)

sealed interface ReportItem {
    /** Time label shown beside the item, or null when times are hidden. */
    val time: String?

    data class Text(override val time: String?, val text: String) : ReportItem
    data class Measurement(override val time: String?, val label: String, val value: String) : ReportItem
    data class Photos(override val time: String?, val photos: List<ReportPhoto>) : ReportItem
}

/** Letterhead: the business name, its contact lines and its logo, each optional. */
data class ReportBusiness(val name: String?, val lines: List<String>, val logo: ReportLogo?)

/** A business logo stored in the media folder, and its shape (width / height). */
data class ReportLogo(val relativePath: String, val aspectRatio: Float)

/** One photo in a report: where it is stored, its shape (width / height) and its caption. */
data class ReportPhoto(val relativePath: String, val aspectRatio: Float, val caption: String?)

/** The words a report needs, from the app's string resources (plain values in tests). */
interface ReportStrings {
    val overline: String
    val jobNotesHeading: String
    val completed: String
    val empty: String
    fun photos(count: Int): String
    fun notes(count: Int): String
    fun measurements(count: Int): String
    fun prepared(date: String): String
    /** "Prepared by Rivera Electric, 5 Dec 2026". */
    fun preparedBy(business: String, date: String): String
    /** "Licence no. EC-12345". */
    fun licence(number: String): String
    fun page(page: Int, pages: Int): String
}

/** Turns a job and what was recorded on it into a [ReportDocument] (pure, unit-tested). */
object ReportBuilder {

    fun build(
        job: Job,
        photos: List<Photo>,
        entries: List<JobEntry>,
        options: ReportOptions,
        strings: ReportStrings,
        now: Instant,
        zone: ZoneId,
        locale: Locale,
        business: BusinessProfile = BusinessProfile(),
    ): ReportDocument {
        val included = if (options.includePhotos) photos else emptyList()
        val days = JobTimeline.build(included, entries, zone)
        val time = { at: Instant -> if (options.showTimes) timeLabel(at, zone, locale) else null }

        val sections = buildList {
            job.notes?.trim()?.takeIf { it.isNotEmpty() }?.let {
                add(ReportSection(strings.jobNotesHeading, listOf(ReportItem.Text(null, it))))
            }
            days.forEach { day ->
                val items = day.items.mapNotNull { item ->
                    when (item) {
                        is PhotoBurst -> ReportItem.Photos(time(item.at), item.photos.map(::reportPhoto))
                        is EntryItem -> when (val e = item.entry) {
                            is Note -> ReportItem.Text(time(e.capturedAt), e.text)
                            is Measurement -> ReportItem.Measurement(time(e.capturedAt), e.label, e.value)
                        }
                        is VoiceItem -> null
                    }
                }
                if (items.isNotEmpty()) add(ReportSection(dayHeading(day.date, locale), items))
            }
        }

        val notes = entries.count { it is Note }
        val measurements = entries.count { it is Measurement }
        val summary = listOfNotNull(
            included.size.takeIf { it > 0 }?.let(strings::photos),
            notes.takeIf { it > 0 }?.let(strings::notes),
            measurements.takeIf { it > 0 }?.let(strings::measurements),
        ).joinToString(SEPARATOR).ifEmpty { null }

        val captured = included.map { it.capturedAt } + entries.map { it.capturedAt }
        val first = (captured.minOrNull() ?: job.startedAt ?: job.createdAt).atZone(zone).toLocalDate()
        val last = (captured.maxOrNull() ?: job.completedAt ?: first.atStartOfDay(zone).toInstant()).atZone(zone).toLocalDate()
        val meta = listOfNotNull(
            dateRange(first, maxOf(first, last), locale),
            strings.completed.takeIf { job.status == JobStatus.COMPLETED },
        ).joinToString(SEPARATOR)

        val letterhead = letterhead(business, strings)
        val preparedOn = date(now.atZone(zone).toLocalDate(), locale)
        val prepared = letterhead?.name?.let { strings.preparedBy(it, preparedOn) } ?: strings.prepared(preparedOn)

        return ReportDocument(
            overline = strings.overline,
            title = job.title,
            subtitle = listOfNotNull(job.clientName, job.siteAddress).filter { it.isNotBlank() }.joinToString(SEPARATOR).ifEmpty { null },
            meta = meta,
            summary = summary,
            sections = sections,
            emptyText = strings.empty,
            footer = job.title + SEPARATOR + prepared,
            pageLabel = strings::page,
            business = letterhead,
        )
    }

    /** The letterhead for [profile], or null when nothing is set up. */
    fun letterhead(profile: BusinessProfile, strings: ReportStrings): ReportBusiness? {
        if (profile.isEmpty) return null
        val d = profile.details.normalized()
        val lines = listOfNotNull(
            d.address.replace("\n", ", ").ifEmpty { null },
            listOf(d.phone, d.email).filter { it.isNotEmpty() }.joinToString(SEPARATOR).ifEmpty { null },
            d.licenceNumber.ifEmpty { null }?.let(strings::licence),
        )
        return ReportBusiness(
            name = d.name.ifEmpty { null },
            lines = lines,
            logo = profile.logoPath?.let { ReportLogo(it, profile.logoAspect) },
        )
    }

    /** Short local time, e.g. "08:22" or "8:22 AM". */
    fun timeLabel(at: Instant, zone: ZoneId, locale: Locale): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(at.atZone(zone))

    /** "Friday, 5 December 2026" (in the locale's words). */
    fun dayHeading(date: LocalDate, locale: Locale): String =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale).format(date)

    /** "5 Dec 2026", or "5 Dec 2026 – 7 Dec 2026" for work over several days. */
    fun dateRange(first: LocalDate, last: LocalDate, locale: Locale): String =
        if (first == last) date(first, locale) else date(first, locale) + " – " + date(last, locale)

    private fun date(date: LocalDate, locale: Locale): String =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(date)

    private fun reportPhoto(photo: Photo): ReportPhoto {
        val w = photo.widthPx
        val h = photo.heightPx
        val ratio = if (w != null && h != null && w > 0 && h > 0) w.toFloat() / h else DEFAULT_ASPECT
        return ReportPhoto(photo.relativePath, ratio.coerceIn(MIN_ASPECT, MAX_ASPECT), photo.caption?.takeIf { it.isNotBlank() })
    }

    private const val SEPARATOR = " · "
    private const val DEFAULT_ASPECT = 4f / 3f

    /** Very long panoramas or slivers are drawn letterboxed within these shapes. */
    const val MIN_ASPECT = 0.5f
    const val MAX_ASPECT = 3f
}
