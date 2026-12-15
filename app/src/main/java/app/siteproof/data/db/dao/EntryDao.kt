package app.siteproof.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import app.siteproof.data.db.entity.EntryEntity
import app.siteproof.data.db.entity.MediaEntity
import app.siteproof.data.db.model.EntryWithMedia
import kotlinx.coroutines.flow.Flow

@Dao
interface EntryDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entry: EntryEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMedia(media: MediaEntity)

    /** Inserts an entry and its media atomically: either all rows are saved or none. */
    @Transaction
    suspend fun insertWithMedia(entry: EntryEntity, media: List<MediaEntity>) {
        insert(entry)
        media.forEach { insertMedia(it) }
    }

    @Update
    suspend fun update(entry: EntryEntity): Int

    @Query("SELECT * FROM entry WHERE job_id = :jobId ORDER BY captured_at ASC, created_at ASC")
    fun observeForJob(jobId: String): Flow<List<EntryEntity>>

    @Query("SELECT * FROM media WHERE entry_id = :entryId")
    suspend fun mediaForEntry(entryId: String): List<MediaEntity>

    @Query(
        "SELECT media.* FROM media INNER JOIN entry ON media.entry_id = entry.id " +
            "WHERE entry.job_id = :jobId",
    )
    suspend fun mediaForJob(jobId: String): List<MediaEntity>

    /** A job's timeline with each entry's files, oldest first. */
    @Transaction
    @Query("SELECT * FROM entry WHERE job_id = :jobId ORDER BY captured_at ASC, created_at ASC")
    fun observeWithMediaForJob(jobId: String): Flow<List<EntryWithMedia>>

    @Query("SELECT * FROM entry WHERE id = :id")
    suspend fun getById(id: String): EntryEntity?

    @Query("SELECT * FROM media WHERE id = :id")
    suspend fun getMedia(id: String): MediaEntity?

    @Query("SELECT COUNT(*) FROM media WHERE entry_id = :entryId")
    suspend fun mediaCount(entryId: String): Int

    @Query("DELETE FROM media WHERE id = :id")
    suspend fun deleteMedia(id: String): Int

    @Query("UPDATE entry SET updated_at = :updatedAt WHERE id = :id")
    suspend fun touch(id: String, updatedAt: Long): Int

    /** Distinct measurement labels, most recently used first. */
    @Query(
        "SELECT caption FROM entry WHERE type = 'MEASUREMENT' AND caption IS NOT NULL AND caption != '' " +
            "GROUP BY caption ORDER BY MAX(updated_at) DESC LIMIT :limit",
    )
    suspend fun recentMeasurementLabels(limit: Int): List<String>

    @Query("DELETE FROM entry WHERE id = :id")
    suspend fun delete(id: String): Int
}
