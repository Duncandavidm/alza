package app.monavi.data.repo

import app.monavi.core.i18n.tr
import app.monavi.data.model.DebtPayoffStrategy
import app.monavi.data.model.DebtStatus
import app.monavi.data.model.Money
import app.monavi.data.model.MovementType
import app.monavi.data.model.NewTransaction
import app.monavi.data.model.PaymentAdviceItem
import app.monavi.data.model.PaymentAdviceResponse
import app.monavi.data.model.TransactionCategory
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.math.BigDecimal
import java.time.Instant

/**
 * Core/PaymentAdviceService.swift y Core/PaymentAdviceActions.swift: "que
 * pagar primero" al registrar un ingreso, y las acciones de pagar.
 *
 * Quedan para quien llama: `CardPaymentTracker.markPaid` (marca local),
 * la celebracion de "¡Deuda pagada!" y `ReviewPrompter`.
 */
object PaymentAdviceRepository {

    /**
     * Edge Function `prioritize-payments`. La estrategia sale de la
     * preferencia guardada (`DebtPayoffStrategy.STORAGE_KEY`); si no hay, avalancha.
     */
    suspend fun fetch(
        userId: String,
        incomeAmount: BigDecimal,
        strategy: DebtPayoffStrategy = DebtPayoffStrategy.AVALANCHE,
    ): PaymentAdviceResponse =
        invokeFunctionDecoding("prioritize-payments", buildJsonObject {
            put("userId", userId.uppercase())
            put("incomeAmount", incomeAmount.toDouble())
            put("debtStrategy", strategy.raw)
        })

    /** Registra el pago de un renglon del consejo y marca su origen (factura, fijo o deuda). */
    suspend fun markPaid(item: PaymentAdviceItem, userId: String) {
        val accountId = item.accountId.takeIf { isUuid(it) } ?: return
        val movementType = MovementType.fromRaw(item.movementType) ?: return
        val amount = BigDecimal.valueOf(item.amount)
        TransactionsRepository.add(
            NewTransaction(
                userId = userId,
                accountId = accountId,
                amount = movementType.signedAmount(amount),
                movementType = movementType,
                category = item.category,
                description = item.name,
                occurredAt = Instant.now(),
            )
        )
        when {
            item.source == "bill" && isUuid(item.id) -> BillsRepository.setPaid(item.id)
            item.source == "recurring" && isUuid(item.id) -> RecurringRepository.markLogged(item.id)
            item.source == "debt" && isUuid(item.id) -> applyDebtPayment(item.id, amount)
        }
    }

    /**
     * Pagar una deuda. Tarjeta con su cuenta (0079): transferencia de la
     * cuenta de origen a la tarjeta (la deuda baja sola por trigger). Si
     * no, un gasto "Pago a ..." y se descuenta el saldo de la deuda.
     */
    suspend fun payDebt(debtId: String, amount: BigDecimal, accountId: String, creditor: String, userId: String) {
        val cardId = AccountsRepository.linkedAccountId(debtId)
        if (cardId != null && cardId != accountId) {
            val sourceName = runCatching { AccountsRepository.accountName(accountId) }.getOrNull() ?: tr("tu cuenta")
            TransactionsRepository.add(
                NewTransaction(
                    userId = userId,
                    accountId = accountId,
                    amount = amount.abs().negate(),
                    movementType = MovementType.TRANSFERENCIA,
                    category = TransactionCategory.TRANSFERS.raw,
                    description = "Pago a $creditor",
                    occurredAt = Instant.now(),
                )
            )
            TransactionsRepository.add(
                NewTransaction(
                    userId = userId,
                    accountId = cardId,
                    amount = amount.abs(),
                    movementType = MovementType.TRANSFERENCIA,
                    category = TransactionCategory.TRANSFERS.raw,
                    description = "Pago recibido desde $sourceName",
                    occurredAt = Instant.now(),
                )
            )
            return
        }
        TransactionsRepository.add(
            NewTransaction(
                userId = userId,
                accountId = accountId,
                amount = MovementType.GASTO.signedAmount(amount),
                movementType = MovementType.GASTO,
                category = null,
                description = "Pago a $creditor",
                occurredAt = Instant.now(),
            )
        )
        applyDebtPayment(debtId, amount)
    }

    @Serializable
    private data class DebtBalanceRow(val balance: Money, val creditor: String)

    /** Resultado de aplicar un pago: true si la deuda quedo pagada con este pago (para celebrarlo). */
    data class DebtPaymentResult(val creditor: String, val newBalance: BigDecimal, val justPaidOff: Boolean)

    /** Baja el saldo de la deuda (sin pasar de 0) y la marca pagada si llega a 0. */
    suspend fun applyDebtPayment(debtId: String, amount: BigDecimal): DebtPaymentResult {
        val current = db.from("debts").select(Columns.raw("balance, creditor")) {
            filter { eq("id", debtId) }
            single()
        }.decodeAs<DebtBalanceRow>()
        val newBalance = BigDecimal.ZERO.max(current.balance - amount)
        db.from("debts").update(buildJsonObject { putMoney("balance", newBalance) }) { filter { eq("id", debtId) } }
        if (newBalance.signum() <= 0) {
            db.from("debts").update(buildJsonObject { put("status", DebtStatus.PAID_OFF.raw) }) { filter { eq("id", debtId) } }
        }
        return DebtPaymentResult(
            creditor = current.creditor,
            newBalance = newBalance,
            justPaidOff = newBalance.signum() <= 0 && current.balance.signum() > 0,
        )
    }

    private fun isUuid(text: String): Boolean = runCatching { java.util.UUID.fromString(text) }.isSuccess
}
