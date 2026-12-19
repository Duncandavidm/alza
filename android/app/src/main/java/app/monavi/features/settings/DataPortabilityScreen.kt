package app.monavi.features.settings

import android.content.Context
import app.monavi.features.security.SecureScreen
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.outlined.Share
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.monavi.core.CSVTransactions
import app.monavi.data.Backend
import app.monavi.data.model.Account
import app.monavi.data.model.NewRecurringTransaction
import app.monavi.data.model.NewTransaction
import app.monavi.data.repo.AccountsRepository
import app.monavi.data.repo.RecurringRepository
import app.monavi.data.repo.TransactionsRepository
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import app.monavi.core.i18n.tr

// Port de MonAvi/Features/Settings/DataPortabilityView.swift + DataPortabilityViewModel.swift
// ("Exportar / Importar CSV").

data class DataPortabilityUiState(
    val isExporting: Boolean = false,
    val isImporting: Boolean = false,
    val exportFileName: String? = null,
    val importSummary: String? = null,
    val errorMessage: String? = null,
)

/** Autoridad del FileProvider para compartir el CSV (declarado en el AndroidManifest). */
internal fun csvAuthority(context: Context) = "${context.packageName}.settings.exports"

@Composable
internal fun DataPortabilityScreen(onBack: () -> Unit) {
    SecureScreen()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(DataPortabilityUiState()) }
    var exportFile by remember { mutableStateOf<File?>(null) }
    var accounts by remember { mutableStateOf(emptyList<Account>()) }
    var selectedAccountId by remember { mutableStateOf<String?>(null) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(Unit) {
        val userId = Backend.userId ?: return@LaunchedEffect
        accounts = runCatching { AccountsRepository.fetchAll(userId) }.getOrDefault(emptyList())
        selectedAccountId = selectedAccountId ?: accounts.firstOrNull()?.id
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingImport = uri
    }

    fun importCsv(uri: Uri, accountId: String) {
        val userId = Backend.userId ?: return
        scope.launch {
            state = state.copy(isImporting = true)
            val text = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
            }
            if (text == null) {
                state = state.copy(isImporting = false, errorMessage = tr("No se pudo leer el archivo."))
                return@launch
            }
            var transactions = 0
            var recurring = 0
            val result = runCatching {
                CSVTransactions.parse(text.replace("\r\n", "\n")).forEach { row ->
                    if (row.isRecurring) {
                        RecurringRepository.add(
                            NewRecurringTransaction(
                                userId = userId,
                                accountId = accountId,
                                name = row.name,
                                amount = row.amount.abs(),
                                movementType = row.movementType,
                                category = row.category,
                                dayOfMonth = row.dayOfMonth ?: 1,
                            ),
                        )
                        recurring++
                    } else {
                        TransactionsRepository.add(
                            NewTransaction(
                                userId = userId,
                                accountId = accountId,
                                amount = row.amount,
                                movementType = row.movementType,
                                category = row.category,
                                description = row.name.ifEmpty { null },
                                tags = row.tags,
                                occurredAt = row.occurredAt ?: Instant.now(),
                            ),
                        )
                        transactions++
                    }
                }
            }
            state = if (result.isSuccess) {
                state.copy(isImporting = false, importSummary = tr("Se importaron %@ movimientos y %@ recurrentes.", transactions.toString(), recurring.toString()))
            } else {
                val e = result.exceptionOrNull()
                state.copy(isImporting = false, errorMessage = tr("No se pudo importar: %@", e?.localizedMessage ?: e))
            }
        }
    }

    DataPortabilityContent(
        state = state,
        onBack = onBack,
        onExport = {
            val userId = Backend.userId
            if (userId != null) {
                scope.launch {
                    state = state.copy(isExporting = true)
                    val result = runCatching {
                        val transactions = TransactionsRepository.fetchAll(userId)
                        val items = runCatching { RecurringRepository.fetchAll(userId) }.getOrDefault(emptyList())
                        val csv = CSVTransactions.export(transactions, items)
                        withContext(Dispatchers.IO) {
                            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                            File(dir, "monavi-export-${Instant.now().epochSecond}.csv").apply { writeText(csv, Charsets.UTF_8) }
                        }
                    }
                    state = result.fold(
                        onSuccess = {
                            exportFile = it
                            state.copy(isExporting = false, exportFileName = it.name)
                        },
                        onFailure = { state.copy(isExporting = false, errorMessage = tr("No se pudo exportar: %@", it.localizedMessage ?: it)) },
                    )
                }
            }
        },
        onShare = {
            exportFile?.let { file ->
                val uri = FileProvider.getUriForFile(context, csvAuthority(context), file)
                val send = Intent(Intent.ACTION_SEND)
                    .setType("text/csv")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                runCatching { context.startActivity(Intent.createChooser(send, null)) }
            }
        },
        onPickFile = { filePicker.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/csv")) },
        onDismissError = { state = state.copy(errorMessage = null) },
    )

    pendingImport?.let { uri ->
        IosSheet(onDismissRequest = { pendingImport = null }) {
            ImportConfirmContent(
                fileName = uri.lastPathSegment?.substringAfterLast('/') ?: tr("archivo.csv"),
                accounts = accounts,
                selectedAccountId = selectedAccountId,
                onSelect = { selectedAccountId = it },
                onCancel = { pendingImport = null },
                onConfirm = {
                    selectedAccountId?.let { importCsv(uri, it) }
                    pendingImport = null
                },
            )
        }
    }
}

