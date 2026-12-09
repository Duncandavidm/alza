package app.monavi.features.dgi


import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.core.CategoryDisplay
import app.monavi.core.MoneyFormat
import app.monavi.core.PrimaryAccount
import app.monavi.core.dgi.DgiInvoiceItem
import app.monavi.core.dgi.DgiLookupOutcome
import app.monavi.core.dgi.DgiReceiptValidation
import app.monavi.data.Backend
import app.monavi.data.model.Account
import app.monavi.data.model.DgiReceipt
import app.monavi.data.model.DgiReceiptDateFormat
import app.monavi.data.model.DgiReceiptStatus
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.TransactionCategory
import app.monavi.features.rewards.LoadingLabel
import app.monavi.features.rewards.PushedScreen
import app.monavi.features.rewards.Refreshable
import app.monavi.features.rewards.RewardActionButton
import app.monavi.features.rewards.RewardDates
import app.monavi.features.rewards.UnavailableView
import app.monavi.features.settings.ComingSoonScreen
import app.monavi.features.settings.ErrorAlert
import app.monavi.features.settings.GlassCircleButton
import app.monavi.features.settings.GlassTextButton
import app.monavi.features.settings.IosSheet
import app.monavi.features.settings.LabeledRow
import app.monavi.features.settings.MenuPickerRow
import app.monavi.features.settings.SettingsPage
import app.monavi.features.settings.SheetNavBar
import app.monavi.ui.LocalAppState
import app.monavi.ui.components.AmountField
import app.monavi.ui.components.GroupedSection
import app.monavi.ui.components.ListRow
import app.monavi.ui.components.MonAviCatLoader
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

// Port de MonAvi/Features/DgiReceipts: DgiConsentView, DgiReceiptsListView, ScanInvoiceView,
// ScanReviewView e InvoiceScanLauncher.

/**
 * Pantallas de otros grupos que abre el flujo de facturas. Por defecto "Próximamente"; el
 * integrador conecta las reales.
 */
class DgiDestinations(
    /** AddTransactionView(initialMovementType: .ingreso) como hoja ("Registrar ingreso", grupo B). */
    val addIncome: @Composable (accounts: List<Account>, onDismiss: () -> Unit) -> Unit = { _, onDismiss ->
        IosSheet(onDismissRequest = onDismiss) {
            SheetNavBar("Nuevo ingreso", leading = { GlassTextButton("Cancelar", onDismiss) })
            ComingSoonScreen("Nuevo ingreso", onBack = null, inline = true)
        }
    },
)

private fun currentUserId(appStateUser: String?): String? = appStateUser ?: runCatching { Backend.userId }.getOrNull()

private fun usd(value: BigDecimal): String = MoneyFormat.usd(value)

// MARK: - Consentimiento

/** DgiConsentView: una sola vez, antes del primer escaneo. */
@Composable
fun DgiConsentSheet(model: DgiReceiptsModel, onAccepted: () -> Unit, onDismiss: () -> Unit) {
    val appState = LocalAppState.current
    val scope = rememberCoroutineScope()
    var isSaving by remember { mutableStateOf(false) }
    IosSheet(onDismissRequest = onDismiss) {
        DgiConsentContent(
            errorMessage = model.errorMessage,
            isSaving = isSaving,
            onCancel = onDismiss,
            onAccept = {
                val userId = currentUserId(appState?.currentUserId) ?: return@DgiConsentContent
                scope.launch {
                    isSaving = true
                    model.giveConsent(userId)
                    isSaving = false
                    if (model.hasConsented == true) {
                        // Primero el escáner (iOS: onAccepted() y luego dismiss()).
                        onAccepted()
                        onDismiss()
                    }
                }
            },
        )
    }
}

