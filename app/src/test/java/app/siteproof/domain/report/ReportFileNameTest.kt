package app.siteproof.domain.report

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportFileNameTest {

    @Test
    fun plainTitle_keepsItsWords() {
        assertEquals("Panel upgrade 200 A - work report.pdf", ReportFileName.of("Panel upgrade, 200 A", "work report"))
    }

    @Test
    fun charactersOtherAppsChokeOn_areDropped() {
        assertEquals("Unit 4 Kitchen re-wire - work report.pdf", ReportFileName.of("Unit 4/Kitchen: \"re-wire\" ⚡", "work report"))
        assertEquals("Küche Müller - Arbeitsbericht.pdf", ReportFileName.of("Küche Müller", "Arbeitsbericht"))
    }

    @Test
    fun nothingUsable_fallsBackToTheSuffix() {
        assertEquals("work report.pdf", ReportFileName.of("///", "work report"))
        assertEquals("report.pdf", ReportFileName.of("", "!!!"))
    }

    @Test
    fun longTitles_areShortened() {
        val name = ReportFileName.of("x".repeat(300), "work report")
        assertTrue(name.length <= 84)
        assertTrue(name.endsWith(" - work report.pdf"))
    }
}
