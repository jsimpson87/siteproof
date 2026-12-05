package app.siteproof.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.Executor
import kotlin.coroutines.resume

/** Outcome of "Use current location". */
sealed interface LocateResult {
    /** [approximate] when only coarse location was allowed: the user should check it. */
    data class Found(val address: String, val approximate: Boolean) : LocateResult
    data object PermissionDenied : LocateResult
    /** Location is switched off in system settings. */
    data object LocationOff : LocateResult
    /** No position within the time limit (often indoors). */
    data object NoFix : LocateResult
    /** Position found but no address for it (no geocoder, offline, or nothing there). */
    data object LookupFailed : LocateResult
}

/** Turns the phone's current position into a street address. */
fun interface AddressLookup {
    suspend fun currentAddress(): LocateResult
}

/**
 * Uses only the Android platform: LocationManager for a one-off position and
 * Geocoder for the address. No API key, no Google Play services dependency.
 * The position is used once and never stored; only the address the user keeps
 * is saved with the job. Geocoder runs in a system service (backed by Google on
 * most phones), so this app needs no INTERNET permission for it.
 */
class PlatformAddressLookup(
    context: Context,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : AddressLookup {

    private val appContext = context.applicationContext

    override suspend fun currentAddress(): LocateResult {
        val fine = granted(Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = granted(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (!fine && !coarse) return LocateResult.PermissionDenied

        val manager = appContext.getSystemService(LocationManager::class.java) ?: return LocateResult.LocationOff
        if (!LocationManagerCompat.isLocationEnabled(manager)) return LocateResult.LocationOff

        val location = try {
            locate(manager)
        } catch (_: SecurityException) {
            return LocateResult.PermissionDenied // permission revoked while we were working
        } ?: return LocateResult.NoFix

        val address = reverseGeocode(location) ?: return LocateResult.LookupFailed
        return LocateResult.Found(address, approximate = !fine)
    }

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED

    /** A fresh fix if one comes quickly, otherwise a recent last-known position. */
    @SuppressLint("MissingPermission") // checked in currentAddress(); SecurityException handled there
    private suspend fun locate(manager: LocationManager): Location? {
        val providers = manager.getProviders(true) // enabled and allowed for our permission level
        val lastKnown = providers.mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.elapsedRealtimeNanos }
        if (lastKnown != null && ageMillis(lastKnown) <= FRESH_MS && lastKnown.accuracy <= GOOD_ACCURACY_M) return lastKnown

        val provider = PREFERRED_PROVIDERS.firstOrNull { it in providers } ?: return lastKnown?.takeIf { ageMillis(it) <= STALE_MS }
        val fresh = withTimeoutOrNull(FIX_TIMEOUT_MS) { currentLocation(manager, provider) }
        return fresh ?: lastKnown?.takeIf { ageMillis(it) <= STALE_MS }
    }

    @SuppressLint("MissingPermission")
    private suspend fun currentLocation(manager: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            val direct = Executor { it.run() }
            LocationManagerCompat.getCurrentLocation(manager, provider, signal, direct) { location ->
                if (cont.isActive) cont.resume(location)
            }
        }

    private suspend fun reverseGeocode(location: Location): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(appContext, appContext.resources.configuration.locales[0])
        val address: Address? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(LOOKUP_TIMEOUT_MS) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(
                        location.latitude,
                        location.longitude,
                        1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                if (cont.isActive) cont.resume(addresses.firstOrNull())
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(null)
                            }
                        },
                    )
                }
            }
        } else {
            withContext(io) {
                try {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()
                } catch (_: IOException) {
                    null // offline or service unavailable
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
        }
        return address?.let(::format)
    }

    private fun format(address: Address): String? {
        val line = address.getAddressLine(0)?.trim()
        if (!line.isNullOrEmpty()) return line
        return listOfNotNull(
            listOfNotNull(address.subThoroughfare, address.thoroughfare).joinToString(" ").ifBlank { null },
            address.locality,
            address.postalCode,
        ).joinToString(", ").ifBlank { null }
    }

    private fun ageMillis(location: Location): Long =
        (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000

    private companion object {
        const val FRESH_MS = 2 * 60_000L
        const val STALE_MS = 15 * 60_000L
        const val GOOD_ACCURACY_M = 100f
        const val FIX_TIMEOUT_MS = 20_000L
        const val LOOKUP_TIMEOUT_MS = 10_000L
        val PREFERRED_PROVIDERS = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }
    }
}
