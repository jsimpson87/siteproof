package app.siteproof.data.db.model

import androidx.room.ColumnInfo
import androidx.room.Embedded
import app.siteproof.data.db.entity.JobEntity
import app.siteproof.data.db.entity.JobStatus

/** Query result: a job with its client's name and timeline counts. */
data class JobWithCounts(
    @Embedded val job: JobEntity,
    @ColumnInfo(name = "client_name") val clientName: String?,
    @ColumnInfo(name = "photo_count") val photoCount: Int,
    @ColumnInfo(name = "note_count") val noteCount: Int,
)

/** Query result: number of live jobs with a status. */
data class StatusCount(
    val status: JobStatus,
    val count: Int,
)