@Composable
fun DgiConsentContent(errorMessage: String?, isSaving: Boolean, onCancel: () -> Unit, onAccept: () -> Unit) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    Column(Modifier.fillMaxSize().background(colors.systemGroupedBackground)) {
        SheetNavBar("Facturas que suman", leading = { GlassTextButton("Cancelar", onCancel) })
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text("📠", fontSize = 56.sp)
            Text("Antes de escanear tu primera factura", style = type.title2.weight(FontWeight.Bold), color = colors.label)
            listOf(
                "Guardamos el CUFE (código único), el RUC, la sucursal y la fecha de la factura — no guardamos la foto del recibo.",
                "Ganas 1% de cashback de cada factura verificada: por una factura de \$84.25 recibes \$0.84 para canjear en comercios aliados.",
                "Verificamos tu factura al escanearla: si ya está publicada, tu cashback se suma enseguida. Si todavía no aparece, la revisamos de nuevo en 24 horas y el cashback queda pendiente hasta confirmarla.",
                "Verificamos cada factura con la información oficial de facturación electrónica de Panamá.",
                "Cada factura solo se puede registrar una vez en toda la app, aunque la escanee otra persona.",
            ).forEach { text ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("•", style = type.body.weight(FontWeight.Bold), color = colors.label)
                    Text(text, style = type.subheadline, color = colors.label)
                }
            }
            if (errorMessage != null) Text(errorMessage, style = type.footnote, color = colors.systemRed)
            Box(Modifier.padding(top = 8.dp)) {
                if (isSaving) {
                    Box(Modifier.fillMaxWidth().height(34.dp), contentAlignment = Alignment.Center) { app.monavi.ui.components.IosActivityIndicator() }
                } else {
                    RewardActionButton("Entendido, continuar", icon = null, prominent = true, onClick = onAccept, height = 34.dp, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

// MARK: - Lista

private enum class DgiRoute { MonthSummary, Purchases }

/** "Facturas que suman" (DgiReceiptsListView): estado de cada factura escaneada. */
@Composable
fun DgiReceiptsListScreen(
    onBack: () -> Unit,
    destinations: DgiDestinations = remember { DgiDestinations() },
    backend: DgiBackend = SupabaseDgiBackend,
) {
    val appState = LocalAppState.current
    val userId = currentUserId(appState?.currentUserId)
    val scope = rememberCoroutineScope()
    val model = remember { DgiReceiptsModel(backend) }
    var pushed by remember { mutableStateOf<DgiRoute?>(null) }
    var showConsent by remember { mutableStateOf(false) }
    var showScanner by remember { mutableStateOf(false) }

    suspend fun refresh() { userId?.let { model.refresh(it) } }
    LaunchedEffect(userId) { refresh() }

    Box(Modifier.fillMaxSize()) {
        Refreshable(onRefresh = { refresh() }) {
            DgiReceiptsListContent(
                receipts = model.receipts,
                isLoading = model.isLoading || !model.hasLoaded,
                onBack = onBack,
                onScan = { if (model.hasConsented == true) showScanner = true else showConsent = true },
                onMonthSummary = { pushed = DgiRoute.MonthSummary },
                onPurchases = { pushed = DgiRoute.Purchases },
                onDelete = { receipt -> scope.launch { model.delete(receipt) } },
            )
        }
        ErrorAlert(model.errorMessage, onDismiss = { model.errorMessage = null })
        if (showConsent) DgiConsentSheet(model, onAccepted = { showScanner = true }, onDismiss = { showConsent = false })
        if (showScanner) {
            ScanInvoiceSheet(model, destinations = destinations, onDismiss = { showScanner = false })
        }
        PushedScreen(pushed) { route ->
            when (route) {
                DgiRoute.MonthSummary -> InvoiceMonthSummaryScreen(onBack = { pushed = null })
                DgiRoute.Purchases -> PurchasesScreen(onBack = { pushed = null })
            }
        }
    }
}

@Composable
fun DgiReceiptsListContent(
    receipts: List<DgiReceipt>,
    isLoading: Boolean,
    onBack: (() -> Unit)?,
    onScan: () -> Unit = {},
    onMonthSummary: () -> Unit = {},
    onPurchases: () -> Unit = {},
    onDelete: (DgiReceipt) -> Unit = {},
) {
    SettingsPage(
        title = "Facturas que suman",
        onBack = onBack,
        trailing = { GlassCircleButton(Icons.Filled.QrCodeScanner, "Escanear factura", onClick = onScan, tint = MonAviBrand.primary) },
    ) {
        GroupedSection {
            ListRow("Resumen del mes", icon = Icons.Filled.BarChart, showsChevron = true, onClick = onMonthSummary)
            RowSeparator(52.dp)
            ListRow("Tus compras: dónde sale más barato", icon = Icons.Filled.ShoppingCart, showsChevron = true, onClick = onPurchases)
        }
        if (receipts.isEmpty() && !isLoading) {
            UnavailableView(
                title = "Sin facturas escaneadas",
                icon = Icons.Filled.QrCodeScanner,
                description = "Escanea el QR de una factura electrónica y la registramos como gasto de una vez. Ganas 1% de cashback de cada factura verificada.",
                modifier = Modifier.padding(top = 12.dp),
            )
        } else if (receipts.isNotEmpty()) {
            GroupedSection(header = "Tus facturas") {
                receipts.forEachIndexed { index, receipt ->
                    if (index > 0) RowSeparator()
                    DeleteSwipeRow(onDelete = { onDelete(receipt) }) { ReceiptRow(receipt) }
                }
            }
        }
    }
}

/**
 * `.onDelete` de la lista: deslizar a la izquierda muestra "Eliminar" en rojo. El rojo solo se
 * pinta mientras se desliza (si no, asoma por las esquinas redondeadas de la sección).
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun DeleteSwipeRow(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val state = androidx.compose.material3.rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        if (value == androidx.compose.material3.SwipeToDismissBoxValue.EndToStart) onDelete()
        false
    })
    val colors = MonAviTheme.colors
    androidx.compose.material3.SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            if (state.dismissDirection == androidx.compose.material3.SwipeToDismissBoxValue.EndToStart) {
                Box(Modifier.fillMaxSize().background(colors.systemRed).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterEnd) {
                    Text("Eliminar", style = MonAviTheme.type.body.weight(FontWeight.SemiBold), color = Color.White)
                }
            }
        },
    ) {
        Box(Modifier.background(colors.secondarySystemGroupedBackground)) { content() }
    }
}

/** Con la hora real de la compra (DGI) si ya la tenemos; si no, solo la fecha del QR. */
fun receiptDateText(receipt: DgiReceipt): String =
    receipt.authorizedAt?.let { RewardDates.abbreviatedTime(it) } ?: RewardDates.abbreviated(receipt.fechaFacturaValue)

@Composable
private fun ReceiptRow(receipt: DgiReceipt) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                receipt.displayTitle,
                style = type.body.weight(if (receipt.hasMerchantName) FontWeight.SemiBold else FontWeight.Normal),
                color = colors.label,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            StatusBadge(receipt.status)
        }
        if (receipt.hasMerchantName) Text("RUC ${receipt.ruc}", style = type.caption, color = colors.secondaryLabel)
        Text(receiptDateText(receipt), style = type.caption, color = colors.secondaryLabel)
        Text(receipt.statusExplanationText, style = type.caption, color = colors.secondaryLabel)
        val payment = receipt.paymentMethod
        if (!payment.isNullOrEmpty()) Text("Forma de pago: $payment", style = type.caption, color = colors.secondaryLabel)
    }
}

