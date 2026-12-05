package app.siteproof.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A customer a job is done for. IDs are random UUID strings (safe to merge on restore). */
@Entity(
    tableName = "client",
    indices = [Index("name"), Index("deleted_at")],
)
data class ClientEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String? = null,
    val email: String? = null,
    val address: String? = null,
    val notes: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    /** Epoch millis when moved to "Recently deleted"; null when live. */
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)
