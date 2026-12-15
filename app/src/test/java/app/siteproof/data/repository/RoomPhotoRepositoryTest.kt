package app.siteproof.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.files.MediaFiles
import app.siteproof.data.photo.EncodedPhoto
import app.siteproof.domain.model.JobInput
import app.siteproof.domain.model.JobNotFoundException
import app.siteproof.domain.model.PhotoNotFoundException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
class RoomPhotoRepositoryTest {

    @get:Rule
    val temp = TemporaryFolder()

    private class TestClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = now
    }

    private val clock = TestClock(Instant.parse("2026-12-15T09:00:00Z"))
    private lateinit var db: SiteproofDatabase
    private lateinit var files: MediaFiles
    private lateinit var jobs: RoomJobRepository
    private lateinit var photos: RoomPhotoRepository
    private var nextId = 0

    private fun jpeg(tag: Int) = EncodedPhoto(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), tag.toByte()), 300, 400)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SiteproofDatabase::class.java).allowMainThreadQueries().build()
        files = MediaFiles(temp.newFolder("media"))
        jobs = RoomJobRepository(db, clock) { "job-${++nextId}" }
        photos = RoomPhotoRepository(db, files, clock, Dispatchers.Unconfined) { "id-${++nextId}" }
    }

    @After
    fun tearDown() = db.close()

    private fun storedFiles(): List<File> = files.root.walkTopDown().filter(File::isFile).toList()

    @Test
    fun addPhoto_newEntry_storesFileAndRow() = runTest {
        val jobId = jobs.create(JobInput("Boiler swap"))
        val saved = photos.addPhoto(jobId, null, jpeg(1))

        assertEquals("photos/$jobId/${saved.photoId}.jpg", saved.relativePath)
        assertTrue(photos.fileFor(saved.relativePath).isFile)
        val media = db.entryDao().getMedia(saved.photoId)!!
        assertEquals(3L, media.sizeBytes)
        assertEquals(MediaFiles.sha256Hex(jpeg(1).jpeg), media.sha256)
        assertEquals(300, media.widthPx)
        assertEquals(400, media.heightPx)

        val timeline = photos.observeTimeline(jobId).first()
        assertEquals(1, timeline.size)
        assertEquals(listOf(saved.photoId), timeline[0].photos.map { it.id })
        assertEquals(clock.now, timeline[0].capturedAt)
    }

    @Test
    fun addPhoto_sameVisit_joinsEntry_andJobCountsEveryPhoto() = runTest {
        val jobId = jobs.create(JobInput("Boiler swap"))
        val first = photos.addPhoto(jobId, null, jpeg(1))
        clock.now = clock.now.plusSeconds(5)
        val second = photos.addPhoto(jobId, first.entryId, jpeg(2))

        assertEquals(first.entryId, second.entryId)
        val timeline = photos.observeTimeline(jobId).first()
        assertEquals(1, timeline.size)
        assertEquals(listOf(first.photoId, second.photoId), timeline[0].photos.map { it.id })
        assertEquals(2, jobs.observeJob(jobId).first()!!.photoCount)
    }

    @Test
    fun addPhoto_bumpsJobUpdatedAt() = runTest {
        val jobId = jobs.create(JobInput("Boiler swap"))
        clock.now = clock.now.plusSeconds(600)
        photos.addPhoto(jobId, null, jpeg(1))
        assertEquals(clock.now, jobs.observeJob(jobId).first()!!.updatedAt)
    }

    @Test
    fun addPhoto_entryFromAnotherJobOrDeleted_startsNewEntry() = runTest {
        val jobA = jobs.create(JobInput("A"))
        val jobB = jobs.create(JobInput("B"))
        val inA = photos.addPhoto(jobA, null, jpeg(1))
        val inB = photos.addPhoto(jobB, inA.entryId, jpeg(2))
        assertNotEquals(inA.entryId, inB.entryId)

        photos.deletePhoto(inB.photoId) // removes B's entry
        val again = photos.addPhoto(jobB, inB.entryId, jpeg(3))
        assertNotEquals(inB.entryId, again.entryId)
        assertEquals(1, photos.observeTimeline(jobB).first().size)
    }

    @Test
    fun addPhoto_deletedJob_throwsAndLeavesNoFile() = runTest {
        val jobId = jobs.create(JobInput("Boiler swap"))
        jobs.moveToRecentlyDeleted(jobId)
        try {
            photos.addPhoto(jobId, null, jpeg(1))
            fail("expected JobNotFoundException")
        } catch (e: JobNotFoundException) {
            // expected
        }
        assertEquals(emptyList<File>(), storedFiles())
    }

    @Test
    fun deletePhoto_removesFile_andEntryWhenItWasTheLastPhoto() = runTest {
        val jobId = jobs.create(JobInput("Boiler swap"))
        val a = photos.addPhoto(jobId, null, jpeg(1))
        val b = photos.addPhoto(jobId, a.entryId, jpeg(2))

        photos.deletePhoto(a.photoId)
        assertFalse(photos.fileFor(a.relativePath).exists())
        assertEquals(listOf(b.photoId), photos.observeTimeline(jobId).first().single().photos.map { it.id })

        photos.deletePhoto(b.photoId)
        assertEquals(emptyList<Any>(), photos.observeTimeline(jobId).first())
        assertEquals(emptyList<File>(), storedFiles())
        assertEquals(0, jobs.observeJob(jobId).first()!!.photoCount)
    }

    @Test(expected = PhotoNotFoundException::class)
    fun deletePhoto_unknown_throws() = runTest {
        photos.deletePhoto("nope")
    }
}
