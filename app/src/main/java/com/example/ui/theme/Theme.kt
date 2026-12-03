package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.AppThemeMode
import com.example.data.model.AppThemePalette
import com.example.data.model.BaristamaAppConfig

val LocalBaristamaConfig = compositionLocalOf { BaristamaAppConfig() }

private fun lightColorsFor(palette: AppThemePalette) = when (palette) {
    AppThemePalette.MERAH -> lightColorScheme(
        primary = ScoutRed,
        onPrimary = Color.White,
        primaryContainer = ScoutRedContainer,
        onPrimaryContainer = ScoutOnRedContainer,
        secondary = ScoutGold,
        onSecondary = Color.White,
        secondaryContainer = ScoutGoldContainer,
        onSecondaryContainer = ScoutOnGoldContainer,
        tertiary = ScoutInk,
        onTertiary = Color.White,
        tertiaryContainer = ScoutCreamContainer,
        onTertiaryContainer = ScoutInk,
        background = ScoutCream,
        onBackground = ScoutInk,
        surface = ScoutCreamSurface,
        onSurface = ScoutInk,
        surfaceVariant = ScoutCreamContainer,
        onSurfaceVariant = ScoutMuted,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = ScoutCreamSurface,
        surfaceContainer = ScoutCreamContainer,
        surfaceContainerHigh = ScoutCreamContainerHigh,
        outline = ScoutOutline,
        outlineVariant = ScoutOutlineVariant,
        error = StatusAlpa,
        onError = Color.White,
        errorContainer = StatusAlpaContainer,
        onErrorContainer = ScoutOnRedContainer
    )

    AppThemePalette.COKLAT -> lightColorScheme(
        primary = Color(0xFF7C2D12),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFFEDD5),
        onPrimaryContainer = Color(0xFF431407),
        secondary = ScoutGold,
        onSecondary = Color.White,
        secondaryContainer = ScoutGoldContainer,
        onSecondaryContainer = ScoutOnGoldContainer,
        tertiary = ScoutInk,
        onTertiary = Color.White,
        tertiaryContainer = ScoutCreamContainer,
        onTertiaryContainer = ScoutInk,
        background = ScoutCream,
        onBackground = ScoutInk,
        surface = ScoutCreamSurface,
        onSurface = ScoutInk,
        surfaceVariant = ScoutCreamContainer,
        onSurfaceVariant = ScoutMuted,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = ScoutCreamSurface,
        surfaceContainer = ScoutCreamContainer,
        surfaceContainerHigh = ScoutCreamContainerHigh,
        outline = ScoutOutline,
        outlineVariant = ScoutOutlineVariant,
        error = StatusAlpa,
        onError = Color.White,
        errorContainer = StatusAlpaContainer,
        onErrorContainer = ScoutOnRedContainer
    )

    AppThemePalette.BIRU -> lightColorScheme(
        primary = Color(0xFF1D4ED8),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFDBEAFE),
        onPrimaryContainer = Color(0xFF1E3A8A),
        secondary = ScoutGold,
        onSecondary = Color.White,
        secondaryContainer = ScoutGoldContainer,
        onSecondaryContainer = ScoutOnGoldContainer,
        tertiary = ScoutInk,
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFEFF6FF),
        onTertiaryContainer = ScoutInk,
        background = Color(0xFFF8FAFC),
        onBackground = ScoutInk,
        surface = Color(0xFFFFFFFF),
        onSurface = ScoutInk,
        surfaceVariant = Color(0xFFE2E8F0),
        onSurfaceVariant = Color(0xFF475569),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF8FAFC),
        surfaceContainer = Color(0xFFF1F5F9),
        surfaceContainerHigh = Color(0xFFE2E8F0),
        outline = Color(0xFFCBD5E1),
        outlineVariant = Color(0xFFE2E8F0),
        error = StatusAlpa,
        onError = Color.White,
        errorContainer = StatusAlpaContainer,
        onErrorContainer = ScoutOnRedContainer
    )

    AppThemePalette.HIJAU -> lightColorScheme(
        primary = Color(0xFF15803D),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFDCFCE7),
        onPrimaryContainer = Color(0xFF14532D),
        secondary = ScoutGold,
        onSecondary = Color.White,
        secondaryContainer = ScoutGoldContainer,
        onSecondaryContainer = ScoutOnGoldContainer,
        tertiary = ScoutInk,
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFF0FDF4),
        onTertiaryContainer = ScoutInk,
        background = Color(0xFFF7FBF8),
        onBackground = ScoutInk,
        surface = Color(0xFFFFFFFF),
        onSurface = ScoutInk,
        surfaceVariant = Color(0xFFE4EFE7),
        onSurfaceVariant = Color(0xFF475569),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF7FBF8),
        surfaceContainer = Color(0xFFECF5EE),
        surfaceContainerHigh = Color(0xFFDDECE1),
        outline = Color(0xFFBDD4C3),
        outlineVariant = Color(0xFFD9E8DD),
        error = StatusAlpa,
        onError = Color.White,
        errorContainer = StatusAlpaContainer,
        onErrorContainer = ScoutOnRedContainer
    )

    AppThemePalette.UNGU -> lightColorScheme(
        primary = Color(0xFF6D28D9),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFEDE9FE),
        onPrimaryContainer = Color(0xFF3B0764),
        secondary = ScoutGold,
        onSecondary = Color.White,
        secondaryContainer = ScoutGoldContainer,
        onSecondaryContainer = ScoutOnGoldContainer,
        tertiary = ScoutInk,
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFF5F3FF),
        onTertiaryContainer = ScoutInk,
        background = Color(0xFFFAF8FF),
        onBackground = ScoutInk,
        surface = Color(0xFFFFFFFF),
        onSurface = ScoutInk,
        surfaceVariant = Color(0xFFEBE5F5),
        onSurfaceVariant = Color(0xFF524B63),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFFAF8FF),
        surfaceContainer = Color(0xFFF2EEFC),
        surfaceContainerHigh = Color(0xFFE7E0F6),
        outline = Color(0xFFD1C7E6),
        outlineVariant = Color(0xFFE4DDF2),
        error = StatusAlpa,
        onError = Color.White,
        errorContainer = StatusAlpaContainer,
        onErrorContainer = ScoutOnRedContainer
    )
}

