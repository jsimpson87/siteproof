package app.siteproof.domain.model

import java.time.Instant

/** Lifecycle of a job. */
enum class JobStatus { ACTIVE, COMPLETED, ARCHIVED }

/** A job as the app presents it (no database types). */
data class Job(
    val id: String,
    val title: String,
    val clientId: String?,
    /** Null when there is no client or it was deleted. */
    val clientName: String?,
    val siteAddress: String?,
    val notes: String?,
    val status: JobStatus,
    val createdAt: Instant,
    val startedAt: Instant?,
    val completedAt: Instant?,
    val updatedAt: Instant,
    val photoCount: Int,
    /** Notes, voice notes and measurements. */
    val noteCount: Int,
)
