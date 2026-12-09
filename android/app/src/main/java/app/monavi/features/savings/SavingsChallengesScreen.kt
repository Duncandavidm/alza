package app.monavi.features.savings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.unit.dp
import app.monavi.core.L
import app.monavi.core.savings.SavingsAutomation
import app.monavi.core.savings.SavingsChallenge
import app.monavi.core.savings.SavingsChallengeMath
import app.monavi.core.savings.SavingsChallengeState
import app.monavi.core.savings.SavingsChallengeStore
import app.monavi.data.Backend
import app.monavi.data.model.MovementType
import app.monavi.data.repo.TransactionsRepository
import app.monavi.features.insights.CelebrationCenter
import app.monavi.features.insights.CelebrationCenterHost
import app.monavi.features.insights.GroupDHooks
import app.monavi.features.insights.money
import app.monavi.features.onboarding.FormSection
import app.monavi.features.settings.ErrorAlert
import app.monavi.features.settings.SettingsPage
import app.monavi.ui.components.CelebrationEvent
import app.monavi.ui.components.IosProgressBar
import app.monavi.ui.components.MonAviButton
import app.monavi.ui.components.MonAviButtonStyle
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.bold
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Instant

// Port de MonAvi/Features/Savings/SavingsChallengesView.swift.

/** Progreso de un reto (lógica pura de la vista, probada aparte). */
data class ChallengeProgress(val value: Double, val label: String, val streak: Int, val streakLabel: String)

object SavingsChallengesLogic {
    fun progress(
        challenge: SavingsChallenge,
        start: Instant,
        state: SavingsChallengeState,
        expenseDates: List<Instant>,
        deliveryDates: List<Instant>,
        now: Instant = Instant.now(),
    ): ChallengeProgress = when (challenge) {
        SavingsChallenge.WEEKS52 -> {
            val done = state.weeks.size
            val streak = SavingsChallengeMath.weekStreak(state.weeks.values.map { Instant.ofEpochMilli(it) }, now)
            val saved = state.weeks.keys.fold(BigDecimal.ZERO) { acc, w -> acc + SavingsChallengeMath.weekAmount(w) }
            ChallengeProgress(
                value = done / 52.0,
                label = L("%@ de 52 semanas · %@ apartados", "$done", money(saved)),
                streak = streak,
                streakLabel = L("🔥 %@ semanas seguidas", "$streak"),
            )
        }
        SavingsChallenge.NO_SPEND_WEEKEND -> {
            val result = SavingsChallengeMath.weekends(start, expenseDates, now)
            val goal = SavingsChallengeMath.WEEKEND_GOAL
            ChallengeProgress(
                value = minOf(1.0, result.successes.toDouble() / goal),
                label = L("%@ de %@ fines de semana sin gastos", "${minOf(result.successes, goal)}", "$goal"),
                streak = result.streak,
                streakLabel = L("🔥 %@ seguidos", "${result.streak}"),
            )
        }
        SavingsChallenge.NO_DELIVERY30 -> {
            val days = SavingsChallengeMath.daysWithoutDelivery(start, deliveryDates, now)
            val goal = SavingsChallengeMath.DELIVERY_GOAL_DAYS
            ChallengeProgress(
                value = minOf(1.0, days.toDouble() / goal),
                label = L("%@ de %@ días sin delivery", "${minOf(days, goal)}", "$goal"),
                streak = days,
                streakLabel = L("🔥 %@ días", "$days"),
            )
        }
    }

    fun join(state: SavingsChallengeState, challenge: SavingsChallenge, now: Instant = Instant.now()) = state.copy(
        started = state.started + (challenge to now.toEpochMilli()),
        celebrated = state.celebrated - challenge,
        weeks = if (challenge == SavingsChallenge.WEEKS52) emptyMap() else state.weeks,
    )

    fun leave(state: SavingsChallengeState, challenge: SavingsChallenge) = state.copy(
        started = state.started - challenge,
        weeks = if (challenge == SavingsChallenge.WEEKS52) emptyMap() else state.weeks,
    )
}

/** Lo que pinta SavingsChallengesView. */
data class SavingsChallengesUiState(
    val state: SavingsChallengeState = SavingsChallengeState(),
    val expenseDates: List<Instant> = emptyList(),
    val deliveryDates: List<Instant> = emptyList(),
    val isSaving: Boolean = false,
    val now: Instant = Instant.now(),
)

