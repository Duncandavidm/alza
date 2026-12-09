package app.monavi.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/**
 * Tema de MonAvi: colores de sistema de iOS (claro/oscuro según el sistema, como iPhone),
 * tipografía de iOS y radios continuos. Las pantallas leen `MonAviTheme.colors` y
 * `MonAviTheme.type`; MaterialTheme queda mapeado a lo mismo para los componentes de Material.
 */
@Composable
fun MonAviTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkMonAviColors else LightMonAviColors
    val type = MonAviTypography()
    CompositionLocalProvider(
        LocalMonAviColors provides colors,
        LocalMonAviTypography provides type,
    ) {
        MaterialTheme(
            colorScheme = materialColorScheme(colors),
            typography = materialTypography(type),
            shapes = materialShapes,
            content = content,
        )
    }
}

object MonAviTheme {
    val colors: MonAviColors
        @Composable @ReadOnlyComposable get() = LocalMonAviColors.current

    val type: MonAviTypography
        @Composable @ReadOnlyComposable get() = LocalMonAviTypography.current
}

private fun materialColorScheme(c: MonAviColors) = if (c.isDark) {
    darkColorScheme(
        primary = MonAviBrand.primary,
        onPrimary = Color.White,
        primaryContainer = MonAviBrand.primary.copy(alpha = 0.24f),
        onPrimaryContainer = MonAviBrand.accentOnDark,
        secondary = MonAviBrand.primaryDark,
        onSecondary = Color.White,
        background = c.systemGroupedBackground,
        onBackground = c.label,
        surface = c.secondarySystemGroupedBackground,
        onSurface = c.label,
        surfaceVariant = c.tertiarySystemGroupedBackground,
        onSurfaceVariant = c.secondaryLabel,
        surfaceContainer = c.secondarySystemGroupedBackground,
        surfaceContainerHigh = c.tertiarySystemGroupedBackground,
        surfaceContainerHighest = c.tertiarySystemGroupedBackground,
        surfaceContainerLow = c.secondarySystemGroupedBackground,
        surfaceContainerLowest = c.systemBackground,
        error = c.systemRed,
        outline = c.opaqueSeparator,
        outlineVariant = c.separator,
    )
} else {
    lightColorScheme(
        primary = MonAviBrand.primary,
        onPrimary = Color.White,
        primaryContainer = MonAviBrand.primary.copy(alpha = 0.12f),
        onPrimaryContainer = MonAviBrand.primaryDark,
        secondary = MonAviBrand.primaryDark,
        onSecondary = Color.White,
        background = c.systemGroupedBackground,
        onBackground = c.label,
        surface = c.secondarySystemGroupedBackground,
        onSurface = c.label,
        surfaceVariant = c.secondarySystemBackground,
        onSurfaceVariant = c.secondaryLabel,
        surfaceContainer = c.secondarySystemGroupedBackground,
        surfaceContainerHigh = c.systemBackground,
        surfaceContainerHighest = c.secondarySystemBackground,
        surfaceContainerLow = c.secondarySystemGroupedBackground,
        surfaceContainerLowest = c.systemBackground,
        error = c.systemRed,
        outline = c.opaqueSeparator,
        outlineVariant = c.separator,
    )
}

/**
 * Compatibilidad con las pantallas viejas de Android (antes de portar cada una desde iOS).
 * Lo nuevo debe usar [MonAviBrand] y [MonAviTheme.colors].
 */
object Brand {
    val primary = MonAviBrand.primary
    val primaryDark = MonAviBrand.primaryDark
    val darkSurface = MonAviBrand.darkSurface
    val onDark = MonAviBrand.onDarkSurface
    val alert = MonAviBrand.alert
    val accentOnDark = MonAviBrand.accentOnDark

    /** `Color(.systemGroupedBackground)`. */
    val background: Color @Composable @ReadOnlyComposable get() = MonAviTheme.colors.systemGroupedBackground

    /** `Color(.secondarySystemGroupedBackground)` (tarjetas). */
    val card: Color @Composable @ReadOnlyComposable get() = MonAviTheme.colors.secondarySystemGroupedBackground

    /** `.secondary`. */
    val secondaryText: Color @Composable @ReadOnlyComposable get() = MonAviTheme.colors.secondaryLabel

    /** `Color(.separator)`. */
    val border: Color @Composable @ReadOnlyComposable get() = MonAviTheme.colors.separator

    /** `MonAviBrand.primary.opacity(0.12)`. */
    val mint: Color get() = MonAviBrand.primary.copy(alpha = 0.12f)
}
