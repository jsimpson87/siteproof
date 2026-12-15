package app.siteproof.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.AppContainer
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.files.TestImages
import app.siteproof.data.report.FakePdfOutput
import app.siteproof.domain.model.JobInput
import app.siteproof.ui.theme.SiteproofTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

/** D-1: deleted jobs wait 30 days in Recently deleted, where they can be restored or removed for good. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RecentlyDeletedTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val now = Instant.parse("2026-12-05T17:00:00Z")

    private val container by lazy {
        AppContainer(
            context = ApplicationProvider.getApplicationContext<Context>(),
            clock = Clock.fixed(now, ZoneOffset.UTC),
            databaseFactory = { Room.inMemoryDatabaseBuilder(it, SiteproofDatabase::class.java).build() },
            mediaRoot = temp.newFolder("media"),
            pdfOutput = FakePdfOutput(),
        )
    }

    @After
    fun tearDown() = container.database.close()

    private fun job(title: String, photo: Boolean = false): String = runBlocking {
        val id = container.jobRepository.create(JobInput(title))
        if (photo) {
            container.photoRepository.addPhoto(id, TestImages.jpeg(temp.root.resolve("in/$title.jpg"), width = 40, height = 30))
        }
        id
    }

    private fun deleted(title: String, daysAgo: Long = 0, photo: Boolean = false): String {
        val id = job(title, photo)
        runBlocking {
            container.jobRepository.moveToRecentlyDeleted(id)
            if (daysAgo > 0) container.database.jobDao().softDelete(id, now.minus(Duration.ofDays(daysAgo)).toEpochMilli())
        }
        return id
    }

    private fun waitForText(text: String, substring: Boolean = false) {
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitForNoText(text: String) {
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }
    }

    /** The confirmation dialog's button, not the cards' buttons of the same name. */
    private fun dialogDeleteButton() = compose.onNode(hasText("Delete forever") and hasAnyAncestor(isDialog()))

    private fun start() {
        compose.setContent { SiteproofTheme { SiteproofApp(container) } }
    }

    private fun openRecentlyDeleted() {
        start()
        waitForText("Recently deleted")
        compose.onNodeWithText("Recently deleted").performScrollTo().performClick()
        waitForText("Removed for good after 30 days")
    }

    @Test
    fun noLinkInTheJobsList_whileNothingIsDeleted() {
        job("Fence")
        start()
        waitForText("Fence")
        assertEquals(0, compose.onAllNodesWithText("Recently deleted").fetchSemanticsNodes().size)
    }

    @Test
    fun deletingAJob_putsItInRecentlyDeleted_withThirtyDaysLeft() {
        job("Fence")
        start()
        waitForText("Fence")
        compose.onAllNodesWithText("Fence")[0].performClick()
        // The job screen loads its job first; wait for its header before using the menu.
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasContentDescription("More job actions")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("More job actions").performClick()
        compose.onNodeWithText("Delete job").performClick()
        compose.onNode(hasText("Delete job") and hasClickAction()).performClick()

        waitForText("Recently deleted")
        compose.onNodeWithText("1 job").assertExists()
        compose.onNodeWithText("Recently deleted").performScrollTo().performClick()
        waitForText("Fence")
        compose.onNodeWithText("removed in 30 days", substring = true).assertExists()
    }

    @Test
    fun restore_putsTheJobBackInTheList() {
        deleted("Fence")
        openRecentlyDeleted()

        compose.onNodeWithText("Restore").performClick()
        waitForText("“Fence” restored")
        waitForText("Nothing here")

        compose.onNodeWithContentDescription("Back").performClick()
        waitForText("Fence")
        waitForNoText("Recently deleted")
    }

    @Test
    fun deleteForever_asksFirst_thenRemovesTheJobAndItsPhotos() {
        val id = deleted("Fence", photo = true)
        val photoFolder = container.mediaStorage.root.resolve("photos/$id")
        openRecentlyDeleted()
        compose.onNodeWithText("1 photo", substring = true).assertExists()

        compose.onNode(hasText("Delete forever") and hasClickAction()).performClick()
        waitForText("Delete “Fence” forever?")
        compose.onNodeWithText("Cancel").performClick()
        waitForNoText("Delete “Fence” forever?")
        compose.onNodeWithText("Fence").assertExists()

        compose.onNode(hasText("Delete forever") and hasClickAction()).performClick()
        waitForText("Delete “Fence” forever?")
        dialogDeleteButton().performClick()

        waitForText("“Fence” deleted forever")
        waitForText("Nothing here")
        assertNull(runBlocking { container.database.jobDao().getById(id) })
        assertFalse(photoFolder.exists())
    }

    @Test
    fun deleteAll_removesEveryDeletedJob_butNotLiveOnes() {
        deleted("Fence")
        deleted("Gate", daysAgo = 2)
        job("Shed")
        openRecentlyDeleted()

        compose.onNodeWithText("Delete all").performClick()
        waitForText("Delete 2 jobs forever?")
        dialogDeleteButton().performClick()

        waitForText("2 jobs deleted forever")
        waitForText("Nothing here")
        compose.onNodeWithContentDescription("Back").performClick()
        waitForText("Shed")
    }

    @Test
    fun aJobNearItsEnd_saysSo() {
        deleted("Fence", daysAgo = 29)
        deleted("Gate", daysAgo = 3)
        openRecentlyDeleted()

        compose.onNodeWithText("removed tomorrow", substring = true).assertExists()
        compose.onNodeWithText("removed in 27 days", substring = true).assertExists()
    }

    @Test
    fun jobsOlderThan30Days_areRemovedWhenTheScreenOpens() {
        deleted("Ancient", daysAgo = 31, photo = true)
        deleted("Recent", daysAgo = 1)
        openRecentlyDeleted()

        waitForText("Recent")
        waitForNoText("Ancient")
        assertEquals(1, runBlocking { container.recentlyDeletedRepository.deleteAllForever() })
    }
}
