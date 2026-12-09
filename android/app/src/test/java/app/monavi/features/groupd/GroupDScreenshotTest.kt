package app.monavi.features.groupd

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import app.monavi.core.AppCountry
import app.monavi.core.FinancialSnapshot
import app.monavi.core.InMemoryKeyValueStore
import app.monavi.core.MonAviCalendar
import app.monavi.core.MonAviStores
import app.monavi.core.levels.HabitEngine
import app.monavi.core.plan.FinancialPlan
import app.monavi.core.savings.SavingsChallenge
import app.monavi.core.savings.SavingsChallengeState
import app.monavi.data.model.AIInsight
import app.monavi.data.model.DebtPayoffStrategy
import app.monavi.data.model.InsightKind
import app.monavi.data.model.MovementType
import app.monavi.data.model.SavingsContribution
import app.monavi.features.debts.AddDebtContent
import app.monavi.features.debts.AddDebtForm
import app.monavi.features.debts.CreditCardFieldsDraft
import app.monavi.features.debts.DebtsContent
import app.monavi.features.debts.DebtsUiState
import app.monavi.features.debts.QuickDebtPaymentContent
import app.monavi.features.groupd.GroupDFixtures.USER
import app.monavi.features.groupd.GroupDFixtures.expense
import app.monavi.features.groupd.GroupDFixtures.goal
import app.monavi.features.insights.AIConsentSheet
import app.monavi.features.insights.FinancialHealthContent
import app.monavi.features.insights.FinancialPlanContent
import app.monavi.features.insights.InsightsContent
import app.monavi.features.insights.InsightsUiState
import app.monavi.features.insights.SpendingInsightsContent
import app.monavi.features.insights.SpendingInsightsMath
import app.monavi.features.insights.SpendingPeriod
import app.monavi.features.levels.LevelsContent
import app.monavi.features.savings.AddSavingsGoalContent
import app.monavi.features.savings.ContributeToGoalContent
import app.monavi.features.savings.QuickSavingsContributionContent
import app.monavi.features.savings.SavingsChallengesContent
import app.monavi.features.savings.SavingsChallengesUiState
import app.monavi.features.savings.SavingsGoalDraft
import app.monavi.features.savings.SavingsGoalsContent
import app.monavi.features.savings.SavingsGoalsUiState
import app.monavi.ui.main.MainShell
import app.monavi.ui.theme.MonAviTheme
import com.github.takahirom.roborazzi.captureRoboImage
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
import java.time.ZoneId

