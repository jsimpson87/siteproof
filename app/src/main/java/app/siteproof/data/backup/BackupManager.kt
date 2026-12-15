package app.siteproof.data.backup

import android.content.Context
import androidx.core.content.edit
import androidx.room.withTransaction
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.db.dao.BackupTotals
import app.siteproof.data.db.entity.EntryType
import app.siteproof.data.db.entity.MediaKind
import app.siteproof.data.files.MediaStorage
import app.siteproof.data.files.MediaStorage.Companion.toHex
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import android.os.storage.StorageManager
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.EOFException
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.time.Clock
import java.time.Instant
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.coroutines.CoroutineContext

/** When the last backup was saved on this phone (null: never). */
interface LastBackupStore {
    val lastBackupAt: StateFlow<Instant?>
    fun set(instant: Instant)
}

class SharedPrefsLastBackupStore(context: Context) : LastBackupStore {
    private val prefs = context.getSharedPreferences("backup", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(prefs.getLong(KEY, 0L).takeIf { it > 0 }?.let(Instant::ofEpochMilli))
    override val lastBackupAt: StateFlow<Instant?> = state

    override fun set(instant: Instant) {
        prefs.edit { putLong(KEY, instant.toEpochMilli()) }
        state.value = instant
    }

    private companion object {
        const val KEY = "last_backup_at"
    }
}

/**
 * Space the system can make available in [folder], counting cache it may clear
 * (StorageManager). If it cannot say, the restore is not blocked: a write that
 * really runs out of space fails and is rolled back like any other failure.
 */
fun allocatableBytes(context: Context, folder: File): Long = try {
    val storage = context.getSystemService(StorageManager::class.java)
    storage.getAllocatableBytes(storage.getUuidForPath(folder))
} catch (_: IOException) {
    Long.MAX_VALUE
}

/** How far an export, check or restore has got; [fraction] is null when the total is unknown. */
data class BackupProgress(val fraction: Float?)

/** Numbers shown for a backup, or for what a restore adds. */
data class BackupCounts(val jobs: Int, val clients: Int, val photos: Int, val voiceNotes: Int, val notes: Int) {
    val isEmpty: Boolean get() = jobs == 0 && clients == 0 && photos == 0 && voiceNotes == 0 && notes == 0
}

data class ExportResult(
    val bytes: Long,
    val files: Int,
    /** Photos or voice notes the database lists but whose file was not on the phone; not in the backup. */
    val missingFiles: Int,
    /** Files whose content no longer matched the checksum taken when they were saved; backed up as they are. */
    val damagedFiles: Int,
)

/**
 * A backup that passed every check, and what restoring it would add. Made by
 * [BackupManager.check]; pass it to [BackupManager.restore] with the same file.
 */
class RestorePlan internal constructor(
    val createdAt: Instant,
    /** Everything the backup holds (deleted jobs and clients not counted). */
    val inBackup: BackupCounts,
    /** What is new to this phone and would be added. */
    val toAdd: BackupCounts,
    /** Jobs in the backup that are already on this phone and will be left as they are. */
    val jobsAlreadyHere: Int,
    internal val rows: BackupData,
    internal val filesToWrite: Map<String, FileRecord>,
) {
    val bytesToWrite: Long get() = filesToWrite.values.sumOf { it.size }
    val addsNothing: Boolean get() = rows.clients.isEmpty() && rows.jobs.isEmpty() && rows.entries.isEmpty() && rows.media.isEmpty()
}

/**
 * Backup export and restore (B-1).
 *
 * Restore only adds: rows whose id is not on this phone are inserted with
 * their files; nothing already here is changed or removed. It is all-or-
 * nothing: the whole file is checked first ([check]: structure, versions,
 * paths, sizes, SHA-256 of every file, references between rows), then files
 * are written and the rows inserted in one transaction; on any failure the
 * written files are removed again.
 */
class BackupManager(
    private val db: SiteproofDatabase,
    private val storage: MediaStorage,
    private val clock: Clock,
    private val appVersion: String?,
    private val lastBackup: LastBackupStore,
    /** Bytes that can be written in a folder (see [allocatableBytes]). */
    private val freeBytes: (File) -> Long,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    val totals: Flow<BackupTotals> get() = db.backupDao().observeTotals()
    val lastBackupAt: StateFlow<Instant?> get() = lastBackup.lastBackupAt

    /**
     * Writes a backup of everything on this phone to [output] (closed afterwards).
     * @throws IOException if it could not be written; the output is then incomplete
     *   and must be discarded (a restore would reject it).
     */
    suspend fun export(output: OutputStream, onProgress: (BackupProgress) -> Unit = {}): ExportResult = withContext(io) {
        val dao = db.backupDao()
        val data = db.withTransaction { BackupData(dao.clients(), dao.jobs(), dao.entries(), dao.media()) }
        val createdAt = clock.millis()
        val files = mutableListOf<FileRecord>()
        val missing = mutableListOf<String>()
        var damagedFiles = 0
        val present = data.media.distinctBy { it.relativePath }.mapNotNull { media ->
            val file = runCatching { storage.resolve(media.relativePath) }.getOrNull()
            if (file != null && file.isFile) media to file else null.also { missing += media.relativePath }
        }
        val progress = ProgressReporter(present.sumOf { it.second.length() }.coerceAtLeast(1), onProgress)
        val counted = CountingOutputStream(output.buffered(BUFFER_SIZE))
        ZipOutputStream(counted).use { zip ->
            zip.setLevel(Deflater.BEST_SPEED) // photos and audio are already compressed
            val buffer = ByteArray(BUFFER_SIZE)
            for ((media, file) in present) {
                zip.putNextEntry(ZipEntry(BackupFormat.MEDIA_PREFIX + media.relativePath).apply { time = media.createdAt })
                val digest = MessageDigest.getInstance("SHA-256")
                var size = 0L
                file.inputStream().use { input ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        digest.update(buffer, 0, read)
                        zip.write(buffer, 0, read)
                        size += read
                        progress.advance(read.toLong())
                    }
                }
                zip.closeEntry()
                val sha = digest.digest().toHex()
                if (sha != media.sha256) damagedFiles++
                files += FileRecord(media.relativePath, size, sha)
            }
            progress.finish()
            zip.setLevel(Deflater.DEFAULT_COMPRESSION)
            val dataBytes = BackupJson.writeData(SiteproofDatabase.VERSION, data).toByteArray()
            zip.putNextEntry(ZipEntry(BackupFormat.DATA).apply { time = createdAt })
            zip.write(dataBytes)
            zip.closeEntry()
            val manifest = BackupManifest(
                formatVersion = BackupFormat.FORMAT_VERSION,
                schemaVersion = SiteproofDatabase.VERSION,
                createdAt = createdAt,
                appVersion = appVersion,
                data = FileRecord(BackupFormat.DATA, dataBytes.size.toLong(), MediaStorage.sha256(dataBytes.inputStream())),
                files = files,
                missing = missing,
            )
            zip.putNextEntry(ZipEntry(BackupFormat.MANIFEST).apply { time = createdAt })
            zip.write(BackupJson.writeManifest(manifest).toByteArray())
            zip.closeEntry()
        }
        lastBackup.set(Instant.ofEpochMilli(createdAt))
        ExportResult(counted.count, files.size, missing.size, damagedFiles)
    }

