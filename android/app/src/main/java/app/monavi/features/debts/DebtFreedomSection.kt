package app.monavi.features.debts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.monavi.core.L
import app.monavi.core.debts.DebtPayoffPlanner
import app.monavi.core.i18n.tr
import app.monavi.data.model.Debt
import app.monavi.data.model.DebtPayoffStrategy
import app.monavi.features.insights.money
import app.monavi.features.onboarding.FormSection
import app.monavi.features.settings.SegmentedControl
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.bold
import app.monavi.ui.theme.weight
import java.math.BigDecimal

// Port de MonAvi/Features/Debts/DebtFreedomSection.swift.

/** Textos de «Tu fecha de libertad» (lógica pura, probada aparte). */
object DebtFreedomText {
    fun simulator(extra: BigDecimal, comparison: DebtPayoffPlanner.Comparison): String {
        val amount = money(extra)
        val saved = comparison.interestSaved
        val sooner = comparison.monthsSooner
        if (sooner != null) {
            if (sooner > 0) {
                return if (saved.signum() > 0) {
                    L("Pagando %@ más al mes terminas %@ antes y te ahorras %@ de intereses.", amount, DebtPayoffPlanner.durationText(sooner), money(saved))
                } else {
                    L("Pagando %@ más al mes terminas %@ antes.", amount, DebtPayoffPlanner.durationText(sooner))
                }
            }
            return if (saved.signum() > 0) {
                L("Pagando %@ más al mes te ahorras %@ de intereses.", amount, money(saved))
            } else {
                L("Pagando %@ más al mes terminas en la misma fecha.", amount)
            }
        }
        val months = comparison.withExtra.months
        if (months != null) return L("Pagando %@ más al mes sí terminas: en %@.", amount, DebtPayoffPlanner.durationText(months))
        return L("Con %@ más al mes todavía no alcanza para cubrir los intereses.", amount)
    }

    fun footnote(items: List<DebtPayoffPlanner.Item>): String {
        var text = L("Con tus pagos mínimos y tus tasas de interés. Cuando terminas una deuda, lo que pagabas en ella pasa a la siguiente.")
        if (items.any { it.monthlyRate.signum() == 0 }) {
            text += L(" A alguna deuda le falta la tasa de interés: agrégala en Editar para que el cálculo sea exacto.")
        }
        return text
    }
}

/**
 * «Tu fecha de libertad» (1.1.5) en Deudas: cuándo queda sin deudas, cuándo termina cada una y
 * qué pasa si paga algo más al mes. `extra` se recuerda en el teléfono ("monavi.debtExtraPayment").
 */
@Composable
fun DebtFreedomSection(debts: List<Debt>, strategy: DebtPayoffStrategy, extra: BigDecimal, onExtraChange: (BigDecimal) -> Unit, now: java.time.Instant = java.time.Instant.now()) {
    val items = DebtPayoffPlanner.items(debts)
    if (items.isEmpty()) return
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val comparison = DebtPayoffPlanner.compare(items, extra, strategy)
    val plan = if (extra.signum() > 0) comparison.withExtra else comparison.base
    val options = listOf(BigDecimal.ZERO) + DebtPayoffPlanner.extraOptions
    val selected = options.firstOrNull { it.compareTo(extra) == 0 } ?: BigDecimal.ZERO

    FormSection(header = tr("Tu fecha de libertad"), footer = DebtFreedomText.footnote(items)) {
        row {
            Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val months = plan.months
                if (months != null) {
                    Text(
                        L("🎉 Sin deudas en %@", DebtPayoffPlanner.monthText(DebtPayoffPlanner.date(months, now))),
                        style = type.title3.bold(),
                        color = colors.label,
                    )
                    Text(L("En %@, si sigues pagando así.", DebtPayoffPlanner.durationText(months)), style = type.footnote, color = colors.secondaryLabel)
                } else {
                    Text(tr("⚠️ Con lo que pagas hoy no terminas"), style = type.title3.bold(), color = colors.systemRed)
                    Text(
                        tr("En alguna deuda el interés es más que el pago. Sube el pago de esa deuda o prueba pagar algo extra."),
                        style = type.footnote,
                        color = colors.secondaryLabel,
                    )
                }
            }
        }
        DebtPayoffPlanner.order(items, strategy).forEach { item ->
            row {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(item.name, style = type.subheadline, color = colors.label, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    val months = plan.monthsByDebt[item.id]
                    if (months != null) {
                        Text(
                            DebtPayoffPlanner.monthText(DebtPayoffPlanner.date(months, now)),
                            style = type.subheadline.weight(FontWeight.SemiBold),
                            color = colors.label,
                        )
                    } else {
                        Text(tr("No termina"), style = type.subheadline.weight(FontWeight.SemiBold), color = colors.systemRed)
                    }
                }
            }
        }
        row {
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("¿Y si pagas más cada mes?"), style = type.subheadline.weight(FontWeight.SemiBold), color = colors.label)
                SegmentedControl(
                    options = options,
                    selected = selected,
                    label = { if (it.signum() == 0) tr("Nada") else "+${money(it)}" },
                    onSelect = onExtraChange,
                )
                if (extra.signum() > 0) {
                    Text(
                        DebtFreedomText.simulator(extra, comparison),
                        style = type.footnote.weight(FontWeight.SemiBold),
                        color = MonAviBrand.primary,
                    )
                }
            }
        }
    }
}
