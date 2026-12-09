package app.monavi.features.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.core.Cashback
import app.monavi.core.CategoryDisplay
import app.monavi.core.CreditCardSchedule
import app.monavi.core.FinancialSnapshot
import app.monavi.core.MoneyGuard
import app.monavi.core.recurring.RecurringDetector
import app.monavi.data.model.Account
import app.monavi.data.model.Bill
import app.monavi.data.model.BudgetProgress
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.RecurringTransaction
import app.monavi.data.model.SavingsAvailability
import app.monavi.data.model.SavingsGoal
import app.monavi.data.model.WelcomeMissionStatus
import app.monavi.ui.components.BudgetBarItem
import app.monavi.ui.components.BudgetChipStatus
import app.monavi.ui.components.IosProgressBar
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.BudgetColorPalette
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.monospacedDigit
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant

// ---- Totales

@Composable
internal fun TotalsCard(net: BigDecimal, income: BigDecimal, expense: BigDecimal, overBudget: BigDecimal) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (overBudget.signum() > 0) {
            Text("${money(overBudget)} sobre presupuesto", style = type.caption.weight(FontWeight.SemiBold), color = MonAviBrand.alert)
        }
        val positive = net.signum() >= 0
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (positive) "+" else "−",
                style = type.title2.weight(FontWeight.Black),
                color = if (positive) MonAviBrand.primary else MonAviBrand.alert,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            Text(
                "%,d".format(net.abs().setScale(0, RoundingMode.HALF_EVEN).toLong()),
                style = type.largeTitle.copy(fontSize = 42.sp, lineHeight = 48.sp).weight(FontWeight.Black).rounded(),
                color = colors.label,
                maxLines = 1,
            )
            Text("$", style = type.title2.weight(FontWeight.SemiBold), color = colors.secondaryLabel, modifier = Modifier.padding(bottom = 6.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AmountPill(down = true, amount = expense, color = MonAviBrand.alert)
            AmountPill(down = false, amount = income, color = MonAviBrand.primary)
        }
    }
}

@Composable
private fun AmountPill(down: Boolean, amount: BigDecimal, color: Color) {
    Row(
        Modifier.clip(MonAviShapes.capsule).background(MonAviTheme.colors.secondarySystemBackground).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(18.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            Text(if (down) "↓" else "↑", style = MonAviTheme.type.caption2.weight(FontWeight.Bold), color = Color.White)
        }
        Text(money(amount), style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold), color = MonAviTheme.colors.label, maxLines = 1)
    }
}

// ---- Banners de una línea

@Composable
internal fun ChevronRowCard(
    emoji: String,
    title: String,
    subtitle: String?,
    background: Color,
    onClick: () -> Unit,
    subtitleColor: Color? = null,
) {
    val colors = MonAviTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(ContinuousRoundedShape(14.dp)).background(background).iosClickable(onClick = onClick).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(emoji, style = MonAviTheme.type.body)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MonAviTheme.type.subheadline.weight(FontWeight.Medium), color = colors.label)
            if (subtitle != null) Text(subtitle, style = MonAviTheme.type.caption, color = subtitleColor ?: colors.secondaryLabel)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = colors.secondaryLabel, modifier = Modifier.size(16.dp))
    }
}

@Composable
internal fun CancellationBanner(endsAt: Instant?, onClick: () -> Unit) = ChevronRowCard(
    emoji = "⏳",
    title = "Tu suscripción no se va a renovar",
    subtitle = endsAt?.let { "Finaliza el ${longDate(it)} — hasta ahí tienes acceso completo." },
    background = MonAviBrand.alert.copy(alpha = 0.12f),
    onClick = onClick,
)

@Composable
internal fun BillsStrip(pending: List<Bill>, onClick: () -> Unit, now: Instant = Instant.now()) {
    val next = pending.firstOrNull()
    ChevronRowCard(
        emoji = "🧾",
        title = "${pending.size} cuenta(s) por pagar",
        subtitle = next?.let { "${it.name} — ${abbreviatedDate(it.dueDateValue)}${if (it.isOverdue(now)) " (vencida)" else ""}" },
        subtitleColor = if (next?.isOverdue(now) == true) MonAviBrand.alert else null,
        background = MonAviTheme.colors.secondarySystemBackground,
        onClick = onClick,
    )
}