@Composable
private fun StatusBadge(status: DgiReceiptStatus) {
    val colors = MonAviTheme.colors
    val color = when (status) {
        DgiReceiptStatus.PENDIENTE -> colors.systemOrange
        DgiReceiptStatus.CONFIRMADA -> colors.systemGreen
        DgiReceiptStatus.RECHAZADA -> colors.systemRed
        DgiReceiptStatus.EXPIRADA -> colors.secondaryLabel
    }
    Text(
        status.displayName,
        style = MonAviTheme.type.caption.weight(FontWeight.SemiBold),
        color = color,
        modifier = Modifier.clip(MonAviShapes.capsule).background(color.copy(alpha = 0.15f)).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

// MARK: - Lanzador

/**
 * "Escanear factura" desde cualquier pantalla (InvoiceScanLauncher): primero el permiso de la DGI
 * si aún no lo dio, luego la cámara. [payload] = factura ya leída de un PDF/imagen compartido;
 * [linkTo] = el gasto recién anotado al que se une la factura. [onFinished] al cerrar.
 */
@Composable
fun DgiScanEntry(
    payload: String? = null,
    linkTo: FinanceTransaction? = null,
    onFinished: () -> Unit,
    destinations: DgiDestinations = remember { DgiDestinations() },
    backend: DgiBackend = SupabaseDgiBackend,
) {
    val appState = LocalAppState.current
    val userId = currentUserId(appState?.currentUserId)
    val model = remember { DgiReceiptsModel(backend) }
    var step by remember { mutableStateOf("loading") }
    LaunchedEffect(userId) {
        if (userId == null) {
            onFinished()
            return@LaunchedEffect
        }
        model.refresh(userId)
        step = if (model.hasConsented == true) "scanner" else "consent"
    }
    when (step) {
        "consent" -> DgiConsentSheet(model, onAccepted = { step = "scanner" }, onDismiss = { if (step == "consent") onFinished() })
        "scanner" -> ScanInvoiceSheet(model, linkTo = linkTo, initialPayload = payload, destinations = destinations, onDismiss = onFinished)
    }
}

// MARK: - Escáner

/** ScanInvoiceView como hoja. */
@Composable
fun ScanInvoiceSheet(
    model: DgiReceiptsModel,
    onDismiss: () -> Unit,
    linkTo: FinanceTransaction? = null,
    initialPayload: String? = null,
    destinations: DgiDestinations = remember { DgiDestinations() },
) {
    IosSheet(onDismissRequest = onDismiss) {
        ScanInvoiceScreen(model, onDismiss, linkTo, initialPayload, destinations)
    }
}

/** Estado visible del escáner (para la pantalla y las capturas). */
data class ScanInvoiceUiState(
    val isFromFile: Boolean = false,
    val savedCount: Int = 0,
    val isProcessing: Boolean = false,
    val progressText: String = "Validando...",
    val invalidMessage: String? = null,
)

/**
 * Cámara en vivo (lo normal) o, si la factura llegó como archivo, el gato mientras se lee.
 * Escaneo seguido: al guardar, la cámara queda abierta para la siguiente hasta "Listo".
 */
@Composable
fun ScanInvoiceScreen(
    model: DgiReceiptsModel,
    onDismiss: () -> Unit,
    linkTo: FinanceTransaction? = null,
    initialPayload: String? = null,
    destinations: DgiDestinations = remember { DgiDestinations() },
) {
    val appState = LocalAppState.current
    val context = LocalContext.current
    val view = LocalView.current
    val scanner = LocalQrScanner.current
    val scope = rememberCoroutineScope()
    var ui by remember { mutableStateOf(ScanInvoiceUiState(isFromFile = initialPayload != null)) }
    var draft by remember { mutableStateOf<ScanDraft?>(null) }
    var savedPayloads by remember { mutableStateOf(emptySet<String>()) }
    var pendingPayload by remember { mutableStateOf<String?>(null) }

    fun handleScan(raw: String) {
        if (ui.isProcessing || draft != null) return
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        if (trimmed in savedPayloads) {
            ui = ui.copy(invalidMessage = "Esa factura ya la guardaste. Apunta a la siguiente.")
            return
        }
        val userId = currentUserId(appState?.currentUserId) ?: return
        scope.launch {
            ui = ui.copy(isProcessing = true, progressText = if (ui.isFromFile) "Revisando tu factura…" else "Leyendo tu factura…", invalidMessage = null)
            when (val result = model.scanAndLookup(trimmed, userId)) {
                is ScanProcessResult.Invalid -> ui = ui.copy(invalidMessage = result.message)
                is ScanProcessResult.Ready -> {
                    pendingPayload = trimmed
                    draft = if (linkTo != null) result.draft.copy(linkedTransaction = linkTo, splitByCategory = false) else result.draft
                }
            }
            ui = ui.copy(isProcessing = false)
        }
    }

    fun handleSaved() {
        // TODO: ReviewPrompter.happyMoment(FIRST_INVOICE) cuando haya reseñas en la app (etapa 3).
        draft = null
        pendingPayload?.let { savedPayloads = savedPayloads + it }
        pendingPayload = null
        if (linkTo != null || initialPayload != null) {
            onDismiss()
            return
        }
        ui = ui.copy(savedCount = ui.savedCount + 1, invalidMessage = null)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
    }

    LaunchedEffect(initialPayload) { initialPayload?.let(::handleScan) }

    val photoPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val payload = scanner.scanImage(context, uri)
            if (payload == null) ui = ui.copy(invalidMessage = "No se encontró un código QR en esa foto.") else handleScan(payload)
        }
    }

    ScanInvoiceContent(
        ui = ui,
        onClose = onDismiss,
        camera = { modifier ->
            scanner.CameraPreview(modifier, onScan = ::handleScan, onError = { ui = ui.copy(invalidMessage = it) })
        },
        onPickPhoto = {
            photoPicker.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
    )

    draft?.let { current ->
        ScanReviewSheet(
            model = model,
            initial = current,
            destinations = destinations,
            onSaved = ::handleSaved,
            onDismiss = {
                draft = null
                // Factura compartida: si cierra sin guardar, no hay cámara detrás.
                if (initialPayload != null) onDismiss()
            },
        )
    }
}

@Composable
fun ScanInvoiceContent(
    ui: ScanInvoiceUiState,
    onClose: () -> Unit,
    camera: @Composable (Modifier) -> Unit,
    onPickPhoto: () -> Unit,
) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    Column(Modifier.fillMaxSize().background(colors.systemBackground)) {
        SheetNavBar(
            if (ui.isFromFile) "Tu factura" else "Escanear factura",
            leading = { GlassTextButton(if (ui.savedCount > 0) "Listo" else "Cancelar", onClose) },
        )
        if (ui.isFromFile) {
            Column(
                Modifier.fillMaxSize().padding(bottom = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
            ) {
                val message = ui.invalidMessage
                if (message != null && !ui.isProcessing) {
                    Icon(Icons.Filled.FindInPage, contentDescription = null, tint = MonAviBrand.primary, modifier = Modifier.size(48.dp))
                    Text(message, style = type.body, color = colors.label, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp))
                    RewardActionButton("Cerrar", icon = null, prominent = true, onClick = onClose, height = 34.dp)
                } else {
                    MonAviCatLoader(message = if (ui.isProcessing) ui.progressText else "Abriendo tu factura…")
                }
            }
        } else {
            Box(Modifier.weight(1f).fillMaxWidth().background(Color.Black)) {
                camera(Modifier.fillMaxSize())
                androidx.compose.animation.AnimatedVisibility(
                    visible = ui.savedCount > 0,
                    enter = slideInVertically { -it } + fadeIn(),
                    exit = slideOutVertically { -it } + fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp),
                ) {
                    Row(
                        Modifier.clip(MonAviShapes.capsule).background(MonAviBrand.primary).padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text(
                            if (ui.savedCount == 1) "1 factura guardada · escanea la siguiente" else "${ui.savedCount} facturas guardadas · escanea la siguiente",
                            style = type.subheadline.weight(FontWeight.SemiBold),
                            color = Color.White,
                        )
                    }
                }
                // Para facturas que llegaron como captura (correo, WhatsApp).
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 28.dp)
                        .clip(MonAviShapes.capsule)
                        .background(Color.White.copy(alpha = 0.22f))
                        .iosClickable(onClick = onPickPhoto)
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text("Desde una foto", style = type.subheadline.weight(FontWeight.SemiBold), color = Color.White)
                }
            }
            val message = ui.invalidMessage
            if (message != null) {
                Text(message, style = type.footnote, color = colors.systemRed, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp))
            }
            if (ui.isProcessing) LoadingLabel(ui.progressText, Modifier.padding(vertical = 8.dp))
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

