package app.siteproof.ui

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.core.app.ActivityOptionsCompat
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.AppContainer
import app.siteproof.BuildConfig
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.files.TestImages
import app.siteproof.data.report.FakePdfOutput
import app.siteproof.domain.model.BusinessDetails
import app.siteproof.domain.model.JobInput
import app.siteproof.ui.theme.SiteproofTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/** S-1: Settings, and the business profile shown on client reports. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val container by lazy {
        AppContainer(
            context = ApplicationProvider.getApplicationContext<Context>(),
            clock = Clock.fixed(Instant.parse("2026-12-05T11:00:00Z"), ZoneOffset.UTC),
            databaseFactory = { Room.inMemoryDatabaseBuilder(it, SiteproofDatabase::class.java).build() },
            mediaRoot = temp.newFolder("media"),
            pdfOutput = FakePdfOutput(),
            settingsFile = temp.root.resolve("settings.preferences_pb"),
        )
    }

    /** What the system photo picker returns in these tests. */
    private var picked: Uri? = null

    private val registryOwner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                @Suppress("UNCHECKED_CAST")
                dispatchResult(requestCode, picked as O)
            }
        }
    }

    @After
    fun tearDown() = container.database.close()

    private fun waitForText(text: String, substring: Boolean = false) {
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitForDescription(text: String) {
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription(text)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitUntilGone(text: String) {
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }
    }

    private fun field(label: String) = compose.onNode(hasSetTextAction() and hasText(label, substring = true))

    private fun profile() = runBlocking { container.businessProfileRepository.profile.first() }

    private fun openSettings() {
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
                SiteproofTheme { SiteproofApp(container) }
            }
        }
        waitForDescription("Settings")
        compose.onNodeWithContentDescription("Settings").performClick()
        waitForText("Business profile")
    }

    private fun openProfile() {
        openSettings()
        compose.onNodeWithText("Business profile").performClick()
        waitForText("Choose logo")
    }

    @Test
    fun settings_summarisesEachPlace_andShowsTheVersion() {
        openSettings()

        compose.onNodeWithText("Add your business name and logo to client reports").assertExists()
        compose.onNodeWithText("Never backed up").assertExists()
        compose.onNodeWithText("Nothing deleted").assertExists()
        compose.onNodeWithText("Siteproof ${BuildConfig.VERSION_NAME}").performScrollTo().assertExists()
    }

    @Test
    fun settings_leadsToBackupAndToRecentlyDeleted() {
        runBlocking {
            val id = container.jobRepository.create(JobInput("Old shed"))
            container.jobRepository.moveToRecentlyDeleted(id)
        }
        openSettings()
        waitForText("1 job · kept for 30 days")

        compose.onNodeWithText("Recently deleted").performClick()
        waitForText("Old shed")
        compose.onNodeWithContentDescription("Back").performClick()
        waitForText("Backup and restore")
        compose.onNodeWithText("Backup and restore").performClick()
        waitForText("Back up now")
    }

    @Test
    fun businessDetails_areSaved_andShownInSettings() {
        openProfile()

        field("Business name").performTextInput("Rivera Electric")
        field("Phone").performTextInput("555 0100")
        field("Email").performTextInput("jo@rivera.example")
        field("Licence number").performScrollTo().performTextInput("EC-12345")
        compose.onNodeWithText("Save").performClick()

        waitForText("Backup and restore") // back on Settings
        compose.onNodeWithText("Rivera Electric").assertExists()
        assertEquals(
            BusinessDetails(name = "Rivera Electric", phone = "555 0100", email = "jo@rivera.example", licenceNumber = "EC-12345"),
            profile().details,
        )

        // Opening it again starts from what was saved.
        compose.onNodeWithText("Business profile").performClick()
        waitForText("Choose logo")
        field("Business name").assertExists()
        compose.onNodeWithText("Rivera Electric").assertExists()
    }

    @Test
    fun aMistypedEmail_isPointedOut_andNothingIsSaved() {
        openProfile()

        field("Email").performTextInput("jo@rivera")
        compose.onNodeWithText("Save").performClick()

        waitForText("This doesn’t look like an email address.")
        assertEquals(BusinessDetails(), profile().details)

        field("Email").performTextReplacement("jo@rivera.example")
        waitUntilGone("This doesn’t look like an email address.")
        compose.onNodeWithText("Save").performClick()
        waitForText("Backup and restore")
        assertEquals("jo@rivera.example", profile().details.email)
    }

    @Test
    fun leavingWithUnsavedChanges_asksFirst() {
        openProfile()
        field("Business name").performTextInput("Rivera Electric")

        compose.onNodeWithContentDescription("Close").performClick()
        waitForText("Discard changes?")
        compose.onNodeWithText("Keep editing").performClick()
        compose.onNodeWithText("Rivera Electric").assertExists()

        compose.onNodeWithContentDescription("Close").performClick()
        compose.onNodeWithText("Discard").performClick()
        waitForText("Add your business name and logo to client reports")
        assertEquals(BusinessDetails(), profile().details)
    }

    @Test
    fun aLogo_isChosen_shown_andRemoved() {
        picked = Uri.fromFile(TestImages.jpeg(File(temp.root, "logo.jpg"), width = 300, height = 100))
        openProfile()

        compose.onNodeWithText("Choose logo").performClick()
        waitForDescription("Your logo")
        compose.onNodeWithText("Change").assertExists()
        val stored = profile().logoPath
        assertNotNull(stored)
        assertEquals(3f, profile().logoAspect, 0.02f)

        compose.onNodeWithText("Remove").performClick()
        waitForText("No logo yet")
        assertNull(profile().logoPath)
        assertEquals(emptyList<String>(), File(container.mediaStorage.root, "branding").list().orEmpty().toList())
    }

    @Test
    fun aFileThatIsNotAPicture_isRefused_withAPlainMessage() {
        picked = Uri.fromFile(File(temp.root, "notes.txt").apply { writeText("not a picture") })
        openProfile()

        compose.onNodeWithText("Choose logo").performClick()

        waitForText("That file isn’t a picture Siteproof can read. Try a PNG or JPEG.")
        assertNull(profile().logoPath)
    }

    @Test
    fun cancellingThePicker_changesNothing() {
        picked = null
        openProfile()

        compose.onNodeWithText("Choose logo").performClick()

        compose.onNodeWithText("No logo yet").assertExists()
        assertNull(profile().logoPath)
    }

    @Test
    fun aLogoOnly_isSummarisedInSettings() {
        runBlocking {
            TestImages.jpeg(File(temp.root, "logo.jpg"), width = 120, height = 120).inputStream().use {
                container.businessProfileRepository.setLogo(it)
            }
        }
        openSettings()
        waitForText("Logo added")
        assertEquals(1, compose.onAllNodesWithText("Logo added").fetchSemanticsNodes().size)
    }
}
