package app.siteproof.ui.entry

import org.junit.Assert.assertEquals
import org.junit.Test

class UnitsTest {

    @Test
    fun addsUnitAfterNumber() {
        assertEquals("3.2 m", withUnit("3.2", "m"))
        assertEquals("3.2 m", withUnit(" 3.2 ", "m"))
    }

    @Test
    fun replacesUnitAlreadyThere_spacedOrNot() {
        assertEquals("3.2 m", withUnit("3.2 cm", "m"))
        assertEquals("3.2 cm", withUnit("3.2m", "cm"))
        assertEquals("1.2 ft²", withUnit("1.2 m²", "ft²"))
        assertEquals("48 ft", withUnit("48 in", "ft"))
    }

    @Test
    fun emptyValue_isLeftAlone() {
        assertEquals("", withUnit("", "m"))
    }

    @Test
    fun wordsEndingLikeAUnit_areNotTreatedAsOne() {
        assertEquals("Main m", withUnit("Main", "m"))
    }
}
