package app.monavi.features.bills

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.monavi.core.AppCountry
import app.monavi.core.L
import app.monavi.core.SpanishDates
import app.monavi.core.i18n.tr
import app.monavi.data.Backend
import app.monavi.data.model.Account
import app.monavi.data.model.Bill
import app.monavi.data.model.BillDateFormat
import app.monavi.data.model.BillPriority
import app.monavi.data.model.MovementType
import app.monavi.data.model.NewBill
import app.monavi.data.model.PaymentAdviceItem
import app.monavi.data.model.TransactionCategory
import app.monavi.features.budgets.CapsuleButton
import app.monavi.features.budgets.CardSection
import app.monavi.features.budgets.DateRow
import app.monavi.features.budgets.EmptyStateView
import app.monavi.features.budgets.FormFieldRow
import app.monavi.features.budgets.IosDatePickerDialog
import app.monavi.features.budgets.LargeTitleListPage
import app.monavi.features.budgets.ListSeparator
import app.monavi.features.budgets.SheetForm
import app.monavi.features.budgets.SheetLargeHeader
import app.monavi.features.budgets.ToolbarIconButton
import app.monavi.features.budgets.ToolbarTextButton
import app.monavi.features.budgets.appMoney
import app.monavi.features.settings.ErrorAlert
import app.monavi.features.settings.GlassCircleButton
import app.monavi.features.settings.IosSheet
import app.monavi.features.settings.MenuPickerRow
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.IosTextField
import app.monavi.ui.components.SwipeActionsRow
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId

// Port de BillsView.swift, AddBillView.swift y PaymentAdviceView.swift.

/** «Cuentas por pagar» (se abre desde Ajustes / Hoy). */
@Composable
fun BillsEntry(onBack: () -> Unit) {
    BillsScreen(onBack = onBack)
}

@Composable
fun BillsScreen(
    onBack: () -> Unit,
    viewModel: BillsViewModel = remember { BillsViewModel() },
    userId: () -> String? = { Backend.userId },
) {
    val scope = rememberCoroutineScope()
    var isAdding by remember { mutableStateOf(false) }
    fun refresh() {
        val id = userId() ?: return
        scope.launch { viewModel.refresh(id) }
    }
    LaunchedEffect(Unit) { refresh() }
    BillsContent(
        pending = viewModel.pending,
        isLoading = viewModel.isLoading,
        onBack = onBack,
        onAdd = { isAdding = true },
        onMarkPaid = { bill ->
            val id = userId()
            if (id != null) scope.launch { runCatching { viewModel.markPaid(bill, id) } }
        },
        onDelete = { bill -> scope.launch { runCatching { viewModel.delete(bill) } } },
        onRefresh = ::refresh,
    )
    if (isAdding) {
        IosSheet(onDismissRequest = { isAdding = false }) {
            AddBillForm(viewModel, viewModel.accounts, userId, onDismiss = { isAdding = false })
        }
    }
    ErrorAlert(viewModel.errorMessage, onDismiss = { viewModel.errorMessage = null })
}

@Composable
fun BillsContent(
    pending: List<Bill>,
    isLoading: Boolean,
    onBack: () -> Unit,
    onAdd: () -> Unit = {},
    onMarkPaid: (Bill) -> Unit = {},
    onDelete: (Bill) -> Unit = {},
    onRefresh: () -> Unit = {},
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
) {
    BackHandler(onBack = onBack)
    LargeTitleListPage(
        title = tr("Cuentas por pagar"),
        leading = { GlassCircleButton(Icons.AutoMirrored.Filled.ArrowBackIos, tr("Atrás"), onBack) },
        trailing = { ToolbarIconButton(Icons.Filled.Add, tr("Agregar cuenta por pagar"), onAdd) },
        onRefresh = onRefresh,
    ) {
        if (pending.isEmpty() && !isLoading) {
            CardSection {
                EmptyStateView(
                    tr("Sin cuentas por pagar"),
                    Icons.Filled.Inbox,
                    tr("Agrega una factura o recibo pendiente para que MonAvi te ayude a priorizar los pagos."),
                )
            }
        }
        if (pending.isNotEmpty()) {
            val rowBackground = MonAviTheme.colors.secondarySystemGroupedBackground
            Column(Modifier.fillMaxWidth().padding(horizontal = MonAviDimens.screenPadding).clip(MonAviShapes.sm)) {
                pending.forEachIndexed { index, bill ->
                    key(bill.id) {
                        SwipeActionsRow(onEdit = null, onDelete = { onDelete(bill) }, rowBackground = rowBackground) {
                            BillRow(bill, onMarkPaid, now, zone)
                        }
                    }
                    if (index < pending.lastIndex) ListSeparator()
                }
            }
        }
    }
}

