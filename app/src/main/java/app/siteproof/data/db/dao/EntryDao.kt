package app.siteproof.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import app.siteproof.data.db.entity.EntryEntity
import app.siteproof.data.db.entity.MediaEntity
import app.siteproof.data.db.model.PhotoRow
import app.siteproof.data.db.model.VoiceRow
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

    /** A job's photos (one row per image), oldest first: the timeline order. */
    @Query(
        "SELECT entry.id AS entry_id, entry.job_id, entry.caption, entry.captured_at, " +
            "media.relative_path, media.width_px, media.height_px " +
            "FROM entry INNER JOIN media ON media.entry_id = entry.id " +
            "WHERE entry.job_id = :jobId AND entry.type = 'PHOTO' AND media.kind = 'IMAGE' " +
            "ORDER BY entry.captured_at ASC, entry.created_at ASC, media.created_at ASC",
    )
    fun observePhotos(jobId: String): Flow<List<PhotoRow>>

    /** A job's voice notes (one row per recording), oldest first. */
    @Query(
        "SELECT entry.id AS entry_id, entry.job_id, entry.body, entry.captured_at, " +
            "media.relative_path, media.duration_ms " +
            "FROM entry INNER JOIN media ON media.entry_id = entry.id " +
            "WHERE entry.job_id = :jobId AND entry.type = 'VOICE' AND media.kind = 'AUDIO' " +
            "ORDER BY entry.captured_at ASC, entry.created_at ASC, media.created_at ASC",
    )
    fun observeVoiceNotes(jobId: String): Flow<List<VoiceRow>>

    /** A job's notes and measurements, oldest first. */
    @Query(
        "SELECT * FROM entry WHERE job_id = :jobId AND type IN ('NOTE', 'MEASUREMENT') " +
            "ORDER BY captured_at ASC, created_at ASC",
    )
    fun observeTyped(jobId: String): Flow<List<EntryEntity>>

    @Query("SELECT * FROM entry WHERE id = :id")
    suspend fun getById(id: String): EntryEntity?

    @Query("SELECT * FROM media WHERE entry_id = :entryId")
    suspend fun mediaForEntry(entryId: String): List<MediaEntity>

    @Query(
        "SELECT media.* FROM media INNER JOIN entry ON media.entry_id = entry.id " +
            "WHERE entry.job_id = :jobId",
    )
    suspend fun mediaForJob(jobId: String): List<MediaEntity>

    @Query("DELETE FROM entry WHERE id = :id")
    suspend fun delete(id: String): Int
}
