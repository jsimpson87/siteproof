package app.siteproof.domain.model

/** What the user typed when creating or editing a job. */
data class JobInput(
    val title: String,
    val siteAddress: String = "",
    val notes: String = "",
    /** The chosen client, or null for none. */
    val clientId: String? = null,
) {
    /** Trims fields; collapses all whitespace in the title to single spaces. */
    fun normalized(): JobInput = JobInput(
        title = title.trim().replace(WHITESPACE, " "),
        siteAddress = siteAddress.trim(),
        notes = notes.trim(),
        clientId = clientId?.trim()?.ifEmpty { null },
    )

    /** Validation problems of the normalized input; empty when valid. */
    fun validate(): Set<JobInputError> {
        val n = normalized()
        return buildSet {
            if (n.title.isEmpty()) add(JobInputError.TITLE_REQUIRED)
            if (n.title.length > MAX_TITLE) add(JobInputError.TITLE_TOO_LONG)
            if (n.siteAddress.length > MAX_ADDRESS) add(JobInputError.ADDRESS_TOO_LONG)
            if (n.notes.length > MAX_NOTES) add(JobInputError.NOTES_TOO_LONG)
        }
    }

    companion object {
        const val MAX_TITLE = 80
        const val MAX_ADDRESS = 200
        const val MAX_NOTES = 4000
        private val WHITESPACE = Regex("\\s+")
    }
}

enum class JobInputError {
    TITLE_REQUIRED,
    TITLE_TOO_LONG,
    ADDRESS_TOO_LONG,
    NOTES_TOO_LONG,

    /** The chosen client no longer exists (found by the repository, not by [JobInput.validate]). */
    CLIENT_NOT_FOUND,
}

/** Thrown when a repository is asked to save input that fails [JobInput.validate]. */
class InvalidJobInputException(val errors: Set<JobInputError>) :
    IllegalArgumentException("Invalid job input: $errors")

/** Thrown when an operation targets a job that does not exist (or was deleted). */
class JobNotFoundException(id: String) : NoSuchElementException("Job $id not found")
