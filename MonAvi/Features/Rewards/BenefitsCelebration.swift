import Foundation
import Supabase

extension Notification.Name {
    /// Se cerró la cámara de facturas después de guardar al menos una.
    static let invoiceScanSessionEnded = Notification.Name("monavi.invoiceScanSessionEnded")
}

/// Fiesta «¡Desbloqueaste tus beneficios!» (0117): sale una sola vez, en
/// cualquier teléfono, cuando se cumplen las dos cosas (plan pagado y al
/// menos una factura escaneada). La pide RootView al abrir la app, al
/// pasar de la prueba gratis al plan pagado y al cerrar la cámara después
/// de guardar una factura. El servidor dice si toca (`celebrate`) y la app
/// le avisa que ya se mostró (`mark_benefits_celebrated`).
@MainActor
enum BenefitsCelebration {
    private static var isChecking = false

    /// Ya se celebró (o se vio que no hace falta) en este teléfono: no se
    /// vuelve a preguntar al servidor.
    private static func doneKey(_ userId: UUID) -> String {
        "monavi.benefitsCelebrated.\(userId.uuidString)"
    }

    static func check(userId: UUID?) async {
        guard let userId, !isChecking, !UserDefaults.standard.bool(forKey: doneKey(userId)) else { return }
        isChecking = true
        defer { isChecking = false }

        guard let response = try? await RewardsRepository.shared.fetchBenefits() else { return }
        // Servidor viejo (sin `active`): nada que celebrar todavía.
        guard response.active == true else { return }
        guard response.celebrate else {
            // Ya se celebró en otro teléfono.
            UserDefaults.standard.set(true, forKey: doneKey(userId))
            return
        }

        CelebrationCenter.shared.celebrate(CelebrationEvent(
            emoji: "🛍️",
            title: BenefitsMath.celebrationTitle(unlockVia: response.unlockVia),
            message: BenefitsMath.celebrationMessage(response.benefits),
            action: .openRewards
        ))
        UserDefaults.standard.set(true, forKey: doneKey(userId))
        _ = try? await SupabaseManager.shared.client.rpc("mark_benefits_celebrated").execute()
    }
}
