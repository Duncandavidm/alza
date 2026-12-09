package app.monavi.system.bankalerts

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import app.monavi.core.MoneyFormat
import app.monavi.core.PrimaryAccount
import app.monavi.core.bankalerts.DetectedMovement
import app.monavi.core.bankalerts.DetectedMovementStore
import app.monavi.core.i18n.tr
import app.monavi.data.Backend
import app.monavi.data.model.Account
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import app.monavi.data.model.NewTransaction
import app.monavi.data.model.TransactionCategory
import app.monavi.data.repo.AccountsRepository
import app.monavi.data.repo.TransactionsRepository
import app.monavi.system.reminders.Reminders
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.math.BigDecimal
import java.time.Instant

// Port de DetectedMovementActions (MonAvi/Core/BankAlerts/DetectBankMovementIntent.swift).
// En Android el aviso llega por BankNotificationListener en vez de Atajos.

/**
 * Lo que se puede hacer con un movimiento detectado: detectarlo (el servicio
 * de notificaciones o "Probar" en la guía), registrarlo (botón de la
 * notificación o la revisión) o descartarlo. Nunca se guarda un movimiento
 * del banco sin que la persona lo confirme; los pagos con la billetera se
 * anotan solos si "Anotar mis pagos automáticamente" está encendido (iOS 1.1.4).
 */
object DetectedMovementActions {
    /** Cambia con cada movimiento nuevo, registrado o descartado (para que Compose redibuje). */
    var revision by mutableIntStateOf(0)
        private set

    private val main = Handler(Looper.getMainLooper())

    val store: DetectedMovementStore get() = DetectedMovementStore()
    val prefs: BankAlertsPrefs get() = BankAlertsPrefs()

    /** `Notification.Name.detectedMovementsChanged` de iOS. */
    fun notifyChanged() {
        main.post { revision++ }
    }

    /** La sesión guardada (al despertar el servicio, Supabase todavía la está leyendo). */
    suspend fun awaitUserId(): String? {
        Backend.userId?.let { return it }
        withTimeoutOrNull(5_000) { Backend.client.auth.sessionStatus.first { it !is SessionStatus.Initializing } }
        return Backend.userId
    }

    /**
     * Un movimiento leído de una notificación: si es de la billetera y se anota
     * solo, se registra; si no, queda por confirmar y avisa "Pago detectado".
     * Devuelve el movimiento (null si no hay sesión o si ya estaba por confirmar).
     */
    suspend fun detect(context: Context, movement: DetectedMovement, now: Instant = Instant.now()): DetectedMovement? {
        val userId = awaitUserId() ?: return null
        if (movement.source == BankNotificationReader.WALLET_SOURCE && !movement.isIncome && prefs.walletAutoRegister) {
            if (registerAutomatically(context, movement, userId, now)) return movement
        }
        return keepForConfirmation(context, movement, userId, now)
    }

    private suspend fun keepForConfirmation(context: Context, detected: DetectedMovement, userId: String, now: Instant): DetectedMovement? {
        val movement = detected.copy(possibleDuplicate = alreadyLogged(detected, userId, now))
        if (!store.add(movement)) return null
        notifyChanged()
        BankAlertNotifications.showDetected(context, movement)
        return movement
    }

    /** Ya hay un movimiento con el mismo monto en los últimos minutos (si falla la red: no). */
    private suspend fun alreadyLogged(movement: DetectedMovement, userId: String, now: Instant): Boolean {
        val recent = runCatching {
            TransactionsRepository.fetchSince(userId, now.minusSeconds(DetectedMovementRules.DUPLICATE_WINDOW_SECONDS), limit = 50)
        }.getOrDefault(emptyList())
        return DetectedMovementRules.alreadyLogged(movement, recent, now)
    }

    /**
     * Pago con la billetera: se anota sin preguntar en la cuenta de esa tarjeta
     * (o la principal) y con la categoría del comercio. false si mejor queda
     * por confirmar (posible duplicado, sin cuentas o error de red).
     */
    private suspend fun registerAutomatically(context: Context, movement: DetectedMovement, userId: String, now: Instant): Boolean {
        if (alreadyLogged(movement, userId, now)) return false
        return try {
            val accounts = AccountsRepository.fetchAll(userId)
            val accountId = suggestedAccountId(movement, accounts) ?: return false
            val category = DetectedMovementRules.suggestedCategory(movement)
            // Se guarda primero en la lista (para que register lo saque) y se registra.
            if (!store.add(movement)) return true // ya se avisó este mismo pago
            val alreadyLinked = store.accountId(movement.cardKey) != null
            register(context, movement, userId, accountId, category = category, description = null, rememberCard = !alreadyLinked)
            val accountName = accounts.firstOrNull { it.id == accountId }?.name ?: tr("tu cuenta")
            val categoryText = category?.let { " · ${it.emoji} ${tr(it.displayName)}" } ?: ""
            BankAlertNotifications.showSimple(
                context,
                tag = "wallet-done-${movement.id}",
                title = tr("Gasto anotado ✓"),
                body = tr("%@ por %@ en %@%@. Toca para revisarlo.", movement.displayTitle, MoneyFormat.appCurrency(movement.amount.abs()), accountName, categoryText),
                openUrl = "monavi://home",
            )
            true
        } catch (e: Exception) {
            store.remove(movement.id)
            notifyChanged()
            false
        }
    }

