package app.siteproof.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A file belonging to an entry. Files live in app-private storage; the path is
 * relative to the media root so backups can be restored on another device.
 */
@Entity(
    tableName = "media",
    foreignKeys = [
        ForeignKey(
            entity = EntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["entry_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("entry_id"), Index(value = ["relative_path"], unique = true)],
)
data class MediaEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "entry_id") val entryId: String,
    val kind: MediaKind,
    @ColumnInfo(name = "relative_path") val relativePath: String,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "width_px") val widthPx: Int? = null,
    @ColumnInfo(name = "height_px") val heightPx: Int? = null,
    @ColumnInfo(name = "duration_ms") val durationMs: Long? = null,
    /** Hex SHA-256 of the file, used to verify backups and detect corruption. */
    val sha256: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)
