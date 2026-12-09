package app.monavi.features.debts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.monavi.core.CreditCardMath
import app.monavi.core.InterestPeriod
import app.monavi.core.L
import app.monavi.core.dgi.DgiInvoiceLookupLogic
import app.monavi.core.i18n.tr
import app.monavi.core.swiftDescription
import app.monavi.data.model.Debt
import app.monavi.features.insights.LabeledFieldRow
import app.monavi.features.onboarding.CaptionText
import app.monavi.features.onboarding.DayOfMonthField
import app.monavi.features.onboarding.FormSection
import app.monavi.features.onboarding.FormToggle
import app.monavi.features.settings.SegmentedControl
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import java.math.BigDecimal

// Port de MonAvi/Features/Debts/CreditCardFields.swift.

/**
 * Lo que se le pide a una tarjeta de crédito: cupo, lo usado, el disponible (se calcula solo),
 * la tasa (al año o al mes), el pago mínimo y el día de pago. Se usa en "Nueva / Editar deuda"
 * (y en "Nueva cuenta" de tipo tarjeta, de otro grupo).
 */
data class CreditCardFieldsDraft(
    val limitText: String = "",
    val usedText: String = "",
    val rateText: String = "",
    val ratePeriod: InterestPeriod = InterestPeriod.ANNUAL,
    val minimumText: String = "",
    val hasPaymentDay: Boolean = false,
    val paymentDay: Int = 15,
    /** Día de corte (1.1.5): para avisar antes y recomendar pagar el total. */
    val hasStatementDay: Boolean = false,
    val statementDay: Int = 1,
) {
    val limit: BigDecimal? get() = CreditCardMath.parse(limitText)
    val used: BigDecimal? get() = CreditCardMath.parse(usedText)
    val monthlyRate: BigDecimal? get() = CreditCardMath.monthlyRate(rateText, ratePeriod)
    val minimum: BigDecimal? get() = CreditCardMath.parse(minimumText)

    companion object {
        /** Para editar una tarjeta ya guardada (la tasa se muestra al año). */
        fun from(debt: Debt): CreditCardFieldsDraft = CreditCardFieldsDraft(
            limitText = debt.creditLimit?.let { DgiInvoiceLookupLogic.amountText(it) } ?: "",
            usedText = DgiInvoiceLookupLogic.amountText(debt.balance),
            rateText = debt.interestRateMonthly?.let { CreditCardMath.annualRate(it).swiftDescription() } ?: "",
            ratePeriod = InterestPeriod.ANNUAL,
            minimumText = debt.minimumPayment?.let { DgiInvoiceLookupLogic.amountText(it) } ?: "",
            hasPaymentDay = debt.paymentDay != null,
            paymentDay = debt.paymentDay ?: 15,
            hasStatementDay = debt.statementDay != null,
            statementDay = debt.statementDay ?: 1,
        )
    }

    /** Pie de la sección "Pago". */
    val paymentFooter: String
        get() = when {
            hasStatementDay -> L("Antes del corte te recordamos pagar el total para no pagar intereses. La fecha de corte y la de pago están en tu estado de cuenta.")
            hasPaymentDay -> L("Te avisamos 3 días antes y el mismo día, y registras de qué cuenta salió el pago.")
            else -> L("Búscala en tu estado de cuenta: los bancos suelen dar la tasa al año.")
        }
}

/** `CreditCardFieldsSections`: las secciones "Cupo" y "Pago" del formulario. */
@Composable
fun CreditCardFieldsSections(
    draft: CreditCardFieldsDraft,
    onChange: (CreditCardFieldsDraft) -> Unit,
    /** En una deuda que no es tarjeta, el cupo es opcional. */
    limitIsOptional: Boolean = false,
) {
    val colors = MonAviTheme.colors
    FormSection(header = tr("Cupo"), footer = tr("Lo ideal es usar menos del 30% del cupo.")) {
        row {
            LabeledFieldRow(
                if (limitIsOptional) L("Cupo (si es tarjeta)") else L("Cupo total"),
                tr("ej. 2000"),
                draft.limitText,
                { onChange(draft.copy(limitText = it)) },
            )
        }
        row { LabeledFieldRow(tr("Usado (lo que debes)"), tr("ej. 600"), draft.usedText, { onChange(draft.copy(usedText = it)) }) }
        val summary = CreditCardMath.summary(draft.limit, draft.used)
        if (summary != null) {
            val use = CreditCardMath.utilization(draft.limit, draft.used) ?: 0.0
            row {
                Text(
                    summary,
                    style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold),
                    color = if (use > 0.3) colors.systemOrange else MonAviBrand.primary,
                )
            }
        }
    }

    FormSection(header = tr("Pago"), footer = draft.paymentFooter) {
        row {
            SegmentedControl(
                options = InterestPeriod.entries.toList(),
                selected = draft.ratePeriod,
                label = { it.label },
                onSelect = { onChange(draft.copy(ratePeriod = it)) },
            )
        }
        row {
            val annual = draft.ratePeriod == InterestPeriod.ANNUAL
            LabeledFieldRow(
                if (annual) L("Interés al año") else L("Interés al mes"),
                if (annual) tr("ej. 24") else tr("ej. 2"),
                draft.rateText,
                { onChange(draft.copy(rateText = it)) },
                prefix = null,
                suffix = "%",
            )
        }
        val monthly = draft.monthlyRate
        if (monthly != null && monthly.signum() > 0) {
            row { CaptionText(CreditCardMath.rateText(monthly)) }
        }
        row { LabeledFieldRow(tr("Pago mínimo"), tr("opcional"), draft.minimumText, { onChange(draft.copy(minimumText = it)) }) }
        row { FormToggle(tr("Tiene día de pago cada mes"), draft.hasPaymentDay) { onChange(draft.copy(hasPaymentDay = it)) } }
        if (draft.hasPaymentDay) {
            row { Column(Modifier.fillMaxWidth()) { DayOfMonthField(L("Día de pago"), draft.paymentDay, { onChange(draft.copy(paymentDay = it)) }) } }
        }
        row { FormToggle(tr("Sé su fecha de corte"), draft.hasStatementDay) { onChange(draft.copy(hasStatementDay = it)) } }
        if (draft.hasStatementDay) {
            row { Column(Modifier.fillMaxWidth()) { DayOfMonthField(L("Día de corte"), draft.statementDay, { onChange(draft.copy(statementDay = it)) }) } }
        }
    }
}
