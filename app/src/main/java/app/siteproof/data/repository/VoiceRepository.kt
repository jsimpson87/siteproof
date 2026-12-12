package app.siteproof.data.repository

import androidx.room.withTransaction
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.db.entity.EntryEntity
import app.siteproof.data.db.entity.EntryType
import app.siteproof.data.db.entity.MediaEntity
import app.siteproof.data.db.entity.MediaKind
import app.siteproof.data.db.model.VoiceRow
import app.siteproof.data.files.MediaStorage
import app.siteproof.domain.model.InvalidRecordingException
import app.siteproof.domain.model.JobNotFoundException
import app.siteproof.domain.model.VoiceNote
import app.siteproof.domain.model.VoiceNoteNotFoundException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Clock
import java.time.Instant
import java.util.UUID

/** Job voice notes: the only way the UI reads, adds or removes them. */
interface VoiceRepository {
    /** A job's voice notes, oldest first. */
    fun observeVoiceNotes(jobId: String): Flow<List<VoiceNote>>

    /**
     * Adds the recording at [source] (an AAC .m4a just made by the recorder) to
     * the job's timeline. The file is copied into app storage and [source] is
     * deleted whether or not this succeeds. Returns the new voice note's id.
     * @throws JobNotFoundException if the job does not exist or was deleted.
     * @throws InvalidRecordingException if the file is missing or empty, or [durationMs] is not positive.
     * @throws java.io.IOException if it could not be stored (e.g. the phone is full).
     */
    suspend fun addVoiceNote(jobId: String, source: File, durationMs: Long, capturedAt: Instant? = null): String

    /** Permanently deletes a voice note and its file. @throws VoiceNoteNotFoundException */
    suspend fun delete(voiceNoteId: String)
}

class RoomVoiceRepository(
    private val db: SiteproofDatabase,
    private val storage: MediaStorage,
    private val clock: Clock,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : VoiceRepository {

    override fun observeVoiceNotes(jobId: String): Flow<List<VoiceNote>> =
        db.entryDao().observeVoiceNotes(jobId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun addVoiceNote(jobId: String, source: File, durationMs: Long, capturedAt: Instant?): String =
        withContext(io) {
            try {
                requireLiveJob(jobId)
                if (!source.isFile || source.length() == 0L) throw InvalidRecordingException("Recording is empty")
                if (durationMs <= 0L) throw InvalidRecordingException("Recording has no length")
                val entryId = newId()
                val stored = storage.store(source, voicePath(jobId, entryId))
                try {
                    val now = clock.millis()
                    db.withTransaction {
                        // Checked again inside the transaction: the job may have been deleted meanwhile.
                        requireLiveJob(jobId)
                        db.entryDao().insertWithMedia(
                            EntryEntity(
                                id = entryId,
                                jobId = jobId,
                                type = EntryType.VOICE,
                                capturedAt = capturedAt?.toEpochMilli() ?: now,
                                createdAt = now,
                                updatedAt = now,
                            ),
                            listOf(
                                MediaEntity(
                                    id = newId(),
                                    entryId = entryId,
                                    kind = MediaKind.AUDIO,
                                    relativePath = stored.relativePath,
                                    mimeType = AAC_MP4,
                                    sizeBytes = stored.sizeBytes,
                                    durationMs = durationMs,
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

    override suspend fun delete(voiceNoteId: String) = withContext(io) {
        val dao = db.entryDao()
        val media = db.withTransaction {
            val entry = dao.getById(voiceNoteId)?.takeIf { it.type == EntryType.VOICE }
                ?: throw VoiceNoteNotFoundException(voiceNoteId)
            val media = dao.mediaForEntry(voiceNoteId)
            dao.delete(voiceNoteId) // media rows cascade
            db.jobDao().touch(entry.jobId, clock.millis())
            media
        }
        // Files go after the rows: if this fails, an unused file remains (harmless),
        // never a timeline entry pointing at a missing recording.
        media.forEach { storage.delete(it.relativePath) }
    }

    private suspend fun requireLiveJob(jobId: String) {
        val job = db.jobDao().getById(jobId)
        if (job == null || job.deletedAt != null) throw JobNotFoundException(jobId)
    }

    companion object {
        /** AAC audio in an MPEG-4 container (.m4a). */
        const val AAC_MP4 = "audio/mp4"

        /** voice/<job id>/<voice note id>.m4a */
        fun voicePath(jobId: String, voiceNoteId: String) = "voice/$jobId/$voiceNoteId.m4a"
    }
}

private fun VoiceRow.toDomain() = VoiceNote(
    id = entryId,
    jobId = jobId,
    relativePath = relativePath,
    durationMs = durationMs ?: 0L,
    capturedAt = Instant.ofEpochMilli(capturedAt),
    transcript = body,
)
