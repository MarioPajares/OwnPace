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

/** Headings sit tighter than running text. */
private fun style(size: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = overpass, fontSize = size.sp, fontWeight = weight,
    lineHeight = (size * if (size >= 20) 1.25 else 1.45).sp, fontFeatureSettings = "tnum",
)

// Steps: screen title 28, big figure or card title 22, item title 17, text 16 to 13, smallest 12.
private val type = Typography(
    displayLarge = style(64, FontWeight.ExtraBold),
    displayMedium = style(48, FontWeight.ExtraBold),
    headlineLarge = style(28, FontWeight.ExtraBold),
    headlineMedium = style(26, FontWeight.ExtraBold),
    headlineSmall = style(22, FontWeight.ExtraBold),
    titleLarge = style(20, FontWeight.ExtraBold),
    titleMedium = style(17, FontWeight.ExtraBold),
    bodyLarge = style(16),
    bodyMedium = style(15),
    bodySmall = style(14),
    labelLarge = style(16, FontWeight.ExtraBold),
    labelMedium = style(13, FontWeight.SemiBold),
    labelSmall = style(12, FontWeight.SemiBold),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = colors, typography = type, content = content)
