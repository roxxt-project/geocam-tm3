package id.geocam.tm3

import android.content.Context

/** Coordinate system displayed on the HUD and burned into the photo stamp. */
enum class CoordinateFormat(val key: String, val label: String, val shortLabel: String) {
    TM3_AND_WGS84("tm3_wgs84", "TM-3 + WGS 84", "TM-3 + Lat/Long"),
    TM3_ONLY("tm3", "TM-3 (BPN)", "TM-3 saja"),
    WGS84_ONLY("wgs84", "WGS 84", "Lat/Long saja");

    companion object {
        fun fromKey(key: String?): CoordinateFormat =
            entries.firstOrNull { it.key == key } ?: TM3_AND_WGS84
    }
}

/** Capture resolution cap for field surveys. */
enum class PhotoResolution(val key: String, val label: String, val width: Int, val height: Int) {
    STANDARD_12MP("12mp", "12 MP (Standar)", 4000, 3000),
    COMPACT_5MP("5mp", "5 MP (Hemat)", 2560, 1920);

    companion object {
        fun fromKey(key: String?): PhotoResolution =
            entries.firstOrNull { it.key == key } ?: STANDARD_12MP
    }
}

/** User choices that control what is shown on the HUD and printed on the photo. */
data class StampSettings(
    val note: String = "",
    val autoIncrementNote: Boolean = false,
    val coordinateFormat: CoordinateFormat = CoordinateFormat.TM3_AND_WGS84,
    val photoResolution: PhotoResolution = PhotoResolution.STANDARD_12MP,
    val decimalComma: Boolean = true,
    val showAddress: Boolean = true,
    val showElevation: Boolean = true,
    val showCompass: Boolean = false,
    val showQrCode: Boolean = true,
    val showGrid: Boolean = true,
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("geocam", Context.MODE_PRIVATE)

    fun load() = StampSettings(
        note = prefs.getString(KEY_NOTE, "").orEmpty(),
        autoIncrementNote = prefs.getBoolean(KEY_AUTO_INC, false),
        coordinateFormat = CoordinateFormat.fromKey(prefs.getString(KEY_COORD_FORMAT, null)),
        photoResolution = PhotoResolution.fromKey(prefs.getString(KEY_RESOLUTION, null)),
        decimalComma = prefs.getBoolean(KEY_COMMA, true),
        showAddress = prefs.getBoolean(KEY_ADDRESS, true),
        showElevation = prefs.getBoolean(KEY_ELEVATION, true),
        showCompass = prefs.getBoolean(KEY_COMPASS, false),
        showQrCode = prefs.getBoolean(KEY_QR_CODE, true),
        showGrid = prefs.getBoolean(KEY_GRID, true),
    )

    fun save(settings: StampSettings) {
        prefs.edit()
            .putString(KEY_NOTE, settings.note)
            .putBoolean(KEY_AUTO_INC, settings.autoIncrementNote)
            .putString(KEY_COORD_FORMAT, settings.coordinateFormat.key)
            .putString(KEY_RESOLUTION, settings.photoResolution.key)
            .putBoolean(KEY_COMMA, settings.decimalComma)
            .putBoolean(KEY_ADDRESS, settings.showAddress)
            .putBoolean(KEY_ELEVATION, settings.showElevation)
            .putBoolean(KEY_COMPASS, settings.showCompass)
            .putBoolean(KEY_QR_CODE, settings.showQrCode)
            .putBoolean(KEY_GRID, settings.showGrid)
            .apply()
    }

    private companion object {
        const val KEY_NOTE = "note"
        const val KEY_AUTO_INC = "auto_increment_note"
        const val KEY_COORD_FORMAT = "coord_format"
        const val KEY_RESOLUTION = "photo_resolution"
        const val KEY_COMMA = "decimal_comma"
        const val KEY_ADDRESS = "show_address"
        const val KEY_ELEVATION = "show_elevation"
        const val KEY_COMPASS = "show_compass"
        const val KEY_QR_CODE = "show_qr_code"
        const val KEY_GRID = "show_grid"
    }
}
