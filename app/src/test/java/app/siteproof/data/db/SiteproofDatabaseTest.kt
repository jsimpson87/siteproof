package app.siteproof.data.db

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.data.db.entity.ClientEntity
import app.siteproof.data.db.entity.EntryEntity
import app.siteproof.data.db.entity.EntryType
import app.siteproof.data.db.entity.JobEntity
import app.siteproof.data.db.entity.JobStatus
import app.siteproof.data.db.entity.MediaEntity
import app.siteproof.data.db.entity.MediaKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SiteproofDatabaseTest {

    private lateinit var db: SiteproofDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SiteproofDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() = db.close()

    private fun job(id: String, updatedAt: Long = 1_000, clientId: String? = null) = JobEntity(
        id = id,
        clientId = clientId,
        title = "Job $id",
        createdAt = 1_000,
        updatedAt = updatedAt,
    )

    private fun entry(id: String, jobId: String, capturedAt: Long = 2_000) = EntryEntity(
        id = id,
        jobId = jobId,
        type = EntryType.PHOTO,
        capturedAt = capturedAt,
        createdAt = capturedAt,
        updatedAt = capturedAt,
    )

    private fun media(id: String, entryId: String, path: String = "media/$id.jpg") = MediaEntity(
        id = id,
        entryId = entryId,
        kind = MediaKind.IMAGE,
        relativePath = path,
        mimeType = "image/jpeg",
        sizeBytes = 10,
        sha256 = "00",
        createdAt = 2_000,
    )

    @Test
    fun activeJobs_areOrderedByMostRecentlyUpdated() = runTest {
        db.jobDao().insert(job("a", updatedAt = 100))
        db.jobDao().insert(job("b", updatedAt = 300))
        db.jobDao().insert(job("c", updatedAt = 200))

        val ids = db.jobDao().observeByStatus(JobStatus.ACTIVE).first().map { it.id }

        assertEquals(listOf("b", "c", "a"), ids)
    }

    @Test
    fun softDelete_movesJobToRecentlyDeleted_andRestoreBringsItBack() = runTest {
        val dao = db.jobDao()
        dao.insert(job("a"))

        dao.softDelete("a", deletedAt = 5_000)
        assertTrue(dao.observeByStatus(JobStatus.ACTIVE).first().isEmpty())
        assertEquals(listOf("a"), dao.observeRecentlyDeleted().first().map { it.id })
        assertEquals(listOf("a"), dao.idsDeletedBefore(cutoff = 6_000))
        assertTrue(dao.idsDeletedBefore(cutoff = 4_000).isEmpty())

        dao.restore("a", restoredAt = 7_000)
        assertEquals(listOf("a"), dao.observeByStatus(JobStatus.ACTIVE).first().map { it.id })
        assertNull(dao.getById("a")!!.deletedAt)
    }

    @Test
    fun permanentJobDelete_cascadesToEntriesAndMedia() = runTest {
        db.jobDao().insert(job("j"))
        db.entryDao().insertWithMedia(entry("e", "j"), listOf(media("m", "e")))

        db.jobDao().deletePermanently("j")

        assertTrue(db.entryDao().observeForJob("j").first().isEmpty())
        assertTrue(db.entryDao().mediaForEntry("e").isEmpty())
    }

    @Test
    fun permanentClientDelete_keepsJobsAndClearsClientLink() = runTest {
        db.clientDao().insert(ClientEntity(id = "c", name = "Acme", createdAt = 1, updatedAt = 1))
        db.jobDao().insert(job("j", clientId = "c"))

        db.clientDao().deletePermanently("c")

        val stored = db.jobDao().getById("j")
        assertEquals("j", stored?.id)
        assertNull(stored?.clientId)
    }

    @Test
    fun entryForMissingJob_isRejectedByForeignKey() = runTest {
        try {
            db.entryDao().insert(entry("e", jobId = "missing"))
            fail("Expected a foreign key violation")
        } catch (expected: SQLiteConstraintException) {
            // Foreign keys are enforced.
        }
    }

    @Test
    fun insertWithMedia_isAtomic_whenAMediaRowFails() = runTest {
        db.jobDao().insert(job("j"))
        db.entryDao().insertWithMedia(entry("e1", "j"), listOf(media("m1", "e1", path = "media/same.jpg")))

        try {
            // Second entry reuses a file path, which violates the unique index.
            db.entryDao().insertWithMedia(entry("e2", "j"), listOf(media("m2", "e2", path = "media/same.jpg")))
            fail("Expected a unique constraint violation")
        } catch (expected: SQLiteConstraintException) {
            // The whole transaction must roll back.
        }

        assertEquals(listOf("e1"), db.entryDao().observeForJob("j").first().map { it.id })
    }

    @Test
    fun timeline_isOrderedByCaptureTime() = runTest {
        db.jobDao().insert(job("j"))
        db.entryDao().insert(entry("late", "j", capturedAt = 3_000))
        db.entryDao().insert(entry("early", "j", capturedAt = 1_000))

        val ids = db.entryDao().observeForJob("j").first().map { it.id }

        assertEquals(listOf("early", "late"), ids)
    }

    @Test
    fun enums_areStoredByName() = runTest {
        db.jobDao().insert(job("j"))
        db.openHelper.readableDatabase.query("SELECT status FROM job WHERE id = 'j'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("ACTIVE", cursor.getString(0))
        }
    }
}