// MARK: - Revisión

/** ScanReviewView como hoja: confirmar monto, categoría y cuenta. */
@Composable
fun ScanReviewSheet(
    model: DgiReceiptsModel,
    initial: ScanDraft,
    /** Guardada: el host cierra la hoja (y sigue con la siguiente factura). */
    onSaved: () -> Unit,
    onDismiss: () -> Unit,
    destinations: DgiDestinations = remember { DgiDestinations() },
) {
    val appState = LocalAppState.current
    val scope = rememberCoroutineScope()
    val accounts = model.accounts
    var draft by remember { mutableStateOf(initial) }
    var selectedAccountId by remember {
        mutableStateOf(initial.linkedTransaction?.accountId ?: PrimaryAccount.defaultAccount(accounts, isInflow = false)?.id)
    }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var checkedMergeFor by remember { mutableStateOf<BigDecimal?>(null) }
    var showIncome by remember { mutableStateOf(false) }

    suspend fun checkMerge() {
        if (draft.linkedTransaction != null) return
        val userId = currentUserId(appState?.currentUserId) ?: return
        val amount = draft.amount
        if (amount.signum() <= 0 || checkedMergeFor?.compareTo(amount) == 0) return
        checkedMergeFor = amount
        draft = draft.copy(mergeCandidate = model.mergeCandidate(draft, userId, amount))
    }
    // Con el monto ya leído, se busca de una vez un gasto parecido del mismo día.
    LaunchedEffect(draft.amountText) { checkMerge() }

    IosSheet(onDismissRequest = onDismiss) {
        ScanReviewContent(
            draft = draft,
            accounts = accounts,
            selectedAccountId = selectedAccountId,
            isSaving = isSaving,
            errorMessage = errorMessage,
            onDraftChange = { draft = it },
            onSelectAccount = { selectedAccountId = it },
            onCancel = onDismiss,
            onRegisterIncome = { showIncome = true },
            onAccept = {
                val userId = currentUserId(appState?.currentUserId)
                val accountId = selectedAccountId
                if (userId != null && accountId != null && !draft.isDuplicate) {
                    scope.launch {
                        isSaving = true
                        try {
                            model.confirmScan(draft, userId, accountId, draft.amount)
                            onSaved()
                        } catch (e: Exception) {
                            errorMessage = e.localizedMessage ?: e.toString()
                        } finally {
                            isSaving = false
                        }
                    }
                }
            },
        )
    }
    if (showIncome) destinations.addIncome(accounts) { showIncome = false }
}

