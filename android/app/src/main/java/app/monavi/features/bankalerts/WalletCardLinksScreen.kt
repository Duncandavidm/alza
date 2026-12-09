package app.monavi.features.bankalerts

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.monavi.core.bankalerts.DetectedMovementStore
import app.monavi.core.i18n.tr
import app.monavi.data.Backend
import app.monavi.data.model.Account
import app.monavi.data.repo.AccountsRepository
import app.monavi.features.settings.MenuPickerRow
import app.monavi.features.settings.SettingsPage
import app.monavi.features.settings.SettingsSection
import app.monavi.features.settings.Sep
import app.monavi.features.settings.TextRow
import app.monavi.system.bankalerts.DetectedMovementActions
import app.monavi.ui.components.SwipeActionsRow
import app.monavi.ui.theme.MonAviTheme

// Port de MonAvi/Features/BankAlerts/WalletCardLinksView.swift («Tus tarjetas», 1.1.2).

/**
 * Qué cuenta de MonAvi usa cada tarjeta de la billetera (o cada aviso del
 * banco por sus 4 dígitos). El enlace se crea solo la primera vez que se
 * anota o revisa un pago de esa tarjeta; aquí se cambia o se quita.
 */
@Composable
internal fun WalletCardLinksScreen(onBack: () -> Unit) {
    val store = remember { DetectedMovementStore() }
    var version by remember { mutableIntStateOf(0) }
    val links = remember(version, DetectedMovementActions.revision) { store.cardLinks }
    var accounts by remember { mutableStateOf<List<Account>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        Backend.userId?.let { userId -> accounts = runCatching { AccountsRepository.fetchAll(userId) }.getOrDefault(emptyList()) }
        isLoading = false
    }

    SettingsPage(title = tr("Tus tarjetas"), onBack = onBack, large = false) {
        if (links.isEmpty()) {
            SettingsSection {
                TextRow(
                    tr("Todavía no hay tarjetas enlazadas. Cuando pagues por primera vez con una tarjeta, aparece aquí con la cuenta donde se anotó, y puedes cambiarla."),
                    color = MonAviTheme.colors.secondaryLabel,
                    subheadline = true,
                )
            }
        } else {
            SettingsSection(footer = tr("Cada pago con esa tarjeta llega a esta cuenta. Desliza para quitar un enlace.")) {
                links.forEachIndexed { index, link ->
                    if (index > 0) Sep()
                    SwipeActionsRow(
                        onEdit = null,
                        onDelete = {
                            store.forget(link.key)
                            version++
                        },
                        rowBackground = MonAviTheme.colors.secondarySystemGroupedBackground,
                    ) {
                        val deleted = accounts.none { it.id.equals(link.accountId, ignoreCase = true) }
                        MenuPickerRow(
                            title = link.label,
                            icon = Icons.Filled.CreditCard,
                            selected = accounts.firstOrNull { it.id.equals(link.accountId, ignoreCase = true) }?.id ?: link.accountId,
                            options = accounts.map { it.id } + if (deleted) listOf(link.accountId) else emptyList(),
                            label = { id -> accounts.firstOrNull { it.id == id }?.name ?: if (isLoading) "" else tr("Cuenta borrada") },
                            onSelect = { id ->
                                store.remember(link.key, link.label, id)
                                version++
                            },
                            enabled = !isLoading && accounts.isNotEmpty(),
                        )
                    }
                }
            }
        }

        SettingsSection {
            TextRow(
                tr("Para que MonAvi sepa con qué tarjeta pagaste, deja que tu billetera muestre una notificación en cada pago. Si la notificación trae los últimos 4 dígitos, cada tarjeta cae en su cuenta."),
                color = MonAviTheme.colors.secondaryLabel,
                small = true,
            )
        }
    }
}
