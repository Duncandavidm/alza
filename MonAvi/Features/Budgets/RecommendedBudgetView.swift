import SwiftUI

/// «Arma tu presupuesto recomendado» (1.1.2): propone cuánto gastar en cada
/// categoría según los ingresos (método de Celia Rubio, ver BudgetRecommender).
/// La persona puede cambiar el ingreso, cada monto y qué categorías usar.
/// Nada se guarda hasta tocar «Usar este presupuesto».
struct RecommendedBudgetView: View {
    @EnvironmentObject private var appState: AppState
    @ObservedObject var viewModel: BudgetsViewModel
    @Environment(\.dismiss) private var dismiss

    @State private var isLoading = true
    @State private var incomeText = ""
    @State private var fixedByCategory: [String: Decimal] = [:]
    @State private var debtMinimums: Decimal = 0
    @State private var lines: [BudgetRecommender.Line] = []
    @State private var note: String?
    @State private var amountTexts: [String: String] = [:]
    @State private var included: Set<String> = []
    @State private var isSaving = false
    @State private var errorMessage: String?
    @State private var isConfirmingReplace = false

    private var income: Decimal { AppCountry.parseAmount(incomeText) ?? 0 }

    private var wholeUnit: Decimal { AppCountry.current == .colombia ? 10_000 : 5 }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    AmountField(placeholder: L("Ingreso del mes"), text: $incomeText)
                } header: {
                    Text("¿Cuánto te entra al mes?")
                } footer: {
                    Text("Lo calculamos con tus ingresos fijos y lo que anotaste. Cámbialo si no es correcto.")
                }

                if isLoading {
                    Section {
                        HStack {
                            ProgressView()
                            Text("Armando tu presupuesto…")
                                .foregroundStyle(.secondary)
                        }
                    }
                } else if income > 0 {
                    summarySection
                    ForEach(BudgetRecommender.Group.allCases) { group in
                        let groupLines = lines.filter { $0.group == group }
                        if !groupLines.isEmpty {
                            Section {
                                ForEach(groupLines) { line in
                                    row(line)
                                }
                            } header: {
                                Text(group.title)
                            } footer: {
                                Text(group.detail)
                            }
                        }
                    }
                    Section {
                        Button {
                            applyTapped()
                        } label: {
                            HStack {
                                if isSaving { ProgressView() }
                                Text("Usar este presupuesto").bold()
                            }
                            .frame(maxWidth: .infinity)
                        }
                        .disabled(isSaving || selectedLines.isEmpty)
                    } footer: {
                        Text("Se crean como presupuestos mensuales. Puedes cambiarlos cuando quieras en Presupuestos.")
                    }
                } else {
                    Section {
                        Text("Escribe cuánto te entra al mes y te proponemos cuánto gastar en cada categoría.")
                            .foregroundStyle(.secondary)
                    }
                }

                if let errorMessage {
                    Section {
                        Text(errorMessage).foregroundStyle(MonAviBrand.alert)
                    }
                }
            }
            .navigationTitle("Presupuesto recomendado")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancelar") { dismiss() }
                }
            }
            .task { await load() }
            .onChange(of: incomeText) { _, _ in recompute() }
            .confirmationDialog(
                "Ya tienes algunos de estos presupuestos",
                isPresented: $isConfirmingReplace,
                titleVisibility: .visible
            ) {
                Button("Cambiarlos por los recomendados") { Task { await apply(replaceExisting: true) } }
                Button("Solo agregar los nuevos") { Task { await apply(replaceExisting: false) } }
                Button("Cancelar", role: .cancel) {}
            } message: {
                Text(replaceMessage)
            }
        }
    }

    // MARK: - Partes

    private var summarySection: some View {
        Section {
            ForEach(BudgetRecommender.Group.allCases) { group in
                HStack {
                    Text(group.title)
                    Spacer()
                    Text(BudgetRecommender.percentText(share(group)))
                        .foregroundStyle(.secondary)
                        .monospacedDigit()
                    Text(total(group), format: .appCurrency)
                        .fontWeight(.semibold)
                        .monospacedDigit()
                        .frame(minWidth: 90, alignment: .trailing)
                }
            }
            if let note {
                Text(note)
                    .font(.footnote)
                    .foregroundStyle(.orange)
            }
        } header: {
            Text("Tu plan recomendado")
        } footer: {
            Text("Según el método de Celia Rubio («Hazlo bien con tu dinero»): máximo 60 % para lo básico, 10 % para lujos, 10 % para formación, 10 % para ahorro y 10 % para invertir. Si hoy no te alcanza, empieza con un 5 % de ahorro y súbelo poco a poco.")
        }
    }

    private func row(_ line: BudgetRecommender.Line) -> some View {
        HStack(spacing: 10) {
            if line.isBudget {
                Button {
                    if included.contains(line.id) {
                        included.remove(line.id)
                    } else {
                        included.insert(line.id)
                    }
                } label: {
                    Image(systemName: included.contains(line.id) ? "checkmark.circle.fill" : "circle")
                        .font(.title3)
                        .foregroundStyle(included.contains(line.id) ? MonAviBrand.primary : Color.secondary)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(included.contains(line.id) ? L("Quitar del presupuesto") : L("Agregar al presupuesto"))
            }
            Text(line.emoji)
            VStack(alignment: .leading, spacing: 1) {
                Text(line.label)
                if line.id == "_debts" {
                    Text("Lo que pagas cada mes a tus tarjetas y préstamos")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                } else if line.isFixed {
                    Text("Según tus pagos fijos")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                } else if line.id == "_savings" || line.id == "_invest" {
                    Text("Es una meta, no un límite")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }
            Spacer()
            if line.isBudget {
                TextField("0", text: amountBinding(for: line))
                    .keyboardType(.decimalPad)
                    .multilineTextAlignment(.trailing)
                    .monospacedDigit()
                    .frame(width: 96)
                    .disabled(!included.contains(line.id))
                    .opacity(included.contains(line.id) ? 1 : 0.4)
            } else {
                Text(line.amount, format: .appCurrency)
                    .foregroundStyle(.secondary)
                    .monospacedDigit()
            }
        }
    }

    private func amountBinding(for line: BudgetRecommender.Line) -> Binding<String> {
        Binding(
            get: { amountTexts[line.id] ?? "" },
            set: { amountTexts[line.id] = $0 }
        )
    }

    // MARK: - Cuentas

    /// Monto de una línea con lo que la persona haya cambiado.
    private func amount(of line: BudgetRecommender.Line) -> Decimal {
        guard line.isBudget else { return line.amount }
        return AppCountry.parseAmount(amountTexts[line.id] ?? "") ?? 0
    }

    private func total(_ group: BudgetRecommender.Group) -> Decimal {
        lines
            .filter { $0.group == group && (!$0.isBudget || included.contains($0.id)) }
            .reduce(Decimal(0)) { $0 + amount(of: $1) }
    }

    private func share(_ group: BudgetRecommender.Group) -> Decimal {
        income > 0 ? total(group) / income : 0
    }

    private var selectedLines: [BudgetRecommender.Line] {
        lines.filter { $0.isBudget && included.contains($0.id) && amount(of: $0) > 0 }
    }

    /// Presupuestos mensuales propios que ya existen, por categoría.
    private var existingMonthly: [String: Budget] {
        let userId = appState.currentUserId
        var result: [String: Budget] = [:]
        for progress in viewModel.progresses where progress.budget.period == .monthly && progress.budget.userId == userId {
            result[progress.budget.category] = progress.budget
        }
        return result
    }

    private var conflicts: [BudgetRecommender.Line] {
        selectedLines.filter { line in
            guard let existing = existingMonthly[line.id] else { return false }
            return existing.limitAmount != amount(of: line)
        }
    }

    private var replaceMessage: String {
        let names = conflicts.prefix(3).map { line -> String in
            let current = existingMonthly[line.id]?.limitAmount ?? 0
            return L("%@: %@ → %@", line.label, current.formatted(.appCurrency), amount(of: line).formatted(.appCurrency))
        }
        return names.joined(separator: "\n")
    }

    private func recompute() {
        let recommendation = BudgetRecommender.recommend(
            income: income,
            fixedByCategory: fixedByCategory,
            debtMinimums: debtMinimums,
            wholeUnit: wholeUnit
        )
        lines = recommendation.lines
        note = recommendation.note
        var texts: [String: String] = [:]
        for line in recommendation.lines {
            texts[line.id] = Self.text(for: line.amount)
        }
        amountTexts = texts
        included = Set(recommendation.lines.filter(\.isBudget).map(\.id))
    }

    private static func text(for amount: Decimal) -> String {
        NSDecimalNumber(decimal: amount.roundedTo(2)).stringValue
    }

    // MARK: - Datos

    private func load() async {
        defer { isLoading = false }
        guard let userId = appState.currentUserId else { return }
        let supabase = SupabaseManager.shared.client
        let since = Calendar.current.date(byAdding: .day, value: -92, to: Date()) ?? Date()
        async let recurringTask: [RecurringTransaction] = supabase
            .from("recurring_transactions").select().eq("user_id", value: userId).execute().value
        async let debtsTask: [Debt] = supabase
            .from("debts").select().eq("user_id", value: userId).execute().value
        async let accountsTask: [Account] = supabase
            .from("accounts").select().eq("user_id", value: userId).execute().value
        async let transactionsTask = TransactionsRepository.shared.fetchSince(userId: userId, date: since, limit: 3000)

        let recurring = ((try? await recurringTask) ?? []).filter(\.active)
        let debts = (try? await debtsTask) ?? []
        let accounts = (try? await accountsTask) ?? []
        let transactions = (try? await transactionsTask) ?? []

        // Ingreso: el fijo que anotó; si no tiene, el promedio real.
        let fixedIncome = recurring
            .filter { $0.movementType.isInflow }
            .reduce(Decimal(0)) { $0 + FinancialHealthInputs.monthly($1) }
        let realIncome = FinancialHealthInputs.realAverages(
            transactions: transactions,
            historyStart: accounts.map(\.createdAt).min()
        )?.income ?? 0
        let monthlyIncome = fixedIncome > 0 ? fixedIncome : realIncome

        var fixed: [String: Decimal] = [:]
        for item in recurring where !item.movementType.isInflow {
            let key = item.category ?? TransactionCategory.other.rawValue
            fixed[key, default: 0] += FinancialHealthInputs.monthly(item)
        }
        fixedByCategory = fixed
        debtMinimums = debts
            .filter { $0.status != .paidOff && $0.balance > 0 }
            .reduce(Decimal(0)) { $0 + $1.estimatedMinimum }

        if incomeText.isEmpty, monthlyIncome > 0 {
            incomeText = Self.text(for: monthlyIncome.roundedTo(0))
        }
        recompute()
    }

    private func applyTapped() {
        if conflicts.isEmpty {
            Task { await apply(replaceExisting: true) }
        } else {
            isConfirmingReplace = true
        }
    }

    private func apply(replaceExisting: Bool) async {
        guard let userId = appState.currentUserId else { return }
        isSaving = true
        errorMessage = nil
        defer { isSaving = false }
        let weeklyCategories = Set(viewModel.progresses.filter { $0.budget.period == .weekly }.map(\.budget.category))
        let existing = existingMonthly
        do {
            for line in selectedLines {
                let value = amount(of: line)
                if let budget = existing[line.id] {
                    if replaceExisting, budget.limitAmount != value {
                        try await viewModel.updateBudget(budget, limitAmount: value, color: budget.color)
                    }
                } else if !weeklyCategories.contains(line.id) {
                    try await viewModel.addBudget(
                        NewBudget(userId: userId, category: line.id, period: .monthly, limitAmount: value)
                    )
                }
            }
            dismiss()
        } catch {
            errorMessage = L("No se pudo guardar todo el presupuesto: %@", error.localizedDescription)
        }
    }
}
