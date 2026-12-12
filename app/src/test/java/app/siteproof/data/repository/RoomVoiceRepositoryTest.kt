package app.siteproof.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.files.MediaStorage
import app.siteproof.domain.model.InvalidRecordingException
import app.siteproof.domain.model.JobInput
import app.siteproof.domain.model.JobNotFoundException
import app.siteproof.domain.model.VoiceNote
import app.siteproof.domain.model.VoiceNoteNotFoundException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class RoomVoiceRepositoryTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var db: SiteproofDatabase
    private lateinit var storage: MediaStorage
    private lateinit var jobs: RoomJobRepository
    private lateinit var voice: RoomVoiceRepository
    private val start = Instant.parse("2026-12-05T08:00:00Z")
    private var now: Instant = start
    private var nextId = 0

    private val clock = object : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?) = this
        override fun instant(): Instant = now
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SiteproofDatabase::class.java).allowMainThreadQueries().build()
        storage = MediaStorage(temp.newFolder("media"))
        jobs = RoomJobRepository(db, clock) { "job-${++nextId}" }
        voice = RoomVoiceRepository(db, storage, clock, Dispatchers.Unconfined) { "id-${++nextId}" }
    }

    @After
    fun tearDown() = db.close()

    /** Stand-in for a recording: the repository stores bytes, it does not decode audio. */
    private fun recording(name: String = "rec.m4a", bytes: Int = 2048): File =
        temp.root.resolve("record/$name").apply {
            parentFile!!.mkdirs()
            writeBytes(ByteArray(bytes) { (it % 251).toByte() })
        }

    private fun mediaFiles(): List<String> =
        storage.root.walkTopDown().filter { it.isFile }.map { it.relativeTo(storage.root).path }.toList()

    private suspend fun expectFailure(block: suspend () -> Unit): Throwable {
        try {
            block()
        } catch (e: Throwable) {
            return e
        }
        fail("expected an exception")
        error("unreachable")
    }

    @Test
    fun add_storesFileAndRows_andRemovesTheRecorderFile() = runTest {
        val jobId = jobs.create(JobInput("Panel upgrade"))
        val source = recording()
        now = start.plusSeconds(600)

        val id = voice.addVoiceNote(jobId, source, durationMs = 42_300, capturedAt = start.plusSeconds(540))

        assertEquals(
            listOf(VoiceNote(id, jobId, "voice/$jobId/$id.m4a", 42_300, start.plusSeconds(540))),
            voice.observeVoiceNotes(jobId).first(),
        )
        assertFalse("recorder's temporary file is removed", source.exists())
        assertEquals(listOf("voice/$jobId/$id.m4a"), mediaFiles())
        val media = db.entryDao().mediaForEntry(id).single()
        assertEquals("audio/mp4", media.mimeType)
        assertEquals(2048L, media.sizeBytes)
        assertEquals(64, media.sha256.length)
        val job = jobs.observeJob(jobId).first()!!
        assertEquals("voice counts with notes", 1, job.noteCount)
        assertEquals(start.plusSeconds(600), job.updatedAt)
    }

    @Test
    fun add_refusesEmptyOrLengthlessRecordings_andCleansUp() = runTest {
        val jobId = jobs.create(JobInput("Panel upgrade"))
        val empty = recording("empty.m4a", bytes = 0)
        assertTrue(expectFailure { voice.addVoiceNote(jobId, empty, 1_000) } is InvalidRecordingException)
        assertFalse(empty.exists())
        val noLength = recording("zero.m4a")
        assertTrue(expectFailure { voice.addVoiceNote(jobId, noLength, 0) } is InvalidRecordingException)
        assertFalse(noLength.exists())
        assertEquals(emptyList<Any>(), voice.observeVoiceNotes(jobId).first())
        assertEquals(emptyList<String>(), mediaFiles())
    }

    @Test
    fun add_toAMissingOrDeletedJob_fails_andStoresNothing() = runTest {
        assertTrue(expectFailure { voice.addVoiceNote("nope", recording(), 1_000) } is JobNotFoundException)
        val jobId = jobs.create(JobInput("Gone"))
        jobs.moveToRecentlyDeleted(jobId)
        val source = recording("b.m4a")
        assertTrue(expectFailure { voice.addVoiceNote(jobId, source, 1_000) } is JobNotFoundException)
        assertFalse(source.exists())
        assertEquals(emptyList<String>(), mediaFiles())
    }

    @Test
    fun voiceNotes_areOldestFirst_andSeparateFromNotes() = runTest {
        val jobId = jobs.create(JobInput("Panel upgrade"))
        val late = voice.addVoiceNote(jobId, recording("1.m4a"), 1_000, start.plusSeconds(120))
        val early = voice.addVoiceNote(jobId, recording("2.m4a"), 2_000, start.plusSeconds(60))
        assertEquals(listOf(early, late), voice.observeVoiceNotes(jobId).first().map { it.id })
    }

    @Test
    fun delete_removesRowsAndFile_andUnknownIdsFail() = runTest {
        val jobId = jobs.create(JobInput("Panel upgrade"))
        val keep = voice.addVoiceNote(jobId, recording("k.m4a"), 1_000)
        val gone = voice.addVoiceNote(jobId, recording("g.m4a"), 1_000)

        voice.delete(gone)

        assertEquals(listOf(keep), voice.observeVoiceNotes(jobId).first().map { it.id })
        assertEquals(listOf("voice/$jobId/$keep.m4a"), mediaFiles())
        assertTrue(expectFailure { voice.delete(gone) } is VoiceNoteNotFoundException)
        assertEquals(1, jobs.observeJob(jobId).first()!!.noteCount)
    }
}
