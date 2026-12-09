package app.monavi.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * La paleta oficial de la marca (MonAvi/Core/Brand.swift). Mismos hex que iOS:
 * cambiar el color de marca es editar este archivo, no buscar en 15.
 */
object MonAviBrand {
    /** El verde/teal de marca (#00A585). También es el AccentColor de iOS (tint de toda la app). */
    val primary = Color(0xFF00A585)

    /** Variante más oscura, extremo oscuro de degradados (headers, superficies elevadas). */
    val primaryDark = Color(0xFF027A64)

    /** Superficie oscura de marca: charcoal con tinte teal (también LaunchBackground). */
    val darkSurface = Color(0xFF0E1614)

    /** Texto claro sobre darkSurface / sobre el degradado de marca. */
    val onDarkSurface = Color(0xFFF2F5F4)

    /** Alerta/negativo: rojo ladrillo apagado. */
    val alert = Color(0xFFB5453A)

    /** Teal claro para resaltar sobre el degradado oscuro. */
    val accentOnDark = Color(0xFF5FE3C4)

    /** Coral suave para variaciones en contra sobre fondo oscuro. */
    val alertOnDark = Color(0xFFFF9A8B)

    /** Bordes/separadores neutros con tinte de marca. */
    val border = Color(0xFFE4E9E7)

    /**
     * El degradado del header del login y de las superficies "oscuras" de marca:
     * de primaryDark (arriba-izquierda) a darkSurface (abajo-derecha), como el
     * `LinearGradient(.topLeading -> .bottomTrailing)` de iOS.
     */
    val headerGradient: Brush = Brush.linearGradient(listOf(primaryDark, darkSurface))
}

/**
 * Paleta pastel para las barras de presupuesto (BudgetColorPalette.swift).
 * Un presupuesto sin color guardado cae a uno de estos por su posición.
 */
object BudgetColorPalette {
    val swatches: List<Color> = listOf(
        Color(0xFF00A585), // teal de marca
        Color(0xFFF4A07A), // durazno
        Color(0xFFF2B8C6), // rosa
        Color(0xFFF6DDA0), // crema
        Color(0xFF9AD1C5), // menta
        Color(0xFFB8C9F2), // azul suave
        Color(0xFFD6C2EC), // lavanda
        Color(0xFFC9C9C9), // gris neutro
    )

    /** Color real de un presupuesto: el que eligió a mano (hex) o uno determinista por posición. */
    fun color(storedHex: String?, index: Int): Color =
        storedHex?.let { colorFromHex(it) } ?: swatches[Math.floorMod(index, swatches.size)]
}

/** `Color(hex:)` de iOS: "#RRGGBB" o "RRGGBB"; null si no es válido. */
fun colorFromHex(hex: String): Color? {
    val sanitized = hex.trim().replace("#", "")
    if (sanitized.length != 6) return null
    val value = sanitized.toLongOrNull(16) ?: return null
    return Color(0xFF000000 or value)
}

/** `Color.hexString` de iOS: "#RRGGBB" en mayúsculas (sin alfa). */
fun Color.hexString(): String = String.format("#%06X", toArgb() and 0xFFFFFF)

/**
 * Los colores de sistema de iOS que usan las pantallas (`Color(.systemBackground)`,
 * `.secondary`, `.tertiarySystemFill`, `.green`...), con sus valores exactos de
 * UIKit en modo claro y oscuro. iOS NO fuerza modo claro, así que Android sigue
 * el modo del sistema igual que el iPhone.
 */
@Immutable
data class MonAviColors(
    val isDark: Boolean,
    // Fondos
    val systemBackground: Color,
    val secondarySystemBackground: Color,
    val tertiarySystemBackground: Color,
    val systemGroupedBackground: Color,
    val secondarySystemGroupedBackground: Color,
    val tertiarySystemGroupedBackground: Color,
    // Texto (`.primary`, `.secondary`...)
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val quaternaryLabel: Color,
    // Separadores y rellenos
    val separator: Color,
    val opaqueSeparator: Color,
    val systemFill: Color,
    val secondarySystemFill: Color,
    val tertiarySystemFill: Color,
    val quaternarySystemFill: Color,
    // Colores con nombre (`.green`, `.orange`, `.red`, `.blue`, `.gray`...)
    val systemGreen: Color,
    val systemOrange: Color,
    val systemRed: Color,
    val systemBlue: Color,
    val systemYellow: Color,
    val systemPink: Color,
    val systemPurple: Color,
    val systemMint: Color,
    val systemTeal: Color,
    val systemIndigo: Color,
    val systemGray: Color,
    // Barras (material translúcido `.bar` / tab bar)
    val barBackground: Color,
    val barHairline: Color,
    val tabUnselectedClassic: Color,
    val glassFill: Color,
    val glassStroke: Color,
    val glassSelection: Color,
    // Materiales (`.regularMaterial`, `.ultraThinMaterial`): Android no difumina lo de atrás
    // en Compose sin librerías extra, así que se usa el tono resultante del material.
    val regularMaterial: Color,
    val ultraThinMaterial: Color,
) {
    /** El tint de la app (AccentColor = MonAviBrand.primary en ambos modos). */
    val accent: Color get() = MonAviBrand.primary
}

