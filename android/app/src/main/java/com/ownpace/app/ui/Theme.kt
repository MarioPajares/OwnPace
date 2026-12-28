@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.ownpace.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ownpace.app.R

/** Colour tokens of the app. */
object Line {
    val Bg = Color(0xFF000000)
    val Raised = Color(0xFF141A24)
    val Text = Color(0xFFF3F5F8)
    val Muted = Color(0xFF9FADC4)
    val Rail = Color(0xFF5B6B8A)
    val Divider = Color(0xFF33415C)
    val Now = Color(0xFFFF8B3D)
    val OnNow = Color(0xFF1D0D02)
    val Ok = Color(0xFF3FB58A)
    val Error = Color(0xFFFF6B6B)
}

private val colors = darkColorScheme(
    primary = Line.Now, onPrimary = Line.OnNow,
    tertiary = Line.Ok, error = Line.Error,
    background = Line.Bg, onBackground = Line.Text,
    surface = Line.Bg, onSurface = Line.Text, onSurfaceVariant = Line.Muted,
    surfaceContainerLowest = Line.Bg, surfaceContainer = Line.Raised,
    surfaceContainerHigh = Line.Raised, surfaceContainerHighest = Line.Raised,
    secondaryContainer = Line.Text, onSecondaryContainer = Line.Bg,
    outline = Line.Rail, outlineVariant = Line.Divider,
)

private val overpass = FontFamily(
    listOf(FontWeight.Normal, FontWeight.SemiBold, FontWeight.ExtraBold).map {
        Font(R.font.overpass, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    },
)

private fun style(size: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = overpass, fontSize = size.sp, fontWeight = weight,
    lineHeight = (size * 1.3).sp, fontFeatureSettings = "tnum",
)

private val type = Typography(
    displayLarge = style(64, FontWeight.ExtraBold),
    headlineLarge = style(30, FontWeight.ExtraBold),
    headlineSmall = style(24, FontWeight.ExtraBold),
    titleLarge = style(22, FontWeight.ExtraBold),
    titleMedium = style(17, FontWeight.ExtraBold),
    bodyLarge = style(15),
    bodyMedium = style(14),
    bodySmall = style(13),
    labelLarge = style(16, FontWeight.ExtraBold),
    labelMedium = style(12, FontWeight.SemiBold),
    labelSmall = style(11, FontWeight.SemiBold),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = colors, typography = type, content = content)