@Composable
internal fun DebtAlertBanner(alert: FinancialSnapshot.Alert, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val red = MonAviTheme.colors.systemRed
    Row(
        Modifier.fillMaxWidth().clip(ContinuousRoundedShape(14.dp)).background(red.copy(alpha = 0.1f)).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f).iosClickable(onClick = onOpen), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Warning, null, tint = red, modifier = Modifier.size(18.dp))
            Text(alert.title, style = MonAviTheme.type.subheadline.weight(FontWeight.Bold), color = red, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = red, modifier = Modifier.size(16.dp))
        }
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(MonAviTheme.colors.systemBackground.copy(alpha = 0.7f))
                .iosClickable(onClick = onDismiss).semantics { contentDescription = "Cerrar" },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Close, null, tint = MonAviTheme.colors.secondaryLabel, modifier = Modifier.size(13.dp)) }
    }
}

internal val FinancialSnapshot.Health.color: Color
    get() = when (this) {
        FinancialSnapshot.Health.AT_RISK -> Color(0xFFFF3B30)
        FinancialSnapshot.Health.NEEDS_WORK -> Color(0xFFFF9500)
        FinancialSnapshot.Health.ON_TRACK -> Color(0.85f, 0.65f, 0f)
        FinancialSnapshot.Health.HEALTHY -> MonAviBrand.primary
    }

@Composable
internal fun HealthLevelRow(level: FinancialSnapshot.Health, onClick: () -> Unit, onDismiss: () -> Unit) {
    val colors = MonAviTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(ContinuousRoundedShape(14.dp)).background(level.color.copy(alpha = 0.12f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).iosClickable(onClick = onClick).padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
                .semantics { contentDescription = "Tu salud financiera: ${level.title}" },
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(level.emoji, style = MonAviTheme.type.body)
            Text("Tu salud financiera", style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold), color = colors.label, modifier = Modifier.weight(1f))
            Text(level.title, style = MonAviTheme.type.subheadline.weight(FontWeight.Bold), color = level.color)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = colors.secondaryLabel, modifier = Modifier.size(16.dp))
        }
        // La X: se oculta esta semana y vuelve el lunes.
        CircleHideButton("Ocultar Tu salud financiera hasta el lunes", onDismiss)
    }
}

// ---- Guardián

@Composable
internal fun MoneyGuardRow(warning: MoneyGuard.Warning, onAction: (MoneyGuard.Warning.Action) -> Unit, onDismiss: () -> Unit) {
    val tint = when (warning.severity) {
        MoneyGuard.Warning.Severity.DANGER -> MonAviTheme.colors.systemRed
        MoneyGuard.Warning.Severity.CAUTION -> MonAviTheme.colors.systemOrange
        MoneyGuard.Warning.Severity.INFO -> MonAviBrand.primary
    }
    NoticeCard(
        background = tint.copy(alpha = if (warning.severity == MoneyGuard.Warning.Severity.DANGER) 0.1f else 0.12f),
        overlay = { HideButton("Cerrar", onDismiss) },
    ) {
        NoticeHeader(warning.emoji, warning.title, null)
        val action = warning.action
        val title = warning.actionTitle
        if (action != null && title != null) PillButton(title, { onAction(action) }, tint = tint)
    }
}

@Composable
internal fun PrimaryAccountPrompt(account: Account, onConfirm: () -> Unit, onChoose: () -> Unit, onDismiss: () -> Unit) {
    NoticeCard(MonAviBrand.primary.copy(alpha = 0.1f), overlay = { HideButton("Cerrar", onDismiss) }) {
        NoticeHeader("⭐", "¿${account.name} es tu cuenta principal?", "Ahí se anota lo que dices por voz y lo de Anotar rápido. Puedes cambiarla cuando quieras.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("Sí, es esa", onConfirm)
            PillButton("Elegir otra", onChoose, style = PillStyle.Bordered)
        }
    }
}

