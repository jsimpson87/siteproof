package app.siteproof.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.domain.model.ClientInput
import app.siteproof.domain.model.ClientInputError
import app.siteproof.domain.model.ClientNotFoundException
import app.siteproof.domain.model.InvalidClientInputException
import app.siteproof.domain.model.JobInput
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class RoomClientRepositoryTest {

    private lateinit var db: SiteproofDatabase
    private val clock = Clock.fixed(Instant.parse("2026-12-05T08:00:00Z"), ZoneOffset.UTC)
    private var nextId = 0
    private lateinit var clients: RoomClientRepository
    private lateinit var jobs: RoomJobRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SiteproofDatabase::class.java).allowMainThreadQueries().build()
        clients = RoomClientRepository(db, clock) { "client-${++nextId}" }
        jobs = RoomJobRepository(db, clock) { "job-${++nextId}" }
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun create_storesNormalized_blankOptionalFieldsAsNull() = runTest {
        val id = clients.create(ClientInput("  Rivera  residence ", phone = " ", email = "r@example.com"))
        val c = clients.observeClient(id).first()!!
        assertEquals("Rivera residence", c.name)
        assertNull(c.phone)
        assertEquals("r@example.com", c.email)
        assertEquals(0, c.jobCount)
    }

    @Test
    fun create_invalid_throwsWithErrors() = runTest {
        try {
            clients.create(ClientInput("", email = "nope"))
            fail("expected InvalidClientInputException")
        } catch (e: InvalidClientInputException) {
            assertEquals(setOf(ClientInputError.NAME_REQUIRED, ClientInputError.EMAIL_INVALID), e.errors)
        }
    }

    @Test
    fun observeClients_sortedByNameIgnoringCase_withLiveJobCounts() = runTest {
        val b = clients.create(ClientInput("bravo builders"))
        val a = clients.create(ClientInput("Alpha Homes"))
        jobs.create(JobInput("Job 1", clientId = a))
        val gone = jobs.create(JobInput("Job 2", clientId = a))
        jobs.moveToRecentlyDeleted(gone)

        val list = clients.observeClients().first()
        assertEquals(listOf(a, b), list.map { it.id })
        assertEquals(listOf(1, 0), list.map { it.jobCount })
    }

    @Test
    fun update_changesDetails() = runTest {
        val id = clients.create(ClientInput("Old"))
        clients.update(id, ClientInput("New", phone = "0113 496 0000"))
        val c = clients.observeClient(id).first()!!
        assertEquals("New", c.name)
        assertEquals("0113 496 0000", c.phone)
    }

    @Test
    fun jobShowsClientName_untilClientIsDeleted_andAgainAfterRestore() = runTest {
        val client = clients.create(ClientInput("Northside Dental"))
        val job = jobs.create(JobInput("Rooftop unit service", clientId = client))
        assertEquals("Northside Dental", jobs.observeJob(job).first()!!.clientName)
        assertEquals(client, jobs.observeJob(job).first()!!.clientId)

        clients.moveToRecentlyDeleted(client)
        assertEquals(emptyList<Any>(), clients.observeClients().first())
        val orphaned = jobs.observeJob(job).first()!!
        assertNull(orphaned.clientName)
        assertNull(orphaned.clientId)

        clients.restore(client)
        assertEquals("Northside Dental", jobs.observeJob(job).first()!!.clientName)
    }

    @Test(expected = ClientNotFoundException::class)
    fun jobCannotBeLinkedToDeletedClient() = runTest {
        val client = clients.create(ClientInput("Gone Ltd"))
        clients.moveToRecentlyDeleted(client)
        jobs.create(JobInput("Job", clientId = client))
    }

    @Test
    fun editingJob_keepsOrChangesOrClearsClient() = runTest {
        val a = clients.create(ClientInput("A"))
        val b = clients.create(ClientInput("B"))
        val job = jobs.create(JobInput("Job", clientId = a))

        jobs.update(job, JobInput("Job renamed", clientId = a))
        assertEquals("A", jobs.observeJob(job).first()!!.clientName)
        jobs.update(job, JobInput("Job renamed", clientId = b))
        assertEquals("B", jobs.observeJob(job).first()!!.clientName)
        jobs.update(job, JobInput("Job renamed", clientId = null))
        assertNull(jobs.observeJob(job).first()!!.clientName)
    }

    @Test(expected = ClientNotFoundException::class)
    fun deletingTwice_secondTimeIsNotFound() = runTest {
        val id = clients.create(ClientInput("Twice"))
        clients.moveToRecentlyDeleted(id)
        clients.moveToRecentlyDeleted(id)
    }
}
