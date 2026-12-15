package app.siteproof.data.backup

import app.siteproof.data.db.entity.ClientEntity
import app.siteproof.data.db.entity.EntryEntity
import app.siteproof.data.db.entity.EntryType
import app.siteproof.data.db.entity.JobEntity
import app.siteproof.data.db.entity.JobStatus
import app.siteproof.data.db.entity.MediaEntity
import app.siteproof.data.db.entity.MediaKind
import app.siteproof.data.files.MediaStorage
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

/** Why a backup could not be read or restored. Shown to the user as a specific message. */
sealed interface BackupProblem {
    /** The file is not a Siteproof backup at all. */
    data object NotABackup : BackupProblem

    /** Made by a newer Siteproof (newer backup format or database schema). */
    data object TooNew : BackupProblem

    /** A Siteproof backup, but incomplete or corrupted. [detail] is for logs and tests, not users. */
    data class Damaged(val detail: String) : BackupProblem

    /** Something on this phone is in the way (same file path or id, different content). */
    data object Conflict : BackupProblem

    /** Not enough free space to restore the backup's photos and voice notes. */
    data class NoSpace(val neededBytes: Long, val availableBytes: Long) : BackupProblem

    /** The file could not be read (moved, deleted, or the storage app failed). */
    data object Unreadable : BackupProblem
}

class BackupException(val problem: BackupProblem, cause: Throwable? = null) :
    IOException(problem.toString(), cause)

internal fun damaged(detail: String): Nothing = throw BackupException(BackupProblem.Damaged(detail))

/** One file in the archive: a path relative to the media folder, its size and SHA-256. */
data class FileRecord(val path: String, val size: Long, val sha256: String)

/** Every row a backup holds. Generated reports are not backed up: they can be made again. */
data class BackupData(
    val clients: List<ClientEntity>,
    val jobs: List<JobEntity>,
    val entries: List<EntryEntity>,
    val media: List<MediaEntity>,
)

/**
 * `manifest.json`, the last entry in the archive: what the archive must hold.
 * [files] lists every photo and voice note included; [missing] lists media
 * paths whose file was not on the phone when the backup was made.
 */
data class BackupManifest(
    val formatVersion: Int,
    val schemaVersion: Int,
    val createdAt: Long,
    val appVersion: String?,
    val data: FileRecord,
    val files: List<FileRecord>,
    val missing: List<String>,
)

/**
 * The backup archive: a zip holding
 * - `media/<relative path>`: each photo and voice note, as stored on the phone;
 * - `data.json`: every client, job, entry and media row (column names as keys);
 * - `manifest.json`: format and schema versions, sizes and SHA-256 of the rest.
 *
 * Bump [FORMAT_VERSION] for any change an older app could not read. When the
 * database schema changes, [BackupData] of an older schema must be converted
 * before restore (see [BackupJson.readData]).
 */
internal object BackupFormat {
    const val FORMAT = "siteproof-backup"
    const val FORMAT_VERSION = 1
    const val MANIFEST = "manifest.json"
    const val DATA = "data.json"
    const val MEDIA_PREFIX = "media/"

    /** Upper bounds that stop a hostile or broken file from exhausting memory or time. */
    const val MAX_JSON_BYTES = 64L * 1024 * 1024
    const val MAX_FILE_BYTES = 2L * 1024 * 1024 * 1024
    const val MAX_ENTRIES = 500_000
    const val MAX_ID_LENGTH = 128
}

/** Strict JSON reading and writing for the backup. Anything unexpected is [BackupProblem.Damaged]. */
internal object BackupJson {

    fun writeManifest(manifest: BackupManifest): String = JSONObject()
        .put("format", BackupFormat.FORMAT)
        .put("formatVersion", manifest.formatVersion)
        .put("schemaVersion", manifest.schemaVersion)
        .put("createdAt", manifest.createdAt)
        .put("appVersion", manifest.appVersion ?: JSONObject.NULL)
        .put("data", manifest.data.toJson())
        .put("files", JSONArray().apply { manifest.files.forEach { put(it.toJson()) } })
        .put("missing", JSONArray().apply { manifest.missing.forEach { put(it) } })
        .toString(1)

