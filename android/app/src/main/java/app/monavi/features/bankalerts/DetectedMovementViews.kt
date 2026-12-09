package app.monavi.features.bankalerts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.monavi.core.AppCountry
import app.monavi.core.MoneyFormat
import app.monavi.core.PrimaryAccount
import app.monavi.core.bankalerts.DetectedMovement
import app.monavi.core.i18n.tr
import app.monavi.data.Backend
import app.monavi.data.model.Account
import app.monavi.data.model.TransactionCategory
import app.monavi.data.repo.AccountsRepository
import app.monavi.features.settings.GlassTextButton
import app.monavi.features.settings.IosSheet
import app.monavi.features.settings.MenuPickerRow
import app.monavi.features.settings.SegmentedControl
import app.monavi.features.settings.SettingsPage
import app.monavi.features.settings.SettingsSection
import app.monavi.features.settings.SheetNavBar
import app.monavi.features.settings.TextRow
import app.monavi.features.settings.ToggleRow
import app.monavi.features.settings.ButtonRow
import app.monavi.features.settings.formatDateTimeShort
import app.monavi.system.bankalerts.DetectedMovementActions
import app.monavi.system.bankalerts.DetectedMovementRules
import app.monavi.system.bankalerts.displayTitle
import app.monavi.ui.components.IosTextField
import app.monavi.ui.components.ListRow
import app.monavi.ui.components.MonAviButton
import app.monavi.ui.components.MonAviButtonSize
import app.monavi.ui.components.MonAviButtonStyle
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch
import java.math.BigDecimal

// Port de MonAvi/Features/BankAlerts/DetectedMovementViews.swift:
// DetectedMovementsCard (los que esperan confirmación) y DetectedMovementReviewView.

/** Los movimientos por confirmar (lee del almacén y se actualiza con cada cambio). */
@Composable
internal fun rememberPendingMovements(): List<DetectedMovement> {
    val revision = DetectedMovementActions.revision
    return remember(revision) { DetectedMovementActions.store.pending }
}

/**
 * "Movimientos por confirmar": cada aviso del banco se registra (con la cuenta
 * y la categoría sugeridas), se revisa o se descarta. No sale si no hay nada.
 */
@Composable
fun DetectedMovementsCard(
    pending: List<DetectedMovement>,
    onReview: (DetectedMovement) -> Unit,
    onQuickRegister: (DetectedMovement) -> Unit,
    onDismiss: (DetectedMovement) -> Unit,
    modifier: Modifier = Modifier,
    maxRows: Int = 3,
) {
    if (pending.isEmpty()) return
    val colors = MonAviTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .clip(MonAviShapes.card)
            .background(MonAviBrand.primary.copy(alpha = 0.10f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.NotificationsActive, null, tint = MonAviBrand.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                if (pending.size == 1) tr("1 movimiento por confirmar") else tr("%@ movimientos por confirmar", pending.size.toString()),
                style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold),
                color = colors.label,
            )
        }
        pending.take(maxRows).forEach { movement ->
            DetectedMovementRow(movement, onReview, onQuickRegister, onDismiss)
        }
        if (pending.size > maxRows) {
            Text(
                tr("Y %lld más: tócalos para revisarlos uno por uno.", pending.size - maxRows),
                style = MonAviTheme.type.caption,
                color = colors.secondaryLabel,
            )
        }
    }
}

@Composable
private fun DetectedMovementRow(
    movement: DetectedMovement,
    onReview: (DetectedMovement) -> Unit,
    onQuickRegister: (DetectedMovement) -> Unit,
    onDismiss: (DetectedMovement) -> Unit,
) {
    val colors = MonAviTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MonAviShapes.md)
            .background(colors.secondarySystemGroupedBackground)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth().iosClickable { onReview(movement) }, verticalAlignment = Alignment.Top) {
            Text(if (movement.isIncome) "💰" else "💳", style = MonAviTheme.type.body)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(movement.displayTitle, style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold), color = colors.label)
                Text(subtitle(movement), style = MonAviTheme.type.caption, color = colors.secondaryLabel)
                if (movement.possibleDuplicate) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, null, tint = colors.systemOrange, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("Parece que ya lo anotaste"), style = MonAviTheme.type.caption.weight(FontWeight.SemiBold), color = colors.systemOrange)
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                (if (movement.isIncome) "+" else "−") + MoneyFormat.appCurrency(movement.amount.abs()),
                style = MonAviTheme.type.subheadline.weight(FontWeight.Bold),
                color = if (movement.isIncome) MonAviBrand.primary else colors.label,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MonAviButton(tr("Registrar"), { onQuickRegister(movement) }, size = MonAviButtonSize.Small)
            MonAviButton(tr("Revisar"), { onReview(movement) }, style = MonAviButtonStyle.Bordered, size = MonAviButtonSize.Small)
            Spacer(Modifier.weight(1f))
            val discard = tr("Descartar")
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(colors.systemRed.copy(alpha = 0.15f))
                    .iosClickable { onDismiss(movement) }
                    .semantics { contentDescription = discard },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Close, null, tint = colors.systemRed, modifier = Modifier.size(16.dp))
            }
        }
    }
}

