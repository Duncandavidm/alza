package app.monavi.features.paywall

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.monavi.R
import app.monavi.core.Config
import app.monavi.core.i18n.tr
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.MarqueeChip
import app.monavi.ui.components.MarqueeRow
import app.monavi.ui.components.ScaledText
import app.monavi.ui.components.iosClickable
import app.monavi.ui.components.pressable
import app.monavi.ui.components.strokeBorder
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.IosMotion
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.systemFont
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch

private val topChips get() = listOf(
    MarqueeChip("💬", tr("Pregunta lo que sea sobre tu dinero")),
    MarqueeChip("🔔", tr("Alertas antes de que venza una cuenta")),
    MarqueeChip("📈", tr("Prioriza qué deuda pagar primero")),
    MarqueeChip("🎁", tr("Cashback por tus facturas")),
)

private val bottomChips get() = listOf(
    MarqueeChip("♾️", tr("Transacciones y cuentas ilimitadas")),
    MarqueeChip("🤖", tr("Análisis con IA de tus gastos")),
    MarqueeChip("🎙️", tr("Anota gastos con tu voz")),
    MarqueeChip("🎯", tr("Metas de ahorro que sí se cumplen")),
)

/**
 * "Hazte Pro" (PaywallView.swift): carrusel de beneficios, los dos planes,
 * el botón de prueba gratis y el pie con enlaces, restaurar, canjear y
 * cerrar sesión.
 *
 * @param userId el `appAccountToken` de la compra.
 * @param onEntitlementMayHaveChanged `appState.refreshSubscriptionStatus()`.
 */
@Composable
fun PaywallScreen(
    userId: String?,
    onEntitlementMayHaveChanged: suspend () -> Unit,
    onSignOut: suspend () -> Unit,
    store: PaywallStore = remember { PaywallStore() },
    animateAppearance: Boolean = true,
    loadOnAppear: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    var isSigningOut by remember { mutableStateOf(false) }
    val appeared = remember { Animatable(if (animateAppearance) 0f else 1f) }
    LaunchedEffect(Unit) { appeared.animateTo(1f, IosMotion.easeOut(0.4f)) }
    LaunchedEffect(Unit) { if (loadOnAppear) store.loadProduct() }

    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.systemBackground)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .graphicsLayer {
                alpha = appeared.value
                translationY = (1f - appeared.value) * 12.dp.toPx()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        Header(Modifier.padding(top = 24.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MarqueeRow(topChips)
            MarqueeRow(bottomChips, reversed = true)
        }
        Column(
            Modifier.padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                tr("Todo tu dinero bajo control: dashboard completo, metas, consejos de IA y cashback por tus compras."),
                style = type.subheadline.rounded(),
                color = colors.secondaryLabel,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            PricingCard(store, onSelect = { plan -> scope.launch { store.selectPlan(plan) } })
            Text(tr("Menos de lo que cuesta un ☕ café a la semana."), style = type.footnote, color = colors.secondaryLabel)
            CtaButton(store) {
                scope.launch { if (store.purchase(userId)) onEntitlementMayHaveChanged() }
            }
            ConfirmationNote(store)
            store.purchaseError?.let {
                Text(it, style = type.footnote, color = MonAviBrand.alert, textAlign = TextAlign.Center)
            }
        }
        Column(
            Modifier.padding(top = 8.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                FooterLink(tr("Privacidad")) { uri.openUri(Config.PRIVACY_POLICY_URL) }
                FooterLink(tr("Términos")) { uri.openUri(Config.TERMS_OF_USE_URL) }
                FooterLink(tr("Contacto")) { uri.openUri("mailto:${Config.SUPPORT_EMAIL}") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                TextAction(tr("Restaurar compras")) {
                    scope.launch {
                        store.restore()
                        onEntitlementMayHaveChanged()
                    }
                }
                TextAction(tr("Canjear código")) {
                    scope.launch { if (store.redeemCode()) onEntitlementMayHaveChanged() }
                }
            }
            Box(Modifier.height(22.dp), contentAlignment = Alignment.Center) {
                if (isSigningOut) {
                    IosActivityIndicator()
                } else {
                    Row(
                        Modifier.iosClickable {
                            scope.launch {
                                isSigningOut = true
                                try { onSignOut() } finally { isSigningOut = false }
                            }
                        },
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, null, tint = colors.secondaryLabel, modifier = Modifier.size(16.dp))
                        Text(tr("Cerrar sesión"), style = type.footnote, color = colors.secondaryLabel)
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Image(painterResource(R.drawable.monavi_mark_color), contentDescription = tr("MonAvi"), modifier = Modifier.size(44.dp))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = MonAviTheme.colors.label)) { append(tr("Hazte ")) }
                withStyle(SpanStyle(color = MonAviBrand.primary)) { append(tr("Pro")) }
            },
            style = MonAviTheme.type.largeTitle.rounded().weight(FontWeight.Black),
        )
    }
}