@Composable
fun SavingsChallengesScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var ui by remember { mutableStateOf(SavingsChallengesUiState()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun save(state: SavingsChallengeState) {
        val userId = Backend.userId ?: return
        SavingsChallengeStore.save(state, userId)
        ui = ui.copy(state = state)
    }

    /** Un reto cumplido se celebra una sola vez. */
    fun celebrateFinished() {
        for (challenge in SavingsChallenge.entries) {
            if (challenge in ui.state.celebrated) continue
            val start = ui.state.started[challenge]?.let { Instant.ofEpochMilli(it) } ?: continue
            if (SavingsChallengesLogic.progress(challenge, start, ui.state, ui.expenseDates, ui.deliveryDates).value < 1) continue
            save(ui.state.copy(celebrated = ui.state.celebrated + challenge))
            CelebrationCenter.celebrate(
                CelebrationEvent(
                    emoji = "🏅",
                    title = L("¡Reto cumplido!"),
                    message = L("Completaste «%@». Eso es disciplina: tu yo del futuro te lo agradece.", challenge.title),
                )
            )
            GroupDHooks.happyMoment()
            return
        }
    }

    suspend fun load() {
        val userId = Backend.userId ?: return
        val state = SavingsChallengeStore.load(userId)
        ui = ui.copy(state = state, now = Instant.now())
        val earliest = state.started.values.minOrNull()
        if (earliest != null) {
            runCatching { TransactionsRepository.fetchSince(userId, Instant.ofEpochMilli(earliest)) }.getOrNull()?.let { rows ->
                val expenses = rows.filter { it.movementType == MovementType.GASTO }
                ui = ui.copy(
                    expenseDates = expenses.map { it.occurredAt },
                    deliveryDates = expenses.filter { SavingsChallengeMath.isDelivery(it.description, it.tags) }.map { it.occurredAt },
                )
            }
        }
        celebrateFinished()
    }

    LaunchedEffect(Unit) { load() }

    CelebrationCenterHost {
        SavingsChallengesContent(
            ui = ui,
            onBack = onBack,
            onJoin = { challenge ->
                save(SavingsChallengesLogic.join(ui.state, challenge))
                scope.launch { load() }
            },
            onLeave = { challenge -> save(SavingsChallengesLogic.leave(ui.state, challenge)) },
            onMarkWeek = { week ->
                val userId = Backend.userId
                if (userId != null) {
                    scope.launch {
                        ui = ui.copy(isSaving = true)
                        val viewModel = SavingsGoalsViewModel()
                        viewModel.refresh(userId)
                        val goal = SavingsAutomation.suggestedGoal(viewModel.goals, userId)
                        val ok = goal == null || runCatching { viewModel.contribute(goal, SavingsChallengeMath.weekAmount(week), userId) }.isSuccess
                        ui = ui.copy(isSaving = false)
                        if (!ok) {
                            errorMessage = L("No se pudo apartar. Revisa tu conexión e inténtalo de nuevo.")
                        } else {
                            save(ui.state.copy(weeks = ui.state.weeks + (week to Instant.now().toEpochMilli())))
                            celebrateFinished()
                        }
                    }
                }
            },
        )
    }
    ErrorAlert(errorMessage, onDismiss = { errorMessage = null }, title = L("Algo salió mal"))
}

@Composable
fun SavingsChallengesContent(
    ui: SavingsChallengesUiState,
    onBack: (() -> Unit)?,
    onJoin: (SavingsChallenge) -> Unit = {},
    onLeave: (SavingsChallenge) -> Unit = {},
    onMarkWeek: (Int) -> Unit = {},
) {
    SettingsPage(title = L("Retos de ahorro"), onBack = onBack) {
        FormSection {
            row {
                Text(
                    L("Elige un reto y MonAvi lleva la cuenta con lo que anotas. Puedes tener varios a la vez."),
                    style = MonAviTheme.type.subheadline,
                    color = MonAviTheme.colors.secondaryLabel,
                )
            }
        }
        SavingsChallenge.entries.forEach { challenge ->
            FormSection { row { ChallengeCard(challenge, ui, onJoin, onLeave, onMarkWeek) } }
        }
    }
}

@Composable
private fun ChallengeCard(
    challenge: SavingsChallenge,
    ui: SavingsChallengesUiState,
    onJoin: (SavingsChallenge) -> Unit,
    onLeave: (SavingsChallenge) -> Unit,
    onMarkWeek: (Int) -> Unit,
) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Text(challenge.emoji, style = type.title)
            Spacer(Modifier.width(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(challenge.title, style = type.headline, color = colors.label)
                Text(challenge.summary, style = type.caption, color = colors.secondaryLabel)
            }
        }
        val start = ui.state.started[challenge]?.let { Instant.ofEpochMilli(it) }
        if (start != null) {
            val status = SavingsChallengesLogic.progress(challenge, start, ui.state, ui.expenseDates, ui.deliveryDates, ui.now)
            IosProgressBar(status.value.toFloat(), tint = if (status.value >= 1) colors.systemGreen else MonAviBrand.primary)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(status.label, style = type.caption, color = colors.secondaryLabel, modifier = Modifier.weight(1f))
                if (status.streak > 0) Text(status.streakLabel, style = type.caption.bold(), color = MonAviBrand.primary)
            }
            if (challenge == SavingsChallenge.WEEKS52) {
                SavingsChallengeMath.nextWeek(ui.state.weeks.keys)?.let { week ->
                    MonAviButton(
                        L("Aparté la semana %@ (%@)", "$week", money(SavingsChallengeMath.weekAmount(week))),
                        onClick = { onMarkWeek(week) },
                        style = MonAviButtonStyle.Prominent,
                        enabled = !ui.isSaving,
                        fillMaxWidth = true,
                    )
                }
            }
            Text(
                L("Dejar el reto"),
                style = type.caption,
                color = colors.systemRed,
                modifier = Modifier.iosClickable { onLeave(challenge) },
            )
        } else {
            MonAviButton(L("Unirme al reto"), onClick = { onJoin(challenge) }, style = MonAviButtonStyle.Bordered, fillMaxWidth = true)
        }
    }
}
