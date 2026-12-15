package app.siteproof.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import app.siteproof.data.db.entity.JobEntity
import app.siteproof.data.db.entity.JobStatus
import app.siteproof.data.db.model.JobWithCounts
import app.siteproof.data.db.model.StatusCount
import kotlinx.coroutines.flow.Flow

private const val SELECT_WITH_COUNTS =
    "SELECT job.*, client.name AS client_name, " +
        "(SELECT COUNT(*) FROM entry WHERE entry.job_id = job.id AND entry.type = 'PHOTO') AS photo_count, " +
        "(SELECT COUNT(*) FROM entry WHERE entry.job_id = job.id AND entry.type != 'PHOTO') AS note_count " +
        "FROM job LEFT JOIN client ON client.id = job.client_id"

@Dao
interface JobDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(job: JobEntity)

    @Update
    suspend fun update(job: JobEntity): Int

    @Query("SELECT * FROM job WHERE id = :id")
    suspend fun getById(id: String): JobEntity?

    @Query("SELECT * FROM job WHERE id = :id")
    fun observeById(id: String): Flow<JobEntity?>

    /** Live (not deleted) jobs with the given status, most recently updated first. */
    @Query(
        "SELECT * FROM job WHERE deleted_at IS NULL AND status = :status " +
            "ORDER BY updated_at DESC",
    )
    fun observeByStatus(status: JobStatus): Flow<List<JobEntity>>

    /** Live jobs with a status plus client name and counts, most recently updated first. */
    @Query("$SELECT_WITH_COUNTS WHERE job.deleted_at IS NULL AND job.status = :status ORDER BY job.updated_at DESC")
    fun observeWithCountsByStatus(status: JobStatus): Flow<List<JobWithCounts>>

    @Query("$SELECT_WITH_COUNTS WHERE job.id = :id AND job.deleted_at IS NULL")
    fun observeWithCounts(id: String): Flow<JobWithCounts?>

    @Query("SELECT status, COUNT(*) AS count FROM job WHERE deleted_at IS NULL GROUP BY status")
    fun observeStatusCounts(): Flow<List<StatusCount>>

    @Query(
        "UPDATE job SET title = :title, client_id = :clientId, site_address = :siteAddress, notes = :notes, " +
            "updated_at = :updatedAt WHERE id = :id AND deleted_at IS NULL",
    )
    suspend fun updateDetails(
        id: String,
        title: String,
        clientId: String?,
        siteAddress: String?,
        notes: String?,
        updatedAt: Long,
    ): Int

    @Query(
        "UPDATE job SET status = :status, completed_at = :completedAt, updated_at = :updatedAt " +
            "WHERE id = :id AND deleted_at IS NULL",
    )
    suspend fun updateStatus(id: String, status: JobStatus, completedAt: Long?, updatedAt: Long): Int

    /** Marks a live job as changed now (e.g. a photo was added) so it rises in the list. */
    @Query("UPDATE job SET updated_at = :updatedAt WHERE id = :id AND deleted_at IS NULL")
    suspend fun touch(id: String, updatedAt: Long): Int

    @Query("SELECT COUNT(*) FROM job WHERE deleted_at IS NULL AND status = :status")
    suspend fun countByStatus(status: JobStatus): Int

    @Query("SELECT * FROM job WHERE deleted_at IS NOT NULL ORDER BY deleted_at DESC")
    fun observeRecentlyDeleted(): Flow<List<JobEntity>>

    /** Jobs in "Recently deleted" with client name and counts, most recently deleted first. */
    @Query("$SELECT_WITH_COUNTS WHERE job.deleted_at IS NOT NULL ORDER BY job.deleted_at DESC")
    fun observeDeletedWithCounts(): Flow<List<JobWithCounts>>

    @Query("SELECT COUNT(*) FROM job WHERE deleted_at IS NOT NULL")
    fun observeDeletedCount(): Flow<Int>

    @Query("SELECT id FROM job WHERE deleted_at IS NOT NULL")
    suspend fun deletedIds(): List<String>

    @Query("UPDATE job SET deleted_at = :deletedAt, updated_at = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: String, deletedAt: Long): Int

    @Query("UPDATE job SET deleted_at = NULL, updated_at = :restoredAt WHERE id = :id")
    suspend fun restore(id: String, restoredAt: Long): Int

    /** Permanent removal; entries, media rows and reports cascade. Files must be removed separately. */
    @Query("DELETE FROM job WHERE id = :id")
    suspend fun deletePermanently(id: String): Int

    /** Jobs in "Recently deleted" longer than the retention period. */
    @Query("SELECT id FROM job WHERE deleted_at IS NOT NULL AND deleted_at < :cutoff")
    suspend fun idsDeletedBefore(cutoff: Long): List<String>

    /** Distinct site addresses of live jobs, most recently used first. */
    @Query(
        "SELECT site_address FROM job WHERE deleted_at IS NULL AND site_address IS NOT NULL " +
            "AND site_address != '' GROUP BY site_address ORDER BY MAX(updated_at) DESC LIMIT :limit",
    )
    fun observeRecentAddresses(limit: Int): Flow<List<String>>
}
