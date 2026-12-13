package id.geocam.tm3.ui

import android.graphics.Bitmap
import android.location.Location
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.geocam.tm3.CoordinateFormat
import id.geocam.tm3.geo.Tm3
import id.geocam.tm3.stamp.Format
import id.geocam.tm3.stamp.bestElevation
import id.geocam.tm3.stamp.isMockCompat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Flash / torch control states for the camera top bar. */
enum class FlashState(val label: String, val shortTag: String) {
    OFF("Flash mati", ""),
    AUTO("Flash otomatis", "A"),
    ON("Flash aktif", "ON"),
    TORCH("Senter aktif", "T");

    fun next(): FlashState = entries[(ordinal + 1) % entries.size]
}

/**
 * Lays its single child out in a frame turned by [degrees] (multiples of 90), so text stays
 * upright and the HUD uses the long side of the screen in landscape.
 */
@Composable
internal fun RotatedFrame(degrees: Float, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val quarterTurn = degrees == 90f || degrees == -90f
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val childWidth = if (quarterTurn) height else width
        val childHeight = if (quarterTurn) width else height
        val placeable = measurables.first().measure(Constraints.fixed(childWidth, childHeight))
        layout(width, height) {
            placeable.placeWithLayer((width - childWidth) / 2, (height - childHeight) / 2) {
                rotationZ = degrees
            }
        }
    }
}

/** Rule-of-thirds grid and a fine topographic centre crosshair. */
@Composable
internal fun ViewfinderGuides(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val grid = Color.White.copy(alpha = 0.13f)
        val line = 1.dp.toPx()
        for (i in 1..2) {
            val x = size.width * i / 3
            val y = size.height * i / 3
            drawLine(grid, Offset(x, 0f), Offset(x, size.height), line)
            drawLine(grid, Offset(0f, y), Offset(size.width, y), line)
        }
        val c = center
        val arm = 13.dp.toPx()
        val gap = 5.dp.toPx()
        val cross = Color.White.copy(alpha = 0.78f)
        val w = 1.4.dp.toPx()
        drawLine(cross, Offset(c.x - arm, c.y), Offset(c.x - gap, c.y), w, StrokeCap.Round)
        drawLine(cross, Offset(c.x + gap, c.y), Offset(c.x + arm, c.y), w, StrokeCap.Round)
        drawLine(cross, Offset(c.x, c.y - arm), Offset(c.x, c.y - gap), w, StrokeCap.Round)
        drawLine(cross, Offset(c.x, c.y + gap), Offset(c.x, c.y + arm), w, StrokeCap.Round)
        drawCircle(Accent, radius = 2.dp.toPx(), center = c)
    }
}

/** Animated mint-emerald corner-bracket focus reticle shown where the user taps. */
@Composable
internal fun FocusReticle(point: Offset, modifier: Modifier = Modifier) {
    val sizePx = 68.dp
    Box(
        modifier = modifier
            .offset {
                val half = (sizePx.toPx() / 2f).roundToInt()
                IntOffset(point.x.roundToInt() - half, point.y.roundToInt() - half)
            }
            .size(sizePx),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 2.dp.toPx()
            val corner = 13.dp.toPx()
            val w = size.width
            val h = size.height
            drawLine(Accent, Offset(0f, 0f), Offset(corner, 0f), stroke, StrokeCap.Round)
            drawLine(Accent, Offset(0f, 0f), Offset(0f, corner), stroke, StrokeCap.Round)
            drawLine(Accent, Offset(w, 0f), Offset(w - corner, 0f), stroke, StrokeCap.Round)
            drawLine(Accent, Offset(w, 0f), Offset(w, corner), stroke, StrokeCap.Round)
            drawLine(Accent, Offset(0f, h), Offset(corner, h), stroke, StrokeCap.Round)
            drawLine(Accent, Offset(0f, h), Offset(0f, h - corner), stroke, StrokeCap.Round)
            drawLine(Accent, Offset(w, h), Offset(w - corner, h), stroke, StrokeCap.Round)
            drawLine(Accent, Offset(w, h), Offset(w, h - corner), stroke, StrokeCap.Round)
            drawCircle(Accent, radius = 2.2.dp.toPx(), center = center)
        }
    }
}

