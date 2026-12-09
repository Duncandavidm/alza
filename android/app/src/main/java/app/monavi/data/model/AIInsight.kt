package app.monavi.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Port de MonAvi/Core/Models/AIInsight.swift

@Serializable
enum class InsightKind(val raw: String) {
    @SerialName("general") GENERAL("general"),
    @SerialName("spending") SPENDING("spending"),
    @SerialName("saving") SAVING("saving"),
    @SerialName("alert") ALERT("alert"),
}

@Serializable
data class AIInsight(
    val id: String,
    @SerialName("user_id") val userId: String,
    val kind: InsightKind,
    val title: String,
    val body: String,
    val dismissed: Boolean,
    @SerialName("created_at") val createdAt: Timestamp,
)
