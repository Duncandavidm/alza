package app.monavi.features.recurring

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Sync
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.monavi.core.AppCountry
import app.monavi.core.CategoryDisplay
import app.monavi.core.L
import app.monavi.data.Backend
import app.monavi.data.model.Account
import app.monavi.data.model.MovementType
import app.monavi.data.model.NewRecurringTransaction
import app.monavi.data.model.RecurringTransaction
import app.monavi.data.model.TransactionCategory
import app.monavi.features.budgets.CardSection
import app.monavi.features.budgets.EmptyStateView
import app.monavi.features.budgets.FormFieldRow
import app.monavi.features.budgets.ListSeparator
import app.monavi.features.budgets.SheetForm
import app.monavi.features.budgets.SheetLargeHeader
import app.monavi.features.budgets.ToolbarIconButton
import app.monavi.features.budgets.ToolbarTextButton
import app.monavi.features.budgets.appMoney
import app.monavi.features.onboarding.DayOfMonthField
import app.monavi.features.settings.ErrorAlert
import app.monavi.features.settings.IosSheet
import app.monavi.features.settings.MenuPickerRow
import app.monavi.features.settings.SettingsPage
import app.monavi.ui.components.IosTextField
import app.monavi.ui.components.MovementTypeOption
import app.monavi.ui.components.MovementTypePicker
import app.monavi.ui.components.SwipeActionsRow
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch
import app.monavi.core.i18n.tr

// Port de RecurringTransactionsView.swift y AddRecurringTransactionView.swift.

/** «Recurrentes» (se abre desde Ajustes y desde el plan para equilibrarse). */
@Composable
fun RecurringEntry(onBack: () -> Unit) {
    RecurringScreen(onBack = onBack)
}

@Composable
fun RecurringScreen(
    onBack: () -> Unit,
    viewModel: RecurringViewModel = remember { RecurringViewModel() },
    userId: () -> String? = { Backend.userId },
) {
    val scope = rememberCoroutineScope()
    var isAdding by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val id = userId() ?: return@LaunchedEffect
        viewModel.refresh(id)
        viewModel.refreshAccounts(id)
    }
    RecurringContent(
        items = viewModel.items,
        isLoading = viewModel.isLoading,
        onBack = onBack,
        onAdd = { isAdding = true },
        onDelete = { item -> scope.launch { runCatching { viewModel.delete(item) } } },
    )
    if (isAdding) {
        IosSheet(onDismissRequest = { isAdding = false }) {
            AddRecurringForm(viewModel, viewModel.accounts, userId, onDismiss = { isAdding = false })
        }
    }
    ErrorAlert(viewModel.errorMessage, onDismiss = { viewModel.errorMessage = null })
}

@Composable
fun RecurringContent(
    items: List<RecurringTransaction>,
    isLoading: Boolean,
    onBack: () -> Unit,
    onAdd: () -> Unit = {},
    onDelete: (RecurringTransaction) -> Unit = {},
) {
    SettingsPage(
        title = tr("Recurrentes"),
        onBack = onBack,
        trailing = { ToolbarIconButton(Icons.Filled.Add, tr("Agregar movimiento recurrente"), onAdd) },
    ) {
        if (items.isEmpty() && !isLoading) {
            CardSection {
                EmptyStateView(
                    tr("Sin recurrentes todavía"),
                    Icons.Filled.Autorenew,
                    tr("Agrega tus pagos fijos (renta, suscripciones) y te los recordamos cada mes."),
                )
            }
        }
        if (items.isNotEmpty()) {
            val rowBackground = MonAviTheme.colors.secondarySystemGroupedBackground
            Column(Modifier.fillMaxWidth().padding(horizontal = MonAviDimens.screenPadding).clip(MonAviShapes.sm)) {
                items.forEachIndexed { index, item ->
                    key(item.id) {
                        SwipeActionsRow(onEdit = null, onDelete = { onDelete(item) }, rowBackground = rowBackground) {
                            RecurringRow(item)
                        }
                    }
                    if (index < items.lastIndex) ListSeparator(inset = 68.dp)
                }
            }
        }
    }
}