/** Minimal top bar: Zone/Format selector on the left, clean 44–48dp camera controls on the right. */
@Composable
internal fun TopCameraBar(
    zoneLabel: String,
    isMock: Boolean,
    locationOff: Boolean,
    hasFlash: Boolean,
    flashState: FlashState,
    showGrid: Boolean,
    onCycleFormat: () -> Unit,
    onCycleFlash: () -> Unit,
    onToggleGrid: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left: Zone / Coordinate system pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(OverlayScrim)
                    .border(1.dp, BorderHairline, RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClick = onCycleFormat)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (locationOff) AlertRed else Accent),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = zoneLabel,
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp,
                )
            }

            if (isMock) {
                Text(
                    text = "PALSU",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(AlertRed)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                )
            }
        }

        // Right: Flash, Grid, Settings icon pills (consistent 44dp touch targets)
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(OverlayScrim)
                .border(1.dp, BorderHairline, RoundedCornerShape(14.dp))
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasFlash) {
                val active = flashState != FlashState.OFF
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button, onClick = onCycleFlash)
                        .semantics { contentDescription = flashState.label }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BoltIcon(tint = if (active) Accent else TextPrimary, crossed = !active)
                    if (flashState.shortTag.isNotEmpty()) {
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = flashState.shortTag,
                            color = Accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button, onClick = onToggleGrid)
                    .semantics { contentDescription = if (showGrid) "Sembunyikan garis bantu" else "Tampilkan garis bantu" },
                contentAlignment = Alignment.Center,
            ) {
                GridIcon(tint = if (showGrid) Accent else TextMuted)
            }

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button, onClick = onOpenSettings)
                    .semantics { contentDescription = "Pengaturan" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Settings, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(19.dp))
            }
        }
    }
}

/**
 * WYSIWYG bottom-left telemetry overlay aligned right above the shutter dock,
 * mirroring where the watermark is burned into the photo. Zero accuracy clutter.
 */