private fun subtitle(movement: DetectedMovement): String =
    listOfNotNull(movement.source, movement.cardLabel, formatDateTimeShort(movement.detectedAt)).joinToString(" · ")

/** Pantalla "Por confirmar" (Ajustes > Movimientos del banco): la tarjeta de Hoy de iOS, completa. */
@Composable
internal fun DetectedMovementsScreen(onBack: () -> Unit, onReview: (DetectedMovement) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pending = rememberPendingMovements()
    var accounts by remember { mutableStateOf<List<Account>?>(null) }
    LaunchedEffect(Unit) {
        val userId = Backend.userId ?: return@LaunchedEffect
        accounts = runCatching { AccountsRepository.fetchAll(userId) }.getOrNull()
    }
    SettingsPage(title = tr("Por confirmar"), onBack = onBack, large = false) {
        if (pending.isEmpty()) {
            SettingsSection {
                TextRow(tr("No tienes movimientos por confirmar. Cuando llegue el aviso de tu banco o de tu billetera, aparece aquí."), color = MonAviTheme.colors.secondaryLabel, subheadline = true)
            }
        } else {
            DetectedMovementsCard(
                pending = pending,
                onReview = onReview,
                // "Registrar": cuenta y categoría sugeridas; si falta algo, se abre la revisión.
                onQuickRegister = { movement ->
                    val userId = Backend.userId
                    val accountId = accounts?.let { DetectedMovementActions.suggestedAccountId(movement, it) }
                    if (userId == null || accountId == null) {
                        onReview(movement)
                    } else {
                        scope.launch {
                            runCatching {
                                DetectedMovementActions.register(
                                    context, movement, userId, accountId,
                                    category = DetectedMovementRules.suggestedCategory(movement), description = null, rememberCard = false,
                                )
                            }.onFailure { onReview(movement) }
                        }
                    }
                },
                onDismiss = { DetectedMovementActions.dismiss(context, it.id) },
                modifier = Modifier.padding(horizontal = MonAviDimens.screenPadding),
                maxRows = Int.MAX_VALUE,
            )
            Text(
                tr("Nada se guarda hasta que toques Registrar. Los que no confirmes en dos semanas se borran solos."),
                style = MonAviTheme.type.footnote,
                color = MonAviTheme.colors.secondaryLabel,
                modifier = Modifier.padding(horizontal = 32.dp),
            )
        }
    }
}

/**
 * Revisar un movimiento detectado antes de guardarlo: tipo, monto,
 * descripción, categoría y cuenta (la tarjeta se recuerda para la próxima).
 */
