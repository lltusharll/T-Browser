package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemeMode(val label: String) {
    AMOLED_DARK("AMOLED"),
    DARK("Charcoal"),
    LIGHT("Light"),
    SYSTEM("System");

    companion object {
        fun fromValue(raw: String?): ThemeMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AMOLED_DARK
        }
    }
}

enum class AccentPalette(
    val label: String,
    val subtitle: String,
    val swatchDark: Color,
    val swatchLight: Color
) {
    SAGE("Sorta Sage", "Pixel 5 inspired muted sage", SageDark, SageLight),
    TEAL("Slate Teal", "Calm ocean teal accent", ElectricTeal, DeepTeal),
    OCEAN("Pixel Blue", "Clean Google-style sky blue", PixelBlueDark, PixelBlueLight),
    TERRACOTTA("Clay", "Warm muted terracotta", TerracottaDark, TerracottaLight),
    SLATE("Storm", "Minimal monochrome graphite", StormDark, StormLight);

    companion object {
        fun fromValue(raw: String?): AccentPalette {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SAGE
        }
    }
}

private fun buildDarkColorScheme(palette: AccentPalette, amoled: Boolean): ColorScheme {
    val bg = if (amoled) AmoledBlack else CharcoalBg
    val surfaceLow = if (amoled) ObsidianContainerLow else Color(0xFF171A17)
    val surfaceBase = if (amoled) ObsidianSurface else Color(0xFF1B1E1B)
    val surfaceHigh = if (amoled) ObsidianContainer else Color(0xFF212621)
    val surfaceHighest = if (amoled) ObsidianContainerHighest else Color(0xFF282E28)

    val (primary, onPrimary, container, onContainer) = when (palette) {
        AccentPalette.SAGE -> Quad(SageDark, SageDarkInk, SageDarkContainer, SageDarkOnContainer)
        AccentPalette.TEAL -> Quad(ElectricTeal, ElectricTealInk, ElectricTealContainer, ElectricTealOnContainer)
        AccentPalette.OCEAN -> Quad(PixelBlueDark, PixelBlueDarkInk, PixelBlueDarkContainer, PixelBlueDarkOnContainer)
        AccentPalette.TERRACOTTA -> Quad(TerracottaDark, TerracottaDarkInk, TerracottaDarkContainer, TerracottaDarkOnContainer)
        AccentPalette.SLATE -> Quad(StormDark, StormDarkInk, StormDarkContainer, StormDarkOnContainer)
    }

    return darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = container,
        onPrimaryContainer = onContainer,
        secondary = ShieldGreen,
        onSecondary = SageDarkInk,
        secondaryContainer = surfaceHigh,
        onSecondaryContainer = IceWhite,
        tertiary = AmberWarn,
        onTertiary = AmoledBlack,
        background = bg,
        onBackground = IceWhite,
        surface = bg,
        onSurface = IceWhite,
        surfaceVariant = surfaceHigh,
        onSurfaceVariant = MutedSlate,
        surfaceContainerLowest = bg,
        surfaceContainerLow = surfaceLow,
        surfaceContainer = surfaceBase,
        surfaceContainerHigh = surfaceHigh,
        surfaceContainerHighest = surfaceHighest,
        outline = SlateBorder,
        outlineVariant = SlateBorder,
        error = SoftCoralError,
        onError = AmoledBlack
    )
}

private fun buildLightColorScheme(palette: AccentPalette): ColorScheme {
    val (primary, container, onContainer) = when (palette) {
        AccentPalette.SAGE -> Triple(SageLight, SageLightContainer, SageLightOnContainer)
        AccentPalette.TEAL -> Triple(DeepTeal, DeepTealContainer, DeepTealOnContainer)
        AccentPalette.OCEAN -> Triple(PixelBlueLight, PixelBlueLightContainer, PixelBlueLightOnContainer)
        AccentPalette.TERRACOTTA -> Triple(TerracottaLight, TerracottaLightContainer, TerracottaLightOnContainer)
        AccentPalette.SLATE -> Triple(StormLight, StormLightContainer, StormLightOnContainer)
    }

    return lightColorScheme(
        primary = primary,
        onPrimary = PureWhite,
        primaryContainer = container,
        onPrimaryContainer = onContainer,
        secondary = ShieldGreenLight,
        onSecondary = PureWhite,
        secondaryContainer = LightContainer,
        onSecondaryContainer = DeepSlateText,
        tertiary = TerracottaLight,
        onTertiary = PureWhite,
        background = StoneBg,
        onBackground = DeepSlateText,
        surface = StoneBg,
        onSurface = DeepSlateText,
        surfaceVariant = LightContainer,
        onSurfaceVariant = SlateSecondaryText,
        surfaceContainerLowest = PureWhite,
        surfaceContainerLow = PureWhite,
        surfaceContainer = PureWhite,
        surfaceContainerHigh = LightContainer,
        surfaceContainerHighest = LightContainerHigh,
        outline = LightBorder,
        outlineVariant = LightBorder,
        error = CrimsonError,
        onError = PureWhite
    )
}

private data class Quad(val a: Color, val b: Color, val c: Color, val d: Color)

private val WebLiteShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MyApplicationTheme(
    themeMode: ThemeMode = ThemeMode.AMOLED_DARK,
    accentPalette: AccentPalette = AccentPalette.SAGE,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.AMOLED_DARK, ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val useAmoled = themeMode == ThemeMode.AMOLED_DARK
    val colorScheme = if (useDark) buildDarkColorScheme(accentPalette, useAmoled) else buildLightColorScheme(accentPalette)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !useDark
            controller.isAppearanceLightNavigationBars = !useDark
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = WebLiteShapes,
        content = content
    )
}
