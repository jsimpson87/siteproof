package app.siteproof.data.repository

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.data.files.LogoException
import app.siteproof.data.files.LogoImage
import app.siteproof.data.files.LogoProblem
import app.siteproof.data.files.MediaStorage
import app.siteproof.data.files.TestImages
import app.siteproof.domain.model.BusinessDetails
import app.siteproof.domain.model.BusinessProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BusinessProfileRepositoryTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var scope: CoroutineScope
    private lateinit var media: File
    private lateinit var settings: File
    private lateinit var repository: DataStoreBusinessProfileRepository

    @Before
    fun setUp() {
        media = temp.newFolder("media")
        settings = File(temp.root, "datastore/settings.preferences_pb")
        repository = open()
    }

    @After
    fun tearDown() = scope.cancel()

    /** A fresh store over the same file, as after the app is restarted. */
    private fun open(): DataStoreBusinessProfileRepository {
        if (this::scope.isInitialized) scope.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val store = PreferenceDataStoreFactory.create(scope = scope) { settings }
        return DataStoreBusinessProfileRepository(store, MediaStorage(media), Dispatchers.Unconfined)
    }

    private fun profile(): BusinessProfile = runBlocking { repository.profile.first() }

    private fun logoFiles(): List<String> = File(media, "branding").list()?.sorted().orEmpty()

    private fun png(width: Int, height: Int): InputStream {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.argb(128, 180, 71, 15)) }
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        return ByteArrayInputStream(out.toByteArray())
    }

    private fun decode(relativePath: String) = BitmapFactory.decodeFile(File(media, relativePath).path)

    @Test
    fun aNewPhone_hasAnEmptyProfile() {
        assertEquals(BusinessProfile(), profile())
        assertTrue(profile().isEmpty)
    }

    @Test
    fun details_areSavedTrimmed_andKeptAfterARestart() = runBlocking {
        repository.saveDetails(BusinessDetails(" Rivera Electric ", "555 0100", "jo@rivera.example", " 12 Main St \n Springfield ", " EC-12345 "))
        repository = open()

        assertEquals(
            BusinessDetails("Rivera Electric", "555 0100", "jo@rivera.example", "12 Main St\nSpringfield", "EC-12345"),
            profile().details,
        )
    }

    @Test
    fun clearingAField_removesIt() = runBlocking {
        repository.saveDetails(BusinessDetails(name = "Rivera Electric", phone = "555 0100"))
        repository.saveDetails(BusinessDetails(name = "Rivera Electric", phone = "  "))

        assertEquals(BusinessDetails(name = "Rivera Electric"), profile().details)
    }

    @Test
    fun invalidDetails_areRefused_andNothingChanges() = runBlocking {
        repository.saveDetails(BusinessDetails(name = "Rivera Electric"))
        try {
            repository.saveDetails(BusinessDetails(name = "New name", email = "not-an-email"))
            fail("Expected the save to be refused")
        } catch (_: IllegalArgumentException) {
        }
        assertEquals(BusinessDetails(name = "Rivera Electric"), profile().details)
    }

    @Test
    fun aLogo_isStoredAsASmallPng_withItsShape() = runBlocking {
        repository.setLogo(png(1800, 600))

        val p = profile()
        assertNotNull(p.logoPath)
        val path = p.logoPath!!
        assertTrue(path, path.startsWith("branding/logo-") && path.endsWith(".png"))
        val stored = decode(path)
        assertEquals(LogoImage.MAX_SIDE, maxOf(stored.width, stored.height))
        assertEquals(3f, p.logoAspect, 0.02f)
        assertTrue("transparency is kept", stored.hasAlpha())
    }

    @Test
    fun aSmallLogo_isNotEnlarged() = runBlocking {
        repository.setLogo(png(120, 80))
        val stored = decode(profile().logoPath!!)
        assertEquals(120, stored.width)
        assertEquals(80, stored.height)
    }

    @Test
    fun aPhotoTakenSideways_isStoredUpright() = runBlocking {
        val photo = TestImages.jpeg(temp.root.resolve("sideways.jpg"), width = 400, height = 200, exifOrientation = ExifInterface.ORIENTATION_ROTATE_90)
        photo.inputStream().use { repository.setLogo(it) }

        val stored = decode(profile().logoPath!!)
        assertEquals(200, stored.width)
        assertEquals(400, stored.height)
        assertEquals(0.5f, profile().logoAspect, 0.01f)
    }

    @Test
    fun aNewLogo_replacesTheOld_andTheOldFileIsDeleted() = runBlocking {
        repository.setLogo(png(300, 300))
        val first = profile().logoPath!!
        repository.setLogo(png(400, 200))
        val second = profile().logoPath!!

        assertNotEquals(first, second)
        assertEquals(listOf(second.removePrefix("branding/")), logoFiles())
    }

    @Test
    fun somethingThatIsNotAPicture_isRefused_andTheOldLogoStays() = runBlocking {
        repository.setLogo(png(300, 300))
        val before = profile()
        try {
            repository.setLogo(ByteArrayInputStream("%PDF-1.7 not a picture".toByteArray()))
            fail("Expected the logo to be refused")
        } catch (e: LogoException) {
            assertEquals(LogoProblem.NOT_AN_IMAGE, e.problem)
        }
        assertEquals(before, profile())
        assertEquals(1, logoFiles().size)
    }

    @Test
    fun aHugeFile_isRefusedWithoutReadingItAll() = runBlocking {
        var read = 0L
        val endless = object : InputStream() {
            override fun read(): Int = 0.also { read++ }
            override fun read(b: ByteArray, off: Int, len: Int): Int = len.also { read += it }
        }
        try {
            repository.setLogo(endless)
            fail("Expected the logo to be refused")
        } catch (e: LogoException) {
            assertEquals(LogoProblem.TOO_LARGE, e.problem)
        }
        assertTrue(read <= LogoImage.MAX_INPUT_BYTES + 64 * 1024)
        assertNull(profile().logoPath)
    }

    @Test
    fun aFileThatCannotBeRead_isReportedAsUnreadable() = runBlocking {
        val broken = object : InputStream() {
            override fun read(): Int = throw IOException("gone")
        }
        try {
            repository.setLogo(broken)
            fail("Expected the logo to be refused")
        } catch (e: LogoException) {
            assertEquals(LogoProblem.UNREADABLE, e.problem)
        }
    }

    @Test
    fun removingTheLogo_deletesItsFile_andKeepsTheWords() = runBlocking {
        repository.saveDetails(BusinessDetails(name = "Rivera Electric"))
        repository.setLogo(png(300, 300))
        repository.removeLogo()

        assertEquals(BusinessProfile(BusinessDetails(name = "Rivera Electric")), profile())
        assertTrue(logoFiles().isEmpty())
    }

    @Test
    fun aLogoLeftBehindByAnInterruptedChange_isCleanedUpNextTime() = runBlocking {
        File(media, "branding").mkdirs()
        File(media, "branding/logo-stray.png").writeBytes(byteArrayOf(1, 2, 3))
        repository.setLogo(png(300, 300))

        assertEquals(listOf(profile().logoPath!!.removePrefix("branding/")), logoFiles())
    }

    @Test
    fun aDamagedSettingsFile_readsAsAnEmptyProfile() {
        scope.cancel()
        settings.parentFile!!.mkdirs()
        settings.writeBytes(byteArrayOf(0x7f, 0x13, 0x00, 0x42, 0x55))
        repository = open()

        assertEquals(BusinessProfile(), profile())
    }

    @Test
    fun wordsAndLogo_doNotDisturbEachOther() = runBlocking {
        repository.setLogo(png(200, 100))
        val logo = profile().logoPath
        repository.saveDetails(BusinessDetails(name = "Rivera Electric"))

        assertEquals(logo, profile().logoPath)
        assertFalse(profile().isEmpty)
    }
}
