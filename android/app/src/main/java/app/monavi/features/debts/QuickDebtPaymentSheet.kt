package app.monavi.features.debts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.monavi.core.L
import app.monavi.core.PrimaryAccount
import app.monavi.core.RecurringAmountParser
import app.monavi.core.i18n.tr
import app.monavi.core.roundedTo
import app.monavi.core.swiftDescription
import app.monavi.data.Backend
import app.monavi.data.model.Account
import app.monavi.data.model.Debt
import app.monavi.data.model.DebtStatus
import app.monavi.features.insights.currencyText
import app.monavi.features.insights.localizedDescription
import app.monavi.features.insights.money
import app.monavi.features.onboarding.CaptionText
import app.monavi.features.onboarding.FormSection
import app.monavi.features.settings.GlassTextButton
import app.monavi.features.settings.IosSheet
import app.monavi.features.settings.LabeledRow
import app.monavi.features.settings.MenuPickerRow
import app.monavi.features.insights.GroupDSheetNavBar
import app.monavi.ui.components.AmountField
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch
import java.math.BigDecimal

// Port de MonAvi/Features/Debts/QuickDebtPaymentView.swift.

/** Reglas de QuickDebtPaymentView (puras, probadas aparte). */
object QuickDebtPaymentLogic {
    fun activeDebts(debts: List<Debt>): List<Debt> = debts.filter { it.status != DebtStatus.PAID_OFF }

    /** No se paga una tarjeta con otra tarjeta: solo cuentas con dinero. */
    fun sourceAccounts(accounts: List<Account>): List<Account> = accounts.filter { !it.type.isLiability }

    fun defaultDebtId(active: List<Debt>, preselected: String?): String? =
        active.firstOrNull { it.id == preselected }?.id ?: active.firstOrNull()?.id

    /** Sale de la cuenta principal (1.1.2) si puede pagar; si no, de la primera del día a día. */
    fun defaultAccountId(sources: List<Account>, primaryId: String? = PrimaryAccount.id): String? =
        sources.firstOrNull { primaryId != null && it.id.equals(primaryId, ignoreCase = true) }?.id
            ?: sources.firstOrNull { !it.type.isReserve }?.id
            ?: sources.firstOrNull()?.id

    fun amount(text: String): BigDecimal = RecurringAmountParser.parse(text) ?: BigDecimal.ZERO

    /** `NSDecimalNumber(decimal: value.roundedTo(2)).stringValue`. */
    fun amountText(value: BigDecimal): String = value.roundedTo(2).swiftDescription()
}

/**
 * Pagar una tarjeta o deuda: elegir la deuda, de qué cuenta sale el dinero y cuánto. Se abre
 * desde Hoy (botón de pago o "Vence tu tarjeta"), desde Deudas y desde el aviso del día de pago.
 * `accounts` vacío = las carga ella misma. `prefilledAmount`: monto dicho por voz (1.1.2).
 * `onPaid`: avisa a Hoy que recargue (`.recurringLoggedFromNotification` en iOS).
 */
@Composable
fun QuickDebtPaymentSheet(
    onDismiss: () -> Unit,
    accounts: List<Account> = emptyList(),
    preselectedDebtId: String? = null,
    prefilledAmount: BigDecimal? = null,
    onPaid: () -> Unit = {},
) {
    val viewModel = remember { DebtsViewModel() }
    val scope = rememberCoroutineScope()
    var loadedAccounts by remember { mutableStateOf<List<Account>>(emptyList()) }
    var selectedDebtId by remember { mutableStateOf<String?>(null) }
    var selectedAccountId by remember { mutableStateOf<String?>(null) }
    var amountText by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val active = QuickDebtPaymentLogic.activeDebts(viewModel.debts)
    val sources = QuickDebtPaymentLogic.sourceAccounts(accounts.ifEmpty { loadedAccounts })

    LaunchedEffect(Unit) {
        val userId = Backend.userId ?: return@LaunchedEffect
        viewModel.refresh(userId)
        if (accounts.isEmpty()) loadedAccounts = viewModel.fetchAccounts(userId)
        val activeNow = QuickDebtPaymentLogic.activeDebts(viewModel.debts)
        selectedDebtId = selectedDebtId ?: QuickDebtPaymentLogic.defaultDebtId(activeNow, preselectedDebtId)
        selectedAccountId = selectedAccountId
            ?: QuickDebtPaymentLogic.defaultAccountId(QuickDebtPaymentLogic.sourceAccounts(accounts.ifEmpty { loadedAccounts }))
        if (amountText.isEmpty() && prefilledAmount != null && prefilledAmount.signum() > 0) {
            amountText = QuickDebtPaymentLogic.amountText(prefilledAmount)
        }
    }

    fun save() {
        val userId = Backend.userId ?: return
        val debt = active.firstOrNull { it.id == selectedDebtId } ?: return
        val accountId = selectedAccountId ?: return
        scope.launch {
            isSaving = true
            try {
                viewModel.pay(debt, QuickDebtPaymentLogic.amount(amountText), accountId, userId)
                isSaving = false
                onPaid()
                onDismiss()
            } catch (e: Exception) {
                isSaving = false
                errorMessage = e.localizedDescription()
            }
        }
    }

    IosSheet(onDismissRequest = onDismiss) {
        QuickDebtPaymentContent(
            debts = active,
            isLoading = viewModel.isLoading,
            accounts = sources,
            selectedDebtId = selectedDebtId,
            onSelectDebt = { selectedDebtId = it },
            selectedAccountId = selectedAccountId,
            onSelectAccount = { selectedAccountId = it },
            amountText = amountText,
            onAmountChange = { amountText = it },
            isSaving = isSaving,
            errorMessage = errorMessage,
            onCancel = onDismiss,
            onSave = ::save,
        )
    }
}