    /**
     * Reads the whole backup from [open] and checks it without changing anything.
     * [sizeBytes] (the file's size, if known) lets progress be reported.
     * @throws BackupException with the reason it cannot be restored.
     */
    suspend fun check(
        open: () -> InputStream,
        sizeBytes: Long?,
        onProgress: (BackupProgress) -> Unit = {},
    ): RestorePlan = withContext(io) {
        val scanned = reading { scan(open, sizeBytes, onProgress) }
        plan(scanned)
    }

    /**
     * Adds what [plan] found to be new, reading the files again from [open]. Not
     * cancellable once started, so it cannot stop half-way.
     * @throws BackupException NoSpace, Conflict, Damaged (the file changed since
     *   [check]) or Unreadable; nothing is changed on this phone when it throws.
     */
    suspend fun restore(
        plan: RestorePlan,
        open: () -> InputStream,
        sizeBytes: Long?,
        onProgress: (BackupProgress) -> Unit = {},
    ): BackupCounts = withContext(io + NonCancellable) {
        val needed = plan.bytesToWrite
        if (needed > 0) {
            storage.root.mkdirs()
            val available = freeBytes(storage.root)
            if (needed + SPACE_MARGIN > available) throw BackupException(BackupProblem.NoSpace(needed + SPACE_MARGIN, available))
        }
        val written = mutableListOf<String>()
        var committed = false
        try {
            if (plan.filesToWrite.isNotEmpty()) reading { writeFiles(plan, open, sizeBytes, onProgress, written) }
            val dao = db.backupDao()
            db.withTransaction {
                // Checked again inside the transaction: nothing may have arrived since check().
                val rows = plan.rows
                val clientIds = dao.clientIds().toSet()
                val jobIds = dao.jobIds().toSet()
                val entryIds = dao.entryIds().toSet()
                val mediaIds = dao.mediaIds().toSet()
                val paths = dao.mediaPaths().toSet()
                if (rows.clients.any { it.id in clientIds } ||
                    rows.jobs.any { it.id in jobIds } ||
                    rows.entries.any { it.id in entryIds } ||
                    rows.media.any { it.id in mediaIds || it.relativePath in paths }
                ) {
                    throw BackupException(BackupProblem.Conflict)
                }
                dao.insertClients(rows.clients)
                dao.insertJobs(rows.jobs)
                dao.insertEntries(rows.entries)
                dao.insertMedia(rows.media)
            }
            committed = true
            plan.toAdd
        } finally {
            // Never leave a file the database does not know about.
            if (!committed) written.forEach { runCatching { storage.delete(it) } }
        }
    }

