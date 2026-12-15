package app.siteproof.data.backup

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.db.entity.ClientEntity
import app.siteproof.data.db.entity.EntryEntity
import app.siteproof.data.db.entity.EntryType
import app.siteproof.data.db.entity.JobEntity
import app.siteproof.data.db.entity.JobStatus
import app.siteproof.data.db.entity.MediaEntity
import app.siteproof.data.db.entity.MediaKind
import app.siteproof.data.files.MediaStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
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
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class BackupManagerTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val now = Instant.parse("2026-12-05T17:00:00Z")
    private val clock = object : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?) = this
        override fun instant(): Instant = now
    }

    private class FakeLastBackup : LastBackupStore {
        override val lastBackupAt: StateFlow<Instant?> = MutableStateFlow(null)
        override fun set(instant: Instant) {
            (lastBackupAt as MutableStateFlow).value = instant
        }
    }

    /** One simulated phone: its own database, media folder and backup manager. */
    private inner class Phone(name: String) {
        val db: SiteproofDatabase = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            SiteproofDatabase::class.java,
        ).allowMainThreadQueries().build()
        val storage = MediaStorage(temp.newFolder(name))
        val lastBackup = FakeLastBackup()
        var freeBytes = Long.MAX_VALUE
        val backup = BackupManager(db, storage, clock, "1.0.0", lastBackup, { freeBytes }, Dispatchers.Unconfined)

        fun files(): Map<String, ByteArray> = storage.root.walkTopDown().filter { it.isFile }
            .associate { it.relativeTo(storage.root).invariantSeparatorsPath to it.readBytes() }

        suspend fun rows() = db.backupDao().let { BackupData(it.clients(), it.jobs(), it.entries(), it.media()) }
    }

    private lateinit var phoneA: Phone
    private lateinit var phoneB: Phone

    @Before
    fun setUp() {
        phoneA = Phone("a")
        phoneB = Phone("b")
    }

    @After
    fun tearDown() {
        phoneA.db.close()
        phoneB.db.close()
    }

    // --- fixtures ---------------------------------------------------------------------------

    private fun bytes(seed: Int, size: Int = 3000) = ByteArray(size) { ((it * 31 + seed) % 251).toByte() }

    private suspend fun Phone.addJob(
        id: String,
        clientId: String? = null,
        title: String = "Job $id",
        deletedAt: Long? = null,
    ) = db.backupDao().insertJobs(
        listOf(JobEntity(id = id, clientId = clientId, title = title, status = JobStatus.ACTIVE, createdAt = 1, updatedAt = 2, deletedAt = deletedAt)),
    )

    private suspend fun Phone.addClient(id: String) =
        db.backupDao().insertClients(listOf(ClientEntity(id = id, name = "Client $id", phone = "0123", createdAt = 1, updatedAt = 2)))

    private suspend fun Phone.addNote(id: String, jobId: String, body: String = "Note $id") =
        db.backupDao().insertEntries(
            listOf(EntryEntity(id = id, jobId = jobId, type = EntryType.NOTE, body = body, capturedAt = 10, createdAt = 10, updatedAt = 10)),
        )

    /** A photo (or voice note) entry with its file stored in the media folder. */
    private suspend fun Phone.addMedia(id: String, jobId: String, content: ByteArray, kind: MediaKind = MediaKind.IMAGE) {
        val path = if (kind == MediaKind.IMAGE) "photos/$jobId/$id.jpg" else "voice/$jobId/$id.m4a"
        val stored = storage.store(ByteArrayInputStream(content), path)
        val type = if (kind == MediaKind.IMAGE) EntryType.PHOTO else EntryType.VOICE
        db.backupDao().insertEntries(listOf(EntryEntity(id = id, jobId = jobId, type = type, caption = "Caption $id", capturedAt = 20, createdAt = 20, updatedAt = 20)))
        db.backupDao().insertMedia(
            listOf(
                MediaEntity(
                    id = "m-$id", entryId = id, kind = kind, relativePath = path,
                    mimeType = if (kind == MediaKind.IMAGE) "image/jpeg" else "audio/mp4",
                    sizeBytes = stored.sizeBytes, widthPx = 4, heightPx = 3, durationMs = if (kind == MediaKind.AUDIO) 1500 else null,
                    sha256 = stored.sha256, createdAt = 20,
                ),
            ),
        )
    }

    private suspend fun Phone.seed() {
        addClient("c1")
        addJob("j1", clientId = "c1", title = "Kitchen")
        addJob("j2", title = "Bathroom")
        addJob("j3", title = "Deleted one", deletedAt = 99)
        addNote("n1", "j1", body = "Isolated the ring main — \"live\" until 3pm\nSecond line")
        addMedia("p1", "j1", bytes(1))
        addMedia("p2", "j2", bytes(2, 70_000))
        addMedia("v1", "j1", bytes(3), MediaKind.AUDIO)
    }

    private suspend fun Phone.exportBytes(): ByteArray = ByteArrayOutputStream().also { backup.export(it) }.toByteArray()

    private suspend fun Phone.restoreFrom(archive: ByteArray): BackupCounts {
        val plan = backup.check({ ByteArrayInputStream(archive) }, archive.size.toLong())
        return backup.restore(plan, { ByteArrayInputStream(archive) }, archive.size.toLong())
    }

    private suspend fun Phone.expectProblem(archive: ByteArray): BackupProblem {
        try {
            restoreFrom(archive)
        } catch (e: BackupException) {
            return e.problem
        }
        fail("Expected the backup to be refused")
        error("unreachable")
    }

    private fun unzip(archive: ByteArray): LinkedHashMap<String, ByteArray> {
        val out = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(archive)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                out[entry.name] = zip.readBytes()
            }
        }
        return out
    }

    private fun zip(entries: Map<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
                zip.closeEntry()
            }
        }
    }.toByteArray()

    /** Changes data.json and updates the manifest to match, as a careful forger would. */
    private fun rewriteData(archive: ByteArray, change: (JSONObject) -> Unit): ByteArray {
        val entries = unzip(archive)
        val data = JSONObject(entries.getValue("data.json").decodeToString()).also(change).toString().toByteArray()
        entries["data.json"] = data
        val manifest = JSONObject(entries.getValue("manifest.json").decodeToString())
        manifest.getJSONObject("data").put("size", data.size).put("sha256", MediaStorage.sha256(data.inputStream()))
        entries["manifest.json"] = manifest.toString().toByteArray()
        return zip(entries)
    }

    private fun rewriteManifest(archive: ByteArray, change: (JSONObject) -> Unit): ByteArray {
        val entries = unzip(archive)
        entries["manifest.json"] = JSONObject(entries.getValue("manifest.json").decodeToString()).also(change).toString().toByteArray()
        return zip(entries)
    }

    // --- round trip -------------------------------------------------------------------------

    @Test
    fun backupThenRestoreOnAnEmptyPhone_reproducesEveryRowAndFile() = runTest {
        phoneA.seed()
        val archive = phoneA.exportBytes()

        val added = phoneB.restoreFrom(archive)

        assertEquals(BackupCounts(jobs = 2, clients = 1, photos = 2, voiceNotes = 1, notes = 1), added)
        val a = phoneA.rows()
        val b = phoneB.rows()
        assertEquals(a.clients.toSet(), b.clients.toSet())
        assertEquals(a.jobs.toSet(), b.jobs.toSet()) // the deleted job comes back deleted
        assertEquals(a.entries.toSet(), b.entries.toSet())
        assertEquals(a.media.toSet(), b.media.toSet())
        val filesA = phoneA.files()
        val filesB = phoneB.files()
        assertEquals(filesA.keys, filesB.keys)
        filesA.forEach { (path, content) -> assertArrayEquals(path, content, filesB.getValue(path)) }
    }

    @Test
    fun theArchive_holdsMediaThenDataThenManifest() = runTest {
        phoneA.seed()
        val names = unzip(phoneA.exportBytes()).keys.toList()
        assertEquals(
            listOf("media/photos/j1/p1.jpg", "media/photos/j2/p2.jpg", "media/voice/j1/v1.m4a", "data.json", "manifest.json"),
            names,
        )
    }

    @Test
    fun export_recordsTheTimeAndReportsWhatItWrote() = runTest {
        phoneA.seed()
        val out = ByteArrayOutputStream()
        val progress = mutableListOf<Float?>()
        val result = phoneA.backup.export(out) { progress += it.fraction }

        assertEquals(now, phoneA.lastBackup.lastBackupAt.value)
        assertEquals(ExportResult(bytes = out.size().toLong(), files = 3, missingFiles = 0, damagedFiles = 0), result)
        assertEquals(0f, progress.first())
        assertEquals(1f, progress.last())
    }

    @Test
    fun check_describesTheBackupWithoutChangingAnything() = runTest {
        phoneA.seed()
        val archive = phoneA.exportBytes()
        phoneB.addJob("j2", title = "Bathroom on B")

        val plan = phoneB.backup.check({ ByteArrayInputStream(archive) }, archive.size.toLong())

        assertEquals(now, plan.createdAt)
        assertEquals(BackupCounts(jobs = 2, clients = 1, photos = 2, voiceNotes = 1, notes = 1), plan.inBackup)
        assertEquals(BackupCounts(jobs = 1, clients = 1, photos = 2, voiceNotes = 1, notes = 1), plan.toAdd)
        assertEquals(1, plan.jobsAlreadyHere)
        assertEquals(listOf("j2"), phoneB.rows().jobs.map { it.id })
        assertTrue(phoneB.files().isEmpty())
    }

    @Test
    fun restore_onlyAdds_andNeverChangesWhatIsAlreadyOnThePhone() = runTest {
        phoneA.seed()
        val archive = phoneA.exportBytes()
        phoneB.addJob("j1", title = "Kitchen, renamed on B")
        phoneB.addJob("local", title = "Only on B")
        phoneB.addNote("n-local", "local")

        phoneB.restoreFrom(archive)

        val jobs = phoneB.rows().jobs.associateBy { it.id }
        assertEquals("Kitchen, renamed on B", jobs.getValue("j1").title) // kept, not overwritten
        assertEquals("Only on B", jobs.getValue("local").title) // kept, not removed
        assertEquals(setOf("j1", "j2", "j3", "local"), jobs.keys)
        // Entries of a job already here are still added when they are new.
        assertEquals(setOf("n1", "p1", "v1", "p2", "n-local"), phoneB.rows().entries.map { it.id }.toSet())
    }

    @Test
    fun restoringTheSameBackupTwice_addsNothingTheSecondTime() = runTest {
        phoneA.seed()
        val archive = phoneA.exportBytes()
        phoneB.restoreFrom(archive)
        val before = phoneB.rows()

        val plan = phoneB.backup.check({ ByteArrayInputStream(archive) }, archive.size.toLong())

        assertTrue(plan.addsNothing)
        assertTrue(plan.toAdd.isEmpty)
        assertEquals(2, plan.jobsAlreadyHere)
        assertEquals(BackupCounts(0, 0, 0, 0, 0), phoneB.backup.restore(plan, { ByteArrayInputStream(archive) }, null))
        assertEquals(before, phoneB.rows())
    }

    @Test
    fun aFileMissingWhenBackingUp_isReported_andItsRowStillRestores() = runTest {
        phoneA.seed()
        phoneA.storage.resolve("photos/j2/p2.jpg").delete()
        val out = ByteArrayOutputStream()

        val result = phoneA.backup.export(out)
        phoneB.restoreFrom(out.toByteArray())

        assertEquals(1, result.missingFiles)
        assertEquals(2, result.files)
        assertTrue(phoneB.rows().media.any { it.relativePath == "photos/j2/p2.jpg" })
        assertFalse("photos/j2/p2.jpg" in phoneB.files())
    }

    @Test
    fun aFileDamagedOnThePhone_isBackedUpAsItIs_andCounted() = runTest {
        phoneA.seed()
        phoneA.storage.resolve("photos/j1/p1.jpg").writeBytes(bytes(9))

        val result = phoneA.backup.export(ByteArrayOutputStream())

        assertEquals(1, result.damagedFiles)
        assertEquals(3, result.files)
    }

    @Test
    fun anOrphanFileWithTheSameContent_isReused() = runTest {
        phoneA.seed()
        val archive = phoneA.exportBytes()
        // e.g. left behind by a crash between saving the file and its row
        phoneB.storage.store(ByteArrayInputStream(bytes(1)), "photos/j1/p1.jpg")

        phoneB.restoreFrom(archive)

        assertEquals(3, phoneB.rows().media.size)
    }

    @Test
    fun progress_isReportedWhileChecking() = runTest {
        phoneA.seed()
        val archive = phoneA.exportBytes()
        val progress = mutableListOf<Float?>()

        phoneB.backup.check({ ByteArrayInputStream(archive) }, archive.size.toLong()) { progress += it.fraction }

        assertEquals(0f, progress.first())
        assertEquals(1f, progress.last())
        assertEquals(progress.filterNotNull().sorted(), progress.filterNotNull())
    }

    // --- refusals: nothing changes ----------------------------------------------------------

    private suspend fun assertPhoneBUnchanged() {
        assertTrue(phoneB.rows().jobs.isEmpty())
        assertTrue(phoneB.rows().media.isEmpty())
        assertTrue(phoneB.files().isEmpty())
    }

    @Test
    fun aFileThatIsNotAZip_isNotABackup() = runTest {
        assertEquals(BackupProblem.NotABackup, phoneB.expectProblem("hello, not a zip".toByteArray()))
        assertEquals(BackupProblem.NotABackup, phoneB.expectProblem(ByteArray(0)))
    }

    @Test
    fun someOtherZip_isNotABackup() = runTest {
        assertEquals(BackupProblem.NotABackup, phoneB.expectProblem(zip(mapOf("readme.txt" to "hi".toByteArray()))))
        val otherManifest = zip(mapOf("manifest.json" to """{"format":"something-else"}""".toByteArray()))
        assertEquals(BackupProblem.NotABackup, phoneB.expectProblem(otherManifest))
    }

    @Test
    fun aBackupCutOffBeforeItsManifest_isDamaged() = runTest {
        phoneA.seed()
        val entries = unzip(phoneA.exportBytes()).apply { remove("manifest.json") }
        assertTrue(phoneB.expectProblem(zip(entries)) is BackupProblem.Damaged)
        // and truncated bytes
        val archive = phoneA.exportBytes()
        assertTrue(phoneB.expectProblem(archive.copyOf(archive.size / 2)) is BackupProblem.Damaged)
        assertPhoneBUnchanged()
    }

    @Test
    fun aChangedPhoto_failsItsChecksum_andNothingIsRestored() = runTest {
        phoneA.seed()
        val entries = unzip(phoneA.exportBytes())
        entries["media/photos/j2/p2.jpg"] = entries.getValue("media/photos/j2/p2.jpg").also { it[100] = (it[100] + 1).toByte() }

        assertTrue(phoneB.expectProblem(zip(entries)) is BackupProblem.Damaged)
        assertPhoneBUnchanged()
    }

    @Test
    fun aChangedDataFile_failsItsChecksum() = runTest {
        phoneA.seed()
        val entries = unzip(phoneA.exportBytes())
        entries["data.json"] = entries.getValue("data.json").decodeToString().replace("Kitchen", "Kitchem").toByteArray()

        assertTrue(phoneB.expectProblem(zip(entries)) is BackupProblem.Damaged)
        assertPhoneBUnchanged()
    }

    @Test
    fun anExtraFileTheManifestDoesNotList_isRefused() = runTest {
        phoneA.seed()
        val entries = unzip(phoneA.exportBytes())
        val withExtra = LinkedHashMap<String, ByteArray>().apply {
            put("media/photos/j1/extra.jpg", bytes(5))
            putAll(entries)
        }
        assertTrue(phoneB.expectProblem(zip(withExtra)) is BackupProblem.Damaged)
        assertPhoneBUnchanged()
    }

    @Test
    fun pathsThatLeaveTheMediaFolder_areRefused() = runTest {
        phoneA.seed()
        for (bad in listOf("media/../escape.jpg", "media//etc/passwd", "media/photos/../../x.jpg", "media/.hidden")) {
            val entries = LinkedHashMap<String, ByteArray>().apply {
                put(bad, bytes(5))
                putAll(unzip(phoneA.exportBytes()))
            }
            assertTrue(bad, phoneB.expectProblem(zip(entries)) is BackupProblem.Damaged)
        }
        val badRow = rewriteData(phoneA.exportBytes()) { data ->
            data.getJSONArray("media").getJSONObject(0).put("relative_path", "../../databases/siteproof.db")
        }
        assertTrue(phoneB.expectProblem(badRow) is BackupProblem.Damaged)
        assertPhoneBUnchanged()
        assertFalse(temp.root.resolve("escape.jpg").exists())
    }

    @Test
    fun aBackupFromANewerApp_isTooNew() = runTest {
        phoneA.seed()
        val newerFormat = rewriteManifest(phoneA.exportBytes()) { it.put("formatVersion", 2) }
        val newerSchema = rewriteManifest(phoneA.exportBytes()) { it.put("schemaVersion", SiteproofDatabase.VERSION + 1) }

        assertEquals(BackupProblem.TooNew, phoneB.expectProblem(newerFormat))
        assertEquals(BackupProblem.TooNew, phoneB.expectProblem(newerSchema))
        assertPhoneBUnchanged()
    }

    @Test
    fun rowsThatPointAtNothing_areRefused() = runTest {
        phoneA.seed()
        val orphanEntry = rewriteData(phoneA.exportBytes()) { data ->
            data.getJSONArray("entries").getJSONObject(0).put("job_id", "no-such-job")
        }
        val missingClient = rewriteData(phoneA.exportBytes()) { data ->
            data.put("clients", org.json.JSONArray())
        }
        val duplicateJob = rewriteData(phoneA.exportBytes()) { data ->
            val jobs = data.getJSONArray("jobs")
            jobs.put(JSONObject(jobs.getJSONObject(0).toString()))
        }
        val unknownStatus = rewriteData(phoneA.exportBytes()) { data ->
            data.getJSONArray("jobs").getJSONObject(0).put("status", "SOMEDAY")
        }
        val textForANumber = rewriteData(phoneA.exportBytes()) { data ->
            data.getJSONArray("jobs").getJSONObject(0).put("created_at", "yesterday")
        }
        for (archive in listOf(orphanEntry, missingClient, duplicateJob, unknownStatus, textForANumber)) {
            assertTrue(phoneB.expectProblem(archive) is BackupProblem.Damaged)
        }
        assertPhoneBUnchanged()
    }

    @Test
    fun aDifferentFileInTheWay_isAConflict_andNothingIsRestored() = runTest {
        phoneA.seed()
        val archive = phoneA.exportBytes()
        phoneB.storage.store(ByteArrayInputStream(bytes(42)), "photos/j2/p2.jpg")

        assertEquals(BackupProblem.Conflict, phoneB.expectProblem(archive))
        assertTrue(phoneB.rows().jobs.isEmpty())
        assertArrayEquals(bytes(42), phoneB.files().getValue("photos/j2/p2.jpg")) // left as it was
    }

    @Test
    fun aFileThatChangesBetweenCheckAndRestore_rollsEverythingBack() = runTest {
        phoneA.seed()
        val archive = phoneA.exportBytes()
        val plan = phoneB.backup.check({ ByteArrayInputStream(archive) }, null)
        val entries = unzip(archive)
        entries["media/voice/j1/v1.m4a"] = bytes(77)
        val swapped = zip(entries)

        try {
            phoneB.backup.restore(plan, { ByteArrayInputStream(swapped) }, null)
            fail("Expected the restore to fail")
        } catch (e: BackupException) {
            assertTrue(e.problem is BackupProblem.Damaged)
        }
        // The two photos written before the voice note failed are removed again.
        assertPhoneBUnchanged()
    }

    @Test
    fun notEnoughSpace_isCaughtBeforeAnythingIsWritten() = runTest {
        phoneA.seed()
        val archive = phoneA.exportBytes()
        phoneB.freeBytes = 50L * 1024 * 1024 // the files need 76 kB, and 50 MB must stay free

        val problem = phoneB.expectProblem(archive)

        assertEquals(BackupProblem.NoSpace(76_000L + 50L * 1024 * 1024, 50L * 1024 * 1024), problem)
        assertPhoneBUnchanged()
    }

    @Test
    fun aFileThatCannotBeRead_isUnreadable() = runTest {
        val problem = try {
            phoneB.backup.check({ throw java.io.FileNotFoundException("gone") }, null)
            null
        } catch (e: BackupException) {
            e.problem
        }
        assertEquals(BackupProblem.Unreadable, problem)
    }

    @Test
    fun totals_countWhatIsOnThePhone() = runTest {
        phoneA.seed()
        val totals = phoneA.backup.totals.first()
        assertEquals(2, totals.jobs)
        assertEquals(1, totals.clients)
        assertEquals(2, totals.photos)
        assertEquals(1, totals.voiceNotes)
        assertEquals(3000L + 70_000 + 3000, totals.mediaBytes)
        assertNull(phoneB.lastBackup.lastBackupAt.value)
    }
}
