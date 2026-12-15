package app.siteproof.ui.navigation

import app.siteproof.domain.model.EntryKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationTest {

    @Test
    fun routes_roundTripThroughEncoding() {
        listOf(
            Route.Jobs,
            Route.Settings,
            Route.BusinessProfile,
            Route.Backup,
            Route.RecentlyDeleted,
            Route.JobDetail("0f8c0a6e-1111-4c2b-9d3e-2a6f1b7c9d00"),
            Route.JobEditor(null),
            Route.JobEditor("abc"),
            Route.Camera("job-1"),
            Route.Record("job-1"),
            Route.Report("job-1"),
            Route.Photo("job-1", "photo-9"),
            Route.Entry("job-1", EntryKind.NOTE, null),
            Route.Entry("job-1", EntryKind.MEASUREMENT, "entry-4"),
        ).forEach { assertEquals(it, decodeRoute(it.encode())) }
    }

    @Test
    fun decode_unknownOrMalformed_fallsBackToJobs() {
        assertEquals(Route.Jobs, decodeRoute(""))
        assertEquals(Route.Jobs, decodeRoute("job/"))
        assertEquals(Route.Jobs, decodeRoute("settings/x"))
        assertEquals(Route.Jobs, decodeRoute("business/"))
        assertEquals(Route.Jobs, decodeRoute("camera/"))
        assertEquals(Route.Jobs, decodeRoute("record/"))
        assertEquals(Route.Jobs, decodeRoute("report/"))
        assertEquals(Route.Jobs, decodeRoute("backup/"))
        assertEquals(Route.Jobs, decodeRoute("deleted/x"))
        assertEquals(Route.Jobs, decodeRoute("photo/job-1"))
        assertEquals(Route.Jobs, decodeRoute("photo/job-1/"))
        assertEquals(Route.Jobs, decodeRoute("photo/a/b/c"))
        assertEquals(Route.Jobs, decodeRoute("entry/NOTE/job-1"))
        assertEquals(Route.Jobs, decodeRoute("entry/NOTE//"))
        assertEquals(Route.Jobs, decodeRoute("entry/VOICE/job-1/"))
        assertEquals(Route.Jobs, decodeRoute("entry/NOTE/a/b/c"))
    }

    @Test
    fun backStack_neverPopsRoot() {
        val stack = BackStack.of()
        assertEquals(Route.Jobs, stack.top)
        assertFalse(stack.pop())
        assertEquals(listOf<Route>(Route.Jobs), stack.entries.toList())
    }

    @Test
    fun backStack_pushPopAndReplaceTop() {
        val stack = BackStack.of(Route.Jobs)
        stack.push(Route.JobEditor(null))
        stack.replaceTop(Route.JobDetail("new"))
        assertEquals(listOf(Route.Jobs, Route.JobDetail("new")), stack.entries.toList())
        assertTrue(stack.pop())
        assertEquals(Route.Jobs, stack.top)
    }

    @Test
    fun restoredBackStack_dropsTheRecorder_soNothingStartsRecordingByItself() {
        val restored = BackStack.Saver.restore(listOf("jobs", "job/a", "record/a"))!!
        assertEquals(listOf(Route.Jobs, Route.JobDetail("a")), restored.entries.toList())
    }
}
