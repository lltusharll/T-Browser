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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import java.util.Locale

enum class ThemeMode(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SYSTEM("System"),
    AMOLED_DARK("AMOLED");

    companion object {
        fun fromValue(raw: String?): ThemeMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SYSTEM
        }
    }
}

enum class ThemeSurfaceStyle(val label: String) {
    SOLID("Solid"),
    GLASS("Glass");

    companion object {
        fun fromValue(raw: String?): ThemeSurfaceStyle {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SOLID
        }
    }
}

enum class CuratedPalette(
    val label: String,
    val subtitle: String,
    val primaryHex: String,
    val secondaryHex: String
) {
    SAGA_SAGE(
        label = "Saga Sage",
        subtitle = "Botanical sage & warm mineral sand",
        primaryHex = SagaSagePrimaryHex,
        secondaryHex = SagaSageSecondaryHex
    ),
    EUCALYPTUS(
        label = "Eucalyptus",
        subtitle = "Cool coastal green & slate mist",
        primaryHex = "#3D6E6B",
        secondaryHex = "#6E8492"
    ),
    WALNUT_CLUB(
        label = "Walnut Club",
        subtitle = "Classic wood & tournament felt",
        primaryHex = "#6E4B33",
        secondaryHex = "#3E5C4A"
    ),
    INDIGO_FOG(
        label = "Indigo Fog",
        subtitle = "Quiet slate blue & silver fog",
        primaryHex = "#4A5F87",
        secondaryHex = "#7C8DA6"
    ),
    BOTANICAL(
        label = "Botanical",
        subtitle = "Deep moss & muted clay",
        primaryHex = "#49614B",
        secondaryHex = "#8F6A6C"
    );

    companion object {
        fun fromValue(raw: String?): CuratedPalette? {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
        }

        fun matchColors(primaryHex: String, secondaryHex: String): CuratedPalette? {
            val p = normalizeHex(primaryHex)
            val s = normalizeHex(secondaryHex)
            return entries.firstOrNull {
                it.primaryHex.equals(p, ignoreCase = true) && it.secondaryHex.equals(s, ignoreCase = true)
            }
        }
    }
}

/**
 * Legacy enum retained for backward compatibility with older stored settings.
 */
enum class AccentPalette(
    val label: String,
    val subtitle: String,
    val swatchDark: Color,
    val swatchLight: Color
) {
    SAGE("Saga Sage", "Botanical sage & warm mineral sand", Color(0xFF7FA692), Color(0xFF4F7A65)),
    TEAL("Eucalyptus", "Cool coastal green & slate mist", Color(0xFF72ACA8), Color(0xFF3D6E6B)),
    OCEAN("Indigo Fog", "Quiet slate blue & silver fog", Color(0xFF8AA2C9), Color(0xFF4A5F87)),
    TERRACOTTA("Walnut Club", "Classic wood & tournament felt", Color(0xFFB5896B), Color(0xFF6E4B33)),
    SLATE("Botanical", "Deep moss & muted clay", Color(0xFF88A38A), Color(0xFF49614B));

    fun toCurated(): CuratedPalette = when (this) {
        SAGE -> CuratedPalette.SAGA_SAGE
        TEAL -> CuratedPalette.EUCALYPTUS
        OCEAN -> CuratedPalette.INDIGO_FOG
        TERRACOTTA -> CuratedPalette.WALNUT_CLUB
        SLATE -> CuratedPalette.BOTANICAL
    }

    companion object {
        fun fromValue(raw: String?): AccentPalette {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SAGE
        }
    }
}

data class ThemeConfig(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val surfaceStyle: ThemeSurfaceStyle = ThemeSurfaceStyle.SOLID,
    val primaryHex: String = SagaSagePrimaryHex,
    val secondaryHex: String = SagaSageSecondaryHex,
    val tintBackground: Boolean = true,
    val amoledBlack: Boolean = false
) {
    val matchedPalette: CuratedPalette?
        get() = CuratedPalette.matchColors(primaryHex, secondaryHex)

    val paletteLabel: String
        get() = matchedPalette?.label ?: "Custom"

    val paletteSubtitle: String
        get() = matchedPalette?.subtitle ?: "${normalizeHex(primaryHex)} & ${normalizeHex(secondaryHex)}"
}

val LocalThemeConfig = compositionLocalOf { ThemeConfig() }
val LocalThemeSurfaceStyle = compositionLocalOf { ThemeSurfaceStyle.SOLID }

fun normalizeHex(raw: String, fallback: String = SagaSagePrimaryHex): String {
    val cleaned = raw.trim().removePrefix("#").uppercase(Locale.US)
    return if (cleaned.length == 6 && cleaned.all { it in '0'..'9' || it in 'A'..'F' }) {
        "#$cleaned"
    } else {
        fallback.uppercase(Locale.US)
    }
}

fun parseHexColor(hex: String, fallback: Color = Color(0xFF4F7A65)): Color {
    val normalized = normalizeHex(hex, "")
    if (normalized.length != 7) return fallback
    return try {
        val value = normalized.removePrefix("#").toLong(16)
        Color((0xFF000000L or value).toInt())
    } catch (_: Exception) {
        fallback
    }
}

fun bestInkFor(background: Color): Color {
    return if (background.luminance() > 0.48f) Color(0xFF141A15) else PureWhite
}

