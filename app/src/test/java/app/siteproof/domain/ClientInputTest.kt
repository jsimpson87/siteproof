package app.siteproof.domain

import app.siteproof.domain.model.ClientInput
import app.siteproof.domain.model.ClientInputError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClientInputTest {

    @Test
    fun normalized_trimsAndCollapsesNameAndPhone() {
        val n = ClientInput(name = "  Rivera \n residence ", phone = " 07700  900 123 ", email = " a@b.co ").normalized()
        assertEquals("Rivera residence", n.name)
        assertEquals("07700 900 123", n.phone)
        assertEquals("a@b.co", n.email)
    }

    @Test
    fun nameOnly_isValid() {
        assertTrue(ClientInput("K. Osei").validate().isEmpty())
    }

    @Test
    fun blankName_isRequired() {
        assertEquals(setOf(ClientInputError.NAME_REQUIRED), ClientInput("  ").validate())
    }

    @Test
    fun phone_acceptsCommonFormats() {
        listOf("+44 7700 900123", "(555) 123-4567", "555.123.4567", "0113 496 0000", "999").forEach {
            assertTrue(it, ClientInput("A", phone = it).validate().isEmpty())
        }
    }

    @Test
    fun phone_rejectsLettersAndImplausibleLengths() {
        listOf("call me", "12", "+1 555 CALL NOW", "1".repeat(16), "++44 1234").forEach {
            assertEquals(it, setOf(ClientInputError.PHONE_INVALID), ClientInput("A", phone = it).validate())
        }
    }

    @Test
    fun email_isLooselyChecked() {
        listOf("a@b.co", "first.last+tag@sub.example.org", "o'neil@example.ie").forEach {
            assertTrue(it, ClientInput("A", email = it).validate().isEmpty())
        }
        listOf("a@b", "a b@c.com", "@c.com", "a@.c", "nope").forEach {
            assertEquals(it, setOf(ClientInputError.EMAIL_INVALID), ClientInput("A", email = it).validate())
        }
    }

    @Test
    fun lengthLimits() {
        val errors = ClientInput(
            name = "n".repeat(ClientInput.MAX_NAME + 1),
            address = "a".repeat(ClientInput.MAX_ADDRESS + 1),
            notes = "x".repeat(ClientInput.MAX_NOTES + 1),
        ).validate()
        assertEquals(
            setOf(ClientInputError.NAME_TOO_LONG, ClientInputError.ADDRESS_TOO_LONG, ClientInputError.NOTES_TOO_LONG),
            errors,
        )
    }
}
