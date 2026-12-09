package app.monavi.ui.screenshots

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.monavi.features.insights.InsightsScreen
import app.monavi.ui.components.AmountKeypad
import app.monavi.ui.components.AppCountries
import app.monavi.ui.components.AuthHeaderShape
import app.monavi.ui.components.BrandLoadingView
import app.monavi.ui.components.BudgetBarItem
import app.monavi.ui.components.BudgetCandyBarRow
import app.monavi.ui.components.BudgetChipStatus
import app.monavi.ui.components.BudgetProgressChip
import app.monavi.ui.components.Card
import app.monavi.ui.components.CategoryIcon
import app.monavi.ui.components.CelebrationEvent
import app.monavi.ui.components.CelebrationOverlay
import app.monavi.ui.components.CountryPicker
import app.monavi.ui.components.GiftCouponCard
import app.monavi.ui.components.GiftsTodayCard
import app.monavi.ui.components.GroupedSection
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.IosProgressBar
import app.monavi.ui.components.IosSwitch
import app.monavi.ui.components.LargeNavigationTitle
import app.monavi.ui.components.ListRow
import app.monavi.ui.components.MarqueeChip
import app.monavi.ui.components.MarqueeRow
import app.monavi.ui.components.MonAviButton
import app.monavi.ui.components.MonAviButtonSize
import app.monavi.ui.components.MonAviButtonStyle
import app.monavi.ui.components.MonAviCatLoader
import app.monavi.ui.components.MoneyRainView
import app.monavi.ui.components.MovementSavingOverlay
import app.monavi.ui.components.MovementTypeOption
import app.monavi.ui.components.MovementTypePicker
import app.monavi.ui.components.RedemptionStatusBadge
import app.monavi.ui.components.RedemptionStatusUi
import app.monavi.ui.components.RevealablePasswordField
import app.monavi.ui.components.RewardBalancesHeader
import app.monavi.ui.components.RewardCurrencyBadge
import app.monavi.ui.components.RewardCurrencyUi
import app.monavi.ui.components.RewardPointsPill
import app.monavi.ui.components.RewardProgressBar
import app.monavi.ui.components.TabBarStyle
import app.monavi.ui.components.TrialLockedBanner
import app.monavi.ui.components.TrialUnlockText
import app.monavi.ui.main.MainShell
import app.monavi.ui.theme.BudgetColorPalette
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.bold
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.random.Random

