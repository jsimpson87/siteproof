package app.siteproof.ui

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.ActivityOptionsCompat
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.AppContainer
import app.siteproof.data.backup.LastBackupStore
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.files.TestImages
import app.siteproof.data.report.FakePdfOutput
import app.siteproof.domain.model.ClientInput
import app.siteproof.domain.model.JobInput
import app.siteproof.domain.model.NoteInput
import app.siteproof.ui.backup.BackupFiles
import app.siteproof.ui.theme.SiteproofTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/** B-1: backing up everything to a file the user picks, and restoring from one. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BackupRestoreTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val clock = Clock.fixed(Instant.parse("2026-12-05T17:00:00Z"), ZoneOffset.UTC)

    /** Documents the system pickers would hand out, kept in memory. */
    private class FakeBackupFiles : BackupFiles {
        val documents = mutableMapOf<Uri, ByteArray>()
        val deleted = mutableListOf<Uri>()
        var failWrites = false

        override fun openOutput(uri: Uri): OutputStream =
            if (failWrites) {
                object : OutputStream() {
                    override fun write(b: Int) = throw IOException("disk full")
                }
            } else {
                object : ByteArrayOutputStream() {
                    override fun close() {
                        super.close()
                        documents[uri] = toByteArray()
                    }
                }
            }

        override fun openInput(uri: Uri): InputStream =
            documents[uri]?.inputStream() ?: throw FileNotFoundException(uri.toString())

        override fun size(uri: Uri): Long? = documents[uri]?.size?.toLong()

        override fun delete(uri: Uri) {
            deleted += uri
            documents.remove(uri)
        }
    }

    private class MemoryLastBackup : LastBackupStore {
        override val lastBackupAt: StateFlow<Instant?> = MutableStateFlow(null)
        override fun set(instant: Instant) {
            (lastBackupAt as MutableStateFlow).value = instant
        }
    }

    private val files = FakeBackupFiles()

    private fun container(mediaFolder: String, lastBackup: LastBackupStore? = null) = AppContainer(
        context = ApplicationProvider.getApplicationContext<Context>(),
        clock = clock,
        databaseFactory = { Room.inMemoryDatabaseBuilder(it, SiteproofDatabase::class.java).build() },
        mediaRoot = temp.newFolder(mediaFolder),
        pdfOutput = FakePdfOutput(),
        lastBackupStoreOverride = lastBackup,
        backupFilesOverride = files,
        freeBytesOverride = { Long.MAX_VALUE }, // Robolectric's StorageManager reports no space
        settingsFile = temp.root.resolve("$mediaFolder-settings.preferences_pb"),
    )

    private val container by lazy { container("media") }

    /** Another phone, whose backup this one restores. */
    private val otherPhone by lazy { container("other-media", MemoryLastBackup()) }

    private val backupUri: Uri = Uri.parse("content://test.documents/Siteproof-backup.zip")
    private var pickedUri: Uri? = backupUri
    private val launched = mutableListOf<Any?>()

    private val registryOwner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                launched += if (contract is ActivityResultContracts.OpenDocument) (input as Array<*>).toList() else input
                @Suppress("UNCHECKED_CAST")
                dispatchResult(requestCode, pickedUri as O)
            }
        }
    }

    @After
    fun tearDown() {
        container.database.close()
        if (otherPhoneUsed) otherPhone.database.close()
    }

    private var otherPhoneUsed = false

    private fun AppContainer.seedJob(title: String = "Panel upgrade"): String = runBlocking {
        val client = clientRepository.create(ClientInput("Rivera residence"))
        val id = jobRepository.create(JobInput(title, siteAddress = "14 Elm St", clientId = client))
        val shot = TestImages.jpeg(temp.root.resolve("seed/${System.nanoTime()}.jpg"), width = 400, height = 300)
        photoRepository.addPhoto(id, shot, Instant.parse("2026-12-05T08:22:00Z"))
        entryRepository.add(id, NoteInput("Breaker discoloured"))
        id
    }

    /** A backup made on the other phone, waiting in the file picker. */
    private fun backupFromOtherPhone(title: String = "Panel upgrade") {
        otherPhoneUsed = true
        otherPhone.seedJob(title)
        runBlocking {
            val out = ByteArrayOutputStream()
            otherPhone.backupManager.export(out)
            files.documents[backupUri] = out.toByteArray()
        }
    }

    private fun waitForText(text: String, substring: Boolean = false) {
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }
    }

    /** The dialog's button, not the "Restore" section heading. */
    private fun restoreButton() = compose.onNode(hasText("Restore") and hasClickAction())

    private fun openBackup() {
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
                SiteproofTheme { SiteproofApp(container) }
            }
        }
        // Jobs → Settings → Backup and restore (S-1 moved it into Settings).
        compose.onNodeWithContentDescription("Settings").performClick()
        waitForText("Backup and restore")
        compose.onNodeWithText("Backup and restore").performClick()
        waitForText("Back up now")
    }

    @Test
    fun settings_opensBackup_showingWhatWouldBeSaved() {
        container.seedJob()
        openBackup()

        waitForText("Never backed up")
        waitForText("1 job · 1 client · 1 photo · about", substring = true)
        compose.onNodeWithText("Nothing already on this phone is changed or removed.", substring = true).assertExists()
    }

    @Test
    fun anEmptyPhone_saysThereIsNothingToBackUpYet() {
        openBackup()
        waitForText("Nothing to back up yet.")
    }

    @Test
    fun backUpNow_savesTheFileWithTodaysName_andRecordsWhen() {
        container.seedJob()
        openBackup()

        compose.onNodeWithText("Back up now").performClick()
        waitForText("Backup saved", substring = true)

        assertEquals(listOf<Any?>("Siteproof backup 2026-12-05.zip"), launched)
        val saved = files.documents.getValue(backupUri)
        assertTrue(saved.size > 1000)
        waitForText("Last backup Dec 5, 2026")
        assertEquals(Instant.parse("2026-12-05T17:00:00Z"), container.backupManager.lastBackupAt.value)
    }

    @Test
    fun aBackupThatCannotBeWritten_isRemoved_andTheUserIsTold() {
        container.seedJob()
        files.failWrites = true
        openBackup()

        compose.onNodeWithText("Back up now").performClick()
        waitForText("Backup not saved", substring = true)

        assertEquals(listOf(backupUri), files.deleted)
        compose.onNodeWithText("Never backed up").assertExists()
    }

    @Test
    fun cancellingThePicker_doesNothing() {
        container.seedJob()
        pickedUri = null
        openBackup()

        compose.onNodeWithText("Back up now").performClick()
        compose.onNodeWithText("Choose backup file").performScrollTo().performClick()
        compose.waitForIdle()

        assertTrue(files.documents.isEmpty())
        compose.onNodeWithText("Back up now").assertExists()
        assertEquals(0, compose.onAllNodesWithText("Restore this backup?").fetchSemanticsNodes().size)
    }

    @Test
    fun restore_asksFirst_thenAddsTheJobWithItsPhotoAndNote() {
        backupFromOtherPhone("Kitchen rewire")
        openBackup()

        compose.onNodeWithText("Choose backup file").performScrollTo().performClick()
        waitForText("Restore this backup?")
        assertEquals(listOf<Any?>(listOf("application/zip", "application/x-zip-compressed", "application/octet-stream")), launched)
        compose.onNodeWithText("Made Dec 5, 2026", substring = true).assertExists()
        compose.onNodeWithText("It adds 1 job, 1 client, 1 photo, 1 note.").assertExists()

        restoreButton().performClick()
        waitForText("Restored 1 job, 1 client, 1 photo, 1 note")

        val jobs = runBlocking { container.backupManager.totals.first() }
        assertEquals(1, jobs.jobs)
        assertEquals(1, jobs.photos)
        compose.onNodeWithContentDescription("Back").performClick() // to Settings
        waitForText("Business profile")
        compose.onNodeWithContentDescription("Back").performClick() // to Jobs
        waitForText("Kitchen rewire")
    }

    @Test
    fun cancellingTheConfirmation_restoresNothing() {
        backupFromOtherPhone()
        openBackup()

        compose.onNodeWithText("Choose backup file").performScrollTo().performClick()
        waitForText("Restore this backup?")
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()

        assertEquals(0, runBlocking { container.backupManager.totals.first() }.jobs)
        compose.onNodeWithText("Choose backup file").assertExists()
    }

    @Test
    fun restoringTheSameBackupAgain_saysEverythingIsAlreadyHere() {
        backupFromOtherPhone()
        openBackup()
        compose.onNodeWithText("Choose backup file").performScrollTo().performClick()
        waitForText("Restore this backup?")
        restoreButton().performClick()
        waitForText("Restored", substring = true)

        compose.onNodeWithText("Choose backup file").performScrollTo().performClick()
        waitForText("Everything in this backup is already on this phone.")
    }

    @Test
    fun aFileThatIsNotABackup_isRefusedWithAReason() {
        files.documents[backupUri] = "just some text".toByteArray()
        openBackup()

        compose.onNodeWithText("Choose backup file").performScrollTo().performClick()
        waitForText("Nothing was restored")
        // The outcome is scrolled into view, though the user had scrolled down to Restore.
        compose.onNodeWithText("That file isn’t a Siteproof backup.").assertIsDisplayed()

        compose.onNodeWithContentDescription("Dismiss").performClick()
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodesWithText("Nothing was restored").fetchSemanticsNodes().size)
    }

    @Test
    fun aDamagedBackup_isRefused_andNothingChanges() {
        backupFromOtherPhone()
        val good = files.documents.getValue(backupUri)
        // Cut off half-way, as by an interrupted copy. (Losing only the zip's index at the very
        // end is harmless: every entry is still complete and checked, so that restores fine.)
        files.documents[backupUri] = good.copyOf(good.size / 2)
        openBackup()

        compose.onNodeWithText("Choose backup file").performScrollTo().performClick()
        waitForText("Nothing was restored")
        compose.onNodeWithText("damaged or incomplete", substring = true).assertExists()
        assertEquals(0, runBlocking { container.backupManager.totals.first() }.jobs)
    }
}
