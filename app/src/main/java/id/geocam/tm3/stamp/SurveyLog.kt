package id.geocam.tm3.stamp

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import id.geocam.tm3.geo.Tm3
import java.io.File
import java.time.ZoneId
import java.util.Locale

/** Single captured survey point stored in the local offline log. */
data class SurveyRecord(
    val timestampIso: String,
    val fileName: String,
    val tm3Zone: String?,
    val tm3Easting: Double?,
    val tm3Northing: Double?,
    val latitude: Double?,
    val longitude: Double?,
    val elevationMetres: Double?,
    val elevationType: String?,
    val azimuthDegrees: Float?,
    val address: String,
    val note: String,
    val mapsUrl: String,
) {
    companion object {
        fun fromCapture(
            fileName: String,
            input: StampInput,
            zone: ZoneId = ZoneId.systemDefault(),
        ): SurveyRecord {
            val loc = input.location
            val tm3 = loc?.let { Tm3.project(it.latitude, it.longitude) }
            return SurveyRecord(
                timestampIso = Format.isoTimestamp(input.timeMillis, zone),
                fileName = fileName,
                tm3Zone = tm3?.zone?.name,
                tm3Easting = tm3?.easting,
                tm3Northing = tm3?.northing,
                latitude = loc?.latitude,
                longitude = loc?.longitude,
                elevationMetres = loc?.altitudeMetres,
                elevationType = loc?.altitudeMetres?.let { if (loc.isMslAltitude) "msl" else "wgs84" },
                azimuthDegrees = input.azimuthDegrees,
                address = input.address?.trim().orEmpty(),
                note = input.note.trim(),
                mapsUrl = loc?.let { QrCode.googleMapsUrl(it.latitude, it.longitude) }.orEmpty(),
            )
        }
    }
}

/**
 * Offline append-only survey log with CSV and RFC 7946 GeoJSON exporters
 * (directly importable into QGIS, AutoCAD, and Google Earth).
 */
object SurveyLog {
    private const val STORE_FILE = "survey_log_v1.tsv"
    private const val EXPORT_FOLDER = "GeoCam"

    private const val CSV_HEADER =
        "timestamp,filename,tm3_zone,tm3_easting,tm3_northing,latitude,longitude,elevation_m,elevation_type,azimuth_deg,address,note,maps_url"

    fun append(context: Context, record: SurveyRecord) {
        val file = File(context.filesDir, STORE_FILE)
        val line = listOf(
            record.timestampIso,
            record.fileName,
            record.tm3Zone.orEmpty(),
            record.tm3Easting?.let { String.format(Locale.US, "%.3f", it) }.orEmpty(),
            record.tm3Northing?.let { String.format(Locale.US, "%.3f", it) }.orEmpty(),
            record.latitude?.let { String.format(Locale.US, "%.6f", it) }.orEmpty(),
            record.longitude?.let { String.format(Locale.US, "%.6f", it) }.orEmpty(),
            record.elevationMetres?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
            record.elevationType.orEmpty(),
            record.azimuthDegrees?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
            sanitizeTsv(record.address),
            sanitizeTsv(record.note),
            record.mapsUrl,
        ).joinToString("\t") + "\n"
        synchronized(this) {
            file.appendText(line, Charsets.UTF_8)
        }
    }

    fun loadAll(context: Context): List<SurveyRecord> {
        val file = File(context.filesDir, STORE_FILE)
        if (!file.exists()) return emptyList()
        val lines = synchronized(this) { file.readLines(Charsets.UTF_8) }
        return lines.mapNotNull { line ->
            if (line.isBlank()) return@mapNotNull null
            val cols = line.split('\t')
            if (cols.size < 13) return@mapNotNull null
            SurveyRecord(
                timestampIso = cols[0],
                fileName = cols[1],
                tm3Zone = cols[2].ifEmpty { null },
                tm3Easting = cols[3].toDoubleOrNull(),
                tm3Northing = cols[4].toDoubleOrNull(),
                latitude = cols[5].toDoubleOrNull(),
                longitude = cols[6].toDoubleOrNull(),
                elevationMetres = cols[7].toDoubleOrNull(),
                elevationType = cols[8].ifEmpty { null },
                azimuthDegrees = cols[9].toFloatOrNull(),
                address = cols[10],
                note = cols[11],
                mapsUrl = cols[12],
            )
        }
    }

    fun count(context: Context): Int = loadAll(context).size

    fun clear(context: Context) {
        synchronized(this) {
            File(context.filesDir, STORE_FILE).delete()
        }
    }

