package app.monavi.features.rewards

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.core.i18n.tr
import app.monavi.data.model.BenefitsMath
import app.monavi.data.model.DirectionsOption
import app.monavi.data.model.RewardKind
import app.monavi.data.model.RewardRedemption
import app.monavi.data.model.RewardRedemptionStatus
import app.monavi.data.model.RewardsMath
import app.monavi.features.dgi.DgiScanEntry
import app.monavi.features.settings.GlassTextButton
import app.monavi.features.settings.IosSheet
import app.monavi.features.settings.SheetNavBar
import app.monavi.features.settings.openUrl
import app.monavi.ui.components.GiftBadge
import app.monavi.ui.components.MoneyRainView
import app.monavi.ui.components.ScaledText
import app.monavi.ui.components.iosClickable
import app.monavi.ui.components.rememberCelebrationFeedback
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.monospaced
import app.monavi.ui.theme.monospacedDigit
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.delay
import java.time.Instant

// Port de MonAvi/Features/Rewards/RedemptionCodeView.swift ("Tu canje"). El pase de Apple
// Wallet (WalletPass.swift) no existe en Android: el QR en pantalla cumple esa función.

/** `QRCodeGenerator.image(from:correctionLevel:)` con ZXing: un píxel por módulo, sin margen. */
object QrCode {
    fun bitmap(payload: String, correction: ErrorCorrectionLevel = ErrorCorrectionLevel.H): ImageBitmap? = runCatching {
        val hints = mapOf(EncodeHintType.ERROR_CORRECTION to correction, EncodeHintType.MARGIN to 0)
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 0, 0, hints)
        val pixels = IntArray(matrix.width * matrix.height) { index ->
            if (matrix.get(index % matrix.width, index / matrix.width)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        }
        Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }.getOrNull()
}

/** El QR lleva el link de validación con el código; si no se pudiera armar, el código solo. */
fun RewardRedemption.qrPayload(): String = runCatching { RewardsMath.redeemURL(code) }.getOrNull() ?: code

/** "A B C 1 2 3" para que TalkBack lo lea letra por letra. */
private fun RewardRedemption.spelledCode(): String = code.toList().joinToString(" ")

/**
 * "Tu canje" como hoja (`.sheet(item:)`). Sube el brillo al máximo mientras está abierta, revisa
 * cada 4 s si el comercio ya validó el código y celebra con billetes al abrirse recién canjeado.
 */
@Composable
fun RedemptionCodeSheet(
    redemption: RewardRedemption,
    celebrate: Boolean,
    onDismiss: () -> Unit,
    backend: RewardsBackend = SupabaseRewardsBackend,
) {
    IosSheet(onDismissRequest = onDismiss) {
        RedemptionCodeScreen(redemption, celebrate, onDone = onDismiss, backend = backend)
    }
}