@Composable
internal fun IncomeNotice(emoji: String, title: String, message: String, action: String?, onAction: () -> Unit, onHide: () -> Unit) {
    NoticeCard(MonAviBrand.primary.copy(alpha = 0.1f), overlay = { HideButton("Ocultar por ahora", onHide) }) {
        NoticeHeader(emoji, title, message)
        if (action != null) PillButton(action, onAction)
    }
}

// ---- Cuentas

@Composable
internal fun AccountsStrip(
    accounts: List<Account>,
    primaryId: String?,
    availableCredit: (Account) -> BigDecimal?,
    onSeeAll: () -> Unit,
    onOpen: (Account) -> Unit,
    now: Instant = Instant.now(),
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tus cuentas", style = MonAviTheme.type.headline, color = MonAviTheme.colors.label, modifier = Modifier.weight(1f))
            Text("Ver todas", style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold), color = MonAviBrand.primary, modifier = Modifier.iosClickable(onClick = onSeeAll))
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            accounts.forEach { account ->
                AccountBalanceChip(
                    account = account,
                    isPrimary = accounts.size > 1 && account.id == primaryId,
                    available = availableCredit(account),
                    lockedUntil = if (SavingsAvailability.isLocked(account, now)) SavingsAvailability.label(account.availableOn) else null,
                    onClick = { onOpen(account) },
                )
            }
        }
    }
}

@Composable
internal fun AccountBalanceChip(account: Account, isPrimary: Boolean, available: BigDecimal?, lockedUntil: String?, onClick: () -> Unit) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Column(
        Modifier.clip(ContinuousRoundedShape(14.dp)).background(colors.secondarySystemBackground).iosClickable(onClick = onClick).padding(12.dp).width(150.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(accountIcon(account.type), null, tint = MonAviBrand.primary, modifier = Modifier.size(17.dp))
            Text(account.name, style = type.footnote.weight(FontWeight.SemiBold), color = colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (isPrimary) Icon(Icons.Filled.Star, "Cuenta principal", tint = colors.systemYellow, modifier = Modifier.size(11.dp))
        }
        Text(money(account.displayAmount), style = type.headline, color = if (account.type.isLiability) colors.systemOrange else colors.label, maxLines = 1)
        when {
            lockedUntil != null -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Lock, null, tint = colors.secondaryLabel, modifier = Modifier.size(10.dp))
                Text("Libre el $lockedUntil", style = type.caption2, color = colors.secondaryLabel, maxLines = 1)
            }
            available != null -> Text("${account.balanceCaption} · disponible ${money(available)}", style = type.caption2, color = colors.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            else -> Text(captionFor(account), style = type.caption2, color = colors.secondaryLabel)
        }
    }
}

/** `balanceCaption` con los nombres acentuados de iOS. */
internal fun captionFor(account: Account): String =
    if (account.type.isLiability) account.balanceCaption else account.type.label

// ---- Ahorro

@Composable
internal fun SavingsCard(goals: List<SavingsGoal>, totalSaved: BigDecimal, onOpen: () -> Unit, onHide: () -> Unit) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Box(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().clip(ContinuousRoundedShape(16.dp)).background(colors.secondarySystemBackground).iosClickable(onClick = onOpen).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Payments, null, tint = MonAviBrand.primary, modifier = Modifier.size(17.dp))
                Text("Tu ahorro", style = type.subheadline.weight(FontWeight.SemiBold), color = MonAviBrand.primary)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = colors.secondaryLabel, modifier = Modifier.size(14.dp))
                Spacer(Modifier.weight(1f))
                if (goals.isNotEmpty()) Text(money(totalSaved), style = type.headline.copy(fontSize = 19.sp).weight(FontWeight.Black).rounded(), color = colors.label)
                Spacer(Modifier.width(26.dp))
            }
            if (goals.isEmpty()) {
                Text("Crea tu primera meta y aparta algo cada semana.", style = type.subheadline, color = colors.secondaryLabel)
            } else {
                val goal = goals.first()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row {
                        Text("${goal.emoji} ${goal.name}", style = type.subheadline.weight(FontWeight.Medium), color = colors.label, maxLines = 1, modifier = Modifier.weight(1f))
                        Text("${Math.round(goal.progress * 100)}%", style = type.caption.weight(FontWeight.SemiBold).monospacedDigit(), color = colors.secondaryLabel)
                    }
                    IosProgressBar(progress = goal.progress.toFloat(), tint = MonAviBrand.primary)
                }
            }
        }
        CircleHideButton("Ocultar Tu ahorro", onHide, Modifier.align(Alignment.TopEnd))
    }
}

