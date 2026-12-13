package id.geocam.tm3.location

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Reverse geocoding through the phone's built-in Geocoder service.
 * Uses the non-blocking API 33+ GeocodeListener when available, with a strict timeout.
 * The app itself has no INTERNET permission; when the service cannot answer, the address is skipped.
 */
object AddressLookup {
    private const val TIMEOUT_MS = 4_000L

    suspend fun lookup(context: Context, latitude: Double, longitude: Double): String? {
        if (!Geocoder.isPresent()) return null
        return withTimeoutOrNull(TIMEOUT_MS) {
            val geocoder = Geocoder(context, Locale.forLanguageTag("id-ID"))
            val address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                lookupModern(geocoder, latitude, longitude)
            } else {
                withContext(Dispatchers.IO) {
                    runCatching {
                        @Suppress("DEPRECATION")
                        geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
                    }.getOrNull()
                }
            }
            address?.let(::formatAddress)
        }
    }

    private suspend fun lookupModern(
        geocoder: Geocoder,
        latitude: Double,
        longitude: Double,
    ): Address? = suspendCancellableCoroutine { cont ->
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                geocoder.getFromLocation(
                    latitude,
                    longitude,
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
            } else if (cont.isActive) {
                cont.resume(null)
            }
        } catch (_: Exception) {
            if (cont.isActive) cont.resume(null)
        }
    }

    private fun formatAddress(address: Address): String? =
        listOfNotNull(address.subLocality, address.locality, address.subAdminArea)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(", ")
            .ifEmpty { null }
}
