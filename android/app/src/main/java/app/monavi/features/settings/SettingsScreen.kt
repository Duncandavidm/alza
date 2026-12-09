package app.monavi.features.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.CreditCardOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.ImportExport
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import app.monavi.core.SpanishDates
import app.monavi.core.i18n.AppLanguage
import app.monavi.ui.LocalAppState
import app.monavi.features.insights.AIConsentCenter
import app.monavi.features.auth.EmailVerificationSheet
import app.monavi.features.bankalerts.BankAlertsEntry
import app.monavi.features.bills.BillsEntry
import app.monavi.features.dashboard.AccountsEntry
import app.monavi.features.debts.DebtsEntry
import app.monavi.features.recurring.RecurringEntry
import app.monavi.features.rewards.CashbackEntry
import app.monavi.features.savings.SavingsGoalsEntry
import app.monavi.ui.theme.MonAviShapes
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.monavi.core.Config
import app.monavi.data.Backend
import app.monavi.data.model.ConsentPurpose
import app.monavi.data.model.SubscriptionStatus
import app.monavi.data.repo.AuthRepository
import app.monavi.data.repo.ConsentRepository
import app.monavi.data.repo.ProfileRepository
import app.monavi.ui.components.ListRow
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import app.monavi.core.i18n.tr

// Port de MonAvi/Features/Settings/SettingsView.swift (pestaña Ajustes) y del
// NavigationStack que la envuelve. Ver README.md para las diferencias con iOS.

/** Destinos de Ajustes (cada `NavigationLink` de SettingsView y de "Mi perfil"). */
enum class SettingsRoute {
    Profile, Referral, IncomeVerification, BankAlerts,
    Accounts, Bills, Debts, Cashback, Categories, Recurring, SavingsGoals,
    DataPortability, Feedback, Security, DeleteAccount,
}

/**
 * Pantallas de otras carpetas de iOS que Ajustes abre (las porta otro grupo), ya conectadas a las
 * reales. "Movimientos del banco" abre `BankAlertsEntry` (etapa 3, NotificationListenerService).
 */
class SettingsDestinations(
    /** DashboardView ("Cuentas"). */
    val accounts: @Composable (onBack: () -> Unit) -> Unit = { AccountsEntry(onBack = it) },
    /** BillsView ("Cuentas por pagar"). */
    val bills: @Composable (onBack: () -> Unit) -> Unit = { BillsEntry(onBack = it) },
    /** DebtsView ("Deudas"). */
    val debts: @Composable (onBack: () -> Unit) -> Unit = { DebtsEntry(onBack = it) },
    /** PointsHubView ("Cashback"). */
    val cashback: @Composable (onBack: () -> Unit) -> Unit = { CashbackEntry(onBack = it) },
    /** RecurringTransactionsView ("Recurrentes"). */
    val recurring: @Composable (onBack: () -> Unit) -> Unit = { RecurringEntry(onBack = it) },
    /** SavingsGoalsView ("Metas de ahorro"). */
    val savingsGoals: @Composable (onBack: () -> Unit) -> Unit = { SavingsGoalsEntry(onBack = it) },
    /** BankAlertsGuideView (features/bankalerts): acceso a notificaciones, apps, por confirmar y tarjetas. */
    val bankAlerts: @Composable (onBack: () -> Unit) -> Unit = { BankAlertsEntry(onBack = it) },
    /**
     * EmailVerificationSheet (Features/Auth, grupo A). Se muestra como hoja desde "Mi perfil";
     * recibe `onVerified` y `onDismiss`.
     */
    val emailVerification: @Composable (onVerified: () -> Unit, onDismiss: () -> Unit) -> Unit = { onVerified, onDismiss ->
        EmailVerificationSheet(onDismiss = onDismiss, onVerified = onVerified)
    },
)

/** Estado de una fila de consentimiento (ConsentToggleRow). */
data class ConsentRowState(
    val granted: Boolean = false,
    val isLoaded: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)

