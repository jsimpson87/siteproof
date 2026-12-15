package app.siteproof.data.files

import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.domain.model.InvalidPhotoException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import java.security.MessageDigest

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MediaStorageTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val storage by lazy { MediaStorage(temp.newFolder("media")) }

    @Test
    fun safePaths_areAccepted_andUnsafeOnesRefused() {
        assertTrue(MediaStorage.isSafe("photos/job-1/abc.jpg"))
        listOf("", "/etc/passwd", "../x.jpg", "photos/../../x", "photos//x.jpg", "photos/./x.jpg", ".hidden", "a\\b.jpg", "photos/x y.jpg")
            .forEach { assertFalse("should refuse '$it'", MediaStorage.isSafe(it)) }
    }

    @Test(expected = IllegalArgumentException::class)
    fun resolve_refusesPathsOutsideTheMediaFolder() {
        storage.resolve("../siteproof.db")
    }

    @Test
    fun store_copiesFile_withSizeAndSha256_andLeavesNoTemporaryFile() {
        val source = temp.newFile("shot.jpg").apply { writeBytes(ByteArray(5000) { it.toByte() }) }
        val stored = storage.store(source, "photos/job-1/p1.jpg")

        val target = storage.resolve("photos/job-1/p1.jpg")
        assertTrue(target.isFile)
        assertEquals(5000L, stored.sizeBytes)
        val expected = MessageDigest.getInstance("SHA-256").digest(source.readBytes()).joinToString("") { "%02x".format(it) }
        assertEquals(expected, stored.sha256)
        assertEquals(listOf("p1.jpg"), target.parentFile!!.list()!!.toList())
    }

    @Test
    fun storeFromAStream_matchesStoreFromAFile() {
        val bytes = ByteArray(70_000) { (it % 251).toByte() }
        val source = temp.newFile("shot.jpg").apply { writeBytes(bytes) }
        val fromFile = storage.store(source, "photos/job-1/a.jpg")
        val fromStream = storage.store(bytes.inputStream(), "photos/job-1/b.jpg", maxBytes = 70_000)

        assertEquals(fromFile.sizeBytes, fromStream.sizeBytes)
        assertEquals(fromFile.sha256, fromStream.sha256)
        assertEquals(fromFile.sha256, MediaStorage.sha256(bytes.inputStream()))
    }

    @Test
    fun storeFromAStream_longerThanAllowed_leavesNothingBehind() {
        val result = runCatching { storage.store(ByteArray(1001).inputStream(), "voice/job-1/v.m4a", maxBytes = 1000) }

        assertTrue(result.isFailure)
        assertEquals(emptyList<String>(), storage.root.walkTopDown().filter { it.isFile }.toList().map { it.name })
    }

    @Test
    fun store_neverOverwritesAnExistingFile() {
        val first = temp.newFile("a.jpg").apply { writeText("first") }
        val second = temp.newFile("b.jpg").apply { writeText("second") }
        storage.store(first, "photos/job-1/p1.jpg")
        val result = runCatching { storage.store(second, "photos/job-1/p1.jpg") }
        assertTrue(result.isFailure)
        assertEquals("first", storage.resolve("photos/job-1/p1.jpg").readText())
    }

    @Test
    fun imageSize_appliesExifRotation() {
        val upright = TestImages.jpeg(temp.root.resolve("upright.jpg"), 40, 30)
        val turned = TestImages.jpeg(temp.root.resolve("turned.jpg"), 40, 30, ExifInterface.ORIENTATION_ROTATE_90)
        assertEquals(ImageSize(40, 30), storage.imageSize(upright))
        assertEquals(ImageSize(30, 40), storage.imageSize(turned))
    }

    @Test(expected = InvalidPhotoException::class)
    fun imageSize_refusesFilesThatAreNotImages() {
        storage.imageSize(temp.newFile("notes.jpg").apply { writeText("not a photo") })
    }

    @Test
    fun sampleSize_keepsDecodedImageAtLeastTheRequestedSize() {
        assertEquals(1, PhotoLoader.sampleSize(longSide = 800, target = 800))
        assertEquals(1, PhotoLoader.sampleSize(longSide = 1500, target = 800))
        assertEquals(2, PhotoLoader.sampleSize(longSide = 1600, target = 800))
        assertEquals(4, PhotoLoader.sampleSize(longSide = 4000, target = 900))
    }
}
