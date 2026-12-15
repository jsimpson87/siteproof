package app.siteproof.domain.model

/** A text note on a job's timeline. */
data class NoteInput(val body: String) {
    /** Trims the start and end; keeps line breaks inside the note. */
    fun normalized(): NoteInput = NoteInput(body.trim())

    fun validate(): Set<EntryInputError> {
        val b = normalized().body
        return buildSet {
            if (b.isEmpty()) add(EntryInputError.NOTE_REQUIRED)
            if (b.length > MAX_BODY) add(EntryInputError.NOTE_TOO_LONG)
        }
    }

    companion object {
        const val MAX_BODY = 4000
    }
}

/**
 * A measurement: what was measured ("Window width") and the value as the
 * user wrote it ("1.2 m", "48 in", "3/4\""). Kept as text so any unit or
 * format a trade uses is recorded exactly; reports show it as written.
 */
data class MeasurementInput(val label: String, val value: String) {
    fun normalized(): MeasurementInput = MeasurementInput(
        label = label.trim().replace(WHITESPACE, " "),
        value = value.trim().replace(WHITESPACE, " "),
    )

    fun validate(): Set<EntryInputError> {
        val n = normalized()
        return buildSet {
            if (n.label.isEmpty()) add(EntryInputError.LABEL_REQUIRED)
            if (n.label.length > MAX_LABEL) add(EntryInputError.LABEL_TOO_LONG)
            if (n.value.isEmpty()) add(EntryInputError.VALUE_REQUIRED)
            if (n.value.length > MAX_VALUE) add(EntryInputError.VALUE_TOO_LONG)
        }
    }

    companion object {
        const val MAX_LABEL = 80
        const val MAX_VALUE = 40
        private val WHITESPACE = Regex("\\s+")
    }
}

enum class EntryInputError {
    NOTE_REQUIRED,
    NOTE_TOO_LONG,
    LABEL_REQUIRED,
    LABEL_TOO_LONG,
    VALUE_REQUIRED,
    VALUE_TOO_LONG,
}

class InvalidEntryInputException(val errors: Set<EntryInputError>) :
    IllegalArgumentException("Invalid entry input: $errors")

/** Thrown when an operation targets a timeline entry that no longer exists (or is of another kind). */
class EntryNotFoundException(id: String) : NoSuchElementException("Entry $id not found")