/**
 * Capturas de Deudas, Ahorro, Análisis y Niveles (grupo D) a 393x852 dp, con datos falsos y
 * sin Supabase. `./gradlew :app:recordRoborazziDebug` → PNG en android/screenshots-d/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class GroupDScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File =
        System.getProperty("roborazzi.output.dir")?.let { File(it).parentFile?.resolve("screenshots-d") } ?: File("../screenshots-d")

    private val now: Instant = Instant.parse("2026-12-09T15:00:00Z")
    private val today: LocalDate = LocalDate.of(2026, 12, 9)

    @Before
    fun setUp() {
        MonAviStores.standard = InMemoryKeyValueStore()
        MonAviStores.shared = InMemoryKeyValueStore()
        AppCountry.current = AppCountry.PANAMA
    }

    private fun shot(name: String, dark: Boolean = false, scrollTo: String? = null, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent { MonAviTheme(darkTheme = dark) { content() } }
        compose.mainClock.advanceTimeBy(1200)
        if (scrollTo != null) {
            // Desplazamiento determinista: performScrollToNode se queda en bucle con el reloj pausado.
            val target = compose.onAllNodes(hasText(scrollTo), useUnmergedTree = true).fetchSemanticsNodes().first()
            val topPx = 110f * compose.activity.resources.displayMetrics.density
            val dy = target.positionInRoot.y - topPx
            compose.mainClock.autoAdvance = true
            compose.onAllNodes(hasScrollAction()).onFirstScrollable().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, dy) }
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            compose.mainClock.advanceTimeBy(600)
        }
        compose.onRoot().captureRoboImage(File(outDir, "$name.png").path)
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.onFirstScrollable() = this[0]

    /** La hoja de iOS (`.sheet`) sobre la pantalla atenuada. */
    @Composable
    private fun Sheet(content: @Composable () -> Unit) {
        Box(Modifier.fillMaxSize().background(Color(0xFF4A4A4A))) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(top = 54.dp)
                    .clip(RoundedCornerShape(topStart = 38.dp, topEnd = 38.dp))
                    .background(MonAviTheme.colors.systemGroupedBackground),
            ) { content() }
        }
    }

    // ---------- Deudas ----------

    private val debtsState = DebtsUiState(debts = GroupDFixtures.debts, strategy = DebtPayoffStrategy.AVALANCHE, now = now)

    @Test fun debts_1_top() = shot("d01_deudas_1_arriba") { DebtsContent(debtsState, onBack = {}) }

    @Test fun debts_2_list() = shot("d02_deudas_2_lista", scrollTo = "Tarjeta Banco General") { DebtsContent(debtsState, onBack = {}) }

    @Test fun debts_3_extra() = shot("d03_deudas_3_simulador_extra") {
        DebtsContent(debtsState.copy(extra = BigDecimal(50), strategy = DebtPayoffStrategy.SNOWBALL), onBack = {})
    }

    @Test fun debts_4_empty() = shot("d04_deudas_vacio") { DebtsContent(DebtsUiState(now = now), onBack = {}) }

    @Test fun debts_5_dark() = shot("d05_deudas_oscuro", dark = true) { DebtsContent(debtsState, onBack = {}) }

    @Test fun debts_6_add() = shot("d06_nueva_deuda") {
        Sheet {
            AddDebtContent(
                title = "Nueva deuda",
                form = AddDebtForm(
                    creditor = "Tarjeta Banco General",
                    card = CreditCardFieldsDraft(limitText = "3000", usedText = "1240.50", rateText = "30", minimumText = "62", hasPaymentDay = true, paymentDay = 15),
                    isOverdue = false,
                ),
                onChange = {}, isSaving = false, errorMessage = null, onCancel = {}, onSave = {},
            )
        }
    }

    @Test fun debts_7_add_bottom() = shot("d07_nueva_deuda_2", scrollTo = "Está en mora / atrasada") {
        Sheet {
            AddDebtContent(
                title = "Editar deuda",
                form = AddDebtForm.from(GroupDFixtures.debts[0]),
                onChange = {}, isSaving = false, errorMessage = null, onCancel = {}, onSave = {},
            )
        }
    }

    @Test fun debts_8_quick_payment() = shot("d08_pagar_tarjeta") {
        Sheet {
            QuickDebtPaymentContent(
                debts = GroupDFixtures.debts,
                isLoading = false,
                accounts = GroupDFixtures.accounts.take(2),
                selectedDebtId = "d1",
                onSelectDebt = {},
                selectedAccountId = "a1",
                onSelectAccount = {},
                amountText = "40",
                onAmountChange = {},
                isSaving = false,
                errorMessage = null,
                onCancel = {},
                onSave = {},
            )
        }
    }

    @Test fun debts_9_quick_payment_empty() = shot("d09_pago_deuda_sin_deudas") {
        Sheet {
            QuickDebtPaymentContent(
                debts = emptyList(), isLoading = false, accounts = emptyList(), selectedDebtId = null, onSelectDebt = {},
                selectedAccountId = null, onSelectAccount = {}, amountText = "", onAmountChange = {}, isSaving = false,
                errorMessage = null, onCancel = {}, onSave = {},
            )
        }
    }

    // ---------- Metas de ahorro ----------

    private val goals = listOf(
        goal("g0", "Fondo de emergencia", "🛟", "1000", "620", "2027-03-31"),
        goal("g1", "Carro nuevo", "🚗", "8000", "2350", "2028-06-30", accountId = "a2"),
        goal("g2", "Viaje a Boquete", "🏖️", "600", "600", "2027-02-14"),
        goal("g3", "TV", "📺", "450", "120", "2026-11-30"),
    )

    private val goalsState = SavingsGoalsUiState(
        goals = goals,
        payYourselfFirst = true,
        roundUp = true,
        roundUpGoalId = "",
        pendingRoundUp = BigDecimal("3.40"),
        captions = mapOf("g0" to "Escalón 2 de 4 · 1 mes de gastos"),
        now = now,
    )

    @Test fun savings_1_top() = shot("d10_metas_1_arriba") { SavingsGoalsContent(goalsState, onBack = {}) }

    @Test fun savings_2_auto() = shot("d11_metas_2_ahorro_automatico", scrollTo = "AHORRO AUTOMÁTICO") { SavingsGoalsContent(goalsState, onBack = {}) }

    @Test fun savings_3_empty() = shot("d12_metas_vacio") { SavingsGoalsContent(SavingsGoalsUiState(now = now), onBack = {}) }

    @Test fun savings_4_dark() = shot("d13_metas_oscuro", dark = true) { SavingsGoalsContent(goalsState, onBack = {}) }

    @Test fun savings_5_add() = shot("d14_nueva_meta") {
        Sheet {
            val draft = SavingsGoalDraft(emoji = "🚗", name = "Carro nuevo", targetAmountText = "8000", targetDate = LocalDate.of(2028, 6, 30), accountId = "a2")
            AddSavingsGoalContent(
                title = "Nueva meta de ahorro",
                draft = draft,
                onChange = {},
                accounts = GroupDFixtures.accounts.take(2),
                monthly = draft.monthlyContributionNeeded(BigDecimal.ZERO, today),
                warning = "Con lo que te queda libre, lo realista es $150 al mes: llegas en marzo de 2031.",
                isSaving = false,
                errorMessage = null,
                onCancel = {},
                onSave = {},
                today = today,
            )
        }
    }

    @Test fun savings_6_contribute() = shot("d15_agregar_aporte") {
        Sheet {
            ContributeToGoalContent(goals[1], withdraw = false, onWithdrawChange = {}, amountText = "50", onAmountChange = {}, canSave = true, errorMessage = null, onCancel = {}, onSave = {})
        }
    }

    @Test fun savings_7_withdraw() = shot("d16_retirar") {
        Sheet {
            ContributeToGoalContent(
                goals[1], withdraw = true, onWithdrawChange = {}, amountText = "5000", onAmountChange = {}, canSave = true,
                errorMessage = "No puedes retirar más de lo que tienes ahorrado en esta meta.", onCancel = {}, onSave = {},
            )
        }
    }

    @Test fun savings_8_quick() = shot("d17_aportar_a_meta") {
        Sheet {
            QuickSavingsContributionContent(
                openGoals = goals.filter { !it.isAchieved }, isLoading = false, selectedGoalId = "g0", onSelectGoal = {},
                amountText = "25", onAmountChange = {}, isSaving = false, errorMessage = null, onCancel = {}, onSave = {},
            )
        }
    }

    @Test fun savings_9_quick_empty() = shot("d18_aportar_a_meta_sin_metas") {
        Sheet {
            QuickSavingsContributionContent(
                openGoals = emptyList(), isLoading = false, selectedGoalId = null, onSelectGoal = {},
                amountText = "", onAmountChange = {}, isSaving = false, errorMessage = null, onCancel = {}, onSave = {},
            )
        }
    }

    private val challenges = SavingsChallengesUiState(
        state = SavingsChallengeState(
            started = mapOf(
                SavingsChallenge.WEEKS52 to Instant.parse("2026-11-02T15:00:00Z").toEpochMilli(),
                SavingsChallenge.NO_DELIVERY30 to Instant.parse("2026-11-20T15:00:00Z").toEpochMilli(),
            ),
            weeks = (1..5).associateWith { Instant.parse("2026-11-02T15:00:00Z").plusSeconds(it * 7L * 86_400).toEpochMilli() },
        ),
        now = now,
    )

    @Test fun challenges_1() = shot("d19_retos_1") { SavingsChallengesContent(challenges, onBack = {}) }

    // Solo "Fin de semana sin gastos" activo: 2 fines de semana limpios y uno con gasto (sábado 21 nov).
    @Test fun challenges_2() = shot("d20_retos_2", dark = true) {
        SavingsChallengesContent(
            SavingsChallengesUiState(
                state = SavingsChallengeState(
                    started = mapOf(SavingsChallenge.NO_SPEND_WEEKEND to Instant.parse("2026-11-09T15:00:00Z").toEpochMilli()),
                ),
                expenseDates = listOf(Instant.parse("2026-11-21T18:00:00Z")),
                now = now,
            ),
            onBack = {},
        )
    }

    // ---------- Análisis ----------

    private val insights = listOf(
        AIInsight("i1", USER, InsightKind.SPENDING, "Tu gasto en comida subió", "Este mes llevas $310 en comida, un 25% más que el mes pasado. Cocinar 2 veces más por semana te ahorraría unos $60.", false, now),
        AIInsight("i2", USER, InsightKind.SAVING, "Vas bien con tu fondo", "Ya tienes $620 en tu fondo de emergencia. Con $50 por quincena completas el siguiente escalón en abril.", false, now),
    )

    @Test fun insights_1_tab() = shot("d21_analisis_1") {
        MainShell(selected = 3, onSelect = {}) {
            InsightsContent(InsightsUiState(insights = insights, lastAnswer = "Este mes gastaste $310.40 en comida: $180 en supermercado y $130.40 en restaurantes."))
        }
    }

    @Test fun insights_2_list() = shot("d22_analisis_2", scrollTo = "ANÁLISIS") {
        MainShell(selected = 3, onSelect = {}) { InsightsContent(InsightsUiState(insights = insights, question = "¿Cuánto gasté en transporte?")) }
    }

    @Test fun insights_3_empty() = shot("d23_analisis_vacio") {
        MainShell(selected = 3, onSelect = {}) { InsightsContent(InsightsUiState()) }
    }

    @Test fun insights_4_dark() = shot("d24_analisis_oscuro", dark = true) {
        MainShell(selected = 3, onSelect = {}) { InsightsContent(InsightsUiState(insights = insights)) }
    }

    private val snapshot = FinancialSnapshot(
        monthlyIncome = BigDecimal(1800),
        fixedExpenses = BigDecimal(950),
        debts = listOf(
            FinancialSnapshot.DebtInput("Tarjeta Banco General", BigDecimal("1240.50"), BigDecimal(3000), BigDecimal(62), BigDecimal("2.5")),
            FinancialSnapshot.DebtInput("Préstamo personal", BigDecimal(4800), null, BigDecimal(180), BigDecimal("1.2")),
        ),
        cash = BigDecimal("1520.35"),
        savings = BigDecimal(620),
        firstGoal = "Comprar un carro",
        realIncome = BigDecimal(1850),
        realSpending = BigDecimal(1420),
        realMonths = 3,
    )

    private val plan = FinancialPlan(FinancialPlan.Inputs(snapshot, accountsCount = 3, recentTransactions = 84, trackedDays30 = 12, budgetsCount = 3), AppCountry.PANAMA)

    @Test fun plan_1() = shot("d25_plan_1") { FinancialPlanContent(plan, null, onBack = {}) }

    @Test fun plan_2() = shot("d26_plan_2", scrollTo = "LOS 7 PASOS") { FinancialPlanContent(plan, null, onBack = {}) }

    @Test fun plan_3() = shot("d27_plan_3_listo", scrollTo = "El Método MonAvi es educación financiera general. No es asesoría de inversión ni recomienda productos o entidades.") {
        FinancialPlanContent(plan, null, onBack = {})
    }

    @Test fun plan_loading() = shot("d28_plan_cargando") { FinancialPlanContent(null, null, onBack = {}) }

    @Test fun health_1() = shot("d29_salud_financiera") { FinancialHealthContent(snapshot, "María", null, onBack = {}, animate = false) }

    @Test fun health_error() = shot("d30_salud_financiera_error") {
        FinancialHealthContent(null, "", "No hay conexión a internet.", onBack = {})
    }

    private val spends = SpendingInsightsMath.categorySpends(
        listOf(
            expense("1", "-180", "Comida", Instant.parse("2026-12-02T15:00:00Z")),
            expense("2", "-130.40", "Comida", Instant.parse("2026-12-05T15:00:00Z")),
            expense("3", "-250", "Comida", Instant.parse("2026-11-10T15:00:00Z")),
            expense("4", "-95", "Transporte", Instant.parse("2026-12-03T15:00:00Z")),
            expense("5", "-120", "Transporte", Instant.parse("2026-11-03T15:00:00Z")),
            expense("6", "-64.99", "Entretenimiento", Instant.parse("2026-12-04T15:00:00Z")),
            expense("7", "-42", "Salud", Instant.parse("2026-12-06T15:00:00Z")),
            expense("8", "-38.50", "Compras", Instant.parse("2026-12-07T15:00:00Z")),
        ),
        SpendingPeriod.THIS_MONTH,
        now,
        MonAviCalendar(ZoneId.of("America/Panama")),
    )

    @Test fun spending_1() = shot("d31_gastos_categoria_1") {
        SpendingInsightsContent(SpendingPeriod.THIS_MONTH, {}, spends, isLoading = false, onBack = {})
    }

    @Test fun spending_2() = shot("d32_gastos_categoria_2", scrollTo = "TODAS LAS CATEGORÍAS") {
        SpendingInsightsContent(SpendingPeriod.THIS_MONTH, {}, spends, isLoading = false, onBack = {})
    }

    @Test fun spending_empty() = shot("d33_gastos_categoria_vacio") {
        SpendingInsightsContent(SpendingPeriod.LAST_3_MONTHS, {}, emptyList(), isLoading = false, onBack = {})
    }

    @Test fun consent() = shot("d34_permiso_ia") { Sheet { AIConsentSheet(onAllow = { true }, onDecline = {}, launch = {}) } }

    // ---------- Niveles ----------

    private val progress: HabitEngine.Progress by lazy {
        val calendar = MonAviCalendar(ZoneId.of("America/Panama"))
        val days = (0 until 40).map { now.minusSeconds(it * 86_400L) }
        // Ingresos en octubre y diciembre (noviembre sin ingreso, para mostrar un aporte que "no cuadra").
        val incomes = listOf("2026-10-01T14:00:00Z", "2026-12-01T14:00:00Z").mapIndexed { i, d ->
            expense("in$i", "1500", "Salario", Instant.parse(d), type = MovementType.INGRESO)
        }
        val transactions = days.mapIndexed { i, d -> expense("t$i", "-12", "Comida", d) } + incomes
        val contributions = listOf(
            SavingsContribution("c1", USER, "g0", BigDecimal(50), Instant.parse("2026-10-01T15:00:00Z")),
            SavingsContribution("c2", USER, "g0", BigDecimal(50), Instant.parse("2026-11-25T15:00:00Z")),
            SavingsContribution("c3", USER, "g1", BigDecimal(100), Instant.parse("2026-12-01T15:00:00Z")),
        )
        HabitEngine(calendar, now).progress(HabitEngine.Input(transactions, emptyList(), goals, contributions)).withServerTotals(650, 120)
    }

    @Test fun levels_1() = shot("d35_nivel_1") { LevelsContent(progress, goals.associateBy { it.id }, false, null, onBack = {}) }

    @Test fun levels_2() = shot("d36_nivel_2", scrollTo = "Cómo ganas puntos") { LevelsContent(progress, goals.associateBy { it.id }, false, null, onBack = {}) }

    @Test fun levels_3() = shot("d37_nivel_3", scrollTo = "Tus aportes de ahorro") { LevelsContent(progress, goals.associateBy { it.id }, false, null, onBack = {}) }

    @Test fun levels_4() = shot("d38_nivel_4", dark = true) { LevelsContent(progress, goals.associateBy { it.id }, false, null, onBack = {}) }
}
