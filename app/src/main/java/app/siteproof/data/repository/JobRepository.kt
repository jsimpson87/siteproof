package app.siteproof.data.repository

import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.db.entity.JobEntity
import app.siteproof.data.db.model.JobWithCounts
import app.siteproof.domain.model.InvalidJobInputException
import app.siteproof.domain.model.Job
import app.siteproof.domain.model.JobInput
import app.siteproof.domain.model.JobInputError
import app.siteproof.domain.model.JobNotFoundException
import app.siteproof.domain.model.JobStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import java.util.UUID
import app.siteproof.data.db.entity.JobStatus as StoredJobStatus

/** Jobs: the only way the UI reads or changes job data. */
interface JobRepository {
    fun observeJobs(status: JobStatus): Flow<List<Job>>
    fun observeStatusCounts(): Flow<Map<JobStatus, Int>>
    fun observeJob(id: String): Flow<Job?>

    /** Addresses used on earlier jobs, most recent first (for address suggestions). */
    fun observeRecentAddresses(): Flow<List<String>>

    /** Creates an active job started now; returns its id. @throws InvalidJobInputException */
    suspend fun create(input: JobInput): String

    /** @throws InvalidJobInputException, JobNotFoundException */
    suspend fun update(id: String, input: JobInput)

    /** @throws JobNotFoundException */
    suspend fun setStatus(id: String, status: JobStatus)

    /** Soft delete: the job moves to "Recently deleted" and can be restored. */
    suspend fun moveToRecentlyDeleted(id: String)

    suspend fun restore(id: String)
}

class RoomJobRepository(
    private val db: SiteproofDatabase,
    private val clock: Clock,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : JobRepository {

    private val dao get() = db.jobDao()

    override fun observeJobs(status: JobStatus): Flow<List<Job>> =
        dao.observeWithCountsByStatus(status.toStored()).map { rows -> rows.map { it.toDomain() } }

    override fun observeStatusCounts(): Flow<Map<JobStatus, Int>> =
        dao.observeStatusCounts()
            .map { rows -> rows.associate { it.status.toDomain() to it.count } }
            .distinctUntilChanged()

    override fun observeJob(id: String): Flow<Job?> =
        dao.observeWithCounts(id).map { it?.toDomain() }

    override fun observeRecentAddresses(): Flow<List<String>> =
        dao.observeRecentAddresses(limit = RECENT_ADDRESS_LIMIT)

    override suspend fun create(input: JobInput): String {
        val n = requireValid(input)
        val now = clock.millis()
        val id = newId()
        dao.insert(
            JobEntity(
                id = id,
                clientId = n.clientId,
                title = n.title,
                siteAddress = n.siteAddress.ifEmpty { null },
                notes = n.notes.ifEmpty { null },
                status = StoredJobStatus.ACTIVE,
                startedAt = now,
                createdAt = now,
                updatedAt = now,
            ),
        )
        return id
    }

    override suspend fun update(id: String, input: JobInput) {
        val n = requireValid(input)
        val changed = dao.updateDetails(
            id = id,
            title = n.title,
            clientId = n.clientId,
            siteAddress = n.siteAddress.ifEmpty { null },
            notes = n.notes.ifEmpty { null },
            updatedAt = clock.millis(),
        )
        if (changed == 0) throw JobNotFoundException(id)
    }

    override suspend fun setStatus(id: String, status: JobStatus) {
        val now = clock.millis()
        val current = dao.getById(id)?.takeIf { it.deletedAt == null } ?: throw JobNotFoundException(id)
        val completedAt = when (status) {
            JobStatus.ACTIVE -> null
            // Keep the original completion time when archiving a completed job.
            JobStatus.COMPLETED, JobStatus.ARCHIVED -> current.completedAt ?: now
        }
        dao.updateStatus(id, status.toStored(), completedAt, now)
    }

    override suspend fun moveToRecentlyDeleted(id: String) {
        if (dao.softDelete(id, clock.millis()) == 0) throw JobNotFoundException(id)
    }

    override suspend fun restore(id: String) {
        if (dao.restore(id, clock.millis()) == 0) throw JobNotFoundException(id)
    }

    /**
     * Checks the input and that its client is live. (A client deleted after it
     * was picked is a real race: the picker and the editor are open together.)
     */
    private suspend fun requireValid(input: JobInput): JobInput {
        val errors = input.validate().toMutableSet()
        val n = input.normalized()
        val clientId = n.clientId
        if (clientId != null) {
            val client = db.clientDao().getById(clientId)
            if (client == null || client.deletedAt != null) errors += JobInputError.CLIENT_NOT_FOUND
        }
        if (errors.isNotEmpty()) throw InvalidJobInputException(errors)
        return n
    }
}

private const val RECENT_ADDRESS_LIMIT = 200

private fun JobStatus.toStored(): StoredJobStatus = StoredJobStatus.valueOf(name)

private fun StoredJobStatus.toDomain(): JobStatus = JobStatus.valueOf(name)

private fun Long.toInstant(): Instant = Instant.ofEpochMilli(this)

private fun JobWithCounts.toDomain(): Job = Job(
    id = job.id,
    title = job.title,
    clientId = job.clientId,
    clientName = clientName,
    siteAddress = job.siteAddress,
    notes = job.notes,
    status = job.status.toDomain(),
    createdAt = job.createdAt.toInstant(),
    startedAt = job.startedAt?.toInstant(),
    completedAt = job.completedAt?.toInstant(),
    updatedAt = job.updatedAt.toInstant(),
    photoCount = photoCount,
    noteCount = noteCount,
)
