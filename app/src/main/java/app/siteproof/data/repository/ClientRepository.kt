package app.siteproof.data.repository

import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.db.entity.ClientEntity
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
    /** Live clients, A–Z by name (case-insensitive). */
    fun observeClients(): Flow<List<Client>>

    /** A live client, or null if it does not exist or was deleted. */
    fun observeClient(id: String): Flow<Client?>

    /** Creates a client; returns its id. @throws InvalidClientInputException */
    suspend fun create(input: ClientInput): String

    /** @throws InvalidClientInputException, ClientNotFoundException */
    suspend fun update(id: String, input: ClientInput)
}

class RoomClientRepository(
    private val db: SiteproofDatabase,
    private val clock: Clock,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : ClientRepository {

    private val dao get() = db.clientDao()

    override fun observeClients(): Flow<List<Client>> =
        dao.observeLive().map { rows -> rows.map { it.toDomain() } }

    override fun observeClient(id: String): Flow<Client?> =
        dao.observeById(id).map { row -> row?.takeIf { it.deletedAt == null }?.toDomain() }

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

    private fun requireValid(input: ClientInput): ClientInput {
        val errors = input.validate()
        if (errors.isNotEmpty()) throw InvalidClientInputException(errors)
        return input.normalized()
    }
}

private fun ClientEntity.toDomain(): Client = Client(
    id = id,
    name = name,
    phone = phone,
    email = email,
    address = address,
    notes = notes,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

/** Input that reproduces [client] as stored, for the edit form. */
fun Client.toInput(): ClientInput = ClientInput(
    name = name,
    phone = phone.orEmpty(),
    email = email.orEmpty(),
    address = address.orEmpty(),
    notes = notes.orEmpty(),
)
