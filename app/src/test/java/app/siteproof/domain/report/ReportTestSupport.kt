package app.siteproof.domain.report

import app.siteproof.domain.model.Job
import app.siteproof.domain.model.JobStatus
import java.time.Instant
import kotlin.math.ceil

/** Plain English words, as the app's string resources give them. */
object TestReportStrings : ReportStrings {
    override val overline = "WORK REPORT"
    override val jobNotesHeading = "Job notes"
    override val completed = "Completed"
    override val empty = "Nothing has been recorded on this job yet."
    override fun photos(count: Int) = if (count == 1) "1 photo" else "$count photos"
    override fun notes(count: Int) = if (count == 1) "1 note" else "$count notes"
    override fun measurements(count: Int) = if (count == 1) "1 measurement" else "$count measurements"
    override fun prepared(date: String) = "Prepared $date"
    override fun preparedBy(business: String, date: String) = "Prepared by $business, $date"
    override fun licence(number: String) = "Licence no. $number"
    override fun page(page: Int, pages: Int) = "Page $page of $pages"
}

/** Every character 5 pt wide, every line 14 pt tall: simple to reason about. */
object FixedWidthMeasurer : TextMeasurer {
    const val CHAR = 5f
    const val LINE = 14f
    override fun height(text: String, role: TextRole, width: Float): Float {
        val perLine = maxOf(1, (width / CHAR).toInt())
        return maxOf(1, ceil(text.length / perLine.toDouble()).toInt()) * LINE
    }
}

fun testJob(
    title: String = "Panel upgrade, 200 A",
    client: String? = "Rivera residence",
    address: String? = "14 Elm St",
    notes: String? = null,
    status: JobStatus = JobStatus.ACTIVE,
) = Job(
    id = "job",
    title = title,
    clientId = client?.let { "client" },
    clientName = client,
    siteAddress = address,
    notes = notes,
    status = status,
    createdAt = Instant.parse("2026-12-05T08:00:00Z"),
    startedAt = Instant.parse("2026-12-05T08:15:00Z"),
    completedAt = if (status == JobStatus.COMPLETED) Instant.parse("2026-12-06T16:00:00Z") else null,
    updatedAt = Instant.parse("2026-12-06T16:00:00Z"),
    photoCount = 0,
    noteCount = 0,
)
