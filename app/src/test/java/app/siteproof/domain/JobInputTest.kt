package app.siteproof.domain

import app.siteproof.domain.model.JobInput
import app.siteproof.domain.model.JobInputError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JobInputTest {

    @Test
    fun normalized_trimsFieldsAndCollapsesTitleWhitespace() {
        val n = JobInput(title = "  Boiler \n  swap\t", siteAddress = " 14 Elm Rd ", notes = "\n line 1\n line 2 \n").normalized()
        assertEquals("Boiler swap", n.title)
        assertEquals("14 Elm Rd", n.siteAddress)
        assertEquals("line 1\n line 2", n.notes) // inner note formatting is kept
    }

    @Test
    fun validate_validInput_noErrors() {
        assertTrue(JobInput("Rewire kitchen").validate().isEmpty())
    }

    @Test
    fun validate_blankTitle_isRequired() {
        assertEquals(setOf(JobInputError.TITLE_REQUIRED), JobInput("   ").validate())
    }

    @Test
    fun validate_limitsApplyAfterNormalizing() {
        val atLimit = "a".repeat(JobInput.MAX_TITLE)
        assertTrue(JobInput("  $atLimit  ").validate().isEmpty())
        assertEquals(setOf(JobInputError.TITLE_TOO_LONG), JobInput(atLimit + "b").validate())
    }

    @Test
    fun validate_reportsEveryProblem() {
        val errors = JobInput(
            title = "",
            siteAddress = "x".repeat(JobInput.MAX_ADDRESS + 1),
            notes = "y".repeat(JobInput.MAX_NOTES + 1),
        ).validate()
        assertEquals(
            setOf(JobInputError.TITLE_REQUIRED, JobInputError.ADDRESS_TOO_LONG, JobInputError.NOTES_TOO_LONG),
            errors,
        )
    }
}
