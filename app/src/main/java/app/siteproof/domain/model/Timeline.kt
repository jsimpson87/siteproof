package app.siteproof.domain.model

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One card on a job's timeline. */
sealed interface TimelineItem {
    /** When the card starts: its time label and place in the day. */
    val at: Instant
}

/** Photos taken close together, shown as one timeline card. */
data class PhotoBurst(val photos: List<Photo>) : TimelineItem {
    val startedAt: Instant get() = photos.first().capturedAt
    override val at: Instant get() = startedAt
}

/** A note or measurement card. */
data class EntryItem(val entry: JobEntry) : TimelineItem {
    override val at: Instant get() = entry.capturedAt
}

/** A voice note card. */
data class VoiceItem(val voiceNote: VoiceNote) : TimelineItem {
    override val at: Instant get() = voiceNote.capturedAt
}

/** One day of the timeline, oldest item first. */
data class TimelineDay(val date: LocalDate, val items: List<TimelineItem>) {
    val bursts: List<PhotoBurst> get() = items.filterIsInstance<PhotoBurst>()
}

/** Builds a job's timeline from its photos, notes, measurements and voice notes (pure, unit-tested). */
object JobTimeline {
    /** Photos at most this far apart (each from the one before) form one burst. */
    val DEFAULT_BURST_GAP: Duration = Duration.ofMinutes(5)

    /**
     * Sorts everything by capture time and splits it into local days in [zone],
     * oldest day first. Within a day, photos taken no more than [burstGap] after
     * the previous photo share a card, unless a note, measurement or voice note
     * was added between them: the timeline always reads in the order things
     * happened. At the same instant: photos, then notes/measurements, then voice notes.
     */
    fun build(
        photos: List<Photo>,
        entries: List<JobEntry> = emptyList(),
        zone: ZoneId,
        voiceNotes: List<VoiceNote> = emptyList(),
        burstGap: Duration = DEFAULT_BURST_GAP,
    ): List<TimelineDay> {
        val events = (
            photos.map { TimelineEvent.Shot(it) } +
                entries.map { TimelineEvent.Typed(it) } +
                voiceNotes.map { TimelineEvent.Recorded(it) }
            ).sortedBy { it.at } // stable: keeps that order at the same instant
        return events
            .groupBy { it.at.atZone(zone).toLocalDate() }
            .map { (date, dayEvents) -> TimelineDay(date, items(dayEvents, burstGap)) }
    }

    private sealed interface TimelineEvent {
        val at: Instant
        data class Shot(val photo: Photo) : TimelineEvent {
            override val at: Instant get() = photo.capturedAt
        }
        data class Typed(val entry: JobEntry) : TimelineEvent {
            override val at: Instant get() = entry.capturedAt
        }
        data class Recorded(val voiceNote: VoiceNote) : TimelineEvent {
            override val at: Instant get() = voiceNote.capturedAt
        }
    }

    private fun items(sorted: List<TimelineEvent>, gap: Duration): List<TimelineItem> {
        val result = mutableListOf<TimelineItem>()
        var burst: MutableList<Photo>? = null
        fun closeBurst() {
            burst?.let { result += PhotoBurst(it) }
            burst = null
        }
        for (event in sorted) {
            when (event) {
                is TimelineEvent.Shot -> {
                    val current = burst
                    if (current != null && Duration.between(current.last().capturedAt, event.at) <= gap) {
                        current += event.photo
                    } else {
                        closeBurst()
                        burst = mutableListOf(event.photo)
                    }
                }
                is TimelineEvent.Typed -> {
                    closeBurst()
                    result += EntryItem(event.entry)
                }
                is TimelineEvent.Recorded -> {
                    closeBurst()
                    result += VoiceItem(event.voiceNote)
                }
            }
        }
        closeBurst()
        return result
    }
}
