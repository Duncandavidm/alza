package app.monavi.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Port de MonAvi/Core/Models/FeedbackSuggestion.swift

/** Sugerencia que el cliente escribe desde Ajustes (el equipo la revisa en el dashboard). */
@Serializable
data class FeedbackSuggestion(
    val id: String,
    @SerialName("user_id") val userId: String,
    val message: String,
    @SerialName("created_at") val createdAt: Timestamp,
)

@Serializable
data class NewFeedbackSuggestion(
    @SerialName("user_id") val userId: String,
    val message: String,
)
