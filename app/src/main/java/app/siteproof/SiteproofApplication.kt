package app.siteproof

import android.app.Application

class SiteproofApplication : Application() {

    /** Application-wide dependencies (manual dependency injection). */
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.purgeExpiredInBackground()
    }
}
