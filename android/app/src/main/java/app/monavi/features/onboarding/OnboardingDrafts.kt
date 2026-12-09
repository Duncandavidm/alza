package app.monavi.features.onboarding

import app.monavi.core.InterestPeriod
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.monavi.data.model.AccountType
import app.monavi.data.model.TransactionCategory
import app.monavi.core.i18n.tr
import java.util.UUID

// Borradores de cada paso (OnboardingDrafts.swift). Clases con estado de
// Compose para editar en sitio, como los `@Binding` de SwiftUI.

/** Otra cuenta además de la principal (otro banco, efectivo, ahorros). */
@Stable
class AccountDraft(name: String = "", balanceText: String = "", type: AccountType = AccountType.CASH) {
    val id: String = UUID.randomUUID().toString()
    var name by mutableStateOf(name)
    var balanceText by mutableStateOf(balanceText)
    var type by mutableStateOf(type)

    companion object {
        /** Tipos que se ofrecen al empezar. */
        val types = listOf(AccountType.CHECKING, AccountType.CASH, AccountType.SAVINGS)

        fun typeLabel(type: AccountType): String = when (type) {
            AccountType.CASH -> tr("Efectivo")
            AccountType.SAVINGS -> tr("Ahorros")
            else -> tr("Banco")
        }
    }
}

/** Cuenta fija común (luz, alquiler, agua…) que se activa y se le pone monto/día. */
@Stable
class CommonBillDraft(name: String, val category: TransactionCategory, isEnabled: Boolean = false) {
    val id: String = UUID.randomUUID().toString()
    var name by mutableStateOf(name)
    var isEnabled by mutableStateOf(isEnabled)
    var amountText by mutableStateOf("")
    var dayOfMonth by mutableIntStateOf(1)

    companion object {
        fun defaults() = listOf(
            CommonBillDraft(tr("Luz"), TransactionCategory.UTILITIES),
            CommonBillDraft(tr("Alquiler / Renta"), TransactionCategory.HOUSING),
            CommonBillDraft(tr("Agua"), TransactionCategory.UTILITIES),
            CommonBillDraft(tr("Teléfono"), TransactionCategory.UTILITIES),
            CommonBillDraft("Internet", TransactionCategory.UTILITIES),
        )
    }
}

/** Suscripciones u otras cuentas fijas que el usuario agrega. */
@Stable
class CustomFixedItemDraft(name: String = "", amountText: String = "", dayOfMonth: Int = 1) {
    val id: String = UUID.randomUUID().toString()
    var name by mutableStateOf(name)
    var amountText by mutableStateOf(amountText)
    var dayOfMonth by mutableIntStateOf(dayOfMonth)
}

/** Deuda (tarjetas de crédito, préstamos, sobregiros). */
@Stable
class DebtDraft(creditor: String = "") {
    val id: String = UUID.randomUUID().toString()
    var creditor by mutableStateOf(creditor)
    var balanceText by mutableStateOf("")

    /** Cupo total, solo para tarjetas de crédito. */
    var creditLimitText by mutableStateOf("")

    /** Día del mes en que vence el pago ("" = no lo sabe). */
    var paymentDayText by mutableStateOf("")
    var interestRateText by mutableStateOf("")
    var interestPeriod by mutableStateOf(InterestPeriod.ANNUAL)
    var minimumPaymentText by mutableStateOf("")
    var isOverdue by mutableStateOf(false)

    /** DebtDraftMath.utilization. */
    val utilization: Double?
        get() {
            val balance = OnboardingViewModel.amount(balanceText) ?: return null
            val limit = OnboardingViewModel.amount(creditLimitText) ?: return null
            if (balance.signum() <= 0 || limit.signum() <= 0) return null
            return balance.dv(limit).toDouble()
        }
}

/** Un presupuesto mensual por categoría ("" = sin presupuesto ahí). */
@Stable
class BudgetDraft(name: String, val emoji: String) {
    val id: String = UUID.randomUUID().toString()
    var name by mutableStateOf(name)
    var limitText by mutableStateOf("")

    constructor(category: TransactionCategory) : this(category.displayName, category.emoji)

    val trimmedName: String get() = name.trim().take(40)

    /** La categoría fija con ese nombre, o null si es propia. */
    val builtIn: TransactionCategory?
        get() = TransactionCategory.fromRaw(trimmedName)
            ?: TransactionCategory.entries.firstOrNull { it.displayName.equals(trimmedName, ignoreCase = true) }

    companion object {
        fun custom() = BudgetDraft("", "🏷️")

        fun defaults() = listOf(
            TransactionCategory.FOOD, TransactionCategory.GROCERIES, TransactionCategory.TRANSPORT,
            TransactionCategory.GOING_OUT, TransactionCategory.SHOPPING, TransactionCategory.ENTERTAINMENT,
        ).map { BudgetDraft(it) }

        val addable = listOf(
            TransactionCategory.FOOD, TransactionCategory.GROCERIES, TransactionCategory.TRANSPORT, TransactionCategory.GOING_OUT,
            TransactionCategory.SHOPPING, TransactionCategory.ENTERTAINMENT, TransactionCategory.HOUSING, TransactionCategory.UTILITIES,
            TransactionCategory.CLOTHING, TransactionCategory.SUBSCRIPTIONS, TransactionCategory.HEALTH, TransactionCategory.EDUCATION,
            TransactionCategory.PETS, TransactionCategory.GIFTS, TransactionCategory.TRAVEL, TransactionCategory.OTHER,
        )
    }
}

/** Una meta de texto libre con monto opcional (1.1.5). */
@Stable
class GoalDraft(text: String = "", amountText: String = "") {
    val id: String = UUID.randomUUID().toString()
    var text by mutableStateOf(text)
    var amountText by mutableStateOf(amountText)
}

/** "¿Cada cuánto te pagan?". */
enum class PayFrequency(private val displayKey: String, private val placeholderKey: String) {
    MONTHLY("Mensual", "¿Cuánto te pagan al mes?"),
    BIWEEKLY("Quincenal", "¿Cuánto te pagan cada quincena?"),
    WEEKLY("Semanal", "¿Cuánto te pagan cada semana?"),
    DAILY("Diario", "¿Cuánto ganas por día, más o menos?");

    val displayName: String get() = tr(displayKey)
    val amountPlaceholder: String get() = tr(placeholderKey)
}
