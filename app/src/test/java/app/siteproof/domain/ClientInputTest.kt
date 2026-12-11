package app.siteproof.domain

import app.siteproof.domain.model.ClientInput
import app.siteproof.domain.model.ClientInputError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClientInputTest {

    @Test
    fun normalized_trimsFieldsAndCollapsesNameAndPhoneWhitespace() {
        val n = ClientInput(
            name = "  Sam \n Patel ",
            phone = " 07700  900123 ",
            email = " sam@example.com ",
            address = " 14 Elm Rd ",
            notes = "\n gate code 1234\n dog \n",
        ).normalized()
        assertEquals("Sam Patel", n.name)
        assertEquals("07700 900123", n.phone)
        assertEquals("sam@example.com", n.email)
        assertEquals("14 Elm Rd", n.address)
        assertEquals("gate code 1234\n dog", n.notes)
    }

    @Test
    fun validate_nameOnly_isValid() {
        assertTrue(ClientInput("Sam Patel").validate().isEmpty())
    }

    @Test
    fun validate_blankName_isRequired() {
        assertEquals(setOf(ClientInputError.NAME_REQUIRED), ClientInput("  \n ").validate())
    }

    @Test
    fun validate_tooLongName() {
        assertTrue(ClientInputError.NAME_TOO_LONG in ClientInput("a".repeat(ClientInput.MAX_NAME + 1)).validate())
        assertTrue(ClientInput("a".repeat(ClientInput.MAX_NAME)).validate().isEmpty())
    }

    @Test
    fun validate_commonPhoneFormatsAccepted() {
        listOf("07700 900123", "+44 (0)113 496 0000", "555-0100 ext. 22", "555.0100x5", "(555) 010-0100").forEach {
            assertTrue(it, ClientInput("Sam", phone = it).validate().isEmpty())
        }
    }

    @Test
    fun validate_phoneWithLettersOrTooFewDigits_isInvalid() {
        listOf("call me", "12", "555-0100 abc").forEach {
            assertEquals(it, setOf(ClientInputError.PHONE_INVALID), ClientInput("Sam", phone = it).validate())
        }
    }

    @Test
    fun validate_email() {
        assertTrue(ClientInput("Sam", email = "sam@example.co.uk").validate().isEmpty())
        listOf("sam", "sam@example", "sam @example.com", "@example.com").forEach {
            assertEquals(it, setOf(ClientInputError.EMAIL_INVALID), ClientInput("Sam", email = it).validate())
        }
    }

    @Test
    fun validate_tooLongFieldsReportedOnce() {
        val errors = ClientInput(
            name = "Sam",
            phone = "1".repeat(ClientInput.MAX_PHONE + 1),
            email = "a".repeat(ClientInput.MAX_EMAIL) + "@x.com",
            address = "a".repeat(ClientInput.MAX_ADDRESS + 1),
            notes = "a".repeat(ClientInput.MAX_NOTES + 1),
        ).validate()
        assertEquals(
            setOf(
                ClientInputError.PHONE_TOO_LONG,
                ClientInputError.EMAIL_TOO_LONG,
                ClientInputError.ADDRESS_TOO_LONG,
                ClientInputError.NOTES_TOO_LONG,
            ),
            errors,
        )
    }

    @Test
    fun jobInput_blankClientIdNormalizesToNull() {
        assertNull(app.siteproof.domain.model.JobInput("Job", clientId = "  ").normalized().clientId)
    }
}
