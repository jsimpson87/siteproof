package app.siteproof.data.repository

import androidx.room.withTransaction
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.db.entity.EntryEntity
import app.siteproof.data.db.entity.EntryType
import app.siteproof.domain.model.EntryInput
import app.siteproof.domain.model.EntryNotFoundException
import app.siteproof.domain.model.InvalidEntryInputException
import app.siteproof.domain.model.JobEntry
import app.siteproof.domain.model.JobNotFoundException
import app.siteproof.domain.model.Measurement
import app.siteproof.domain.model.MeasurementInput
import app.siteproof.domain.model.Note
import app.siteproof.domain.model.NoteInput
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import java.util.UUID

/** A job's notes and measurements: the only way the UI reads, adds, edits or removes them. */
interface EntryRepository {
    /** A job's notes and measurements, oldest first. */
    fun observeEntries(jobId: String): Flow<List<JobEntry>>

    /** The note or measurement, or null if it (or its job) no longer exists. */
    suspend fun get(id: String): JobEntry?

    /**
     * Adds a note or measurement to the job's timeline, timed now. Returns its id.
     * @throws InvalidEntryInputException if [input] fails validation.
     * @throws JobNotFoundException if the job does not exist or was deleted.
     */
    suspend fun add(jobId: String, input: EntryInput): String

    /**
     * Replaces the text of an existing entry of the same kind. Its place on the
     * timeline (capture time) stays.
     * @throws InvalidEntryInputException if [input] fails validation.
     * @throws EntryNotFoundException if it no longer exists or is another kind.
     */
    suspend fun update(id: String, input: EntryInput)

    /** Permanently deletes a note or measurement. @throws EntryNotFoundException */
    suspend fun delete(id: String)
}

class RoomEntryRepository(
    private val db: SiteproofDatabase,
    private val clock: Clock,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : EntryRepository {

    private val dao get() = db.entryDao()

    override fun observeEntries(jobId: String): Flow<List<JobEntry>> =
        dao.observeTyped(jobId).map { rows -> rows.mapNotNull { it.toDomain() } }

    override suspend fun get(id: String): JobEntry? = db.withTransaction {
        dao.getById(id)?.takeIf { isLiveJob(it.jobId) }?.toDomain()
    }

    override suspend fun add(jobId: String, input: EntryInput): String {
        val n = requireValid(input)
        val now = clock.millis()
        val id = newId()
        db.withTransaction {
            if (!isLiveJob(jobId)) throw JobNotFoundException(jobId)
            dao.insert(
                EntryEntity(
                    id = id,
                    jobId = jobId,
                    type = n.entryType(),
                    caption = (n as? MeasurementInput)?.label,
                    body = n.body(),
                    capturedAt = now,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            db.jobDao().touch(jobId, now)
        }
        return id
    }

    override suspend fun update(id: String, input: EntryInput) {
        val n = requireValid(input)
        val now = clock.millis()
        db.withTransaction {
            val current = dao.getById(id)
                ?.takeIf { it.type == n.entryType() && isLiveJob(it.jobId) }
                ?: throw EntryNotFoundException(id)
            dao.update(
                current.copy(
                    caption = (n as? MeasurementInput)?.label,
                    body = n.body(),
                    updatedAt = now,
                ),
            )
            db.jobDao().touch(current.jobId, now)
        }
    }

    override suspend fun delete(id: String) {
        db.withTransaction {
            val current = dao.getById(id)
                ?.takeIf { it.type in TYPED }
                ?: throw EntryNotFoundException(id)
            dao.delete(id)
            db.jobDao().touch(current.jobId, clock.millis())
        }
    }

    private suspend fun isLiveJob(jobId: String): Boolean =
        db.jobDao().getById(jobId)?.let { it.deletedAt == null } == true

    private fun requireValid(input: EntryInput): EntryInput {
        val errors = input.validate()
        if (errors.isNotEmpty()) throw InvalidEntryInputException(errors)
        return input.normalized()
    }

    private companion object {
        val TYPED = setOf(EntryType.NOTE, EntryType.MEASUREMENT)
    }
}

private fun EntryInput.entryType(): EntryType = when (this) {
    is NoteInput -> EntryType.NOTE
    is MeasurementInput -> EntryType.MEASUREMENT
}

private fun EntryInput.body(): String = when (this) {
    is NoteInput -> text
    is MeasurementInput -> value
}

/** Null for rows this repository does not present (photos, voice notes). */
private fun EntryEntity.toDomain(): JobEntry? = when (type) {
    EntryType.NOTE -> Note(
        id = id,
        jobId = jobId,
        text = body.orEmpty(),
        capturedAt = Instant.ofEpochMilli(capturedAt),
        updatedAt = Instant.ofEpochMilli(updatedAt),
    )
    EntryType.MEASUREMENT -> Measurement(
        id = id,
        jobId = jobId,
        label = caption.orEmpty(),
        value = body.orEmpty(),
        capturedAt = Instant.ofEpochMilli(capturedAt),
        updatedAt = Instant.ofEpochMilli(updatedAt),
    )
    EntryType.PHOTO, EntryType.VOICE -> null
}
