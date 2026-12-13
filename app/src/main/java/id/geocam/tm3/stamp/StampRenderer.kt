package id.geocam.tm3.stamp

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Burns the topographic survey stamp into the bottom-left corner of a mutable bitmap,
 * optionally accompanied by a scannable Google Maps QR Code on the right side of the panel.
 */
object StampRenderer {
    private val ACCENT = 0xFF00E5A0.toInt()
    private val WARNING = 0xFFFF5A5F.toInt()
    private val SUBTLE = 0xFFCBD5E1.toInt()
    private val PANEL = 0xBA0B0E11.toInt()
    private val BORDER = 0x2EFFFFFF

    fun draw(bitmap: Bitmap, lines: List<StampLine>, qrUrl: String? = null) {
        require(bitmap.isMutable) { "bitmap must be mutable" }
        if (lines.isEmpty()) return

        val canvas = Canvas(bitmap)
        val shortSide = min(bitmap.width, bitmap.height).toFloat()

        val textSize = shortSide * 0.0255f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            this.textSize = textSize
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setShadowLayer(textSize * 0.08f, 0f, textSize * 0.04f, 0xB3000000.toInt())
        }

        val margin = shortSide * 0.03f
        val padX = textSize * 0.78f
        val padY = textSize * 0.68f
        val bar = textSize * 0.22f
        val lineHeight = textSize * 1.34f
        val qrGap = if (qrUrl != null) padX * 0.9f else 0f
        val qrBoxSize = if (qrUrl != null) (shortSide * 0.145f).coerceAtLeast(110f) else 0f
        val maxTextWidth = (bitmap.width - 2 * margin - 2 * padX - bar - qrGap - qrBoxSize)
            .coerceAtLeast(shortSide * 0.35f)

        val wrapped = lines.flatMap { line ->
            wrap(line.text, paint, maxTextWidth).map { part -> StampLine(part, line.style) }
        }
        if (wrapped.isEmpty()) return

        val metrics = paint.fontMetrics
        val textWidth = wrapped.maxOf { paint.measureText(it.text) }
        val textBlockHeight = (metrics.descent - metrics.ascent) + (wrapped.size - 1) * lineHeight
        val contentHeight = maxOf(textBlockHeight, qrBoxSize)
        val panelWidth = bar + 2 * padX + textWidth + qrGap + qrBoxSize
        val panelHeight = 2 * padY + contentHeight
        val left = margin
        val top = bitmap.height - margin - panelHeight
        val radius = padY * 0.55f
        val panelRect = RectF(left, top, left + panelWidth, top + panelHeight)

        // Matte graphite panel
        canvas.drawRoundRect(
            panelRect,
            radius,
            radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PANEL },
        )
        // Subtle hairline border
        canvas.drawRoundRect(
            panelRect,
            radius,
            radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = BORDER
                style = Paint.Style.STROKE
                strokeWidth = (shortSide * 0.0018f).coerceAtLeast(1.5f)
            },
        )
        // Left mint-emerald survey stripe
        canvas.drawRoundRect(
            RectF(left, top, left + bar, top + panelHeight),
            bar / 2f,
            bar / 2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ACCENT },
        )

        // Text lines (vertically centered if QR is taller)
        val x = left + bar + padX
        val textTopOffset = (contentHeight - textBlockHeight) / 2f
        var baseline = top + padY + textTopOffset - metrics.ascent
        for (line in wrapped) {
            paint.color = when (line.style) {
                StampLineStyle.ACCENT -> ACCENT
                StampLineStyle.HIGHLIGHT -> Color.WHITE
                StampLineStyle.WARNING -> WARNING
                StampLineStyle.NORMAL -> SUBTLE
            }
            canvas.drawText(line.text, x, baseline, paint)
            baseline += lineHeight
        }

        // Scannable Google Maps QR Code on the right side of the panel
        if (qrUrl != null && qrBoxSize > 0f) {
            val qrLeft = x + textWidth + qrGap
            val qrTop = top + padY + (contentHeight - qrBoxSize) / 2f
            val qrPad = qrBoxSize * 0.06f
            val qrBgRect = RectF(qrLeft, qrTop, qrLeft + qrBoxSize, qrTop + qrBoxSize)
            canvas.drawRoundRect(
                qrBgRect,
                radius * 0.55f,
                radius * 0.55f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE },
            )
            val qrPx = (qrBoxSize - 2 * qrPad).roundToInt().coerceAtLeast(64)
            runCatching { QrCode.createBitmap(qrUrl, qrPx) }.getOrNull()?.let { qrBitmap ->
                try {
                    val dst = RectF(
                        qrLeft + qrPad,
                        qrTop + qrPad,
                        qrLeft + qrBoxSize - qrPad,
                        qrTop + qrBoxSize - qrPad,
                    )
                    canvas.drawBitmap(qrBitmap, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                } finally {
                    qrBitmap.recycle()
                }
            }
        }
    }

    /** Greedy word wrap; a single word longer than the width stays on its own line. */
    private fun wrap(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (paint.measureText(text) <= maxWidth) return listOf(text)
        val out = mutableListOf<String>()
        var current = ""
        for (word in text.split(' ')) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth || current.isEmpty()) {
                current = candidate
            } else {
                out += current
                current = word
            }
        }
        if (current.isNotEmpty()) out += current
        return out
    }
}
