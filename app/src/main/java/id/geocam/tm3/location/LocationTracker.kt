package id.geocam.tm3.location

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

/**
 * High-frequency GNSS/Fused location tracker with built-in inverse-variance filtering
 * ([LocationFilter]) so coordinates converge rapidly without forcing the user to wait.
 */
class LocationTracker(private val context: Context) {
    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val fused by lazy { LocationServices.getFusedLocationProviderClient(context) }
    private val filter = LocationFilter()

    private var fusedCallback: LocationCallback? = null
    private var listener: LocationListener? = null
    private var providerReceiver: BroadcastReceiver? = null
    private var bestRaw: Location? = null

    fun isLocationEnabled(): Boolean = LocationManagerCompat.isLocationEnabled(manager)

    @SuppressLint("MissingPermission") // Callers start tracking only after permission is granted.
    fun start(
        onUpdate: (Location) -> Unit,
        onProviderStateChanged: (Boolean) -> Unit = {},
    ) {
        stop()
        onProviderStateChanged(isLocationEnabled())

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                onProviderStateChanged(isLocationEnabled())
            }
        }
        providerReceiver = receiver
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        val emitFiltered: (Location) -> Unit = { raw ->
            val useMsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && raw.hasMslAltitude()
            val rawAlt = when {
                useMsl -> raw.mslAltitudeMeters
                raw.hasAltitude() -> raw.altitude
                else -> null
            }
            val filtered = filter.push(
                RawFix(
                    latitude = raw.latitude,
                    longitude = raw.longitude,
                    accuracyMetres = if (raw.hasAccuracy()) raw.accuracy else 25f,
                    altitudeMetres = rawAlt,
                    speedMps = if (raw.hasSpeed()) raw.speed else null,
                    elapsedMillis = raw.elapsedRealtimeNanos / 1_000_000L,
                ),
            )
            val refined = Location(raw).apply {
                latitude = filtered.latitude
                longitude = filtered.longitude
                accuracy = filtered.accuracyMetres
                if (filtered.altitudeMetres != null) {
                    if (useMsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        mslAltitudeMeters = filtered.altitudeMetres
                    } else {
                        altitude = filtered.altitudeMetres
                    }
                }
            }
            onUpdate(refined)
        }

        if (hasPlayServices()) {
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 500L)
                .setMinUpdateIntervalMillis(250L)
                .setGranularity(Granularity.GRANULARITY_FINE)
                .setWaitForAccurateLocation(false)
                .build()
            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    for (loc in result.locations) {
                        emitFiltered(loc)
                    }
                }
            }
            fusedCallback = callback
            fused.requestLocationUpdates(request, callback, Looper.getMainLooper())
            // Deliver a recent cached fix immediately so instant capture has coordinates right away.
            fused.lastLocation.addOnSuccessListener { last ->
                if (last != null && ageMillis(last) < RECENT_CACHE_MS) emitFiltered(last)
            }
        } else {
            val l = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (isBetter(location)) {
                        bestRaw = location
                        emitFiltered(location)
                    }
                }

                override fun onProviderEnabled(provider: String) {
                    onProviderStateChanged(isLocationEnabled())
                }

                override fun onProviderDisabled(provider: String) {
                    onProviderStateChanged(isLocationEnabled())
                }

                @Deprecated("Deprecated in Android API 29")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            }
            listener = l
            val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            var recentCached: Location? = null
            for (provider in providers) {
                runCatching {
                    val cached = manager.getLastKnownLocation(provider)
                    if (cached != null && ageMillis(cached) < RECENT_CACHE_MS) {
                        if (recentCached == null || cached.accuracy < recentCached!!.accuracy) {
                            recentCached = cached
                        }
                    }
                    if (manager.isProviderEnabled(provider)) {
                        manager.requestLocationUpdates(provider, 500L, 0f, l, Looper.getMainLooper())
                    }
                }
            }
            recentCached?.let {
                bestRaw = it
                emitFiltered(it)
            }
        }
    }

    fun stop() {
        providerReceiver?.let { runCatching { context.unregisterReceiver(it) } }
        providerReceiver = null
        fusedCallback?.let { fused.removeLocationUpdates(it) }
        fusedCallback = null
        listener?.let { manager.removeUpdates(it) }
        listener = null
        bestRaw = null
        filter.reset()
    }

    /** Prefer GPS_PROVIDER and higher-accuracy fixes, never holding stale fixes > 4 s. */
    private fun isBetter(candidate: Location): Boolean {
        val current = bestRaw ?: return true
        val newerByMs = (candidate.elapsedRealtimeNanos - current.elapsedRealtimeNanos) / 1_000_000
        if (newerByMs > 4_000) return true
        if (candidate.provider == LocationManager.GPS_PROVIDER && current.provider != LocationManager.GPS_PROVIDER) {
            return true
        }
        return candidate.accuracy <= current.accuracy
    }

    private fun hasPlayServices(): Boolean = runCatching {
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    }.getOrDefault(false)

    companion object {
        private const val RECENT_CACHE_MS = 60_000L

        fun ageMillis(location: Location): Long =
            (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000
    }
}
