package id.geocam.tm3.stamp

import id.geocam.tm3.CoordinateFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class StampTextTest {
    private val wib = ZoneOffset.ofHours(7)
    // 2026-10-26T12:18:42Z == 19:18:42 WIB
    private val sampleMillis = 1793017122000L
    private val jakarta = StampLocation(
        latitude = -6.175392,
        longitude = 106.827153,
        altitudeMetres = 14.5,
        isMock = false,
    )

    @Test
    fun tm3AndWgs84DefaultFormatIncludesZoneAndLatLonWithoutAccuracyLine() {
        val lines = StampText.lines(
            StampInput(
                timeMillis = sampleMillis,
                location = jakarta,
                address = "Gambir, Jakarta Pusat",
                note = "BT-01",
                coordinateFormat = CoordinateFormat.TM3_AND_WGS84,
                decimalComma = true,
                showElevation = true,
                azimuthDegrees = 45f,
            ),
            zone = wib,
        )
        assertTrue(lines.first().endsWith("19:18:42 WIB"))
        assertTrue(lines.contains("TM-3 Zona 48.2"))
        assertTrue(lines.contains("X (E): 236.205,15 m"))
        assertTrue(lines.contains("Y (N): 817.191,18 m"))
        assertTrue(lines.contains("Lat/Long: -6.175392, 106.827153"))
        assertTrue(lines.any { it.contains("Elev: 14,5 m") && it.contains("Arah: 045° TL") })
        assertFalse(lines.any { it.contains("Akurasi") })
        assertTrue(lines.contains("Gambir, Jakarta Pusat"))
        assertTrue(lines.contains("Catatan: BT-01"))
    }

    @Test
    fun tm3OnlyOmitsLatLonLine() {
        val lines = StampText.lines(
            StampInput(
                timeMillis = sampleMillis,
                location = jakarta,
                address = null,
                note = "",
                coordinateFormat = CoordinateFormat.TM3_ONLY,
                decimalComma = false,
                showElevation = false,
            ),
            zone = wib,
        )
        assertTrue(lines.contains("TM-3 Zona 48.2"))
        assertTrue(lines.contains("X (E): 236205.15 m"))
        assertTrue(lines.contains("Y (N): 817191.18 m"))
        assertFalse(lines.any { it.startsWith("Lat/Long:") })
    }

    @Test
    fun wgs84OnlyOmitsTm3Lines() {
        val lines = StampText.lines(
            StampInput(
                timeMillis = sampleMillis,
                location = jakarta,
                address = null,
                note = "",
                coordinateFormat = CoordinateFormat.WGS84_ONLY,
                decimalComma = false,
                showElevation = false,
            ),
            zone = wib,
        )
        assertTrue(lines.contains("WGS 84"))
        assertTrue(lines.contains("Lat : -6.175392"))
        assertTrue(lines.contains("Long: 106.827153"))
        assertFalse(lines.any { it.startsWith("TM-3") })
    }

    @Test
    fun outsideIndonesiaFallsBackGracefully() {
        val london = StampLocation(latitude = 51.5074, longitude = -0.1278)
        val lines = StampText.lines(
            StampInput(
                timeMillis = sampleMillis,
                location = london,
                address = null,
                note = "",
                coordinateFormat = CoordinateFormat.TM3_AND_WGS84,
                decimalComma = false,
            ),
            zone = wib,
        )
        assertTrue(lines.any { it.contains("Di luar cakupan TM-3") })
        assertTrue(lines.any { it.startsWith("Lat : 51.507400") })
    }

    @Test
    fun azimuthFormatsCardinalDirections() {
        assertEquals("000° U", Format.azimuth(0f))
        assertEquals("000° U", Format.azimuth(359.8f))
        assertEquals("090° T", Format.azimuth(90f))
        assertEquals("180° S", Format.azimuth(180f))
        assertEquals("270° B", Format.azimuth(-90f))
    }

    @Test
    fun exifSummaryIncludesTm3AndNote() {
        val summary = StampText.summary(
            StampInput(
                timeMillis = sampleMillis,
                location = jakarta,
                address = null,
                note = "BT-01",
                coordinateFormat = CoordinateFormat.TM3_AND_WGS84,
            ),
        )
        assertTrue(summary.contains("TM-3 Zona 48.2"))
        assertTrue(summary.contains("E=236205.15"))
        assertTrue(summary.contains("N=817191.18"))
        assertTrue(summary.endsWith("| BT-01"))
    }
}