/** Todo lo que pinta SettingsView. */
data class SettingsUiState(
    val language: AppLanguage = AppLanguage.current,
    val isAdvancedMode: Boolean = false,
    val showSavingsCardInHoy: Boolean = true,
    val showBudgetInviteInHoy: Boolean = true,
    val showWelcomeMissionInHoy: Boolean = true,
    val notificationStatus: NotificationAuthStatus = NotificationAuthStatus.NOT_DETERMINED,
    val reminderLeadDays: Int = SettingsKeys.DEFAULT_LEAD_DAYS,
    val dailyLogReminder: Boolean = true,
    val dailyLogMinutes: Int = SettingsKeys.DEFAULT_DAILY_LOG_MINUTES,
    val testNotificationSent: Boolean = false,
    val consents: Map<ConsentPurpose, ConsentRowState> = emptyMap(),
    val subscription: SubscriptionStatus = SubscriptionStatus.Unknown,
    val isSigningOut: Boolean = false,
)

/** Acciones de SettingsView (todas opcionales para poder pintar la pantalla con datos falsos). */
class SettingsActions(
    val navigate: (SettingsRoute) -> Unit = {},
    val setLanguage: (AppLanguage) -> Unit = {},
    val setAdvancedMode: (Boolean) -> Unit = {},
    val setShowSavingsCard: (Boolean) -> Unit = {},
    val setShowBudgetInvite: (Boolean) -> Unit = {},
    val setShowWelcomeMission: (Boolean) -> Unit = {},
    val requestNotifications: () -> Unit = {},
    val openNotificationSettings: () -> Unit = {},
    val setLeadDays: (Int) -> Unit = {},
    val setDailyLogReminder: (Boolean) -> Unit = {},
    val pickDailyLogTime: () -> Unit = {},
    val sendTestNotification: () -> Unit = {},
    val setConsent: (ConsentPurpose, Boolean) -> Unit = { _, _ -> },
    val openUrl: (String) -> Unit = {},
    val shareApp: () -> Unit = {},
    val manageSubscription: () -> Unit = {},
    val restorePurchases: () -> Unit = {},
    val redeemCode: () -> Unit = {},
    val signOut: () -> Unit = {},
)

/** URLs de Android equivalentes a las de App Store (Config.appStoreURL / appStoreReviewURL). */
internal object PlayStore {
    const val PACKAGE = "app.monavi"
    const val APP_URL = "https://play.google.com/store/apps/details?id=$PACKAGE"
    const val REVIEW_URL = "market://details?id=$PACKAGE"
    const val SUBSCRIPTIONS_URL = "https://play.google.com/store/account/subscriptions?package=$PACKAGE"
    const val REDEEM_URL = "https://play.google.com/redeem"
}

internal fun Context.openUrl(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        if (url.startsWith("market://")) openUrl(PlayStore.APP_URL)
    }
}

