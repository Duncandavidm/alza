package app.monavi.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

// Port de MonAvi/Core/Models/AppDiagnosticReport.swift

/**
 * Lo que se sube a `app_diagnostics`. En iOS el payload es el JSON nativo de
 * MetricKit; en Android sera el JSON del reporte que se arme (sin
 * reinterpretarlo).
 */
@Serializable
data class NewAppDiagnosticReport(
    @SerialName("user_id") val userId: String,
    val kind: String,
    @SerialName("app_version") val appVersion: String?,
    @SerialName("os_version") val osVersion: String?,
    val payload: JsonElement,
)
