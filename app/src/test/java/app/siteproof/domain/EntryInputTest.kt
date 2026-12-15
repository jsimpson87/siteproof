package app.siteproof.domain

import app.siteproof.domain.model.EntryInputError
import app.siteproof.domain.model.MeasurementInput
import app.siteproof.domain.model.NoteInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryInputTest {

    @Test
    fun note_trimsEnds_keepsInnerLineBreaks() {
        assertEquals("Line one\n\nLine two", NoteInput("  \nLine one\n\nLine two \n").normalized().body)
    }

    @Test
    fun note_requiredAndLengthLimit() {
        assertEquals(setOf(EntryInputError.NOTE_REQUIRED), NoteInput(" \n ").validate())
        assertTrue(NoteInput("a".repeat(NoteInput.MAX_BODY)).validate().isEmpty())
        assertEquals(setOf(EntryInputError.NOTE_TOO_LONG), NoteInput("a".repeat(NoteInput.MAX_BODY + 1)).validate())
    }

    @Test
    fun measurement_collapsesWhitespace() {
        assertEquals(MeasurementInput("Window width", "1.2 m"), MeasurementInput("  Window   width ", " 1.2   m ").normalized())
    }

    @Test
    fun measurement_labelAndValueRequired() {
        assertEquals(
            setOf(EntryInputError.LABEL_REQUIRED, EntryInputError.VALUE_REQUIRED),
            MeasurementInput(" ", " ").validate(),
        )
        assertTrue(MeasurementInput("Window width", "1.2 m").validate().isEmpty())
    }

    @Test
    fun measurement_lengthLimits() {
        val errors = MeasurementInput("a".repeat(MeasurementInput.MAX_LABEL + 1), "1".repeat(MeasurementInput.MAX_VALUE + 1)).validate()
        assertEquals(setOf(EntryInputError.LABEL_TOO_LONG, EntryInputError.VALUE_TOO_LONG), errors)
    }
}
