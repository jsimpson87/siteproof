package app.siteproof.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.domain.model.ClientInput
import app.siteproof.domain.model.InvalidJobInputException
import app.siteproof.domain.model.JobInput
import app.siteproof.domain.model.JobInputError
import app.siteproof.domain.model.JobNotFoundException
import app.siteproof.domain.model.JobStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class RoomJobRepositoryTest {

    /** A clock the test moves forward by hand. */
    private class TestClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = now
        fun advanceMinutes(m: Long) { now = now.plusSeconds(m * 60) }
    }

    private lateinit var db: SiteproofDatabase
    private val clock = TestClock(Instant.parse("2026-12-05T08:00:00Z"))
    private var nextId = 0
    private lateinit var repo: RoomJobRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SiteproofDatabase::class.java).allowMainThreadQueries().build()
        repo = RoomJobRepository(db, clock) { "job-${++nextId}" }
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun create_storesNormalizedActiveJobStartedNow() = runTest {
        val id = repo.create(JobInput("  Boiler   swap ", siteAddress = "  ", notes = " Gas safe "))
        val job = repo.observeJob(id).first()!!
        assertEquals("Boiler swap", job.title)
        assertNull("blank address stored as null", job.siteAddress)
        assertEquals("Gas safe", job.notes)
        assertEquals(JobStatus.ACTIVE, job.status)
        assertEquals(clock.now, job.startedAt)
        assertEquals(clock.now, job.createdAt)
        assertNull(job.completedAt)
        assertEquals(0, job.photoCount)
    }

    @Test
    fun create_invalidInput_throwsAndStoresNothing() = runTest {
        try {
            repo.create(JobInput(" "))
            fail("expected InvalidJobInputException")
        } catch (e: InvalidJobInputException) {
            assertEquals(setOf(JobInputError.TITLE_REQUIRED), e.errors)
        }
        assertTrue(repo.observeJobs(JobStatus.ACTIVE).first().isEmpty())
    }

    @Test
    fun update_changesDetailsAndTimestamp() = runTest {
        val id = repo.create(JobInput("Old"))
        clock.advanceMinutes(5)
        repo.update(id, JobInput("New", siteAddress = "1 High St"))
        val job = repo.observeJob(id).first()!!
        assertEquals("New", job.title)
        assertEquals("1 High St", job.siteAddress)
        assertEquals(clock.now, job.updatedAt)
    }

    @Test(expected = JobNotFoundException::class)
    fun update_missingJob_throws() = runTest {
        repo.update("nope", JobInput("x"))
    }

    @Test
    fun observeJobs_filtersByStatus_newestUpdatedFirst() = runTest {
        val a = repo.create(JobInput("A"))
        clock.advanceMinutes(1)
        val b = repo.create(JobInput("B"))
        clock.advanceMinutes(1)
        val c = repo.create(JobInput("C"))
        repo.setStatus(c, JobStatus.COMPLETED)

        assertEquals(listOf(b, a), repo.observeJobs(JobStatus.ACTIVE).first().map { it.id })
        assertEquals(listOf(c), repo.observeJobs(JobStatus.COMPLETED).first().map { it.id })
        assertEquals(
            mapOf(JobStatus.ACTIVE to 2, JobStatus.COMPLETED to 1),
            repo.observeStatusCounts().first(),
        )
    }

    @Test
    fun setStatus_completeArchiveReopen_tracksCompletionTime() = runTest {
        val id = repo.create(JobInput("Job"))
        clock.advanceMinutes(60)
        val completedAt = clock.now
        repo.setStatus(id, JobStatus.COMPLETED)
        assertEquals(completedAt, repo.observeJob(id).first()!!.completedAt)

        clock.advanceMinutes(60)
        repo.setStatus(id, JobStatus.ARCHIVED)
        val archived = repo.observeJob(id).first()!!
        assertEquals(JobStatus.ARCHIVED, archived.status)
        assertEquals("archiving keeps the original completion time", completedAt, archived.completedAt)

        repo.setStatus(id, JobStatus.ACTIVE)
        assertNull(repo.observeJob(id).first()!!.completedAt)
    }

    @Test
    fun moveToRecentlyDeleted_hidesJob_restoreBringsItBack() = runTest {
        val id = repo.create(JobInput("Job"))
        repo.moveToRecentlyDeleted(id)
        assertNull(repo.observeJob(id).first())
        assertTrue(repo.observeJobs(JobStatus.ACTIVE).first().isEmpty())
        assertTrue(repo.observeStatusCounts().first().isEmpty())

        repo.restore(id)
        assertNotNull(repo.observeJob(id).first())
        assertEquals(listOf(id), repo.observeJobs(JobStatus.ACTIVE).first().map { it.id })
    }

    @Test(expected = JobNotFoundException::class)
    fun setStatus_deletedJob_throws() = runTest {
        val id = repo.create(JobInput("Job"))
        repo.moveToRecentlyDeleted(id)
        repo.setStatus(id, JobStatus.COMPLETED)
    }

    @Test
    fun recentAddresses_distinct_mostRecentFirst_excludingDeletedAndBlank() = runTest {
        repo.create(JobInput("A", siteAddress = "1 Old Road"))
        clock.advanceMinutes(1)
        repo.create(JobInput("B", siteAddress = "2 New Road"))
        clock.advanceMinutes(1)
        repo.create(JobInput("C", siteAddress = "1 Old Road")) // reused: moves to the top
        clock.advanceMinutes(1)
        repo.create(JobInput("D")) // no address
        clock.advanceMinutes(1)
        val gone = repo.create(JobInput("E", siteAddress = "3 Gone Street"))
        repo.moveToRecentlyDeleted(gone)

        assertEquals(listOf("1 Old Road", "2 New Road"), repo.observeRecentAddresses().first())
    }
    @Test
    fun create_withClient_showsClientName() = runTest {
        val clientId = RoomClientRepository(db, clock) { "client-1" }.create(ClientInput("Sam Patel"))
        val id = repo.create(JobInput("Boiler swap", clientId = clientId))
        val job = repo.observeJob(id).first()!!
        assertEquals(clientId, job.clientId)
        assertEquals("Sam Patel", job.clientName)
    }

    @Test
    fun update_changesAndRemovesClient() = runTest {
        val clients = RoomClientRepository(db, clock) { "client-${++nextId}" }
        val sam = clients.create(ClientInput("Sam"))
        val jo = clients.create(ClientInput("Jo"))
        val id = repo.create(JobInput("Job", clientId = sam))

        repo.update(id, JobInput("Job", clientId = jo))
        assertEquals("Jo", repo.observeJob(id).first()!!.clientName)

        repo.update(id, JobInput("Job", clientId = null))
        val job = repo.observeJob(id).first()!!
        assertNull(job.clientId)
        assertNull(job.clientName)
    }

    @Test
    fun create_withDeletedOrUnknownClient_isRejected() = runTest {
        val clientId = RoomClientRepository(db, clock) { "client-1" }.create(ClientInput("Sam"))
        db.clientDao().softDelete(clientId, clock.millis())
        for (bad in listOf(clientId, "no-such-client")) {
            try {
                repo.create(JobInput("Job", clientId = bad))
                fail("expected InvalidJobInputException for $bad")
            } catch (e: InvalidJobInputException) {
                assertEquals(setOf(JobInputError.CLIENT_NOT_FOUND), e.errors)
            }
        }
        assertEquals(emptyList<Any>(), repo.observeJobs(JobStatus.ACTIVE).first())
    }
}