    // --- reading ---------------------------------------------------------------------------

    private class OnPhone(
        val clients: Set<String>,
        val jobs: Set<String>,
        val entries: Set<String>,
        val media: Set<String>,
        val paths: Set<String>,
    )

    private class Scanned(val manifest: BackupManifest, val data: BackupData, val files: Map<String, FileRecord>)

    /** Turns low-level read failures into [BackupProblem]s. */
    private inline fun <T> reading(block: () -> T): T = try {
        block()
    } catch (e: BackupException) {
        throw e
    } catch (e: ZipException) {
        throw BackupException(BackupProblem.Damaged("zip: ${e.message}"), e)
    } catch (e: EOFException) {
        throw BackupException(BackupProblem.Damaged("cut off: ${e.message}"), e) // a partly copied file
    } catch (e: IOException) {
        throw BackupException(BackupProblem.Unreadable, e)
    } catch (e: SecurityException) {
        throw BackupException(BackupProblem.Unreadable, e) // permission to the file was withdrawn
    }

    private suspend fun scan(open: () -> InputStream, sizeBytes: Long?, onProgress: (BackupProgress) -> Unit): Scanned {
        val context = currentCoroutineContext()
        var manifestText: String? = null
        var dataRecord: FileRecord? = null
        var dataText: String? = null
        val media = HashMap<String, FileRecord>()
        var entries = 0
        zipEntries(open, sizeBytes, onProgress, context) { zip, name ->
            if (++entries > BackupFormat.MAX_ENTRIES) damaged("too many entries")
            when {
                name == BackupFormat.MANIFEST -> {
                    if (manifestText != null) damaged("two manifests")
                    manifestText = zip.readText(BackupFormat.MAX_JSON_BYTES)
                }
                name == BackupFormat.DATA -> {
                    if (dataText != null) damaged("two data files")
                    val bytes = zip.readBytesUpTo(BackupFormat.MAX_JSON_BYTES)
                    dataRecord = FileRecord(name, bytes.size.toLong(), MediaStorage.sha256(bytes.inputStream()))
                    dataText = bytes.decodeToString()
                }
                name.startsWith(BackupFormat.MEDIA_PREFIX) -> {
                    val path = name.removePrefix(BackupFormat.MEDIA_PREFIX)
                    if (!MediaStorage.isSafe(path)) damaged("unsafe path $name")
                    if (path in media) damaged("duplicate $name")
                    media[path] = zip.hash(path, BackupFormat.MAX_FILE_BYTES, context)
                }
                else -> if (manifestText == null && dataText == null && media.isEmpty()) {
                    throw BackupException(BackupProblem.NotABackup)
                } else {
                    damaged("unexpected entry $name")
                }
            }
        }
        val manifest = manifestText?.let(BackupJson::readManifest) ?: if (dataText == null && media.isEmpty()) {
            throw BackupException(BackupProblem.NotABackup)
        } else {
            damaged("no manifest (incomplete backup)")
        }
        if (manifest.schemaVersion > SiteproofDatabase.VERSION) throw BackupException(BackupProblem.TooNew)
        if (manifest.schemaVersion != SiteproofDatabase.VERSION) damaged("unsupported schema ${manifest.schemaVersion}")
        if (dataRecord != manifest.data) damaged("data.json does not match the manifest")

        // The archive holds exactly the files the manifest lists, byte for byte.
        val listed = manifest.files.associateBy { it.path }
        if (listed.size != manifest.files.size) damaged("manifest lists a file twice")
        if (listed != media) damaged("files differ from the manifest")
        val missing = manifest.missing.toSet()
        if (missing.size != manifest.missing.size || missing.any { it in listed || !MediaStorage.isSafe(it) }) damaged("bad missing list")

        val data = BackupJson.readData(dataText!!, manifest.schemaVersion)
        validate(data, listed.keys, missing)
        return Scanned(manifest, data, media)
    }