    /**
     * @throws BackupException NotABackup if it is not a Siteproof manifest, TooNew if
     *   a newer app made it, Damaged if it is malformed.
     */
    fun readManifest(text: String): BackupManifest {
        val json = try {
            JSONObject(text)
        } catch (_: JSONException) {
            throw BackupException(BackupProblem.NotABackup)
        }
        if (json.opt("format") != BackupFormat.FORMAT) throw BackupException(BackupProblem.NotABackup)
        val formatVersion = json.int("formatVersion")
        val schemaVersion = json.int("schemaVersion")
        if (formatVersion > BackupFormat.FORMAT_VERSION) throw BackupException(BackupProblem.TooNew)
        if (formatVersion < 1 || schemaVersion < 1) damaged("bad versions")
        return BackupManifest(
            formatVersion = formatVersion,
            schemaVersion = schemaVersion,
            createdAt = json.long("createdAt"),
            appVersion = json.strOrNull("appVersion"),
            data = json.obj("data").fileRecord(),
            files = json.array("files").objects().map { it.fileRecord() },
            missing = json.array("missing").let { array -> List(array.length()) { array.opt(it) as? String ?: damaged("missing[$it]") } },
        )
    }

    fun writeData(schemaVersion: Int, data: BackupData): String = JSONObject()
        .put("schemaVersion", schemaVersion)
        .put("clients", JSONArray().apply { data.clients.forEach { put(it.toJson()) } })
        .put("jobs", JSONArray().apply { data.jobs.forEach { put(it.toJson()) } })
        .put("entries", JSONArray().apply { data.entries.forEach { put(it.toJson()) } })
        .put("media", JSONArray().apply { data.media.forEach { put(it.toJson()) } })
        .toString()

    /**
     * Reads `data.json` written for [schemaVersion]. Only the current schema
     * exists so far; when it changes, convert older rows here.
     */
    fun readData(text: String, schemaVersion: Int): BackupData {
        val json = try {
            JSONObject(text)
        } catch (e: JSONException) {
            damaged("data.json is not JSON: ${e.message}")
        }
        if (json.int("schemaVersion") != schemaVersion) damaged("data and manifest schema differ")
        return BackupData(
            clients = json.array("clients").objects().map { it.client() },
            jobs = json.array("jobs").objects().map { it.job() },
            entries = json.array("entries").objects().map { it.entry() },
            media = json.array("media").objects().map { it.media() },
        )
    }

    // --- rows -----------------------------------------------------------------------------

    private fun ClientEntity.toJson() = JSONObject()
        .put("id", id).put("name", name).opt("phone", phone).opt("email", email)
        .opt("address", address).opt("notes", notes)
        .put("created_at", createdAt).put("updated_at", updatedAt).opt("deleted_at", deletedAt)

    private fun JSONObject.client() = ClientEntity(
        id = id("id"),
        name = str("name"),
        phone = strOrNull("phone"),
        email = strOrNull("email"),
        address = strOrNull("address"),
        notes = strOrNull("notes"),
        createdAt = long("created_at"),
        updatedAt = long("updated_at"),
        deletedAt = longOrNull("deleted_at"),
    )

    private fun JobEntity.toJson() = JSONObject()
        .put("id", id).opt("client_id", clientId).put("title", title).opt("site_address", siteAddress)
        .put("status", status.name).opt("notes", notes).opt("started_at", startedAt)
        .opt("completed_at", completedAt).put("created_at", createdAt).put("updated_at", updatedAt)
        .opt("deleted_at", deletedAt)

    private fun JSONObject.job() = JobEntity(
        id = id("id"),
        clientId = if (isNull("client_id")) null else id("client_id"),
        title = str("title"),
        siteAddress = strOrNull("site_address"),
        status = enum<JobStatus>("status"),
        notes = strOrNull("notes"),
        startedAt = longOrNull("started_at"),
        completedAt = longOrNull("completed_at"),
        createdAt = long("created_at"),
        updatedAt = long("updated_at"),
        deletedAt = longOrNull("deleted_at"),
    )

