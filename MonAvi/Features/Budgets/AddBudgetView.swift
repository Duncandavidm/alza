import SwiftUI

struct AddBudgetView: View {
    @EnvironmentObject private var appState: AppState
    @ObservedObject var viewModel: BudgetsViewModel
    @Environment(\.dismiss) private var dismiss

    @ObservedObject private var userCategories = UserCategoriesStore.shared
    /// Lo que se guarda en budgets.category: el nombre de una categoria fija
    /// o de una propia (las de Ajustes > Categorías).
    @State private var category: String = TransactionCategory.food.rawValue
    @State private var period: BudgetPeriod = .monthly
    @State private var limitText = ""
    @State private var isSaving = false
    @State private var errorMessage: String?

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Picker("Categoría", selection: $category) {
                        ForEach(TransactionCategory.allCases) { category in
                            Text("\(category.emoji) \(category.displayName)").tag(category.rawValue)
                        }
                        ForEach(userCategories.applicable(isInflow: false)) { custom in
                            Text("\(custom.emoji) \(custom.name)").tag(custom.name)
                        }
                    }
                } footer: {
                    Text("¿No está la que necesitas? Crea categorías propias en Ajustes > Categorías.")
                }

                Picker("Periodo", selection: $period) {
                    ForEach(BudgetPeriod.allCases) { period in
                        Text(period.displayName).tag(period)
                    }
                }
                .pickerStyle(.segmented)

                TextField("Límite", text: $limitText)
                    .keyboardType(.decimalPad)

                // Recomendación según el método de Celia Rubio (1.1.2).
                if let group = BudgetRecommender.group(forCategory: category) {
                    Section {
                        Text(L("Entra en «%@»: lo recomendado para ese grupo es el %@ de tus ingresos.", group.title, BudgetRecommender.capPercent(for: group)))
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                        if let recommended {
                            HStack {
                                Text(L("Te recomendamos %@", recommended.formatted(.appCurrency)))
                                    .font(.subheadline.weight(.semibold))
                                Spacer()
                                Button(L("Usar")) {
                                    limitText = NSDecimalNumber(decimal: recommended.roundedTo(2)).stringValue
                                }
                                .buttonStyle(.bordered)
                                .tint(MonAviBrand.primary)
                            }
                        } else if viewModel.plan.income > 0 {
                            Text(L("«%@» ya tiene todo su presupuesto repartido. Si agregas esta categoría, baja otra del mismo grupo.", group.title))
                                .font(.footnote)
                                .foregroundStyle(.orange)
                        }
                        if let advice {
                            BudgetAdviceCard(advice: advice)
                                .listRowInsets(EdgeInsets(top: 8, leading: 12, bottom: 8, trailing: 12))
                        }
                    } footer: {
                        Text("Es una sugerencia: pon el monto que quieras.")
                    }
                }

                if let errorMessage {
                    Text(errorMessage).foregroundStyle(.red)
                }
            }
            .navigationTitle("Nuevo presupuesto")
            .task {
                await UserCategoriesStore.shared.refresh()
                if let userId = appState.currentUserId {
                    await viewModel.loadPlan(userId: userId)
                }
            }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancelar") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Guardar") { Task { await save() } }
                        .disabled(limitText.isEmpty || isSaving)
                }
            }
        }
    }

    /// Monto recomendado para la categoría elegida, en el periodo elegido.
    private var recommended: Decimal? {
        let existing = viewModel.progresses.map(\.budget).filter { $0.userId == appState.currentUserId }
        guard let monthly = BudgetAdvisor.recommendedMonthly(for: category, plan: viewModel.plan, existing: existing) else {
            return nil
        }
        // Semanal: hacia abajo, para que «Usar» no pase del límite del grupo.
        return period == .weekly ? BudgetAdvisor.round(monthly * 12 / 52, .down) : monthly
    }

    private var advice: BudgetAdvice? {
        guard let limit = AppCountry.parseAmount(limitText) else { return nil }
        let others = viewModel.progresses.map(\.budget).filter { $0.userId == appState.currentUserId }
        return BudgetAdvisor.advice(
            category: category,
            period: period,
            oldLimit: 0,
            newLimit: limit,
            others: others,
            plan: viewModel.plan
        )
    }

    private func save() async {
        guard
            let userId = appState.currentUserId,
            let limit = AppCountry.parseAmount(limitText)
        else { return }

        isSaving = true
        defer { isSaving = false }

        do {
            try await viewModel.addBudget(
                NewBudget(userId: userId, category: category, period: period, limitAmount: limit)
            )
            dismiss()
        } catch {
            errorMessage = L("Ya existe un presupuesto %@ para esta categoría, o algo salió mal.", "\(period.displayName.lowercased())")
        }
    }
}