@Composable
internal fun BottomCoordinateStrip(
    location: Location?,
    address: String?,
    coordinateFormat: CoordinateFormat,
    decimalComma: Boolean,
    showElevation: Boolean,
    azimuthDegrees: Float?,
    locationOff: Boolean,
    note: String,
    onOpenQr: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tm3 = location?.let { Tm3.project(it.latitude, it.longitude) }
    val showTm3 = coordinateFormat != CoordinateFormat.WGS84_ONLY && tm3 != null
    val shape = RoundedCornerShape(14.dp)

    Row(
        modifier = modifier
            .height(IntrinsicSize.Min)
            .widthIn(max = 278.dp)
            .clip(shape)
            .background(OverlayScrim)
            .border(1.dp, BorderHairline, shape)
            .clickable(enabled = location != null, role = Role.Button, onClick = onOpenQr)
            .semantics { contentDescription = "Koordinat lokasi. Ketuk untuk menampilkan QR Google Maps" }
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Vertical survey mint-emerald stripe
        Box(
            Modifier
                .width(3.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .background(if (locationOff) AlertRed else Accent),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            when {
                location == null -> {
                    Text(
                        text = if (locationOff) "GPS mati · aktifkan lokasi" else "Mencari koordinat GPS…",
                        color = if (locationOff) AlertRed else TextMuted,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                showTm3 && tm3 != null -> {
                    CoordLine("E", Format.metres(tm3.easting, decimalComma), "m")
                    CoordLine("N", Format.metres(tm3.northing, decimalComma), "m")
                    if (coordinateFormat == CoordinateFormat.TM3_AND_WGS84) {
                        Text(
                            text = Format.latLon(location.latitude, location.longitude),
                            color = TextMuted,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                else -> {
                    CoordLine("Lat", Format.degrees(location.latitude, decimalComma), "°")
                    CoordLine("Lon", Format.degrees(location.longitude, decimalComma), "°")
                }
            }

            val metaParts = buildList {
                if (showElevation && location != null) {
                    location.bestElevation()?.let { (alt, isMsl) ->
                        add(Format.elevation(alt, decimalComma, isMsl))
                    }
                }
                if (azimuthDegrees != null) {
                    add(Format.azimuth(azimuthDegrees))
                }
                if (note.isNotBlank()) {
                    add(note)
                }
            }
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString(" · "),
                    color = Color(0xFFDCE4EE),
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (location != null && !address.isNullOrBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.LocationOn, contentDescription = null, tint = Accent, modifier = Modifier.size(11.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = address,
                        color = TextMuted,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (location != null) {
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(AccentDim)
                    .border(1.dp, Accent.copy(alpha = 0.45f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                QrMiniIcon(tint = Accent)
            }
        }
    }
}

@Composable
private fun CoordLine(label: String, value: String, unit: String) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text = label,
            color = Accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.width(26.dp).padding(bottom = 2.dp),
        )
        Text(
            text = value,
            color = TextPrimary,
            fontSize = 16.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.width(2.dp))
        Text(
            text = unit,
            color = TextMuted,
            fontSize = 11.sp,
            modifier = Modifier.padding(bottom = 1.dp),
        )
    }
}

/** Compact thumb-zone zoom pill (1x / 2x toggle + live pinch readout). */
@Composable
internal fun ZoomPill(
    zoomRatio: Float,
    maxZoomRatio: Float,
    onSelectZoom: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (maxZoomRatio < 1.8f) return
    val nextZoom = if (zoomRatio < 1.5f) 2f.coerceAtMost(maxZoomRatio) else 1f
    val zoomLabel = if (abs(zoomRatio - zoomRatio.roundToInt()) < 0.08f) {
        "${zoomRatio.roundToInt()}×"
    } else {
        String.format(Locale.US, "%.1f×", zoomRatio)
    }
    val zoomed = zoomRatio > 1.05f
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (zoomed) Accent else OverlayScrim)
            .border(1.dp, if (zoomed) Accent else BorderHairline, CircleShape)
            .clickable(role = Role.Button) { onSelectZoom(nextZoom) }
            .semantics { contentDescription = "Zoom kamera $zoomLabel" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = zoomLabel,
            color = if (zoomed) Color(0xFF04140E) else TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
internal fun Thumbnail(bitmap: Bitmap?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .size(52.dp)
            .clip(shape)
            .background(SurfaceSubtle)
            .border(1.5.dp, BorderHairline, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Buka foto terakhir" },
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null && !bitmap.isRecycled) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            GalleryIcon(tint = TextMuted)
        }
    }
}

@Composable
internal fun QuickNoteButton(
    hasNote: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(if (hasNote) AccentDim else SurfaceSubtle)
            .border(1.dp, if (hasNote) Accent.copy(alpha = 0.65f) else BorderHairline, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (hasNote) "Edit catatan titik" else "Tambah catatan titik" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Edit,
            contentDescription = null,
            tint = if (hasNote) Accent else TextPrimary,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Instant pro camera shutter button — always ready to shoot immediately with zero gating. */
@Composable
internal fun InstantShutter(
    busy: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(if (pressed) 0.90f else 1f, tween(90), label = "press")
    val ringColor by animateColorAsState(
        targetValue = if (pressed || busy) Accent else TextPrimary,
        animationSpec = tween(120),
        label = "ring",
    )
    Box(
        modifier = Modifier
            .size(80.dp)
            .scale(pressScale)
            .border(3.5.dp, ringColor, CircleShape)
            .padding(7.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = !busy,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = "Ambil foto" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(if (busy) TextPrimary.copy(alpha = 0.45f) else TextPrimary),
        )
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(26.dp),
                strokeWidth = 2.8.dp,
                color = Accent,
            )
        }
    }
}

@Composable
private fun BoltIcon(tint: Color, crossed: Boolean) {
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.58f, h * 0.08f)
            lineTo(w * 0.22f, h * 0.54f)
            lineTo(w * 0.50f, h * 0.54f)
            lineTo(w * 0.40f, h * 0.92f)
            lineTo(w * 0.78f, h * 0.44f)
            lineTo(w * 0.50f, h * 0.44f)
            close()
        }
        drawPath(path, color = tint, style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round))
        if (crossed) {
            drawLine(
                color = tint,
                start = Offset(w * 0.14f, h * 0.14f),
                end = Offset(w * 0.86f, h * 0.86f),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun GridIcon(tint: Color) {
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.5.dp.toPx()
        drawLine(tint, Offset(w / 3f, 0f), Offset(w / 3f, h), sw, StrokeCap.Round)
        drawLine(tint, Offset(2f * w / 3f, 0f), Offset(2f * w / 3f, h), sw, StrokeCap.Round)
        drawLine(tint, Offset(0f, h / 3f), Offset(w, h / 3f), sw, StrokeCap.Round)
        drawLine(tint, Offset(0f, 2f * h / 3f), Offset(w, 2f * h / 3f), sw, StrokeCap.Round)
    }
}

@Composable
private fun GalleryIcon(tint: Color) {
    Canvas(Modifier.size(18.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.5.dp.toPx()
        val mountain = Path().apply {
            moveTo(w * 0.12f, h * 0.78f)
            lineTo(w * 0.38f, h * 0.44f)
            lineTo(w * 0.58f, h * 0.66f)
            lineTo(w * 0.72f, h * 0.52f)
            lineTo(w * 0.88f, h * 0.78f)
        }
        drawPath(mountain, color = tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(tint, radius = w * 0.09f, center = Offset(w * 0.30f, h * 0.28f))
    }
}

@Composable
private fun QrMiniIcon(tint: Color) {
    Canvas(Modifier.size(15.dp)) {
        val u = size.width / 7f
        val sw = 1.3.dp.toPx()
        // Top-left finder
        drawRect(tint, topLeft = Offset(0f, 0f), size = androidx.compose.ui.geometry.Size(u * 2.6f, u * 2.6f), style = Stroke(sw))
        // Top-right finder
        drawRect(tint, topLeft = Offset(u * 4.4f, 0f), size = androidx.compose.ui.geometry.Size(u * 2.6f, u * 2.6f), style = Stroke(sw))
        // Bottom-left finder
        drawRect(tint, topLeft = Offset(0f, u * 4.4f), size = androidx.compose.ui.geometry.Size(u * 2.6f, u * 2.6f), style = Stroke(sw))
        // Data dots bottom-right
        drawRect(tint, topLeft = Offset(u * 4.4f, u * 4.4f), size = androidx.compose.ui.geometry.Size(u * 1.1f, u * 1.1f))
        drawRect(tint, topLeft = Offset(u * 5.9f, u * 5.9f), size = androidx.compose.ui.geometry.Size(u * 1.1f, u * 1.1f))
    }
}
