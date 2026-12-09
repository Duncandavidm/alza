package app.monavi.features.debts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.monavi.core.CreditCardSchedule
import app.monavi.core.L
import app.monavi.core.i18n.tr
import app.monavi.core.trimSwift
import app.monavi.data.Backend
import app.monavi.data.model.Debt
import app.monavi.data.model.InvoiceDateFormat
import app.monavi.data.model.NewDebt
import app.monavi.features.insights.localizedDescription
import app.monavi.features.onboarding.FormSection
import app.monavi.features.onboarding.FormToggle
import app.monavi.features.settings.GlassTextButton
import app.monavi.features.settings.IosSheet
import app.monavi.features.insights.GroupDSheetNavBar
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.IosTextField
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviTheme
import kotlinx.coroutines.launch

// Port de MonAvi/Features/Debts/AddDebtView.swift.

/** Estado del formulario "Nueva deuda" / "Editar deuda". */
data class AddDebtForm(
    val creditor: String = "",
    val card: CreditCardFieldsDraft = CreditCardFieldsDraft(),
    val isOverdue: Boolean = false,
) {
    val isValid: Boolean
        get() = creditor.trimSwift().isNotEmpty() && (card.used?.signum() ?: -1) >= 0

    companion object {
        fun from(existing: Debt?): AddDebtForm =
            if (existing == null) AddDebtForm() else AddDebtForm(existing.creditor, CreditCardFieldsDraft.from(existing), existing.isOverdue)
    }
}

/** Nueva deuda o editar una existente (tarjeta, préstamo, sobregiro), como hoja. */
@Composable
fun AddDebtSheet(viewModel: DebtsViewModel, existing: Debt? = null, onDismiss: () -> Unit) {
    var form by remember(existing?.id) { mutableStateOf(AddDebtForm.from(existing)) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun save() {
        val userId = Backend.userId ?: return
        val used = form.card.used ?: return
        scope.launch {
            isSaving = true
            val card = form.card
            val paymentDay = if (card.hasPaymentDay) card.paymentDay else null
            val dueDate = paymentDay?.let { CreditCardSchedule.nextDueDate(it) }?.let { InvoiceDateFormat.string(it) }
            val limit = card.limit?.takeIf { it.signum() > 0 }
            val creditor = form.creditor.trim { it == ' ' || it == '\t' }
            try {
                if (existing != null) {
                    viewModel.update(
                        existing,
                        creditor = creditor,
                        balance = used,
                        creditLimit = limit,
                        interestRateMonthly = card.monthlyRate,
                        minimumPayment = card.minimum,
                        paymentDay = paymentDay,
                        statementDay = if (card.hasStatementDay) card.statementDay else null,
                        dueDate = dueDate,
                        isOverdue = form.isOverdue,
                    )
                } else {
                    viewModel.add(
                        NewDebt(
                            userId = userId,
                            creditor = creditor,
                            balance = used,
                            creditLimit = limit,
                            interestRateMonthly = card.monthlyRate,
                            minimumPayment = card.minimum,
                            dueDate = dueDate,
                            isOverdue = form.isOverdue,
                            paymentDay = paymentDay,
                            statementDay = if (card.hasStatementDay) card.statementDay else null,
                        )
                    )
                }
                isSaving = false
                onDismiss()
            } catch (e: Exception) {
                isSaving = false
                errorMessage = L("No se pudo guardar: %@", e.localizedDescription())
            }
        }
    }

    IosSheet(onDismissRequest = onDismiss) {
        AddDebtContent(
            title = if (existing == null) L("Nueva deuda") else L("Editar deuda"),
            form = form,
            onChange = { form = it },
            isSaving = isSaving,
            errorMessage = errorMessage,
            onCancel = onDismiss,
            onSave = ::save,
        )
    }
}

/** El formulario sin estado (también lo usan las capturas). */
@Composable
fun AddDebtContent(
    title: String,
    form: AddDebtForm,
    onChange: (AddDebtForm) -> Unit,
    isSaving: Boolean,
    errorMessage: String?,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        GroupDSheetNavBar(
            title,
            leading = { GlassTextButton(tr("Cancelar"), onCancel) },
            trailing = {
                if (isSaving) {
                    IosActivityIndicator()
                } else {
                    GlassTextButton(tr("Guardar"), onSave, enabled = form.isValid, prominent = true)
                }
            },
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(MonAviDimens.listSectionSpacing),
        ) {
            FormSection(header = tr("Deuda")) {
                row { IosTextField(form.creditor, { onChange(form.copy(creditor = it)) }, tr("Nombre (ej. Tarjeta del banco)")) }
            }
            CreditCardFieldsSections(form.card, { onChange(form.copy(card = it)) }, limitIsOptional = true)
            FormSection {
                row { FormToggle(tr("Está en mora / atrasada"), form.isOverdue) { onChange(form.copy(isOverdue = it)) } }
            }
            if (errorMessage != null) {
                FormSection { row { Text(errorMessage, style = MonAviTheme.type.body, color = MonAviTheme.colors.systemRed) } }
            }
        }
    }
}
