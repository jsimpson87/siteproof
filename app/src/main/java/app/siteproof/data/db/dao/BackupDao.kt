package app.siteproof.data.db.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.siteproof.data.db.entity.ClientEntity
import app.siteproof.data.db.entity.EntryEntity
import app.siteproof.data.db.entity.JobEntity
import app.siteproof.data.db.entity.MediaEntity
import kotlinx.coroutines.flow.Flow

/** What is on this phone, as shown on the backup screen. Deleted jobs and clients are not counted. */
data class BackupTotals(
    val jobs: Int,
    val clients: Int,
    val photos: Int,
    @ColumnInfo(name = "voice_notes") val voiceNotes: Int,
    @ColumnInfo(name = "media_bytes") val mediaBytes: Long,
)

/** Whole-table reads and inserts for backup (B-1). Nothing else should use these. */
@Dao
interface BackupDao {
    @Query("SELECT * FROM client") suspend fun clients(): List<ClientEntity>
    @Query("SELECT * FROM job") suspend fun jobs(): List<JobEntity>
    @Query("SELECT * FROM entry") suspend fun entries(): List<EntryEntity>
    @Query("SELECT * FROM media") suspend fun media(): List<MediaEntity>

    @Query("SELECT id FROM client") suspend fun clientIds(): List<String>
    @Query("SELECT id FROM job") suspend fun jobIds(): List<String>
    @Query("SELECT id FROM entry") suspend fun entryIds(): List<String>
    @Query("SELECT id FROM media") suspend fun mediaIds(): List<String>
    @Query("SELECT relative_path FROM media") suspend fun mediaPaths(): List<String>

    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertClients(rows: List<ClientEntity>)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertJobs(rows: List<JobEntity>)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertEntries(rows: List<EntryEntity>)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertMedia(rows: List<MediaEntity>)

    @Query(
        "SELECT " +
            "(SELECT COUNT(*) FROM job WHERE deleted_at IS NULL) AS jobs, " +
            "(SELECT COUNT(*) FROM client WHERE deleted_at IS NULL) AS clients, " +
            "(SELECT COUNT(*) FROM media WHERE kind = 'IMAGE') AS photos, " +
            "(SELECT COUNT(*) FROM media WHERE kind = 'AUDIO') AS voice_notes, " +
            "(SELECT COALESCE(SUM(size_bytes), 0) FROM media) AS media_bytes",
    )
    fun observeTotals(): Flow<BackupTotals>
}
