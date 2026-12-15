package app.siteproof.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.files.MediaFiles
import app.siteproof.data.photo.EncodedPhoto
import app.siteproof.domain.model.EntryInputError
import app.siteproof.domain.model.EntryKind
import app.siteproof.domain.model.EntryNotFoundException
import app.siteproof.domain.model.InvalidEntryInputException
import app.siteproof.domain.model.JobInput
import app.siteproof.domain.model.JobNotFoundException
import app.siteproof.domain.model.MeasurementInput
import app.siteproof.domain.model.NoteInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class RoomEntryRepositoryTest {

    @get:Rule
    val temp = TemporaryFolder()

    private class TestClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = now
    }

    private val clock = TestClock(Instant.parse("2026-12-15T09:00:00Z"))
    private lateinit var db: SiteproofDatabase
    private lateinit var jobs: RoomJobRepository
    private lateinit var photos: RoomPhotoRepository
    private lateinit var entries: RoomEntryRepository
    private var nextId = 0

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SiteproofDatabase::class.java).allowMainThreadQueries().build()
        val files = MediaFiles(temp.newFolder("media"))
        val ids = { "id-${++nextId}" }
        jobs = RoomJobRepository(db, clock, ids)
        photos = RoomPhotoRepository(db, files, clock, Dispatchers.Unconfined, ids)
        entries = RoomEntryRepository(db, files, clock, Dispatchers.Unconfined, ids)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun addNote_andMeasurement_appearOnTimelineInOrder_andCount() = runTest {
        val jobId = jobs.create(JobInput("Rewire"))
        entries.addNote(jobId, NoteInput("  Breaker scorched  "))
        clock.now = clock.now.plusSeconds(60)
        entries.addMeasurement(jobId, MeasurementInput(" Service drop ", "3.2  m"))

        val timeline = photos.observeTimeline(jobId).first()
        assertEquals(listOf(EntryKind.NOTE, EntryKind.MEASUREMENT), timeline.map { it.kind })
        assertEquals("Breaker scorched", timeline[0].body)
        assertEquals("Service drop", timeline[1].caption)
        assertEquals("3.2 m", timeline[1].body)
        val job = jobs.observeJob(jobId).first()!!
        assertEquals(2, job.noteCount)
        assertEquals(clock.now, job.updatedAt)
    }

    @Test
    fun update_changesText_keepsPlaceOnTimeline() = runTest {
        val jobId = jobs.create(JobInput("Rewire"))
        val noteId = entries.addNote(jobId, NoteInput("First"))
        val capturedAt = clock.now
        clock.now = clock.now.plusSeconds(3600)
        entries.updateNote(noteId, NoteInput("Second"))

        val note = photos.observeTimeline(jobId).first().single()
        assertEquals("Second", note.body)
        assertEquals(capturedAt, note.capturedAt)
    }

    @Test
    fun update_wrongKindOrMissing_throwsNotFound() = runTest {
        val jobId = jobs.create(JobInput("Rewire"))
        val noteId = entries.addNote(jobId, NoteInput("A note"))
        for (call in listOf<suspend () -> Unit>(
            { entries.updateMeasurement(noteId, MeasurementInput("x", "1")) },
            { entries.updateNote("nope", NoteInput("x")) },
        )) {
            try {
                call()
                fail("expected EntryNotFoundException")
            } catch (e: EntryNotFoundException) {
                // expected
            }
        }
    }

    @Test
    fun invalidInput_isRejected_andNothingStored() = runTest {
        val jobId = jobs.create(JobInput("Rewire"))
        try {
            entries.addMeasurement(jobId, MeasurementInput("", "1 m"))
            fail("expected InvalidEntryInputException")
        } catch (e: InvalidEntryInputException) {
            assertEquals(setOf(EntryInputError.LABEL_REQUIRED), e.errors)
        }
        assertEquals(emptyList<Any>(), photos.observeTimeline(jobId).first())
    }

    @Test(expected = JobNotFoundException::class)
    fun add_toDeletedJob_throws() = runTest {
        val jobId = jobs.create(JobInput("Rewire"))
        jobs.moveToRecentlyDeleted(jobId)
        entries.addNote(jobId, NoteInput("x"))
    }

    @Test
    fun deleteEntry_removesIt_andAnyPhotoFiles() = runTest {
        val jobId = jobs.create(JobInput("Rewire"))
        val noteId = entries.addNote(jobId, NoteInput("x"))
        val photo = photos.addPhoto(jobId, null, EncodedPhoto(byteArrayOf(1, 2), 1, 1))

        entries.deleteEntry(noteId)
        entries.deleteEntry(photo.entryId)
        assertEquals(emptyList<Any>(), photos.observeTimeline(jobId).first())
        assertFalse(photos.fileFor(photo.relativePath).exists())
    }

    @Test
    fun recentMeasurementLabels_distinct_mostRecentFirst() = runTest {
        val jobId = jobs.create(JobInput("Rewire"))
        entries.addMeasurement(jobId, MeasurementInput("Window width", "1 m"))
        clock.now = clock.now.plusSeconds(1)
        entries.addMeasurement(jobId, MeasurementInput("Ceiling height", "2.4 m"))
        clock.now = clock.now.plusSeconds(1)
        entries.addMeasurement(jobId, MeasurementInput("Window width", "1.1 m"))

        assertEquals(listOf("Window width", "Ceiling height"), entries.recentMeasurementLabels())
    }
}
