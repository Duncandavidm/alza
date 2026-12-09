package app.monavi.features.onboarding

import app.monavi.core.FinancialSnapshot
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.ui.components.IosProgressBar
import app.monavi.ui.components.ScaledText
import app.monavi.ui.theme.IosMotion
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.bold
import app.monavi.ui.theme.weight
import java.math.BigDecimal
import app.monavi.core.i18n.tr

/** `FinancialSnapshot.Health.color`. */
@Composable
fun FinancialSnapshot.Health.color(): Color = when (this) {
    FinancialSnapshot.Health.AT_RISK -> MonAviTheme.colors.systemRed
    FinancialSnapshot.Health.NEEDS_WORK -> MonAviTheme.colors.systemOrange
    FinancialSnapshot.Health.ON_TRACK -> Color(0xFFD9A600)
    FinancialSnapshot.Health.HEALTHY -> MonAviBrand.primary
}

/**
 * Las secciones de "Tu foto financiera" (Shared/FinancialSnapshotView.swift
 * `FinancialSnapshotSections`), para el último paso del onboarding y para
 * "Tu salud financiera" de Análisis. Es vista (core solo tiene la lógica,
 * `core.FinancialSnapshot`), así que vive aquí.
 */
@Composable
fun FinancialSnapshotSections(snapshot: FinancialSnapshot, name: String = "", showRevisitHint: Boolean = true, animate: Boolean = true) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    FormSection {
        row {
            Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (snapshot.hasEnoughData) {
                    Text(
                        if (name.isEmpty()) tr("Tu salud financiera") else tr("%@, tu salud financiera", name),
                        style = type.subheadline.weight(FontWeight.SemiBold),
                        color = colors.secondaryLabel,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(snapshot.health.emoji, fontSize = 34.sp)
                        Text(snapshot.health.title, style = type.title.bold(), color = snapshot.health.color())
                    }
                    Text(snapshot.health.summary, style = type.subheadline, color = colors.label)
                    HealthLevelLadder(snapshot.health, Modifier.padding(top = 2.dp))
                } else {
                    Text("🩺", fontSize = 44.sp)
                    Text(tr("Anota tus ingresos para conocer tu salud financiera"), style = type.title3.bold(), color = colors.label)
                }
                Text(snapshot.sourceText, style = type.footnote, color = colors.secondaryLabel)
            }
        }
    }
    if (snapshot.hasEnoughData) {
        val next = snapshot.health.next
        FormSection(header = if (next != null) tr("Para pasar a %@ %@", next.emoji, next.title) else tr("Tu siguiente reto")) {
            row { SnapshotLineRow(snapshot.nextStep, bold = true) }
        }
        FormSection(header = tr("Lo que medimos")) {
            snapshot.indicators.forEach { indicator ->
                row {
                    Row(Modifier.padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(indicator.level.color()))
                        Text(indicator.title, style = type.subheadline, color = colors.label)
                        Spacer(Modifier.weight(1f))
                        Text(indicator.value, style = type.subheadline.weight(FontWeight.SemiBold), color = colors.label, textAlign = TextAlign.End)
                    }
                }
            }
        }
    }
    snapshot.debtAlert?.let { alert ->
        FormSection { row { DebtAlertCard(alert) } }
    }
    if (snapshot.totalDebt.signum() > 0) {
        FormSection(header = tr("Tus deudas frente a tus ingresos")) { row { DebtVersusIncomeRows(snapshot) } }
    }
    if (snapshot.income.signum() > 0) {
        FormSection(header = tr("A dónde va tu ingreso fijo")) { row { MoneySplitBar(snapshot, animate) } }
    }
    snapshot.creditUtilization?.let { utilization ->
        val zero = BigDecimal.ZERO
        FormSection(header = tr("Uso de tus tarjetas")) {
            row {
                CreditUseRow(
                    utilization,
                    snapshot.debts.filter { (it.creditLimit ?: zero).signum() > 0 }.fold(zero) { a, d -> a + d.balance },
                    snapshot.debts.fold(zero) { a, d -> a + (d.creditLimit ?: zero) },
                )
            }
        }
    }
    FormSection(header = tr("Lo que vemos")) {
        snapshot.observations.forEach { line -> row { SnapshotLineRow(line) } }
    }
    FormSection(
        header = tr("Cómo vamos a mejorar"),
        footer = if (showRevisitHint) {
            tr("MonAvi te va a recordar tus pagos fijos y te avisará cómo vas. Puedes volver a ver este análisis en Análisis > Tu salud financiera.")
        } else {
            tr("Se calcula con tus pagos fijos, deudas y cuentas en MonAvi. Si algo cambió, actualízalo y vuelve aquí.")
        },
    ) {
        snapshot.plan.forEach { line -> row { SnapshotLineRow(line, bold = true) } }
    }
}

