package app.siteproof

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import app.siteproof.data.backup.BackupManager
import app.siteproof.data.backup.LastBackupStore
import app.siteproof.data.backup.SharedPrefsLastBackupStore
import app.siteproof.data.backup.allocatableBytes
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.files.MediaStorage
import app.siteproof.data.files.PhotoLoader
import app.siteproof.data.location.AddressLookup
import app.siteproof.data.location.PlatformAddressLookup
import app.siteproof.data.report.AndroidPdfOutput
import app.siteproof.data.report.PdfOutput
import app.siteproof.data.report.ReportGenerator
import app.siteproof.data.report.ReportStyle
import app.siteproof.data.repository.BusinessProfileRepository
import app.siteproof.data.repository.ClientRepository
import app.siteproof.data.repository.DataStoreBusinessProfileRepository
import app.siteproof.data.repository.EntryRepository
import app.siteproof.data.repository.RoomEntryRepository
import app.siteproof.data.repository.JobRepository
import app.siteproof.data.repository.PhotoRepository
import app.siteproof.data.repository.RecentlyDeletedRepository
import app.siteproof.data.repository.RoomRecentlyDeletedRepository
import app.siteproof.data.repository.RoomClientRepository
import app.siteproof.data.repository.RoomJobRepository
import app.siteproof.data.repository.RoomPhotoRepository
import app.siteproof.data.repository.RoomVoiceRepository
import app.siteproof.data.repository.VoiceRepository
import app.siteproof.ui.backup.BackupFiles
import app.siteproof.ui.backup.ContentResolverBackupFiles
import app.siteproof.ui.camera.CameraXPhotoCamera
import app.siteproof.ui.camera.PhotoCamera
import app.siteproof.ui.voice.MediaPlayerVoicePlayer
import app.siteproof.ui.voice.MediaRecorderVoiceRecorder
import app.siteproof.ui.voice.VoicePlayer
import app.siteproof.ui.voice.VoiceRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.time.Clock

/**
 * Manual dependency container (see ARCHITECTURE.md). Tests pass an in-memory
 * database factory, a fixed clock, a fake address lookup, a temporary media
 * folder, a fake camera, a fake voice recorder and player, and a PDF stand-in
 * (the platform PDF writer does not run in local tests).
 */
class AppContainer(
    context: Context,
    val clock: Clock = Clock.systemDefaultZone(),
    databaseFactory: (Context) -> SiteproofDatabase = SiteproofDatabase::create,
    addressLookupOverride: AddressLookup? = null,
    mediaRoot: File? = null,
    /** Makes the camera for one visit to the camera screen. */
    val cameraFactory: (Context) -> PhotoCamera = ::CameraXPhotoCamera,
    /** Makes the recorder for one visit to the record screen. */
    val voiceRecorderFactory: (Context) -> VoiceRecorder = ::MediaRecorderVoiceRecorder,
    voicePlayerOverride: VoicePlayer? = null,
    private val pdfOutput: PdfOutput = AndroidPdfOutput,
    lastBackupStoreOverride: LastBackupStore? = null,
    backupFilesOverride: BackupFiles? = null,
    freeBytesOverride: ((File) -> Long)? = null,
    /** Where settings are kept; tests give each container its own file. */
    settingsFile: File? = null,
) {
    val appContext: Context = context.applicationContext
    val mediaStorage: MediaStorage by lazy { MediaStorage(mediaRoot ?: File(appContext.filesDir, "media")) }

    /** Where the camera writes a photo before it is stored with its job (cleared by the system if needed). */
    val captureDir: File by lazy { File(appContext.cacheDir, "capture") }

    /** Where the recorder writes a voice note before it is stored with its job. */
    val recordDir: File by lazy { File(appContext.cacheDir, "record") }

    val database: SiteproofDatabase by lazy { databaseFactory(appContext) }
    val jobRepository: JobRepository by lazy { RoomJobRepository(database, clock) }
    val clientRepository: ClientRepository by lazy { RoomClientRepository(database, clock) }
    val photoRepository: PhotoRepository by lazy { RoomPhotoRepository(database, mediaStorage, clock) }
    val entryRepository: EntryRepository by lazy { RoomEntryRepository(database, clock) }
    val voiceRepository: VoiceRepository by lazy { RoomVoiceRepository(database, mediaStorage, clock) }
    val recentlyDeletedRepository: RecentlyDeletedRepository by lazy {
        RoomRecentlyDeletedRepository(database, mediaStorage, clock)
    }
    val photoLoader: PhotoLoader by lazy { PhotoLoader(mediaStorage) }

    /** One player for the whole app, so only one voice note plays at a time. */
    val voicePlayer: VoicePlayer by lazy { voicePlayerOverride ?: MediaPlayerVoicePlayer(appContext, mediaStorage) }
    /** Cached client reports; shared from here through the FileProvider (res/xml/shared_files.xml). */
    val reportDir: File by lazy { File(appContext.cacheDir, "reports") }
    val reportGenerator: ReportGenerator by lazy {
        ReportGenerator(ReportStyle(appContext), photoLoader, pdfOutput, reportDir, clock)
    }
    /** When the last backup was made (shown on Backup and on Settings). */
    val lastBackupStore: LastBackupStore by lazy { lastBackupStoreOverride ?: SharedPrefsLastBackupStore(appContext) }
    val backupManager: BackupManager by lazy {
        BackupManager(
            db = database,
            storage = mediaStorage,
            clock = clock,
            appVersion = BuildConfig.VERSION_NAME,
            lastBackup = lastBackupStore,
            freeBytes = freeBytesOverride ?: { folder -> allocatableBytes(appContext, folder) },
        )
    }
    /** Opens the files the system pickers return for backup and restore. */
    val backupFiles: BackupFiles by lazy { backupFilesOverride ?: ContentResolverBackupFiles(appContext.contentResolver) }
    val addressLookup: AddressLookup by lazy { addressLookupOverride ?: PlatformAddressLookup(appContext) }

    /** Work that outlives any screen (housekeeping, and the settings store). */
    private val appScope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.IO) }

    /** App settings (S-1). One store per file per process, so it lives as long as the container. */
    private val settingsStore: DataStore<Preferences> by lazy {
        PreferenceDataStoreFactory.create(scope = appScope) {
            settingsFile ?: appContext.preferencesDataStoreFile(SETTINGS_NAME)
        }
    }
    val businessProfileRepository: BusinessProfileRepository by lazy {
        DataStoreBusinessProfileRepository(settingsStore, mediaStorage)
    }

    /** Removes jobs deleted more than 30 days ago (D-1). Called when the app starts. */
    fun purgeExpiredInBackground() {
        appScope.launch { runCatching { recentlyDeletedRepository.purgeExpired() } }
    }

    private companion object {
        const val SETTINGS_NAME = "settings"
    }
}
