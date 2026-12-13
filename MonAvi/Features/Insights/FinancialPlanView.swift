import SwiftUI
import Supabase

/// Análisis > "Tu plan en 7 pasos": en qué paso va la persona, qué hacer
/// esta semana y "¿Estás listo para invertir?". Las enseñanzas del método
/// no se muestran aquí: las aplica la IA en el análisis y las respuestas.
struct FinancialPlanView: View {
    @EnvironmentObject private var appState: AppState
    @State private var plan: FinancialPlan?
    @State private var expandedStep: Int?
    @State private var errorMessage: String?
    @State private var fourSteps: FourStepsSummary?
    @AppStorage("monavi.payYourselfFirst") private var payYourselfFirst = true
    @AppStorage(AutoSavingsPlanner.levelKey) private var autoLevelRaw = 0

    var body: some View {
        List {
            if let plan {
                headerSection(plan)
                fourStepsSection
                stepsSection(plan)
                readinessSection(plan.readiness)
                Section {
                    Text("El Método MonAvi es educación financiera general. No es asesoría de inversión ni recomienda productos o entidades.")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            } else if let errorMessage {
                ContentUnavailableView("No se pudo cargar", systemImage: "wifi.exclamationmark", description: Text(errorMessage))
            } else {
                MonAviCatLoader(message: L("Armando tu plan…"))
                    .padding(.vertical, 40)
            }
        }
        .navigationTitle("Tu plan")
        .navigationBarTitleDisplayMode(.inline)
        .task { await load() }
        .refreshable { await load() }
        .onAppear {
            // Al volver de «Salir de deudas» o «Ahorro automático».
            guard plan != nil, let userId = appState.currentUserId else { return }
            Task { fourSteps = await FourStepsSummary.load(userId: userId) }
        }
    }

    // MARK: - Secciones

    private func headerSection(_ plan: FinancialPlan) -> some View {
        Section {
            VStack(alignment: .leading, spacing: 10) {
                Text("Método MonAvi")
                    .font(.caption.weight(.bold))
                    .textCase(.uppercase)
                    .foregroundStyle(MonAviBrand.primary)
                Text(plan.currentStep.map { L("Vas en el paso %@: %@", "\($0.number)", "\($0.title)") } ?? L("¡Completaste los 7 pasos! 🎉"))
                    .font(.title3.weight(.bold))
                ProgressView(value: Double(plan.completedCount), total: 7)
                    .tint(MonAviBrand.primary)
                Text("\(plan.completedCount) de 7 pasos listos")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                if let current = plan.currentStep {
                    Label(current.mission, systemImage: "flag.fill")
                        .font(.subheadline)
                        .padding(12)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(MonAviBrand.primary.opacity(0.1), in: RoundedRectangle(cornerRadius: 12))
                }
            }
            .padding(.vertical, 6)
        }
    }

    /// «Tu plan en 4 pasos» (1.1.7): diagnóstico, deudas, más ingresos y
    /// ahorro automático, en ese orden.
    private var fourStepsSection: some View {
        let summary = fourSteps
        let debtsDone = summary.map { $0.activeDebts == 0 } ?? false
        let autoLevel = AutoSavingsLevel(rawValue: autoLevelRaw)
        let savingsDone = payYourselfFirst && autoLevel != nil
        return Section {
            fourStepRow(number: 1, title: L("Diagnóstico"), detail: L("Tus ingresos y tus fugas de dinero"), status: .upcoming, isSoon: true)
            NavigationLink {
                DebtPlanView()
            } label: {
                fourStepRow(number: 2, title: L("Salir de deudas"), detail: debtsDetail(summary), status: debtsDone ? .done : .current, isSoon: false)
            }
            fourStepRow(number: 3, title: L("Más ingresos"), detail: L("Valida una idea extra o prepara tu aumento"), status: .upcoming, isSoon: true)
            NavigationLink {
                AutoSavingsView()
            } label: {
                fourStepRow(
                    number: 4,
                    title: L("Ahorro automático"),
                    detail: savingsDone ? L("Apartas el %@ de cada ingreso", autoLevel?.percentText ?? "") : L("Págate primero, redondeo y tu meta"),
                    status: savingsDone ? .done : (debtsDone ? .current : .upcoming),
                    isSoon: false
                )
            }
        } header: {
            Text("Tu plan en 4 pasos")
        } footer: {
            Text("Ve en orden: primero entiende tu dinero, luego elimina deudas, suma ingresos y por último automatiza el ahorro.")
        }
    }

    private func fourStepRow(number: Int, title: String, detail: String, status: FinancialPlan.Status, isSoon: Bool) -> some View {
        HStack(spacing: 12) {
            ZStack {
                Circle()
                    .fill(status == .upcoming ? Color(.tertiarySystemFill) : MonAviBrand.primary)
                    .frame(width: 34, height: 34)
                if status == .done {
                    Image(systemName: "checkmark").font(.footnote.weight(.bold)).foregroundStyle(.white)
                } else {
                    Text("\(number)").font(.footnote.weight(.bold))
                        .foregroundStyle(status == .current ? .white : .secondary)
                }
            }
            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 6) {
                    Text(title)
                        .font(.body.weight(status == .current ? .semibold : .regular))
                        .foregroundStyle(isSoon ? .secondary : .primary)
                    if isSoon {
                        Text("Pronto")
                            .font(.caption2.weight(.bold))
                            .padding(.horizontal, 7)
                            .padding(.vertical, 2)
                            .background(Color.orange.opacity(0.15), in: Capsule())
                            .foregroundStyle(.orange)
                    }
                }
                Text(detail)
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
        }
        .padding(.vertical, 2)
    }

