package id.geocam.tm3.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.location.Location
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.geocam.tm3.geo.Tm3
import id.geocam.tm3.stamp.Format
import id.geocam.tm3.stamp.QrCode

private const val QUICK_NOTE_MAX = 40

/** Fast inline dialog for tagging survey points (e.g. BT-01 -> BT-02) without opening full settings. */
@Composable
fun QuickNoteDialog(
    initialNote: String,
    initialAutoIncrement: Boolean,
    onDismiss: () -> Unit,
    onSave: (note: String, autoIncrement: Boolean) -> Unit,
) {
    var note by remember { mutableStateOf(initialNote) }
    var autoInc by remember { mutableStateOf(initialAutoIncrement) }
    val shape = RoundedCornerShape(22.dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .border(1.dp, BorderHairline, shape),
            shape = shape,
            color = SurfaceElevated,
        ) {
            Column(Modifier.padding(20.dp)) {
                Text(
                    text = "Catatan Titik Survei",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                )
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(QUICK_NOTE_MAX) },
                        placeholder = { Text("mis. BT-01", color = TextMuted) },
                        singleLine = true,
                        supportingText = {
                            Text(
                                "${note.length}/$QUICK_NOTE_MAX",
                                color = TextMuted,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.End,
                            )
                        },
                        trailingIcon = {
                            if (note.isNotEmpty()) {
                                IconButton(onClick = { note = "" }) {
                                    Icon(Icons.Filled.Clear, contentDescription = "Hapus", tint = TextMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )

                    // +1 Quick Increment button
                    Box(
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .height(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AccentDim)
                            .border(1.dp, Accent.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .clickable { note = Format.incrementNote(note, QUICK_NOTE_MAX) }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "+1",
                            color = Accent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { autoInc = !autoInc }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Otomatis +1 setelah jepret", fontSize = 14.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
                        Text("Naikkan nomor titik tiap kali memotret", fontSize = 11.5.sp, color = TextMuted)
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = autoInc,
                        onCheckedChange = { autoInc = it },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = Accent,
                            checkedThumbColor = Color(0xFF04140E),
                            uncheckedTrackColor = SurfaceSubtle,
                            uncheckedThumbColor = TextMuted,
                            uncheckedBorderColor = BorderHairline,
                        ),
                    )
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Batal", color = TextMuted)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onSave(note.trim(), autoInc) },
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF04140E)),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Simpan", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * Live offline QR Code modal for the current GPS fix.
 * Scanning the QR with any phone opens Google Maps directly at this coordinate.
 */
@Composable
fun QrLocationDialog(
    location: Location,
    decimalComma: Boolean,
    onCopied: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val mapsUrl = remember(location.latitude, location.longitude) {
        QrCode.googleMapsUrl(location.latitude, location.longitude)
    }
    val tm3 = remember(location.latitude, location.longitude) {
        Tm3.project(location.latitude, location.longitude)
    }
    val qrBitmap: Bitmap? = remember(mapsUrl) {
        runCatching { QrCode.createBitmap(mapsUrl, 512) }.getOrNull()
    }
    DisposableEffect(qrBitmap) {
        onDispose { qrBitmap?.recycle() }
    }

    val shape = RoundedCornerShape(24.dp)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .border(1.dp, BorderHairline, shape),
            shape = shape,
            color = SurfaceElevated,
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "QR Lokasi Google Maps",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Scan QR untuk membuka titik ini di Google Maps",
                    fontSize = 12.sp,
                    color = TextMuted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))

                Box(
                    modifier = Modifier
                        .size(220.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White)
                        .padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (qrBitmap != null && !qrBitmap.isRecycled) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "QR Code Google Maps",
                            modifier = Modifier.size(196.dp),
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SurfaceSubtle)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (tm3 != null) {
                        Text(
                            text = "TM-3 Zona ${tm3.zone.name}",
                            color = Accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "E ${Format.metres(tm3.easting, decimalComma)}  ·  N ${Format.metres(tm3.northing, decimalComma)}",
                            color = TextPrimary,
                            fontSize = 12.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(2.dp))
                    }
                    Text(
                        text = Format.latLon(location.latitude, location.longitude),
                        color = TextMuted,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val text = buildString {
                                if (tm3 != null) {
                                    appendLine("TM-3 Zona ${tm3.zone.name}")
                                    appendLine("X (E): ${Format.metres(tm3.easting, decimalComma)} m")
                                    appendLine("Y (N): ${Format.metres(tm3.northing, decimalComma)} m")
                                }
                                appendLine("WGS 84: ${Format.latLon(location.latitude, location.longitude)}")
                                append(mapsUrl)
                            }
                            clipboard.setPrimaryClip(ClipData.newPlainText("Koordinat GeoCam", text))
                            onCopied()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Salin", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF04140E)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Tutup", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
