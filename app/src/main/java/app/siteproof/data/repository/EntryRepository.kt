package app.siteproof.data.repository

import androidx.room.withTransaction
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.db.entity.EntryEntity
import app.siteproof.data.db.entity.EntryType
import app.siteproof.data.files.MediaFiles
import app.siteproof.domain.model.EntryNotFoundException
import app.siteproof.domain.model.InvalidEntryInputException
import app.siteproof.domain.model.JobNotFoundException
import app.siteproof.domain.model.MeasurementInput
import app.siteproof.domain.model.NoteInput
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Clock
import java.util.UUID

/** Notes and measurements on a job's timeline (photos: [PhotoRepository]). */
interface EntryRepository {
    /** @throws InvalidEntryInputException, JobNotFoundException */
    suspend fun addNote(jobId: String, input: NoteInput): String

    /** @throws InvalidEntryInputException, EntryNotFoundException */
    suspend fun updateNote(entryId: String, input: NoteInput)

    /** @throws InvalidEntryInputException, JobNotFoundException */
    suspend fun addMeasurement(jobId: String, input: MeasurementInput): String

    /** @throws InvalidEntryInputException, EntryNotFoundException */
    suspend fun updateMeasurement(entryId: String, input: MeasurementInput)

    /** Deletes any timeline entry, with its files. @throws EntryNotFoundException */
    suspend fun deleteEntry(entryId: String)

    /** Most recently used measurement labels, newest first, for quick entry. */
    suspend fun recentMeasurementLabels(limit: Int = 8): List<String>
}

class RoomEntryRepository(
    private val db: SiteproofDatabase,
    private val files: MediaFiles,
    private val clock: Clock,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : EntryRepository {

    private val entries get() = db.entryDao()

    override suspend fun addNote(jobId: String, input: NoteInput): String {
        val errors = input.validate()
        if (errors.isNotEmpty()) throw InvalidEntryInputException(errors)
        return insert(jobId, EntryType.NOTE, caption = null, body = input.normalized().body)
    }

    override suspend fun updateNote(entryId: String, input: NoteInput) {
        val errors = input.validate()
        if (errors.isNotEmpty()) throw InvalidEntryInputException(errors)
        update(entryId, EntryType.NOTE, caption = null, body = input.normalized().body)
    }

    override suspend fun addMeasurement(jobId: String, input: MeasurementInput): String {
        val errors = input.validate()
        if (errors.isNotEmpty()) throw InvalidEntryInputException(errors)
        val n = input.normalized()
        return insert(jobId, EntryType.MEASUREMENT, caption = n.label, body = n.value)
    }

    override suspend fun updateMeasurement(entryId: String, input: MeasurementInput) {
        val errors = input.validate()
        if (errors.isNotEmpty()) throw InvalidEntryInputException(errors)
        val n = input.normalized()
        update(entryId, EntryType.MEASUREMENT, caption = n.label, body = n.value)
    }

    override suspend fun deleteEntry(entryId: String) {
        val paths = db.withTransaction {
            val entry = entries.getById(entryId) ?: throw EntryNotFoundException(entryId)
            val paths = entries.mediaForEntry(entryId).map { it.relativePath }
            entries.delete(entryId) // media rows go with it (CASCADE)
            db.jobDao().touch(entry.jobId, clock.millis())
            paths
        }
        withContext(io) { paths.forEach { files.delete(it) } }
    }

    override suspend fun recentMeasurementLabels(limit: Int): List<String> =
        entries.recentMeasurementLabels(limit)

    private suspend fun insert(jobId: String, type: EntryType, caption: String?, body: String): String =
        db.withTransaction {
            val job = db.jobDao().getById(jobId)
            if (job == null || job.deletedAt != null) throw JobNotFoundException(jobId)
            val now = clock.millis()
            val id = newId()
            entries.insert(
                EntryEntity(
                    id = id,
                    jobId = jobId,
                    type = type,
                    caption = caption,
                    body = body,
                    capturedAt = now,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            db.jobDao().touch(jobId, now)
            id
        }

    /** Changes text only; when it was captured (its place on the timeline) stays. */
    private suspend fun update(entryId: String, type: EntryType, caption: String?, body: String) {
        db.withTransaction {
            val entry = entries.getById(entryId)
            if (entry == null || entry.type != type) throw EntryNotFoundException(entryId)
            val now = clock.millis()
            entries.update(entry.copy(caption = caption, body = body, updatedAt = now))
            db.jobDao().touch(entry.jobId, now)
        }
    }
}