    /** Ids unique, every reference resolvable inside the backup, every file accounted for. */
    private fun validate(data: BackupData, files: Set<String>, missing: Set<String>) {
        fun <T> unique(rows: List<T>, what: String, key: (T) -> String): Set<String> =
            rows.mapTo(HashSet(), key).also { if (it.size != rows.size) damaged("duplicate $what") }
        val clientIds = unique(data.clients, "client") { it.id }
        val jobIds = unique(data.jobs, "job") { it.id }
        val entryIds = unique(data.entries, "entry") { it.id }
        unique(data.media, "media") { it.id }
        val paths = unique(data.media, "media path") { it.relativePath }
        if (data.jobs.any { it.clientId != null && it.clientId !in clientIds }) damaged("job without its client")
        if (data.entries.any { it.jobId !in jobIds }) damaged("entry without its job")
        if (data.media.any { it.entryId !in entryIds }) damaged("media without its entry")
        if (paths != files + missing) damaged("media rows and files differ")
    }

    /** Compares the checked backup with this phone. */
    private suspend fun plan(scanned: Scanned): RestorePlan {
        val dao = db.backupDao()
        val data = scanned.data
        val here = db.withTransaction {
            OnPhone(
                clients = dao.clientIds().toSet(),
                jobs = dao.jobIds().toSet(),
                entries = dao.entryIds().toSet(),
                media = dao.mediaIds().toSet(),
                paths = dao.mediaPaths().toSet(),
            )
        }
        val rows = BackupData(
            clients = data.clients.filter { it.id !in here.clients },
            jobs = data.jobs.filter { it.id !in here.jobs },
            entries = data.entries.filter { it.id !in here.entries },
            media = data.media.filter { it.id !in here.media },
        )
        val toWrite = LinkedHashMap<String, FileRecord>()
        for (media in rows.media) {
            if (media.relativePath in here.paths) throw BackupException(BackupProblem.Conflict)
            val record = scanned.files[media.relativePath] ?: continue // listed as missing when backed up
            val target = storage.resolve(media.relativePath)
            if (target.exists()) {
                // A file no row points at (e.g. left by a crash). Reuse it only if it is the same file.
                val same = target.isFile && target.length() == record.size &&
                    target.inputStream().buffered().use(MediaStorage::sha256) == record.sha256
                if (!same) throw BackupException(BackupProblem.Conflict)
            } else {
                toWrite[media.relativePath] = record
            }
        }
        return RestorePlan(
            createdAt = Instant.ofEpochMilli(scanned.manifest.createdAt),
            inBackup = data.counts(),
            toAdd = rows.counts(),
            jobsAlreadyHere = data.jobs.count { it.id in here.jobs && it.deletedAt == null },
            rows = rows,
            filesToWrite = toWrite,
        )
    }

