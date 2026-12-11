package app.siteproof.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.files.MediaStorage
import app.siteproof.data.files.TestImages
import app.siteproof.domain.model.InvalidPhotoException
import app.siteproof.domain.model.JobInput
import app.siteproof.domain.model.JobNotFoundException
import app.siteproof.domain.model.JobStatus
import app.siteproof.domain.model.PhotoNotFoundException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoomPhotoRepositoryTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var db: SiteproofDatabase
    private lateinit var storage: MediaStorage
    private lateinit var jobs: RoomJobRepository
    private lateinit var photos: RoomPhotoRepository
    private val start = Instant.parse("2026-12-05T08:00:00Z")
    private var clock: Clock = Clock.fixed(start, ZoneOffset.UTC)
    private var nextId = 0

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SiteproofDatabase::class.java).allowMainThreadQueries().build()
        storage = MediaStorage(temp.newFolder("media"))
        jobs = RoomJobRepository(db, Clock.fixed(start, ZoneOffset.UTC)) { "job-${++nextId}" }
        // Dispatchers.Unconfined keeps the file work on the test thread.
        photos = RoomPhotoRepository(db, storage, object : Clock() {
            override fun getZone() = ZoneOffset.UTC
            override fun withZone(zone: java.time.ZoneId?) = this
            override fun instant(): Instant = clock.instant()
        }, Dispatchers.Unconfined) { "id-${++nextId}" }
    }

    @After
    fun tearDown() = db.close()

    private fun shot(name: String = "shot.jpg") = TestImages.jpeg(temp.root.resolve("capture/$name"), 40, 30)

    private fun mediaFiles(): List<String> =
        storage.root.walkTopDown().filter { it.isFile }.map { it.relativeTo(storage.root).path }.toList()

    @Test
    fun addPhoto_storesFileAndRows_andRemovesTheCameraFile() = runTest {
        val jobId = jobs.create(JobInput("Boiler swap"))
        val source = shot()

        val photoId = photos.addPhoto(jobId, source)

        val list = photos.observePhotos(jobId).first()
        assertEquals(1, list.size)
        val photo = list.single()
        assertEquals(photoId, photo.id)
        assertEquals("photos/$jobId/$photoId.jpg", photo.relativePath)
        assertEquals(40, photo.widthPx)
        assertEquals(30, photo.heightPx)
        assertEquals(start, photo.capturedAt)
        assertTrue(storage.resolve(photo.relativePath).isFile)
        assertFalse("camera's temporary file is removed", source.exists())

        val media = db.entryDao().mediaForEntry(photoId).single()
        assertEquals("image/jpeg", media.mimeType)
        assertEquals(storage.resolve(photo.relativePath).length(), media.sizeBytes)
        assertEquals(64, media.sha256.length)
    }

    @Test
    fun addPhoto_countsOnTheJob_andMovesItToTheTopOfTheList() = runTest {
        val older = jobs.create(JobInput("Older job"))
        val newer = jobs.create(JobInput("Newer job"))
        clock = Clock.fixed(start.plusSeconds(600), ZoneOffset.UTC)

        photos.addPhoto(older, shot("a.jpg"))
        photos.addPhoto(older, shot("b.jpg"))

        assertEquals(2, jobs.observeJob(older).first()!!.photoCount)
        assertEquals(listOf(older, newer), jobs.observeJobs(JobStatus.ACTIVE).first().map { it.id })
    }

    @Test
    fun photos_areListedOldestFirst() = runTest {
        val jobId = jobs.create(JobInput("Boiler swap"))
        photos.addPhoto(jobId, shot("late.jpg"), capturedAt = start.plusSeconds(120))
        photos.addPhoto(jobId, shot("early.jpg"), capturedAt = start.plusSeconds(60))
        val times = photos.observePhotos(jobId).first().map { it.capturedAt }
        assertEquals(listOf(start.plusSeconds(60), start.plusSeconds(120)), times)
    }

    @Test
    fun addPhoto_toDeletedJob_isRefused_andLeavesNothingBehind() = runTest {
        val jobId = jobs.create(JobInput("Boiler swap"))
        jobs.moveToRecentlyDeleted(jobId)
        val source = shot()

        val result = runCatching { photos.addPhoto(jobId, source) }

        assertTrue(result.exceptionOrNull() is JobNotFoundException)
        assertEquals(emptyList<String>(), mediaFiles())
        assertFalse(source.exists())
    }

    @Test
    fun addPhoto_ofAFileThatIsNotAnImage_isRefused() = runTest {
        val jobId = jobs.create(JobInput("Boiler swap"))
        val source = File(temp.newFolder("capture"), "broken.jpg").apply { writeText("half a photo") }

        val result = runCatching { photos.addPhoto(jobId, source) }

        assertTrue(result.exceptionOrNull() is InvalidPhotoException)
        assertEquals(emptyList<Any>(), photos.observePhotos(jobId).first())
        assertEquals(emptyList<String>(), mediaFiles())
    }

    @Test
    fun addPhoto_whenTheDatabaseRejectsIt_removesTheStoredFile() = runTest {
        // Same id twice: the second insert breaks the primary key after its file was stored.
        val jobId = jobs.create(JobInput("Boiler swap"))
        val fixed = RoomPhotoRepository(db, storage, clock, Dispatchers.Unconfined) { "same-id" }
        fixed.addPhoto(jobId, shot("a.jpg"))
        val before = mediaFiles()

        val result = runCatching {
            RoomPhotoRepository(db, storage, clock, Dispatchers.Unconfined, newIds("other", "same-id"))
                .addPhoto(jobId, shot("b.jpg"))
        }

        assertTrue(result.isFailure)
        assertEquals(before, mediaFiles())
        assertEquals(1, photos.observePhotos(jobId).first().size)
    }

    @Test
    fun delete_removesRowsAndFile() = runTest {
        val jobId = jobs.create(JobInput("Boiler swap"))
        val photoId = photos.addPhoto(jobId, shot())
        val path = photos.observePhotos(jobId).first().single().relativePath

        photos.delete(photoId)

        assertEquals(emptyList<Any>(), photos.observePhotos(jobId).first())
        assertFalse(storage.resolve(path).exists())
        assertEquals(0, jobs.observeJob(jobId).first()!!.photoCount)
        assertEquals(emptyList<Any>(), db.entryDao().mediaForEntry(photoId))
    }

    @Test(expected = PhotoNotFoundException::class)
    fun delete_unknownPhoto_throws() = runTest {
        photos.delete("nope")
    }

    private fun newIds(vararg ids: String): () -> String {
        val queue = ArrayDeque(ids.toList())
        return { queue.removeFirst() }
    }
}
