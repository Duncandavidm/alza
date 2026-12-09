package app.monavi.data.model

import app.monavi.core.i18n.tr
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Normalizer
import java.time.Instant

// Port de MonAvi/Core/Models/Debt.swift

@Serializable
enum class DebtStatus(val raw: String) {
    @SerialName("active") ACTIVE("active"),
    @SerialName("in_restructuring") IN_RESTRUCTURING("in_restructuring"),
    @SerialName("paid_off") PAID_OFF("paid_off");

    val id: String get() = raw

    val displayName: String
        get() = when (this) {
            ACTIVE -> tr("Activa")
            IN_RESTRUCTURING -> tr("En reestructuracion")
            PAID_OFF -> tr("Pagada")
        }
}

/**
 * Tarjetas de credito, prestamos, sobregiros: deudas con tasa de interes y
 * posible mora.
 */
@Serializable
data class Debt(
    val id: String,
    @SerialName("user_id") val userId: String,
    val creditor: String,
    val balance: Money,
    @SerialName("credit_limit") val creditLimit: Money? = null,
    @SerialName("interest_rate_monthly") val interestRateMonthly: Money? = null,
    @SerialName("minimum_payment") val minimumPayment: Money? = null,
    @SerialName("due_date") val dueDate: String? = null,
    @SerialName("is_overdue") val isOverdue: Boolean,
    val status: DebtStatus,
    @SerialName("created_at") val createdAt: Timestamp,
    @SerialName("updated_at") val updatedAt: Timestamp,
    /** Dia del mes en que vence el pago (0079). */
    @SerialName("payment_day") val paymentDay: Int? = null,
    /** Dia del mes en que corta la tarjeta (0110). */
    @SerialName("statement_day") val statementDay: Int? = null,
) {
    val dueDateValue: Instant? get() = InvoiceDateFormat.date(dueDate)

    /** Tarjeta de credito: tiene cupo o se llama como una (igual que debt_is_card en la base). */
    val isCard: Boolean
        get() {
            if ((creditLimit ?: BigDecimal.ZERO).signum() > 0) return true
            val name = foldDiacritics(creditor).lowercase()
            return listOf("tarjeta", "visa", "master", "amex", "american express", "clave", "credito").any { name.contains(it) }
        }

    /** Cupo disponible (cupo - lo que se debe). null sin cupo anotado. */
    val availableCredit: BigDecimal?
        get() {
            val limit = creditLimit ?: return null
            if (limit.signum() <= 0) return null
            return (limit - balance).max(BigDecimal.ZERO)
        }

    /** Pago minimo anotado, o 3% del saldo si no lo puso (como en el analisis financiero). */
    val estimatedMinimum: BigDecimal
        get() {
            val minimum = minimumPayment
            if (minimum != null && minimum.signum() > 0) return minimum.min(balance)
            return DebtMinimum.minimum(minimumPayment = null, balance = balance).min(balance)
        }
}

/**
 * `FinancialSnapshot.minimum(for:)` de iOS: el minimo anotado o, si no hay,
 * 3% del saldo redondeado a entero (NSDecimalRound .plain = HALF_UP).
 */
object DebtMinimum {
    fun minimum(minimumPayment: BigDecimal?, balance: BigDecimal): BigDecimal {
        if (minimumPayment != null && minimumPayment.signum() > 0) return minimumPayment
        return (balance * BigDecimal(3)).divide(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP)
    }
}

@Serializable
data class NewDebt(
    @SerialName("user_id") val userId: String,
    val creditor: String,
    val balance: Money,
    @SerialName("credit_limit") val creditLimit: Money?,
    @SerialName("interest_rate_monthly") val interestRateMonthly: Money?,
    @SerialName("minimum_payment") val minimumPayment: Money?,
    @SerialName("due_date") val dueDate: String?,
    @SerialName("is_overdue") val isOverdue: Boolean,
    /** Solo viaja si se puso (la columna es de 0079). */
    @SerialName("payment_day") val paymentDay: Int? = null,
    /** Solo viaja si se puso (0110). */
    @SerialName("statement_day") val statementDay: Int? = null,
)

/** Sin tildes (como `folding(options: .diacriticInsensitive)`). */
internal fun foldDiacritics(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
