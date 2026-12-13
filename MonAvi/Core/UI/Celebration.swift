import SwiftUI

/// Lluvia de emojis de fiesta: primero un estallido desde abajo y luego
/// caen sin parar. Se dibuja en un Canvas (liviano).
struct EmojiParty: View {
    private struct Particle {
        let emoji: String
        let x: Double        // 0...1 del ancho
        let delay: Double    // segundos
        let speed: Double    // puntos por segundo al caer
        let size: Double
        let sway: Double
        let spin: Double
        let burstAngle: Double
        let burstSpeed: Double
    }

    @State private var start = Date()
    private static let emojis = ["🎉", "🎊", "💸", "🧾", "🎁", "⭐️", "💚", "🥳", "💰", "🛍️", "✨", "🏆"]
    private let burst: [Particle]
    private let rain: [Particle]

    init() {
        func random(_ i: Int, _ k: Int) -> Double {
            let value = sin(Double(i) * 12.9898 + Double(k) * 78.233) * 43758.5453
            return value - value.rounded(.down)
        }
        func particle(_ i: Int) -> Particle {
            Particle(
                emoji: Self.emojis[Int(random(i, 1) * Double(Self.emojis.count)) % Self.emojis.count],
                x: random(i, 2),
                delay: random(i, 3) * 4,
                speed: 90 + random(i, 4) * 110,
                size: 22 + random(i, 5) * 18,
                sway: 0.6 + random(i, 6) * 1.6,
                spin: (random(i, 7) - 0.5) * 3,
                burstAngle: (-90 + (random(i, 8) - 0.5) * 110) * .pi / 180,
                burstSpeed: 480 + random(i, 9) * 420
            )
        }
        burst = (0..<28).map { particle($0) }
        rain = (100..<138).map { particle($0) }
    }

    var body: some View {
        TimelineView(.animation) { timeline in
            Canvas { context, size in
                let t = timeline.date.timeIntervalSince(start)

                // Estallido: salen desde abajo al centro y caen con gravedad.
                if t < 3.2 {
                    let gravity = 900.0
                    for p in burst {
                        let x = size.width / 2 + cos(p.burstAngle) * p.burstSpeed * t
                        let y = size.height * 0.92 + sin(p.burstAngle) * p.burstSpeed * t + 0.5 * gravity * t * t
                        draw(p, at: CGPoint(x: x, y: y), angle: p.spin * t, in: &context)
                    }
                }

                // Lluvia continua desde arriba.
                let fallHeight = size.height + 80
                for p in rain where t > p.delay * 0.4 {
                    let elapsed = t - p.delay * 0.4
                    let y = (elapsed * p.speed).truncatingRemainder(dividingBy: fallHeight) - 40
                    let x = p.x * size.width + sin(elapsed * p.sway) * 22
                    draw(p, at: CGPoint(x: x, y: y), angle: p.spin * elapsed, in: &context)
                }
            }
        }
        .allowsHitTesting(false)
        .ignoresSafeArea()
        .accessibilityHidden(true)
        .onAppear { start = Date() }
    }

    private func draw(_ p: Particle, at point: CGPoint, angle: Double, in context: inout GraphicsContext) {
        var copy = context
        copy.translateBy(x: point.x, y: point.y)
        copy.rotate(by: .radians(angle))
        copy.draw(copy.resolve(Text(verbatim: p.emoji).font(.system(size: p.size))), at: .zero)
    }
}

/// Celebraciones de toda la app: cualquiera pide una fiesta y RootView la
/// muestra encima de todo (aunque una hoja se este cerrando).
@MainActor
final class CelebrationCenter: ObservableObject {
    static let shared = CelebrationCenter()
    @Published var event: CelebrationEvent?

    func celebrate(_ event: CelebrationEvent) {
        self.event = event
    }
}

/// Que se celebra: titulo, mensaje y emoji grande. Con `action`, el boton
/// principal lleva a esa pantalla y abajo sale «Ahora no».
struct CelebrationEvent: Identifiable, Equatable {
    let id = UUID()
    let emoji: String
    let title: String
    let message: String
    var action: CelebrationAction? = nil
}

/// A donde lleva el boton principal de una fiesta.
enum CelebrationAction: Equatable {
    /// Premios > Beneficios (beneficios en comercios aliados desbloqueados).
    case openRewards

    var title: String {
        switch self {
        case .openRewards: return L("Ver mis beneficios")
        }
    }

    @MainActor
    func perform() {
        switch self {
        case .openRewards: NotificationRouter.shared.destination = .rewards
        }
    }
}

/// Pantalla de fiesta reutilizable (meta de ahorro, mes en presupuesto,
/// mision de bienvenida): lluvia de emojis, sonido y un boton para seguir.
struct CelebrationOverlay: View {
    let event: CelebrationEvent
    let onDismiss: () -> Void
    @State private var appeared = false

    var body: some View {
        ZStack {
            MonAviBrand.headerGradient
                .opacity(0.96)
                .ignoresSafeArea()
            EmojiParty()

            VStack(spacing: 18) {
                Spacer()
                Text(verbatim: event.emoji)
                    .font(.system(size: 88))
                    .scaleEffect(appeared ? 1 : 0.2)
                    .rotationEffect(.degrees(appeared ? 0 : -30))
                    .accessibilityHidden(true)
                Text(event.title)
                    .font(.system(.largeTitle, design: MonAviBrand.fontDesign, weight: .heavy))
                    .multilineTextAlignment(.center)
                Text(event.message)
                    .font(.title3.weight(.semibold))
                    .multilineTextAlignment(.center)
                    .opacity(0.9)
                Spacer()
                Button {
                    event.action?.perform()
                    onDismiss()
                } label: {
                    Text(event.action?.title ?? L("¡Genial!"))
                        .font(.headline)
                        .foregroundStyle(MonAviBrand.primaryDark)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 16)
                        .background(Capsule().fill(Color.white))
                }
                .buttonStyle(.plain)
                if event.action != nil {
                    Button(action: onDismiss) {
                        Text("Ahora no")
                            .font(.subheadline.weight(.semibold))
                            .padding(.vertical, 6)
                            .frame(maxWidth: .infinity)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .opacity(0.85)
                }
            }
            .foregroundStyle(.white)
            .padding(24)
            .opacity(appeared ? 1 : 0)
        }
        .onAppear {
            CelebrationFeedback.playCelebration()
            withAnimation(.spring(response: 0.6, dampingFraction: 0.6).delay(0.1)) {
                appeared = true
            }
        }
    }
}

extension View {
    /// Muestra la fiesta encima de la pantalla cuando `event` no es nil.
    func celebration(_ event: Binding<CelebrationEvent?>) -> some View {
        overlay {
            if let current = event.wrappedValue {
                CelebrationOverlay(event: current) {
                    withAnimation(.easeOut(duration: 0.3)) { event.wrappedValue = nil }
                }
                .transition(.opacity)
                .zIndex(10)
            }
        }
        .animation(.easeInOut(duration: 0.3), value: event.wrappedValue)
    }
}