@Composable
fun DetectedMovementReviewSheet(
    movement: DetectedMovement,
    position: Int? = null,
    total: Int? = null,
    onDone: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MonAviTheme.colors
    var accounts by remember { mutableStateOf<List<Account>>(emptyList()) }
    var accountsLoaded by remember { mutableStateOf(false) }
    var isIncome by remember(movement.id) { mutableStateOf(movement.isIncome) }
    var amountText by remember(movement.id) { mutableStateOf(movement.amount.abs().stripTrailingZeros().toPlainString()) }
    var descriptionText by remember(movement.id) { mutableStateOf(movement.counterpart ?: "") }
    var category by remember(movement.id) { mutableStateOf(DetectedMovementRules.suggestedCategory(movement)) }
    var accountId by remember(movement.id) { mutableStateOf<String?>(null) }
    var rememberCard by remember(movement.id) { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val userId = Backend.userId

    LaunchedEffect(movement.id) {
        val id = Backend.userId ?: return@LaunchedEffect
        accounts = PrimaryAccount.sorted(runCatching { AccountsRepository.fetchAll(id) }.getOrDefault(emptyList()))
        accountsLoaded = true
        // Sugerencia: la cuenta de esa tarjeta (o la principal).
        accountId = DetectedMovementActions.suggestedAccountId(movement, accounts)
    }

    val amount: BigDecimal? = parseAmount(amountText)
    val categories = if (isIncome) {
        listOf(TransactionCategory.INCOME, TransactionCategory.GIFTS, TransactionCategory.TRANSFERS, TransactionCategory.OTHER)
    } else {
        TransactionCategory.entries.filter { it != TransactionCategory.INCOME }
    }
    val canSave = !isSaving && amount != null && accountId != null && userId != null
    val title = if (position != null && total != null && total > 1) tr("Por confirmar · %@ de %@", position.toString(), total.toString()) else tr("Por confirmar")

    fun save() {
        val uid = userId ?: return
        val account = accountId ?: return
        val value = amount ?: return
        scope.launch {
            isSaving = true
            runCatching {
                DetectedMovementActions.register(
                    context, movement, uid, account,
                    amount = value, isIncome = isIncome, category = category, description = descriptionText, rememberCard = rememberCard,
                )
            }.onSuccess {
                isSaving = false
                onDone()
            }.onFailure {
                isSaving = false
                errorMessage = tr("No se pudo registrar. Revisa tu conexión e inténtalo de nuevo.")
            }
        }
    }

    IosSheet(onDismissRequest = onClose) {
        SheetNavBar(
            title = title,
            leading = { GlassTextButton(tr("Cerrar"), onClose) },
            trailing = {
                GlassTextButton(if (isIncome) tr("Agregar ingreso") else tr("Agregar gasto"), ::save, enabled = canSave, prominent = true)
            },
        )
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(MonAviDimens.listSectionSpacing),
        ) {
            if (movement.possibleDuplicate) {
                SettingsSection {
                    Row(Modifier.padding(horizontal = MonAviDimens.listRowHorizontalPadding, vertical = 11.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Filled.Warning, null, tint = colors.systemOrange, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            tr("Ya tienes un movimiento igual de hace pocos minutos. Revisa que no lo estés anotando dos veces."),
                            style = MonAviTheme.type.footnote,
                            color = colors.systemOrange,
                        )
                    }
                }
            }

            SettingsSection(header = if (isIncome) tr("Ingreso detectado") else tr("Pago detectado"), footer = footerText(movement)) {
                Box(Modifier.padding(horizontal = MonAviDimens.listRowHorizontalPadding, vertical = 8.dp)) {
                    SegmentedControl(
                        options = listOf(false, true),
                        selected = isIncome,
                        label = { if (it) tr("Ingreso") else tr("Gasto") },
                        onSelect = { income ->
                            isIncome = income
                            val current = category
                            val allowed = if (income) {
                                setOf(TransactionCategory.INCOME, TransactionCategory.GIFTS, TransactionCategory.TRANSFERS, TransactionCategory.OTHER)
                            } else {
                                TransactionCategory.entries.toSet() - TransactionCategory.INCOME
                            }
                            if (current != null && current !in allowed) category = if (income) TransactionCategory.INCOME else null
                        },
                    )
                }
                RowSeparator()
                ListRow(
                    title = tr("Monto"),
                    trailing = {
                        IosTextField(
                            amountText,
                            { amountText = it },
                            placeholder = "0.00",
                            keyboardType = KeyboardType.Decimal,
                            modifier = Modifier.width(140.dp),
                        )
                    },
                )
                RowSeparator()
                IosTextField(
                    descriptionText,
                    { descriptionText = it },
                    placeholder = if (isIncome) tr("¿De quién?") else tr("¿Dónde? (ej. Café La Esquina)"),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = MonAviDimens.listRowMinHeight)
                        .padding(horizontal = MonAviDimens.listRowHorizontalPadding, vertical = 11.dp),
                )
                if (!isIncome && amount != null && amount <= BigDecimal.TEN) {
                    RowSeparator()
                    TextRow(tr("Gasto hormiga: pequeño, pero suma cada mes"), color = colors.secondaryLabel, caption = true)
                }
            }

            SettingsSection(header = tr("Categoría")) {
                MenuPickerRow(
                    title = tr("Categoría"),
                    selected = category,
                    options = listOf<TransactionCategory?>(null) + categories,
                    label = { item -> item?.let { "${it.emoji} ${tr(it.displayName)}" } ?: tr("Sin categoría") },
                    onSelect = { category = it },
                )
            }

            SettingsSection(header = tr("Cuenta")) {
                if (accountsLoaded && accounts.isEmpty()) {
                    TextRow(tr("Crea una cuenta en MonAvi para registrar este movimiento."), color = colors.secondaryLabel)
                } else {
                    MenuPickerRow(
                        title = tr("Cuenta"),
                        selected = accountId,
                        options = accounts.map { it.id },
                        label = { id -> accounts.firstOrNull { it.id == id }?.name ?: "" },
                        onSelect = { accountId = it },
                        enabled = accounts.isNotEmpty(),
                    )
                    movement.cardLabel?.let { card ->
                        RowSeparator()
                        ToggleRow(tr("Usar siempre esta cuenta para %@", card), rememberCard, { rememberCard = it })
                    }
                }
            }

            errorMessage?.let { message ->
                SettingsSection {
                    TextRow(message, color = colors.systemRed, small = true)
                }
            }

            SettingsSection {
                ButtonRow(
                    tr("Descartar, no es un movimiento mío"),
                    onClick = {
                        DetectedMovementActions.dismiss(context, movement.id)
                        onDone()
                    },
                    destructive = true,
                )
            }
        }
    }
}

private fun footerText(movement: DetectedMovement): String {
    var first = tr("Leído de un aviso")
    movement.source?.let { first += tr(" de %@", it) }
    return listOf(first, formatDateTimeShort(movement.detectedAt)).joinToString(" · ") + tr(". Nada se guarda hasta que toques Registrar.")
}

/** Como iOS: en Colombia el punto y la coma son miles; en Panamá, "12,40" = 12.40. */
private fun parseAmount(text: String): BigDecimal? {
    val value = if (AppCountry.current == AppCountry.COLOMBIA) {
        AppCountry.parseAmount(text)
    } else {
        text.replace(",", ".").filter { it.isDigit() || it == '.' }.toBigDecimalOrNull()
    }
    return value?.takeIf { it.signum() > 0 }
}
