package app.siteproof.domain.model

import java.time.Instant

/** A customer, as the app presents it (no database types). */
data class Client(
    val id: String,
    val name: String,
    val phone: String?,
    val email: String?,
    val address: String?,
    val notes: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
)

/** What the user typed when creating or editing a client. */
data class ClientInput(
    val name: String,
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val notes: String = "",
) {
    /** Trims fields; collapses all whitespace in the name to single spaces. */
    fun normalized(): ClientInput = ClientInput(
        name = name.trim().replace(WHITESPACE, " "),
        phone = phone.trim().replace(WHITESPACE, " "),
        email = email.trim(),
        address = address.trim(),
        notes = notes.trim(),
    )

    /** Validation problems of the normalized input; empty when valid. */
    fun validate(): Set<ClientInputError> {
        val n = normalized()
        return buildSet {
            if (n.name.isEmpty()) add(ClientInputError.NAME_REQUIRED)
            if (n.name.length > MAX_NAME) add(ClientInputError.NAME_TOO_LONG)
            if (n.phone.length > MAX_PHONE) {
                add(ClientInputError.PHONE_TOO_LONG)
            } else if (n.phone.isNotEmpty() && !PHONE.matches(n.phone)) {
                add(ClientInputError.PHONE_INVALID)
            }
            if (n.email.length > MAX_EMAIL) {
                add(ClientInputError.EMAIL_TOO_LONG)
            } else if (n.email.isNotEmpty() && !EMAIL.matches(n.email)) {
                add(ClientInputError.EMAIL_INVALID)
            }
            if (n.address.length > MAX_ADDRESS) add(ClientInputError.ADDRESS_TOO_LONG)
            if (n.notes.length > MAX_NOTES) add(ClientInputError.NOTES_TOO_LONG)
        }
    }

    companion object {
        const val MAX_NAME = 80
        const val MAX_PHONE = 40
        const val MAX_EMAIL = 254
        const val MAX_ADDRESS = 200
        const val MAX_NOTES = 4000
        private val WHITESPACE = Regex("\\s+")

        /** Digits plus the usual separators and an optional extension, at least 3 digits. */
        private val PHONE = Regex("^(?=(?:\\D*\\d){3})[0-9+()./\\- ]+(?:\\s*(?:x|ext\\.?)\\s*\\d+)?$", RegexOption.IGNORE_CASE)

        /** Deliberately loose: something@something.something, no spaces. */
        private val EMAIL = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
    }
}

enum class ClientInputError {
    NAME_REQUIRED,
    NAME_TOO_LONG,
    PHONE_TOO_LONG,
    PHONE_INVALID,
    EMAIL_TOO_LONG,
    EMAIL_INVALID,
    ADDRESS_TOO_LONG,
    NOTES_TOO_LONG,
}

/** Thrown when a repository is asked to save input that fails [ClientInput.validate]. */
class InvalidClientInputException(val errors: Set<ClientInputError>) :
    IllegalArgumentException("Invalid client input: $errors")

/** Thrown when an operation targets a client that does not exist (or was deleted). */
class ClientNotFoundException(id: String) : NoSuchElementException("Client $id not found")

/** Search for the client picker. */
object ClientSearch {
    /**
     * Clients whose name, phone or email contains every word of [query]
     * (case-insensitive). Phone matching ignores spaces and separators.
     * A blank query returns [clients] unchanged.
     */
    fun filter(clients: List<Client>, query: String): List<Client> {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return clients
        return clients.filter { client ->
            val text = listOfNotNull(client.name, client.email, client.phone).joinToString(" ").lowercase()
            val digits = client.phone.orEmpty().filter(Char::isDigit)
            words.all { word ->
                word in text || (word.any(Char::isDigit) && word.filter(Char::isDigit).let { it.isNotEmpty() && it in digits })
            }
        }
    }
}