@Composable
private fun RecurringRow(item: RecurringTransaction) {
    val colors = MonAviTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(colors.secondarySystemBackground), contentAlignment = Alignment.Center) {
                Text(CategoryDisplay.emoji(item.category) ?: item.movementType.emoji, style = MonAviTheme.type.title3)
            }
            Box(
                Modifier.offset(4.dp, 4.dp).clip(CircleShape).background(MonAviBrand.primary).padding(3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Sync, null, tint = Color.White, modifier = Modifier.size(11.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(item.name, style = MonAviTheme.type.body, color = colors.label)
            Text(
                "${item.category?.let { CategoryDisplay.label(it) } ?: item.movementType.displayName} · ${item.scheduleDescription}",
                style = MonAviTheme.type.caption,
                color = colors.secondaryLabel,
            )
        }
        Text(appMoney(item.amount), style = MonAviTheme.type.body.weight(FontWeight.SemiBold), color = colors.label)
    }
}

/** Los tipos de movimiento del selector (MovementTypePicker con todos los tipos). */
@Composable
internal fun movementTypeOptions(): List<MovementTypeOption> = MovementType.entries.map {
    MovementTypeOption(it.id, it.emoji, it.displayName, if (it.isInflow) MonAviBrand.primary else MonAviBrand.alert)
}

/** «Nueva recurrente». */
@Composable
internal fun AddRecurringForm(
    viewModel: RecurringViewModel,
    accounts: List<Account>,
    userId: () -> String?,
    onDismiss: () -> Unit,
    initialName: String = "",
    initialAmount: String = "",
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initialName) }
    var amountText by remember { mutableStateOf(initialAmount) }
    var movementType by remember { mutableStateOf(MovementType.GASTO) }
    var category by remember { mutableStateOf(TransactionCategory.OTHER) }
    var dayOfMonth by remember { mutableStateOf(1) }
    var selectedAccountId by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(accounts) { if (selectedAccountId == null) selectedAccountId = accounts.firstOrNull()?.id }

    fun save() {
        val id = userId() ?: return
        val accountId = selectedAccountId ?: return
        val amount = AppCountry.parseAmount(amountText) ?: return
        scope.launch {
            isSaving = true
            try {
                viewModel.add(NewRecurringTransaction(id, accountId, name, amount, movementType, category.raw, dayOfMonth))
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
                tr("Nueva recurrente"),
                leading = { ToolbarTextButton(tr("Cancelar"), onDismiss) },
                trailing = { ToolbarTextButton(tr("Guardar"), ::save, enabled = canSave, prominent = true) },
            )
        },
    ) {
        CardSection { FormFieldRow { IosTextField(name, { name = it }, tr("Nombre (ej. Streaming, Alquiler)")) } }
        CardSection {
            Box(Modifier.padding(vertical = 4.dp)) {
                MovementTypePicker(movementTypeOptions(), movementType.id, { option -> movementType = MovementType.entries.first { it.id == option.id } })
            }
        }
        CardSection {
            MenuPickerRow(
                title = tr("Cuenta"),
                selected = selectedAccountId,
                options = accounts.map { it.id },
                label = { id -> accounts.firstOrNull { it.id == id }?.name ?: "" },
                onSelect = { selectedAccountId = it },
            )
            ListSeparator()
            FormFieldRow { IosTextField(amountText, { amountText = it }, tr("Monto"), keyboardType = KeyboardType.Decimal) }
            ListSeparator()
            MenuPickerRow(
                title = tr("Categoría (opcional)"),
                selected = category,
                options = TransactionCategory.entries,
                label = { "${it.emoji} ${it.displayName}" },
                onSelect = { category = it },
            )
            ListSeparator()
            Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                DayOfMonthField(L("Día del mes"), dayOfMonth, { dayOfMonth = it })
            }
            errorMessage?.let {
                ListSeparator()
                FormFieldRow { Text(it, style = MonAviTheme.type.body, color = MonAviTheme.colors.systemRed) }
            }
        }
    }
}
