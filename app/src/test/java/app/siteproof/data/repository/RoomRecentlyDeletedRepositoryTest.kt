package app.siteproof.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.files.MediaStorage
import app.siteproof.data.files.TestImages
import app.siteproof.domain.model.ClientInput
import app.siteproof.domain.model.DeletedJob
import app.siteproof.domain.model.JobInput
import app.siteproof.domain.model.JobNotFoundException
import app.siteproof.domain.model.JobStatus
import app.siteproof.domain.model.NoteInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoomRecentlyDeletedRepositoryTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var db: SiteproofDatabase
    private lateinit var storage: MediaStorage
    private lateinit var jobs: RoomJobRepository
    private lateinit var clients: RoomClientRepository
    private lateinit var photos: RoomPhotoRepository
    private lateinit var voice: RoomVoiceRepository
    private lateinit var entries: RoomEntryRepository
    private lateinit var deleted: RoomRecentlyDeletedRepository
    private var now: Instant = Instant.parse("2026-12-01T09:00:00Z")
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
        clients = RoomClientRepository(db, clock) { "client-${++nextId}" }
        photos = RoomPhotoRepository(db, storage, clock, Dispatchers.Unconfined) { "id-${++nextId}" }
        voice = RoomVoiceRepository(db, storage, clock, Dispatchers.Unconfined) { "id-${++nextId}" }
        entries = RoomEntryRepository(db, clock)
        deleted = RoomRecentlyDeletedRepository(db, storage, clock, Dispatchers.Unconfined)
    }

    @After
    fun tearDown() = db.close()

    private fun mediaFiles(): List<String> =
        storage.root.walkTopDown().filter { it.isFile }.map { it.relativeTo(storage.root).invariantSeparatorsPath }.sorted().toList()

    /** A job with a client, a photo, a voice note and a note. */
    private suspend fun fullJob(title: String): String {
        val client = clients.create(ClientInput("Client of $title"))
        val id = jobs.create(JobInput(title, siteAddress = "1 High St", clientId = client))
        photos.addPhoto(id, TestImages.jpeg(temp.root.resolve("in/${++nextId}.jpg"), width = 40, height = 30))
        val recording = temp.root.resolve("in/${++nextId}.m4a").apply {
            parentFile!!.mkdirs()
            writeBytes(ByteArray(2048) { it.toByte() })
        }
        voice.addVoiceNote(id, recording, durationMs = 4000)
        entries.add(id, NoteInput("Note on $title"))
        return id
    }

    private suspend fun expectNotFound(block: suspend () -> Unit) {
        try {
            block()
            fail("Expected JobNotFoundException")
        } catch (_: JobNotFoundException) {
        }
    }

    @Test
    fun deletedJobs_areListedNewestFirst_withTheirCountsAndClient() = runTest {
        val a = fullJob("Kitchen")
        val b = jobs.create(JobInput("Bathroom"))
        jobs.create(JobInput("Still live"))
        jobs.moveToRecentlyDeleted(a)
        now += Duration.ofHours(2)
        jobs.moveToRecentlyDeleted(b)

        val list = deleted.observeJobs().first()

        assertEquals(listOf("Bathroom", "Kitchen"), list.map { it.job.title })
        val kitchen = list[1]
        assertEquals("Client of Kitchen", kitchen.job.clientName)
        assertEquals(1, kitchen.job.photoCount)
        assertEquals(2, kitchen.job.noteCount) // the note and the voice note
        assertEquals(Instant.parse("2026-12-01T09:00:00Z"), kitchen.deletedAt)
        assertEquals(2, deleted.observeCount().first())
    }

    @Test
    fun restore_putsTheJobBackWithItsStatus() = runTest {
        val id = jobs.create(JobInput("Fence"))
        jobs.setStatus(id, JobStatus.COMPLETED)
        jobs.moveToRecentlyDeleted(id)

        deleted.restore(id)

        assertEquals(JobStatus.COMPLETED, jobs.observeJob(id).first()?.status)
        assertTrue(deleted.observeJobs().first().isEmpty())
        assertEquals(0, deleted.observeCount().first())
    }

    @Test
    fun restore_refusesLiveAndUnknownJobs() = runTest {
        val live = jobs.create(JobInput("Live"))
        expectNotFound { deleted.restore(live) }
        expectNotFound { deleted.restore("no-such-job") }
    }

    @Test
    fun deleteForever_removesTheRowsAndEveryFile_andLeavesOtherJobsAlone() = runTest {
        val gone = fullJob("Kitchen")
        val kept = fullJob("Bathroom")
        // A leftover file in the job's folder that no row points at (e.g. after a crash).
        storage.store(ByteArray(10).inputStream(), "photos/$gone/orphan.jpg")
        jobs.moveToRecentlyDeleted(gone)

        deleted.deleteForever(gone)

        assertNull(db.jobDao().getById(gone))
        assertTrue(db.entryDao().mediaForJob(gone).isEmpty())
        assertTrue(mediaFiles().none { gone in it })
        assertFalse(storage.root.resolve("photos/$gone").exists())
        assertFalse(storage.root.resolve("voice/$gone").exists())
        assertEquals(2, mediaFiles().count { kept in it })
        assertEquals(2, db.entryDao().mediaForJob(kept).size)
        // The client stays: it may have other jobs, and clients are managed separately.
        assertEquals(2, db.backupDao().clients().size)
    }

    @Test
    fun deleteForever_refusesAJobThatIsNotDeleted() = runTest {
        val live = fullJob("Live")
        expectNotFound { deleted.deleteForever(live) }
        expectNotFound { deleted.deleteForever("no-such-job") }
        assertEquals(2, mediaFiles().size)
    }

    @Test
    fun deleteAllForever_emptiesRecentlyDeleted_only() = runTest {
        val a = fullJob("A")
        val b = fullJob("B")
        val live = fullJob("Live")
        jobs.moveToRecentlyDeleted(a)
        jobs.moveToRecentlyDeleted(b)

        assertEquals(2, deleted.deleteAllForever())

        assertTrue(deleted.observeJobs().first().isEmpty())
        assertEquals(listOf(live), db.backupDao().jobs().map { it.id })
        assertTrue(mediaFiles().all { live in it })
        assertEquals(2, mediaFiles().size)
    }

    @Test
    fun purgeExpired_removesOnlyJobsDeletedMoreThan30DaysAgo() = runTest {
        val old = fullJob("Old")
        val recent = fullJob("Recent")
        val live = jobs.create(JobInput("Live"))
        jobs.moveToRecentlyDeleted(old)
        now += Duration.ofDays(20)
        jobs.moveToRecentlyDeleted(recent)

        now += Duration.ofDays(10) // "Old" is exactly 30 days: not yet
        assertEquals(0, deleted.purgeExpired())

        now += Duration.ofMinutes(1)
        assertEquals(1, deleted.purgeExpired())

        assertEquals(listOf("Recent"), deleted.observeJobs().first().map { it.job.title })
        assertNull(db.jobDao().getById(old))
        assertTrue(mediaFiles().none { old in it })
        assertEquals(2, mediaFiles().count { recent in it })
        assertEquals(setOf(recent, live), db.backupDao().jobs().map { it.id }.toSet())
    }

    @Test
    fun daysLeft_countsWholeDaysUp_andStopsAtZero() {
        val job = DeletedJob(job = dummyJob(), deletedAt = Instant.parse("2026-12-01T09:00:00Z"))
        assertEquals(30, job.daysLeft(Instant.parse("2026-12-01T09:00:00Z")))
        assertEquals(30, job.daysLeft(Instant.parse("2026-12-01T10:00:00Z")))
        assertEquals(29, job.daysLeft(Instant.parse("2026-12-02T09:00:00Z")))
        assertEquals(1, job.daysLeft(Instant.parse("2026-12-31T08:00:00Z")))
        assertEquals(0, job.daysLeft(Instant.parse("2026-12-31T09:00:00Z")))
        assertEquals(0, job.daysLeft(Instant.parse("2027-01-15T09:00:00Z")))
        assertEquals(Instant.parse("2026-12-31T09:00:00Z"), job.removedAt)
    }

    private fun dummyJob() = app.siteproof.domain.model.Job(
        id = "j", title = "J", clientId = null, clientName = null, siteAddress = null, notes = null,
        status = JobStatus.ACTIVE, createdAt = now, startedAt = now, completedAt = null, updatedAt = now,
        photoCount = 0, noteCount = 0,
    )
}
