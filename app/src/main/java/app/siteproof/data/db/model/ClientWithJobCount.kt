package app.siteproof.data.db.model

import androidx.room.ColumnInfo
import androidx.room.Embedded
import app.siteproof.data.db.entity.ClientEntity

/** Query result: a client with the number of live jobs linked to it. */
data class ClientWithJobCount(
    @Embedded val client: ClientEntity,
    @ColumnInfo(name = "job_count") val jobCount: Int,
)