    private fun EntryEntity.toJson() = JSONObject()
        .put("id", id).put("job_id", jobId).put("type", type.name).opt("caption", caption).opt("body", body)
        .put("captured_at", capturedAt).put("include_in_report", includeInReport)
        .put("created_at", createdAt).put("updated_at", updatedAt)

    private fun JSONObject.entry() = EntryEntity(
        id = id("id"),
        jobId = id("job_id"),
        type = enum<EntryType>("type"),
        caption = strOrNull("caption"),
        body = strOrNull("body"),
        capturedAt = long("captured_at"),
        includeInReport = opt("include_in_report") as? Boolean ?: damaged("include_in_report"),
        createdAt = long("created_at"),
        updatedAt = long("updated_at"),
    )

    private fun MediaEntity.toJson() = JSONObject()
        .put("id", id).put("entry_id", entryId).put("kind", kind.name).put("relative_path", relativePath)
        .put("mime_type", mimeType).put("size_bytes", sizeBytes).opt("width_px", widthPx)
        .opt("height_px", heightPx).opt("duration_ms", durationMs).put("sha256", sha256)
        .put("created_at", createdAt)

    private fun JSONObject.media() = MediaEntity(
        id = id("id"),
        entryId = id("entry_id"),
        kind = enum<MediaKind>("kind"),
        relativePath = str("relative_path").also { if (!MediaStorage.isSafe(it)) damaged("unsafe path $it") },
        mimeType = str("mime_type"),
        sizeBytes = long("size_bytes"),
        widthPx = if (isNull("width_px")) null else int("width_px"),
        heightPx = if (isNull("height_px")) null else int("height_px"),
        durationMs = longOrNull("duration_ms"),
        sha256 = str("sha256"),
        createdAt = long("created_at"),
    )

    private fun FileRecord.toJson() = JSONObject().put("path", path).put("size", size).put("sha256", sha256)

    private fun JSONObject.fileRecord() = FileRecord(
        path = str("path"),
        size = long("size").also { if (it < 0) damaged("negative size") },
        sha256 = str("sha256").also { if (!SHA256.matches(it)) damaged("bad sha256") },
    )

    // --- strict field access ---------------------------------------------------------------

    private val SHA256 = Regex("^[0-9a-f]{64}$")

    /** Puts null as JSON null, so every column is present in every row. */
    private fun JSONObject.opt(name: String, value: Any?): JSONObject = put(name, value ?: JSONObject.NULL)

    private fun JSONObject.str(name: String): String = opt(name) as? String ?: damaged("$name is not text")

    private fun JSONObject.strOrNull(name: String): String? = if (isNull(name)) null else str(name)

    private fun JSONObject.id(name: String): String =
        str(name).also { if (it.isBlank() || it.length > BackupFormat.MAX_ID_LENGTH) damaged("bad $name") }

    private fun JSONObject.long(name: String): Long = when (val value = opt(name)) {
        is Int -> value.toLong()
        is Long -> value
        else -> damaged("$name is not a whole number")
    }

    private fun JSONObject.longOrNull(name: String): Long? = if (isNull(name)) null else long(name)

    private fun JSONObject.int(name: String): Int =
        long(name).also { if (it !in Int.MIN_VALUE..Int.MAX_VALUE) damaged("$name out of range") }.toInt()

    private inline fun <reified T : Enum<T>> JSONObject.enum(name: String): T =
        str(name).let { value -> enumValues<T>().firstOrNull { it.name == value } ?: damaged("unknown $name $value") }

    private fun JSONObject.obj(name: String): JSONObject = opt(name) as? JSONObject ?: damaged("$name missing")

    private fun JSONObject.array(name: String): JSONArray = opt(name) as? JSONArray ?: damaged("$name missing")

    private fun JSONArray.objects(): List<JSONObject> = List(length()) { opt(it) as? JSONObject ?: damaged("row $it") }
}
