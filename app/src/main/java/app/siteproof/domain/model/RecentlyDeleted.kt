package app.siteproof.domain.model

import java.time.Duration
import java.time.Instant

/** How long a deleted job stays in "Recently deleted" before it is removed for good (D-1). */
val RECENTLY_DELETED_RETENTION: Duration = Duration.ofDays(30)

/** A job in "Recently deleted". */
data class DeletedJob(
    val job: Job,
    val deletedAt: Instant,
) {
    /** When it will be removed for good. */
    val removedAt: Instant get() = deletedAt + RECENTLY_DELETED_RETENTION

    /**
     * Whole days left before removal, counted up (so a job removed in 2 hours
     * shows 1 day, and one deleted just now shows 30); 0 once it is due.
     */
    fun daysLeft(now: Instant): Int {
        val left = Duration.between(now, removedAt)
        if (left.isNegative || left.isZero) return 0
        val days = left.toDays()
        return (if (left == Duration.ofDays(days)) days else days + 1).toInt()
    }
}
