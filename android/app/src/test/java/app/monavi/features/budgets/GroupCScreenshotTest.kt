package app.monavi.features.budgets

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import app.monavi.features.bills.AddBillForm
import app.monavi.features.bills.BillsContent
import app.monavi.features.bills.BillsViewModel
import app.monavi.features.bills.PaymentAdviceContent
import app.monavi.features.recurring.AddRecurringForm
import app.monavi.features.recurring.RecurringContent
import app.monavi.features.recurring.RecurringViewModel
import app.monavi.features.summary.GroupCData
import app.monavi.features.summary.GroupCFixtures
import app.monavi.ui.main.MainShell
import app.monavi.ui.theme.MonAviTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.math.BigDecimal
import java.util.TimeZone

/** Capturas de Presupuestos, Recurrentes y Cuentas por pagar (grupo C) → android/screenshots-c/. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class GroupCScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File =
        System.getProperty("roborazzi.output.dir")?.let { File(it).parentFile?.resolve("screenshots-c") } ?: File("../screenshots-c")

    private fun shot(name: String, dark: Boolean = false, tab: Int? = null, scrollTo: String? = null, content: @Composable () -> Unit) {
        TimeZone.setDefault(TimeZone.getTimeZone(GroupCFixtures.zone))
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MonAviTheme(darkTheme = dark) {
                if (tab != null) MainShell(selected = tab, onSelect = {}) { content() } else content()
            }
        }
        compose.mainClock.advanceTimeBy(600)
        if (scrollTo != null) {
            val target = compose.onAllNodes(hasText(scrollTo), useUnmergedTree = true).fetchSemanticsNodes().first()
            val topPx = 120f * compose.activity.resources.displayMetrics.density
            val dy = target.positionInRoot.y - topPx
            compose.mainClock.autoAdvance = true
            compose.onAllNodes(hasScrollAction())[0].performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, dy) }
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            compose.mainClock.advanceTimeBy(600)
        }
        compose.onRoot().captureRoboImage(File(outDir, "$name.png").path)
    }

    /** Una hoja (sin la animación del ModalBottomSheet): el contenido a pantalla completa. */
    @Composable
    private fun Sheet(content: @Composable () -> Unit) {
        Box(Modifier.fillMaxSize().background(MonAviTheme.colors.systemGroupedBackground).statusBarsPadding()) { content() }
    }

    private fun summary(plan: app.monavi.core.budgets.BudgetPlanContext = GroupCData.plan) =
        BudgetsLogic.planSummary(GroupCData.progresses, plan, "u")

    // MARK: - Presupuestos

    @Test fun budgetsList() = shot("budgets_list", tab = 2) {
        BudgetsContent(GroupCData.progresses, isLoading = false, summary = null, cardHidden = false)
    }

    @Test fun budgetsPlanSummary() = shot("budgets_plan_summary", tab = 2) {
        BudgetsContent(GroupCData.progresses, isLoading = false, summary = summary(), cardHidden = true)
    }

    @Test fun budgetsPlanTight() = shot("budgets_plan_tight", tab = 2, scrollTo = "TU REPARTO") {
        BudgetsContent(GroupCData.progresses, isLoading = false, summary = summary(GroupCData.tightPlan), cardHidden = true)
    }

    @Test fun budgetsEmpty() = shot("budgets_empty", tab = 2) {
        BudgetsContent(emptyList(), isLoading = false, summary = null, cardHidden = false)
    }

    @Test fun budgetsDark() = shot("budgets_dark", dark = true, tab = 2) {
        BudgetsContent(GroupCData.progresses, isLoading = false, summary = summary(), cardHidden = false)
    }

    @Test fun addBudget() = shot("budget_add") {
        val vm = remember { BudgetsViewModel().also { it.load(GroupCData.progresses, GroupCData.plan) } }
        Sheet { AddBudgetForm(vm, { "u" }, {}, initialCategory = "Supermercado", initialLimit = "320", loadsRemote = false) }
    }

    @Test fun budgetDetail() = shot("budget_detail") {
        val vm = remember { BudgetsViewModel().also { it.load(GroupCData.progresses, GroupCData.plan) } }
        Sheet { BudgetDetailContent(vm, GroupCData.progresses[0], { "u" }, {}, initialAverage = BigDecimal("284.5"), loadsRemote = false) }
    }

    @Test fun recommendedBudget() = shot("budget_recommended") {
        val vm = remember { BudgetsViewModel().also { it.load(GroupCData.progresses, GroupCData.plan) } }
        val state = remember { RecommendedBudgetState(BigDecimal(5)).also { it.apply(GroupCData.plan) } }
        Sheet { RecommendedBudgetContent(vm, { "u" }, BudgetsDestinations(), {}, state, loadsRemote = false) }
    }

    @Test fun recommendedBudgetTight() = shot("budget_recommended_tight", scrollTo = "TU PLAN PARA EQUILIBRARTE") {
        val vm = remember { BudgetsViewModel().also { it.load(GroupCData.progresses, GroupCData.tightPlan) } }
        val state = remember { RecommendedBudgetState(BigDecimal(5)).also { it.apply(GroupCData.tightPlan) } }
        Sheet { RecommendedBudgetContent(vm, { "u" }, BudgetsDestinations(), {}, state, loadsRemote = false) }
    }

    // MARK: - Recurrentes

    @Test fun recurringList() = shot("recurring_list") {
        RecurringContent(GroupCData.recurringItems, isLoading = false, onBack = {})
    }

    @Test fun recurringEmpty() = shot("recurring_empty") {
        RecurringContent(emptyList(), isLoading = false, onBack = {})
    }

    @Test fun addRecurring() = shot("recurring_add") {
        val vm = remember { RecurringViewModel() }
        Sheet { AddRecurringForm(vm, GroupCFixtures.accounts, { "u" }, {}, initialName = "Gimnasio", initialAmount = "35") }
    }

    // MARK: - Cuentas por pagar

    @Test fun billsList() = shot("bills_list") {
        BillsContent(BillsViewModel.pendingOf(GroupCData.bills), isLoading = false, onBack = {}, now = GroupCFixtures.now, zone = GroupCFixtures.zone)
    }

    @Test fun billsEmpty() = shot("bills_empty") {
        BillsContent(emptyList(), isLoading = false, onBack = {})
    }

    @Test fun addBill() = shot("bill_add") {
        val vm = remember { BillsViewModel() }
        Sheet { AddBillForm(vm, GroupCFixtures.accounts, { "u" }, {}, initialDueDate = GroupCFixtures.now, zone = GroupCFixtures.zone) }
    }

    @Test fun paymentAdvice() = shot("payment_advice") {
        Sheet {
            PaymentAdviceContent(
                "Te entraron $1,250. Paga primero el internet (ya venció) y la luz; Netflix puede esperar a la próxima quincena.",
                GroupCData.adviceItems,
                "u",
                {},
            )
        }
    }
}