/** `bill.dueDateValue.formatted(date: .abbreviated)` con locale español: "8 dic 2026". */
internal fun billDueText(bill: Bill, zone: ZoneId = ZoneId.systemDefault()): String =
    SpanishDates.format(bill.dueDateValue, zone, "d MMM yyyy")

@Composable
private fun BillRow(bill: Bill, onMarkPaid: (Bill) -> Unit, now: Instant, zone: ZoneId) {
    val colors = MonAviTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(bill.name, style = MonAviTheme.type.body, color = colors.label)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(billDueText(bill, zone), style = MonAviTheme.type.caption, color = colors.secondaryLabel)
                if (bill.isOverdue(now, zone)) {
                    Text(tr("Vencida"), style = MonAviTheme.type.caption.weight(FontWeight.SemiBold), color = colors.systemRed)
                }
            }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(appMoney(bill.amount), style = MonAviTheme.type.body.weight(FontWeight.Medium), color = colors.label)
            Text(
                bill.priority.displayName,
                style = MonAviTheme.type.caption2,
                color = colors.label,
                modifier = Modifier.clip(MonAviShapes.capsule).background(colors.tertiarySystemFill).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Box(
            Modifier
                .iosClickable { onMarkPaid(bill) }
                .semantics { contentDescription = tr("Marcar como pagada") },
        ) {
            Icon(Icons.Filled.CheckCircle, null, tint = colors.systemGreen, modifier = Modifier.size(28.dp))
        }
    }
}

/** «Nueva cuenta por pagar». */
@Composable
internal fun AddBillForm(
    viewModel: BillsViewModel,
    accounts: List<Account>,
    userId: () -> String?,
    onDismiss: () -> Unit,
    initialDueDate: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf(initialDueDate) }
    var category by remember { mutableStateOf(TransactionCategory.OTHER) }
    var movementType by remember { mutableStateOf(MovementType.GASTO) }
    var priority by remember { mutableStateOf(BillPriority.NORMAL) }
    var selectedAccountId by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var pickingDate by remember { mutableStateOf(false) }
    LaunchedEffect(accounts) { if (selectedAccountId == null) selectedAccountId = accounts.firstOrNull()?.id }

    fun save() {
        val id = userId() ?: return
        val accountId = selectedAccountId ?: return
        val amount = AppCountry.parseAmount(amountText) ?: return
        scope.launch {
            isSaving = true
            try {
                viewModel.add(NewBill(id, accountId, name, amount, BillDateFormat.string(dueDate), category.raw, movementType, priority))
                onDismiss()
            } catch (e: Exception) {
                errorMessage = e.localizedMessage ?: e.toString()
            } finally {
                isSaving = false
            }
        }
    }

    val canSave = name.isNotEmpty() && amountText.isNotEmpty() && selectedAccountId != null && !isSaving
    SheetForm(
        header = {
            SheetLargeHeader(
                tr("Nueva cuenta por pagar"),
                leading = { ToolbarTextButton(tr("Cancelar"), onDismiss) },
                trailing = { ToolbarTextButton(tr("Guardar"), ::save, enabled = canSave, prominent = true) },
            )
        },
    ) {
        CardSection {
            FormFieldRow { IosTextField(name, { name = it }, tr("Nombre (ej. Recibo de luz)")) }
            ListSeparator()
            FormFieldRow { IosTextField(amountText, { amountText = it }, tr("Monto"), keyboardType = KeyboardType.Decimal) }
            ListSeparator()
            DateRow(tr("Vence"), SpanishDates.format(dueDate, zone, "d MMM yyyy")) { pickingDate = true }
            ListSeparator()
            MenuPickerRow(
                title = tr("Cuenta"),
                selected = selectedAccountId,
                options = accounts.map { it.id },
                label = { id -> accounts.firstOrNull { it.id == id }?.name ?: "" },
                onSelect = { selectedAccountId = it },
            )
            ListSeparator()
            MenuPickerRow(
                title = tr("Tipo"),
                selected = movementType,
                options = listOf(MovementType.GASTO, MovementType.PAGO_PROVEEDOR),
                label = { if (it == MovementType.GASTO) tr("Gasto") else tr("Pago a proveedor") },
                onSelect = { movementType = it },
            )
            ListSeparator()
            MenuPickerRow(
                title = tr("Categoría"),
                selected = category,
                options = TransactionCategory.entries,
                label = { "${it.emoji} ${it.displayName}" },
                onSelect = { category = it },
            )
            ListSeparator()
            MenuPickerRow(
                title = tr("Prioridad"),
                selected = priority,
                options = BillPriority.entries,
                label = { it.displayName },
                onSelect = { priority = it },
            )
            errorMessage?.let {
                ListSeparator()
                FormFieldRow { Text(it, style = MonAviTheme.type.body, color = MonAviTheme.colors.systemRed) }
            }
        }
    }
    if (pickingDate) {
        IosDatePickerDialog(dueDate, onDismiss = { pickingDate = false }, onConfirm = {
            dueDate = it
            pickingDate = false
        }, zone = zone)
    }
}