    private suspend fun writeFiles(
        plan: RestorePlan,
        open: () -> InputStream,
        sizeBytes: Long?,
        onProgress: (BackupProgress) -> Unit,
        written: MutableList<String>,
    ) {
        zipEntries(open, sizeBytes, onProgress, null) { zip, name ->
            val path = name.removePrefix(BackupFormat.MEDIA_PREFIX)
            val record = plan.filesToWrite[path]
            if (name.startsWith(BackupFormat.MEDIA_PREFIX) && record != null && path !in written) {
                if (storage.resolve(path).exists()) throw BackupException(BackupProblem.Conflict)
                val stored = storage.store(zip, path, maxBytes = record.size)
                written += path
                if (stored.sizeBytes != record.size || stored.sha256 != record.sha256) damaged("$path changed since it was checked")
            }
        }
        if (written.size != plan.filesToWrite.size) damaged("files missing since the backup was checked")
    }

    /** Calls [onEntry] for each file entry, with the stream positioned at its content. */
    private inline fun zipEntries(
        open: () -> InputStream,
        sizeBytes: Long?,
        noinline onProgress: (BackupProgress) -> Unit,
        context: CoroutineContext?,
        onEntry: (ZipInputStream, String) -> Unit,
    ) {
        val progress = ProgressReporter(sizeBytes?.takeIf { it > 0 }, onProgress)
        ZipInputStream(CountingInputStream(open(), progress).buffered(BUFFER_SIZE)).use { zip ->
            while (true) {
                context?.ensureActive()
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                onEntry(zip, entry.name)
            }
        }
        progress.finish()
    }

    private fun ZipInputStream.readBytesUpTo(limit: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            val read = read(buffer)
            if (read < 0) break
            if (out.size() + read > limit) damaged("entry too large")
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun ZipInputStream.readText(limit: Long): String = readBytesUpTo(limit).decodeToString()

    private fun ZipInputStream.hash(path: String, limit: Long, context: CoroutineContext): FileRecord {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_SIZE)
        var size = 0L
        while (true) {
            context.ensureActive()
            val read = read(buffer)
            if (read < 0) break
            size += read
            if (size > limit) damaged("$path too large")
            digest.update(buffer, 0, read)
        }
        return FileRecord(path, size, digest.digest().toHex())
    }

    private fun BackupData.counts() = BackupCounts(
        jobs = jobs.count { it.deletedAt == null },
        clients = clients.count { it.deletedAt == null },
        photos = media.count { it.kind == MediaKind.IMAGE },
        voiceNotes = media.count { it.kind == MediaKind.AUDIO },
        notes = entries.count { it.type == EntryType.NOTE || it.type == EntryType.MEASUREMENT },
    )

    /** Reports whole-percent steps only, so the UI is not flooded. */
    private class ProgressReporter(private val total: Long?, private val onProgress: (BackupProgress) -> Unit) {
        private var done = 0L
        private var lastPercent = -1

        init {
            onProgress(BackupProgress(if (total == null) null else 0f))
        }

        fun advance(bytes: Long) {
            if (total == null) return
            done += bytes
            val percent = (done * 100 / total).toInt().coerceIn(0, 100)
            if (percent != lastPercent) {
                lastPercent = percent
                onProgress(BackupProgress(percent / 100f))
            }
        }

        fun finish() {
            if (total != null && lastPercent != 100) onProgress(BackupProgress(1f))
        }
    }

    private class CountingInputStream(input: InputStream, private val progress: ProgressReporter) : FilterInputStream(input) {
        override fun read(): Int = super.read().also { if (it >= 0) progress.advance(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) progress.advance(it.toLong()) }
        override fun skip(n: Long): Long = super.skip(n).also { if (it > 0) progress.advance(it) }
    }

    private class CountingOutputStream(output: OutputStream) : FilterOutputStream(output) {
        var count = 0L
            private set

        override fun write(b: Int) {
            out.write(b)
            count++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            count += len
        }
    }

    private companion object {
        const val BUFFER_SIZE = 64 * 1024

        /** Kept free after a restore so the phone (and the database) still have room. */
        const val SPACE_MARGIN = 50L * 1024 * 1024
    }
}