private fun buildDarkScheme(config: ThemeConfig): ColorScheme {
    val rawPrimary = parseHexColor(config.primaryHex, Color(0xFF4F7A65))
    val rawSecondary = parseHexColor(config.secondaryHex, Color(0xFF9A8460))
    val useAmoled = config.amoledBlack || config.themeMode == ThemeMode.AMOLED_DARK

    // Soften saturated primaries slightly for comfortable dark-mode contrast
    val primary = lerp(rawPrimary, PureWhite, 0.24f)
    val secondary = lerp(rawSecondary, PureWhite, 0.22f)
    val onPrimary = bestInkFor(primary)
    val onSecondary = bestInkFor(secondary)

    val baseBg = if (useAmoled) AmoledBlack else CharcoalBg
    val tintBlend = if (config.tintBackground && !useAmoled) lerp(rawPrimary, rawSecondary, 0.28f) else rawPrimary
    val bg = if (config.tintBackground && !useAmoled) lerp(baseBg, tintBlend, 0.09f) else baseBg
    val surfaceLow = if (useAmoled) {
        if (config.tintBackground) lerp(Color(0xFF090B09), rawPrimary, 0.06f) else Color(0xFF090B09)
    } else {
        if (config.tintBackground) lerp(DarkSurfaceBase, tintBlend, 0.12f) else DarkSurfaceBase
    }
    val surface = if (config.tintBackground) lerp(surfaceLow, tintBlend, 0.06f) else surfaceLow
    val surfaceHigh = if (config.tintBackground) lerp(DarkSurfaceHigh, tintBlend, 0.16f) else DarkSurfaceHigh
    val surfaceHighest = if (config.tintBackground) lerp(DarkSurfaceHighest, tintBlend, 0.18f) else DarkSurfaceHighest
    val border = if (config.tintBackground) lerp(SlateBorder, rawPrimary, 0.22f) else SlateBorder

    val primaryContainer = lerp(surfaceHigh, rawPrimary, 0.34f)
    val secondaryContainer = lerp(surfaceHigh, rawSecondary, 0.24f)

    return darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = lerp(PureWhite, primary, 0.18f),
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = IceWhite,
        tertiary = AmberWarn,
        onTertiary = AmoledBlack,
        tertiaryContainer = Color(0xFF2F2617),
        onTertiaryContainer = Color(0xFFF3DEC0),
        background = bg,
        onBackground = IceWhite,
        surface = surface,
        onSurface = IceWhite,
        surfaceVariant = surfaceHigh,
        onSurfaceVariant = MutedSlate,
        surfaceContainerLowest = bg,
        surfaceContainerLow = surfaceLow,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceHigh,
        surfaceContainerHighest = surfaceHighest,
        outline = border,
        outlineVariant = border,
        error = SoftCoralError,
        onError = AmoledBlack
    )
}

private fun buildLightScheme(config: ThemeConfig): ColorScheme {
    val primary = parseHexColor(config.primaryHex, Color(0xFF4F7A65))
    val secondary = parseHexColor(config.secondaryHex, Color(0xFF9A8460))
    val onPrimary = bestInkFor(primary)
    val onSecondary = bestInkFor(secondary)

    val tintMix = lerp(primary, secondary, 0.22f)
    val bg = if (config.tintBackground) lerp(Color(0xFFF4F5F2), tintMix, 0.10f) else Color(0xFFF6F6F4)
    val surfaceLow = if (config.tintBackground) lerp(PureWhite, primary, 0.035f) else PureWhite
    val surface = if (config.tintBackground) lerp(PureWhite, tintMix, 0.045f) else Color(0xFFFAFAFA)
    val surfaceHigh = if (config.tintBackground) lerp(Color(0xFFE7EAE4), tintMix, 0.13f) else Color(0xFFEBECE8)
    val surfaceHighest = if (config.tintBackground) lerp(Color(0xFFDBE0D7), tintMix, 0.15f) else Color(0xFFDFE1DC)
    val border = if (config.tintBackground) lerp(Color(0xFFCFD6CB), primary, 0.16f) else Color(0xFFD5D7D2)

    val primaryContainer = lerp(PureWhite, primary, 0.16f)
    val onPrimaryContainer = lerp(DeepSlateText, primary, 0.35f)
    val secondaryContainer = lerp(PureWhite, secondary, 0.18f)
    val onSecondaryContainer = lerp(DeepSlateText, secondary, 0.35f)

    return lightColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = secondary,
        onTertiary = onSecondary,
        tertiaryContainer = secondaryContainer,
        onTertiaryContainer = onSecondaryContainer,
        background = bg,
        onBackground = DeepSlateText,
        surface = surface,
        onSurface = DeepSlateText,
        surfaceVariant = surfaceHigh,
        onSurfaceVariant = SlateSecondaryText,
        surfaceContainerLowest = PureWhite,
        surfaceContainerLow = surfaceLow,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceHigh,
        surfaceContainerHighest = surfaceHighest,
        outline = border,
        outlineVariant = border,
        error = CrimsonError,
        onError = PureWhite
    )
}

private val WebLiteShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun MyApplicationTheme(
    themeConfig: ThemeConfig = ThemeConfig(),
    content: @Composable () -> Unit
) {
    val useDark = when (themeConfig.themeMode) {
        ThemeMode.AMOLED_DARK, ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (useDark) buildDarkScheme(themeConfig) else buildLightScheme(themeConfig)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !useDark
            controller.isAppearanceLightNavigationBars = !useDark
        }
    }

    CompositionLocalProvider(
        LocalThemeConfig provides themeConfig,
        LocalThemeSurfaceStyle provides themeConfig.surfaceStyle
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = WebLiteShapes,
            content = content
        )
    }
}

@Composable
fun MyApplicationTheme(
    themeMode: ThemeMode,
    accentPalette: AccentPalette,
    content: @Composable () -> Unit
) {
    val curated = accentPalette.toCurated()
    MyApplicationTheme(
        themeConfig = ThemeConfig(
            themeMode = themeMode,
            primaryHex = curated.primaryHex,
            secondaryHex = curated.secondaryHex,
            amoledBlack = themeMode == ThemeMode.AMOLED_DARK
        ),
        content = content
    )
}