    /** La cuenta sugerida (ver [DetectedMovementRules.suggestedAccountId]). */
    fun suggestedAccountId(movement: DetectedMovement, accounts: List<Account>): String? =
        DetectedMovementRules.suggestedAccountId(movement, accounts, store, PrimaryAccount.id)

    /**
     * Guarda el movimiento (con lo que la persona ajustó en la revisión) con el
     * repositorio de movimientos y lo saca de la lista por confirmar.
     */
    suspend fun register(
        context: Context,
        movement: DetectedMovement,
        userId: String,
        accountId: String,
        amount: BigDecimal? = null,
        isIncome: Boolean? = null,
        category: TransactionCategory?,
        description: String?,
        rememberCard: Boolean = true,
    ): FinanceTransaction {
        val income = isIncome ?: movement.isIncome
        val type = if (income) MovementType.INGRESO else MovementType.GASTO
        val magnitude = (amount ?: movement.amount).abs()
        val trimmed = description?.trim()
        val created = TransactionsRepository.add(
            NewTransaction(
                userId = userId,
                accountId = accountId,
                amount = type.signedAmount(magnitude),
                movementType = type,
                category = category?.raw,
                description = if (trimmed.isNullOrEmpty()) movement.displayTitle else trimmed,
                occurredAt = movement.detectedAt,
            ),
        )
        if (rememberCard) store.remember(movement.cardKey, movement.cardName?.trim()?.ifEmpty { null } ?: movement.cardLabel, accountId)
        store.remove(movement.id)
        BankAlertNotifications.cancelDetected(context, movement.id)
        notifyChanged()
        if (!income && movement.source == BankNotificationReader.WALLET_SOURCE) {
            // Pago con Wallet: a la hora, «Escanea la factura de este pago y gana 1%», unida a este gasto.
            Reminders.scheduleReceiptScanReminder(created.id, movement.counterpart, magnitude, movement.partnerName, movement.detectedAt)
        } else if (!income && movement.partnerName != null) {
            // Pago en un comercio aliado: recordar escanear la factura (cashback).
            Reminders.sendPartnerCardPaymentHint(movement.partnerName)
        }
        return created
    }

    /** Botón "Registrar" de la notificación (sin abrir la app): con la cuenta y la categoría sugeridas. */
    suspend fun registerFromNotification(context: Context, id: String?) {
        val movement = id?.let { store.movement(it) } ?: return
        try {
            val userId = awaitUserId() ?: error("Sin sesión")
            val accounts = AccountsRepository.fetchAll(userId)
            val accountId = suggestedAccountId(movement, accounts)
            if (accountId == null) {
                BankAlertNotifications.showSimple(
                    context, "detected-failed-$id", tr("Falta una cuenta"),
                    tr("Crea una cuenta en MonAvi para registrar tus movimientos."), openUrl = "monavi://home",
                )
                return
            }
            register(context, movement, userId, accountId, category = DetectedMovementRules.suggestedCategory(movement), description = null, rememberCard = false)
            val name = accounts.firstOrNull { it.id == accountId }?.name ?: tr("tu cuenta")
            BankAlertNotifications.showSimple(
                context, "detected-done-$id", tr("Listo ✓"),
                tr("Registramos %@ por %@ en %@.", movement.displayTitle, MoneyFormat.appCurrency(movement.amount.abs()), name),
            )
        } catch (e: Exception) {
            BankAlertNotifications.showSimple(
                context, "detected-failed-$id", tr("No se pudo registrar"),
                tr("Abre MonAvi para registrar este movimiento. Revisa tu conexión a internet."),
                openUrl = DetectedMovementLinks.reviewUrl(id),
            )
        }
    }

    fun dismiss(context: Context, id: String) {
        store.remove(id)
        BankAlertNotifications.cancelDetected(context, id)
        notifyChanged()
    }
}

// MARK: - Textos traducidos (DetectedMovement de core usa L(), solo en español)

/** "Café La Esquina", o "Compra" / "Dinero recibido" si el aviso no trae el nombre. */
val DetectedMovement.displayTitle: String
    get() = counterpart?.takeIf { it.isNotEmpty() } ?: if (isIncome) tr("Dinero recibido") else tr("Compra")

/** "Pago detectado" / "Ingreso detectado". */
val DetectedMovement.displayNotificationTitle: String
    get() = if (isIncome) tr("Ingreso detectado") else tr("Pago detectado")

/** "Café La Esquina · $12.40 (•4021)". */
val DetectedMovement.displayNotificationBody: String
    get() {
        var body = "$displayTitle · ${MoneyFormat.appCurrency(amount.abs())}"
        cardLabel?.let { body += " ($it)" }
        return body
    }
