package app.siteproof.domain

import app.siteproof.domain.model.AddressSuggestions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressSuggestionsTest {

    private val recent = listOf(
        "14 Elm Road, Leeds LS6 2AB",
        "Unit 3, Elmwood Trading Estate, Bradford",
        "22 Park Lane, Elmsall",
        "9 High Street, York",
        "14 elm road, leeds ls6 2ab", // same as the first, different case
    )

    @Test
    fun blankQuery_showsMostRecentFew_withoutDuplicates() {
        assertEquals(
            listOf("14 Elm Road, Leeds LS6 2AB", "Unit 3, Elmwood Trading Estate, Bradford", "22 Park Lane, Elmsall"),
            AddressSuggestions.match(recent, "  "),
        )
    }

    @Test
    fun everyQueryWordMustMatch_inAnyCaseAndOrder() {
        assertEquals(listOf("14 Elm Road, Leeds LS6 2AB"), AddressSuggestions.match(recent, "leeds elm"))
        assertTrue(AddressSuggestions.match(recent, "elm york").isEmpty())
    }

    @Test
    fun ranking_prefixThenWordStartThenAnywhere_keepingRecency() {
        val addresses = listOf(
            "Rose Cottage, Helmsley", // "elm" inside a word: rank 3
            "3 Elmwood Road",         // a word starts with "elm": rank 2
            "Elm Court, Ripon",       // starts with "elm": rank 1
            "8 Elm Grove",            // a word starts with "elm", older than Elmwood
        )
        assertEquals(
            listOf("Elm Court, Ripon", "3 Elmwood Road", "8 Elm Grove", "Rose Cottage, Helmsley"),
            AddressSuggestions.match(addresses, "elm"),
        )
        assertEquals("14 Elm Road, Leeds LS6 2AB", AddressSuggestions.match(recent, "14 el").first())
    }

    @Test
    fun exactMatch_isNotSuggested() {
        assertTrue(AddressSuggestions.match(recent, "9 high street, york").isEmpty())
    }

    @Test
    fun resultsAreCapped() {
        val many = (1..20).map { "$it Mill Lane" }
        assertEquals(AddressSuggestions.MAX_MATCHES, AddressSuggestions.match(many, "mill").size)
    }

    @Test
    fun commasInQuery_areSeparators() {
        assertEquals(listOf("9 High Street, York"), AddressSuggestions.match(recent, "high,york"))
    }
}