// ---- Presupuestos

@Composable
internal fun BudgetsSection(progresses: List<BudgetProgress>, onSelect: (BudgetProgress) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Tus presupuestos del mes", style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold), color = MonAviTheme.colors.secondaryLabel)
        val items = progresses.mapIndexed { index, p ->
            BudgetBarItem(
                id = p.id,
                emoji = CategoryDisplay.emoji(p.budget.category) ?: "📦",
                spent = p.spent.toDouble(),
                ratio = p.ratio,
                status = when (p.status) {
                    BudgetProgress.Status.ON_TRACK -> BudgetChipStatus.OnTrack
                    BudgetProgress.Status.WARNING -> BudgetChipStatus.Warning
                    BudgetProgress.Status.OVER -> BudgetChipStatus.Over
                },
                color = BudgetColorPalette.color(p.budget.color, index),
            )
        }
        app.monavi.ui.components.BudgetCandyBarRow(items, onSelect = { item -> progresses.firstOrNull { it.id == item.id }?.let(onSelect) }, barHeight = 96.dp)
    }
}

@Composable
internal fun EmptyBudgetsCard(onAdd: () -> Unit, onHide: () -> Unit) {
    val colors = MonAviTheme.colors
    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(ContinuousRoundedShape(16.dp)).background(colors.secondarySystemGroupedBackground).iosClickable(onClick = onAdd).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp).clip(ContinuousRoundedShape(10.dp)).background(MonAviBrand.primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.BarChart, null, tint = MonAviBrand.primary, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Crea tu primer presupuesto", style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold), color = colors.label)
                Text("Pon un límite por categoría (comida, súper…) y mira aquí cuánto te queda.", style = MonAviTheme.type.caption, color = colors.secondaryLabel)
            }
            Icon(Icons.Filled.AddCircle, null, tint = MonAviBrand.primary, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(22.dp))
        }
        Box(Modifier.align(Alignment.TopEnd).padding(end = 0.dp)) { CircleHideButton("Ocultar Crea tu primer presupuesto", onHide) }
    }
}

// ---- Tarjetas, ahorros bloqueados, fijos

@Composable
internal fun CardDueRow(item: CreditCardSchedule.Upcoming, now: Instant, onPay: () -> Unit) {
    val days = CreditCardSchedule.daysUntil(item.due, now)
    val creditor = item.debt.creditor
    val title = when (days) {
        0 -> "Hoy vence $creditor"
        1 -> "$creditor vence en 1 día"
        else -> "$creditor vence en $days días"
    }
    val orange = MonAviTheme.colors.systemOrange
    NoticeCard(orange.copy(alpha = 0.12f)) {
        NoticeHeader("💳", title, "Debes ${money(item.debt.balance)} · mínimo ${money(item.debt.estimatedMinimum)}")
        PillButton("Registrar pago", onPay, tint = orange)
    }
}

@Composable
internal fun SavingsAvailableRow(account: Account, onTransfer: () -> Unit, onSnooze: () -> Unit) {
    NoticeCard(MonAviBrand.primary.copy(alpha = 0.1f)) {
        NoticeHeader(
            "💰",
            "¿Ya está disponible tu dinero de ${account.name}?",
            "Marcaste que se liberaba el ${SavingsAvailability.label(account.availableOn) ?: "día de hoy"}. Tienes ${money(account.balance)}.",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("Sí, pasarlo a otra cuenta", onTransfer)
            PillButton("Aún no", onSnooze, style = PillStyle.Bordered)
        }
    }
}

