package app.monavi.features.insights

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.monavi.core.FinancialSnapshot
import app.monavi.core.L
import app.monavi.core.i18n.tr
import app.monavi.core.plan.FinancialPlan
import app.monavi.core.plan.FinancialPlanLoader as FinancialPlanMath
import app.monavi.data.Backend
import app.monavi.data.repo.AccountsRepository
import app.monavi.data.repo.BudgetsRepository
import app.monavi.data.repo.TransactionsRepository
import app.monavi.features.onboarding.FormSection
import app.monavi.features.settings.SettingsPage
import app.monavi.ui.components.IosProgressBar
import app.monavi.ui.components.MonAviCatLoader
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.ZonedDateTime

// Port de MonAvi/Features/Insights/FinancialPlanView.swift.

/** `FinancialPlanLoader.load`: junta la foto financiera, cuentas, presupuestos y movimientos. */
object FinancialPlanLoader {
    suspend fun load(userId: String): FinancialPlan = coroutineScope {
        val since90 = ZonedDateTime.now().minusDays(90).toInstant()
        val health = async { FinancialHealthLoader.load(userId) }
        val accounts = async { AccountsRepository.fetchIds(userId) }
        val budgets = async { BudgetsRepository.fetchIds(userId) }
        val transactions = async { TransactionsRepository.fetchSince(userId, since90, 3000) }
        val rows = transactions.await()
        FinancialPlan(
            FinancialPlan.Inputs(
                snapshot = health.await().snapshot,
                accountsCount = accounts.await().size,
                recentTransactions = rows.size,
                trackedDays30 = FinancialPlanMath.trackedDays(rows.map { it.occurredAt }),
                budgetsCount = budgets.await().size,
            )
        )
    }
}

/** Entrada pública: "Tu plan en 7 pasos". */
@Composable
fun FinancialPlanEntry(onBack: () -> Unit) {
    FinancialPlanScreen(onBack)
}

@Composable
fun FinancialPlanScreen(onBack: (() -> Unit)?) {
    var plan by remember { mutableStateOf<FinancialPlan?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        val userId = Backend.userId ?: return@LaunchedEffect
        try {
            plan = FinancialPlanLoader.load(userId)
            errorMessage = null
        } catch (e: Exception) {
            if (plan == null) errorMessage = e.localizedDescription()
        }
    }
    FinancialPlanContent(plan, errorMessage, onBack)
}

/** FinancialPlanView sin estado (también la usan las capturas). */
@Composable
fun FinancialPlanContent(plan: FinancialPlan?, errorMessage: String?, onBack: (() -> Unit)?, initiallyExpanded: Int? = null) {
    var expandedStep by remember { mutableStateOf(initiallyExpanded) }
    SettingsPage(title = tr("Tu plan"), onBack = onBack, large = false) {
        when {
            plan != null -> {
                HeaderSection(plan)
                FormSection(header = tr("Los 7 pasos")) {
                    plan.steps.forEach { step ->
                        row {
                            StepRow(
                                step,
                                expanded = expandedStep == step.number || (expandedStep == null && step.status == FinancialPlan.Status.CURRENT),
                                chevronUp = expandedStep == step.number,
                                onToggle = { expandedStep = if (expandedStep == step.number) null else step.number },
                            )
                        }
                    }
                }
                ReadinessSection(plan.readiness)
                FormSection {
                    row {
                        Text(
                            tr("El Método MonAvi es educación financiera general. No es asesoría de inversión ni recomienda productos o entidades."),
                            style = MonAviTheme.type.caption,
                            color = MonAviTheme.colors.secondaryLabel,
                        )
                    }
                }
            }
            errorMessage != null -> ContentUnavailable(tr("No se pudo cargar"), Icons.Outlined.WifiOff, errorMessage)
            else -> MonAviCatLoader(L("Armando tu plan…"), Modifier.fillMaxWidth().padding(vertical = 40.dp).align(Alignment.CenterHorizontally))
        }
    }
}

