package app.siteproof

import android.content.Context
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.repository.JobRepository
import app.siteproof.data.repository.RoomJobRepository
import java.time.Clock

/**
 * Manual dependency container (see ARCHITECTURE.md). Tests pass an in-memory
 * database factory and a fixed clock.
 */
class AppContainer(
    context: Context,
    val clock: Clock = Clock.systemDefaultZone(),
    databaseFactory: (Context) -> SiteproofDatabase = SiteproofDatabase::create,
) {
    private val appContext = context.applicationContext
    val database: SiteproofDatabase by lazy { databaseFactory(appContext) }
    val jobRepository: JobRepository by lazy { RoomJobRepository(database, clock) }
}
