package id.geocam.tm3.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Precision Topographic Dark Palette (Matte Graphite + Survey Mint-Emerald)
val Accent = Color(0xFF00E5A0)
val AccentDim = Color(0x2E00E5A0)
val CanvasDark = Color(0xFF0B0E11)
val SurfaceElevated = Color(0xFF13171C)
val SurfaceSubtle = Color(0xFF1C222B)
val DockScrim = Color(0xEB0B0E11)
val OverlayScrim = Color(0xA80B0E11)
val BorderHairline = Color(0x29FFFFFF)
val TextPrimary = Color(0xFFF4F6F8)
val TextMuted = Color(0xFF9AA6B8)
val AlertRed = Color(0xFFFF5A5F)

private val colors = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF04140E),
    secondary = Accent,
    background = CanvasDark,
    onBackground = TextPrimary,
    surface = SurfaceElevated,
    onSurface = TextPrimary,
    surfaceContainerHigh = SurfaceSubtle,
    error = AlertRed,
)

@Composable
fun GeoCamTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, content = content)
}
