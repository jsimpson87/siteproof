package app.siteproof.domain.model

import java.time.Instant

/** The kinds of typed entry a job's timeline holds besides photos. */
enum class EntryKind { NOTE, MEASUREMENT }

/** A typed timeline entry (note or measurement), as the app presents it (no database types). */
sealed interface JobEntry {
    val id: String
    val jobId: String
    /** When it was added on site; its place on the timeline. Editing does not change it. */
    val capturedAt: Instant
    val updatedAt: Instant
    val kind: EntryKind
}

data class Note(
    override val id: String,
    override val jobId: String,
    val text: String,
    override val capturedAt: Instant,
    override val updatedAt: Instant,
) : JobEntry {
    override val kind: EntryKind get() = EntryKind.NOTE
}

data class Measurement(
    override val id: String,
    override val jobId: String,
    /** What was measured, e.g. "Service drop clearance". */
    val label: String,
    /** The value as entered, unit included, e.g. "3.2 m" or "6' 2\"". */
    val value: String,
    override val capturedAt: Instant,
    override val updatedAt: Instant,
) : JobEntry {
    override val kind: EntryKind get() = EntryKind.MEASUREMENT
}

/** What the user typed for a note or a measurement. */
sealed interface EntryInput {
    val kind: EntryKind

    /** Trimmed; single-line fields have their whitespace collapsed. */
    fun normalized(): EntryInput

    /** Validation problems of the normalized input; empty when valid. */
    fun validate(): Set<EntryInputError>
}

data class NoteInput(val text: String) : EntryInput {
    override val kind: EntryKind get() = EntryKind.NOTE

    override fun normalized() = NoteInput(text.trim())

    override fun validate(): Set<EntryInputError> {
        val n = normalized()
        return buildSet {
            if (n.text.isEmpty()) add(EntryInputError.TEXT_REQUIRED)
            if (n.text.length > MAX_TEXT) add(EntryInputError.TEXT_TOO_LONG)
        }
    }

    companion object {
        const val MAX_TEXT = 4000
    }
}

data class MeasurementInput(val label: String, val value: String) : EntryInput {
    override val kind: EntryKind get() = EntryKind.MEASUREMENT

    override fun normalized() = MeasurementInput(label.collapse(), value.collapse())

    override fun validate(): Set<EntryInputError> {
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
        private fun String.collapse() = trim().replace(WHITESPACE, " ")
    }
}

enum class EntryInputError {
    TEXT_REQUIRED,
    TEXT_TOO_LONG,
    LABEL_REQUIRED,
    LABEL_TOO_LONG,
    VALUE_REQUIRED,
    VALUE_TOO_LONG,
}

/** Thrown when a repository is asked to save input that fails [EntryInput.validate]. */
class InvalidEntryInputException(val errors: Set<EntryInputError>) :
    IllegalArgumentException("Invalid entry input: $errors")

/** Thrown when an operation targets a note or measurement that does not exist (any more). */
class EntryNotFoundException(id: String) : NoSuchElementException("Entry $id not found")
