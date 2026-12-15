package app.siteproof.data.repository

import androidx.room.withTransaction
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.db.entity.EntryEntity
import app.siteproof.data.db.entity.EntryType
import app.siteproof.data.db.entity.MediaEntity
import app.siteproof.data.db.entity.MediaKind
import app.siteproof.data.db.model.EntryWithMedia
import app.siteproof.data.files.MediaFiles
import app.siteproof.data.photo.EncodedPhoto
import app.siteproof.domain.model.EntryKind
import app.siteproof.domain.model.JobNotFoundException
import app.siteproof.domain.model.Photo
import app.siteproof.domain.model.PhotoNotFoundException
import app.siteproof.domain.model.SavedPhoto
import app.siteproof.domain.model.TimelineEntry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Clock
import java.time.Instant
import java.util.UUID

/** Photos on a job's timeline: the only way the UI stores, reads or deletes them. */
interface PhotoRepository {
    /** The job's timeline, oldest first; photos within an entry in the order taken. */
    fun observeTimeline(jobId: String): Flow<List<TimelineEntry>>

    /**
     * Stores a photo. With [entryId] null it starts a new timeline entry; with
     * the id of an earlier shot from the same camera visit it joins that entry
     * (or starts a new one if that entry was deleted meanwhile).
     * @throws JobNotFoundException if the job does not exist or was deleted.
     */
    suspend fun addPhoto(jobId: String, entryId: String?, photo: EncodedPhoto): SavedPhoto

    /** Deletes one photo and its file; an entry left with no photos is removed too. */
    suspend fun deletePhoto(photoId: String)

    /** The file behind a stored photo (by its relative path), for display. */
    fun fileFor(relativePath: String): File
}

class RoomPhotoRepository(
    private val db: SiteproofDatabase,
    private val files: MediaFiles,
    private val clock: Clock,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : PhotoRepository {

    private val entries get() = db.entryDao()

    override fun observeTimeline(jobId: String): Flow<List<TimelineEntry>> =
        entries.observeWithMediaForJob(jobId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun addPhoto(jobId: String, entryId: String?, photo: EncodedPhoto): SavedPhoto {
        val job = db.jobDao().getById(jobId)
        if (job == null || job.deletedAt != null) throw JobNotFoundException(jobId)

        val mediaId = newId()
        val relativePath = "photos/$jobId/$mediaId.jpg"
        // File first: if the database write then fails, the file is removed again.
        // The reverse order could leave a timeline item whose photo is missing.
        val written = withContext(io) { files.write(relativePath, photo.jpeg) }
        val now = clock.millis()
        try {
            val joinedEntry = db.withTransaction {
                val existing = entryId?.let { entries.getById(it) }
                    ?.takeIf { it.jobId == jobId && it.type == EntryType.PHOTO }
                val targetEntry = existing?.id ?: newId()
                if (existing == null) {
                    entries.insert(
                        EntryEntity(
                            id = targetEntry,
                            jobId = jobId,
                            type = EntryType.PHOTO,
                            capturedAt = now,
                            createdAt = now,
                            updatedAt = now,
                        ),
                    )
                } else {
                    entries.touch(targetEntry, now)
                }
                entries.insertMedia(
                    MediaEntity(
                        id = mediaId,
                        entryId = targetEntry,
                        kind = MediaKind.IMAGE,
                        relativePath = relativePath,
                        mimeType = "image/jpeg",
                        sizeBytes = written.sizeBytes,
                        widthPx = photo.widthPx,
                        heightPx = photo.heightPx,
                        sha256 = written.sha256,
                        createdAt = now,
                    ),
                )
                db.jobDao().touch(jobId, now)
                targetEntry
            }
            return SavedPhoto(entryId = joinedEntry, photoId = mediaId, relativePath = relativePath)
        } catch (e: Exception) {
            withContext(io) { files.delete(relativePath) }
            throw e
        }
    }

    override suspend fun deletePhoto(photoId: String) {
        val path = db.withTransaction {
            val media = entries.getMedia(photoId) ?: throw PhotoNotFoundException(photoId)
            entries.deleteMedia(photoId)
            if (entries.mediaCount(media.entryId) == 0) entries.delete(media.entryId)
            media.relativePath
        }
        // After the rows are gone. A failed file delete only leaves an orphan
        // file (cleaned up later), never a timeline item without its photo.
        withContext(io) { files.delete(path) }
    }

    override fun fileFor(relativePath: String): File = files.fileFor(relativePath)
}

private fun EntryWithMedia.toDomain(): TimelineEntry = TimelineEntry(
    id = entry.id,
    kind = when (entry.type) {
        EntryType.PHOTO -> EntryKind.PHOTO
        EntryType.NOTE -> EntryKind.NOTE
        EntryType.VOICE -> EntryKind.VOICE
        EntryType.MEASUREMENT -> EntryKind.MEASUREMENT
    },
    caption = entry.caption,
    body = entry.body,
    capturedAt = Instant.ofEpochMilli(entry.capturedAt),
    photos = media
        .filter { it.kind == MediaKind.IMAGE }
        .sortedWith(compareBy({ it.createdAt }, { it.id }))
        .map {
            Photo(
                id = it.id,
                entryId = it.entryId,
                relativePath = it.relativePath,
                widthPx = it.widthPx,
                heightPx = it.heightPx,
                createdAt = Instant.ofEpochMilli(it.createdAt),
            )
        },
)
