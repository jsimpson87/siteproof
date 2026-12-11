package app.siteproof.domain.model

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A photo on a job's timeline, as the app presents it (no database types). */
data class Photo(
    /** The timeline entry's id; also identifies the photo. */
    val id: String,
    val jobId: String,
    /** Path of the image under the app's media folder. */
    val relativePath: String,
    val capturedAt: Instant,
    /** Size as displayed (camera rotation already applied); null if unknown. */
    val widthPx: Int?,
    val heightPx: Int?,
    val caption: String?,
)

/** Photos taken close together, shown as one timeline card. */
data class PhotoBurst(val photos: List<Photo>) {
    val startedAt: Instant get() = photos.first().capturedAt
}

/** One day of the timeline, oldest burst first. */
data class TimelineDay(val date: LocalDate, val bursts: List<PhotoBurst>)

/** Thrown when an operation targets a photo that does not exist (any more). */
class PhotoNotFoundException(id: String) : NoSuchElementException("Photo $id not found")

/** Thrown when a file handed to the photo store is not a readable image. */
class InvalidPhotoException(message: String) : IllegalArgumentException(message)

/** Groups photos into days and bursts for the job timeline (pure, unit-tested). */
object PhotoTimeline {
    /** Photos at most this far apart (each from the one before) form one burst. */
    val DEFAULT_BURST_GAP: Duration = Duration.ofMinutes(5)

    /**
     * Sorts [photos] by capture time, splits them into local days in [zone]
     * (oldest day first) and, within a day, into bursts of photos taken no more
     * than [burstGap] after the previous one.
     */
    fun build(photos: List<Photo>, zone: ZoneId, burstGap: Duration = DEFAULT_BURST_GAP): List<TimelineDay> =
        photos.sortedBy { it.capturedAt }
            .groupBy { it.capturedAt.atZone(zone).toLocalDate() }
            .map { (date, dayPhotos) -> TimelineDay(date, bursts(dayPhotos, burstGap)) }

    private fun bursts(sorted: List<Photo>, gap: Duration): List<PhotoBurst> {
        val result = mutableListOf<MutableList<Photo>>()
        for (photo in sorted) {
            val current = result.lastOrNull()
            if (current != null && Duration.between(current.last().capturedAt, photo.capturedAt) <= gap) {
                current += photo
            } else {
                result += mutableListOf(photo)
            }
        }
        return result.map { PhotoBurst(it) }
    }
}
