package app.siteproof.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import app.siteproof.data.db.entity.JobEntity
import app.siteproof.data.db.entity.JobStatus
import kotlinx.coroutines.flow.Flow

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

    @Query("SELECT COUNT(*) FROM job WHERE deleted_at IS NULL AND status = :status")
    suspend fun countByStatus(status: JobStatus): Int

    @Query("SELECT * FROM job WHERE deleted_at IS NOT NULL ORDER BY deleted_at DESC")
    fun observeRecentlyDeleted(): Flow<List<JobEntity>>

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
}