/** El contenido de RedemptionCodeView con su comportamiento (brillo, sondeo, celebración). */
@Composable
fun RedemptionCodeScreen(
    redemption: RewardRedemption,
    celebrate: Boolean,
    onDone: () -> Unit,
    backend: RewardsBackend = SupabaseRewardsBackend,
) {
    val context = LocalContext.current
    val feedback = rememberCelebrationFeedback()
    var isScanningInvoice by remember { mutableStateOf(false) }
    var isRaining by remember { mutableStateOf(false) }
    var rainBurst by remember { mutableIntStateOf(0) }
    var deliveredNow by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(Instant.now()) }
    val brightness = remember { ScreenBrightness(context) }

    fun celebrateNow() {
        feedback.playRedemption()
        rainBurst += 1
        isRaining = true
    }

    DisposableEffect(Unit) {
        brightness.raise()
        if (celebrate) celebrateNow()
        onDispose { brightness.restore() }
    }
    if (redemption.isBenefit) {
        LaunchedEffect(Unit) {
            while (true) {
                delay(1_000)
                now = Instant.now()
            }
        }
    }
    LaunchedEffect(redemption.id) {
        if (!redemption.isUsable()) return@LaunchedEffect
        val deadline = Instant.now().plusSeconds(20 * 60)
        while (Instant.now().isBefore(deadline)) {
            delay(4_000)
            val status = runCatching { backend.fetchRedemptionStatus(redemption.id) }.getOrNull() ?: continue
            if (status.status == RewardRedemptionStatus.ENTREGADO) {
                brightness.restore()
                deliveredNow = true
                celebrateNow()
                return@LaunchedEffect
            }
            if (status.status != RewardRedemptionStatus.EMITIDO) return@LaunchedEffect
        }
    }

    Box(Modifier.fillMaxSize()) {
        RedemptionCodeContent(
            redemption = redemption,
            celebrate = celebrate,
            now = now,
            onDone = onDone,
            onScanInvoice = { isScanningInvoice = true },
            onOpenUrl = context::openUrl,
        )
        AnimatedVisibility(
            visible = deliveredNow,
            enter = scaleIn(spring(dampingRatio = 0.8f, stiffness = 300f), initialScale = 0.85f) + fadeIn(),
            exit = scaleOut(targetScale = 0.85f) + fadeOut(),
        ) {
            DeliveredCard(
                redemption = redemption,
                onScanInvoice = {
                    deliveredNow = false
                    isScanningInvoice = true
                },
                onDone = onDone,
            )
        }
        if (isRaining) {
            key(rainBurst) { MoneyRainView(onFinish = { isRaining = false }, modifier = Modifier.fillMaxSize()) }
        }
        if (isScanningInvoice) DgiScanEntry(onFinished = { isScanningInvoice = false })
    }
}

/** `UIScreen.main.brightness = 1` mientras se muestra el código; se devuelve al cerrar. */
private class ScreenBrightness(private val context: Context) {
    private var previous: Float? = null

    private fun activity(): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    fun raise() {
        val window = activity()?.window ?: return
        if (previous != null) return
        previous = window.attributes.screenBrightness
        window.attributes = window.attributes.apply { screenBrightness = 1f }
    }

    fun restore() {
        val window = activity()?.window ?: return
        val value = previous ?: return
        window.attributes = window.attributes.apply { screenBrightness = value }
        previous = null
    }
}

/** La pantalla "Tu canje" sin efectos (para la hoja y las capturas). */
@Composable
fun RedemptionCodeContent(
    redemption: RewardRedemption,
    celebrate: Boolean,
    now: Instant,
    onDone: () -> Unit,
    onScanInvoice: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val options = RewardsMath.directionsOptions(redemption.displayMerchant)
    var choosingBranch by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(MonAviTheme.colors.systemGroupedBackground)) {
        SheetNavBar(tr("Tu canje"), trailing = { GlassTextButton(tr("Listo"), onDone, prominent = true) })
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            UnlockedBanner(redemption, celebrate)
            CodeMerchantHeader(redemption)
            GiftMessageCard(redemption)
            CodeCard(redemption, now)
            Instructions(redemption, now)
            InvoiceCard(redemption, onScanInvoice)
        }
        if (options.isNotEmpty()) {
            DirectionsBar(options, onOpen = onOpenUrl, onChoose = { choosingBranch = true })
        }
    }
    if (choosingBranch) {
        ConfirmationDialog(
            title = null,
            actions = options.map { option ->
                DialogAction(option.subtitle?.let { "${option.title}\n$it" } ?: option.title) { onOpenUrl(option.url) }
            },
            onDismiss = { choosingBranch = false },
        )
    }
}