@Composable
fun ScanReviewContent(
    draft: ScanDraft,
    accounts: List<Account>,
    selectedAccountId: String?,
    isSaving: Boolean,
    errorMessage: String?,
    onDraftChange: (ScanDraft) -> Unit,
    onSelectAccount: (String) -> Unit,
    onCancel: () -> Unit,
    onAccept: () -> Unit,
    onRegisterIncome: () -> Unit,
) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    val fields = draft.parsed.fields
    val dateText = draft.authorizedAt?.let { RewardDates.abbreviatedTime(it) }
        ?: RewardDates.abbreviated(DgiReceiptDateFormat.date(fields.fechaISO))
    Column(Modifier.fillMaxSize().background(colors.systemGroupedBackground)) {
        SheetNavBar(
            "Confirmar factura",
            leading = { GlassTextButton("Cancelar", onCancel) },
            trailing = {
                GlassTextButton("Aceptar", onAccept, enabled = selectedAccountId != null && !isSaving && !draft.isDuplicate, prominent = true)
            },
        )
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(MonAviDimens.listSectionSpacing),
        ) {
            GroupedSection(header = "Factura") {
                LabeledRow("Comercio", draft.merchantDisplayName ?: "Sin identificar (RUC ${fields.ruc})")
                RowSeparator()
                LabeledRow("Fecha", dateText)
                RowSeparator()
                LabeledRow("Sucursal", fields.sucursal)
                val methods = draft.invoiceDetails?.paymentMethods.orEmpty()
                if (methods.isNotEmpty()) {
                    RowSeparator()
                    LabeledRow(if (methods.size > 1) "Formas de pago" else "Forma de pago", methods.joinToString(", "))
                }
            }

            val items = draft.invoiceDetails?.items.orEmpty()
            if (items.isNotEmpty()) {
                var expanded by remember { mutableStateOf(false) }
                GroupedSection {
                    ListRow(
                        "Productos (${items.size})",
                        onClick = { expanded = !expanded },
                        trailing = {
                            Icon(
                                if (expanded) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MonAviBrand.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                    )
                    if (expanded) {
                        items.forEach { item ->
                            RowSeparator()
                            ItemRow(item)
                        }
                    }
                }
            }

            LookupNotice(draft.lookup, accounts.isEmpty(), onRegisterIncome)

            GroupedSection(
                header = "Monto y categoría",
                footer = DgiReceiptValidation.tierMessage(draft.cashbackTier)
                    ?: "El gasto se registra de una vez. Verificamos tu factura al guardarla: si ya está publicada, tu cashback (1%) se suma enseguida; si no, la volvemos a revisar en 24 horas y queda pendiente hasta confirmarla.",
            ) {
                AmountRow(draft, onDraftChange)
                val linked = draft.linkedTransaction
                if (linked != null) {
                    RowSeparator()
                    LabeledRow("Se une a tu gasto", linked.description ?: "Gasto de hoy")
                } else {
                    if (!draft.isSplitting) {
                        RowSeparator()
                        MenuPickerRow(
                            title = "Categoría",
                            selected = draft.category,
                            options = listOf<TransactionCategory?>(null) + TransactionCategory.entries,
                            label = { it?.let { c -> "${c.emoji} ${c.displayName}" } ?: "Sin categoría" },
                            onSelect = { onDraftChange(draft.copy(category = it)) },
                        )
                    }
                    RowSeparator()
                    MenuPickerRow(
                        title = "Cuenta",
                        selected = accounts.firstOrNull { it.id == selectedAccountId },
                        options = accounts,
                        label = { it?.name ?: "" },
                        onSelect = { it?.let { account -> onSelectAccount(account.id) } },
                    )
                }
            }

            if (draft.canSplitByCategory && draft.linkedTransaction == null) {
                GroupedSection(header = "Gastos que se registran", footer = "Se registra un gasto por cada categoría, con la misma cuenta y fecha.") {
                    draft.splitPreview().forEachIndexed { index, line ->
                        if (index > 0) RowSeparator()
                        LabeledRow("${line.category?.emoji ?: "🏷️"} ${CategoryDisplay.label(line.categoryName)}", usd(line.amount), valueColor = colors.label)
                    }
                }
            }

            if (errorMessage != null) {
                GroupedSection {
                    Text(errorMessage, style = type.body, color = colors.systemRed, modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp))
                }
            }
        }
    }
}

