import SwiftUI

/// Tocar una barra de presupuesto (en el dashboard o en la lista de
/// Presupuestos) abre esto: cambiar el color, el limite, o eliminarlo.
struct BudgetDetailSheet: View {
    @EnvironmentObject private var appState: AppState
    @ObservedObject var viewModel: BudgetsViewModel
    let progress: BudgetProgress
    @Environment(\.dismiss) private var dismiss

    @State private var selectedColor: Color
    @State private var limitText: String
    @State private var averageMonthly: Decimal?
    @State private var isSaving = false
    @State private var errorMessage: String?
    /// Consejo al cambiar el límite (1.1.2): bajar otro del mismo grupo.
    @State private var isAdjusting = false
    @State private var adjustedMessage: String?

    init(viewModel: BudgetsViewModel, progress: BudgetProgress) {
        self.viewModel = viewModel
        self.progress = progress
        let fallbackIndex = viewModel.progresses.firstIndex { $0.id == progress.id } ?? 0
        _selectedColor = State(initialValue: BudgetColorPalette.color(for: progress.budget, index: fallbackIndex))
        _limitText = State(initialValue: NSDecimalNumber(decimal: progress.budget.limitAmount).stringValue)
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 24) {
                VStack(spacing: 8) {
                    Text(categoryEmoji)
                        .font(.system(size: 44))
                        .frame(width: 84, height: 84)
                        .background(Circle().fill(selectedColor.opacity(0.18)))

                    Text(CategoryDisplay.label(for: progress.budget.category))
                        .font(.system(.title3, design: MonAviBrand.fontDesign, weight: .bold))

                    if let averageMonthly {
                        Text("prom. \(BudgetCandyBar.compactAmount(averageMonthly)) / mes")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    } else {
                        ProgressView().controlSize(.small)
                    }
                }

                VStack(alignment: .leading, spacing: 10) {
                    Text("Color del presupuesto")
                        .font(.subheadline.weight(.semibold))

                    HStack(spacing: 10) {
                        ForEach(Array(BudgetColorPalette.swatches.enumerated()), id: \.offset) { _, swatch in
                            Button {
                                withAnimation(.spring(response: 0.25, dampingFraction: 0.7)) {
                                    selectedColor = swatch
                                }
                            } label: {
                                Circle()
                                    .fill(swatch)
                                    .frame(width: 30, height: 30)
                                    .overlay(
                                        Circle()
                                            .stroke(.primary, lineWidth: selectedColor == swatch ? 2 : 0)
                                            .padding(-3)
                                    )
                            }
                        }
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)

                VStack(alignment: .leading, spacing: 10) {
                    Text("Límite \(progress.budget.period.displayName.lowercased())")
                        .font(.subheadline.weight(.semibold))
                    AmountField(placeholder: L("Límite"), text: $limitText)
                        .font(.title2)
                }
                .frame(maxWidth: .infinity, alignment: .leading)

                if let advice {
                    BudgetAdviceCard(
                        advice: advice,
                        actionTitle: lowerActionTitle(for: advice),
                        isWorking: isAdjusting,
                        action: advice.lowerBudgetId == nil ? nil : { Task { await lowerOther(advice) } }
                    )
                }
                if let adjustedMessage {
                    Label(adjustedMessage, systemImage: "checkmark.circle.fill")
                        .font(.footnote)
                        .foregroundStyle(MonAviBrand.primary)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }

                if let errorMessage {
                    Text(errorMessage)
                        .font(.footnote)
                        .foregroundStyle(MonAviBrand.alert)
                }

                if isPartnerBudget {
                    Label("Lo creó tu pareja: solo quien lo creó puede cambiarlo o eliminarlo.", systemImage: "person.2.fill")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                        .frame(maxWidth: .infinity, alignment: .leading)
                } else if progress.budget.isShared {
                    Label("Compartido con tu pareja: cuenta los gastos de los dos.", systemImage: "person.2.fill")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }

                Spacer()

                if !isPartnerBudget {
                    Button(role: .destructive) {
                        Task { await delete() }
                    } label: {
                        Text("Eliminar presupuesto")
                            .font(.system(.headline, design: MonAviBrand.fontDesign))
                            .frame(maxWidth: .infinity)
                            .frame(height: 50)
                    }
                    .buttonStyle(.bordered)
                    .tint(MonAviBrand.alert)
                    .pressable()
                }
            }

            .padding(24)
            .navigationTitle(CategoryDisplay.label(for: progress.budget.category))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button {
                        dismiss()
                    } label: {
                        Image(systemName: "xmark")
                    }
                    .accessibilityLabel("Cerrar")
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button {
                        Task { await save() }
                    } label: {
                        if isSaving {
                            ProgressView()
                        } else {
                            Image(systemName: "checkmark")
                        }
                    }
                    .accessibilityLabel("Guardar")
                    .disabled(limitText.isEmpty || isSaving || isPartnerBudget)
                }
            }
            // El promedio y el plan a la vez, para que el consejo salga rápido.
            .task { await loadAverage() }
            .task {
                if let userId = appState.currentUserId {
                    await viewModel.loadPlan(userId: userId)
                }
            }
        }
    }

    /// Presupuesto compartido por la pareja: se ve, pero no se cambia.
    private var isPartnerBudget: Bool {
        guard let userId = appState.currentUserId else { return false }
        return progress.budget.userId != userId
    }

    /// Consejo según el límite que está escribiendo (método de Celia Rubio).
    private var advice: BudgetAdvice? {
        guard !isPartnerBudget, let newLimit = AppCountry.parseAmount(limitText) else { return nil }
        let others = viewModel.progresses
            .map(\.budget)
            .filter { $0.id != progress.budget.id && $0.userId == progress.budget.userId }
        return BudgetAdvisor.advice(
            category: progress.budget.category,
            period: progress.budget.period,
            oldLimit: progress.budget.limitAmount,
            newLimit: newLimit,
            others: others,
            plan: viewModel.plan
        )
    }

    private func lowerActionTitle(for advice: BudgetAdvice) -> String? {
        guard let id = advice.lowerBudgetId,
              let other = viewModel.progresses.first(where: { $0.id == id })?.budget
        else { return nil }
        let newLimit = other.limitAmount - advice.lowerBy
        guard newLimit > 0 else { return nil }
        return L("Bajar %@ a %@", CategoryDisplay.label(for: other.category), newLimit.formatted(.appCurrency))
    }

    /// Baja el otro presupuesto del mismo grupo (lo que sugirió el consejo).
    private func lowerOther(_ advice: BudgetAdvice) async {
        guard let id = advice.lowerBudgetId,
              let other = viewModel.progresses.first(where: { $0.id == id })?.budget
        else { return }
        let newLimit = max(other.limitAmount - advice.lowerBy, 0)
        guard newLimit > 0 else {
            adjustedMessage = nil
            errorMessage = L("No se puede bajar %@ a cero: mejor elimina ese presupuesto o pon un monto más bajo aquí.", CategoryDisplay.label(for: other.category))
            return
        }
        isAdjusting = true
        defer { isAdjusting = false }
        do {
            try await viewModel.updateBudget(other, limitAmount: newLimit, color: other.color)
            errorMessage = nil
            adjustedMessage = L("Listo: %@ quedó en %@.", CategoryDisplay.label(for: other.category), newLimit.formatted(.appCurrency))
        } catch {
            errorMessage = L("No se pudo guardar: %@", "\(error.localizedDescription)")
        }
    }

    private var categoryEmoji: String {
        CategoryDisplay.emoji(for: progress.budget.category) ?? "🛍️"
    }

    private func loadAverage() async {
        guard let userId = appState.currentUserId else { return }
        averageMonthly = try? await viewModel.averageMonthlySpent(for: progress.budget, userId: userId)
    }

    private func save() async {
        guard let limit = AppCountry.parseAmount(limitText), limit > 0 else {
            errorMessage = L("Pon un límite válido.")
            return
        }
        isSaving = true
        defer { isSaving = false }
        do {
            try await viewModel.updateBudget(progress.budget, limitAmount: limit, color: selectedColor.hexString)
            dismiss()
        } catch {
            errorMessage = L("No se pudo guardar: %@", "\(error.localizedDescription)")
        }
    }

    private func delete() async {
        isSaving = true
        defer { isSaving = false }
        do {
            try await viewModel.deleteBudget(progress.budget)
            dismiss()
        } catch {
            errorMessage = L("No se pudo eliminar: %@", "\(error.localizedDescription)")
        }
    }
}
