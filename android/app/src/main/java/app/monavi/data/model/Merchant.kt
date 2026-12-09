package app.monavi.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Port de MonAvi/Core/Models/Merchant.swift

/**
 * RUC -> nombre + categoria, catalogo compartido para auto-rellenar la
 * categoria al escanear una factura DGI. La app solo LEE esta tabla.
 */
@Serializable
data class Merchant(
    val id: String,
    val ruc: String,
    val name: String,
    val category: String? = null,
    @SerialName("created_at") val createdAt: Timestamp,
    @SerialName("updated_at") val updatedAt: Timestamp,
)
