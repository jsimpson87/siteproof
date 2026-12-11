package app.siteproof.data.repository

import androidx.room.withTransaction
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.db.entity.EntryEntity
import app.siteproof.data.db.entity.EntryType
import app.siteproof.data.db.entity.MediaEntity
import app.siteproof.data.db.entity.MediaKind
import app.siteproof.data.db.model.PhotoRow
import app.siteproof.data.files.MediaStorage
import app.siteproof.domain.model.JobNotFoundException
import app.siteproof.domain.model.Photo
import app.siteproof.domain.model.PhotoNotFoundException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Clock
import java.time.Instant
import java.util.UUID

/** Job photos: the only way the UI reads, adds or removes them. */
interface PhotoRepository {
    /** A job's photos, oldest first. */
    fun observePhotos(jobId: String): Flow<List<Photo>>

    /**
     * Adds the JPEG at [source] (just taken by the camera) to the job's timeline.
     * The file is copied into app storage and [source] is deleted whether or not
     * this succeeds. Returns the new photo's id.
     * @throws JobNotFoundException if the job does not exist or was deleted.
     * @throws app.siteproof.domain.model.InvalidPhotoException if it is not a readable image.
     * @throws java.io.IOException if it could not be stored (e.g. the phone is full).
     */
    suspend fun addPhoto(jobId: String, source: File, capturedAt: Instant? = null): String

    /** Permanently deletes a photo and its file. @throws PhotoNotFoundException */
    suspend fun delete(photoId: String)
}

class RoomPhotoRepository(
    private val db: SiteproofDatabase,
    private val storage: MediaStorage,
    private val clock: Clock,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : PhotoRepository {

    override fun observePhotos(jobId: String): Flow<List<Photo>> =
        db.entryDao().observePhotos(jobId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun addPhoto(jobId: String, source: File, capturedAt: Instant?): String = withContext(io) {
        try {
            requireLiveJob(jobId)
            val size = storage.imageSize(source)
            val entryId = newId()
            val stored = storage.store(source, photoPath(jobId, entryId))
            try {
                val now = clock.millis()
                db.withTransaction {
                    // Checked again inside the transaction: the job may have been deleted meanwhile.
                    requireLiveJob(jobId)
                    db.entryDao().insertWithMedia(
                        EntryEntity(
                            id = entryId,
                            jobId = jobId,
                            type = EntryType.PHOTO,
                            capturedAt = capturedAt?.toEpochMilli() ?: now,
                            createdAt = now,
                            updatedAt = now,
                        ),
                        listOf(
                            MediaEntity(
                                id = newId(),
                                entryId = entryId,
                                kind = MediaKind.IMAGE,
                                relativePath = stored.relativePath,
                                mimeType = JPEG,
                                sizeBytes = stored.sizeBytes,
                                widthPx = size.width,
                                heightPx = size.height,
                                sha256 = stored.sha256,
                                createdAt = now,
                            ),
                        ),
                    )
                    db.jobDao().touch(jobId, now)
                }
            } catch (e: Exception) {
                storage.delete(stored.relativePath) // never leave a file the database does not know about
                throw e
            }
            entryId
        } finally {
            source.delete()
        }
    }

    override suspend fun delete(photoId: String) = withContext(io) {
        val dao = db.entryDao()
        val media = db.withTransaction {
            val entry = dao.getById(photoId)?.takeIf { it.type == EntryType.PHOTO } ?: throw PhotoNotFoundException(photoId)
            val media = dao.mediaForEntry(photoId)
            dao.delete(photoId) // media rows cascade
            db.jobDao().touch(entry.jobId, clock.millis())
            media
        }
        // Files go after the rows: if this fails, an unused file remains (harmless),
        // never a timeline entry pointing at a missing photo.
        media.forEach { storage.delete(it.relativePath) }
    }

    private suspend fun requireLiveJob(jobId: String) {
        val job = db.jobDao().getById(jobId)
        if (job == null || job.deletedAt != null) throw JobNotFoundException(jobId)
    }

    companion object {
        private const val JPEG = "image/jpeg"

        /** photos/<job id>/<photo id>.jpg */
        fun photoPath(jobId: String, photoId: String) = "photos/$jobId/$photoId.jpg"
    }
}

private fun PhotoRow.toDomain() = Photo(
    id = entryId,
    jobId = jobId,
    relativePath = relativePath,
    capturedAt = Instant.ofEpochMilli(capturedAt),
    widthPx = widthPx,
    heightPx = heightPx,
    caption = caption,
)