/**
 * Capturas del sistema de diseño (tamaño de pantalla de un iPhone 15/16: 393x852 pt).
 * `./gradlew :app:recordRoborazziDebug` → PNG en android/screenshots-ui/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class DesignSystemScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String, advanceMs: Long = 0, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent { MonAviTheme(darkTheme = dark) { content() } }
        compose.mainClock.advanceTimeBy(advanceMs + 16)
        val dir = File(System.getProperty("roborazzi.output.dir") ?: "../screenshots-ui")
        compose.onRoot().captureRoboImage(File(dir, "$name.png").path)
    }

    // ---------- Tema ----------

    @Test fun theme_light() = shot("01_tema_claro") { ThemeSheet() }

    @Test fun theme_dark() = shot("02_tema_oscuro", dark = true) { ThemeSheet() }

    // ---------- Barra de pestañas ----------

    @Test fun tabs_glass_light() = shot("10_pestanas_ios26_claro", advanceMs = 500) {
        MainShell(selected = 3, onSelect = {}) { InsightsScreen() }
    }

    @Test fun tabs_glass_dark() = shot("11_pestanas_ios26_oscuro", advanceMs = 500, dark = true) {
        MainShell(selected = 0, onSelect = {}) { FakeTodayContent() }
    }

    @Test fun tabs_classic_light() = shot("12_pestanas_clasica_claro", advanceMs = 500) {
        MainShell(selected = 1, onSelect = {}, tabBarStyle = TabBarStyle.Classic) { FakeTodayContent() }
    }

    // ---------- Pantallas de marca ----------

    @Test fun brand_loading() = shot("20_carga_marca", advanceMs = 1200) { BrandLoadingView() }

    @Test fun celebration() = shot("21_celebracion", advanceMs = 1800) {
        CelebrationOverlay(
            CelebrationEvent("🏆", "¡Meta cumplida!", "Ahorraste para tu viaje. ¡Sigue así!"),
            onDismiss = {},
            playFeedback = false,
        )
    }

    @Test fun saving_income() = shot("22_guardando_ingreso", advanceMs = 2000) {
        Box(Modifier.fillMaxSize().background(MonAviTheme.colors.systemGroupedBackground)) {
            MovementSavingOverlay(true, "💵", "Pago de cliente", "$1,250.00", "Ingreso")
        }
    }

    @Test fun saving_expense() = shot("23_guardando_gasto", advanceMs = 700) {
        Box(Modifier.fillMaxSize().background(MonAviTheme.colors.systemGroupedBackground)) {
            MovementSavingOverlay(false, "🍔", "", "$12.50", "Gasto")
        }
    }

    @Test fun money_rain() = shot("24_lluvia_billetes", advanceMs = 1100) {
        Box(Modifier.fillMaxSize().background(MonAviTheme.colors.systemGroupedBackground)) {
            MoneyRainView(onFinish = {}, random = Random(7))
        }
    }

    @Test fun cat_and_auth() = shot("25_gato_y_auth", advanceMs = 300) {
        Column(Modifier.fillMaxSize().background(MonAviTheme.colors.systemBackground)) {
            Box(Modifier.fillMaxWidth().height(260.dp).background(MonAviBrand.headerGradient, AuthHeaderShape)) {
                Text(
                    "MonAvi",
                    style = MonAviTheme.type.largeTitle.rounded().weight(FontWeight.ExtraBold),
                    color = Color.White,
                    modifier = Modifier.padding(24.dp).statusBarsPadding(),
                )
            }
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                RevealablePasswordField("Contraseña", "", {})
                RevealablePasswordField("Contraseña", "secreta", {})
            }
            MonAviCatLoader("Pensando tu respuesta…", size = 200.dp)
        }
    }

    // ---------- Componentes ----------

    @Test fun components_inputs() = shot("30_componentes_entrada", advanceMs = 300) { InputsSheet() }

    @Test fun components_budgets() = shot("31_componentes_presupuesto", advanceMs = 300) { BudgetsSheet() }

    @Test fun components_rewards() = shot("32_componentes_recompensas", advanceMs = 300) { RewardsSheet() }

    @Test fun components_rewards_dark() = shot("33_componentes_recompensas_oscuro", advanceMs = 300, dark = true) { RewardsSheet() }
}

// ---------------- Hojas de muestra ----------------

@Composable
private fun SheetColumn(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MonAviTheme.colors.systemGroupedBackground)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) { content() }
}

@Composable
private fun ThemeSheet() {
    val c = MonAviTheme.colors
    val t = MonAviTheme.type
    SheetColumn {
        LargeNavigationTitle("Tema")
        Card(Modifier.padding(horizontal = 16.dp)) {
            Text("Marca", style = t.headline.rounded(), color = c.label)
            Spacer(Modifier.height(8.dp))
            Swatches(listOf(MonAviBrand.primary, MonAviBrand.primaryDark, MonAviBrand.darkSurface, MonAviBrand.accentOnDark, MonAviBrand.alert, MonAviBrand.alertOnDark, MonAviBrand.border))
            Spacer(Modifier.height(8.dp))
            Swatches(BudgetColorPalette.swatches)
            Spacer(Modifier.height(8.dp))
            Swatches(listOf(c.systemGreen, c.systemOrange, c.systemRed, c.systemBlue, c.systemGray, c.tertiarySystemFill, c.secondarySystemBackground))
        }
        Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(80.dp).background(MonAviBrand.headerGradient, MonAviShapes.heroCard)) {
            Text("headerGradient", style = t.headline.rounded(), color = MonAviBrand.onDarkSurface, modifier = Modifier.align(Alignment.Center))
        }
        Card(Modifier.padding(horizontal = 16.dp)) {
            Text("Large Title", style = t.largeTitle.bold(), color = c.label)
            Text("Título rounded $1,234.56", style = t.title.rounded().bold(), color = c.label)
            Text("Title 2 bold rounded", style = t.title2.rounded().bold(), color = c.label)
            Text("Title 3 bold rounded", style = t.title3.rounded().bold(), color = c.label)
            Text("Headline · Movimientos de hoy", style = t.headline, color = c.label)
            Text("Body · Anota tus gastos del día", style = t.body, color = c.label)
            Text("Subheadline · secundario", style = t.subheadline, color = c.secondaryLabel)
            Text("Footnote · 13 pt", style = t.footnote, color = c.secondaryLabel)
            Text("Caption · 12 pt", style = t.caption, color = c.secondaryLabel)
            Text("Caption 2 · 11 pt", style = t.caption2, color = c.tertiaryLabel)
        }
    }
}

@Composable
private fun Swatches(colors: List<Color>) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        colors.forEach { Box(Modifier.size(36.dp).background(it, MonAviShapes.sm)) }
    }
}

@Composable
private fun FakeTodayContent() {
    val c = MonAviTheme.colors
    Column(Modifier.fillMaxSize().background(c.systemGroupedBackground).statusBarsPadding()) {
        LargeNavigationTitle("Hoy")
        Card(Modifier.padding(horizontal = 16.dp)) {
            Text("Gastaste hoy", style = MonAviTheme.type.subheadline, color = c.secondaryLabel)
            Text("$42.75", style = MonAviTheme.type.largeTitle.rounded().bold(), color = c.label)
        }
        Spacer(Modifier.height(14.dp))
        GroupedSection(header = "Movimientos de hoy") {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CategoryIcon("🍔", Color(0xFFF4A07A))
                Spacer(Modifier.size(12.dp))
                Text("Almuerzo", style = MonAviTheme.type.body, color = c.label, modifier = Modifier.weight(1f))
                Text("-$12.50", style = MonAviTheme.type.body.weight(FontWeight.SemiBold), color = c.label)
            }
            RowSeparator(inset = 64.dp)
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CategoryIcon("🚕", Color(0xFFB8C9F2))
                Spacer(Modifier.size(12.dp))
                Text("Taxi", style = MonAviTheme.type.body, color = c.label, modifier = Modifier.weight(1f))
                Text("-$6.25", style = MonAviTheme.type.body.weight(FontWeight.SemiBold), color = c.label)
            }
        }
    }
}

@Composable
private fun InputsSheet() {
    val types = listOf(
        MovementTypeOption("gasto", "🛒", "Gasto", Color(0xFFB5453A)),
        MovementTypeOption("ingreso", "💵", "Ingreso", MonAviBrand.primary),
        MovementTypeOption("transferencia", "🔁", "Transferencia", Color(0xFF007AFF)),
    )
    val moreTypes = types + listOf(
        MovementTypeOption("proveedor", "🏪", "Pago a proveedor", Color(0xFFFF9500)),
        MovementTypeOption("inversion", "📈", "Inversión", Color(0xFFAF52DE)),
    )
    SheetColumn {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MovementTypePicker(types, "gasto", {}, compact = true)
            MovementTypePicker(moreTypes, "ingreso", {}, compact = true)
            MovementTypePicker(moreTypes, "proveedor", {})
            Card {
                Text("$125.5", style = MonAviTheme.type.largeTitle.rounded().bold(), color = MonAviTheme.colors.label, modifier = Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(8.dp))
                AmountKeypad(text = "125.5", onTextChange = {}, isInflow = false, onToggleSign = {})
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                MonAviButton("Guardar", {}, size = MonAviButtonSize.Regular)
                MonAviButton("Cancelar", {}, style = MonAviButtonStyle.Bordered)
                MonAviButton("Omitir", {}, style = MonAviButtonStyle.Borderless)
                IosSwitch(checked = true, onCheckedChange = {})
                IosSwitch(checked = false, onCheckedChange = {})
            }
            MonAviButton("Continuar", {}, size = MonAviButtonSize.Large, fillMaxWidth = true)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                IosActivityIndicator()
                IosProgressBar(0.62f, Modifier.weight(1f))
            }
        }
        GroupedSection(header = "País") {
            CountryPicker(selectedCode = "PA", onSelect = {})
        }
    }
}

@Composable
private fun BudgetsSheet() {
    val items = listOf(
        BudgetBarItem("1", "🍔", 182.0, 0.61, BudgetChipStatus.OnTrack, BudgetColorPalette.swatches[0]),
        BudgetBarItem("2", "🚕", 1240.0, 0.88, BudgetChipStatus.Warning, BudgetColorPalette.swatches[1]),
        BudgetBarItem("3", "🛍️", 530.0, 1.32, BudgetChipStatus.Over, BudgetColorPalette.swatches[2]),
        BudgetBarItem("4", "🏠", 90.0, 0.12, BudgetChipStatus.OnTrack, BudgetColorPalette.swatches[4]),
        BudgetBarItem("5", "🎬", 45.0, 0.3, BudgetChipStatus.OnTrack, BudgetColorPalette.swatches[5]),
    )
    SheetColumn {
        LargeNavigationTitle("Presupuestos")
        Card(Modifier.padding(horizontal = 16.dp)) {
            BudgetCandyBarRow(items, onSelect = {})
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BudgetProgressChip("🍔", "Comida", 0.61, "$182.00", "$300.00", BudgetChipStatus.OnTrack)
            BudgetProgressChip("🛍️", "Compras", 1.2, "$530.00", "$400.00", BudgetChipStatus.Over)
        }
        Box(Modifier.padding(horizontal = 16.dp)) {
            TrialLockedBanner(TrialUnlockText.bannerDetail("12 de enero"))
        }
        GroupedSection(header = "Pregunta lo que sea", footer = "Genera un análisis con IA de tus cuentas y movimientos.") {
            ListRow("Tu plan en 7 pasos", icon = Icons.Filled.Map, showsChevron = true, onClick = {})
            RowSeparator(inset = 52.dp)
            ListRow("Tu salud financiera", icon = Icons.Filled.Favorite, showsChevron = true, onClick = {})
            RowSeparator(inset = 52.dp)
            ListRow("Gastos por categoría", icon = Icons.Filled.PieChart, showsChevron = true, onClick = {})
        }
    }
}

@Composable
private fun RewardsSheet() {
    SheetColumn {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            RewardBalancesHeader(confirmedText = "$5.58", pendingText = "$1.20")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                RewardPointsPill("$1.50")
                RewardCurrencyBadge(RewardCurrencyUi.Cashback)
                RewardCurrencyBadge(RewardCurrencyUi.Puntos)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RedemptionStatusBadge(RedemptionStatusUi.Emitido)
                RedemptionStatusBadge(RedemptionStatusUi.Entregado)
                RedemptionStatusBadge(RedemptionStatusUi.Cancelado)
                RedemptionStatusBadge(RedemptionStatusUi.Vencido)
            }
            Card {
                RewardProgressBar(0.93f, "$5.58", "$6.00", "Te faltan $0.42")
                Spacer(Modifier.height(10.dp))
                RewardProgressBar(1f, "$6.00", "$6.00", null)
            }
            GiftsTodayCard(count = 2, onClick = {})
            GiftCouponCard(
                itemName = "Capuchino mediano",
                merchantName = "Café Unido",
                expiresText = "12 ene 2027",
                giftMessage = "¡Gracias por ordenar tus finanzas!",
            )
        }
        MarqueeRow(
            listOf(
                MarqueeChip("💬", "Pregunta lo que sea sobre tu dinero"),
                MarqueeChip("🧾", "Escanea tus facturas"),
                MarqueeChip("🎯", "Metas de ahorro"),
            ),
        )
        MarqueeRow(listOf(MarqueeChip("📊", "Presupuestos"), MarqueeChip("💸", "Cashback")), reversed = true)
    }
}