/** La hoja sin estado (también la usan las capturas). `debts` = solo las activas. */
@Composable
fun QuickDebtPaymentContent(
    debts: List<Debt>,
    isLoading: Boolean,
    accounts: List<Account>,
    selectedDebtId: String?,
    onSelectDebt: (String) -> Unit,
    selectedAccountId: String?,
    onSelectAccount: (String) -> Unit,
    amountText: String,
    onAmountChange: (String) -> Unit,
    isSaving: Boolean,
    errorMessage: String?,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    val colors = MonAviTheme.colors
    val selected = debts.firstOrNull { it.id == selectedDebtId }
    val amount = QuickDebtPaymentLogic.amount(amountText)
    val canSave = amount.signum() > 0 && selectedDebtId != null && selectedAccountId != null && !isSaving
    Column(Modifier.fillMaxSize()) {
        GroupDSheetNavBar(
            if (selected?.isCard == true) L("Pagar tarjeta") else L("Pago de deuda"),
            leading = { GlassTextButton(tr("Cancelar"), onCancel) },
            trailing = { GlassTextButton(tr("Registrar pago"), onSave, enabled = canSave, prominent = true) },
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(MonAviDimens.listSectionSpacing),
        ) {
            if (debts.isEmpty() && !isLoading) {
                FormSection { row { Text(tr("No tienes deudas activas registradas."), style = MonAviTheme.type.body, color = colors.secondaryLabel) } }
            } else {
                FormSection {
                    row(padded = false) {
                        if (selected != null) {
                            MenuPickerRow(
                                title = if (selected.isCard) L("Tarjeta") else L("Deuda"),
                                selected = selected,
                                options = debts,
                                label = { it.creditor },
                                onSelect = { onSelectDebt(it.id) },
                            )
                        } else {
                            LabeledRow(L("Deuda"), "")
                        }
                    }
                    if (selected != null) {
                        row(padded = false) { LabeledRow(tr("Debes"), money(selected.balance)) }
                        val limit = selected.creditLimit
                        val available = selected.availableCredit
                        if (limit != null && limit.signum() > 0 && available != null) {
                            row(padded = false) { LabeledRow(tr("Cupo disponible"), L("%@ de %@", money(available), money(limit))) }
                        }
                        selected.paymentDay?.let { day -> row(padded = false) { LabeledRow(tr("Vence"), L("el día %@ de cada mes", "$day")) } }
                    }
                }
                FormSection(header = tr("¿Cuánto pagas?")) {
                    if (selected != null) {
                        row {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                QuickAmountButton(L("Mínimo"), selected.estimatedMinimum, Modifier.weight(1f)) {
                                    onAmountChange(QuickDebtPaymentLogic.amountText(selected.estimatedMinimum))
                                }
                                QuickAmountButton(tr("Todo"), selected.balance, Modifier.weight(1f)) {
                                    onAmountChange(QuickDebtPaymentLogic.amountText(selected.balance))
                                }
                            }
                        }
                    }
                    row { AmountField(L("Monto del pago"), amountText, onAmountChange, Modifier.fillMaxWidth()) }
                    if (selected != null && amount.signum() > 0 && amount < selected.estimatedMinimum) {
                        row { CaptionText(tr("Es menos que el mínimo: puede generar recargos e intereses de mora."), color = colors.systemOrange) }
                    }
                }
                FormSection(
                    header = tr("¿De dónde sale el dinero?"),
                    footer = tr("El pago baja de esa cuenta y reduce lo que debes. No cuenta como gasto nuevo: lo que compraste con la tarjeta ya se contó."),
                ) {
                    row(padded = false) {
                        val account = accounts.firstOrNull { it.id == selectedAccountId }
                        if (account != null) {
                            MenuPickerRow(
                                title = tr("Sale de"),
                                selected = account,
                                options = accounts,
                                label = { "${it.name} · ${currencyText(it.balance, it.currency)}" },
                                onSelect = { onSelectAccount(it.id) },
                            )
                        } else {
                            LabeledRow(tr("Sale de"), "")
                        }
                    }
                }
            }
            if (errorMessage != null) {
                FormSection { row { Text(errorMessage, style = MonAviTheme.type.body, color = MonAviBrand.alert) } }
            }
        }
    }
}

/** Botón `.bordered` con la etiqueta chica y el monto ("Mínimo $25.00"). */
@Composable
private fun QuickAmountButton(label: String, value: BigDecimal, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(MonAviShapes.capsule)
            .background(MonAviBrand.primary.copy(alpha = 0.15f))
            .iosClickable(pressedAlpha = 0.7f, onClick = onClick)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MonAviTheme.type.caption, color = MonAviBrand.primary)
        Text(money(value), style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold), color = MonAviBrand.primary)
    }
}
