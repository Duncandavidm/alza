import SwiftUI
import Supabase

/// Progreso de la misión de bienvenida (welcome_mission_status, 0104).
struct WelcomeMissionStatus: Decodable, Equatable {
    let enabled: Bool
    let expenses: Int
    let invoice: Bool
    let budget: Bool
    let claimed: Bool
    let reward: String?
    let cashbackCents: Int

    enum CodingKeys: String, CodingKey {
        case enabled, expenses, invoice, budget, claimed, reward
        case cashbackCents = "cashback_cents"
    }

    var doneCount: Int { (expenses >= 3 ? 1 : 0) + (invoice ? 1 : 0) + (budget ? 1 : 0) }
    var isComplete: Bool { doneCount == 3 }
    var isVisible: Bool { enabled && !claimed }
}

@MainActor
final class WelcomeMissionViewModel: ObservableObject {
    @Published private(set) var status: WelcomeMissionStatus?
    @Published private(set) var isClaiming = false
    @Published var errorMessage: String?

    private let supabase = SupabaseManager.shared.client

    func refresh() async {
        status = try? await supabase.rpc("welcome_mission_status").execute().value
    }

    private struct ClaimResult: Decodable {
        let ok: Bool
        let error: String?
        let kind: String?
        let reward: String?
        let merchant: String?
        let cashbackCents: Int?

        enum CodingKeys: String, CodingKey {
            case ok, error, kind, reward, merchant
            case cashbackCents = "cashback_cents"
        }
    }

    /// El servidor revisa las 3 tareas y entrega el premio una sola vez.
    func claim() async {
        isClaiming = true
        defer { isClaiming = false }
        do {
            let result: ClaimResult = try await supabase.rpc("claim_welcome_mission").execute().value
            guard result.ok else {
                errorMessage = result.error ?? L("No se pudo entregar tu premio. Intenta de nuevo.")
                await refresh()
                return
            }
            let message: String
            if result.kind == "cupon", let reward = result.reward, let merchant = result.merchant {
                message = L("Te ganaste %@ en %@. Lo tienes en «Mis canjes».", reward, merchant)
            } else {
                message = L("Te ganaste %@ de cashback. ¡Sigue así!", Cashback.format(cents: result.cashbackCents ?? 0))
            }
            CelebrationCenter.shared.celebrate(CelebrationEvent(emoji: "🎁", title: L("¡Misión cumplida!"), message: message))
            ReviewPrompter.happyMoment(.welcomeMission)
            await refresh()
        } catch {
            errorMessage = L("No se pudo entregar tu premio. Intenta de nuevo.")
        }
    }
}

/// Tarjeta en Hoy: 3 tareas para empezar con un objetivo claro y un premio.
struct WelcomeMissionCard: View {
    @ObservedObject var viewModel: WelcomeMissionViewModel
    let status: WelcomeMissionStatus
    var onAddExpense: () -> Void
    var onScanInvoice: () -> Void
    var onAddBudget: () -> Void
    /// La X: oculta la tarjeta (se vuelve a mostrar en Ajustes > Pantalla Hoy).
    var onHide: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .firstTextBaseline) {
                Text(verbatim: "🎯")
                Text("Misión de bienvenida")
                    .font(.system(.headline, design: MonAviBrand.fontDesign, weight: .bold))
                Spacer()
                Text(L("%@ de 3", "\(status.doneCount)"))
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(MonAviBrand.primaryDark)
                    .monospacedDigit()
                Button(action: onHide) {
                    Image(systemName: "xmark")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundStyle(.secondary)
                        .frame(width: 26, height: 26)
                        .background(Circle().fill(Color(.systemBackground).opacity(0.7)))
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Ocultar misión de bienvenida")
            }

            GeometryReader { geometry in
                ZStack(alignment: .leading) {
                    Capsule().fill(MonAviBrand.primary.opacity(0.15))
                    Capsule()
                        .fill(MonAviBrand.primary)
                        .frame(width: geometry.size.width * Double(status.doneCount) / 3)
                }
            }
            .frame(height: 6)
            .animation(.snappy, value: status.doneCount)

            VStack(spacing: 8) {
                taskRow(done: status.expenses >= 3,
                        title: L("Anota 3 gastos (%@/3)", "\(min(status.expenses, 3))"),
                        icon: "square.and.pencil", action: onAddExpense)
                taskRow(done: status.invoice, title: L("Escanea tu primera factura"),
                        icon: "qrcode.viewfinder", action: onScanInvoice)
                taskRow(done: status.budget, title: L("Crea un presupuesto"),
                        icon: "wallet.pass", action: onAddBudget)
            }

            if status.isComplete {
                Button {
                    Task { await viewModel.claim() }
                } label: {
                    HStack(spacing: 8) {
                        if viewModel.isClaiming {
                            ProgressView().tint(.white)
                        } else {
                            Text(verbatim: "🎁")
                            Text("Reclamar mi premio")
                        }
                    }
                    .font(.headline)
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 13)
                    .background(Capsule().fill(MonAviBrand.primary))
                }
                .buttonStyle(.plain)
                .disabled(viewModel.isClaiming)
            } else {
                Label(rewardText, systemImage: "gift.fill")
                    .font(.footnote.weight(.semibold))
                    .foregroundStyle(.secondary)
            }
        }
        .padding(16)
        .background(
            RoundedRectangle(cornerRadius: 18, style: .continuous)
                .fill(MonAviBrand.primary.opacity(0.08))
        )
        .overlay(
            RoundedRectangle(cornerRadius: 18, style: .continuous)
                .stroke(MonAviBrand.primary.opacity(0.25), lineWidth: 1)
        )
        .alert("Algo salió mal", isPresented: Binding(get: { viewModel.errorMessage != nil }, set: { if !$0 { viewModel.errorMessage = nil } })) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(viewModel.errorMessage ?? "")
        }
    }

    private var rewardText: String {
        if let reward = status.reward {
            return L("Premio: %@", reward)
        }
        return L("Premio: %@ de cashback", Cashback.format(cents: status.cashbackCents))
    }

    private func taskRow(done: Bool, title: String, icon: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 10) {
                Image(systemName: done ? "checkmark.circle.fill" : icon)
                    .font(.body.weight(.semibold))
                    .foregroundStyle(done ? MonAviBrand.primary : Color.secondary)
                    .frame(width: 24)
                Text(title)
                    .font(.subheadline.weight(.medium))
                    .strikethrough(done, color: .secondary)
                    .foregroundStyle(done ? Color.secondary : Color.primary)
                Spacer()
                if !done {
                    Image(systemName: "chevron.right")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(.tertiary)
                }
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .disabled(done)
    }
}
