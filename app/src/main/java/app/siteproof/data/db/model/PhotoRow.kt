package app.siteproof.data.db.model

import androidx.room.ColumnInfo

/** Query result: one photo on a job's timeline (an entry and its image file). */
data class PhotoRow(
    @ColumnInfo(name = "entry_id") val entryId: String,
    @ColumnInfo(name = "job_id") val jobId: String,
    val caption: String?,
    @ColumnInfo(name = "captured_at") val capturedAt: Long,
    @ColumnInfo(name = "relative_path") val relativePath: String,
    @ColumnInfo(name = "width_px") val widthPx: Int?,
    @ColumnInfo(name = "height_px") val heightPx: Int?,
)