@Composable
fun HealthLevelLadder(current: FinancialSnapshot.Health, modifier: Modifier = Modifier) {
    Column(
        modifier.clearAndSetSemantics { contentDescription = tr("Nivel: %@", current.title) },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            FinancialSnapshot.Health.entries.forEach { level ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(if (level == current) 10.dp else 8.dp)
                        .clip(CircleShape)
                        .background(level.color().copy(alpha = if (level == current) 1f else 0.2f)),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            FinancialSnapshot.Health.entries.forEach { level ->
                ScaledText(
                    level.title,
                    style = MonAviTheme.type.caption2.weight(if (level == current) FontWeight.Bold else FontWeight.Normal),
                    color = if (level == current) level.color() else MonAviTheme.colors.secondaryLabel,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SnapshotLineRow(line: FinancialSnapshot.Line, bold: Boolean = false) {
    Row(Modifier.padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(line.emoji, style = MonAviTheme.type.body)
        Text(
            line.text,
            style = if (bold) MonAviTheme.type.subheadline.weight(FontWeight.SemiBold) else MonAviTheme.type.subheadline,
            color = MonAviTheme.colors.label,
            modifier = Modifier.padding(top = 1.dp),
        )
    }
}

@Composable
private fun MoneySplitBar(snapshot: FinancialSnapshot, animate: Boolean) {
    data class Part(val id: String, val value: BigDecimal, val color: Color)
    val free = maxOf(snapshot.freeMoney, BigDecimal.ZERO)
    val parts = listOf(
        Part(tr("Gastos fijos"), snapshot.fixedExpenses, Color(0xFF3D78D9)),
        Part(tr("Deudas"), snapshot.debtPayments, Color(0xFFED8C2E)),
        Part(tr("Libre"), free, MonAviBrand.primary),
    ).filter { it.value.signum() > 0 }
    val total = maxOf(parts.fold(BigDecimal.ZERO) { a, p -> a + p.value }, BigDecimal.ONE)
    val appeared = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) { appeared.animateTo(1f, IosMotion.easeOut(0.8f, 0.15f)) }
    val type = MonAviTheme.type
    Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(14.dp)) {
            val width = maxWidth
            Row(
                Modifier.width(width * appeared.value).clip(RoundedCornerShape(0.dp)),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                parts.forEach { part ->
                    val share = part.value.dv(total).toFloat()
                    Box(
                        Modifier
                            .width(maxOf(width * share - 2.dp, 4.dp))
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(part.color),
                    )
                }
            }
        }
        parts.forEach { part ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(part.color))
                Text(part.id, style = type.subheadline, color = MonAviTheme.colors.label)
                Spacer(Modifier.weight(1f))
                Text(FinancialSnapshot.money(part.value), style = type.subheadline.weight(FontWeight.SemiBold), color = MonAviTheme.colors.label)
                Text(
                    FinancialSnapshot.percent(part.value.dv(maxOf(snapshot.income, BigDecimal.ONE)).toDouble()),
                    style = type.subheadline,
                    color = MonAviTheme.colors.secondaryLabel,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(44.dp),
                )
            }
        }
        if (snapshot.freeMoney.signum() < 0) {
            Text(
                tr("Te faltan %@ al mes para cubrir lo fijo.", FinancialSnapshot.money(snapshot.freeMoney.negate())),
                style = type.footnote.weight(FontWeight.SemiBold),
                color = MonAviTheme.colors.systemRed,
            )
        }
    }
}