internal fun Context.shareText(text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/**
 * Pestaña Ajustes: `NavigationStack` propio (cada `NavigationLink` empuja una pantalla con la
 * animación lateral de iOS; atrás con el botón o el gesto/tecla del sistema).
 */
@Composable
fun SettingsScreen(
    destinations: SettingsDestinations = remember { SettingsDestinations() },
    /** Solo cuando Hoy la empuja (NavigationLink de DayJournalView): la raíz muestra «atrás». */
    onBack: (() -> Unit)? = null,
) {
    var stackText by rememberSaveable { mutableStateOf("") }
    val stack = if (stackText.isEmpty()) emptyList() else stackText.split("/").map { SettingsRoute.valueOf(it) }
    fun push(route: SettingsRoute) { stackText = (stack + route).joinToString("/") { it.name } }
    fun pop() { stackText = stack.dropLast(1).joinToString("/") { it.name } }

    AnimatedContent(
        targetState = stack,
        transitionSpec = {
            val forward = targetState.size >= initialState.size
            val spec = tween<androidx.compose.ui.unit.IntOffset>(350)
            if (forward) {
                slideInHorizontally(spec) { it } togetherWith slideOutHorizontally(spec) { -it / 3 }
            } else {
                slideInHorizontally(spec) { -it / 3 } togetherWith slideOutHorizontally(spec) { it }
            }
        },
        label = "settingsStack",
        modifier = Modifier.fillMaxSize(),
    ) { current ->
        Box(Modifier.fillMaxSize()) {
            when (current.lastOrNull()) {
                null -> SettingsRoot(onNavigate = ::push, onBack = onBack)
                SettingsRoute.Profile -> ProfileSettingsScreen(onBack = ::pop, onNavigate = ::push, destinations = destinations)
                SettingsRoute.Referral -> ReferralScreen(onBack = ::pop)
                SettingsRoute.IncomeVerification -> IncomeVerificationScreen(onBack = ::pop)
                SettingsRoute.BankAlerts -> destinations.bankAlerts(::pop)
                SettingsRoute.Accounts -> destinations.accounts(::pop)
                SettingsRoute.Bills -> destinations.bills(::pop)
                SettingsRoute.Debts -> destinations.debts(::pop)
                SettingsRoute.Cashback -> destinations.cashback(::pop)
                SettingsRoute.Categories -> CategoriesScreen(onBack = ::pop)
                SettingsRoute.Recurring -> destinations.recurring(::pop)
                SettingsRoute.SavingsGoals -> destinations.savingsGoals(::pop)
                SettingsRoute.DataPortability -> DataPortabilityScreen(onBack = ::pop)
                SettingsRoute.Feedback -> FeedbackScreen(onBack = ::pop)
                SettingsRoute.Security -> SecuritySettingsRoute(onBack = ::pop)
                SettingsRoute.DeleteAccount -> DeleteAccountScreen(onBack = ::pop)
            }
        }
    }
}

/** La raíz (SettingsView) con su estado real: preferencias, permiso, consentimientos y suscripción. */
@Composable
private fun SettingsRoot(onNavigate: (SettingsRoute) -> Unit, onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    val appState = LocalAppState.current
    val prefs = rememberSettingsPreferences()
    val scope = rememberCoroutineScope()

    val advanced = rememberBoolPreference(SettingsKeys.ADVANCED_MODE, false)
    val hideSavings = rememberBoolPreference(SettingsKeys.HIDE_SAVINGS_CARD_IN_HOY, false)
    val hideBudget = rememberBoolPreference(SettingsKeys.HIDE_BUDGET_INVITE_IN_HOY, false)
    val hideMission = rememberBoolPreference(SettingsKeys.HIDE_WELCOME_MISSION_IN_HOY, false)
    val dailyLog = rememberBoolPreference(SettingsKeys.DAILY_LOG_REMINDER, true)
    var leadDays by remember { mutableStateOf(prefs.reminderLeadDays) }
    var dailyMinutes by remember { mutableStateOf(prefs.dailyLogMinutes) }
    var notificationStatus by remember { mutableStateOf(SettingsNotifications.status(context, prefs)) }
    var testSent by remember { mutableStateOf(false) }
    var consents by remember { mutableStateOf(emptyMap<ConsentPurpose, ConsentRowState>()) }
    var subscription by remember { mutableStateOf<SubscriptionStatus>(SubscriptionStatus.Unknown) }
    var isSigningOut by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        notificationStatus = SettingsNotifications.status(context, prefs)
        onPauseOrDispose { }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        prefs.putBool(SettingsKeys.NOTIFICATIONS_PERMISSION_ASKED, true)
        notificationStatus = SettingsNotifications.status(context, prefs)
        // ReminderScheduler.refreshAll: con el permiso recién dado, se programan los recordatorios.
        app.monavi.system.reminders.ReminderSystem.requestRefresh(context, force = true)
    }

    val purposes = listOf(ConsentPurpose.ESTUDIO_MERCADO, ConsentPurpose.OFERTAS, ConsentPurpose.IA)
    LaunchedEffect(Unit) {
        // `.task { await appState.refreshSubscriptionStatus() }` (en iOS lo lee AppState).
        subscription = runCatching { ProfileRepository.fetchEntitlement() }
            .map { row -> SubscriptionStatus.from(row?.status, row?.expiresAt) }
            .getOrDefault(SubscriptionStatus.Unknown)
    }
    LaunchedEffect(Unit) {
        val userId = Backend.userId ?: return@LaunchedEffect
        purposes.forEach { purpose ->
            launch {
                val result = runCatching { ConsentRepository.current(userId, purpose) }
                consents = consents + (purpose to result.fold(
                    onSuccess = { ConsentRowState(granted = it?.granted ?: false, isLoaded = true) },
                    onFailure = { ConsentRowState(isLoaded = false, errorMessage = tr("No se pudo cargar tu preferencia. Intenta más tarde.")) },
                ))
            }
        }
    }

    fun saveConsent(purpose: ConsentPurpose, newValue: Boolean) {
        val userId = Backend.userId ?: return
        val previous = consents[purpose] ?: ConsentRowState()
        if (previous.granted == newValue) return
        consents = consents + (purpose to previous.copy(granted = newValue, isSaving = true))
        scope.launch {
            val ok = runCatching { ConsentRepository.record(userId, purpose, newValue) }.isSuccess
            if (ok && purpose == ConsentPurpose.ESTUDIO_MERCADO) prefs.putBool(SettingsKeys.marketStudyPrompted(userId), true)
            if (ok && purpose == ConsentPurpose.IA) AIConsentCenter.setCached(newValue, userId)
            consents = consents + (purpose to if (ok) {
                previous.copy(granted = newValue, isSaving = false, errorMessage = null)
            } else {
                previous.copy(isSaving = false, errorMessage = tr("No se pudo guardar el cambio. Revisa tu conexión."))
            })
        }
    }

    val state = SettingsUiState(
        language = AppLanguage.current,
        isAdvancedMode = advanced.value,
        showSavingsCardInHoy = !hideSavings.value,
        showBudgetInviteInHoy = !hideBudget.value,
        showWelcomeMissionInHoy = !hideMission.value,
        notificationStatus = notificationStatus,
        reminderLeadDays = leadDays,
        dailyLogReminder = dailyLog.value,
        dailyLogMinutes = dailyMinutes,
        testNotificationSent = testSent,
        consents = consents,
        subscription = subscription,
        isSigningOut = isSigningOut,
    )
    val actions = SettingsActions(
        navigate = onNavigate,
        setLanguage = { appState?.switchLanguage(it) },
        setAdvancedMode = { advanced.value = it },
        setShowSavingsCard = { hideSavings.value = !it },
        setShowBudgetInvite = { hideBudget.value = !it },
        setShowWelcomeMission = { hideMission.value = !it },
        requestNotifications = {
            if (Build.VERSION.SDK_INT >= 33) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                SettingsNotifications.openSystemSettings(context)
            }
        },
        openNotificationSettings = { SettingsNotifications.openSystemSettings(context) },
        setLeadDays = {
            leadDays = it.coerceIn(SettingsKeys.LEAD_DAYS_RANGE)
            prefs.reminderLeadDays = leadDays
        },
        setDailyLogReminder = { dailyLog.value = it },
        pickDailyLogTime = { showTimePicker = true },
        sendTestNotification = {
            SettingsNotifications.sendTestNotification(context)
            testSent = true
            scope.launch {
                delay(6_000)
                testSent = false
            }
        },
        setConsent = ::saveConsent,
        openUrl = { context.openUrl(it) },
        shareApp = {
            context.shareText(tr("Mira MonAvi, la app con la que ordeno mis finanzas y gano cashback con mis facturas:") + " " + PlayStore.APP_URL)
        },
        manageSubscription = { context.openUrl(PlayStore.SUBSCRIPTIONS_URL) },
        restorePurchases = { context.openUrl(PlayStore.SUBSCRIPTIONS_URL) },
        redeemCode = { context.openUrl(PlayStore.REDEEM_URL) },
        signOut = {
            scope.launch {
                isSigningOut = true
                // TODO: PushTokenRepository.remove(token) antes de cerrar sesión cuando exista FCM.
                AuthRepository.signOut()
                isSigningOut = false
            }
        },
    )
    SettingsContent(state, actions, onBack = onBack)

    if (showTimePicker) {
        DailyLogTimePickerDialog(
            minutes = dailyMinutes,
            onDismiss = { showTimePicker = false },
            onConfirm = {
                dailyMinutes = SettingsKeys.clampedDailyLogMinutes(it)
                prefs.dailyLogMinutes = dailyMinutes
                showTimePicker = false
            },
        )
    }
}

