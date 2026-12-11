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
    private var now = Instant.parse("2026-12-11T08:00:00Z")
    private val clock = object : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId?): Clock = this
        override fun instant(): Instant = now
    }
    private var nextId = 0
    private lateinit var repo: RoomClientRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SiteproofDatabase::class.java).allowMainThreadQueries().build()
        repo = RoomClientRepository(db, clock) { "client-${++nextId}" }
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun create_storesNormalizedClient_blankFieldsAsNull() = runTest {
        val id = repo.create(ClientInput("  Sam   Patel ", phone = " 07700 900123 ", email = " ", notes = "Dog in garden"))
        val client = repo.observeClient(id).first()!!
        assertEquals("Sam Patel", client.name)
        assertEquals("07700 900123", client.phone)
        assertNull(client.email)
        assertNull(client.address)
        assertEquals("Dog in garden", client.notes)
        assertEquals(now, client.createdAt)
        assertEquals(now, client.updatedAt)
    }

    @Test
    fun create_invalidInput_throwsAndStoresNothing() = runTest {
        try {
            repo.create(ClientInput(" ", email = "nope"))
            fail("expected InvalidClientInputException")
        } catch (e: InvalidClientInputException) {
            assertEquals(setOf(ClientInputError.NAME_REQUIRED, ClientInputError.EMAIL_INVALID), e.errors)
        }
        assertEquals(emptyList<Any>(), repo.observeClients().first())
    }

    @Test
    fun update_changesDetailsAndUpdatedAt_keepsCreatedAt() = runTest {
        val id = repo.create(ClientInput("Sam", phone = "07700 900123"))
        val created = now
        now = now.plusSeconds(3600)
        repo.update(id, ClientInput("Sam Patel", email = "sam@example.com"))
        val client = repo.observeClient(id).first()!!
        assertEquals("Sam Patel", client.name)
        assertNull("cleared phone stored as null", client.phone)
        assertEquals("sam@example.com", client.email)
        assertEquals(created, client.createdAt)
        assertEquals(now, client.updatedAt)
    }

    @Test(expected = ClientNotFoundException::class)
    fun update_missingClient_throws() = runTest {
        repo.update("nope", ClientInput("x"))
    }

    @Test
    fun update_deletedClient_throwsAndChangesNothing() = runTest {
        val id = repo.create(ClientInput("Sam"))
        db.clientDao().softDelete(id, now.toEpochMilli())
        try {
            repo.update(id, ClientInput("Changed"))
            fail("expected ClientNotFoundException")
        } catch (e: ClientNotFoundException) {
            // expected
        }
        assertEquals("Sam", db.clientDao().getById(id)!!.name)
    }

    @Test
    fun observeClients_sortedByNameIgnoringCase_withoutDeleted() = runTest {
        repo.create(ClientInput("bob"))
        val deleted = repo.create(ClientInput("Ann"))
        repo.create(ClientInput("Carl"))
        repo.create(ClientInput("alice"))
        db.clientDao().softDelete(deleted, now.toEpochMilli())

        assertEquals(listOf("alice", "bob", "Carl"), repo.observeClients().first().map { it.name })
        assertNull(repo.observeClient(deleted).first())
    }
}
