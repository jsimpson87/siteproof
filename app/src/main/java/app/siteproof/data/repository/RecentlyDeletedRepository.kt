package app.siteproof.data.repository

import androidx.room.withTransaction
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.db.model.JobWithCounts
import app.siteproof.data.files.MediaStorage
import app.siteproof.domain.model.DeletedJob
import app.siteproof.domain.model.Job
import app.siteproof.domain.model.JobNotFoundException
import app.siteproof.domain.model.JobStatus
import app.siteproof.domain.model.RECENTLY_DELETED_RETENTION
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Instant

/** "Recently deleted" (D-1): restoring deleted jobs, or removing them and their files for good. */
interface RecentlyDeletedRepository {
    /** Deleted jobs, most recently deleted first. */
    fun observeJobs(): Flow<List<DeletedJob>>

    fun observeCount(): Flow<Int>

    /** Puts a deleted job back where it was (same status). @throws JobNotFoundException */
    suspend fun restore(jobId: String)

    /**
     * Removes a deleted job for good: its entries, photos and voice notes, rows
     * and files. Live jobs are refused. @throws JobNotFoundException
     */
    suspend fun deleteForever(jobId: String)

    /** Removes every job in "Recently deleted" for good; returns how many. */
    suspend fun deleteAllForever(): Int

    /** Removes jobs deleted more than 30 days ago; returns how many. */
    suspend fun purgeExpired(): Int
}

class RoomRecentlyDeletedRepository(
    private val db: SiteproofDatabase,
    private val storage: MediaStorage,
    private val clock: Clock,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : RecentlyDeletedRepository {

    private val dao get() = db.jobDao()

    override fun observeJobs(): Flow<List<DeletedJob>> =
        dao.observeDeletedWithCounts().map { rows -> rows.mapNotNull { it.toDeletedJob() } }

    override fun observeCount(): Flow<Int> = dao.observeDeletedCount().distinctUntilChanged()

    override suspend fun restore(jobId: String) {
        val restored = db.withTransaction {
            val job = dao.getById(jobId)?.takeIf { it.deletedAt != null } ?: throw JobNotFoundException(jobId)
            dao.restore(job.id, clock.millis())
        }
        if (restored == 0) throw JobNotFoundException(jobId)
    }

    override suspend fun deleteForever(jobId: String) = withContext(io) {
        val media = db.withTransaction {
            // Checked inside the transaction: the job may have been restored meanwhile.
            dao.getById(jobId)?.takeIf { it.deletedAt != null } ?: throw JobNotFoundException(jobId)
            val media = db.entryDao().mediaForJob(jobId)
            dao.deletePermanently(jobId) // entries, media rows and reports cascade
            media
        }
        // Files go after the rows: if this fails, unused files remain (harmless), never
        // a job pointing at missing photos. The job's folders also catch any leftovers.
        media.forEach { runCatching { storage.delete(it.relativePath) } }
        JOB_FOLDERS.forEach { folder -> runCatching { storage.deleteFolder("$folder/$jobId") } }
        Unit
    }

    override suspend fun deleteAllForever(): Int = withContext(io) {
        dao.deletedIds().count { id -> runCatching { deleteForever(id) }.isSuccess }
    }

    override suspend fun purgeExpired(): Int = withContext(io) {
        val cutoff = clock.instant().minus(RECENTLY_DELETED_RETENTION).toEpochMilli()
        dao.idsDeletedBefore(cutoff).count { id -> runCatching { deleteForever(id) }.isSuccess }
    }

    private fun JobWithCounts.toDeletedJob(): DeletedJob? {
        val deletedAt = job.deletedAt ?: return null
        return DeletedJob(
            job = Job(
                id = job.id,
                title = job.title,
                clientId = job.clientId,
                clientName = clientName,
                siteAddress = job.siteAddress,
                notes = job.notes,
                status = JobStatus.valueOf(job.status.name),
                createdAt = Instant.ofEpochMilli(job.createdAt),
                startedAt = job.startedAt?.let(Instant::ofEpochMilli),
                completedAt = job.completedAt?.let(Instant::ofEpochMilli),
                updatedAt = Instant.ofEpochMilli(job.updatedAt),
                photoCount = photoCount,
                noteCount = noteCount,
            ),
            deletedAt = Instant.ofEpochMilli(deletedAt),
        )
    }

    private companion object {
        /** Per-job media folders (see PhotoRepository.photoPath and VoiceRepository.voicePath). */
        val JOB_FOLDERS = listOf("photos", "voice")
    }
}
