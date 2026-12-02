import SwiftUI

struct BudgetsView: View {
    @EnvironmentObject private var appState: AppState
    @StateObject private var viewModel = BudgetsViewModel()
    @State private var isAdding = false
    @State private var selectedProgress: BudgetProgress?
    /// Presupuesto recomendado según los ingresos (1.1.2).
    @State private var isRecommending = false
    @AppStorage("monavi.recommendedBudgetCardHidden") private var recommendedCardHidden = false

    var body: some View {
        NavigationStack {
            List {
                if !recommendedCardHidden || viewModel.progresses.isEmpty {
                    Section {
                        recommendedCard
                    }
                }

                if viewModel.plan.income > 0 && !viewModel.progresses.isEmpty {
                    Section {
                        planSummary
                    } header: {
                        Text("Tu reparto")
                    } footer: {
                        Text("Según el reparto recomendado, sobre lo que te entra al mes. Cuenta también tus pagos fijos y los mínimos de tus deudas. Lo que no presupuestas queda para ahorrar e invertir.")
                    }
                }

                if viewModel.progresses.isEmpty && !viewModel.isLoading {
                    ContentUnavailableView(
                        "Sin presupuestos todavía",
                        systemImage: "chart.bar.fill",
                        description: Text("Ponle un límite semanal o mensual a una categoría para no pasarte.")
                    )
                }

                ForEach(Array(viewModel.progresses.enumerated()), id: \.element.id) { index, progress in
                    budgetRow(progress)
                        .contentShape(Rectangle())
                        .onTapGesture { selectedProgress = progress }
                        .listRowBackground(
                            BudgetColorPalette.color(for: progress.budget, index: index).opacity(0.14)
                        )
                }
                .onDelete { indexSet in
                    Task { await delete(at: indexSet) }
                }
            }
            .navigationTitle("Presupuestos")
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button {
                        isRecommending = true
                    } label: {
                        Image(systemName: "wand.and.stars")
                    }
                    .accessibilityLabel("Presupuesto recomendado")
                }
                ToolbarItem(placement: .primaryAction) {
                    Button {
                        isAdding = true
                    } label: {
                        Image(systemName: "plus")
                    }
                    .accessibilityLabel("Agregar presupuesto")
                }
            }
            .refreshable { await refresh() }
            .task {
                await refresh()
                if let userId = appState.currentUserId { await viewModel.loadPlan(userId: userId) }
            }
            .sheet(isPresented: $isAdding) {
                AddBudgetView(viewModel: viewModel)
            }
            .sheet(isPresented: $isRecommending, onDismiss: { Task { await refresh() } }) {
                RecommendedBudgetView(viewModel: viewModel)
            }
            .sheet(item: $selectedProgress) { progress in
                BudgetDetailSheet(viewModel: viewModel, progress: progress)
            }
            .alert("Algo salió mal", isPresented: .constant(viewModel.errorMessage != nil)) {
                Button("OK") { viewModel.errorMessage = nil }
            } message: {
                Text(viewModel.errorMessage ?? "")
            }
        }
    }

    /// «Tu reparto» (1.1.2): cuánto llevas presupuestado en cada grupo de
    /// del reparto frente a lo recomendado, y lo que queda para ahorrar.
    @ViewBuilder
    private var planSummary: some View {
        let income = viewModel.plan.income
        let budgets = viewModel.progresses.map(\.budget).filter { $0.userId == appState.currentUserId }
        // Mínimos de deudas y pagos fijos sin presupuesto también cuentan.
        let committed = BudgetAdvisor.committed(plan: viewModel.plan, budgetCategories: Set(budgets.map(\.category)))
        ForEach([BudgetRecommender.Group.basics, .luxuries, .education]) { group in
            let total = budgets
                .filter { BudgetRecommender.group(forCategory: $0.category) == group }
                .reduce(Decimal(0)) { $0 + BudgetAdvisor.monthly($1) } + (committed[group] ?? 0)
            let cap = BudgetRecommender.cap(for: group, income: income)
            VStack(alignment: .leading, spacing: 4) {
                HStack {
                    Text(group.title).font(.subheadline.weight(.semibold))
                    Text(BudgetRecommender.capPercent(for: group))
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    Spacer()
                    Text(L("%@ de %@", total.formatted(.appCurrency), cap.formatted(.appCurrency)))
                        .font(.caption)
                        .foregroundStyle(total > cap ? Color.orange : Color.secondary)
                        .monospacedDigit()
                }
                ProgressView(value: cap > 0 ? min(NSDecimalNumber(decimal: total / cap).doubleValue, 1) : 0)
                    .tint(total > cap ? Color.orange : MonAviBrand.primary)
            }
        }
        let budgeted = budgets
            .filter { BudgetRecommender.group(forCategory: $0.category) != nil }
            .reduce(Decimal(0)) { $0 + BudgetAdvisor.monthly($1) }
            + committed.values.reduce(Decimal(0), +)
        let toSave = income - budgeted
        let goal = BudgetRecommender.cap(for: .savings, income: income)
        HStack(alignment: .top, spacing: 8) {
            Text("🐷")
            VStack(alignment: .leading, spacing: 2) {
                Text(L("Para ahorrar e invertir: %@ al mes", max(toSave, 0).formatted(.appCurrency)))
                    .font(.subheadline.weight(.semibold))
                Text(toSave >= goal
                     ? L("¡Bien! Llegas al 20 % recomendado. Apártalo apenas te paguen.")
                     : L("Lo ideal es %@ (20 %%). Baja algún presupuesto de lujos para acercarte.", goal.formatted(.appCurrency)))
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
        }
        // No alcanza o lo básico se pasa: el plan paso a paso (1.1.3).
        let basicsTotal = budgets
            .filter { BudgetRecommender.group(forCategory: $0.category) == .basics }
            .reduce(Decimal(0)) { $0 + BudgetAdvisor.monthly($1) } + (committed[.basics] ?? 0)
        if toSave < 0 || basicsTotal > BudgetRecommender.cap(for: .basics, income: income) {
            Button {
                isRecommending = true
            } label: {
                Label("Ver mi plan para equilibrarme", systemImage: "map")
                    .font(.subheadline.weight(.semibold))
            }
            .tint(MonAviBrand.primary)
        }
    }

    /// «Arma tu presupuesto recomendado»: siempre visible si no tiene
    /// presupuestos; si ya tiene, se puede cerrar (queda la varita arriba).
    private var recommendedCard: some View {
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: "wand.and.stars")
                .font(.title2)
                .foregroundStyle(MonAviBrand.primary)
            VStack(alignment: .leading, spacing: 4) {
                Text("Arma tu presupuesto recomendado")
                    .font(.headline)
                Text("Según tus ingresos.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
                Button("Ver mi presupuesto recomendado") { isRecommending = true }
                    .buttonStyle(.borderedProminent)
                    .tint(MonAviBrand.primary)
                    .font(.footnote.weight(.semibold))
                    .padding(.top, 4)
            }
            Spacer(minLength: 0)
            if !viewModel.progresses.isEmpty {
                Button {
                    withAnimation { recommendedCardHidden = true }
                } label: {
                    Image(systemName: "xmark")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(.secondary)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Ocultar")
            }
        }
        .padding(.vertical, 4)
    }

    @ViewBuilder
    private func budgetRow(_ progress: BudgetProgress) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack {
                Text(CategoryDisplay.emoji(for: progress.budget.category) ?? "🛍️")
                Text(CategoryDisplay.label(for: progress.budget.category))
                    .font(.headline)
                Spacer()
                Text(progress.budget.period.displayName)
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }

            ProgressView(value: min(progress.ratio, 1))
                .tint(statusColor(progress.status))

            HStack {
                Text("\(progress.spent, format: .appCurrency) de \(progress.budget.limitAmount, format: .appCurrency)")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                Spacer()
                switch progress.status {
                case .over:
                    Text("Te pasaste").font(.caption.bold()).foregroundStyle(.red)
                case .warning:
                    Text("Cuidado").font(.caption.bold()).foregroundStyle(.orange)
                case .onTrack:
                    EmptyView()
                }
            }
        }
        .padding(.vertical, 4)
    }

    private func statusColor(_ status: BudgetProgress.Status) -> Color {
        switch status {
        case .onTrack: return .green
        case .warning: return .orange
        case .over: return .red
        }
    }

    private func refresh() async {
        guard let userId = appState.currentUserId else { return }
        await viewModel.refresh(userId: userId)
    }

    private func delete(at indexSet: IndexSet) async {
        for index in indexSet {
            let progress = viewModel.progresses[index]
            try? await viewModel.deleteBudget(progress.budget)
        }
    }
}
