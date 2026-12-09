package app.monavi.system.bankalerts

/**
 * El enlace que abre la notificación «Pago detectado» (`"screen": "detected"`
 * de iOS): monavi://detected?id=<uuid>. MainActivity lo pasa a
 * `NotificationRouter.handleOpenURL`, que deja el id en `detectedMovementToReview`.
 */
object DetectedMovementLinks {
    const val HOST = "detected"

    fun reviewUrl(id: String?): String = if (id.isNullOrEmpty()) "monavi://$HOST" else "monavi://$HOST?id=$id"

    fun isReviewUrl(url: String?): Boolean =
        url?.lowercase()?.let { it == "monavi://$HOST" || it.startsWith("monavi://$HOST?") } ?: false
}