    private func debtsDetail(_ summary: FourStepsSummary?) -> String {
        guard let summary else { return L("Compara 3 formas y elige tu plan") }
        if summary.activeDebts == 0 { return L("No tienes deudas 🎉") }
        guard summary.hasPlan, let months = summary.freedomMonths else { return L("Compara 3 formas y elige tu plan") }
        let month = DebtPayoffPlanner.monthText(DebtPayoffPlanner.date(afterMonths: months))
        if summary.planExtra > 0 {
            return L("Libre en %@ con %@ extra al mes", month, summary.planExtra.formatted(.appCurrency))
        }
        return L("Libre en %@", month)
    }

    private func stepsSection(_ plan: FinancialPlan) -> some View {
        Section("Los 7 pasos") {
            ForEach(plan.steps) { step in
                VStack(alignment: .leading, spacing: 8) {
                    Button {
                        withAnimation(.snappy) {
                            expandedStep = expandedStep == step.number ? nil : step.number
                        }
                    } label: {
                        HStack(spacing: 12) {
                            ZStack {
                                Circle()
                                    .fill(circleColor(step.status))
                                    .frame(width: 34, height: 34)
                                if step.status == .done {
                                    Image(systemName: "checkmark").font(.footnote.weight(.bold)).foregroundStyle(.white)
                                } else {
                                    Text("\(step.number)").font(.footnote.weight(.bold))
                                        .foregroundStyle(step.status == .current ? .white : .secondary)
                                }
                            }
                            VStack(alignment: .leading, spacing: 2) {
                                Text("\(step.emoji) \(step.title)")
                                    .font(.body.weight(step.status == .current ? .semibold : .regular))
                                    .foregroundStyle(.primary)
                                Text(step.goal)
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                            Spacer()
                            Image(systemName: expandedStep == step.number ? "chevron.up" : "chevron.down")
                                .font(.caption)
                                .foregroundStyle(.tertiary)
                        }
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)

                    if expandedStep == step.number || (expandedStep == nil && step.status == .current) {
                        VStack(alignment: .leading, spacing: 8) {
                            if step.status != .done {
                                ProgressView(value: step.progress).tint(MonAviBrand.primary)
                            }
                            Text(step.detail).font(.subheadline)
                            Label(step.mission, systemImage: "flag")
                                .font(.subheadline)
                                .foregroundStyle(MonAviBrand.primaryDark)
                        }
                        .padding(.leading, 46)
                        .transition(.opacity)
                    }
                }
                .padding(.vertical, 4)
            }
        }
    }

    private func readinessSection(_ readiness: FinancialPlan.Readiness) -> some View {
        Section {
            VStack(alignment: .leading, spacing: 10) {
                Text(readiness.isReady ? L("✅ ¿Estás listo para invertir?") : L("🌱 ¿Estás listo para invertir?"))
                    .font(.headline)
                Text(readiness.headline)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(readiness.isReady ? MonAviBrand.primary : .primary)
                if readiness.isReady {
                    if let amount = readiness.monthlyAmount {
                        Text("Como referencia, podrías destinar unos \(FinancialSnapshot.money(amount)) al mes (la mitad de tu dinero libre), sin tocar tu colchón.")
                            .font(.subheadline)
                    }
                    Text("Empieza aprendiendo las opciones básicas y compara riesgo, plazo, comisiones y que la entidad esté regulada.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(Array(readiness.blockers.enumerated()), id: \.offset) { index, blocker in
                        HStack(alignment: .top, spacing: 10) {
                            Text("\(index + 1)")
                                .font(.caption.weight(.bold))
                                .frame(width: 22, height: 22)
                                .background(Circle().fill(MonAviBrand.alert.opacity(0.15)))
                                .foregroundStyle(MonAviBrand.alert)
                            Text(blocker).font(.subheadline)
                        }
                    }
                }
            }
            .padding(.vertical, 6)
        }
    }

    private func circleColor(_ status: FinancialPlan.Status) -> Color {
        switch status {
        case .done: return MonAviBrand.primary
        case .current: return MonAviBrand.primaryDark
        case .upcoming: return Color(.tertiarySystemFill)
        }
    }

    // MARK: - Datos

    private func load() async {
        guard let userId = appState.currentUserId else { return }
        do {
            plan = try await FinancialPlanLoader.load(userId: userId)
            errorMessage = nil
            fourSteps = await FourStepsSummary.load(userId: userId)
        } catch {
            if plan == nil { errorMessage = error.localizedDescription }
        }
    }
}

/// Lo que muestra «Tu plan en 4 pasos» del paso de deudas.
struct FourStepsSummary: Equatable {
    let activeDebts: Int
    let hasPlan: Bool
    let freedomMonths: Int?
    let planExtra: Decimal

