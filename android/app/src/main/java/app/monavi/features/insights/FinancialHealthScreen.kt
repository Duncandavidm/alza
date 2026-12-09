package app.monavi.features.insights

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.monavi.core.FinancialSnapshot
import app.monavi.core.L
import app.monavi.data.Backend
import app.monavi.features.onboarding.FinancialSnapshotSections
import app.monavi.features.settings.SettingsPage
import app.monavi.ui.components.MonAviCatLoader

// Port de MonAvi/Features/Insights/FinancialHealthView.swift.

/** Entrada pública: "Tu salud financiera" (Análisis, Día). */
@Composable
fun FinancialHealthEntry(onBack: () -> Unit) {
    FinancialHealthScreen(onBack)
}

@Composable
fun FinancialHealthScreen(onBack: (() -> Unit)?) {
    var snapshot by remember { mutableStateOf<FinancialSnapshot?>(null) }
    var name by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        val userId = Backend.userId ?: return@LaunchedEffect
        try {
            val result = FinancialHealthLoader.load(userId)
            name = result.name
            snapshot = result.snapshot
            errorMessage = null
        } catch (e: Exception) {
            errorMessage = e.localizedDescription()
        }
    }
    FinancialHealthContent(snapshot, name, errorMessage, onBack)
}

/** FinancialHealthView sin estado (también la usan las capturas). */
@Composable
fun FinancialHealthContent(snapshot: FinancialSnapshot?, name: String, errorMessage: String?, onBack: (() -> Unit)?, animate: Boolean = true) {
    SettingsPage(title = "Tu salud financiera", onBack = onBack, large = false) {
        when {
            snapshot != null -> FinancialSnapshotSections(snapshot.toOnboardingSnapshot(), name = name, showRevisitHint = false, animate = animate)
            errorMessage != null -> ContentUnavailable("No se pudo cargar", Icons.Outlined.WifiOff, errorMessage)
            else -> MonAviCatLoader(L("Analizando tus números…"), Modifier.fillMaxWidth().padding(vertical = 40.dp).align(Alignment.CenterHorizontally))
        }
    }
}

/** Puente temporal: la foto de core → la de onboarding (TODO(core) de onboarding). */
internal fun FinancialSnapshot.toOnboardingSnapshot() = app.monavi.features.onboarding.FinancialSnapshot(
    monthlyIncome = monthlyIncome,
    fixedExpenses = fixedExpenses,
    debts = debts.map {
        app.monavi.features.onboarding.FinancialSnapshot.DebtInput(it.name, it.balance, it.creditLimit, it.minimumPayment, it.monthlyRate, it.isOverdue)
    },
    cash = cash,
    savings = savings,
    firstGoal = firstGoal,
    hasVariableIncome = hasVariableIncome,
    realIncome = realIncome,
    realSpending = realSpending,
    realMonths = realMonths,
)
