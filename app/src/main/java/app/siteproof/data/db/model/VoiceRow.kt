package app.siteproof.data.db.model

import androidx.room.ColumnInfo

/** A voice note: its timeline entry joined with its audio file. */
data class VoiceRow(
    @ColumnInfo(name = "entry_id") val entryId: String,
    @ColumnInfo(name = "job_id") val jobId: String,
    /** Transcript, when one exists (V-1); null for now. */
    val body: String?,
    @ColumnInfo(name = "captured_at") val capturedAt: Long,
    @ColumnInfo(name = "relative_path") val relativePath: String,
    @ColumnInfo(name = "duration_ms") val durationMs: Long?,
)
