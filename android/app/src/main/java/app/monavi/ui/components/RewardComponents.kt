package app.monavi.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.core.i18n.tr
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.systemFont
import app.monavi.ui.theme.weight
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Iconos de foto vacía por tipo de beneficio (gift.fill / percent / ticket.fill de iOS). */
object RewardPlaceholderIcons {
    val producto: ImageVector = Icons.Filled.CardGiftcard
    val porcentaje: ImageVector = Icons.Filled.Percent
    val monto: ImageVector = Icons.Filled.ConfirmationNumber
}

/**
 * Foto del producto en 4:3 con esquinas redondeadas (RewardPhotoView). La imagen la carga
 * quien llama (`photo`); mientras carga o si no hay, fondo con el tinte de marca.
 */
@Composable
fun RewardPhotoView(
    photo: Painter?,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    cornerRadius: Dp = 20.dp,
    placeholderIcon: ImageVector = RewardPlaceholderIcons.producto,
) {
    Box(
        modifier
            .aspectRatio(4f / 3f)
            .clip(ContinuousRoundedShape(cornerRadius))
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        if (photo != null) {
            Image(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Box(Modifier.fillMaxSize().background(MonAviBrand.primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                if (isLoading) {
                    IosActivityIndicator(color = MonAviBrand.primary)
                } else {
                    Icon(placeholderIcon, contentDescription = null, tint = MonAviBrand.primary.copy(alpha = 0.55f), modifier = Modifier.size(40.dp))
                }
            }
        }
    }
}

/** Resultado de analizar un logo (MerchantLogoCache.Logo de iOS). */
class MerchantLogo(
    val image: ImageBitmap,
    val background: Color,
    val fillsCircle: Boolean,
    val aspectRatio: Float,
)

/**
 * Mira las esquinas del logo (reducido a 32x32) para saber si es transparente, si tiene fondo
 * parejo y de qué color, recorta márgenes vacíos y decide si llena el círculo. Mismo
 * algoritmo que `MerchantLogoCache.analyze` de iOS.
 */
object MerchantLogoAnalyzer {
    private data class Px(val r: Float, val g: Float, val b: Float, val a: Float)

    fun analyze(bitmap: Bitmap, trimMargins: Boolean = true): MerchantLogo {
        val width = max(bitmap.width, 1).toFloat()
        val height = max(bitmap.height, 1).toFloat()
        val ratio = width / height
        val isSquare = ratio > 0.85f && ratio < 1.18f
        val side = 32
        val small = Bitmap.createScaledBitmap(bitmap, side, side, true)
        fun pixel(x: Int, y: Int): Px {
            val c = small.getPixel(x, y)
            val a = ((c ushr 24) and 0xFF) / 255f
            if (a <= 0f) return Px(1f, 1f, 1f, 0f)
            return Px(((c shr 16) and 0xFF) / 255f, ((c shr 8) and 0xFF) / 255f, (c and 0xFF) / 255f, a)
        }
        val corners = listOf(pixel(1, 1), pixel(side - 2, 1), pixel(1, side - 2), pixel(side - 2, side - 2))
        val first = corners[0]
        fun same(p: Px) = p.a > 0.9f && abs(p.r - first.r) + abs(p.g - first.g) + abs(p.b - first.b) < 0.12f
        val uniform = corners.all(::same)
        val background = if (uniform) Color(first.r, first.g, first.b) else Color.White

        if (trimMargins && (uniform || corners.all { it.a < 0.2f })) {
            val transparent = !uniform
            var minX = side; var minY = side; var maxX = -1; var maxY = -1
            for (y in 0 until side) for (x in 0 until side) {
                val p = pixel(x, y)
                val content = if (transparent) p.a >= 0.2f else !same(p)
                if (content) {
                    minX = min(minX, x); maxX = max(maxX, x)
                    minY = min(minY, y); maxY = max(maxY, y)
                }
            }
            if (maxX >= minX && maxY >= minY) {
                val x0 = max(minX - 1, 0); val y0 = max(minY - 1, 0)
                val x1 = min(maxX + 2, side); val y1 = min(maxY + 2, side)
                val kept = ((x1 - x0) * (y1 - y0)).toFloat() / (side * side)
                if (kept < 0.8f) {
                    val sx = bitmap.width / side.toFloat()
                    val sy = bitmap.height / side.toFloat()
                    val left = (x0 * sx).toInt()
                    val top = (y0 * sy).toInt()
                    val w = max(1, min(bitmap.width - left, ((x1 - x0) * sx).toInt()))
                    val h = max(1, min(bitmap.height - top, ((y1 - y0) * sy).toInt()))
                    val cropped = Bitmap.createBitmap(bitmap, left, top, w, h)
                    val trimmed = analyze(cropped, trimMargins = false)
                    return MerchantLogo(trimmed.image, background, trimmed.fillsCircle, trimmed.aspectRatio)
                }
            }
        }

        var fills = false
        if (isSquare) {
            val center = (side - 1) / 2f
            val outside = buildList {
                for (y in 0 until side) for (x in 0 until side) {
                    val dx = x - center; val dy = y - center
                    if (sqrt(dx * dx + dy * dy) > center + 0.5f) add(pixel(x, y))
                }
            }
            fills = outside.all { it.a < 0.2f } || (uniform && outside.all(::same))
        }
        return MerchantLogo(bitmap.asImageBitmap(), background, fills, ratio)
    }
}

/**
 * Logo redondo del comercio (MerchantLogoView). Con `logo` analizado: llena el círculo o se ve
 * completo sobre su color de fondo. Sin logo: la inicial del nombre sobre el tinte de marca.
 */
@Composable
fun MerchantLogoView(
    name: String,
    logo: MerchantLogo?,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(logo?.background ?: MonAviBrand.primary.copy(alpha = 0.15f))
            .border(1.dp, MonAviBrand.border, CircleShape)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        if (logo != null) {
            if (logo.fillsCircle) {
                Image(logo.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                val ratio = max(logo.aspectRatio, 0.01f)
                val diagonal = sqrt(1 + ratio * ratio)
                val inner = size * 0.9f
                Image(
                    logo.image,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(inner * ratio / diagonal, inner / diagonal),
                )
            }
        } else {
            Text(
                name.take(1).uppercase(),
                style = systemFont(size.value * 0.45f, FontWeight.Bold, rounded = true),
                color = MonAviBrand.primary,
            )
        }
    }
}

/** Pastilla con el costo ("$1.50" o "150 pts"), ya formateado por quien llama. */
@Composable
fun RewardPointsPill(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MonAviTheme.type.subheadline.rounded().weight(FontWeight.Bold),
        color = MonAviBrand.primaryDark,
        modifier = modifier
            .clip(MonAviShapes.capsule)
            .background(MonAviBrand.primary.copy(alpha = 0.15f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

/** Moneda de un canje (RewardCurrency de iOS) con sus textos e icono. */
enum class RewardCurrencyUi(private val badgeKey: String, val icon: ImageVector) {
    Cashback("Canje con cashback", Icons.Filled.MonetizationOn),
    Puntos("Canje con puntos", Icons.Filled.Stars);

    val badgeText: String get() = tr(badgeKey)
}

/** Badge chico de un comercio: "Canje con puntos" / "Canje con cashback". */
@Composable
fun RewardCurrencyBadge(currency: RewardCurrencyUi, modifier: Modifier = Modifier) {
    val tint = if (currency == RewardCurrencyUi.Cashback) MonAviBrand.primaryDark else MonAviTheme.colors.systemOrange
    Row(
        modifier
            .clip(MonAviShapes.capsule)
            .background(tint.copy(alpha = 0.15f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(currency.icon, contentDescription = null, tint = tint, modifier = Modifier.size(12.dp))
        Text(currency.badgeText, style = MonAviTheme.type.caption2.weight(FontWeight.SemiBold), color = tint, maxLines = 1)
    }
}

/** Saldo sobre el degradado de marca ("Tu cashback"), RewardBalanceTile. */
@Composable
fun RewardBalanceTile(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = RewardCurrencyUi.Cashback.icon,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(MonAviShapes.xxl)
            .background(MonAviBrand.headerGradient)
            .padding(16.dp)
            .semantics(mergeDescendants = true) { },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MonAviBrand.onDarkSurface.copy(alpha = 0.9f), modifier = Modifier.size(16.dp))
            Text(title, style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold), color = MonAviBrand.onDarkSurface.copy(alpha = 0.9f), maxLines = 1)
        }
        Text(value, style = systemFont(28f, FontWeight.Bold, rounded = true), color = MonAviBrand.onDarkSurface, maxLines = 1)
        Text(subtitle, style = MonAviTheme.type.caption, color = MonAviBrand.accentOnDark, maxLines = 2)
    }
}

/** El saldo de cashback con lo pendiente (RewardBalancesHeader). */
@Composable
fun RewardBalancesHeader(
    confirmedText: String,
    pendingText: String?,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RewardBalanceTile(
            title = tr("Tu cashback"),
            value = confirmedText,
            subtitle = if (pendingText != null) tr("+%@ pendiente", pendingText) else tr("de tus facturas"),
        )
        if (pendingText != null) {
            Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.Info, contentDescription = null, tint = MonAviTheme.colors.secondaryLabel, modifier = Modifier.size(14.dp).padding(top = 1.dp))
                Text(RewardTexts.pendingHint, style = MonAviTheme.type.caption, color = MonAviTheme.colors.secondaryLabel)
            }
        }
    }
}

