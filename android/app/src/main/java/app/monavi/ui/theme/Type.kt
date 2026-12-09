package app.monavi.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import app.monavi.R

/**
 * Tipografía.
 *
 * iOS usa dos familias:
 * - SF Pro (la del sistema) para casi todo el texto (`.font(.caption)`, `.footnote`...).
 *   En Android se usa la del sistema (Roboto), igual que iOS usa la suya.
 * - SF Pro Rounded (`MonAviBrand.fontDesign = .rounded`) para títulos, montos y textos de marca.
 *   SF Pro Rounded no se puede usar fuera de Apple; la más parecida con licencia libre es
 *   **Nunito** (SIL OFL 1.1, Google Fonts), que va dentro de la app en `res/font` (6 pesos,
 *   licencia en `assets/licenses/NUNITO_OFL.txt`). Sus números ya son tabulares, así que
 *   `.monospacedDigit()` se cumple siempre con esta familia.
 * - `.design(.monospaced)` (recibo de pago) = la monoespaciada del sistema.
 *
 * Los tamaños son los de Dynamic Type de iOS en tamaño por defecto ("Large"), 1 pt = 1 sp,
 * con su interlineado y tracking.
 */
val MonAviRounded = FontFamily(
    Font(R.font.nunito_regular, FontWeight.Normal),
    Font(R.font.nunito_medium, FontWeight.Medium),
    Font(R.font.nunito_semibold, FontWeight.SemiBold),
    Font(R.font.nunito_bold, FontWeight.Bold),
    Font(R.font.nunito_extrabold, FontWeight.ExtraBold),
    Font(R.font.nunito_black, FontWeight.Black),
)

/** SF Pro (sistema) en Android. */
val MonAviDefault: FontFamily = FontFamily.Default

/** `.monospaced` de iOS. */
val MonAviMonospaced: FontFamily = FontFamily.Monospace

private val iosLineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
)

private fun ios(size: Float, lineHeight: Float, tracking: Float, weight: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = MonAviDefault,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking.sp,
    fontWeight = weight,
    lineHeightStyle = iosLineHeightStyle,
)

/** Los estilos de texto de iOS por nombre (`.largeTitle` ... `.caption2`). */
@Immutable
data class MonAviTypography(
    /** 34 pt. */
    val largeTitle: TextStyle = ios(34f, 41f, 0.4f),
    /** 28 pt. */
    val title: TextStyle = ios(28f, 34f, 0.38f),
    /** 22 pt. */
    val title2: TextStyle = ios(22f, 28f, -0.26f),
    /** 20 pt. */
    val title3: TextStyle = ios(20f, 25f, -0.45f),
    /** 17 pt semibold. */
    val headline: TextStyle = ios(17f, 22f, -0.43f, FontWeight.SemiBold),
    /** 17 pt. */
    val body: TextStyle = ios(17f, 22f, -0.43f),
    /** 16 pt. */
    val callout: TextStyle = ios(16f, 21f, -0.31f),
    /** 15 pt. */
    val subheadline: TextStyle = ios(15f, 20f, -0.23f),
    /** 13 pt. */
    val footnote: TextStyle = ios(13f, 18f, -0.08f),
    /** 12 pt. */
    val caption: TextStyle = ios(12f, 16f, 0f),
    /** 11 pt. */
    val caption2: TextStyle = ios(11f, 13f, 0.06f),
)

val LocalMonAviTypography = staticCompositionLocalOf { MonAviTypography() }

/** `design: MonAviBrand.fontDesign` (.rounded) → Nunito. */
fun TextStyle.rounded(): TextStyle = copy(fontFamily = MonAviRounded)

/** `.monospaced` de iOS. */
fun TextStyle.monospaced(): TextStyle = copy(fontFamily = MonAviMonospaced)

/** `.weight(...)` / `.bold()` de iOS. */
fun TextStyle.weight(weight: FontWeight): TextStyle = copy(fontWeight = weight)

/** `.bold()` de iOS. */
fun TextStyle.bold(): TextStyle = copy(fontWeight = FontWeight.Bold)

/** `.monospacedDigit()` de iOS: números de ancho fijo (tnum; Nunito ya los trae así). */
fun TextStyle.monospacedDigit(): TextStyle = copy(fontFeatureSettings = "tnum")

/** `.tracking(x)` de iOS. */
fun TextStyle.tracking(value: TextUnit): TextStyle = copy(letterSpacing = value)

/** `.font(.system(size: x, weight: y, design: z))` de iOS. */
fun systemFont(
    size: Float,
    weight: FontWeight = FontWeight.Normal,
    rounded: Boolean = false,
    monospaced: Boolean = false,
): TextStyle = TextStyle(
    fontFamily = when {
        monospaced -> MonAviMonospaced
        rounded -> MonAviRounded
        else -> MonAviDefault
    },
    fontSize = size.sp,
    fontWeight = weight,
    lineHeightStyle = iosLineHeightStyle,
)

/**
 * Typography de Material para los componentes de Material que queden (diálogos, campos):
 * cada rol apunta al estilo de iOS más cercano para que no se vean "Android".
 */
internal fun materialTypography(t: MonAviTypography) = Typography(
    displayLarge = t.largeTitle.rounded().bold(),
    displayMedium = t.largeTitle.rounded().bold(),
    displaySmall = t.title.rounded().bold(),
    headlineLarge = t.largeTitle.bold(),
    headlineMedium = t.title.bold(),
    headlineSmall = t.title2.bold(),
    titleLarge = t.title3.weight(FontWeight.SemiBold),
    titleMedium = t.headline,
    titleSmall = t.subheadline.weight(FontWeight.SemiBold),
    bodyLarge = t.body,
    bodyMedium = t.subheadline,
    bodySmall = t.footnote,
    labelLarge = t.body.weight(FontWeight.SemiBold),
    labelMedium = t.caption.weight(FontWeight.Medium),
    labelSmall = t.caption2.weight(FontWeight.Medium),
)
