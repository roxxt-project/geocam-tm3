package id.geocam.tm3.stamp

import android.location.Location
import id.geocam.tm3.CoordinateFormat
import id.geocam.tm3.geo.Tm3
import java.time.ZoneId

/** Pure-Kotlin snapshot of a GPS fix so stamp formatting can be unit-tested without Android mocks. */
data class StampLocation(
    val latitude: Double,
    val longitude: Double,
    val altitudeMetres: Double? = null,
    val isMslAltitude: Boolean = false,
    val isMock: Boolean = false,
) {
    companion object {
        fun from(location: Location?): StampLocation? = location?.let {
            val elev = it.bestElevation()
            StampLocation(
                latitude = it.latitude,
                longitude = it.longitude,
                altitudeMetres = elev?.first,
                isMslAltitude = elev?.second ?: false,
                isMock = it.isMockCompat(),
            )
        }
    }
}

/** Everything printed on one photo, captured at shutter time. */
data class StampInput(
    val timeMillis: Long,
    val location: StampLocation?,
    val address: String?,
    val note: String,
    val coordinateFormat: CoordinateFormat = CoordinateFormat.TM3_AND_WGS84,
    val decimalComma: Boolean = true,
    val showElevation: Boolean = true,
    val showQrCode: Boolean = true,
    val azimuthDegrees: Float? = null,
)

enum class StampLineStyle {
    NORMAL,
    ACCENT,
    HIGHLIGHT,
    WARNING,
}

data class StampLine(
    val text: String,
    val style: StampLineStyle = StampLineStyle.NORMAL,
)

object StampText {
    /** Lines in print order with semantic styling for the renderer. */
    fun styledLines(input: StampInput, zone: ZoneId = ZoneId.systemDefault()): List<StampLine> {
        val out = mutableListOf(StampLine(Format.dateTime(input.timeMillis, zone)))
        val loc = input.location
        if (loc == null) {
            out += StampLine("Lokasi belum tersedia", StampLineStyle.WARNING)
        } else {
            val tm3 = Tm3.project(loc.latitude, loc.longitude)
            when (input.coordinateFormat) {
                CoordinateFormat.TM3_AND_WGS84 -> {
                    if (tm3 != null) {
                        out += StampLine("TM-3 Zona ${tm3.zone.name}", StampLineStyle.ACCENT)
                        out += StampLine("X (E): ${Format.metres(tm3.easting, input.decimalComma)} m", StampLineStyle.HIGHLIGHT)
                        out += StampLine("Y (N): ${Format.metres(tm3.northing, input.decimalComma)} m", StampLineStyle.HIGHLIGHT)
                        out += StampLine("Lat/Long: ${Format.latLon(loc.latitude, loc.longitude)}")
                    } else {
                        out += StampLine("Di luar cakupan TM-3 (93°–141° BT)", StampLineStyle.WARNING)
                        out += StampLine("Lat : ${Format.degrees(loc.latitude, input.decimalComma)}", StampLineStyle.HIGHLIGHT)
                        out += StampLine("Long: ${Format.degrees(loc.longitude, input.decimalComma)}", StampLineStyle.HIGHLIGHT)
                    }
                }
                CoordinateFormat.TM3_ONLY -> {
                    if (tm3 != null) {
                        out += StampLine("TM-3 Zona ${tm3.zone.name}", StampLineStyle.ACCENT)
                        out += StampLine("X (E): ${Format.metres(tm3.easting, input.decimalComma)} m", StampLineStyle.HIGHLIGHT)
                        out += StampLine("Y (N): ${Format.metres(tm3.northing, input.decimalComma)} m", StampLineStyle.HIGHLIGHT)
                    } else {
                        out += StampLine("Di luar cakupan TM-3 (93°–141° BT)", StampLineStyle.WARNING)
                        out += StampLine("Lat/Long: ${Format.latLon(loc.latitude, loc.longitude)}", StampLineStyle.HIGHLIGHT)
                    }
                }
                CoordinateFormat.WGS84_ONLY -> {
                    out += StampLine("WGS 84", StampLineStyle.ACCENT)
                    out += StampLine("Lat : ${Format.degrees(loc.latitude, input.decimalComma)}", StampLineStyle.HIGHLIGHT)
                    out += StampLine("Long: ${Format.degrees(loc.longitude, input.decimalComma)}", StampLineStyle.HIGHLIGHT)
                }
            }

            val metaParts = buildList {
                if (input.showElevation && loc.altitudeMetres != null) {
                    add("Elev: ${Format.elevation(loc.altitudeMetres, input.decimalComma, loc.isMslAltitude)}")
                }
                if (input.azimuthDegrees != null) {
                    add("Arah: ${Format.azimuth(input.azimuthDegrees)}")
                }
            }
            if (metaParts.isNotEmpty() || loc.isMock) {
                val joined = metaParts.joinToString("  ·  ")
                val mockTag = if (loc.isMock) (if (joined.isNotEmpty()) "  [LOKASI PALSU]" else "[LOKASI PALSU]") else ""
                out += StampLine(
                    text = joined + mockTag,
                    style = if (loc.isMock) StampLineStyle.WARNING else StampLineStyle.NORMAL,
                )
            }
        }

        input.address?.trim()?.takeIf { it.isNotEmpty() }?.let {
            out += StampLine(it)
        }
        input.note.trim().takeIf { it.isNotEmpty() }?.let {
            out += StampLine("Catatan: $it")
        }
        return out
    }

    /** Plain string lines for convenience. */
    fun lines(input: StampInput, zone: ZoneId = ZoneId.systemDefault()): List<String> =
        styledLines(input, zone).map { it.text }

    /** One-line summary stored in the EXIF image description. */
    fun summary(input: StampInput): String {
        val loc = input.location ?: return "GeoCam TM-3"
        val tm3 = Tm3.project(loc.latitude, loc.longitude)
        val base = if (tm3 != null && input.coordinateFormat != CoordinateFormat.WGS84_ONLY) {
            "TM-3 Zona ${tm3.zone.name} E=${Format.metres(tm3.easting, false)} N=${Format.metres(tm3.northing, false)} | WGS84 ${Format.latLon(loc.latitude, loc.longitude)}"
        } else {
            "WGS84 ${Format.latLon(loc.latitude, loc.longitude)}"
        }
        val note = input.note.trim()
        return if (note.isNotEmpty()) "$base | $note" else base
    }
}
