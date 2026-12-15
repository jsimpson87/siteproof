package app.siteproof

import android.content.Context
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.files.MediaFiles
import app.siteproof.data.location.AddressLookup
import app.siteproof.data.location.PlatformAddressLookup
import app.siteproof.data.repository.ClientRepository
import app.siteproof.data.repository.EntryRepository
import app.siteproof.data.repository.JobRepository
import app.siteproof.data.repository.PhotoRepository
import app.siteproof.data.repository.RoomClientRepository
import app.siteproof.data.repository.RoomEntryRepository
import app.siteproof.data.repository.RoomJobRepository
import app.siteproof.data.repository.RoomPhotoRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.time.Clock

/**
 * Manual dependency container (see ARCHITECTURE.md). Tests pass an in-memory
 * database factory, a fixed clock and a fake address lookup.
 */
class AppContainer(
    context: Context,
    val clock: Clock = Clock.systemDefaultZone(),
    databaseFactory: (Context) -> SiteproofDatabase = SiteproofDatabase::create,
    addressLookupOverride: AddressLookup? = null,
    mediaRoot: File? = null,
) {
    private val appContext = context.applicationContext
    val database: SiteproofDatabase by lazy { databaseFactory(appContext) }
    val jobRepository: JobRepository by lazy { RoomJobRepository(database, clock) }
    val clientRepository: ClientRepository by lazy { RoomClientRepository(database, clock) }
    val mediaFiles: MediaFiles by lazy { MediaFiles(mediaRoot ?: File(appContext.filesDir, "media")) }
    val photoRepository: PhotoRepository by lazy { RoomPhotoRepository(database, mediaFiles, clock) }
    val entryRepository: EntryRepository by lazy { RoomEntryRepository(database, mediaFiles, clock) }

    /**
     * Work that must finish even if the user leaves the screen that started it,
     * such as saving a photo just taken.
     */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val addressLookup: AddressLookup by lazy { addressLookupOverride ?: PlatformAddressLookup(appContext) }
}