@Composable
internal fun SuggestionCard(
    suggestion: RecurringDetector.Suggestion,
    onAccept: (BigDecimal?) -> Unit,
    onOtherAmount: () -> Unit,
    onDismiss: () -> Unit,
    onHide: () -> Unit,
) {
    val amount = money(suggestion.amount)
    NoticeCard(MonAviBrand.primary.copy(alpha = 0.1f), trailingPadding = 18.dp, overlay = { HideButton("Ocultar por ahora", onHide) }) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            NoticeHeader(
                "🔁",
                if (suggestion.paidThisMonth) "¿${suggestion.name} es un gasto fijo?" else "¿Ya pagaste ${suggestion.name} este mes?",
                if (suggestion.paidThisMonth) "Lo pagaste ${suggestion.datesText} ($amount). Si lo guardamos como fijo, te lo recordamos cada mes."
                else "Lo pagaste ${suggestion.datesText} ($amount). ¿Lo registramos este mes?",
            )
            if (suggestion.paidThisMonth) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("Sí, guardarlo como fijo", { onAccept(null) })
                    PillButton("No es fijo", onDismiss, style = PillStyle.Bordered)
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("Sí, $amount", { onAccept(suggestion.amount) })
                    PillButton("Sí, otro monto", onOtherAmount, style = PillStyle.Bordered)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    PillButton("Aún no lo pago", { onAccept(null) }, style = PillStyle.Borderless)
                    PillButton("No es un gasto fijo", onDismiss, style = PillStyle.Borderless, textColor = MonAviTheme.colors.secondaryLabel)
                }
            }
        }
    }
}

@Composable
internal fun RecurringReminderRow(item: RecurringTransaction, onConfirm: () -> Unit, onOtherAmount: () -> Unit, onNotYet: () -> Unit, onHide: () -> Unit) {
    val isIncome = item.movementType.isInflow
    val orange = MonAviTheme.colors.systemOrange
    NoticeCard(orange.copy(alpha = 0.12f), overlay = { HideButton("Ocultar por ahora", onHide) }) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            NoticeHeader(
                if (isIncome) "💵" else "🧾",
                if (isIncome) "¿Recibiste ${item.name} hoy?" else "¿Pagaste ${item.name} hoy?",
                "Normalmente son ${money(item.amount)}. ¿Fue lo mismo?",
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PillButton("Sí, ${money(item.amount)}", onConfirm, tint = orange)
                PillButton("Fue otro monto", onOtherAmount, style = PillStyle.Bordered)
                PillButton("Aún no", onNotYet, style = PillStyle.Borderless, textColor = MonAviTheme.colors.secondaryLabel)
            }
        }
    }
}

// ---- Misión de bienvenida (WelcomeMissionCard.swift)