    /** Formats records as RFC 4180 CSV. */
    fun toCsv(records: List<SurveyRecord>): String = buildString {
        appendLine(CSV_HEADER)
        for (r in records) {
            val row = listOf(
                r.timestampIso,
                r.fileName,
                r.tm3Zone.orEmpty(),
                r.tm3Easting?.let { String.format(Locale.US, "%.3f", it) }.orEmpty(),
                r.tm3Northing?.let { String.format(Locale.US, "%.3f", it) }.orEmpty(),
                r.latitude?.let { String.format(Locale.US, "%.6f", it) }.orEmpty(),
                r.longitude?.let { String.format(Locale.US, "%.6f", it) }.orEmpty(),
                r.elevationMetres?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                r.elevationType.orEmpty(),
                r.azimuthDegrees?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                r.address,
                r.note,
                r.mapsUrl,
            )
            appendLine(row.joinToString(",") { escapeCsv(it) })
        }
    }

    /** Formats geo-referenced records as RFC 7946 GeoJSON FeatureCollection. */
    fun toGeoJson(records: List<SurveyRecord>): String {
        val features = records.mapNotNull { r ->
            val lat = r.latitude ?: return@mapNotNull null
            val lon = r.longitude ?: return@mapNotNull null
            val coords = if (r.elevationMetres != null) {
                String.format(Locale.US, "[%.6f, %.6f, %.2f]", lon, lat, r.elevationMetres)
            } else {
                String.format(Locale.US, "[%.6f, %.6f]", lon, lat)
            }
            val props = buildList {
                add("\"timestamp\":${jsonString(r.timestampIso)}")
                add("\"filename\":${jsonString(r.fileName)}")
                r.tm3Zone?.let { add("\"tm3_zone\":${jsonString(it)}") }
                r.tm3Easting?.let { add("\"tm3_easting\":${String.format(Locale.US, "%.3f", it)}") }
                r.tm3Northing?.let { add("\"tm3_northing\":${String.format(Locale.US, "%.3f", it)}") }
                r.elevationMetres?.let { add("\"elevation_m\":${String.format(Locale.US, "%.2f", it)}") }
                r.elevationType?.let { add("\"elevation_type\":${jsonString(it)}") }
                r.azimuthDegrees?.let { add("\"azimuth_deg\":${String.format(Locale.US, "%.1f", it)}") }
                if (r.address.isNotEmpty()) add("\"address\":${jsonString(r.address)}")
                if (r.note.isNotEmpty()) add("\"note\":${jsonString(r.note)}")
                if (r.mapsUrl.isNotEmpty()) add("\"maps_url\":${jsonString(r.mapsUrl)}")
            }
            "    {\"type\":\"Feature\",\"geometry\":{\"type\":\"Point\",\"coordinates\":$coords},\"properties\":{${props.joinToString(",")}}}"
        }
        return buildString {
            appendLine("{")
            appendLine("  \"type\": \"FeatureCollection\",")
            appendLine("  \"features\": [")
            appendLine(features.joinToString(",\n"))
            appendLine("  ]")
            append("}")
        }
    }

    data class Exported(val fileName: String, val mimeType: String, val uri: Uri?)

    fun exportCsv(context: Context): Exported {
        val records = loadAll(context)
        require(records.isNotEmpty()) { "Belum ada titik survei untuk diekspor" }
        val fileName = "GeoCam_Log_${Format.fileTimestamp(System.currentTimeMillis())}.csv"
        val mime = "text/csv"
        val uri = publishToDownloads(context, fileName, mime, toCsv(records))
        return Exported(fileName, mime, uri)
    }

    fun exportGeoJson(context: Context): Exported {
        val records = loadAll(context)
        require(records.any { it.latitude != null && it.longitude != null }) {
            "Belum ada titik berkoordinat untuk diekspor"
        }
        val fileName = "GeoCam_Log_${Format.fileTimestamp(System.currentTimeMillis())}.geojson"
        val mime = "application/geo+json"
        val uri = publishToDownloads(context, fileName, mime, toGeoJson(records))
        return Exported(fileName, mime, uri)
    }

    private fun publishToDownloads(context: Context, fileName: String, mimeType: String, content: String): Uri? {
        val bytes = content.toByteArray(Charsets.UTF_8)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$EXPORT_FOLDER")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri = resolver.insert(collection, values) ?: error("Folder Downloads tidak bisa diakses")
            try {
                resolver.openOutputStream(uri).use { out ->
                    checkNotNull(out) { "File ekspor tidak bisa ditulis" }
                    out.write(bytes)
                }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                return uri
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        }

        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), EXPORT_FOLDER)
        if (!dir.exists() && !dir.mkdirs()) error("Folder Downloads/$EXPORT_FOLDER tidak bisa dibuat")
        File(dir, fileName).writeBytes(bytes)
        return null
    }

    private fun sanitizeTsv(value: String): String =
        value.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim()

    private fun escapeCsv(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }

    private fun jsonString(value: String): String = buildString {
        append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
        append('"')
    }
}
