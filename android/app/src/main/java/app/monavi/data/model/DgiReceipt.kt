package app.monavi.data.model

import app.monavi.core.i18n.tr
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

// Port de MonAvi/Core/Models/DgiReceipt.swift

@Serializable
enum class DgiReceiptStatus(val raw: String) {
    @SerialName("pendiente") PENDIENTE("pendiente"),
    @SerialName("confirmada") CONFIRMADA("confirmada"),
    @SerialName("rechazada") RECHAZADA("rechazada"),
    @SerialName("expirada") EXPIRADA("expirada");

    val id: String get() = raw

    val displayName: String
        get() = when (this) {
            PENDIENTE -> tr("Pendiente")
            CONFIRMADA -> tr("Confirmada")
            RECHAZADA -> tr("Rechazada")
            EXPIRADA -> tr("Expirada")
        }

    /** Texto claro para la lista: nunca dejar al usuario adivinando. */
    val statusExplanation: String
        get() = when (this) {
            PENDIENTE -> tr("Pendiente: la estamos verificando.")
            CONFIRMADA -> tr("Verificada — cashback acreditado.")
            RECHAZADA -> tr("Rechazada — el código no es válido o ya fue usado por otra cuenta.")
            EXPIRADA -> tr("No se pudo verificar a tiempo. El gasto queda registrado, sin cashback.")
        }
}

/** Estado del cashback de una factura ya verificada (`dgi_receipts.cashback_status`). */
@Serializable
enum class DgiCashbackStatus(val raw: String) {
    @SerialName("acreditado") ACREDITADO("acreditado"),
    @SerialName("sin_ingreso") SIN_INGRESO("sin_ingreso"),
    @SerialName("vencido") VENCIDO("vencido");

    val explanation: String
        get() = when (this) {
            ACREDITADO -> tr("Cashback acreditado")
            SIN_INGRESO -> tr("Cashback pendiente: registra tus ingresos (o verifícalos si pasan del tope) para recibirlo")
            VENCIDO -> tr("Cashback vencido (sin ingresos registrados)")
        }
}

/** Formato de la columna `fecha_factura` (Postgres `date`): "yyyy-MM-dd" en UTC. */
object DgiReceiptDateFormat {
    fun string(date: Instant): String = InvoiceDateFormat.string(date)

    /** Si el texto no se entiende, "ahora" (igual que iOS). */
    fun date(string: String): Instant = InvoiceDateFormat.date(string) ?: Instant.now()
}

/**
 * Factura electronica panameña escaneada por QR ("factura RECIBIDA",
 * compra del usuario), distinta de `Bill`.
 */
@Serializable
data class DgiReceipt(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("transaction_id") val transactionId: String? = null,
    @SerialName("merchant_id") val merchantId: String? = null,

    val cufe: String,
    @SerialName("i_amb") val iAmb: String,
    @SerialName("digest_value") val digestValue: String? = null,
    val jwt: String? = null,

    @SerialName("tipo_doc") val tipoDoc: String,
    @SerialName("tipo_contribuyente") val tipoContribuyente: String,
    val ruc: String,
    val dv: String,
    val sucursal: String,
    @SerialName("fecha_factura") val fechaFactura: String,
    @SerialName("numero_documento") val numeroDocumento: String,
    @SerialName("punto_facturacion") val puntoFacturacion: String,
    @SerialName("tipo_emision") val tipoEmision: String,
    @SerialName("numero_seguridad") val numeroSeguridad: String,
    @SerialName("digito_verificador") val digitoVerificador: String,

    val status: DgiReceiptStatus,
    @SerialName("confirmed_amount") val confirmedAmount: Money? = null,
    /** Forma de pago que reporto la factura DGI (ej. "Tarjeta Crédito"). */
    @SerialName("payment_method") val paymentMethod: String? = null,
    /** Nombre del comercio segun la DGI (0031). */
    @SerialName("merchant_name") val merchantName: String? = null,
    /** Fecha y hora real de la compra (autorizacion DGI), si se conoce. */
    @SerialName("authorized_at") val authorizedAt: Timestamp? = null,
    /** Estado del cashback (0045): null mientras no se verifica. */
    @SerialName("cashback_status") val cashbackStatus: DgiCashbackStatus? = null,

    @SerialName("scanned_at") val scannedAt: Timestamp,
    @SerialName("dgi_checked_at") val dgiCheckedAt: Timestamp? = null,
    @SerialName("dgi_check_count") val dgiCheckCount: Int,

    @SerialName("created_at") val createdAt: Timestamp,
    @SerialName("updated_at") val updatedAt: Timestamp,
) {
    val fechaFacturaValue: Instant get() = DgiReceiptDateFormat.date(fechaFactura)

    /** En confirmadas, el estado real del cashback (si se conoce); si no, el texto de siempre. */
    val statusExplanationText: String
        get() {
            val cashback = cashbackStatus
            if (status == DgiReceiptStatus.CONFIRMADA && cashback != null) return cashback.explanation
            return status.statusExplanation
        }

    /** El nombre del comercio si ya lo tenemos; si no, el RUC. */
    val displayTitle: String
        get() {
            val name = merchantName?.trim()
            if (!name.isNullOrEmpty()) return name
            return "RUC $ruc"
        }

    val hasMerchantName: Boolean get() = !merchantName?.trim().isNullOrEmpty()
}

/**
 * Insert de una factura escaneada. `status` no se manda: la columna cae en
 * su default 'pendiente' (y la policy de insert exige exactamente eso).
 * En iOS se arma desde `ParsedDgiReceipt` (CufeParser): cufe, iAmb,
 * digestValue, jwt y los campos del CUFE (`fechaISO` -> fecha_factura).
 */
@Serializable
data class NewDgiReceipt(
    @SerialName("user_id") val userId: String,
    @SerialName("transaction_id") val transactionId: String? = null,
    @SerialName("merchant_id") val merchantId: String? = null,

    val cufe: String,
    @SerialName("i_amb") val iAmb: String,
    @SerialName("digest_value") val digestValue: String?,
    val jwt: String?,

    @SerialName("tipo_doc") val tipoDoc: String,
    @SerialName("tipo_contribuyente") val tipoContribuyente: String,
    val ruc: String,
    val dv: String,
    val sucursal: String,
    @SerialName("fecha_factura") val fechaFactura: String,
    @SerialName("numero_documento") val numeroDocumento: String,
    @SerialName("punto_facturacion") val puntoFacturacion: String,
    @SerialName("tipo_emision") val tipoEmision: String,
    @SerialName("numero_seguridad") val numeroSeguridad: String,
    @SerialName("digito_verificador") val digitoVerificador: String,
)