@Composable
internal fun WelcomeMissionCard(
    status: WelcomeMissionStatus,
    isClaiming: Boolean,
    onAddExpense: () -> Unit,
    onScanInvoice: () -> Unit,
    onAddBudget: () -> Unit,
    onClaim: () -> Unit,
    onHide: () -> Unit,
) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val shape = ContinuousRoundedShape(18.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(MonAviBrand.primary.copy(alpha = 0.08f))
            .border(1.dp, MonAviBrand.primary.copy(alpha = 0.25f), shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("🎯", style = type.headline)
            Text("Misión de bienvenida", style = type.headline.weight(FontWeight.Bold).rounded(), color = colors.label, modifier = Modifier.weight(1f))
            Text("${status.doneCount} de 3", style = type.subheadline.weight(FontWeight.SemiBold).monospacedDigit(), color = MonAviBrand.primaryDark)
            Box(
                Modifier.size(26.dp).clip(CircleShape).background(colors.systemBackground.copy(alpha = 0.7f)).iosClickable(onClick = onHide)
                    .semantics { contentDescription = "Ocultar misión de bienvenida" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Close, null, tint = colors.secondaryLabel, modifier = Modifier.size(12.dp)) }
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(MonAviShapes.capsule).background(MonAviBrand.primary.copy(alpha = 0.15f))) {
            Box(Modifier.fillMaxWidth(status.doneCount / 3f).fillMaxHeight().clip(MonAviShapes.capsule).background(MonAviBrand.primary))
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MissionTask(status.expenses >= 3, "Anota 3 gastos (${minOf(status.expenses, 3)}/3)", Icons.Filled.EditNote, onAddExpense)
            MissionTask(status.invoice, "Escanea tu primera factura", Icons.Filled.QrCodeScanner, onScanInvoice)
            MissionTask(status.budget, "Crea un presupuesto", Icons.Filled.AccountBalanceWallet, onAddBudget)
        }
        if (status.isComplete) {
            Row(
                Modifier.fillMaxWidth().clip(MonAviShapes.capsule).background(MonAviBrand.primary).iosClickable(enabled = !isClaiming, onClick = onClaim).padding(vertical = 13.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isClaiming) {
                    app.monavi.ui.components.IosActivityIndicator(color = Color.White)
                } else {
                    Text("🎁 Reclamar mi premio", style = type.headline, color = Color.White)
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CardGiftcard, null, tint = colors.secondaryLabel, modifier = Modifier.size(15.dp))
                Text(
                    status.reward?.let { "Premio: $it" } ?: "Premio: ${Cashback.format(status.cashbackCents)} de cashback",
                    style = type.footnote.weight(FontWeight.SemiBold),
                    color = colors.secondaryLabel,
                )
            }
        }
    }
}

@Composable
private fun MissionTask(done: Boolean, title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val colors = MonAviTheme.colors
    Row(
        Modifier.fillMaxWidth().iosClickable(enabled = !done, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (done) Icons.Filled.CheckCircle else icon, null, tint = if (done) MonAviBrand.primary else colors.secondaryLabel, modifier = Modifier.size(22.dp).width(24.dp))
        Text(
            title,
            style = MonAviTheme.type.subheadline.weight(FontWeight.Medium).copy(textDecoration = if (done) TextDecoration.LineThrough else null),
            color = if (done) colors.secondaryLabel else colors.label,
            modifier = Modifier.weight(1f),
        )
        if (!done) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = colors.tertiaryLabel, modifier = Modifier.size(16.dp))
    }
}

// ---- Fila de movimiento

@Composable
internal fun JournalRow(transaction: FinanceTransaction, points: Int?, modifier: Modifier = Modifier) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Row(modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Text(CategoryDisplay.emoji(transaction.category) ?: transaction.movementType.emoji, style = type.title2)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(transaction.description ?: CategoryDisplay.name(transaction.category) ?: transaction.movementType.displayName, style = type.body, color = colors.label)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(shortTime(transaction.occurredAt), style = type.caption, color = colors.secondaryLabel)
                val categoryName = CategoryDisplay.name(transaction.category)?.let { CategoryDisplay.label(it) }
                if (transaction.description != null && categoryName != null) {
                    Text("· $categoryName", style = type.caption, color = colors.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                }
                if (transaction.isFromInvoice) Icon(Icons.AutoMirrored.Filled.ReceiptLong, "Con factura", tint = colors.secondaryLabel, modifier = Modifier.size(11.dp))
                if (points != null) {
                    Text(
                        "+${Cashback.format(points)} de cashback",
                        style = type.caption2.weight(FontWeight.SemiBold),
                        color = MonAviBrand.primary,
                        maxLines = 1,
                        modifier = Modifier.clip(MonAviShapes.capsule).background(MonAviBrand.primary.copy(alpha = 0.15f)).padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
        Text(money(transaction.amount), style = type.body.weight(FontWeight.SemiBold), color = transaction.movementType.tint)
    }
}
