package app.siteproof

import android.content.Context
import app.siteproof.data.db.SiteproofDatabase

/**
 * Manual dependency container. Objects are created lazily on first use so app
 * start-up does not open the database before it is needed.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: SiteproofDatabase by lazy { SiteproofDatabase.create(appContext) }
}
