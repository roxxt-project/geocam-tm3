package id.geocam.tm3.stamp

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.Locale

/**
 * Offline QR Code generator for Google Maps location links.
 * Scanning the QR opens Google Maps directly at the stamped WGS 84 coordinate.
 */
object QrCode {
    /** Universal Google Maps coordinate URL (works on Android, iOS, and desktop browsers). */
    fun googleMapsUrl(latitude: Double, longitude: Double): String =
        String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", latitude, longitude)

    /** Pure-JVM matrix generation (unit-testable without Android Bitmap). */
    fun encodeMatrix(content: String, sizePx: Int): BitMatrix {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 1,
        )
        return QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
    }

    /** Renders a crisp black-on-white QR code bitmap ready for UI display or photo stamping. */
    fun createBitmap(content: String, sizePx: Int): Bitmap {
        val matrix = encodeMatrix(content, sizePx)
        val w = matrix.width
        val h = matrix.height
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                pixels[rowOffset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }
}
