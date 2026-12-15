package app.siteproof.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BusinessProfileTest {

    @Test
    fun normalized_trimsEveryField_andDropsBlankAddressLines() {
        val clean = BusinessDetails("  Rivera Electric ", " 555 0100", " jo@rivera.example ", "  12 Main St \n\n  Springfield  ", " EC-1 ").normalized()
        assertEquals(BusinessDetails("Rivera Electric", "555 0100", "jo@rivera.example", "12 Main St\nSpringfield", "EC-1"), clean)
    }

    @Test
    fun validate_acceptsAnEmptyProfile_andAFullOne() {
        assertTrue(BusinessDetails().validate().isEmpty())
        assertTrue(BusinessDetails("Rivera Electric", "+1 555 0100", "jo@rivera.example", "12 Main St", "EC-12345").validate().isEmpty())
    }

    @Test
    fun validate_reportsEachFieldThatIsTooLong() {
        val errors = BusinessDetails(
            name = "n".repeat(81),
            phone = "1".repeat(41),
            email = "a".repeat(115) + "@b.com",
            address = "a".repeat(201),
            licenceNumber = "L".repeat(61),
        ).validate()
        BusinessField.entries.forEach { assertEquals(it.name, BusinessFieldError.TOO_LONG, errors[it]) }
    }

    @Test
    fun validate_limitsCountTheTrimmedText() {
        assertTrue(BusinessDetails(name = "  " + "n".repeat(80) + "  ").validate().isEmpty())
    }

    @Test
    fun email_catchesTypos_withoutRejectingRealAddresses() {
        listOf("jo@rivera.example", "jo.smith+jobs@mail.co.uk", "a@b.co").forEach { assertTrue(it, BusinessDetails.looksLikeEmail(it)) }
        listOf("jo", "jo@", "@rivera.com", "jo@rivera", "jo@rivera.", "jo @rivera.com", "jo@@rivera.com", "jo@ri@vera.com").forEach {
            assertFalse(it, BusinessDetails.looksLikeEmail(it))
        }
        assertEquals(BusinessFieldError.INVALID, BusinessDetails(email = "jo@rivera").validate()[BusinessField.EMAIL])
    }

    @Test
    fun isEmpty_onlyWhenThereIsNoWordAndNoLogo() {
        assertTrue(BusinessProfile().isEmpty)
        assertTrue(BusinessProfile(BusinessDetails(name = "   ")).isEmpty)
        assertFalse(BusinessProfile(BusinessDetails(licenceNumber = "EC-1")).isEmpty)
        assertFalse(BusinessProfile(logoPath = "branding/logo.png").isEmpty)
    }
}
