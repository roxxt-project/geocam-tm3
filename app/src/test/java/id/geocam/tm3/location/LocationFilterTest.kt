package id.geocam.tm3.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationFilterTest {

    @Test
    fun inverseVarianceWeightingFavorsHigherAccuracyFix() {
        val filter = LocationFilter()
        filter.push(RawFix(-6.175390, 106.827150, accuracyMetres = 10f, altitudeMetres = 10.0, speedMps = 0f, elapsedMillis = 1_000L))
        val out = filter.push(RawFix(-6.175400, 106.827160, accuracyMetres = 2f, altitudeMetres = 14.0, speedMps = 0f, elapsedMillis = 1_500L))

        // Weight ratio is (1/4) : (1/100) = 25 : 1, so output should be very close to the 2m fix.
        assertEquals(2, out.sampleCount)
        assertTrue(out.latitude < -6.175398)
        assertTrue(out.longitude > 106.827158)
        assertTrue(out.accuracyMetres < 2.0f)
    }

    @Test
    fun rejectsSuddenMultipathJump() {
        val filter = LocationFilter()
        val good = filter.push(RawFix(-6.175392, 106.827153, accuracyMetres = 4f, altitudeMetres = 12.0, speedMps = 0f, elapsedMillis = 1_000L))
        // Sudden 200 m teleport in 0.5 s with worse accuracy
        val spike = filter.push(RawFix(-6.173500, 106.827153, accuracyMetres = 12f, altitudeMetres = 12.0, speedMps = 0f, elapsedMillis = 1_500L))

        assertEquals(good.latitude, spike.latitude, 1e-7)
        assertEquals(good.longitude, spike.longitude, 1e-7)
    }

    @Test
    fun resetsAveragingWindowWhenWalking() {
        val filter = LocationFilter()
        filter.push(RawFix(-6.175392, 106.827153, accuracyMetres = 3f, altitudeMetres = 12.0, speedMps = 0f, elapsedMillis = 1_000L))
        filter.push(RawFix(-6.175393, 106.827154, accuracyMetres = 3f, altitudeMetres = 12.0, speedMps = 0f, elapsedMillis = 1_500L))
        // User walks 8 m away at normal walking speed
        val moved = filter.push(RawFix(-6.175464, 106.827153, accuracyMetres = 3f, altitudeMetres = 12.0, speedMps = 1.6f, elapsedMillis = 6_500L))

        assertEquals(1, moved.sampleCount)
        assertEquals(-6.175464, moved.latitude, 1e-7)
    }
}
