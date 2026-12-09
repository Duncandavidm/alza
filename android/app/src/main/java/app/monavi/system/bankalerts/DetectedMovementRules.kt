package app.monavi.system.bankalerts

import app.monavi.core.bankalerts.DetectedMovement
import app.monavi.core.bankalerts.DetectedMovementStore
import app.monavi.core.categories.CategoryKeywordGuesser
import app.monavi.data.model.Account
import app.monavi.data.model.AccountType
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.TransactionCategory
import java.time.Instant

// Port de las reglas puras de DetectedMovementActions (DetectBankMovementIntent.swift):
// la cuenta y la categoria sugeridas y el "parece que ya lo anotaste".

object DetectedMovementRules {
    /** Ventana para avisar "parece que ya lo anotaste" (a mano o con la billetera). */
    const val DUPLICATE_WINDOW_SECONDS = 45L * 60

    /**
     * La cuenta sugerida: la elegida para ese movimiento; si no, la enlazada a
     * esa tarjeta (4 dígitos o tarjeta de la billetera); si no, la principal
     * (si no es tarjeta de crédito ni préstamo); si no, la primera de uso
     * diario (ni tarjeta, ni préstamo, ni ahorro, ni inversión); si no, la primera.
     */
    fun suggestedAccountId(
        movement: DetectedMovement,
        accounts: List<Account>,
        store: DetectedMovementStore,
        primaryAccountId: String?,
    ): String? {
        fun has(id: String?) = id != null && accounts.any { it.id.equals(id, ignoreCase = true) }
        fun idOf(id: String) = accounts.first { it.id.equals(id, ignoreCase = true) }.id
        movement.accountId?.let { if (has(it)) return idOf(it) }
        store.accountId(movement.cardKey)?.let { if (has(it)) return idOf(it) }
        accounts.firstOrNull { it.id.equals(primaryAccountId, ignoreCase = true) }
            ?.takeIf { it.type != AccountType.CREDIT_CARD && it.type != AccountType.LOAN }
            ?.let { return it.id }
        val everyday = accounts.firstOrNull {
            it.type !in setOf(AccountType.CREDIT_CARD, AccountType.LOAN, AccountType.SAVINGS, AccountType.INVESTMENT)
        }
        return (everyday ?: accounts.firstOrNull())?.id
    }

    /** La categoría adivinada por el comercio (o Ingreso si entra dinero y no se adivina otra). */
    fun suggestedCategory(movement: DetectedMovement): TransactionCategory? {
        val text = movement.counterpart ?: ""
        if (movement.isIncome) return CategoryKeywordGuesser.category(text, isInflow = true) ?: TransactionCategory.INCOME
        return CategoryKeywordGuesser.category(text, isInflow = false)
    }

    /** Ya hay un movimiento con el mismo monto (y signo) en los últimos minutos. */
    fun alreadyLogged(movement: DetectedMovement, recent: List<FinanceTransaction>, now: Instant): Boolean {
        val since = now.minusSeconds(DUPLICATE_WINDOW_SECONDS)
        return recent.any { it.occurredAt >= since && it.amount.compareTo(movement.signedAmount) == 0 }
    }
}