// MARK: - Consejo de pago (PaymentAdviceView)

/**
 * El pop-up del diferenciador de MonAvi: tras registrar un ingreso (grupo B lo presenta),
 * el plan de pago priorizado y un botón para pagar cada una ahí mismo.
 */
@Composable
fun PaymentAdviceEntry(advice: String, items: List<PaymentAdviceItem>, userId: String, onDismiss: () -> Unit) {
    IosSheet(onDismissRequest = onDismiss) {
        PaymentAdviceContent(advice, items, userId, onDismiss)
    }
}

@Composable
internal fun PaymentAdviceContent(
    advice: String,
    initialItems: List<PaymentAdviceItem>,
    userId: String,
    onDismiss: () -> Unit,
    backend: BillsBackend = BillsBackend.Supabase,
) {
    val colors = MonAviTheme.colors
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf(initialItems) }
    var payingId by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun markPaid(item: PaymentAdviceItem) {
        scope.launch {
            payingId = item.id
            try {
                backend.markAdvicePaid(item, userId)
                items = items.filterNot { it.id == item.id }
            } catch (e: Exception) {
                errorMessage = L("No se pudo registrar el pago: %@", e.localizedMessage ?: e.toString())
            } finally {
                payingId = null
            }
        }
    }

    Column(Modifier.fillMaxSize().background(colors.systemGroupedBackground)) {
        SheetLargeHeader(tr("Consejo de MonAvi"), trailing = { ToolbarTextButton(tr("Listo"), onDismiss, prominent = true) })
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 32.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(MonAviDimens.listSectionSpacing),
        ) {
            CardSection {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text("💡", style = MonAviTheme.type.title2)
                    Text(advice, style = MonAviTheme.type.subheadline, color = colors.label)
                }
            }
            CardSection(header = tr("En qué orden pagar")) {
                items.forEachIndexed { index, item ->
                    if (index > 0) ListSeparator()
                    AdviceRow(item, payingId) { markPaid(item) }
                }
            }
            errorMessage?.let {
                CardSection { FormFieldRow { Text(it, style = MonAviTheme.type.caption, color = colors.systemRed) } }
            }
        }
    }
}

@Composable
private fun AdviceRow(item: PaymentAdviceItem, payingId: String?, onPay: () -> Unit) {
    val colors = MonAviTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(MonAviBrand.primary.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Text("${item.rank}", style = MonAviTheme.type.headline, color = colors.label)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(item.name, style = MonAviTheme.type.body.weight(FontWeight.Medium), color = colors.label)
            Text(item.dueInfo, style = MonAviTheme.type.caption, color = colors.secondaryLabel)
            Text(item.reason, style = MonAviTheme.type.caption, color = colors.secondaryLabel)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(appMoney(BigDecimal.valueOf(item.amount)), style = MonAviTheme.type.body.weight(FontWeight.SemiBold), color = colors.label)
            if (payingId == item.id) {
                IosActivityIndicator()
            } else {
                CapsuleButton(tr("Pagar"), onClick = onPay, small = true, enabled = payingId == null, textStyle = MonAviTheme.type.subheadline)
            }
        }
    }
}