/** "¡Desbloqueaste 20% de descuento en Café La Esquina!" recién desbloqueado. */
@Composable
private fun UnlockedBanner(redemption: RewardRedemption, celebrate: Boolean) {
    val item = redemption.item ?: return
    if (!celebrate || redemption.isBenefit || redemption.isGift || !item.kind.isDiscount) return
    Text(
        item.unlockedTitle,
        style = MonAviTheme.type.title3.rounded().weight(FontWeight.Black),
        color = MonAviBrand.primaryDark,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun CodeMerchantHeader(redemption: RewardRedemption) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        RemoteRewardPhoto(redemption.item?.photoUrl, redemption.item?.kind ?: RewardKind.PRODUCTO, Modifier.width(96.dp), cornerRadius = 14.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (redemption.isGift) GiftBadge()
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                RemoteMerchantLogo(redemption.displayMerchant?.logoUrl, redemption.merchantName, 22.dp)
                Text(redemption.merchantName, style = type.headline.rounded().weight(FontWeight.Bold), color = colors.label, maxLines = 1)
            }
            Text(redemption.itemName, style = type.subheadline, color = colors.secondaryLabel, maxLines = 2)
            if (redemption.isGift) {
                Text(
                    tr("Gratis"),
                    style = type.subheadline.rounded().weight(FontWeight.Bold),
                    color = MonAviBrand.primaryDark,
                    modifier = Modifier
                        .clip(MonAviShapes.capsule)
                        .background(MonAviBrand.primary.copy(alpha = 0.15f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            } else if (!redemption.isBenefit) {
                RewardPointsPill(redemption.pointsCost, redemption.displayCurrency)
            }
        }
    }
}

@Composable
private fun GiftMessageCard(redemption: RewardRedemption) {
    val message = redemption.displayGiftMessage ?: return
    if (!redemption.isGift) return
    Row(
        Modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedShape(16.dp))
            .background(MonAviTheme.colors.systemOrange.copy(alpha = 0.12f))
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("🎁", style = MonAviTheme.type.title2)
        Text(message, style = MonAviTheme.type.subheadline, color = MonAviTheme.colors.label, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun CodeCard(redemption: RewardRedemption, now: Instant) {
    val qr = remember(redemption.code) { QrCode.bitmap(redemption.qrPayload()) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedShape(24.dp))
            .background(MonAviTheme.colors.secondarySystemGroupedBackground)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (qr != null) {
            // QR sin suavizado, con margen blanco (zona de silencio) también en modo oscuro.
            Image(
                qr,
                contentDescription = null,
                filterQuality = FilterQuality.None,
                modifier = Modifier
                    .clip(ContinuousRoundedShape(16.dp))
                    .background(Color.White)
                    .padding(16.dp)
                    .size(220.dp),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tr("Tu código"), style = MonAviTheme.type.subheadline.weight(FontWeight.Medium), color = MonAviTheme.colors.secondaryLabel)
            val spelled = redemption.spelledCode()
            SelectionContainer {
                ScaledText(
                    redemption.code,
                    style = MonAviTheme.type.body.monospaced().copy(fontSize = 52.sp, fontWeight = FontWeight.Bold, letterSpacing = 10.sp),
                    color = MonAviBrand.primaryDark,
                    minimumScaleFactor = 0.5f,
                    modifier = Modifier.semantics { contentDescription = spelled },
                )
            }
        }
        RedemptionStatusBadge(redemption, now)
    }
}

@Composable
private fun Instructions(redemption: RewardRedemption, now: Instant) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (redemption.isBenefit) {
            Text(tr("Muéstralo en caja antes de pagar: te aplican el descuento."), style = type.headline, color = colors.label, textAlign = TextAlign.Center)
            val countdown = BenefitsMath.countdownText(redemption.expiresAt, now)
            if (countdown != null) {
                IconLabel(tr("Vence en %@", countdown), Icons.Filled.Timer, type.subheadline.weight(FontWeight.SemiBold).monospacedDigit(), MonAviBrand.primaryDark)
            } else {
                Text(
                    tr("Este código venció. Vuelve a Descuentos y genera uno nuevo."),
                    style = type.subheadline.weight(FontWeight.SemiBold),
                    color = MonAviBrand.alert,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            Text(
                if (redemption.isDiscount) tr("Muéstralo en caja antes de pagar: te aplican el beneficio.") else tr("Muéstralo en caja: el comercio escanea el código y te lo entrega."),
                style = type.headline,
                color = colors.label,
                textAlign = TextAlign.Center,
            )
            redemption.item?.minPurchaseText?.let {
                IconLabel(it, Icons.Filled.ShoppingCart, type.subheadline.weight(FontWeight.SemiBold), MonAviBrand.primaryDark)
            }
            Text(
                tr("Vence el %@", RewardDates.longTime(redemption.expiresAt)),
                style = type.subheadline,
                color = colors.secondaryLabel,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun InvoiceCard(redemption: RewardRedemption, onScanInvoice: () -> Unit) {
    val type = MonAviTheme.type
    Column(
        Modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedShape(16.dp))
            .background(MonAviBrand.primary.copy(alpha = 0.10f))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("🧾", style = type.title2)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tr("Pide tu factura fiscal"), style = type.subheadline.weight(FontWeight.Bold), color = MonAviTheme.colors.label)
                Text(
                    if (redemption.isBenefit) tr("Escanéala después de pagar y ganas cashback además del descuento.") else tr("Si compras algo más, escanea la factura y gana cashback."),
                    style = type.subheadline,
                    color = MonAviTheme.colors.secondaryLabel,
                )
            }
        }
        RewardActionButton(
            tr("Escanear mi factura"),
            icon = Icons.Filled.QrCodeScanner,
            prominent = false,
            onClick = onScanInvoice,
            height = 34.dp,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** "Cómo llegar" fijo abajo (`safeAreaInset(edge: .bottom)` con fondo `.bar`). */
@Composable
private fun DirectionsBar(options: List<DirectionsOption>, onOpen: (String) -> Unit, onChoose: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(MonAviTheme.colors.barBackground)) {
        HorizontalDivider(thickness = 0.5.dp, color = MonAviTheme.colors.barHairline)
        val title = if (options.size > 1) tr("Cómo llegar (%@ sucursales)", options.size) else tr("Cómo llegar")
        RewardActionButton(
            title,
            icon = Icons.Filled.Map,
            prominent = false,
            onClick = { if (options.size > 1) onChoose() else onOpen(options.first().url) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 8.dp)
                .navigationBarsPadding(),
        )
    }
}

/** "¡Canje listo!": aparece cuando el cajero valida el código. */
@Composable
fun DeliveredCard(redemption: RewardRedemption, onScanInvoice: () -> Unit, onDone: () -> Unit) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(horizontal = 28.dp)
                .clip(ContinuousRoundedShape(28.dp))
                .background(colors.systemBackground)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("🎉", fontSize = 64.sp)
            Text(
                if (redemption.isDiscount) tr("¡Descuento aplicado!") else tr("¡Canje listo!"),
                style = type.title.rounded().weight(FontWeight.Black),
                color = colors.label,
                textAlign = TextAlign.Center,
            )
            Text(tr("%@ en %@", redemption.itemName, redemption.merchantName), style = type.headline, color = colors.secondaryLabel, textAlign = TextAlign.Center)
            Text(
                tr("¡Disfrútalo! Pide tu factura fiscal y escanéala: cada factura te da cashback para tu próximo canje."),
                style = type.subheadline,
                color = colors.secondaryLabel,
                textAlign = TextAlign.Center,
            )
            RewardActionButton(
                tr("Escanear mi factura"),
                icon = Icons.Filled.QrCodeScanner,
                prominent = true,
                onClick = onScanInvoice,
                height = 48.dp,
                textStyle = type.headline,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                tr("Listo"),
                style = type.subheadline.weight(FontWeight.SemiBold),
                color = MonAviBrand.primary,
                modifier = Modifier.iosClickable(pressedAlpha = 0.5f, onClick = onDone),
            )
        }
    }
}
