package app.siteproof.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One item on a job's timeline.
 *
 * - PHOTO: caption = optional caption; media rows hold the image(s).
 * - NOTE: body = note text.
 * - VOICE: media row holds the audio; body = transcript when available.
 * - MEASUREMENT: caption = label (e.g. "Window width"), body = value as entered.
 */
@Entity(
    tableName = "entry",
    foreignKeys = [
        ForeignKey(
            entity = JobEntity::class,
            parentColumns = ["id"],
            childColumns = ["job_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("job_id"), Index(value = ["job_id", "captured_at"])],
)
data class EntryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "job_id") val jobId: String,
    val type: EntryType,
    val caption: String? = null,
    val body: String? = null,
    /** When the user captured it on site (epoch millis, UTC). Timeline order. */
    @ColumnInfo(name = "captured_at") val capturedAt: Long,
    /** Include in generated client reports. */
    @ColumnInfo(name = "include_in_report") val includeInReport: Boolean = true,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)
