package com.ownpace.app.ui

import android.content.Context
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ownpace.app.R

/** The colours of one appearance. */
data class Palette(
    val bg: Color, val raised: Color, val text: Color, val muted: Color, val rail: Color,
    val divider: Color, val now: Color, val onNow: Color, val ok: Color, val error: Color,
)

val LightPalette = Palette(
    bg = Color(0xFFFFFFFF), raised = Color(0xFFF1EFEA), text = Color(0xFF111111), muted = Color(0xFF55534F),
    rail = Color(0xFFA8A49B), divider = Color(0xFFD8D5CE), now = Color(0xFFC9320A), onNow = Color(0xFFFFFFFF),
    ok = Color(0xFF17714F), error = Color(0xFFB3261E),
)

val DarkPalette = Palette(
    bg = Color(0xFF101010), raised = Color(0xFF1F1E1C), text = Color(0xFFF4F2ED), muted = Color(0xFFADA9A0),
    rail = Color(0xFF6F6B64), divider = Color(0xFF35332F), now = Color(0xFFFF6A3D), onNow = Color(0xFF1A0D06),
    ok = Color(0xFF4CC797), error = Color(0xFFFF8A80),
)

/** Colour tokens of the appearance in use. Reading one while drawing follows a change of appearance. */
object Line {
    var palette by mutableStateOf(LightPalette)
    val Bg get() = palette.bg
    val Raised get() = palette.raised
    val Text get() = palette.text
    val Muted get() = palette.muted
    val Rail get() = palette.rail
    val Divider get() = palette.divider
    val Now get() = palette.now
    val OnNow get() = palette.onNow
    val Ok get() = palette.ok
    val Error get() = palette.error
}

/** Whether the app follows the phone or keeps one appearance, remembered between launches. */
enum class Appearance { AUTO, LIGHT, DARK }

object AppearanceStore {
    var chosen by mutableStateOf(Appearance.AUTO)
        private set

    private fun prefs(context: Context) = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

    fun load(context: Context) {
        chosen = Appearance.entries.firstOrNull { it.name == prefs(context).getString("mode", null) } ?: Appearance.AUTO
    }

    fun choose(context: Context, appearance: Appearance) {
        chosen = appearance
        prefs(context).edit().putString("mode", appearance.name).apply()
    }
}

val Condensed = FontFamily(
    Font(R.font.barlow_condensed_bold, FontWeight.Bold),
    Font(R.font.barlow_condensed_extrabold, FontWeight.ExtraBold),
)

private val barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_bold, FontWeight.Bold),
)

private fun text(size: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = barlow, fontSize = size.sp, fontWeight = weight,
    lineHeight = (size * 1.4).sp, fontFeatureSettings = "tnum",
)

private fun condensed(size: Int, weight: FontWeight = FontWeight.ExtraBold) = TextStyle(
    fontFamily = Condensed, fontSize = size.sp, fontWeight = weight,
    lineHeight = (size * 1.1).sp, fontFeatureSettings = "tnum",
)

// Big condensed figures and titles; running text in the regular width.
private val type = Typography(
    displayLarge = condensed(76),
    displayMedium = condensed(56),
    headlineLarge = condensed(42),
    headlineMedium = condensed(36),
    headlineSmall = condensed(28),
    titleLarge = condensed(26),
    titleMedium = condensed(22, FontWeight.Bold),
    bodyLarge = text(17),
    bodyMedium = text(15),
    bodySmall = text(14),
    labelLarge = condensed(22, FontWeight.Bold),
    labelMedium = text(14, FontWeight.SemiBold),
    labelSmall = text(13, FontWeight.SemiBold),
)

private val square = RoundedCornerShape(0.dp)
private val shapes = Shapes(square, square, square, square, square)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val p = Line.palette
    val base = if (p == DarkPalette) darkColorScheme() else lightColorScheme()
    val colors = base.copy(
        primary = p.now, onPrimary = p.onNow,
        tertiary = p.ok, error = p.error,
        background = p.bg, onBackground = p.text,
        surface = p.bg, onSurface = p.text, onSurfaceVariant = p.muted,
        surfaceContainerLowest = p.bg, surfaceContainerLow = p.bg, surfaceContainer = p.raised,
        surfaceContainerHigh = p.raised, surfaceContainerHighest = p.raised,
        primaryContainer = p.text, onPrimaryContainer = p.bg,
        secondaryContainer = p.text, onSecondaryContainer = p.bg,
        inverseSurface = p.text, inverseOnSurface = p.bg,
        outline = p.rail, outlineVariant = p.divider,
    )
    MaterialTheme(colorScheme = colors, typography = type, shapes = shapes, content = content)
}
