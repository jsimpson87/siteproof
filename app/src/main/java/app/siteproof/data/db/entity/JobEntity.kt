package app.siteproof.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** One piece of work at one site. Deleting a client keeps its jobs (client_id becomes null). */
@Entity(
    tableName = "job",
    foreignKeys = [
        ForeignKey(
            entity = ClientEntity::class,
            parentColumns = ["id"],
            childColumns = ["client_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("client_id"), Index("status"), Index("updated_at"), Index("deleted_at")],
)
data class JobEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "client_id") val clientId: String? = null,
    val title: String,
    @ColumnInfo(name = "site_address") val siteAddress: String? = null,
    val status: JobStatus = JobStatus.ACTIVE,
    val notes: String? = null,
    @ColumnInfo(name = "started_at") val startedAt: Long? = null,
    @ColumnInfo(name = "completed_at") val completedAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    /** Epoch millis when moved to "Recently deleted"; null when live. */
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)
