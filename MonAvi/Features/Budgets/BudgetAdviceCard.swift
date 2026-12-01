import SwiftUI

/// Consejo al crear o cambiar un presupuesto (1.1.2, ver BudgetAdvisor).
/// Solo sugiere: guardar sigue siendo decisión de la persona.
struct BudgetAdviceCard: View {
    let advice: BudgetAdvice
    var actionTitle: String? = nil
    var isWorking = false
    var action: (() -> Void)? = nil

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .top, spacing: 8) {
                Image(systemName: icon)
                    .foregroundStyle(tint)
                Text(advice.message)
                    .font(.footnote)
                    .fixedSize(horizontal: false, vertical: true)
            }
            if let actionTitle, let action {
                Button(action: action) {
                    HStack(spacing: 6) {
                        if isWorking { ProgressView().controlSize(.small) }
                        Text(actionTitle)
                            .font(.footnote.weight(.semibold))
                    }
                }
                .buttonStyle(.bordered)
                .tint(tint)
                .disabled(isWorking)
            }
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: 12).fill(tint.opacity(0.1)))
    }

    private var icon: String {
        switch advice.tone {
        case .good: return "checkmark.seal.fill"
        case .caution: return "exclamationmark.triangle.fill"
        case .save: return "banknote.fill"
        }
    }

    private var tint: Color {
        switch advice.tone {
        case .good, .save: return MonAviBrand.primary
        case .caution: return .orange
        }
    }
}
