package app.siteproof.ui

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.AppContainer
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.domain.model.JobInput
import app.siteproof.domain.model.JobStatus
import app.siteproof.ui.theme.SiteproofTheme
import app.siteproof.ui.voice.FakeVoicePlayer
import app.siteproof.ui.voice.FakeVoiceRecorder
import app.siteproof.ui.voice.RecordScreen
import app.siteproof.ui.voice.RecordStatus
import app.siteproof.ui.voice.RecordUiState
import app.siteproof.ui.voice.RecordViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/** C-3: recording voice notes from a job, playing them on the timeline and deleting them. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VoiceNotesTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val recorder = FakeVoiceRecorder()
    private val player = FakeVoicePlayer()

    private val container by lazy {
        AppContainer(
            context = ApplicationProvider.getApplicationContext<Context>(),
            clock = Clock.fixed(Instant.parse("2026-12-05T09:10:00Z"), ZoneOffset.UTC),
            databaseFactory = { Room.inMemoryDatabaseBuilder(it, SiteproofDatabase::class.java).build() },
            mediaRoot = temp.newFolder("media"),
            voiceRecorderFactory = { recorder },
            voicePlayerOverride = player,
        )
    }

    @After
    fun tearDown() = container.database.close()

    private fun grantMicrophone() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).grantPermissions(Manifest.permission.RECORD_AUDIO)
    }

    private fun waitForText(text: String, substring: Boolean = false) {
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitForDescription(text: String) {
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription(text)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitForNoDescription(text: String) {
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription(text)).fetchSemanticsNodes().isEmpty() }
    }

    private fun job(title: String, status: JobStatus = JobStatus.ACTIVE): String = runBlocking {
        val id = container.jobRepository.create(JobInput(title))
        if (status != JobStatus.ACTIVE) container.jobRepository.setStatus(id, status)
        id
    }

    private fun seedVoiceNote(jobId: String, durationMs: Long): String = runBlocking {
        val file = temp.root.resolve("seed/${System.nanoTime()}.m4a").apply {
            parentFile!!.mkdirs()
            writeBytes(ByteArray(512) { 1 })
        }
        container.voiceRepository.addVoiceNote(jobId, file, durationMs)
    }

    private fun voiceNotes(jobId: String) = runBlocking { container.voiceRepository.observeVoiceNotes(jobId).first() }

    private fun launchAndOpenJob(title: String) {
        compose.setContent { SiteproofTheme { SiteproofApp(container) } }
        waitForText(title)
        compose.onAllNodesWithText(title).onFirst().performClick()
        waitForText("Edit")
    }

    private fun startRecording(title: String) {
        launchAndOpenJob(title)
        compose.onNodeWithContentDescription("Record voice note").performClick()
        waitForText("RECORDING")
    }

    private val hasOptionsAction = SemanticsMatcher("has 'Voice note options' click label") {
        it.config.getOrNull(SemanticsActions.OnClick)?.label == "Voice note options"
    }

    @Test
    fun dock_offersVoiceAlongsideTheOthers() {
        job("Panel upgrade")
        launchAndOpenJob("Panel upgrade")
        compose.onNodeWithContentDescription("Record voice note").assertIsDisplayed()
        compose.onNodeWithContentDescription("Add note").assertIsDisplayed()
        compose.onNodeWithContentDescription("Take photo").assertIsDisplayed()
        compose.onNodeWithContentDescription("Add measurement").assertIsDisplayed()
        waitForText("Use Voice, Note, Photo or Measure below", substring = true)
    }

    @Test
    fun recordThenStop_addsTheVoiceNoteToTheTimeline() {
        val jobId = job("Panel upgrade")
        grantMicrophone()
        startRecording("Panel upgrade")
        recorder.elapsed = 42_300

        compose.onNodeWithContentDescription("Stop and save").performClick()

        waitForDescription("Play voice note, 42 seconds")
        val saved = voiceNotes(jobId).single()
        assertEquals(42_300L, saved.durationMs)
        assertEquals(Instant.parse("2026-12-05T09:10:00Z"), saved.capturedAt)
        assertFalse("recorder's temporary file is removed", recorder.startedTarget!!.exists())
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Stop and save").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithContentDescription("Play voice note, 42 seconds").assertIsDisplayed()
    }

    @Test
    fun cancel_asksFirst_thenDiscardsTheRecording() {
        val jobId = job("Panel upgrade")
        grantMicrophone()
        startRecording("Panel upgrade")

        compose.onNodeWithContentDescription("Cancel recording").performClick()
        waitForText("Discard this recording?")
        compose.onNodeWithText("Keep recording").performClick()
        waitForText("RECORDING")
        compose.onNodeWithContentDescription("Cancel recording").performClick()
        compose.onNode(hasText("Discard") and hasAnyAncestor(isDialog())).performClick()

        waitForText("Edit")
        assertTrue(recorder.released)
        assertFalse(recorder.startedTarget!!.exists())
        assertEquals(0, voiceNotes(jobId).size)
    }

    @Test
    fun leavingTheApp_whileRecording_savesTheRecording() {
        val jobId = job("Panel upgrade")
        grantMicrophone()
        startRecording("Panel upgrade")
        recorder.elapsed = 5_000

        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED) // app sent to the background
        compose.waitUntil(5_000) { voiceNotes(jobId).isNotEmpty() }
        assertEquals(5_000L, voiceNotes(jobId).single().durationMs)
    }

    @Test
    fun reachingTheTimeLimit_stopsAndSaves_andSaysSo() {
        val jobId = job("Panel upgrade")
        grantMicrophone()
        recorder.elapsed = RecordViewModel.MAX_DURATION_MS
        launchAndOpenJob("Panel upgrade")
        compose.onNodeWithContentDescription("Record voice note").performClick()

        waitForText("Recording stopped at 10 minutes and was saved.")
        compose.onNodeWithText("OK").performClick()
        waitForDescription("Play voice note, 10 minutes")
        assertEquals(RecordViewModel.MAX_DURATION_MS, voiceNotes(jobId).single().durationMs)
    }

    @Test
    fun microphoneInUse_explainsWhy() {
        job("Panel upgrade")
        grantMicrophone()
        recorder.failStart = true
        launchAndOpenJob("Panel upgrade")
        compose.onNodeWithContentDescription("Record voice note").performClick()
        waitForText("The microphone can't be used", substring = true)
    }

    @Test
    fun recordScreen_withoutMicrophoneAccess_offersSettings() {
        compose.setContent {
            SiteproofTheme {
                RecordScreen(RecordUiState(RecordStatus.IDLE), permitted = false, onStop = {}, onDiscard = {}, onClose = {}, onOpenSettings = {})
            }
        }
        waitForText("Microphone access is off")
        compose.onNodeWithText("Open settings").assertIsDisplayed()
        assertEquals(0, compose.onAllNodes(hasContentDescription("Stop and save")).fetchSemanticsNodes().size)
    }

    @Test
    fun playButton_playsAndPauses() {
        val jobId = job("Panel upgrade")
        seedVoiceNote(jobId, 65_000)
        launchAndOpenJob("Panel upgrade")

        waitForDescription("Play voice note, 1 minute 5 seconds")
        compose.onNodeWithContentDescription("Play voice note, 1 minute 5 seconds").performClick()
        waitForDescription("Pause voice note")
        assertEquals(voiceNotes(jobId).single().relativePath, player.state.value.path)
        compose.onNodeWithContentDescription("Pause voice note").performClick()
        waitForDescription("Play voice note, 1 minute 5 seconds")
    }

    @Test
    fun unplayableRecording_saysSo() {
        val jobId = job("Panel upgrade")
        seedVoiceNote(jobId, 3_000)
        launchAndOpenJob("Panel upgrade")
        waitForDescription("Play voice note, 3 seconds")
        player.fail(voiceNotes(jobId).single().relativePath)
        waitForText("This recording can't be played.")
    }

    @Test
    fun deleteFromOptions_afterConfirming_removesNoteAndFile() {
        val jobId = job("Panel upgrade")
        seedVoiceNote(jobId, 3_000)
        launchAndOpenJob("Panel upgrade")
        waitForDescription("Play voice note, 3 seconds")
        val file = container.mediaStorage.resolve(voiceNotes(jobId).single().relativePath)
        assertTrue(file.isFile)

        compose.onNode(hasOptionsAction).performClick()
        waitForText("Voice note")
        compose.onNode(hasText("Delete voice note") and hasAnyAncestor(isDialog())).performClick()
        waitForText("Delete this voice note?")
        compose.onNode(hasText("Delete voice note") and hasAnyAncestor(isDialog())).performClick()

        waitForNoDescription("Play voice note, 3 seconds")
        assertEquals(0, voiceNotes(jobId).size)
        assertFalse(file.exists())
    }

    @Test
    fun archivedJob_canPlayVoiceNotes_butHasNoVoiceButton() {
        val jobId = job("Old job")
        seedVoiceNote(jobId, 3_000)
        runBlocking { container.jobRepository.setStatus(jobId, JobStatus.ARCHIVED) }
        compose.setContent { SiteproofTheme { SiteproofApp(container) } }
        waitForText("Archived", substring = true)
        compose.onAllNodesWithText("Archived", substring = true).onFirst().performClick()
        waitForText("Old job")
        compose.onNodeWithText("Old job").performClick()

        waitForDescription("Play voice note, 3 seconds")
        assertEquals(0, compose.onAllNodes(hasContentDescription("Record voice note")).fetchSemanticsNodes().size)
    }
}
