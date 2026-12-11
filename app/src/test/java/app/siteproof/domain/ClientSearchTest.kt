package app.siteproof.domain

import app.siteproof.domain.model.Client
import app.siteproof.domain.model.ClientSearch
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class ClientSearchTest {

    private fun client(name: String, phone: String? = null, email: String? = null) =
        Client(name, name, phone, email, null, null, Instant.EPOCH, Instant.EPOCH)

    private val sam = client("Sam Patel", phone = "07700 900123", email = "sam@example.com")
    private val jo = client("Jo Brown", email = "jo@brown-builders.co.uk")
    private val acme = client("Acme Lettings", phone = "+44 113 496 0000")
    private val all = listOf(sam, jo, acme)

    private fun names(query: String) = ClientSearch.filter(all, query).map { it.name }

    @Test
    fun blankQuery_returnsAllInOrder() {
        assertEquals(all, ClientSearch.filter(all, "   "))
    }

    @Test
    fun matchesNameCaseInsensitively() {
        assertEquals(listOf("Sam Patel"), names("sAM"))
    }

    @Test
    fun everyWordMustMatch() {
        assertEquals(listOf("Sam Patel"), names("sam pat"))
        assertEquals(emptyList<String>(), names("sam brown"))
    }

    @Test
    fun matchesEmail() {
        assertEquals(listOf("Jo Brown"), names("builders"))
    }

    @Test
    fun matchesPhoneIgnoringSpacesAndSeparators() {
        assertEquals(listOf("Sam Patel"), names("07700900"))
        assertEquals(listOf("Acme Lettings"), names("113-496"))
    }
}