private fun darkColorsFor(palette: AppThemePalette) = when (palette) {
    AppThemePalette.MERAH -> darkColorScheme(
        primary = ScoutDarkRed,
        onPrimary = ScoutOnRedContainer,
        primaryContainer = ScoutDarkRedContainer,
        onPrimaryContainer = Color(0xFFFFDAD6),
        secondary = ScoutDarkGold,
        onSecondary = ScoutOnGoldContainer,
        secondaryContainer = ScoutDarkGoldContainer,
        onSecondaryContainer = ScoutGoldContainer,
        tertiary = ScoutCreamContainer,
        onTertiary = ScoutInk,
        background = ScoutDarkBackground,
        onBackground = ScoutDarkCreamText,
        surface = ScoutDarkSurface,
        onSurface = ScoutDarkCreamText,
        surfaceVariant = ScoutDarkSurfaceHigh,
        onSurfaceVariant = Color(0xFFD6CCC2),
        surfaceContainerLowest = Color(0xFF100E0D),
        surfaceContainerLow = ScoutDarkSurface,
        surfaceContainer = ScoutDarkSurfaceHigh,
        surfaceContainerHigh = Color(0xFF38302C),
        outline = Color(0xFF5C524B),
        outlineVariant = Color(0xFF3D3530),
        error = Color(0xFFFCA5A5),
        onError = Color(0xFF450A0A)
    )

    AppThemePalette.COKLAT -> darkColorScheme(
        primary = Color(0xFFFDBA74),
        onPrimary = Color(0xFF431407),
        primaryContainer = Color(0xFF7C2D12),
        onPrimaryContainer = Color(0xFFFFEDD5),
        secondary = ScoutDarkGold,
        onSecondary = ScoutOnGoldContainer,
        secondaryContainer = ScoutDarkGoldContainer,
        onSecondaryContainer = ScoutGoldContainer,
        background = ScoutDarkBackground,
        onBackground = ScoutDarkCreamText,
        surface = ScoutDarkSurface,
        onSurface = ScoutDarkCreamText,
        surfaceVariant = ScoutDarkSurfaceHigh,
        onSurfaceVariant = Color(0xFFD6CCC2),
        surfaceContainerLowest = Color(0xFF100E0D),
        surfaceContainerLow = ScoutDarkSurface,
        surfaceContainer = ScoutDarkSurfaceHigh,
        surfaceContainerHigh = Color(0xFF38302C),
        outline = Color(0xFF5C524B),
        outlineVariant = Color(0xFF3D3530),
        error = Color(0xFFFCA5A5),
        onError = Color(0xFF450A0A)
    )

    AppThemePalette.BIRU -> darkColorScheme(
        primary = Color(0xFF93C5FD),
        onPrimary = Color(0xFF1E3A8A),
        primaryContainer = Color(0xFF1E40AF),
        onPrimaryContainer = Color(0xFFDBEAFE),
        secondary = ScoutDarkGold,
        onSecondary = ScoutOnGoldContainer,
        secondaryContainer = ScoutDarkGoldContainer,
        onSecondaryContainer = ScoutGoldContainer,
        background = Color(0xFF0F172A),
        onBackground = Color(0xFFF1F5F9),
        surface = Color(0xFF1E293B),
        onSurface = Color(0xFFF1F5F9),
        surfaceVariant = Color(0xFF334155),
        onSurfaceVariant = Color(0xFFCBD5E1),
        surfaceContainerLowest = Color(0xFF0B1120),
        surfaceContainerLow = Color(0xFF1E293B),
        surfaceContainer = Color(0xFF273549),
        surfaceContainerHigh = Color(0xFF334155),
        outline = Color(0xFF475569),
        outlineVariant = Color(0xFF334155),
        error = Color(0xFFFCA5A5),
        onError = Color(0xFF450A0A)
    )

    AppThemePalette.HIJAU -> darkColorScheme(
        primary = Color(0xFF86EFAC),
        onPrimary = Color(0xFF14532D),
        primaryContainer = Color(0xFF166534),
        onPrimaryContainer = Color(0xFFDCFCE7),
        secondary = ScoutDarkGold,
        onSecondary = ScoutOnGoldContainer,
        secondaryContainer = ScoutDarkGoldContainer,
        onSecondaryContainer = ScoutGoldContainer,
        background = Color(0xFF0E1712),
        onBackground = Color(0xFFECFDF5),
        surface = Color(0xFF17241D),
        onSurface = Color(0xFFECFDF5),
        surfaceVariant = Color(0xFF23362C),
        onSurfaceVariant = Color(0xFFC4DDD0),
        surfaceContainerLowest = Color(0xFF0A110D),
        surfaceContainerLow = Color(0xFF17241D),
        surfaceContainer = Color(0xFF1E2F26),
        surfaceContainerHigh = Color(0xFF2A4034),
        outline = Color(0xFF446352),
        outlineVariant = Color(0xFF2E4739),
        error = Color(0xFFFCA5A5),
        onError = Color(0xFF450A0A)
    )

    AppThemePalette.UNGU -> darkColorScheme(
        primary = Color(0xFFC4B5FD),
        onPrimary = Color(0xFF3B0764),
        primaryContainer = Color(0xFF5B21B6),
        onPrimaryContainer = Color(0xFFEDE9FE),
        secondary = ScoutDarkGold,
        onSecondary = ScoutOnGoldContainer,
        secondaryContainer = ScoutDarkGoldContainer,
        onSecondaryContainer = ScoutGoldContainer,
        background = Color(0xFF14101D),
        onBackground = Color(0xFFF5F3FF),
        surface = Color(0xFF1E192B),
        onSurface = Color(0xFFF5F3FF),
        surfaceVariant = Color(0xFF2D2540),
        onSurfaceVariant = Color(0xFFD4CCE6),
        surfaceContainerLowest = Color(0xFF0E0B14),
        surfaceContainerLow = Color(0xFF1E192B),
        surfaceContainer = Color(0xFF282138),
        surfaceContainerHigh = Color(0xFF342B4A),
        outline = Color(0xFF4E416E),
        outlineVariant = Color(0xFF362D4D),
        error = Color(0xFFFCA5A5),
        onError = Color(0xFF450A0A)
    )
}

val BaristamaShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BaristamaTheme(
    appConfig: BaristamaAppConfig = BaristamaAppConfig(),
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (AppThemeMode.fromKey(appConfig.themeMode)) {
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
        AppThemeMode.SYSTEM -> systemDark
    }
    val palette = AppThemePalette.fromKey(appConfig.themeColorKey)
    val colorScheme = if (useDark) darkColorsFor(palette) else lightColorsFor(palette)

    CompositionLocalProvider(LocalBaristamaConfig provides appConfig) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BaristamaTypography,
            shapes = BaristamaShapes,
            content = content
        )
    }
}