val LightMonAviColors = MonAviColors(
    isDark = false,
    systemBackground = Color(0xFFFFFFFF),
    secondarySystemBackground = Color(0xFFF2F2F7),
    tertiarySystemBackground = Color(0xFFFFFFFF),
    systemGroupedBackground = Color(0xFFF2F2F7),
    secondarySystemGroupedBackground = Color(0xFFFFFFFF),
    tertiarySystemGroupedBackground = Color(0xFFF2F2F7),
    label = Color(0xFF000000),
    secondaryLabel = Color(0x993C3C43),
    tertiaryLabel = Color(0x4D3C3C43),
    quaternaryLabel = Color(0x2E3C3C43),
    separator = Color(0x4A3C3C43),
    opaqueSeparator = Color(0xFFC6C6C8),
    systemFill = Color(0x33787880),
    secondarySystemFill = Color(0x29787880),
    tertiarySystemFill = Color(0x1F767680),
    quaternarySystemFill = Color(0x14747480),
    systemGreen = Color(0xFF34C759),
    systemOrange = Color(0xFFFF9500),
    systemRed = Color(0xFFFF3B30),
    systemBlue = Color(0xFF007AFF),
    systemYellow = Color(0xFFFFCC00),
    systemPink = Color(0xFFFF2D55),
    systemPurple = Color(0xFFAF52DE),
    systemMint = Color(0xFF00C7BE),
    systemTeal = Color(0xFF30B0C7),
    systemIndigo = Color(0xFF5856D6),
    systemGray = Color(0xFF8E8E93),
    barBackground = Color(0xF0F9F9F9),
    barHairline = Color(0x4D000000),
    tabUnselectedClassic = Color(0xFF999999),
    glassFill = Color(0xD9FFFFFF),
    glassStroke = Color(0x14000000),
    glassSelection = Color(0x14000000),
    regularMaterial = Color(0xEBF2F2F2),
    ultraThinMaterial = Color(0x99F7F7F7),
)

val DarkMonAviColors = MonAviColors(
    isDark = true,
    systemBackground = Color(0xFF000000),
    secondarySystemBackground = Color(0xFF1C1C1E),
    tertiarySystemBackground = Color(0xFF2C2C2E),
    systemGroupedBackground = Color(0xFF000000),
    secondarySystemGroupedBackground = Color(0xFF1C1C1E),
    tertiarySystemGroupedBackground = Color(0xFF2C2C2E),
    label = Color(0xFFFFFFFF),
    secondaryLabel = Color(0x99EBEBF5),
    tertiaryLabel = Color(0x4DEBEBF5),
    quaternaryLabel = Color(0x29EBEBF5),
    separator = Color(0x99545458),
    opaqueSeparator = Color(0xFF38383A),
    systemFill = Color(0x5C787880),
    secondarySystemFill = Color(0x52787880),
    tertiarySystemFill = Color(0x3D767680),
    quaternarySystemFill = Color(0x2E747480),
    systemGreen = Color(0xFF30D158),
    systemOrange = Color(0xFFFF9F0A),
    systemRed = Color(0xFFFF453A),
    systemBlue = Color(0xFF0A84FF),
    systemYellow = Color(0xFFFFD60A),
    systemPink = Color(0xFFFF375F),
    systemPurple = Color(0xFFBF5AF2),
    systemMint = Color(0xFF63E6E2),
    systemTeal = Color(0xFF40C8E0),
    systemIndigo = Color(0xFF5E5CE6),
    systemGray = Color(0xFF8E8E93),
    barBackground = Color(0xF0161616),
    barHairline = Color(0x26FFFFFF),
    tabUnselectedClassic = Color(0xFF8E8E93),
    glassFill = Color(0xD92C2C2E),
    glassStroke = Color(0x1FFFFFFF),
    glassSelection = Color(0x1FFFFFFF),
    regularMaterial = Color(0xEB262628),
    ultraThinMaterial = Color(0x99282828),
)

val LocalMonAviColors = staticCompositionLocalOf { LightMonAviColors }
