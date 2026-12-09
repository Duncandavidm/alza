package app.monavi.features.dashboard

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import app.monavi.core.InMemoryKeyValueStore
import app.monavi.core.MonAviStores
import app.monavi.core.PrimaryAccount
import app.monavi.core.voice.VoiceAnswer
import app.monavi.data.model.AccountType
import app.monavi.data.model.IncomeStatus
import app.monavi.data.model.MovementType
import app.monavi.data.model.TransactionCategory
import app.monavi.data.model.WelcomeMissionStatus
import app.monavi.core.DaySummary
import app.monavi.features.settings.GlassTextButton
import app.monavi.features.settings.SheetNavBar
import app.monavi.ui.theme.MonAviTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Capturas de Hoy (grupo B) a 393x852 dp, con datos falsos y sin Supabase.
 * `./gradlew :app:recordRoborazziDebug --tests '*DashboardScreenshotTest*'` → android/screenshots-b/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class DashboardScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File =
        System.getProperty("roborazzi.output.dir")?.let { File(it).parentFile?.resolve("screenshots-b") } ?: File("../screenshots-b")

    private lateinit var store: InMemoryKeyValueStore
    private val now: Instant = Instant.now().truncatedTo(ChronoUnit.HOURS)

    @Before
    fun setUp() {
        store = InMemoryKeyValueStore()
        MonAviStores.standard = store
        PrimaryAccount.store = store
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun shot(name: String, dark: Boolean = false, scrollTo: String? = null, screen: Boolean = false, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        // Sin la barra de título de la actividad de prueba (sale en las capturas de pantalla completa).
        compose.runOnUiThread { compose.activity.actionBar?.hide() }
        compose.setContent {
            CompositionLocalProvider(LocalDashboardUserId provides USER) {
                MonAviTheme(darkTheme = dark) { content() }
            }
        }
        compose.mainClock.advanceTimeBy(800)
        if (scrollTo != null) {
            val target = compose.onAllNodes(hasText(scrollTo), useUnmergedTree = true).fetchSemanticsNodes().first()
            val topPx = 120f * compose.activity.resources.displayMetrics.density
            val dy = target.positionInRoot.y - topPx
            compose.mainClock.autoAdvance = true
            compose.onAllNodes(hasScrollAction()).fetchSemanticsNodes()
            compose.onNode(hasScrollAction() and androidx.compose.ui.test.hasAnyDescendant(hasText(scrollTo))).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, dy) }
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            compose.mainClock.advanceTimeBy(600)
        }
        val file = File(outDir, "$name.png").path
        if (screen) captureScreenRoboImage(file) else compose.onRoot().captureRoboImage(file)
    }

    // ---- Datos

    private fun fullModel(): DayJournalModel {
        val backend = FakeDashboardBackend()
        val model = DayJournalModel(backend, store, clock = { now })
        model.accounts = listOf(
            account("a1", "Banco General", balance = "1240.50"),
            account("a2", "Efectivo", AccountType.CASH, balance = "85"),
            account("s1", "Ahorros", AccountType.SAVINGS, balance = "3000"),
            account("c1", "Visa Oro", AccountType.CREDIT_CARD, balance = "-350", debtId = "d1"),
        )
        model.debts = listOf(debt("d1", "Visa Oro", "350", limit = "1500"))
        model.transactions = listOf(
            tx("t1", "-12.50", category = TransactionCategory.FOOD.raw, description = "Almuerzo", at = now.minus(1, ChronoUnit.HOURS)),
            tx("t2", "-4.75", category = TransactionCategory.TRANSPORT.raw, description = "Taxi", at = now.minus(3, ChronoUnit.HOURS)),
            tx("t3", "120", type = MovementType.INGRESO, category = TransactionCategory.INCOME.raw, description = "Venta de tortas", at = now.minus(5, ChronoUnit.HOURS)),
            tx("t4", "-38.20", category = TransactionCategory.GROCERIES.raw, description = "Súper Rey", at = now.minus(6, ChronoUnit.HOURS), cufe = "CUFE1"),
        )
        model.pointsByTransaction = mapOf("t4" to 38)
        model.budgets = listOf(
            budget("b1", TransactionCategory.FOOD.raw, "150", "92"),
            budget("b2", TransactionCategory.GROCERIES.raw, "300", "318"),
            budget("b3", TransactionCategory.TRANSPORT.raw, "80", "30"),
            budget("b4", TransactionCategory.GOING_OUT.raw, "60", "15"),
        )
        model.savingsGoals = listOf(goal("g1", "Viaje a Boquete", "🏔️", "800", "320"), goal("g2", "Fondo de emergencia", "🛟", "1500", "600"))
        val today = LocalDate.now()
        model.recurring = listOf(recurring("r1", "Netflix", "9.99", today.dayOfMonth))
        model.pendingBills = listOf(bill("p1", "Luz", "45.30", today.plusDays(3).toString()))
        model.activeGiftsCount = 1
        return model
    }

    private fun emptyModel(): DayJournalModel {
        val model = DayJournalModel(FakeDashboardBackend(), store, clock = { now })
        model.accounts = listOf(account("a1", "Cuenta principal", balance = "0"))
        model.welcomeMission = WelcomeMissionStatus(enabled = true, expenses = 1, invoice = false, budget = false, claimed = false, reward = "$2", cashbackCents = 200)
        return model
    }

    @Composable
    private fun Hoy(model: DayJournalModel, ui: HoyUiState = HoyUiState().apply { didLoadBudgets = true }) {
        DayJournalContent(model, ui, HoyActions())
    }

    /** Hoja de iOS (large) sobre la pantalla atenuada. */
    @Composable
    private fun SheetFrame(content: @Composable ColumnScope.() -> Unit) {
        Box(Modifier.fillMaxSize().background(Color(0xFF7A7A7E))) {
            Column(
                Modifier
                    .padding(top = 54.dp)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(topStart = 38.dp, topEnd = 38.dp))
                    .background(MonAviTheme.colors.systemGroupedBackground),
                content = content,
            )
        }
    }

    // ---- Hoy

    @Test fun hoy_1_arriba() = shot("b01_hoy_1_arriba") { Hoy(fullModel()) }

    @Test fun hoy_2_presupuestos() = shot("b02_hoy_2_presupuestos", scrollTo = "Tus presupuestos del mes") { Hoy(fullModel()) }

    @Test fun hoy_3_movimientos() = shot("b03_hoy_3_movimientos", scrollTo = "Almuerzo") { Hoy(fullModel()) }

    @Test fun hoy_oscuro() = shot("b04_hoy_oscuro", dark = true) { Hoy(fullModel()) }

    @Test fun hoy_nuevo() = shot("b05_hoy_nuevo_mision") {
        Hoy(emptyModel().apply {
            incomeStatus = null
        })
    }

    @Test fun hoy_avisos() = shot("b06_hoy_avisos") {
        val model = fullModel()
        model.accounts = listOf(account("a1", "Banco General", balance = "-42"), account("a2", "Efectivo", AccountType.CASH, balance = "85"), account("s1", "Ahorros", AccountType.SAVINGS, balance = "3000", availableOn = LocalDate.now().toString()))
        model.suggestedPrimaryId = "a2"
        model.incomeStatus = IncomeStatus(cap = BigDecimal("1000"), income30d = BigDecimal("1500"), inReview = false)
        Hoy(model)
    }

    @Test fun hoy_otro_dia_buscar() = shot("b07_hoy_buscar") {
        val model = fullModel()
        model.selectedDate = now.minus(2, ChronoUnit.DAYS)
        model.searchQuery = "súper"
        model.searchResults = listOf(model.transactions[3])
        Hoy(model, HoyUiState().apply { isSearching = true })
    }

    // ---- Anotar movimiento

    private fun quickState(type: MovementType = MovementType.GASTO, amount: String = "12.50", description: String = "Almuerzo", category: TransactionCategory? = TransactionCategory.FOOD): QuickAddState {
        val model = fullModel()
        return QuickAddState(model, initialType = type, store = store).apply {
            budgets = model.budgets
            amountText = amount
            this.description = description
            category?.let { selectCategory(CategoryChoice.BuiltIn(it)) }
        }
    }

    @Test fun anotar_gasto() = shot("b10_anotar_gasto") {
        SheetFrame { QuickAddContent(quickState(), isEditing = false, onCancel = {}, onSave = {}, onShowAllCategories = {}, onVoice = {}) }
    }

    @Test fun anotar_vacio() = shot("b11_anotar_vacio") {
        SheetFrame { QuickAddContent(quickState(amount = "", description = "", category = null), isEditing = false, onCancel = {}, onSave = {}, onShowAllCategories = {}, onVoice = {}) }
    }

    @Test fun anotar_sin_dinero() = shot("b12_anotar_sin_dinero") {
        val state = quickState(amount = "1300", description = "Laptop", category = TransactionCategory.SHOPPING)
        SheetFrame { QuickAddContent(state, isEditing = false, onCancel = {}, onSave = {}, onShowAllCategories = {}, onVoice = {}) }
    }

    @Test fun anotar_ingreso() = shot("b13_anotar_ingreso") {
        SheetFrame { QuickAddContent(quickState(MovementType.INGRESO, "250", "Venta", TransactionCategory.INCOME), isEditing = false, onCancel = {}, onSave = {}, onShowAllCategories = {}, onVoice = {}) }
    }

    @Test fun anotar_editar_factura() = shot("b14_editar_factura") {
        val model = fullModel()
        val state = QuickAddState(model, existing = model.transactions[3], store = store)
        SheetFrame { QuickAddContent(state, isEditing = true, onCancel = {}, onSave = {}, onShowAllCategories = {}, onVoice = {}) }
    }

    @Test fun anotar_sin_dinero_opciones() = shot("b15_sin_dinero_opciones", screen = true) {
        val state = quickState(amount = "1300", description = "Laptop", category = TransactionCategory.SHOPPING)
        SheetFrame { QuickAddContent(state, isEditing = false, onCancel = {}, onSave = {}, onShowAllCategories = {}, onVoice = {}) }
        ActionSheet(
            title = "Esta cuenta no tiene ese dinero",
            message = state.noMoneyMessage,
            actions = state.alternativeAccounts.take(3).map { DialogButton("Lo pagué con ${it.name}") {} } + listOf(
                DialogButton("Primero anoto el ingreso") {},
                DialogButton("Guardar igual", destructive = true) {},
            ),
            onDismissRequest = {},
        )
    }

    @Test fun categorias() = shot("b16_categorias") {
        SheetFrame { CategoryPickerContent(TransactionCategory.FOOD, TransactionCategory.entries, "", {}, {}, {}) }
    }

    @Test fun primera_factura() = shot("b17_primera_factura") {
        Box(Modifier.fillMaxSize().background(Color(0xFF7A7A7E))) {
            Column(
                Modifier.align(androidx.compose.ui.Alignment.BottomCenter).fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 38.dp, topEnd = 38.dp))
                    .background(MonAviTheme.colors.systemGroupedBackground),
            ) { FirstInvoiceOfferContent({}, {}) }
        }
    }

    // ---- Voz

    @Test fun voz_escuchando() = shot("b20_voz_escuchando") {
        SheetFrame {
            VoiceListeningView(ListeningState(true, false, false, "Gasté doce dólares en el almuerzo", null, null), {}, {}, {}, {})
        }
    }

    @Test fun voz_error() = shot("b21_voz_error") {
        SheetFrame {
            VoiceListeningView(ListeningState(false, false, false, "", VoiceError.EmptyTranscript.message, null), {}, {}, {}, {})
        }
    }

    @Test fun voz_respuesta() = shot("b22_voz_respuesta") {
        val answer = VoiceAnswer(
            question = "¿Cuánto gasté en súper este mes?",
            answer = "Este mes llevas $318.00 en súper, un poco más que tu presupuesto.",
            total = BigDecimal("318"),
            breakdown = listOf(VoiceAnswer.CategoryTotal(TransactionCategory.GROCERIES.raw, BigDecimal("318"))),
        )
        SheetFrame { VoiceListeningView(ListeningState(false, false, false, "", null, answer), {}, {}, {}, {}) }
    }

    // ---- Cuentas

    private fun accountsModel() = AccountsModel(FakeDashboardBackend()).apply {
        val m = fullModel()
        accounts = m.accounts + account("l1", "Préstamo auto", AccountType.LOAN, balance = "4200")
        recentTransactions = m.transactions
    }

    @Test fun cuentas() = shot("b30_cuentas") {
        AccountsContent(accountsModel(), "", {}, onBack = {}, onOpen = {}, onAddAccount = {}, onAddTransaction = {})
    }

    @Test fun cuenta_detalle() = shot("b31_cuenta_detalle") {
        val m = fullModel()
        val state = AccountDetailState(m.accounts[0]).apply { history = m.transactions; isLoadingHistory = false }
        AccountDetailContent(state, onBack = {}, actions = AccountDetailActions())
    }

    @Test fun agregar_tarjeta() = shot("b32_agregar_tarjeta") {
        SheetFrame {
            SheetNavBar("Nueva cuenta", leading = { GlassTextButton("Cancelar", {}) }, trailing = { GlassTextButton("Guardar", {}, prominent = true) })
            AddAccountForm(
                "Visa Oro", {}, AccountType.CREDIT_CARD, {}, "", {},
                CardDraft(limitText = "1500", usedText = "350", rateText = "24", hasPaymentDay = true, paymentDay = 30), {},
                false, {}, LocalDate.now(), {}, null,
            )
        }
    }

    @Test fun pasar_dinero() = shot("b33_pasar_dinero") {
        val accounts = fullModel().accounts
        SheetFrame {
            SheetNavBar("Pasar a otra cuenta", leading = { GlassTextButton("Cancelar", {}) }, trailing = { GlassTextButton("Pasar", {}, prominent = true) })
            TransferForm(accounts, accounts[2], accounts[0], {}, {}, "500", {}, BigDecimal("500"), null)
        }
    }

    @Test fun pagar_tarjeta() = shot("b34_pagar_tarjeta") {
        val m = fullModel()
        SheetFrame {
            FittedSheetNavBar("Pagar tarjeta", leading = { GlassTextButton("Cancelar", {}) }, trailing = { GlassTextButton("Registrar pago", {}, prominent = true) })
            CardPaymentForm(m.debts, m.debts[0], {}, m.accounts.filter { !it.type.isLiability }, "a1", {}, "350", {}, BigDecimal("350"), false, null)
        }
    }

    // ---- Cerrar el día y avisos

    @Test fun resumen_dia() = shot("b40_resumen_dia") {
        SheetFrame { DayCloseSummaryContent(DayCloseSummary(BigDecimal("120"), BigDecimal("55.45"), DaySummary.Mood.GOOD), {}) }
    }

    @Test fun resumen_ayer() = shot("b41_resumen_ayer") {
        SheetFrame {
            DayCloseSummaryContent(DayCloseSummary(BigDecimal("0"), BigDecimal("23"), DaySummary.Mood.SLOW, "Así estuvo tu día de ayer", "Martes 8 de diciembre"), {})
        }
    }

    @Test fun pagate_primero() = shot("b42_pagate_primero", screen = true) {
        Hoy(fullModel())
        val offer = PayYourselfFirstOffer(USER, goal("g2", "Fondo de emergencia", "🛟", "1500", "600"), BigDecimal("50"), BigDecimal("500"))
        PayYourselfFirstAlert(offer, SavingsAutomationCenter(FakeDashboardBackend(), store).message(offer), {}, {}, {})
    }
}
