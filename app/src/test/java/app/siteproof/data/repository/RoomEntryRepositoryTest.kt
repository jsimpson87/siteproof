package app.siteproof.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.domain.model.EntryInputError
import app.siteproof.domain.model.EntryNotFoundException
import app.siteproof.domain.model.InvalidEntryInputException
import app.siteproof.domain.model.JobInput
import app.siteproof.domain.model.JobNotFoundException
import app.siteproof.domain.model.Measurement
import app.siteproof.domain.model.MeasurementInput
import app.siteproof.domain.model.Note
import app.siteproof.domain.model.NoteInput
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class RoomEntryRepositoryTest {

    private lateinit var db: SiteproofDatabase
    private lateinit var jobs: RoomJobRepository
    private lateinit var entries: RoomEntryRepository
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
        jobs = RoomJobRepository(db, clock) { "job-${++nextId}" }
        entries = RoomEntryRepository(db, clock) { "entry-${++nextId}" }
    }

    @After
    fun tearDown() = db.close()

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
    fun add_savesNotesAndMeasurementsInOrder_normalized() = runTest {
        val jobId = jobs.create(JobInput("Panel upgrade"))
        now = start.plusSeconds(60)
        val noteId = entries.add(jobId, NoteInput("  Main breaker discoloured.\nReplace cable. "))
        now = start.plusSeconds(120)
        val measureId = entries.add(jobId, MeasurementInput(" Service  drop clearance", "3.2  m "))

        val list = entries.observeEntries(jobId).first()
        assertEquals(
            listOf(
                Note(noteId, jobId, "Main breaker discoloured.\nReplace cable.", start.plusSeconds(60), start.plusSeconds(60)),
                Measurement(measureId, jobId, "Service drop clearance", "3.2 m", start.plusSeconds(120), start.plusSeconds(120)),
            ),
            list,
        )
        val job = jobs.observeJob(jobId).first()!!
        assertEquals("notes and measurements count on the job", 2, job.noteCount)
        assertEquals(0, job.photoCount)
        assertEquals("job is touched", start.plusSeconds(120), job.updatedAt)
    }

    @Test
    fun add_rejectsInvalidInput_andSavesNothing() = runTest {
        val jobId = jobs.create(JobInput("Panel upgrade"))
        val e = expectFailure { entries.add(jobId, MeasurementInput("", "")) }
        assertEquals(
            setOf(EntryInputError.LABEL_REQUIRED, EntryInputError.VALUE_REQUIRED),
            (e as InvalidEntryInputException).errors,
        )
        assertEquals(emptyList<Any>(), entries.observeEntries(jobId).first())
    }

    @Test
    fun add_toAMissingOrDeletedJob_fails() = runTest {
        assertEquals(JobNotFoundException::class, expectFailure { entries.add("nope", NoteInput("x")) }::class)
        val jobId = jobs.create(JobInput("Gone"))
        jobs.moveToRecentlyDeleted(jobId)
        assertEquals(JobNotFoundException::class, expectFailure { entries.add(jobId, NoteInput("x")) }::class)
    }

    @Test
    fun update_changesTheText_butKeepsTheTimelinePosition() = runTest {
        val jobId = jobs.create(JobInput("Panel upgrade"))
        val id = entries.add(jobId, MeasurementInput("Width", "1.2 m"))
        now = start.plusSeconds(3600)

        entries.update(id, MeasurementInput("Window width", "1.25 m"))

        val m = entries.get(id) as Measurement
        assertEquals("Window width", m.label)
        assertEquals("1.25 m", m.value)
        assertEquals(start, m.capturedAt)
        assertEquals(start.plusSeconds(3600), m.updatedAt)
        assertEquals(start.plusSeconds(3600), jobs.observeJob(jobId).first()!!.updatedAt)
    }

    @Test
    fun update_ofAnotherKindOrAMissingEntry_fails() = runTest {
        val jobId = jobs.create(JobInput("Panel upgrade"))
        val id = entries.add(jobId, NoteInput("Note"))
        assertEquals(EntryNotFoundException::class, expectFailure { entries.update(id, MeasurementInput("a", "b")) }::class)
        assertEquals(EntryNotFoundException::class, expectFailure { entries.update("nope", NoteInput("x")) }::class)
        assertEquals("unchanged", "Note", (entries.get(id) as Note).text)
    }

    @Test
    fun delete_removesTheEntry_andUnknownIdsFail() = runTest {
        val jobId = jobs.create(JobInput("Panel upgrade"))
        val keep = entries.add(jobId, NoteInput("Keep"))
        val gone = entries.add(jobId, NoteInput("Gone"))

        entries.delete(gone)

        assertEquals(listOf(keep), entries.observeEntries(jobId).first().map { it.id })
        assertNull(entries.get(gone))
        assertEquals(EntryNotFoundException::class, expectFailure { entries.delete(gone) }::class)
        assertEquals(1, jobs.observeJob(jobId).first()!!.noteCount)
    }

    @Test
    fun entriesOfADeletedJob_areHidden_andComeBackWithIt() = runTest {
        val jobId = jobs.create(JobInput("Panel upgrade"))
        val id = entries.add(jobId, NoteInput("Note"))
        jobs.moveToRecentlyDeleted(jobId)
        assertNull(entries.get(id))
        assertThrows(EntryNotFoundException::class.java) { kotlinx.coroutines.runBlocking { entries.update(id, NoteInput("y")) } }
        jobs.restore(jobId)
        assertEquals("Note", (entries.get(id) as Note).text)
    }
}
