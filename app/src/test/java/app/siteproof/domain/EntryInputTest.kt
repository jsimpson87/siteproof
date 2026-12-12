package app.siteproof.domain

import app.siteproof.domain.model.EntryInputError
import app.siteproof.domain.model.MeasurementInput
import app.siteproof.domain.model.NoteInput
import org.junit.Assert.assertEquals
import org.junit.Test

class EntryInputTest {

    @Test
    fun note_isTrimmed_butKeepsItsLineBreaks() {
        assertEquals(NoteInput("Breaker hot.\n\nReplace cable."), NoteInput("  Breaker hot.\n\nReplace cable.\n ").normalized())
    }

    @Test
    fun note_mustHaveText_withinTheLimit() {
        assertEquals(setOf(EntryInputError.TEXT_REQUIRED), NoteInput(" \n ").validate())
        assertEquals(emptySet<EntryInputError>(), NoteInput("x".repeat(NoteInput.MAX_TEXT)).validate())
        assertEquals(setOf(EntryInputError.TEXT_TOO_LONG), NoteInput("x".repeat(NoteInput.MAX_TEXT + 1)).validate())
    }

    @Test
    fun measurement_collapsesWhitespace() {
        assertEquals(
            MeasurementInput("Service drop clearance", "3.2 m"),
            MeasurementInput("  Service  drop\tclearance ", " 3.2   m ").normalized(),
        )
    }

    @Test
    fun measurement_needsALabelAndAValue() {
        assertEquals(
            setOf(EntryInputError.LABEL_REQUIRED, EntryInputError.VALUE_REQUIRED),
            MeasurementInput(" ", "").validate(),
        )
        assertEquals(emptySet<EntryInputError>(), MeasurementInput("Window width", "6' 2\"").validate())
    }

    @Test
    fun measurement_limits() {
        val ok = MeasurementInput("l".repeat(MeasurementInput.MAX_LABEL), "v".repeat(MeasurementInput.MAX_VALUE))
        assertEquals(emptySet<EntryInputError>(), ok.validate())
        assertEquals(
            setOf(EntryInputError.LABEL_TOO_LONG, EntryInputError.VALUE_TOO_LONG),
            MeasurementInput(ok.label + "l", ok.value + "v").validate(),
        )
    }
}