@Composable
private fun PricingCard(store: PaywallStore, onSelect: (SubscriptionPlan) -> Unit) {
    val annual = store.product(SubscriptionPlan.Annual)
    val monthly = store.product(SubscriptionPlan.Monthly)
    val colors = MonAviTheme.colors
    when {
        annual != null || monthly != null -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Las dos tarjetas del mismo alto aunque el anual traiga el ahorro.
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (annual != null) {
                    PlanOption(
                        plan = SubscriptionPlan.Annual,
                        product = annual,
                        badge = tr("Mejor precio"),
                        savings = monthly?.let { PaywallStore.annualSavingsText(annual, it) },
                        isSelected = store.selectedPlan == SubscriptionPlan.Annual,
                        onClick = { onSelect(SubscriptionPlan.Annual) },
                    )
                }
                if (monthly != null) {
                    PlanOption(
                        plan = SubscriptionPlan.Monthly,
                        product = monthly,
                        badge = null,
                        savings = null,
                        isSelected = store.selectedPlan == SubscriptionPlan.Monthly,
                        onClick = { onSelect(SubscriptionPlan.Monthly) },
                    )
                }
            }
            CommitmentCaption(store)
        }
        store.isLoadingProduct -> Box(
            Modifier.fillMaxWidth().height(140.dp).clip(MonAviShapes.xxl).background(colors.secondarySystemBackground),
            contentAlignment = Alignment.Center,
        ) { IosActivityIndicator() }
        else -> Box(
            Modifier.fillMaxWidth().height(140.dp).clip(MonAviShapes.xxl).background(colors.secondarySystemBackground),
            contentAlignment = Alignment.Center,
        ) { Text(tr("No se pudo cargar el precio"), style = MonAviTheme.type.body, color = MonAviBrand.alert) }
    }
}

