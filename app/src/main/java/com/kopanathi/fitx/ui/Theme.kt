package com.kopanathi.fitx.ui

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kopanathi.fitx.R

/** Lime starts things, cyan means the camera is measuring, ember is the streak and corrections. */
object Ink {
    val Night = Color(0xFF060A14)
    val Deep = Color(0xFF0C1424)
    val Raise = Color(0xFF152036)
    val Line = Color(0x24B9CCF0)
    val Glass = Color(0xCC0B1322)
    val Ice = Color(0xFFEDF3FF)
    val Fog = Color(0xFFA9B6CC)
    val Dim = Color(0xFF7C8AA3)
    val Lime = Color(0xFFB4F656)
    val Cyan = Color(0xFF35F2FF)
    val Ember = Color(0xFFFF8A4C)
    val Rose = Color(0xFFFF6B6B)
}

/** Both faces come from the Indian Type Foundry. Telugu and Hindi fall back to the phone's own fonts. */
val Rajdhani = FontFamily(Font(R.font.rajdhani_600, FontWeight.SemiBold), Font(R.font.rajdhani_700, FontWeight.Bold))
val Hind =
    FontFamily(
        Font(R.font.hind_guntur_400, FontWeight.Normal),
        Font(R.font.hind_guntur_500, FontWeight.Medium),
        Font(R.font.hind_guntur_600, FontWeight.SemiBold)
    )
private val tight = PlatformTextStyle(includeFontPadding = false)

private fun head(size: Int, line: Int, w: FontWeight = FontWeight.Bold) =
    TextStyle(fontFamily = Rajdhani, fontWeight = w, fontSize = size.sp, lineHeight = line.sp, platformStyle = tight)

private fun text(size: Int, line: Int, w: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Hind, fontWeight = w, fontSize = size.sp, lineHeight = line.sp, platformStyle = tight)

private val type =
    Typography(
        displayLarge = head(
            64,
            60
        ),
        displayMedium = head(
            44,
            44
        ),
        displaySmall = head(
            34,
            36
        ),
        headlineLarge = head(
            30,
            32
        ),
        headlineMedium = head(
            26,
            28
        ),
        headlineSmall = head(
            22,
            25
        ),
        titleLarge = head(
            20,
            24
        ),
        titleMedium = head(18, 22, FontWeight.SemiBold), titleSmall = head(16, 20, FontWeight.SemiBold),
        bodyLarge = text(
            16,
            24
        ),
        bodyMedium = text(
            15,
            22
        ),
        bodySmall = text(
            13,
            19
        ),
        labelLarge = head(
            18,
            20
        ),
        labelMedium = text(13, 16, FontWeight.Medium), labelSmall = text(12, 15, FontWeight.Medium)
    )

/** One cut corner is the FitX shape. */
val Cut = CutCornerShape(topEnd = 16.dp)
val CutSmall = CutCornerShape(topEnd = 10.dp)
val CutButton = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp)
val Soft = RoundedCornerShape(4.dp)

@Composable fun FitxTheme(content: @Composable () -> Unit) = MaterialTheme(
    darkColorScheme(primary = Ink.Lime, onPrimary = Ink.Night, secondary = Ink.Cyan, onSecondary = Ink.Night, tertiary = Ink.Ember, background = Ink.Night, onBackground = Ink.Ice, surface = Ink.Deep, onSurface = Ink.Ice, surfaceVariant = Ink.Raise, onSurfaceVariant = Ink.Fog, outline = Ink.Line, error = Ink.Rose, surfaceContainerHigh = Ink.Raise, surfaceContainer = Ink.Deep, surfaceContainerLow = Ink.Deep),
    typography = type,
    content = content
)
