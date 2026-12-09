package app.monavi.data.model

import app.monavi.core.i18n.tr
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.math.BigDecimal

// Port de MonAvi/Core/Models/Account.swift

@Serializable
enum class AccountType(val raw: String) {
    @SerialName("checking") CHECKING("checking"),
    @SerialName("savings") SAVINGS("savings"),
    @SerialName("credit_card") CREDIT_CARD("credit_card"),
    @SerialName("investment") INVESTMENT("investment"),
    @SerialName("cash") CASH("cash"),
    @SerialName("loan") LOAN("loan"),
    @SerialName("other") OTHER("other");

    val id: String get() = raw

    val displayName: String
        get() = when (this) {
            CHECKING -> tr("Cuenta bancaria")
            SAVINGS -> tr("Ahorro")
            CREDIT_CARD -> tr("Tarjeta de credito")
            INVESTMENT -> tr("Inversion")
            CASH -> tr("Efectivo")
            LOAN -> tr("Prestamo")
            OTHER -> tr("Otra")
        }

    /** Ahorros e inversiones: no se usan por defecto para el gasto del dia. */
    val isReserve: Boolean get() = this == SAVINGS || this == INVESTMENT

    /** Tarjetas y prestamos: el saldo es lo que se debe. */
    val isLiability: Boolean get() = this == CREDIT_CARD || this == LOAN

    companion object {
        fun fromRaw(raw: String?): AccountType? = entries.firstOrNull { it.raw == raw }
    }
}

@Serializable
data class Account(
    val id: String,
    @SerialName("user_id") val userId: String,
    val name: String,
    val type: AccountType,
    val balance: Money,
    val currency: String,
    @SerialName("created_at") val createdAt: Timestamp,
    @SerialName("updated_at") val updatedAt: Timestamp,
    /** Tarjeta de credito vinculada a su deuda (0079). null en el resto. */
    @SerialName("debt_id") val debtId: String? = null,
    /** Dinero bloqueado hasta esta fecha ("yyyy-MM-dd", 0082). null = siempre disponible. */
    @SerialName("available_on") val availableOn: String? = null,
) {
    /**
     * Lo que se ve como saldo: en una tarjeta, cuanto se debe (en positivo);
     * en el resto, el saldo tal cual.
     */
    val displayAmount: BigDecimal get() = if (type == AccountType.CREDIT_CARD) balance.abs() else balance

    val balanceCaption: String
        get() = when (type) {
            AccountType.CREDIT_CARD -> if (balance.signum() <= 0) tr("Debes") else tr("A favor")
            AccountType.LOAN -> tr("Debes")
            else -> type.displayName
        }
}

/** Payload para crear una cuenta (sin campos generados por la base). */
@Serializable
data class NewAccount(
    @SerialName("user_id") val userId: String,
    val name: String,
    val type: AccountType,
    val balance: Money,
    val currency: String,
    /** Solo viaja si tiene bloqueo (la columna es de 0082). */
    @SerialName("available_on") val availableOn: String? = null,
)

/** Icono de cada tipo de cuenta (en iOS, SF Symbols). */
object AccountIcon {
    fun symbol(type: AccountType): String = when (type) {
        AccountType.CHECKING -> "building.columns"
        AccountType.SAVINGS -> "banknote"
        AccountType.CREDIT_CARD -> "creditcard"
        AccountType.INVESTMENT -> "chart.line.uptrend.xyaxis"
        AccountType.CASH -> "dollarsign.circle"
        AccountType.LOAN -> "doc.text"
        AccountType.OTHER -> "wallet.pass"
    }
}
