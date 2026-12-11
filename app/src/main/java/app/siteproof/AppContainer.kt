package app.siteproof

import android.content.Context
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.location.AddressLookup
import app.siteproof.data.location.PlatformAddressLookup
import app.siteproof.data.repository.ClientRepository
import app.siteproof.data.repository.JobRepository
import app.siteproof.data.repository.RoomClientRepository
import app.siteproof.data.repository.RoomJobRepository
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
) {
    private val appContext = context.applicationContext
    val database: SiteproofDatabase by lazy { databaseFactory(appContext) }
    val jobRepository: JobRepository by lazy { RoomJobRepository(database, clock) }
    val clientRepository: ClientRepository by lazy { RoomClientRepository(database, clock) }
    val addressLookup: AddressLookup by lazy { addressLookupOverride ?: PlatformAddressLookup(appContext) }
}
