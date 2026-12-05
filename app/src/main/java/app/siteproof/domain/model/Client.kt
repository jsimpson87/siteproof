package app.siteproof.domain.model

import java.time.Instant

/** A customer, as the app presents it. */
data class Client(
    val id: String,
    val name: String,
    val phone: String?,
    val email: String?,
    val address: String?,
    val notes: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** Live jobs linked to this client. */
    val jobCount: Int,
)

/** What the user typed when creating or editing a client. */
data class ClientInput(
    val name: String,
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val notes: String = "",
) {
    /** Trims every field; collapses whitespace in the name and phone number. */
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
            if (n.phone.isNotEmpty() && !n.phone.isPlausiblePhone()) add(ClientInputError.PHONE_INVALID)
            if (n.email.isNotEmpty() && !EMAIL.matches(n.email)) add(ClientInputError.EMAIL_INVALID)
            if (n.address.length > MAX_ADDRESS) add(ClientInputError.ADDRESS_TOO_LONG)
            if (n.notes.length > MAX_NOTES) add(ClientInputError.NOTES_TOO_LONG)
        }
    }

    companion object {
        const val MAX_NAME = 80
        const val MAX_ADDRESS = JobInput.MAX_ADDRESS
        const val MAX_NOTES = 2000
        private const val MAX_PHONE = 30
        private val WHITESPACE = Regex("\\s+")
        /** Deliberately loose: catches typos, accepts any real-world address. */
        private val EMAIL = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$")
        private val PHONE_CHARS = Regex("^\\+?[0-9 ()./-]+$")

        /** Digits with common separators, optional leading +, 3–15 digits (ITU E.164 max). */
        private fun String.isPlausiblePhone(): Boolean =
            length <= MAX_PHONE && PHONE_CHARS.matches(this) && count { it.isDigit() } in 3..15
    }
}

enum class ClientInputError { NAME_REQUIRED, NAME_TOO_LONG, PHONE_INVALID, EMAIL_INVALID, ADDRESS_TOO_LONG, NOTES_TOO_LONG }

/** Thrown when a repository is asked to save client input that fails [ClientInput.validate]. */
class InvalidClientInputException(val errors: Set<ClientInputError>) :
    IllegalArgumentException("Invalid client input: $errors")

/** Thrown when an operation targets a client that does not exist (or was deleted). */
class ClientNotFoundException(id: String) : NoSuchElementException("Client $id not found")
