package id.geocam.tm3.stamp

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Size
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.File
import kotlin.math.roundToInt

/** Decodes the captured JPEG, burns the stamp + QR, preserves camera EXIF, and publishes to DCIM/GeoCam. */
object PhotoSaver {
    const val FOLDER = "GeoCam"
    private const val JPEG_QUALITY = 92

    private val PRESERVED_CAMERA_EXIF_TAGS = arrayOf(
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
    )

    class Saved(val uri: Uri, val fileName: String, val thumbnail: Bitmap)

    fun save(context: Context, jpeg: ByteArray, rotationDegrees: Int, input: StampInput): Saved {
        val originalExifTags = extractCameraExif(jpeg)
        var bitmap: Bitmap? = null
        var thumbnail: Bitmap? = null
        try {
            val decoded = decodeUpright(jpeg, rotationDegrees)
            bitmap = decoded
            val qrUrl = if (input.showQrCode && input.location != null) {
                QrCode.googleMapsUrl(input.location.latitude, input.location.longitude)
            } else {
                null
            }
            StampRenderer.draw(decoded, StampText.styledLines(input), qrUrl)
            thumbnail = ThumbnailUtils.extractThumbnail(decoded, 240, 240)

            val name = "GeoCam_${Format.fileTimestamp(input.timeMillis)}.jpg"
            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveDirectToMediaStore(context, decoded, name, input, originalExifTags)
            } else {
                saveLegacy(context, decoded, name, input, originalExifTags)
            }
            decoded.recycle()
            bitmap = null

            val readyThumb = checkNotNull(thumbnail)
            thumbnail = null // Ownership transferred to caller.
            return Saved(uri, name, readyThumb)
        } finally {
            bitmap?.recycle()
            thumbnail?.recycle()
        }
    }

    /** Loads the most recent photo thumbnail from DCIM/GeoCam so the gallery button is populated on startup. */
    fun loadLatestThumbnail(context: Context): Saved? = runCatching {
        val resolver = context.contentResolver
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
        )
        val (selection, selectionArgs) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?" to arrayOf("%${Environment.DIRECTORY_DCIM}/$FOLDER%")
        } else {
            @Suppress("DEPRECATION")
            "${MediaStore.Images.Media.DATA} LIKE ?" to arrayOf("%/${Environment.DIRECTORY_DCIM}/$FOLDER/%")
        }
        val sortOrder = "${MediaStore.Images.Media.DATE_TAKEN} DESC, ${MediaStore.Images.Media._ID} DESC"

        resolver.query(collection, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
            if (!cursor.moveToFirst()) return@runCatching null
            val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID))
            val name = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)).orEmpty()
            val uri = ContentUris.withAppendedId(collection, id)
            val thumb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.loadThumbnail(uri, Size(240, 240), null)
            } else {
                resolver.openInputStream(uri)?.use { stream ->
                    val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            } ?: return@runCatching null
            Saved(uri, name, thumb)
        }
    }.getOrNull()

    /**
     * Android 10+: writes JPEG directly into MediaStore and patches EXIF in-place via
     * ParcelFileDescriptor — eliminating temp file creation and copy overhead.
     */
    private fun saveDirectToMediaStore(
        context: Context,
        bitmap: Bitmap,
        name: String,
        input: StampInput,
        cameraTags: Map<String, String>,
    ): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/$FOLDER")
            put(MediaStore.Images.ImageColumns.DATE_TAKEN, input.timeMillis)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: error("Galeri tidak bisa diakses")
        try {
            resolver.openOutputStream(uri)?.buffered()?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            } ?: error("Galeri tidak bisa ditulis")

            resolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                applyExif(ExifInterface(pfd.fileDescriptor), input, cameraTags)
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

    /** Android 8–9 fallback: writes directly into DCIM/GeoCam and registers in MediaStore. */
    private fun saveLegacy(
        context: Context,
        bitmap: Bitmap,
        name: String,
        input: StampInput,
        cameraTags: Map<String, String>,
    ): Uri {
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), FOLDER)
        if (!dir.exists() && !dir.mkdirs()) error("Folder DCIM/$FOLDER tidak bisa dibuat")
        val target = File(dir, name)
        target.outputStream().buffered().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        }
        applyExif(ExifInterface(target.absolutePath), input, cameraTags)
        val values = ContentValues().apply {
            @Suppress("DEPRECATION")
            put(MediaStore.Images.ImageColumns.DATA, target.absolutePath)
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.ImageColumns.DATE_TAKEN, input.timeMillis)
        }
        return context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Galeri tidak bisa diperbarui")
    }

    private fun extractCameraExif(jpeg: ByteArray): Map<String, String> = runCatching {
        val source = ExifInterface(ByteArrayInputStream(jpeg))
        buildMap {
            for (tag in PRESERVED_CAMERA_EXIF_TAGS) {
                source.getAttribute(tag)?.let { put(tag, it) }
            }
        }
    }.getOrDefault(emptyMap())

    private fun decodeUpright(jpeg: ByteArray, rotationDegrees: Int): Bitmap {
        val normalizedRotation = ((rotationDegrees % 360) + 360) % 360
        val options = BitmapFactory.Options().apply {
            inMutable = (normalizedRotation == 0)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bitmap = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, options)
            ?: error("Foto tidak bisa dibaca")
        if (normalizedRotation != 0) {
            val matrix = Matrix().apply { postRotate(normalizedRotation.toFloat()) }
            val rotated = try {
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            } finally {
                bitmap.recycle()
            }
            bitmap = rotated
        }
        if (!bitmap.isMutable) {
            val copy = try {
                bitmap.copy(Bitmap.Config.ARGB_8888, true)
            } finally {
                bitmap.recycle()
            }
            bitmap = copy
        }
        return bitmap
    }

    private fun applyExif(exif: ExifInterface, input: StampInput, cameraTags: Map<String, String>) {
        for ((tag, value) in cameraTags) {
            exif.setAttribute(tag, value)
        }
        input.location?.let { loc ->
            exif.setLatLong(loc.latitude, loc.longitude)
            loc.altitudeMetres?.let { exif.setAltitude(it) }
        }
        input.azimuthDegrees?.let { deg ->
            val normalized = ((deg % 360f) + 360f) % 360f
            val scaled = (normalized * 100f).roundToInt()
            exif.setAttribute(ExifInterface.TAG_GPS_IMG_DIRECTION, "$scaled/100")
            exif.setAttribute(ExifInterface.TAG_GPS_IMG_DIRECTION_REF, "M")
        }
        val dateTime = Format.exifDateTime(input.timeMillis)
        val offset = Format.exifOffset(input.timeMillis)
        exif.setAttribute(ExifInterface.TAG_DATETIME, dateTime)
        exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, dateTime)
        exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, dateTime)
        exif.setAttribute(ExifInterface.TAG_OFFSET_TIME, offset)
        exif.setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, offset)
        exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
        exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, StampText.summary(input))
        exif.setAttribute(ExifInterface.TAG_SOFTWARE, "GeoCam TM-3")
        exif.setAttribute(ExifInterface.TAG_MAKE, Build.MANUFACTURER)
        exif.setAttribute(ExifInterface.TAG_MODEL, Build.MODEL)
        exif.saveAttributes()
    }
}