    static func load(userId: UUID) async -> FourStepsSummary? {
        let debts: [Debt]? = try? await SupabaseManager.shared.client
            .from("debts").select().eq("user_id", value: userId).execute().value
        guard let debts else { return nil }
        let items = DebtPayoffPlanner.items(from: debts)
        let plan = try? await DebtPlanRepository.load(userId: userId)
        var months: Int?
        if let plan {
            let ordered = DebtPlanMath.order(items, strategy: plan.strategy, extra: plan.extra)
            months = DebtPayoffPlanner.run(ordered, extra: plan.extra, recordMonths: 0).result.months
        }
        return FourStepsSummary(activeDebts: items.count, hasPlan: plan != nil, freedomMonths: months, planExtra: plan?.extra ?? 0)
    }
}

enum FinancialPlanLoader {
    private struct IdRow: Decodable { let id: UUID }

    static func load(userId: UUID) async throws -> FinancialPlan {
        let supabase = SupabaseManager.shared.client
        let since90 = Calendar.current.date(byAdding: .day, value: -90, to: Date()) ?? Date()
        async let healthTask = FinancialHealthLoader.load(userId: userId)
        async let accountsTask: [IdRow] = supabase
            .from("accounts").select("id").eq("user_id", value: userId).execute().value
        async let budgetsTask: [IdRow] = supabase
            .from("budgets").select("id").eq("user_id", value: userId).execute().value
        async let transactionsTask = TransactionsRepository.shared.fetchSince(userId: userId, date: since90, limit: 3000)

        let (health, accounts, budgets, transactions) = try await (healthTask, accountsTask, budgetsTask, transactionsTask)
        return FinancialPlan(FinancialPlan.Inputs(
            snapshot: health.snapshot,
            accountsCount: accounts.count,
            recentTransactions: transactions.count,
            trackedDays30: trackedDays(transactions.map(\.occurredAt)),
            budgetsCount: budgets.count
        ))
    }

    /// Días distintos con movimientos en los últimos 30 días.
    static func trackedDays(_ dates: [Date], now: Date = Date(), calendar: Calendar = .current) -> Int {
        guard let start = calendar.date(byAdding: .day, value: -30, to: now) else { return 0 }
        return Set(dates.filter { $0 >= start && $0 <= now }.map { calendar.startOfDay(for: $0) }).count
    }
}
