package app.monavi.data.model

import app.monavi.core.i18n.tr
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId

// Port de MonAvi/Core/Models/Bill.swift

@Serializable
enum class BillPriority(val raw: String) {
    @SerialName("critica") CRITICA("critica"),
    @SerialName("alta") ALTA("alta"),
    @SerialName("normal") NORMAL("normal"),
    @SerialName("baja") BAJA("baja");

    val id: String get() = raw

    val displayName: String
        get() = when (this) {
            CRITICA -> tr("Critica")
            ALTA -> tr("Alta")
            NORMAL -> tr("Normal")
            BAJA -> tr("Baja")
        }
}

@Serializable
enum class BillStatus(val raw: String) {
    @SerialName("pendiente") PENDIENTE("pendiente"),
    @SerialName("pagada") PAGADA("pagada"),
}

/** Formato de la columna `due_date` (Postgres `date`): "yyyy-MM-dd" en UTC. */
object BillDateFormat {
    fun string(date: Instant): String = InvoiceDateFormat.string(date)

    /** Si el texto no se entiende, "ahora" (igual que iOS). */
    fun date(string: String): Instant = InvoiceDateFormat.date(string) ?: Instant.now()
}

/**
 * "Cuenta por pagar": factura o recibo pendiente con fecha de vencimiento.
 */
@Serializable
data class Bill(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("account_id") val accountId: String,
    val name: String,
    val amount: Money,
    @SerialName("due_date") val dueDate: String,
    val category: String? = null,
    @SerialName("movement_type") val movementType: MovementType,
    val priority: BillPriority,
    val status: BillStatus,
    @SerialName("recurring_transaction_id") val recurringTransactionId: String? = null,
    @SerialName("created_at") val createdAt: Timestamp,
    @SerialName("updated_at") val updatedAt: Timestamp,
) {
    val dueDateValue: Instant get() = BillDateFormat.date(dueDate)

    fun isOverdue(now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): Boolean =
        status == BillStatus.PENDIENTE && dueDateValue.localDay(zone) < now.localDay(zone)
}

@Serializable
data class NewBill(
    @SerialName("user_id") val userId: String,
    @SerialName("account_id") val accountId: String,
    val name: String,
    val amount: Money,
    @SerialName("due_date") val dueDate: String,
    val category: String?,
    @SerialName("movement_type") val movementType: MovementType,
    val priority: BillPriority,
)