@Composable
private fun RowScope.PlanOption(
    plan: SubscriptionPlan,
    product: BillingProduct,
    badge: String?,
    savings: String?,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val stroke by animateColorAsState(
        if (isSelected) MonAviBrand.primary else Color.Transparent,
        IosMotion.spring(0.3f, 0.75f),
        label = "planStroke",
    )
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .pressable()
            .clip(MonAviShapes.xl)
            .background(colors.secondarySystemBackground)
            .strokeBorder(stroke, 2.dp, MonAviShapes.xl)
            .iosClickable(pressedAlpha = 1f, onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            badge ?: " ",
            style = type.caption2.weight(FontWeight.Bold),
            color = Color.White,
            modifier = Modifier
                .graphicsLayer { alpha = if (badge == null) 0f else 1f }
                .clip(ContinuousRoundedShape(10.dp))
                .background(if (badge == null) Color.Transparent else MonAviBrand.primary)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
        Text(
            if (plan == SubscriptionPlan.Annual) tr("12 meses") else tr("Mensual"),
            style = type.subheadline.rounded().weight(FontWeight.SemiBold),
            color = colors.label,
        )
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            ScaledText(
                PaywallStore.monthlyEquivalentPrice(product),
                style = systemFont(24f, FontWeight.Bold, rounded = true),
                color = colors.label,
                minimumScaleFactor = 0.6f,
                modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
            )
            Text(tr("/ mes"), style = type.caption, color = colors.secondaryLabel, modifier = Modifier.alignByBaseline())
        }
        if (savings != null) {
            Text(
                savings,
                style = type.caption.weight(FontWeight.Bold),
                color = MonAviBrand.primaryDark,
                maxLines = 2,
                modifier = Modifier
                    .clip(MonAviShapes.capsule)
                    .background(MonAviBrand.primary.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun CommitmentCaption(store: PaywallStore) {
    val product = store.selectedProduct ?: return
    Text(
        if (store.selectedPlan == SubscriptionPlan.Annual) {
            tr("Cobro anual — compromiso de 12 meses, %@ en total", PaywallStore.formattedPrice(product))
        } else {
            tr("Cobro mensual, cancela cuando quieras")
        },
        style = MonAviTheme.type.caption,
        color = MonAviTheme.colors.secondaryLabel,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun CtaButton(store: PaywallStore, onClick: () -> Unit) {
    val enabled = store.selectedProduct != null
    val type = MonAviTheme.type
    Row(
        Modifier
            .fillMaxWidth()
            .height(58.dp)
            .pressable()
            .clip(MonAviShapes.xl)
            .background(MonAviBrand.headerGradient)
            .graphicsLayer { alpha = if (enabled) 1f else 0.5f }
            .iosClickable(enabled = enabled && !store.isPurchasing, pressedAlpha = 0.85f, onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val duration = store.freeTrialDurationText
        if (store.isPurchasing) {
            Spacer(Modifier.weight(1f))
            IosActivityIndicator(color = Color.White)
            Spacer(Modifier.weight(1f))
        } else if (duration != null) {
            Text(tr("Empieza gratis"), style = type.headline.rounded().weight(FontWeight.Bold), color = Color.White)
            Spacer(Modifier.weight(1f))
            Text(
                tr("%@ gratis", duration),
                style = type.caption.weight(FontWeight.Bold),
                color = Color.White,
                modifier = Modifier
                    .clip(MonAviShapes.capsule)
                    .background(Color.White.copy(alpha = 0.22f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        } else {
            Text(
                tr("Suscribirme"),
                style = type.headline.rounded().weight(FontWeight.Bold),
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ConfirmationNote(store: PaywallStore) {
    val product = store.selectedProduct ?: return
    if (store.freeTrialDurationText == null) return
    val price = PaywallStore.formattedPrice(product)
    val cadence = if (store.selectedPlan == SubscriptionPlan.Annual) tr("al año") else tr("al mes")
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Verified, null, tint = MonAviBrand.primary, modifier = Modifier.size(16.dp))
            Text(tr("Hoy no pagas nada."), style = MonAviTheme.type.footnote.weight(FontWeight.SemiBold), color = MonAviBrand.primary)
        }
        Text(
            tr("Se renueva automáticamente a %@ %@ después de la prueba. Cancela cuando quieras.", price, cadence),
            style = MonAviTheme.type.caption,
            color = MonAviTheme.colors.secondaryLabel,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun FooterLink(text: String, onClick: () -> Unit) {
    Text(text, style = MonAviTheme.type.caption, color = MonAviTheme.colors.secondaryLabel, maxLines = 1, modifier = Modifier.iosClickable(onClick = onClick))
}

@Composable
private fun TextAction(text: String, onClick: () -> Unit) {
    Text(text, style = MonAviTheme.type.footnote, color = MonAviBrand.primary, modifier = Modifier.iosClickable(onClick = onClick))
}