@Composable
private fun CreditUseRow(utilization: Double, balance: BigDecimal, limit: BigDecimal) {
    val color = when {
        utilization > 0.7 -> MonAviTheme.colors.systemRed
        utilization > 0.3 -> MonAviTheme.colors.systemOrange
        else -> MonAviBrand.primary
    }
    val type = MonAviTheme.type
    Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Usas el %@ de tu cupo", FinancialSnapshot.percent(utilization)), style = type.subheadline.weight(FontWeight.SemiBold), color = MonAviTheme.colors.label)
            Spacer(Modifier.weight(1f))
            Text(tr("%1$@ de %2$@", FinancialSnapshot.money(balance), FinancialSnapshot.money(limit)), style = type.footnote, color = MonAviTheme.colors.secondaryLabel)
        }
        IosProgressBar(utilization.coerceAtMost(1.0).toFloat(), tint = color)
        Text(
            if (utilization > 0.3) tr("Lo ideal es usar menos del 30%: cuida tu historial de crédito.") else tr("Bien: estás por debajo del 30% recomendado."),
            style = type.caption,
            color = MonAviTheme.colors.secondaryLabel,
        )
    }
}

@Composable
private fun DebtAlertCard(alert: FinancialSnapshot.Alert) {
    Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Filled.Warning, null, tint = MonAviTheme.colors.systemRed, modifier = Modifier.size(22.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(alert.title, style = MonAviTheme.type.subheadline.weight(FontWeight.Bold), color = MonAviTheme.colors.label)
            Text(alert.message, style = MonAviTheme.type.footnote, color = MonAviTheme.colors.label)
        }
    }
}

@Composable
private fun DebtVersusIncomeRows(snapshot: FinancialSnapshot) {
    val levelColor = when (snapshot.debtLevel) {
        FinancialSnapshot.DebtLevel.CRITICAL, FinancialSnapshot.DebtLevel.HIGH -> MonAviTheme.colors.systemRed
        FinancialSnapshot.DebtLevel.CAUTION -> MonAviTheme.colors.systemOrange
        else -> MonAviBrand.primary
    }
    val type = MonAviTheme.type
    Column(Modifier.padding(vertical = 4.dp).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row {
            Text(snapshot.debtLevel.title, style = type.subheadline.weight(FontWeight.Bold), color = levelColor)
            Spacer(Modifier.weight(1f))
            Text(FinancialSnapshot.money(snapshot.totalDebt), style = type.subheadline.weight(FontWeight.SemiBold), color = MonAviTheme.colors.label)
        }
        snapshot.debtToIncome?.let {
            Text(tr("Debes el %@ de lo que ganas en un mes.", FinancialSnapshot.percent(it)), style = type.footnote, color = MonAviTheme.colors.label)
        }
        snapshot.paymentShare?.let { payments ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row {
                    Text(tr("Pagos de deudas"), style = type.footnote, color = MonAviTheme.colors.label)
                    Spacer(Modifier.weight(1f))
                    Text(tr("%@ de tus ingresos", FinancialSnapshot.percent(payments)), style = type.footnote.weight(FontWeight.SemiBold), color = MonAviTheme.colors.label)
                }
                IosProgressBar((payments / 0.6).coerceAtMost(1.0).toFloat(), tint = levelColor)
                Text(
                    tr("Sano: menos de 20% · Cuidado: 20 a 36% · Sobreendeudado: más de 36% de tus ingresos"),
                    style = type.caption2,
                    color = MonAviTheme.colors.secondaryLabel,
                )
            }
        }
    }
}