@Composable
fun DataPortabilityContent(
    state: DataPortabilityUiState,
    onBack: (() -> Unit)?,
    onExport: () -> Unit = {},
    onShare: () -> Unit = {},
    onPickFile: () -> Unit = {},
    onDismissError: () -> Unit = {},
) {
    val colors = MonAviTheme.colors
    SettingsPage(title = tr("Exportar / Importar"), onBack = onBack) {
        SettingsSection(header = tr("Exportar")) {
            TextRow(tr("Descarga todos tus movimientos y recurrentes en un CSV."), color = colors.secondaryLabel, caption = true)
            Sep(icon = false)
            ButtonRow(tr("Exportar CSV"), onExport, icon = Icons.Filled.IosShare, loading = state.isExporting, enabled = !state.isExporting)
            state.exportFileName?.let {
                Sep()
                ButtonRow(tr("Compartir %@", it), onShare, icon = Icons.Outlined.Share)
            }
        }
        SettingsSection(header = tr("Importar")) {
            TextRow(tr("Elige un CSV exportado de MonAvi para agregar esos movimientos a una cuenta."), color = colors.secondaryLabel, caption = true)
            Sep(icon = false)
            ButtonRow(tr("Elegir archivo CSV"), onPickFile, icon = Icons.Filled.FileDownload, enabled = !state.isImporting)
            if (state.isImporting) {
                Sep()
                Column(
                    Modifier.fillMaxWidth().heightIn(min = MonAviDimens.listRowMinHeight).padding(vertical = 11.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IosActivityIndicator()
                    Text(tr("Importando..."), style = MonAviTheme.type.body, color = colors.secondaryLabel)
                }
            }
            state.importSummary?.let {
                Sep()
                TextRow(it, color = colors.systemGreen, small = true)
            }
        }
    }
    ErrorAlert(state.errorMessage, onDismissError)
}

/** ImportConfirmSheet: a qué cuenta se importa el archivo. */
@Composable
internal fun ImportConfirmContent(
    fileName: String,
    accounts: List<Account>,
    selectedAccountId: String?,
    onSelect: (String) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = MonAviTheme.colors
    Column(Modifier.fillMaxSize().background(colors.systemGroupedBackground)) {
        SheetNavBar(
            tr("Importar CSV"),
            leading = { GlassTextButton(tr("Cancelar"), onCancel) },
            trailing = { GlassTextButton(tr("Importar"), onConfirm, enabled = selectedAccountId != null, prominent = true) },
        )
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
            SettingsSection {
                TextRow(tr("Se va a importar %@ a esta cuenta:", fileName), color = colors.secondaryLabel, small = true)
                Sep(icon = false)
                val selected = accounts.firstOrNull { it.id == selectedAccountId }
                MenuPickerRow(
                    tr("Cuenta"),
                    selected = selected,
                    options = accounts,
                    label = { it?.name ?: "" },
                    onSelect = { it?.let { account -> onSelect(account.id) } },
                )
            }
        }
    }
}
