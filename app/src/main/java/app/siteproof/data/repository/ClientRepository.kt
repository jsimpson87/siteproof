package app.siteproof.data.repository

import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.db.entity.ClientEntity
import app.siteproof.data.db.model.ClientWithJobCount
import app.siteproof.domain.model.Client
import app.siteproof.domain.model.ClientInput
import app.siteproof.domain.model.ClientNotFoundException
import app.siteproof.domain.model.InvalidClientInputException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import java.util.UUID

/** Clients: the only way the UI reads or changes client data. */
interface ClientRepository {
    /** Live clients, by name (case-insensitive). */
    fun observeClients(): Flow<List<Client>>
    fun observeClient(id: String): Flow<Client?>

    /** @throws InvalidClientInputException */
    suspend fun create(input: ClientInput): String

    /** @throws InvalidClientInputException, ClientNotFoundException */
    suspend fun update(id: String, input: ClientInput)

    /** Soft delete. Linked jobs stay; they show no client until it is restored. */
    suspend fun moveToRecentlyDeleted(id: String)

    suspend fun restore(id: String)
}

class RoomClientRepository(
    private val db: SiteproofDatabase,
    private val clock: Clock,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : ClientRepository {

    private val dao get() = db.clientDao()

    override fun observeClients(): Flow<List<Client>> =
        dao.observeLiveWithJobCounts().map { rows -> rows.map { it.toDomain() } }

    override fun observeClient(id: String): Flow<Client?> =
        dao.observeLiveWithJobCount(id).map { it?.toDomain() }

    override suspend fun create(input: ClientInput): String {
        val n = requireValid(input)
        val now = clock.millis()
        val id = newId()
        dao.insert(
            ClientEntity(
                id = id,
                name = n.name,
                phone = n.phone.ifEmpty { null },
                email = n.email.ifEmpty { null },
                address = n.address.ifEmpty { null },
                notes = n.notes.ifEmpty { null },
                createdAt = now,
                updatedAt = now,
            ),
        )
        return id
    }

    override suspend fun update(id: String, input: ClientInput) {
        val n = requireValid(input)
        val changed = dao.updateDetails(
            id = id,
            name = n.name,
            phone = n.phone.ifEmpty { null },
            email = n.email.ifEmpty { null },
            address = n.address.ifEmpty { null },
            notes = n.notes.ifEmpty { null },
            updatedAt = clock.millis(),
        )
        if (changed == 0) throw ClientNotFoundException(id)
    }

    override suspend fun moveToRecentlyDeleted(id: String) {
        if (dao.softDelete(id, clock.millis()) == 0) throw ClientNotFoundException(id)
    }

    override suspend fun restore(id: String) {
        if (dao.restore(id, clock.millis()) == 0) throw ClientNotFoundException(id)
    }

    private fun requireValid(input: ClientInput): ClientInput {
        val errors = input.validate()
        if (errors.isNotEmpty()) throw InvalidClientInputException(errors)
        return input.normalized()
    }
}

private fun ClientWithJobCount.toDomain(): Client = Client(
    id = client.id,
    name = client.name,
    phone = client.phone,
    email = client.email,
    address = client.address,
    notes = client.notes,
    createdAt = Instant.ofEpochMilli(client.createdAt),
    updatedAt = Instant.ofEpochMilli(client.updatedAt),
    jobCount = jobCount,
)
