package id.geocam.tm3.location

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Raw GPS sample fed into [LocationFilter]. */
data class RawFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMetres: Float,
    val altitudeMetres: Double?,
    val speedMps: Float?,
    val elapsedMillis: Long,
)

/** Smoothed, higher-precision coordinate output from [LocationFilter]. */
data class FilteredFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMetres: Float,
    val altitudeMetres: Double?,
    val sampleCount: Int,
)

/**
 * Improves effective GPS accuracy without blocking the user:
 * 1. Rejects implausible multipath jumps (implied speed > 35 m/s unless accuracy improves 3x).
 * 2. While stationary, combines recent fixes (within 5 s) using inverse-variance weighting (1 / sigma^2)
 *    to cancel random GNSS jitter and narrow the confidence radius.
 * 3. Immediately resets the averaging window when movement is detected so walking never lags.
 */
class LocationFilter(
    private val windowMs: Long = 5_000L,
    private val maxSamples: Int = 10,
) {
    private val samples = ArrayDeque<RawFix>()
    private var lastOutput: FilteredFix? = null
    private var lastElapsedMillis: Long = 0L

    fun reset() {
        samples.clear()
        lastOutput = null
        lastElapsedMillis = 0L
    }

    fun push(fix: RawFix): FilteredFix {
        val sanitizedAccuracy = fix.accuracyMetres.takeIf { it.isFinite() && it > 0f } ?: 25f
        val clean = fix.copy(accuracyMetres = sanitizedAccuracy)
        val prev = lastOutput

        if (prev != null) {
            val dtSec = ((clean.elapsedMillis - lastElapsedMillis).coerceAtLeast(1L)) / 1000.0
            val distM = haversineMetres(prev.latitude, prev.longitude, clean.latitude, clean.longitude)
            val impliedSpeed = distM / dtSec

            // Reject sudden multipath spike unless the new fix is drastically more accurate.
            if (dtSec < 4.0 && impliedSpeed > 35.0 && clean.accuracyMetres > prev.accuracyMetres * 0.35f) {
                return prev
            }

            // Reset averaging window if user is actively moving.
            val movingBySpeed = (clean.speedMps ?: 0f) > 1.2f
            val moveThreshold = max(clean.accuracyMetres.toDouble(), 4.5)
            if (movingBySpeed || distM > moveThreshold) {
                samples.clear()
            }
        }

        // Prune stale samples outside the rolling window.
        while (samples.isNotEmpty() && (clean.elapsedMillis - samples.first().elapsedMillis) > windowMs) {
            samples.removeFirst()
        }
        if (samples.size >= maxSamples) {
            samples.removeFirst()
        }
        samples.addLast(clean)
        lastElapsedMillis = clean.elapsedMillis

        // Inverse-variance weighted mean: weight = 1 / sigma^2
        var weightSum = 0.0
        var latSum = 0.0
        var lonSum = 0.0
        var altWeightSum = 0.0
        var altSum = 0.0

        for (s in samples) {
            val sigma = max(s.accuracyMetres.toDouble(), 1.0)
            val w = 1.0 / (sigma * sigma)
            weightSum += w
            latSum += s.latitude * w
            lonSum += s.longitude * w
            if (s.altitudeMetres != null) {
                altWeightSum += w
                altSum += s.altitudeMetres * w
            }
        }

        val combinedSigma = sqrt(1.0 / weightSum).toFloat().coerceAtLeast(0.5f)
        val result = FilteredFix(
            latitude = latSum / weightSum,
            longitude = lonSum / weightSum,
            accuracyMetres = combinedSigma,
            altitudeMetres = if (altWeightSum > 0.0) altSum / altWeightSum else null,
            sampleCount = samples.size,
        )
        lastOutput = result
        return result
    }

    companion object {
        private const val EARTH_RADIUS_M = 6_371_000.0

        fun haversineMetres(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
            return 2.0 * EARTH_RADIUS_M * atan2(sqrt(a), sqrt(1.0 - a))
        }
    }
}
