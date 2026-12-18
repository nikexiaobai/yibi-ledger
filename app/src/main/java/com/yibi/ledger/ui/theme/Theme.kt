package com.yibi.ledger.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.yibi.ledger.domain.MineralPalette
import com.yibi.ledger.domain.ThemeMode

data class LedgerColors(
    val isDark: Boolean,
    val paper: Color,
    val card: Color,
    val raised: Color,
    val sunken: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkTertiary: Color,
    val rule: Color,
    val ruleStrong: Color,
    val cinnabar: Color,
    val cinnabarDeep: Color,
    val cinnabarPressed: Color,
    val cinnabarSoft: Color,
    val onPrimary: Color,
    val pine: Color,
    val pineSoft: Color,
    val ochre: Color,
    val ochreSoft: Color,
    val error: Color,
    val errorSoft: Color,
    val scrim: Color,
    val inverseSurface: Color,
    val inverseOnSurface: Color,
    val inversePrimary: Color,
) {
    fun mineral(lightArgb: Long): Color =
        Color(if (isDark) MineralPalette.darkVariant(lightArgb) else lightArgb)

    fun sealSoft(color: Color): Color = color.copy(alpha = if (isDark) 0.22f else 0.14f)
    fun sealBorder(color: Color): Color = color.copy(alpha = if (isDark) 0.62f else 0.55f)
}

val LightLedgerColors = LedgerColors(
    isDark = false,
    paper = Color(0xFFF7F2E8),
    card = Color(0xFFFFFCF5),
    raised = Color(0xFFFFFEFB),
    sunken = Color(0xFFEFE7D8),
    ink = Color(0xFF1F1B16),
    inkSecondary = Color(0xFF5E5548),
    inkTertiary = Color(0xFF756A5B),
    rule = Color(0xFFE3D9C7),
    ruleStrong = Color(0xFFC9BCA6),
    cinnabar = Color(0xFFC2452D),
    cinnabarDeep = Color(0xFFB93F28),
    cinnabarPressed = Color(0xFFA83822),
    cinnabarSoft = Color(0xFFF7E3DA),
    onPrimary = Color(0xFFFFFCF5),
    pine = Color(0xFF2F6B57),
    pineSoft = Color(0xFFE0EEE6),
    ochre = Color(0xFF8A6324),
    ochreSoft = Color(0xFFF3E7CF),
    error = Color(0xFFB33A2B),
    errorSoft = Color(0xFFF9DFD8),
    scrim = Color(0x661F1B16),
    inverseSurface = Color(0xFF1F1B16),
    inverseOnSurface = Color(0xFFF7F2E8),
    inversePrimary = Color(0xFFF3B9AC),
)

val DarkLedgerColors = LedgerColors(
    isDark = true,
    paper = Color(0xFF14120F),
    card = Color(0xFF1D1A15),
    raised = Color(0xFF26221B),
    sunken = Color(0xFF0F0D0A),
    ink = Color(0xFFF3ECDF),
    inkSecondary = Color(0xFFC3B8A5),
    inkTertiary = Color(0xFF938775),
    rule = Color(0xFF332D24),
    ruleStrong = Color(0xFF4A4236),
    cinnabar = Color(0xFFE4715A),
    cinnabarDeep = Color(0xFFE88570),
    cinnabarPressed = Color(0xFFF08A74),
    cinnabarSoft = Color(0xFF3B211A),
    onPrimary = Color(0xFF1C0D09),
    pine = Color(0xFF79B79B),
    pineSoft = Color(0xFF1B3027),
    ochre = Color(0xFFD5AA64),
    ochreSoft = Color(0xFF352A1A),
    error = Color(0xFFF08C7B),
    errorSoft = Color(0xFF4A1F18),
    scrim = Color(0x99000000),
    inverseSurface = Color(0xFFF3ECDF),
    inverseOnSurface = Color(0xFF14120F),
    inversePrimary = Color(0xFFA83822),
)

val LocalLedgerColors = staticCompositionLocalOf { LightLedgerColors }
val LocalBaseFontScale = compositionLocalOf { 1f }

object LedgerTheme {
    val colors: LedgerColors
        @Composable get() = LocalLedgerColors.current
}

@Composable
fun isLargeText(): Boolean = LocalDensity.current.fontScale >= 1.28f

/** Shared typography scale. Numbers use serif + tabular figures; Chinese UI stays on system sans. */
object LedgerType {
    val DisplayXL = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 40.sp,
        lineHeight = 46.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
    )
    val DisplayL = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum",
    )
    val NumeralM = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum",
    )
    val NumeralS = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum",
    )
    val H1 = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
    )
    val H2 = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.2.sp,
    )
    val H3 = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp,
    )
    val Body = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 22.sp,
    )
    val Label = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp,
    )
    val Meta = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
    )
    val Eyebrow = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.9.sp,
    )
    val Kicker = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 1.8.sp,
    )
    val Button = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.2.sp,
    )
    val KickerSerif = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum",
    )
}

private fun ledgerScheme(c: LedgerColors, dark: Boolean): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = c.cinnabar,
        onPrimary = c.onPrimary,
        primaryContainer = c.cinnabarSoft,
        onPrimaryContainer = c.cinnabarDeep,
        secondary = c.pine,
        onSecondary = c.onPrimary,
        secondaryContainer = c.pineSoft,
        onSecondaryContainer = c.pine,
        tertiary = c.ochre,
        onTertiary = c.onPrimary,
        tertiaryContainer = c.ochreSoft,
        onTertiaryContainer = c.ochre,
        background = c.paper,
        onBackground = c.ink,
        surface = c.card,
        onSurface = c.ink,
        surfaceVariant = c.sunken,
        onSurfaceVariant = c.inkSecondary,
        outline = c.ruleStrong,
        outlineVariant = c.rule,
        error = c.error,
        onError = c.onPrimary,
        errorContainer = c.errorSoft,
        onErrorContainer = c.error,
        surfaceTint = Color.Transparent,
        inverseSurface = c.inverseSurface,
        inverseOnSurface = c.inverseOnSurface,
        inversePrimary = c.inversePrimary,
        scrim = c.scrim,
        surfaceBright = c.card,
        surfaceDim = c.sunken,
        surfaceContainer = c.card,
        surfaceContainerHigh = c.card,
        surfaceContainerHighest = c.card,
        surfaceContainerLow = c.card,
        surfaceContainerLowest = c.paper,
    )
}

@Composable
fun LedgerTheme(
    themeMode: ThemeMode,
    fontScale: Float,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = if (dark) DarkLedgerColors else LightLedgerColors
    val baseDensity = LocalDensity.current
    val scaledDensity = Density(baseDensity.density, baseDensity.fontScale * fontScale)
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity
            val window = activity?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    CompositionLocalProvider(
        LocalLedgerColors provides colors,
        LocalBaseFontScale provides baseDensity.fontScale,
        LocalDensity provides scaledDensity,
    ) {
        MaterialTheme(
            colorScheme = ledgerScheme(colors, dark),
            typography = Typography(),
            content = content,
        )
    }
}

fun TextStyle.withColor(color: Color): TextStyle = copy(color = color)
fun TextStyle.withSize(size: TextUnit): TextStyle = copy(fontSize = size)