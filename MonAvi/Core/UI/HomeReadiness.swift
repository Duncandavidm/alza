import SwiftUI

/// Al abrir la app, la animación de carga se queda hasta que Hoy tiene lo
/// principal (movimientos, cuentas, presupuestos, avisos), y entonces Hoy
/// aparece completo de una vez en lugar de ir armándose por partes.
/// Si algo tarda, a los `maxWait` segundos se muestra igual.
@MainActor
final class HomeReadiness: ObservableObject {
    static let shared = HomeReadiness()
    static let maxWait: Double = 1.5

    @Published private(set) var isReady = false

    func markReady() {
        guard !isReady else { return }
        withAnimation(.easeOut(duration: 0.3)) { isReady = true }
    }

    /// Salió del dashboard (cerró sesión): la próxima vez espera de nuevo.
    func reset() {
        isReady = false
    }
}
