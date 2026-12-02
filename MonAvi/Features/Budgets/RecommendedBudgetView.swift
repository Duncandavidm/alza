import SwiftUI

/// «Arma tu presupuesto recomendado» (1.1.2): propone cuánto gastar en cada
/// categoría según los ingresos (reparto 60/10/10/10/10, ver BudgetRecommender).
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
    @State private var debtsWithoutMinimum = 0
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
                    if let balancePlan {
                        balancePlanSection(balancePlan)
                    }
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
            if (lines.first { $0.id == "_savings" }?.amount ?? 0) + editedSavingsGap < 0 {
                Text("Con estos montos gastas más de lo que te entra. Baja alguno para que te quede algo para ahorrar.")
                    .font(.footnote)
                    .foregroundStyle(.orange)
            }
        } header: {
            Text("Tu plan recomendado")
        } footer: {
            Text("Reparto recomendado: máximo 60 % para lo básico, 10 % para lujos, 10 % para formación, 10 % para ahorro y 10 % para invertir. Si hoy no te alcanza, empieza con un 5 % de ahorro y súbelo poco a poco.")
        }
    }

    /// Si no alcanza (o lo básico pasa del 60 %): el camino para equilibrarse.
    private var balancePlan: BudgetBalancePlan? {
        BudgetBalancePlan.make(
            recommendation: BudgetRecommender.Recommendation(income: income, lines: lines, note: note),
            fixedByCategory: fixedByCategory,
            debtMinimums: debtMinimums,
            debtsWithoutMinimum: debtsWithoutMinimum
        )
    }

    private func balancePlanSection(_ plan: BudgetBalancePlan) -> some View {
        Section {
            ForEach(plan.steps) { step in
                if let action = step.action {
                    NavigationLink {
                        switch action {
                        case .debts: DebtsView()
                        case .fixedPayments: RecurringTransactionsView()
                        }
                    } label: {
                        balanceStepRow(step)
                    }
                } else {
                    balanceStepRow(step)
                }
            }
        } header: {
            Text("Tu plan para equilibrarte")
        } footer: {
            Text(plan.gap > 0
                 ? L("Hoy te faltan %@ al mes para cubrir lo básico. Sigue los pasos en orden y no pases al siguiente sin terminar el anterior. Vuelve aquí cuando cambies algo.", plan.gap.roundedTo(0).formatted(.appCurrency))
                 : L("Lo básico se lleva más del 60% de tus ingresos. Sigue los pasos en orden para llegar a un reparto sano."))
        }
    }

    private func balanceStepRow(_ step: BudgetBalancePlan.Step) -> some View {
        HStack(alignment: .top, spacing: 10) {
            Text("\(step.id)")
                .font(.caption.weight(.bold))
                .foregroundStyle(.white)
                .frame(width: 22, height: 22)
                .background(Circle().fill(MonAviBrand.primary))
            Text(step.emoji)
            Text(step.text)
                .font(.subheadline)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.vertical, 2)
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
                } else if line.amount == 0 {
                    Text("Este mes no alcanza; márcala si puedes ponerle algo")
                        .font(.caption2)
                        .foregroundStyle(.orange)
                }
                if line.isBudget && weeklyCategories.contains(line.id) {
                    Text("Ya tienes uno semanal; no se cambia")
                        .font(.caption2)
                        .foregroundStyle(.orange)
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
                Text(amount(of: line), format: .appCurrency)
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
        if line.id == "_savings" { return max(line.amount + editedSavingsGap, 0) }
        guard line.isBudget else { return line.amount }
        return AppCountry.parseAmount(amountTexts[line.id] ?? "") ?? 0
    }

    /// Lo que la persona bajó (positivo) o subió (negativo) frente al
    /// recomendado: lo que baja se suma al ahorro; si sube de más, avisa.
    private var editedSavingsGap: Decimal {
        let recommended = lines.filter(\.isBudget).reduce(Decimal(0)) { $0 + $1.amount }
        let current = lines
            .filter { $0.isBudget && included.contains($0.id) }
            .reduce(Decimal(0)) { $0 + amount(of: $1) }
        return recommended - current
    }

    /// Categorías con un presupuesto semanal propio (esas no se tocan).
    private var weeklyCategories: Set<String> {
        let userId = appState.currentUserId
        return Set(viewModel.progresses
            .filter { $0.budget.period == .weekly && $0.budget.userId == userId }
            .map(\.budget.category))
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
        // Las de $0 (no alcanza este mes) se ven, pero sin marcar.
        included = Set(recommendation.lines.filter { $0.isBudget && $0.amount > 0 }.map(\.id))
    }

    private static func text(for amount: Decimal) -> String {
        NSDecimalNumber(decimal: amount.roundedTo(2)).stringValue
    }

    // MARK: - Datos

    private func load() async {
        defer { isLoading = false }
        guard let userId = appState.currentUserId else { return }
        let plan = await BudgetPlanContext.load(userId: userId)
        fixedByCategory = plan.fixedByCategory
        debtMinimums = plan.debtMinimums
        debtsWithoutMinimum = plan.debtsWithoutMinimum
        if incomeText.isEmpty, plan.income > 0 {
            incomeText = Self.text(for: plan.income.roundedTo(0))
        }
        recompute()
    }

    private func applyTapped() {
        guard !isSaving else { return }
        if conflicts.isEmpty {
            isSaving = true  // evita un doble toque antes de que arranque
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
        let weeklyCategories = self.weeklyCategories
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
            // El ingreso que confirmó: lo usan los consejos al editar.
            BudgetPlanContext.saveIncome(income, userId: userId)
            viewModel.plan = BudgetPlanContext(income: income, fixedByCategory: fixedByCategory, debtMinimums: debtMinimums, debtsWithoutMinimum: debtsWithoutMinimum)
            dismiss()
        } catch {
            errorMessage = L("No se pudo guardar todo el presupuesto: %@", error.localizedDescription)
        }
    }
}
