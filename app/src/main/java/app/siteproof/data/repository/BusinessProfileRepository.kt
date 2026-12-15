package app.siteproof.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.siteproof.data.files.LogoException
import app.siteproof.data.files.LogoImage
import app.siteproof.data.files.LogoProblem
import app.siteproof.data.files.MediaStorage
import app.siteproof.domain.model.BusinessDetails
import app.siteproof.domain.model.BusinessProfile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.util.UUID

/** The business profile (S-1): its words and its logo. */
interface BusinessProfileRepository {
    val profile: Flow<BusinessProfile>

    /**
     * Saves the details, trimmed.
     * @throws IllegalArgumentException if they do not pass [BusinessDetails.validate].
     */
    suspend fun saveDetails(details: BusinessDetails)

    /**
     * Makes the picture in [input] the logo, replacing any earlier one.
     * @throws LogoException when it cannot be used; the old logo stays.
     */
    suspend fun setLogo(input: InputStream)

    /** Removes the logo and its file. */
    suspend fun removeLogo()
}

/**
 * Keeps the details in a Preferences DataStore and the logo as a PNG in the
 * media folder (so the photo loader and report writer can read it like a
 * photo). Each logo gets a new file name, so nothing cached shows an old one.
 */
class DataStoreBusinessProfileRepository(
    private val dataStore: DataStore<Preferences>,
    private val storage: MediaStorage,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : BusinessProfileRepository {

    override val profile: Flow<BusinessProfile> = dataStore.data
        // A damaged settings file must not stop the app: it reads as an empty profile.
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map(::read)
        .distinctUntilChanged()

    override suspend fun saveDetails(details: BusinessDetails) {
        require(details.validate().isEmpty()) { "Business details are not valid" }
        val clean = details.normalized()
        dataStore.edit { prefs ->
            prefs.put(NAME, clean.name)
            prefs.put(PHONE, clean.phone)
            prefs.put(EMAIL, clean.email)
            prefs.put(ADDRESS, clean.address)
            prefs.put(LICENCE, clean.licenceNumber)
        }
    }

    override suspend fun setLogo(input: InputStream) = withContext(io) {
        val logo = LogoImage.prepare(input)
        val path = "$FOLDER/logo-${UUID.randomUUID()}.png"
        try {
            storage.store(ByteArrayInputStream(logo.png), path)
        } catch (e: IOException) {
            throw LogoException(LogoProblem.UNREADABLE, e)
        }
        withContext(NonCancellable) {
            try {
                dataStore.edit { prefs ->
                    prefs[LOGO] = path
                    prefs[LOGO_ASPECT] = logo.aspect
                }
            } catch (e: IOException) {
                storage.delete(path)
                throw LogoException(LogoProblem.UNREADABLE, e)
            }
            removeOtherLogos(keep = path)
        }
    }

    override suspend fun removeLogo() = withContext(io + NonCancellable) {
        dataStore.edit { prefs ->
            prefs.remove(LOGO)
            prefs.remove(LOGO_ASPECT)
        }
        removeOtherLogos(keep = null)
    }

    /** Deletes every logo file except [keep]: the one replaced, and any left by an interrupted change. */
    private suspend fun removeOtherLogos(keep: String?) {
        val current = keep ?: read(dataStore.data.first()).logoPath
        runCatching { storage.resolve(FOLDER).listFiles() }.getOrNull()?.forEach { file ->
            if ("$FOLDER/${file.name}" != current) file.delete()
        }
    }

    private fun read(prefs: Preferences): BusinessProfile {
        // Only a file this repository wrote is ever read back as the logo.
        val logo = prefs[LOGO]?.takeIf { it.startsWith("$FOLDER/") && MediaStorage.isSafe(it) }
        val aspect = prefs[LOGO_ASPECT]?.takeIf { it.isFinite() && it > 0f } ?: 1f
        return BusinessProfile(
            details = BusinessDetails(
                name = prefs[NAME].orEmpty(),
                phone = prefs[PHONE].orEmpty(),
                email = prefs[EMAIL].orEmpty(),
                address = prefs[ADDRESS].orEmpty(),
                licenceNumber = prefs[LICENCE].orEmpty(),
            ),
            logoPath = logo,
            logoAspect = if (logo == null) 1f else aspect.coerceIn(MIN_ASPECT, MAX_ASPECT),
        )
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.put(key: Preferences.Key<String>, value: String) {
        if (value.isEmpty()) remove(key) else this[key] = value
    }

    companion object {
        const val FOLDER = "branding"
        const val MIN_ASPECT = 0.25f
        const val MAX_ASPECT = 6f
        private val NAME = stringPreferencesKey("business_name")
        private val PHONE = stringPreferencesKey("business_phone")
        private val EMAIL = stringPreferencesKey("business_email")
        private val ADDRESS = stringPreferencesKey("business_address")
        private val LICENCE = stringPreferencesKey("business_licence")
        private val LOGO = stringPreferencesKey("business_logo")
        private val LOGO_ASPECT = floatPreferencesKey("business_logo_aspect")
    }
}
