package id.geocam.tm3.stamp

import id.geocam.tm3.CoordinateFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class QrCodeAndLogTest {

    @Test
    fun googleMapsUrlUsesSixDecimalDotFormat() {
        assertEquals(
            "https://maps.google.com/?q=-6.175392,106.827153",
            QrCode.googleMapsUrl(-6.175392, 106.827153),
        )
    }

    @Test
    fun qrMatrixEncodesValidSquareGrid() {
        val url = QrCode.googleMapsUrl(-6.175392, 106.827153)
        val matrix = QrCode.encodeMatrix(url, 128)
        assertEquals(128, matrix.width)
        assertEquals(128, matrix.height)
        var blackCount = 0
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (matrix.get(x, y)) blackCount++
            }
        }
        assertTrue(blackCount > 100)
    }

    @Test
    fun incrementNoteHandlesPaddingAndPlainStrings() {
        assertEquals("BT-02", Format.incrementNote("BT-01"))
        assertEquals("BT-100", Format.incrementNote("BT-99"))
        assertEquals("Patok 10", Format.incrementNote("Patok 9"))
        assertEquals("Titik 01", Format.incrementNote("Titik"))
        assertEquals("01", Format.incrementNote(""))
    }

    @Test
    fun elevationSupportsMslUnit() {
        assertEquals("14,5 mdpl", Format.elevation(14.5, decimalComma = true, isMsl = true))
        assertEquals("14.5 m", Format.elevation(14.5, decimalComma = false, isMsl = false))
    }

    @Test
    fun surveyLogExportsValidCsvAndGeoJson() {
        val input = StampInput(
            timeMillis = 1793017122000L,
            location = StampLocation(
                latitude = -6.175392,
                longitude = 106.827153,
                altitudeMetres = 14.5,
                isMslAltitude = true,
            ),
            address = "Gambir, Jakarta Pusat",
            note = "BT-01",
            coordinateFormat = CoordinateFormat.TM3_AND_WGS84,
            azimuthDegrees = 45.0f,
        )
        val record = SurveyRecord.fromCapture("GeoCam_20261026_191842_000.jpg", input, ZoneOffset.ofHours(7))

        val csv = SurveyLog.toCsv(listOf(record))
        assertTrue(csv.contains("tm3_zone,tm3_easting,tm3_northing"))
        assertTrue(csv.contains(",48.2,236205.153,817191.178,-6.175392,106.827153,14.50,msl,45.0,\"Gambir, Jakarta Pusat\",BT-01,\"https://maps.google.com/?q=-6.175392,106.827153\""))

        val geoJson = SurveyLog.toGeoJson(listOf(record))
        assertTrue(geoJson.contains("\"type\": \"FeatureCollection\""))
        assertTrue(geoJson.contains("\"coordinates\":[106.827153, -6.175392, 14.50]"))
        assertTrue(geoJson.contains("\"tm3_zone\":\"48.2\""))
        assertTrue(geoJson.contains("\"maps_url\":\"https://maps.google.com/?q=-6.175392,106.827153\""))
    }
}