object RewardTexts {
    val pendingHint: String get() = tr("Se libera cuando tus ingresos registrados respalden tus compras.")

    /** "Tienes 1 cupón" / "Tienes N cupones". */
    fun giftCountText(count: Int) = if (count == 1) tr("Tienes 1 cupón") else tr("Tienes %@ cupones", count)
}

/** Estado de un canje (RewardRedemptionStatus) con su texto de iOS. */
enum class RedemptionStatusUi(private val displayKey: String) {
    Emitido("Listo para usar"),
    Entregado("Entregado"),
    Cancelado("Cancelado"),
    Vencido("Vencido");

    val displayName: String get() = tr(displayKey)
}

/** Badge de estado de un canje en "Mis canjes". `text` = texto propio ("Aplicado"). */
@Composable
fun RedemptionStatusBadge(status: RedemptionStatusUi, modifier: Modifier = Modifier, text: String? = null) {
    val color = when (status) {
        RedemptionStatusUi.Emitido -> MonAviBrand.primary
        RedemptionStatusUi.Entregado -> MonAviTheme.colors.systemBlue
        RedemptionStatusUi.Cancelado -> MonAviBrand.alert
        RedemptionStatusUi.Vencido -> MonAviTheme.colors.secondaryLabel
    }
    Text(
        text ?: status.displayName,
        style = MonAviTheme.type.caption.weight(FontWeight.SemiBold),
        color = color,
        modifier = modifier
            .clip(MonAviShapes.capsule)
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** Badge "🎁 Regalo de MonAvi". */
@Composable
fun GiftBadge(modifier: Modifier = Modifier) {
    val orange = MonAviTheme.colors.systemOrange
    Text(
        tr("🎁 Regalo de MonAvi"),
        style = MonAviTheme.type.caption2.weight(FontWeight.Bold),
        color = orange,
        maxLines = 1,
        modifier = modifier
            .clip(MonAviShapes.capsule)
            .background(orange.copy(alpha = 0.18f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/**
 * Regalo activo en "Mis canjes" con forma de cupón (GiftCouponCard): foto, comercio, nombre,
 * mensaje, línea punteada y "Vence el ... · Gratis · Ver código".
 */
@Composable
fun GiftCouponCard(
    itemName: String,
    merchantName: String,
    expiresText: String,
    modifier: Modifier = Modifier,
    photo: Painter? = null,
    placeholderIcon: ImageVector = RewardPlaceholderIcons.producto,
    merchantLogo: MerchantLogo? = null,
    giftMessage: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val orange = colors.systemOrange
    Column(
        modifier
            .fillMaxWidth()
            .clip(MonAviShapes.xl)
            .background(colors.secondarySystemGroupedBackground)
            .border(1.dp, orange.copy(alpha = 0.35f), MonAviShapes.xl)
            .then(if (onClick != null) Modifier.iosClickable(pressedAlpha = 0.7f, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) { },
    ) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            RewardPhotoView(photo = photo, cornerRadius = 12.dp, placeholderIcon = placeholderIcon, modifier = Modifier.width(104.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                GiftBadge()
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    MerchantLogoView(name = merchantName, logo = merchantLogo, size = 20.dp)
                    Text(merchantName, style = type.caption.weight(FontWeight.SemiBold), color = colors.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(itemName, style = type.headline.rounded().weight(FontWeight.Bold), color = colors.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (giftMessage != null) Text(giftMessage, style = type.subheadline, color = colors.secondaryLabel)
            }
        }
        Canvas(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp)) {
            drawLine(
                MonAviBrand.border,
                Offset(0f, size.height / 2),
                Offset(size.width, size.height / 2),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.Schedule, contentDescription = null, tint = colors.secondaryLabel, modifier = Modifier.size(13.dp))
            Text(tr("Vence el %@", expiresText), style = type.caption, color = colors.secondaryLabel, modifier = Modifier.weight(1f))
            Text(tr("Gratis"), style = type.caption.weight(FontWeight.Bold), color = MonAviBrand.primaryDark)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.QrCode, contentDescription = null, tint = MonAviBrand.primary, modifier = Modifier.size(13.dp))
                Text(tr("Ver código"), style = type.caption.weight(FontWeight.SemiBold), color = MonAviBrand.primary)
            }
        }
    }
}

/** "🎁 Tienes N cupones" en Hoy (GiftsTodayCard). Quien lo usa lo esconde si no hay regalos. */
@Composable
fun GiftsTodayCard(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MonAviTheme.colors
    val orange = colors.systemOrange
    Row(
        modifier
            .fillMaxWidth()
            .clip(MonAviShapes.xl)
            .background(orange.copy(alpha = 0.12f))
            .border(1.dp, orange.copy(alpha = 0.35f), MonAviShapes.xl)
            .iosClickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = RewardTexts.giftCountText(count) }
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("🎁", fontSize = 30.sp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(RewardTexts.giftCountText(count), style = MonAviTheme.type.headline.rounded().weight(FontWeight.Bold), color = colors.label)
            Text(tr("Toca para ver su código y úsalo en caja."), style = MonAviTheme.type.caption, color = colors.secondaryLabel)
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.secondaryLabel, modifier = Modifier.size(18.dp))
    }
}

/**
 * Barra de "cuánto te falta" (RewardProgressBar): "$5.58 de $6.00 · Te faltan $0.42" o
 * "Desbloqueado 🔓". Los textos de monto llegan formateados.
 *
 * @param missingText "Te faltan $0.42", o null si ya alcanza.
 */
@Composable
fun RewardProgressBar(
    ratio: Float,
    balanceText: String,
    costText: String,
    missingText: String?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val type = MonAviTheme.type
    Column(modifier.semantics(mergeDescendants = true) { }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(if (compact) 5.dp else 7.dp)
                .clip(MonAviShapes.capsule)
                .background(MonAviBrand.primary.copy(alpha = 0.15f)),
        ) {
            Box(
                Modifier
                    .width(maxOf(6.dp, maxWidth * ratio.coerceIn(0f, 1f)))
                    .fillMaxHeight()
                    .clip(MonAviShapes.capsule)
                    .background(MonAviBrand.primary),
            )
        }
        if (missingText != null) {
            Text(
                if (compact) missingText else tr("%@ de %@ · %@", balanceText, costText, missingText),
                style = if (compact) type.caption2.weight(FontWeight.SemiBold) else type.caption.weight(FontWeight.Medium),
                color = MonAviTheme.colors.secondaryLabel,
                maxLines = 1,
            )
        } else {
            Text(
                tr("Desbloqueado 🔓"),
                style = if (compact) type.caption2.weight(FontWeight.SemiBold) else type.caption.weight(FontWeight.SemiBold),
                color = MonAviBrand.primary,
                maxLines = 1,
            )
        }
    }
}
