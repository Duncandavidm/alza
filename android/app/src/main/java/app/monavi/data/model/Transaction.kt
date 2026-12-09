package app.monavi.data.model

import app.monavi.core.i18n.tr
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.math.BigDecimal

// Port de MonAvi/Core/Models/Transaction.swift

/** Tipos de movimiento: el dueño ve QUE TIPO de cosa fue, no solo +/-. */
@Serializable
enum class MovementType(val raw: String) {
    @SerialName("ingreso") INGRESO("ingreso"),
    @SerialName("gasto") GASTO("gasto"),
    @SerialName("pago_proveedor") PAGO_PROVEEDOR("pago_proveedor"),
    @SerialName("inversion") INVERSION("inversion"),
    @SerialName("transferencia") TRANSFERENCIA("transferencia");

    val id: String get() = raw

    val emoji: String
        get() = when (this) {
            INGRESO -> "💰"
            GASTO -> "💸"
            PAGO_PROVEEDOR -> "🏭"
            INVERSION -> "📈"
            TRANSFERENCIA -> "💳"
        }

    val displayName: String
        get() = when (this) {
            INGRESO -> tr("Ingreso")
            GASTO -> tr("Gasto")
            PAGO_PROVEEDOR -> tr("Pago a proveedor")
            INVERSION -> tr("Inversión")
            TRANSFERENCIA -> tr("Transferencia")
        }

    /** true = entra dinero, false = sale dinero de la cuenta. */
    val isInflow: Boolean get() = this == INGRESO

    /**
     * Tipo + categoria con que se muestra/guarda en "Anotar movimiento":
     * pago_proveedor -> gasto + Proveedores, transferencia -> gasto +
     * Transferencias; los demas quedan igual (sin categoria forzada).
     */
    val quickAddMapping: Pair<MovementType, TransactionCategory?>
        get() = when (this) {
            PAGO_PROVEEDOR -> GASTO to TransactionCategory.SUPPLIERS
            TRANSFERENCIA -> GASTO to TransactionCategory.TRANSFERS
            INGRESO, GASTO, INVERSION -> this to null
        }

    /**
     * Normaliza el monto que escribe el usuario (siempre positivo en la UI)
     * al signo que se guarda en la base (positivo = entra, negativo = sale).
     */
    fun signedAmount(magnitude: BigDecimal): BigDecimal = if (isInflow) magnitude.abs() else magnitude.abs().negate()

    // En iOS `tintColor` es MonAviBrand.primary si entra y MonAviBrand.alert si sale (vive en ui/theme).

    companion object {
        /** Los unicos tipos que ofrece "Anotar movimiento". */
        val quickAddTypes: List<MovementType> = listOf(INGRESO, GASTO, INVERSION)

        fun fromRaw(raw: String?): MovementType? = entries.firstOrNull { it.raw == raw }
    }
}

/**
 * amount positivo = entra dinero, negativo = sale dinero. movementType
 * agrega el "que tipo de cosa fue" sin cambiar esa convencion.
 */
@Serializable
data class FinanceTransaction(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("account_id") val accountId: String,
    val amount: Money,
    @SerialName("movement_type") val movementType: MovementType,
    val category: String? = null,
    val description: String? = null,
    val tags: List<String>,
    /** Moneda/monto original si se convirtio automaticamente. */
    @SerialName("original_currency") val originalCurrency: String? = null,
    @SerialName("original_amount") val originalAmount: Money? = null,
    @SerialName("occurred_at") val occurredAt: Timestamp,
    @SerialName("created_at") val createdAt: Timestamp,
    /** CUFE de la factura de la que salio (lo pone el servidor, 0087). */
    @SerialName("invoice_cufe") val invoiceCufe: String? = null,
) {
    /** Viene de una factura leida: no se edita (el servidor tambien lo bloquea), solo se elimina. */
    val isFromInvoice: Boolean get() = invoiceCufe != null
}

@Serializable
data class NewTransaction(
    @SerialName("user_id") val userId: String,
    @SerialName("account_id") val accountId: String,
    val amount: Money,
    @SerialName("movement_type") val movementType: MovementType,
    val category: String?,
    val description: String?,
    val tags: List<String> = emptyList(),
    @SerialName("original_currency") val originalCurrency: String? = null,
    @SerialName("original_amount") val originalAmount: Money? = null,
    @SerialName("occurred_at") val occurredAt: Timestamp,
)

/**
 * Los `raw` son lo que se guarda en la columna `category` (y en
 * budgets.category): NO cambiarlos, solo agregar nuevos.
 */
enum class TransactionCategory(val raw: String, val emoji: String, val hex: String) {
    INCOME("Ingreso", "💰", "#00A585"),
    HOUSING("Vivienda", "🏠", "#00A585"),
    FOOD("Comida", "🍔", "#F4A07A"),
    GROCERIES("Supermercado", "🛒", "#F2C14E"),
    UTILITIES("Servicios", "💡", "#4A90E2"),
    TRANSPORT("Transporte", "🚗", "#E85D75"),
    SHOPPING("Compras", "🛍️", "#B37FEB"),
    CLOTHING("Ropa", "👕", "#5BC0BE"),
    GOING_OUT("Salir", "🍻", "#FF8C42"),
    ENTERTAINMENT("Entretenimiento", "🎬", "#D65DB1"),
    SUBSCRIPTIONS("Suscripciones", "📺", "#7A86E8"),
    HEALTH("Salud", "🩺", "#2BB673"),
    EDUCATION("Educación", "📚", "#3D7EA6"),
    PETS("Mascotas", "🐾", "#C49A6C"),
    GIFTS("Regalos", "🎁", "#F28AB2"),
    TRAVEL("Viajes", "✈️", "#36B5D8"),
    SAVINGS("Ahorro", "💵", "#027A64"),
    /** Antes era el tipo de movimiento "Pago a proveedor". */
    SUPPLIERS("Proveedores", "🏭", "#8D6E63"),
    /** Antes era el tipo de movimiento "Transferencia". */
    TRANSFERS("Transferencias", "🔁", "#5C7CFA"),
    OTHER("Otro", "📦", "#9AA5A1");

    val id: String get() = raw

    /** Nombre para mostrar en el idioma de la app (en la base se guarda `raw`). */
    val displayName: String get() = tr(raw)

    /** Color ARGB (0xFFRRGGBB) del `hex`. */
    val argb: Long get() = 0xFF000000L or hex.removePrefix("#").toLong(16)

    companion object {
        /** Coincidencia exacta con lo guardado (como `TransactionCategory(rawValue:)`). */
        fun fromRaw(raw: String?): TransactionCategory? = entries.firstOrNull { it.raw == raw }
    }
}