@Composable
private fun HeaderSection(plan: FinancialPlan) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    FormSection {
        row {
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Método MonAvi").uppercase(), style = type.caption.weight(FontWeight.Bold), color = MonAviBrand.primary)
                Text(
                    plan.currentStep?.let { L("Vas en el paso %@: %@", "${it.number}", it.title) } ?: L("¡Completaste los 7 pasos! 🎉"),
                    style = type.title3.weight(FontWeight.Bold),
                    color = colors.label,
                )
                IosProgressBar(plan.completedCount / 7f)
                Text(tr("%@ de 7 pasos listos", plan.completedCount), style = type.footnote, color = colors.secondaryLabel)
                plan.currentStep?.let { current ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(ContinuousRoundedShape(12.dp))
                            .background(MonAviBrand.primary.copy(alpha = 0.1f))
                            .padding(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        LabelIcon(Icons.Filled.Flag, MonAviBrand.primary)
                        Text(current.mission, style = type.subheadline, color = colors.label)
                    }
                }
            }
        }
    }
}

@Composable
private fun LabelIcon(icon: ImageVector, tint: Color) {
    Icon(icon, null, tint = tint, modifier = Modifier.padding(top = 1.dp).size(16.dp))
    Spacer(Modifier.width(8.dp))
}

@Composable
private fun StepRow(step: FinancialPlan.Step, expanded: Boolean, chevronUp: Boolean, onToggle: () -> Unit) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().iosClickable(pressedAlpha = 0.6f, onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(
                    when (step.status) {
                        FinancialPlan.Status.DONE -> MonAviBrand.primary
                        FinancialPlan.Status.CURRENT -> MonAviBrand.primaryDark
                        FinancialPlan.Status.UPCOMING -> colors.tertiarySystemFill
                    }
                ),
                contentAlignment = Alignment.Center,
            ) {
                if (step.status == FinancialPlan.Status.DONE) {
                    Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
                } else {
                    Text(
                        "${step.number}",
                        style = type.footnote.weight(FontWeight.Bold),
                        color = if (step.status == FinancialPlan.Status.CURRENT) Color.White else colors.secondaryLabel,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "${step.emoji} ${step.title}",
                    style = type.body.weight(if (step.status == FinancialPlan.Status.CURRENT) FontWeight.SemiBold else FontWeight.Normal),
                    color = colors.label,
                )
                Text(step.goal, style = type.caption, color = colors.secondaryLabel)
            }
            Icon(
                if (chevronUp) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                null,
                tint = colors.tertiaryLabel,
                modifier = Modifier.size(16.dp),
            )
        }
        AnimatedVisibility(expanded, enter = fadeIn(), exit = fadeOut()) {
            Column(Modifier.padding(start = 46.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (step.status != FinancialPlan.Status.DONE) IosProgressBar(step.progress.toFloat())
                Text(step.detail, style = type.subheadline, color = colors.label)
                Row(verticalAlignment = Alignment.Top) {
                    LabelIcon(Icons.Outlined.Flag, MonAviBrand.primaryDark)
                    Text(step.mission, style = type.subheadline, color = MonAviBrand.primaryDark)
                }
            }
        }
    }
}

@Composable
private fun ReadinessSection(readiness: FinancialPlan.Readiness) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    FormSection {
        row {
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (readiness.isReady) L("✅ ¿Estás listo para invertir?") else L("🌱 ¿Estás listo para invertir?"),
                    style = type.headline,
                    color = colors.label,
                )
                Text(
                    readiness.headline,
                    style = type.subheadline.weight(FontWeight.SemiBold),
                    color = if (readiness.isReady) MonAviBrand.primary else colors.label,
                )
                if (readiness.isReady) {
                    readiness.monthlyAmount?.let { amount ->
                        Text(
                            tr("Como referencia, podrías destinar unos %@ al mes (la mitad de tu dinero libre), sin tocar tu colchón.", FinancialSnapshot.money(amount)),
                            style = type.subheadline,
                            color = colors.label,
                        )
                    }
                    Text(
                        tr("Empieza aprendiendo las opciones básicas y compara riesgo, plazo, comisiones y que la entidad esté regulada."),
                        style = type.footnote,
                        color = colors.secondaryLabel,
                    )
                } else {
                    readiness.blockers.forEachIndexed { index, blocker ->
                        Row(verticalAlignment = Alignment.Top) {
                            Box(
                                Modifier.size(22.dp).clip(CircleShape).background(MonAviBrand.alert.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("${index + 1}", style = type.caption.weight(FontWeight.Bold), color = MonAviBrand.alert)
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(blocker, style = type.subheadline, color = colors.label)
                        }
                    }
                }
            }
        }
    }
}
