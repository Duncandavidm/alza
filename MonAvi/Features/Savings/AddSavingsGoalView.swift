import SwiftUI

private let commonGoalEmojis = ["🎯", "🚗", "🏠", "✈️", "📱", "💻", "🎓", "💍", "🛋️", "📺", "🏖️", "👶"]

/// Mismo formulario para crear y editar — si `existingGoal` no es nil, se
/// precarga y "Guardar" actualiza en vez de insertar. El numero clave que
/// pidio el cliente ("cuanto debo ahorrar al mes") se recalcula en vivo
/// cada vez que cambia el monto o la fecha, antes de guardar nada.
struct AddSavingsGoalView: View {
    @EnvironmentObject private var appState: AppState
    @ObservedObject var viewModel: SavingsGoalsViewModel
    let accounts: [Account]
    var existingGoal: SavingsGoal?
    @Environment(\.dismiss) private var dismiss

    @State private var emoji = "🎯"
    @State private var name = ""
    @State private var targetAmountText = ""
    @State private var targetDate = Calendar.current.date(byAdding: .month, value: 6, to: Date()) ?? Date()
    @State private var selectedAccountId: UUID?
    @State private var isSaving = false
    @State private var errorMessage: String?
    /// Ingresos, pagos fijos y deudas, para avisar si la cuota no le cabe.
    @State private var snapshot: FinancialSnapshot?

    private var targetAmount: Decimal {
        AppCountry.parseAmount(targetAmountText) ?? 0
    }

    /// Misma cuenta que `SavingsGoal.monthsRemaining`/`monthlyContributionNeeded`
    /// pero calculada aqui en vivo, antes de que exista una meta guardada.
    private var monthsRemaining: Int {
        let calendar = Calendar.current
        let start = calendar.startOfDay(for: Date())
        let end = calendar.startOfDay(for: targetDate)
        guard end > start else { return 1 }
        let components = calendar.dateComponents([.month, .day], from: start, to: end)
        let months = components.month ?? 0
        let extraDay = (components.day ?? 0) > 0 ? 1 : 0
        return max(1, months + extraDay)
    }

    private var monthlyContributionNeeded: Decimal {
        let alreadySaved = existingGoal?.currentAmount ?? 0
        let remaining = max(0, targetAmount - alreadySaved)
        guard remaining > 0 else { return 0 }
        return remaining / Decimal(monthsRemaining)
    }

    /// Si la cuota no le cabe con lo que le queda libre (o primero van sus
    /// deudas), cuánto es realista y cuándo llega (GoalPlanner). Cuenta
    /// sus otras metas: las que vencen antes van primero.
    private var affordabilityWarning: String? {
        guard let snapshot, snapshot.income > 0 else { return nil }
        let alreadySaved = existingGoal?.currentAmount ?? 0
        let remaining = max(0, targetAmount - alreadySaved)
        guard remaining > 0 else { return nil }
        let others = viewModel.goals
            .filter { !$0.isAchieved && $0.id != existingGoal?.id }
            .sorted { $0.targetDateValue < $1.targetDateValue }
            .map { GoalPlanner.Request(target: $0.remainingAmount, preferredMonths: $0.monthsRemaining) }
        let request = GoalPlanner.Request(target: remaining, preferredMonths: monthsRemaining)
        guard let plan = GoalPlanner.plan(others + [request], snapshot: snapshot).last, !plan.onTime else { return nil }
        return GoalPlanner.text(for: plan)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("¿Qué estás ahorrando?") {
                    emojiPicker
                    TextField("Nombre (ej. Carro nuevo)", text: $name)
                }

                Section("Meta") {
                    AmountField(placeholder: L("Monto objetivo"), text: $targetAmountText)
                    DatePicker("Fecha límite", selection: $targetDate, in: Date()..., displayedComponents: .date)
                }

                Section {
                    Picker("Cuenta (opcional)", selection: $selectedAccountId) {
                        Text("Ninguna").tag(UUID?.none)
                        ForEach(accounts) { account in
                            Text(account.name).tag(Optional(account.id))
                        }
                    }
                } footer: {
                    Text("Si eliges una cuenta, cada aporte que registres también se anota como movimiento ahí.")
                }

                if targetAmount > 0 {
                    Section("Cuota sugerida") {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(monthlyContributionNeeded, format: .appCurrency)
                                .font(.title2.bold())
                                .foregroundStyle(MonAviBrand.primary)
                            Text(monthsRemaining == 1 ? L("por mes durante 1 mes para llegar a tiempo.") : L("por mes durante %@ meses para llegar a tiempo.", "\(monthsRemaining)"))
                                .font(.caption)
                                .foregroundStyle(.secondary)
                            if let affordabilityWarning {
                                Text(affordabilityWarning)
                                    .font(.caption)
                                    .foregroundStyle(.orange)
                            }
                        }
                        .padding(.vertical, 2)
                    }
                }

                if let errorMessage {
                    Text(errorMessage).foregroundStyle(MonAviBrand.alert)
                }
            }
            .navigationTitle(existingGoal == nil ? L("Nueva meta de ahorro") : L("Editar meta"))
            .onAppear(perform: loadExistingGoal)
            .task { await loadSnapshot() }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancelar") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Guardar") { Task { await save() } }
                        .disabled(name.isEmpty || targetAmount <= 0 || isSaving)
                }
            }
        }
    }

    private var emojiPicker: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(commonGoalEmojis, id: \.self) { option in
                    Button {
                        emoji = option
                    } label: {
                        Text(option)
                            .font(.title2)
                            .frame(width: 44, height: 44)
                            .background(
                                Circle().fill(
                                    emoji == option ? MonAviBrand.primary.opacity(0.18) : Color(.secondarySystemBackground)
                                )
                            )
                            .overlay(
                                Circle().stroke(MonAviBrand.primary, lineWidth: emoji == option ? 2 : 0)
                            )
                    }
                }
            }
        }
    }

    private func loadExistingGoal() {
        guard let existingGoal, name.isEmpty else { return }
        emoji = existingGoal.emoji
        name = existingGoal.name
        targetAmountText = NSDecimalNumber(decimal: existingGoal.targetAmount).stringValue
        targetDate = existingGoal.targetDateValue
        selectedAccountId = existingGoal.accountId
    }

    private func loadSnapshot() async {
        guard snapshot == nil, let userId = appState.currentUserId else { return }
        snapshot = try? await FinancialHealthLoader.load(userId: userId).snapshot
    }

    private func save() async {
        guard let userId = appState.currentUserId else { return }
        isSaving = true
        defer { isSaving = false }

        do {
            if let existingGoal {
                try await viewModel.update(
                    existingGoal,
                    name: name,
                    emoji: emoji,
                    targetAmount: targetAmount,
                    targetDate: SavingsGoalDateFormat.string(from: targetDate),
                    accountId: selectedAccountId
                )
            } else {
                try await viewModel.add(
                    NewSavingsGoal(
                        userId: userId,
                        name: name,
                        emoji: emoji,
                        targetAmount: targetAmount,
                        targetDate: SavingsGoalDateFormat.string(from: targetDate),
                        accountId: selectedAccountId
                    )
                )
            }
            dismiss()
        } catch {
            errorMessage = error.localizedDescription
        }
    }
}