@Composable
private fun AmountRow(draft: ScanDraft, onDraftChange: (ScanDraft) -> Unit) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    if (draft.isAmountEditable) {
        AmountField(
            placeholder = "Monto de la factura",
            value = draft.amountText,
            onValueChange = { onDraftChange(draft.copy(amountText = it)) },
            modifier = Modifier.fillMaxWidth().heightIn(min = MonAviDimens.listRowMinHeight).padding(horizontal = 16.dp, vertical = 8.dp),
        )
    } else {
        Row(
            Modifier.fillMaxWidth().heightIn(min = MonAviDimens.listRowMinHeight).padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Monto", style = type.body, color = colors.label, modifier = Modifier.weight(1f))
            Text(usd(draft.amount), style = type.body.weight(FontWeight.SemiBold), color = colors.label)
            Text(
                "Editar",
                style = type.body,
                color = MonAviBrand.primary,
                modifier = Modifier.iosClickable(pressedAlpha = 0.5f) { onDraftChange(draft.copy(isAmountEditable = true)) },
            )
        }
    }
}

@Composable
private fun LookupNotice(lookup: DgiLookupOutcome, noAccounts: Boolean, onRegisterIncome: () -> Unit) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    when (lookup) {
        is DgiLookupOutcome.Duplicate -> GroupedSection {
            Text(lookup.message, style = type.body, color = colors.systemRed, modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp))
        }
        DgiLookupOutcome.RateLimited -> GroupedSection {
            Text(
                "No pudimos leer tu factura ahorita. Puedes guardarla sin monto: la verificamos después y el gasto toma el valor que diga la DGI.",
                style = type.footnote,
                color = colors.secondaryLabel,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
            )
        }
        is DgiLookupOutcome.Manual -> GroupedSection {
            NoticeRow(Icons.Filled.Schedule, colors.systemOrange) {
                Text(
                    "Tu factura aún no aparece publicada. Puedes guardarla sin escribir el monto: la volvemos a revisar en 24 horas y el gasto se actualiza solo con el valor que diga la DGI. Tu cashback queda pendiente hasta confirmarla.",
                    style = type.footnote,
                    color = colors.label,
                )
            }
        }
        is DgiLookupOutcome.Confirmed, DgiLookupOutcome.Failed -> Unit
    }
    if (lookup.showsIncomeNotice) {
        GroupedSection {
            Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NoticeRow(Icons.Filled.Info, colors.systemBlue) {
                    Text(
                        "Tu gasto se registra igual. Para recibir el cashback de esta factura, registra tus ingresos del mes: el cashback se respalda con lo que ganas.",
                        style = type.subheadline,
                        color = colors.label,
                    )
                }
                RewardActionButton(
                    "Registrar ingreso",
                    icon = null,
                    prominent = false,
                    onClick = onRegisterIncome,
                    enabled = !noAccounts,
                    height = 34.dp,
                    modifier = Modifier.padding(start = 16.dp, bottom = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun NoticeRow(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun ItemRow(item: DgiInvoiceItem) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(item.description, style = type.subheadline, color = colors.label)
            item.quantity?.let { quantity ->
                val text = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-US")).apply {
                    minimumFractionDigits = 0
                    maximumFractionDigits = 3
                }.format(quantity)
                Text("Cant. $text", style = type.caption, color = colors.secondaryLabel)
            }
        }
        item.total?.let { Text(usd(it), style = type.subheadline, color = colors.label) }
    }
}
