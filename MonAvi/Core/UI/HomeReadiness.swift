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

/// La misma animación de carga encima del dashboard mientras Hoy termina
/// de cargar (ver HomeReadiness).
struct HomeLoadingCover: View {
    @ObservedObject private var readiness = HomeReadiness.shared

    var body: some View {
        if !readiness.isReady {
            BrandLoadingView()
                .transition(.opacity)
                .task {
                    try? await Task.sleep(nanoseconds: UInt64(HomeReadiness.maxWait * 1_000_000_000))
                    readiness.markReady()
                }
        }
    }
}