/** "8:00 p. m." / "8:00 PM" (hora del recordatorio, como el DatePicker compacto). */
internal fun formatTimeOfDay(minutes: Int, locale: Locale = AppLanguage.current.formattingLocale): String =
    LocalTime.of(minutes / 60, minutes % 60).format(DateTimeFormatter.ofPattern("h:mm a", locale))
        .replace(" ", " ").replace(" ", " ")

/** `Date.FormatStyle(date: .abbreviated)` con `.monavi`: "28 nov 2026" (en inglés "Nov 28, 2026"). */
internal fun formatAbbreviatedDate(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
    SpanishDates.format(instant, zone, if (AppLanguage.current == AppLanguage.ENGLISH) "MMM d, yyyy" else "d MMM yyyy")

/** Config.privacyPolicyURL / termsOfUseURL de iOS: en inglés abren /en/privacy y /en/terms. */
internal object LegalLinks {
    val privacyPolicy: String
        get() = if (AppLanguage.current == AppLanguage.ENGLISH) Config.PRIVACY_POLICY_URL_EN else Config.PRIVACY_POLICY_URL
    val termsOfUse: String
        get() = if (AppLanguage.current == AppLanguage.ENGLISH) Config.TERMS_OF_USE_URL_EN else Config.TERMS_OF_USE_URL
}

/** Pantalla raíz de Ajustes, sin estado propio (también la usan las capturas). */
@Composable
fun SettingsContent(state: SettingsUiState, actions: SettingsActions, onBack: (() -> Unit)? = null) {
    val colors = MonAviTheme.colors
    SettingsPage(title = tr("Ajustes"), onBack = onBack) {
        SettingsSection {
            ListRow(tr("Mi perfil"), icon = Icons.Filled.AccountCircle, showsChevron = true, onClick = { actions.navigate(SettingsRoute.Profile) })
            Sep()
            ListRow(tr("Invita amigos"), icon = Icons.Filled.CardGiftcard, showsChevron = true, onClick = { actions.navigate(SettingsRoute.Referral) })
        }

        SettingsSection(footer = tr("Para el cashback, tus ingresos cuentan hasta $3,000 al mes sin verificar.")) {
            ListRow(tr("Verificar ingresos"), icon = Icons.Outlined.Verified, showsChevron = true, onClick = { actions.navigate(SettingsRoute.IncomeVerification) })
        }

        SettingsSection(header = tr("Preferencias")) {
            // La app se "reinicia" sola en el idioma nuevo (AppState.switchLanguage).
            MenuPickerRow(
                title = tr("Idioma"),
                selected = state.language,
                options = AppLanguage.entries,
                label = { it.nativeName },
                onSelect = actions.setLanguage,
                icon = Icons.Filled.Language,
            )
            Sep()
            ToggleRow(tr("Modo avanzado"), state.isAdvancedMode, actions.setAdvancedMode)
            Sep(icon = false)
            TextRow(
                if (state.isAdvancedMode) tr("Ves categoría y etiquetas al anotar un movimiento detallado.") else tr("Solo lo esencial al anotar: cuenta, tipo y monto."),
                color = colors.secondaryLabel,
                caption = true,
            )
        }

        SettingsSection(
            header = tr("Pantalla Hoy"),
            footer = tr("Si los ocultaste con la X, aquí los vuelves a mostrar. Tus metas siguen en Ahorro y tus presupuestos en la pestaña Presupuestos (cuando creas uno, en Hoy aparecen las barras)."),
        ) {
            ToggleRow(tr("Mostrar «Tu ahorro» en Hoy"), state.showSavingsCardInHoy, actions.setShowSavingsCard)
            Sep(icon = false)
            ToggleRow(tr("Mostrar «Crea tu primer presupuesto»"), state.showBudgetInviteInHoy, actions.setShowBudgetInvite)
            Sep(icon = false)
            ToggleRow(tr("Mostrar «Misión de bienvenida»"), state.showWelcomeMissionInHoy, actions.setShowWelcomeMission)
        }

        // Doble toque (Tocar atrás), Centro de control y Apple Pay son solo de iPhone: no se muestran.
        SettingsSection(
            header = tr("Automatizaciones"),
            footer = tr("Que los avisos de tu banco o de tu app de pagos se conviertan en movimientos por confirmar."),
        ) {
            ListRow(tr("Movimientos del banco, solos"), icon = Icons.Filled.NotificationsActive, showsChevron = true, onClick = { actions.navigate(SettingsRoute.BankAlerts) })
        }

        NotificationsSection(state, actions)

        SettingsSection {
            ListRow(tr("Cuentas"), icon = Icons.Filled.CreditCard, showsChevron = true, onClick = { actions.navigate(SettingsRoute.Accounts) })
            Sep()
            ListRow(tr("Cuentas por pagar"), icon = Icons.Filled.Inbox, showsChevron = true, onClick = { actions.navigate(SettingsRoute.Bills) })
            Sep()
            ListRow(tr("Deudas"), icon = Icons.Filled.CreditCardOff, showsChevron = true, onClick = { actions.navigate(SettingsRoute.Debts) })
            Sep()
            ListRow(tr("Cashback"), icon = Icons.Filled.Star, showsChevron = true, onClick = { actions.navigate(SettingsRoute.Cashback) })
            Sep()
            ListRow(tr("Categorías"), icon = Icons.Filled.GridView, showsChevron = true, onClick = { actions.navigate(SettingsRoute.Categories) })
            Sep()
            ListRow(tr("Recurrentes"), icon = Icons.Filled.Autorenew, showsChevron = true, onClick = { actions.navigate(SettingsRoute.Recurring) })
            Sep()
            ListRow(tr("Metas de ahorro"), icon = Icons.Filled.TrackChanges, showsChevron = true, onClick = { actions.navigate(SettingsRoute.SavingsGoals) })
            Sep()
            ListRow(tr("Exportar / Importar CSV"), icon = Icons.Filled.ImportExport, showsChevron = true, onClick = { actions.navigate(SettingsRoute.DataPortability) })
            Sep()
            ListRow(tr("Sugerencias"), icon = Icons.Outlined.Lightbulb, showsChevron = true, onClick = { actions.navigate(SettingsRoute.Feedback) })
        }

        SettingsSection {
            ListRow(tr("Seguridad"), icon = Icons.Filled.Security, showsChevron = true, onClick = { actions.navigate(SettingsRoute.Security) })
        }

        PrivacySettingsSection(state.consents, actions.setConsent, actions.openUrl)

        SettingsSection(header = tr("Legal y ayuda")) {
            ListRow(tr("Ayuda y preguntas frecuentes"), icon = Icons.AutoMirrored.Filled.Help, iconTint = colors.label, onClick = { actions.openUrl(Config.SUPPORT_URL) })
            Sep()
            ListRow(tr("Política de privacidad"), icon = Icons.Filled.PanTool, iconTint = colors.label, onClick = { actions.openUrl(LegalLinks.privacyPolicy) })
            Sep()
            ListRow(tr("Términos de uso"), icon = Icons.Filled.Description, iconTint = colors.label, onClick = { actions.openUrl(LegalLinks.termsOfUse) })
            Sep()
            ListRow(tr("Escribenos"), icon = Icons.Filled.Email, iconTint = colors.label, onClick = { actions.openUrl("mailto:${Config.SUPPORT_EMAIL}") })
        }

        SettingsSection(header = tr("¿Te gusta MonAvi?")) {
            ListRow(tr("Califica MonAvi en Google Play"), icon = Icons.Filled.RateReview, iconTint = colors.label, onClick = { actions.openUrl(PlayStore.REVIEW_URL) })
            Sep()
            ListRow(tr("Comparte MonAvi"), icon = Icons.Filled.IosShare, iconTint = colors.label, onClick = actions.shareApp)
        }

        SubscriptionSection(state.subscription, actions)

        SettingsSection {
            ButtonRow(
                tr("Cerrar sesión"),
                onClick = actions.signOut,
                icon = Icons.AutoMirrored.Filled.Logout,
                destructive = true,
                loading = state.isSigningOut,
                enabled = !state.isSigningOut,
            )
        }

        SettingsSection {
            ListRow(
                tr("Eliminar cuenta"),
                icon = Icons.Filled.Delete,
                iconTint = colors.systemRed,
                titleColor = colors.systemRed,
                showsChevron = true,
                onClick = { actions.navigate(SettingsRoute.DeleteAccount) },
            )
        }
    }
}

@Composable
private fun NotificationsSection(state: SettingsUiState, actions: SettingsActions) {
    SettingsSection(
        header = tr("Notificaciones"),
        footer = tr("Te avisamos antes de que venza una cuenta por pagar o una factura, el día que vence y si se pasó. Para tus pagos fijos, unos días antes y el mismo día, para que no olvides registrarlos. También te decimos qué pagar primero cuando anotas un ingreso y, si quieres, te recordamos anotar tus gastos a la hora que elijas (solo si ese día no anotaste nada)."),
    ) {
        when (state.notificationStatus) {
            NotificationAuthStatus.AUTHORIZED -> ListRow(
                tr("Notificaciones activadas"),
                icon = Icons.Filled.CheckCircle,
                titleColor = MonAviBrand.primary,
            )
            NotificationAuthStatus.DENIED -> ButtonRow(tr("Activar en Ajustes de Android"), actions.openNotificationSettings, icon = Icons.Filled.NotificationsOff)
            NotificationAuthStatus.NOT_DETERMINED -> ButtonRow(tr("Activar notificaciones"), actions.requestNotifications, icon = Icons.Filled.Notifications)
        }
        Sep()
        val days = state.reminderLeadDays
        StepperRow(
            tr("Avisar %lld día%@ antes", days, if (days == 1) "" else "s"),
            value = days,
            range = SettingsKeys.LEAD_DAYS_RANGE,
            onValueChange = actions.setLeadDays,
        )
        Sep(icon = false)
        ToggleRow(tr("Recordarme anotar mis gastos"), state.dailyLogReminder, actions.setDailyLogReminder)
        if (state.dailyLogReminder) {
            Sep(icon = false)
            ListRow(
                tr("Hora del recordatorio"),
                onClick = actions.pickDailyLogTime,
                trailing = { TimePill(formatTimeOfDay(state.dailyLogMinutes)) },
            )
        }
        Sep(icon = false)
        ButtonRow(
            if (state.testNotificationSent) tr("Llega en 5 segundos…") else tr("Probar sonido y vibración"),
            actions.sendTestNotification,
            icon = Icons.AutoMirrored.Filled.VolumeUp,
            enabled = state.notificationStatus == NotificationAuthStatus.AUTHORIZED,
        )
    }
}

@Composable
private fun SubscriptionSection(status: SubscriptionStatus, actions: SettingsActions) {
    SettingsSection(header = tr("Suscripción")) {
        when (status) {
            is SubscriptionStatus.Active -> {
                LabeledRow(tr("Estado"), tr("Activa"))
                // Google Play no le dice a la app si se va a renovar (sin Play Billing todavía):
                // se muestra la fecha del periodo como "Renueva".
                status.expiresAt?.let {
                    Sep(icon = false)
                    LabeledRow(tr("Renueva"), formatAbbreviatedDate(it))
                }
            }
            is SubscriptionStatus.InGracePeriod -> LabeledRow(tr("Estado"), tr("En periodo de gracia"))
            SubscriptionStatus.Expired -> LabeledRow(tr("Estado"), tr("Expirada"))
            SubscriptionStatus.Revoked -> LabeledRow(tr("Estado"), tr("Revocada"))
            SubscriptionStatus.None, SubscriptionStatus.Unknown -> LabeledRow(tr("Estado"), tr("Sin suscripción"))
        }
        Sep(icon = false)
        ButtonRow(tr("Administrar suscripción"), actions.manageSubscription)
        Sep(icon = false)
        ButtonRow(tr("Restaurar compras"), actions.restorePurchases)
        Sep(icon = false)
        ButtonRow(tr("Canjear código"), actions.redeemCode)
    }
}

/** La pastilla gris del `DatePicker` compacto de iOS. */
@Composable
internal fun TimePill(text: String) {
    Text(
        text,
        style = MonAviTheme.type.body,
        color = MonAviTheme.colors.label,
        modifier = Modifier
            .clip(MonAviShapes.sm)
            .background(MonAviTheme.colors.tertiarySystemFill)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    )
}
