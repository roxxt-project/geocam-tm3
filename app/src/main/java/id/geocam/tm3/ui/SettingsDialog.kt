package id.geocam.tm3.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.geocam.tm3.CoordinateFormat
import id.geocam.tm3.PhotoResolution
import id.geocam.tm3.StampSettings
import id.geocam.tm3.stamp.Format
import id.geocam.tm3.stamp.PhotoSaver

private const val NOTE_MAX = 40

@Composable
fun SettingsDialog(
    initial: StampSettings,
    hasCompass: Boolean,
    surveyLogCount: Int,
    onExportCsv: () -> Unit,
    onExportGeoJson: () -> Unit,
    onClearLog: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (StampSettings) -> Unit,
) {
    var note by remember { mutableStateOf(initial.note) }
    var autoIncrementNote by remember { mutableStateOf(initial.autoIncrementNote) }
    var coordinateFormat by remember { mutableStateOf(initial.coordinateFormat) }
    var photoResolution by remember { mutableStateOf(initial.photoResolution) }
    var decimalComma by remember { mutableStateOf(initial.decimalComma) }
    var showAddress by remember { mutableStateOf(initial.showAddress) }
    var showElevation by remember { mutableStateOf(initial.showElevation) }
    var showCompass by remember { mutableStateOf(initial.showCompass) }
    var showQrCode by remember { mutableStateOf(initial.showQrCode) }
    var showGrid by remember { mutableStateOf(initial.showGrid) }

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
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            ) {
                Text(
                    text = "Pengaturan GeoCam",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "DCIM/${PhotoSaver.FOLDER} · Offline tanpa akses internet",
                    fontSize = 12.sp,
                    color = TextMuted,
                )

                Spacer(Modifier.height(16.dp))

                SectionLabel("FORMAT KOORDINAT")
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceSubtle)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (option in CoordinateFormat.entries) {
                        val selected = option == coordinateFormat
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (selected) Accent else Color.Transparent)
                                .clickable { coordinateFormat = option }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = option.label,
                                color = if (selected) Color(0xFF04140E) else TextMuted,
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                SectionLabel("RESOLUSI FOTO")
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceSubtle)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (option in PhotoResolution.entries) {
                        val selected = option == photoResolution
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (selected) Accent else Color.Transparent)
                                .clickable { photoResolution = option }
                                .padding(vertical = 9.dp, horizontal = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = option.label,
                                color = if (selected) Color(0xFF04140E) else TextMuted,
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                SectionLabel("CATATAN TITIK SURVEI")
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(NOTE_MAX) },
                    placeholder = { Text("mis. BT-01, Patok Utara", color = TextMuted) },
                    singleLine = true,
                    supportingText = {
                        Text(
                            "${note.length}/$NOTE_MAX",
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
                                Icon(Icons.Filled.Clear, contentDescription = "Hapus catatan", tint = TextMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(4.dp))
                HorizontalDivider(color = BorderHairline)
                Spacer(Modifier.height(12.dp))

                SectionLabel("TAMPILAN & STAMP")
                Spacer(Modifier.height(4.dp))

                ToggleRow(
                    title = "QR Code Google Maps",
                    subtitle = "Cetak QR lokasi di foto agar bisa di-scan ke Maps",
                    checked = showQrCode,
                    onChange = { showQrCode = it },
                )
                ToggleRow(
                    title = "Otomatis +1 catatan",
                    subtitle = "Naikkan nomor titik tiap jepret (BT-01 → BT-02)",
                    checked = autoIncrementNote,
                    onChange = { autoIncrementNote = it },
                )
                val sampleCoord = if (coordinateFormat == CoordinateFormat.WGS84_ONLY) {
                    Format.degrees(-6.175392, decimalComma)
                } else {
                    Format.metres(236205.15, decimalComma) + " m"
                }
                ToggleRow(
                    title = "Koma desimal",
                    subtitle = "Contoh: $sampleCoord",
                    checked = decimalComma,
                    onChange = { decimalComma = it },
                )
                ToggleRow(
                    title = "Tampilkan alamat",
                    subtitle = "Kelurahan, kecamatan, kota",
                    checked = showAddress,
                    onChange = { showAddress = it },
                )
                ToggleRow(
                    title = "Tampilkan elevasi",
                    subtitle = "Ketinggian GPS (mdpl / meter)",
                    checked = showElevation,
                    onChange = { showElevation = it },
                )
                if (hasCompass) {
                    ToggleRow(
                        title = "Tampilkan kompas",
                        subtitle = "Arah azimuth kamera & EXIF",
                        checked = showCompass,
                        onChange = { showCompass = it },
                    )
                }
                ToggleRow(
                    title = "Garis bantu bidik",
                    subtitle = "Grid 3×3 dan crosshair tengah",
                    checked = showGrid,
                    onChange = { showGrid = it },
                )

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = BorderHairline)
                Spacer(Modifier.height(12.dp))

                // Survey Log Export section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionLabel("LOG SURVEI ($surveyLogCount TITIK)")
                    if (surveyLogCount > 0) {
                        Text(
                            text = "Reset",
                            color = AlertRed,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onClearLog)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onExportCsv,
                        enabled = surveyLogCount > 0,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Export CSV", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = onExportGeoJson,
                        enabled = surveyLogCount > 0,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Export GeoJSON", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "File ekspor tersimpan di Downloads/GeoCam (siap untuk QGIS / AutoCAD / Google Earth).",
                    color = TextMuted,
                    fontSize = 11.sp,
                )

                Spacer(Modifier.height(16.dp))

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
                        onClick = {
                            onSave(
                                StampSettings(
                                    note = note.trim(),
                                    autoIncrementNote = autoIncrementNote,
                                    coordinateFormat = coordinateFormat,
                                    photoResolution = photoResolution,
                                    decimalComma = decimalComma,
                                    showAddress = showAddress,
                                    showElevation = showElevation,
                                    showCompass = showCompass,
                                    showQrCode = showQrCode,
                                    showGrid = showGrid,
                                ),
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Accent,
                            contentColor = Color(0xFF04140E),
                        ),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Simpan", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = Accent,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
    )
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
            Text(subtitle, color = TextMuted, fontSize = 11.5.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = Accent,
                checkedThumbColor = Color(0xFF04140E),
                uncheckedTrackColor = SurfaceSubtle,
                uncheckedThumbColor = TextMuted,
                uncheckedBorderColor = BorderHairline,
            ),
        )
    }
}
