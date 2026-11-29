import StoreKit
import UIKit

/// Pide la reseña nativa de Apple en un momento feliz (primera factura
/// guardada, primer cashback, una meta cumplida), nunca al azar.
///
/// - Cada momento cuenta una sola vez por persona en este iPhone.
/// - Se pide como máximo una vez por versión de la app (Apple además la
///   muestra como mucho 3 veces al año y decide si aparece).
/// - Espera 2 segundos para no tapar la celebración.
@MainActor
enum ReviewPrompter {
    enum Moment: String {
        case firstInvoice
        case firstCashback
        case savingsGoal
        case budgetMonth
        case welcomeMission
    }

    private static let momentsKey = "monavi.review.moments"
    private static let askedVersionKey = "monavi.review.askedVersion"

    static func happyMoment(_ moment: Moment) {
        let defaults = UserDefaults.standard
        var seen = Set(defaults.stringArray(forKey: momentsKey) ?? [])
        guard seen.insert(moment.rawValue).inserted else { return }
        defaults.set(Array(seen), forKey: momentsKey)

        let version = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? ""
        guard defaults.string(forKey: askedVersionKey) != version else { return }

        Task { @MainActor in
            try? await Task.sleep(nanoseconds: 2_000_000_000)
            guard let scene = UIApplication.shared.connectedScenes
                .compactMap({ $0 as? UIWindowScene })
                .first(where: { $0.activationState == .foregroundActive })
            else { return }
            defaults.set(version, forKey: askedVersionKey)
            AppStore.requestReview(in: scene)
        }
    }
}
