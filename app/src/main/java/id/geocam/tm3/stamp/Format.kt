package id.geocam.tm3.stamp

import android.location.Location
import android.os.Build
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Number, coordinate, note, and date formatting shared by the live HUD and the photo stamp. */
object Format {
    private val indonesian: Locale = Locale.forLanguageTag("id-ID")
    private val indonesianSymbols = DecimalFormatSymbols(indonesian)
    private val dateTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE, d MMM yyyy  HH:mm:ss", indonesian)
    private val fileNameFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS", Locale.US)
    private val exifDateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss", Locale.US)
    private val exifOffsetFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("XXX", Locale.US)
    private val isoFormatter: DateTimeFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME

    private val cardinalDirections = arrayOf("U", "TL", "T", "TG", "S", "BD", "B", "BL")
    private val trailingDigits = Regex("^(.*?)(\\d+)$")

    /** 236.205,15 (Indonesian) or 236205.15 (CAD/GIS friendly). */
    fun metres(value: Double, decimalComma: Boolean): String =
        if (decimalComma) DecimalFormat("#,##0.00", indonesianSymbols).format(value)
        else String.format(Locale.US, "%.2f", value)

    fun elevation(metres: Double, decimalComma: Boolean, isMsl: Boolean = false): String {
        val unit = if (isMsl) "mdpl" else "m"
        return String.format(if (decimalComma) indonesian else Locale.US, "%.1f", metres) + " $unit"
    }

    /** One coordinate in decimal degrees, 6 decimals (~0.1 m): -6.175392 or -6,175392. */
    fun degrees(value: Double, decimalComma: Boolean): String =
        String.format(if (decimalComma) indonesian else Locale.US, "%.6f", value)

    /** Lat/long pair; always uses a dot so the comma can separate the pair. */
    fun latLon(latitude: Double, longitude: Double): String =
        String.format(Locale.US, "%.6f, %.6f", latitude, longitude)

    /** Compass bearing formatted as e.g. "045° TL". */
    fun azimuth(degrees: Float): String {
        val normalized = ((degrees % 360f) + 360f) % 360f
        val rounded = normalized.roundToInt() % 360
        val index = ((normalized + 22.5f) / 45f).toInt() % 8
        return String.format(Locale.US, "%03d° %s", rounded, cardinalDirections[index])
    }

    /**
     * Increments a trailing number in a survey point note, preserving zero-padding:
     * "BT-01" -> "BT-02", "Patok 9" -> "Patok 10", "Titik" -> "Titik 01", "" -> "01".
     */
    fun incrementNote(note: String, maxLength: Int = 40): String {
        val trimmed = note.trim()
        if (trimmed.isEmpty()) return "01"
        val match = trailingDigits.matchEntire(trimmed)
        val incremented = if (match != null) {
            val prefix = match.groupValues[1]
            val numStr = match.groupValues[2]
            val nextNum = (numStr.toLongOrNull() ?: 0L) + 1L
            val formatted = nextNum.toString().padStart(numStr.length, '0')
            prefix + formatted
        } else {
            "$trimmed 01"
        }
        return incremented.take(maxLength)
    }

    /** "Sen, 26 Okt 2026  19:18:42 WIB" in the given time zone. */
    fun dateTime(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val zoned = Instant.ofEpochMilli(millis).atZone(zone)
        return dateTimeFormatter.format(zoned) + " " + zoneLabel(zoned.offset.totalSeconds)
    }

    fun isoTimestamp(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        isoFormatter.format(Instant.ofEpochMilli(millis).atZone(zone))

    fun fileTimestamp(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        fileNameFormatter.format(Instant.ofEpochMilli(millis).atZone(zone))

    fun exifDateTime(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        exifDateFormatter.format(Instant.ofEpochMilli(millis).atZone(zone))

    fun exifOffset(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        exifOffsetFormatter.format(Instant.ofEpochMilli(millis).atZone(zone))

    fun zoneLabel(offsetSeconds: Int): String =
        when (offsetSeconds) {
            7 * 3600 -> "WIB"
            8 * 3600 -> "WITA"
            9 * 3600 -> "WIT"
            else -> {
                val totalMinutes = offsetSeconds / 60
                val sign = if (totalMinutes < 0) "-" else "+"
                val absMin = abs(totalMinutes)
                String.format(Locale.US, "UTC%s%02d:%02d", sign, absMin / 60, absMin % 60)
            }
        }
}

/** True when the fix comes from a mock-location app. */
fun Location.isMockCompat(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) isMock
    else @Suppress("DEPRECATION") isFromMockProvider

/** Best available elevation: Mean Sea Level (Android 14+) when present, else WGS84 ellipsoid. */
fun Location.bestElevation(): Pair<Double, Boolean>? = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && hasMslAltitude() ->
        mslAltitudeMeters to true
    hasAltitude() -> altitude to false
    else -> null
}
