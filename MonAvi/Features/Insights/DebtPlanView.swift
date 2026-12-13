import SwiftUI

/// «Tu plan en 4 pasos» > Salir de deudas (1.1.7): tu fecha de libertad,
/// cuánto pagar de más al mes, las 3 formas comparadas y la recomendada.
struct DebtPlanView: View {
    @EnvironmentObject private var appState: AppState
    @StateObject private var debtsViewModel = DebtsViewModel()
    @AppStorage("monavi.debtExtraPayment") private var extraRaw = "0"
    @State private var savedPlan: SavedDebtPlan?
    @State private var strategy: DebtPlanStrategy?
    @State private var suggestedExtra: Decimal?
    @State private var didLoad = false
    @State private var isSaving = false
    @State private var showsPaymentPlan = false
    @State private var errorMessage: String?

    private var extra: Decimal { max(Decimal(string: extraRaw) ?? 0, 0) }

    private var extraBinding: Binding<Decimal> {
        Binding(
            get: { extra },
            set: { extraRaw = NSDecimalNumber(decimal: max($0, 0)).stringValue }
        )
    }

    /// −/+ de a $25 (o $50.000).
    static var extraStep: Decimal { AppCountry.current == .colombia ? 50_000 : 25 }

    private var activeDebts: [Debt] { debtsViewModel.debts.filter { $0.status != .paidOff && $0.balance > 0 } }

    var body: some View {
        let items = DebtPayoffPlanner.items(from: debtsViewModel.debts)
        List {
            if !didLoad {
                MonAviCatLoader(message: L("Armando tu plan…"))
                    .padding(.vertical, 40)
            } else if items.isEmpty {
                ContentUnavailableView(
                    L("Sin deudas 🎉"),
                    systemImage: "checkmark.seal",
                    description: Text("No tienes deudas registradas. Si tienes alguna, agrégala en Deudas para armar tu plan.")
                )
            } else {
                content(items)
            }
        }
        .navigationTitle("Salir de deudas")
        .navigationBarTitleDisplayMode(.inline)
        .task { await load() }
        .refreshable { await load() }
        .navigationDestination(isPresented: $showsPaymentPlan) {
            DebtPaymentPlanView()
        }
        .alert("Algo salió mal", isPresented: .constant(errorMessage != nil)) {
            Button("OK") { errorMessage = nil }
        } message: {
            Text(errorMessage ?? "")
        }
    }

    @ViewBuilder
    private func content(_ items: [DebtPayoffPlanner.Item]) -> some View {
        let options = DebtPlanMath.options(items, extra: extra)
        let recommended = DebtPlanMath.recommended(options)
        let selected = strategy ?? recommended?.strategy ?? .snowball
        let chosen = options.first { $0.strategy == selected } ?? options[0]
        let base = DebtPayoffPlanner.run(DebtPlanMath.order(items, strategy: selected, extra: 0), recordMonths: 0).result
        let minimums = DebtPlanMath.monthlyBudget(items, extra: 0)

        Section {
            VStack(alignment: .leading, spacing: 6) {
                Text("Tu fecha de libertad")
                    .font(.caption.weight(.bold))
                    .textCase(.uppercase)
                    .foregroundStyle(MonAviBrand.primary)
                if let months = chosen.result.months {
                    Text(DebtPayoffPlanner.monthText(DebtPayoffPlanner.date(afterMonths: months)).firstUppercased)
                        .font(.title.weight(.bold))
                } else {
                    Text("Con esto no terminas")
                        .font(.title2.weight(.bold))
                        .foregroundStyle(MonAviBrand.alert)
                }
                Text(heroText(base: base, withExtra: chosen.result, minimums: minimums))
                    .font(.subheadline)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .padding(.vertical, 6)
            .listRowBackground(MonAviBrand.primary.opacity(0.1))
        }

        Section {
            Stepper(value: extraBinding, in: 0...(Self.extraStep * 400), step: Self.extraStep) {
                HStack {
                    Text("Extra al mes")
                    Spacer()
                    Text(extra.formatted(.appCurrency))
                        .font(.body.weight(.semibold))
                        .monospacedDigit()
                }
            }
        } footer: {
            if let suggestedExtra, suggestedExtra > 0, suggestedExtra != extra {
                Button {
                    extraBinding.wrappedValue = suggestedExtra
                } label: {
                    Text(L("Según lo que te queda libre, podrías poner unos %@. Usar ese monto", suggestedExtra.formatted(.appCurrency)))
                        .font(.footnote)
                        .multilineTextAlignment(.leading)
                }
            } else {
                Text(L("En total pagarías %@ al mes.", DebtPlanMath.monthlyBudget(items, extra: extra).formatted(.appCurrency)))
            }
        }

        Section {
            comparisonHeader
            ForEach(options) { option in
                Button {
                    strategy = option.strategy
                } label: {
                    comparisonRow(
                        title: option.strategy.displayName + (option.strategy == selected ? " ✓" : ""),
                        interest: option.result.debtFree ? option.result.totalInterest.formatted(.appCurrency) : "—",
                        first: option.firstPaidMonth.map(shortMonth) ?? "—",
                        free: option.result.months.map(shortMonth) ?? L("No termina"),
                        highlighted: option.strategy == selected
                    )
                }
                .buttonStyle(.plain)
                .listRowBackground(option.strategy == selected ? MonAviBrand.primary.opacity(0.08) : Color(.secondarySystemGroupedBackground))
            }
            comparisonRow(
                title: L("Solo mínimos"),
                interest: base.debtFree ? base.totalInterest.formatted(.appCurrency) : "—",
                first: base.monthsByDebt.values.min().map(shortMonth) ?? "—",
                free: base.months.map(shortMonth) ?? L("No termina"),
                highlighted: false
            )
            .foregroundStyle(.secondary)
        } header: {
            Text("Compara las 3 formas")
        } footer: {
            Text(selected.explanation)
        }

        Section("Recomendación") {
            Text(DebtPlanMath.recommendationText(options, items: items))
                .font(.subheadline)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.vertical, 4)
        }

        Section {
            let isSame = savedPlan.map { $0.strategy == selected && $0.extra == extra } ?? false
            if !isSame {
                Button {
                    Task { await follow(items: items, strategy: selected) }
                } label: {
                    Text(savedPlan == nil ? L("Seguir este plan") : L("Actualizar mi plan"))
                        .font(.headline)
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .tint(MonAviBrand.primary)
                .disabled(isSaving || !chosen.result.debtFree)
                .listRowBackground(Color.clear)
                .listRowInsets(EdgeInsets())
            }
            if savedPlan != nil {
                NavigationLink {
                    DebtPaymentPlanView()
                } label: {
                    Label("Ver mi plan de pagos", systemImage: "calendar")
                }
            }
        } footer: {
            Text(footnote(items))
        }
    }

    private var comparisonHeader: some View {
        HStack(spacing: 6) {
            Text("Estrategia").frame(maxWidth: .infinity, alignment: .leading)
            Text("Interés").frame(width: 70, alignment: .trailing)
            Text("1.ª saldada").frame(width: 76, alignment: .trailing)
            Text("Libre").frame(width: 70, alignment: .trailing)
        }
        .font(.caption2.weight(.semibold))
        .foregroundStyle(.secondary)
    }

    private func comparisonRow(title: String, interest: String, first: String, free: String, highlighted: Bool) -> some View {
        HStack(spacing: 6) {
            Text(title).frame(maxWidth: .infinity, alignment: .leading)
            Text(interest).frame(width: 70, alignment: .trailing)
            Text(first).frame(width: 76, alignment: .trailing)
            Text(free).frame(width: 70, alignment: .trailing)
        }
        .font(.footnote.weight(highlighted ? .bold : .regular))
        .monospacedDigit()
        .lineLimit(1)
        .minimumScaleFactor(0.75)
        .contentShape(Rectangle())
    }

    private func shortMonth(_ months: Int) -> String {
        DebtPlanTracking.monthLabel(DebtPayoffPlanner.date(afterMonths: months))
    }

    private func heroText(base: DebtPayoffPlanner.Result, withExtra: DebtPayoffPlanner.Result, minimums: Decimal) -> String {
        let start = L("Hoy pagas %@ al mes en mínimos.", minimums.formatted(.appCurrency))
        guard extra > 0 else {
            if base.debtFree {
                return start + " " + L("Sube lo extra para ver cuánto antes terminas.")
            }
            return start + " " + L("Con solo los mínimos, el interés no te deja terminar. Sube lo extra.")
        }
        guard let after = withExtra.months else {
            return start + " " + L("Con %@ extra todavía no alcanza para cubrir los intereses.", extra.formatted(.appCurrency))
        }
        let money = extra.formatted(.appCurrency)
        if let before = base.months, before > after {
            let saved = max(base.totalInterest - withExtra.totalInterest, 0)
            return start + " " + L("Con %@ extra terminas %@ antes y ahorras %@ en intereses.", money, DebtPayoffPlanner.durationText(before - after), saved.formatted(.appCurrency))
        }
        if base.months == nil {
            return start + " " + L("Con %@ extra sí terminas: en %@.", money, DebtPayoffPlanner.durationText(after))
        }
        return start + " " + L("Con %@ extra terminas en %@.", money, DebtPayoffPlanner.durationText(after))
    }

    private func footnote(_ items: [DebtPayoffPlanner.Item]) -> String {
        var parts: [String] = []
        let estimated = activeDebts.filter { ($0.minimumPayment ?? 0) <= 0 }
        if !estimated.isEmpty {
            let list = estimated.map { "\($0.creditor) (\($0.estimatedMinimum.formatted(.appCurrency)))" }.joined(separator: ", ")
            parts.append(L("Sin pago mínimo anotado uso el 3 %% del saldo: %@. Agrégalo en Deudas para que sea exacto.", list))
        }
        if items.contains(where: { $0.monthlyRate == 0 }) {
            parts.append(L("A alguna deuda le falta la tasa de interés: agrégala en Deudas para que el cálculo sea exacto."))
        }
        parts.append(L("Es una guía educativa con tus datos; las fechas cambian si cambian tus deudas."))
        return parts.joined(separator: " ")
    }

    // MARK: - Datos

    private func load() async {
        guard let userId = appState.currentUserId else { return }
        await debtsViewModel.refresh(userId: userId)
        savedPlan = try? await DebtPlanRepository.load(userId: userId)
        if strategy == nil { strategy = savedPlan?.strategy }
        if let savedPlan, UserDefaults.standard.string(forKey: "monavi.debtExtraPayment") == nil {
            extraBinding.wrappedValue = savedPlan.extra
        }
        didLoad = true
        if let snapshot = try? await FinancialHealthLoader.load(userId: userId).snapshot {
            suggestedExtra = Self.suggestedExtra(snapshot)
        }
    }

    /// La mitad de lo que le queda libre al mes, en pasos de $25.
    static func suggestedExtra(_ snapshot: FinancialSnapshot) -> Decimal {
        let free = max(GoalPlanner.freeMoney(snapshot), 0) / 2
        guard free > 0 else { return 0 }
        var quotient = free / extraStep
        var rounded = Decimal()
        NSDecimalRound(&rounded, &quotient, 0, .down)
        return rounded * extraStep
    }

    private func follow(items: [DebtPayoffPlanner.Item], strategy: DebtPlanStrategy) async {
        guard let userId = appState.currentUserId else { return }
        isSaving = true
        defer { isSaving = false }
        let total = items.reduce(Decimal(0)) { $0 + $1.balance }
        var plan = SavedDebtPlan(
            userId: userId,
            strategy: strategy,
            extra: extra,
            monthlyBudget: DebtPlanMath.monthlyBudget(items, extra: extra),
            startedOn: DebtPlanTracking.dayString(Date()),
            startDebts: items.map {
                SavedDebtPlan.StartDebt(id: $0.id, name: $0.name, balance: $0.balance, monthlyRate: $0.monthlyRate, payment: $0.payment)
            },
            monthBalances: [:]
        )
        plan.monthBalances[DebtPlanTracking.key(Date())] = total.roundedTo(2)
        do {
            try await DebtPlanRepository.save(plan)
            let isFirst = savedPlan == nil
            savedPlan = plan
            showsPaymentPlan = true
            if isFirst {
                CelebrationCenter.shared.celebrate(CelebrationEvent(
                    emoji: "🗓️",
                    title: L("¡Ya tienes tu plan!"),
                    message: L("Cada mes te digo cuánto pagar a cada deuda y si vas adelantado o atrasado.")
                ))
            }
        } catch {
            errorMessage = error.localizedDescription
        }
    }
}

/// «Tu plan de pagos»: qué pagar cada mes y el seguimiento.
struct DebtPaymentPlanView: View {
    @EnvironmentObject private var appState: AppState
    @StateObject private var debtsViewModel = DebtsViewModel()
    @Environment(\.dismiss) private var dismiss
    @State private var plan: SavedDebtPlan?
    @State private var progress: DebtPlanTracking.Progress?
    @State private var didLoad = false
    @State private var paymentRequest: PlanPaymentRequest?
    @State private var isAskingDelete = false

    struct PlanPaymentRequest: Identifiable {
        let id = UUID()
        let debtId: UUID?
        let amount: Decimal?
    }

    var body: some View {
        List {
            if let plan, let progress {
                content(plan, progress)
            } else if didLoad {
                ContentUnavailableView(
                    L("Todavía no tienes plan"),
                    systemImage: "calendar",
                    description: Text("Elige una forma de salir de deudas y toca «Seguir este plan».")
                )
            } else {
                MonAviCatLoader(message: L("Armando tu plan…"))
                    .padding(.vertical, 40)
            }
        }
        .navigationTitle("Tu plan de pagos")
        .navigationBarTitleDisplayMode(.inline)
        .task { await load() }
        .refreshable { await load() }
        .onReceive(NotificationCenter.default.publisher(for: .recurringLoggedFromNotification)) { _ in
            Task { await load() }
        }
        .sheet(item: $paymentRequest, onDismiss: { Task { await load() } }) { request in
            QuickDebtPaymentView(preselectedDebtId: request.debtId, prefilledAmount: request.amount)
        }
        .confirmationDialog("¿Dejar este plan?", isPresented: $isAskingDelete, titleVisibility: .visible) {
            Button("Dejar el plan", role: .destructive) { Task { await deletePlan() } }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text("Tus deudas y pagos se quedan como están. Puedes armar otro plan cuando quieras.")
        }
    }

    @ViewBuilder
    private func content(_ plan: SavedDebtPlan, _ progress: DebtPlanTracking.Progress) -> some View {
        let items = DebtPayoffPlanner.items(from: debtsViewModel.debts)
        let ordered = DebtPlanMath.order(items, strategy: plan.strategy, extra: plan.extra)
        let firstMonth = DebtPayoffPlanner.run(ordered, extra: plan.extra, recordMonths: 1).months.first

        Section {
            VStack(alignment: .leading, spacing: 8) {
                Text(statusTitle(progress.status))
                    .font(.caption.weight(.bold))
                    .foregroundStyle(statusColor(progress.status))
                Text(statusText(progress))
                    .font(.subheadline)
                    .fixedSize(horizontal: false, vertical: true)
                ProgressView(value: progress.share)
                    .tint(MonAviBrand.primary)
                Text(L("Llevas el %@ de tus deudas pagado.", "\(Int((progress.share * 100).rounded())) %"))
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
            .padding(.vertical, 6)
            .listRowBackground(statusColor(progress.status).opacity(0.1))
        }

        Section {
            if progress.dueThisMonth > 0 {
                Text(L("Este mes te falta pagar %@.", progress.dueThisMonth.formatted(.appCurrency)))
                    .font(.subheadline.weight(.semibold))
                Button {
                    let first = ordered.first
                    paymentRequest = PlanPaymentRequest(
                        debtId: first?.id,
                        amount: first.flatMap { firstMonth?.payments[$0.id] }
                    )
                } label: {
                    Label("Registrar un pago", systemImage: "plus.circle.fill")
                }
            } else {
                Label(L("Ya hiciste tu pago de este mes"), systemImage: "checkmark.circle.fill")
                    .foregroundStyle(MonAviBrand.primary)
            }
        } header: {
            Text(L("Este mes (%@)", DebtPlanTracking.monthLabel(Date())))
        }

        let phases = DebtPlanMath.phases(ordered, extra: plan.extra)
        if !phases.isEmpty {
            Section {
                ForEach(Array(phases.enumerated()), id: \.offset) { _, phase in
                    phaseRow(phase)
                }
            } header: {
                Text(L("Qué pagar cada mes (%@)", DebtPlanMath.monthlyBudget(items, extra: plan.extra).formatted(.appCurrency)))
            }
        }

        Section {
            trackingHeader
            ForEach(progress.rows) { row in
                trackingRow(row)
            }
        } header: {
            Text("Seguimiento")
        } footer: {
            Text("Se llena solo con los pagos de deuda que registras (con tu voz o a mano). Si pagas más, la fecha se adelanta.")
        }

        Section {
            LabeledContent("Forma", value: plan.strategy.displayName)
            LabeledContent("Extra al mes", value: plan.extra.formatted(.appCurrency))
            LabeledContent("Desde", value: DebtPlanTracking.monthLabel(plan.startDate))
            Button("Dejar este plan", role: .destructive) { isAskingDelete = true }
        } header: {
            Text("Tu plan")
        } footer: {
            Text("Para cambiar la forma o lo extra, vuelve a «Salir de deudas».")
        }
    }

    private func phaseRow(_ phase: DebtPlanMath.Phase) -> some View {
        let from = DebtPayoffPlanner.date(afterMonths: phase.fromMonth)
        let to = DebtPayoffPlanner.date(afterMonths: phase.toMonth)
        return HStack(alignment: .top, spacing: 10) {
            Circle()
                .fill(phase.fromMonth == 1 ? MonAviBrand.primary : Color(.tertiarySystemFill))
                .frame(width: 10, height: 10)
                .padding(.top, 5)
            VStack(alignment: .leading, spacing: 3) {
                Text(DebtPlanTracking.rangeLabel(from: from, to: to).firstUppercased)
                    .font(.subheadline.weight(.bold))
                Text(phase.payments.map { L("%@ a %@", $0.amount.formatted(.appCurrency), $0.name) }.joined(separator: " · "))
                    .font(.subheadline)
                if phase.isLast {
                    Text(L("🎉 Sin deudas en %@", DebtPayoffPlanner.monthText(to)))
                        .font(.footnote.weight(.semibold))
                        .foregroundStyle(MonAviBrand.primary)
                } else {
                    ForEach(phase.finished, id: \.id) { done in
                        Text(L("🎉 «%@» saldada. Lo que pagabas en ella pasa a la siguiente.", done.name))
                            .font(.footnote.weight(.semibold))
                            .foregroundStyle(MonAviBrand.primary)
                    }
                }
            }
            .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.vertical, 2)
    }

    private var trackingHeader: some View {
        HStack(spacing: 6) {
            Text("Mes").frame(maxWidth: .infinity, alignment: .leading)
            Text("Plan").frame(width: 66, alignment: .trailing)
            Text("Pagaste").frame(width: 76, alignment: .trailing)
            Text("Te queda").frame(width: 76, alignment: .trailing)
        }
        .font(.caption2.weight(.semibold))
        .foregroundStyle(.secondary)
    }

    private func trackingRow(_ row: DebtPlanTracking.Row) -> some View {
        let paidText: String
        let paidColor: Color
        if let paid = row.paid, paid > 0 {
            paidText = paid >= row.planned - Decimal(string: "0.5")! ? "\(paid.formatted(.appCurrency)) ✓" : paid.formatted(.appCurrency)
            paidColor = paid >= row.planned - Decimal(string: "0.5")! ? MonAviBrand.primary : .orange
        } else {
            paidText = "—"
            paidColor = .secondary
        }
        return HStack(spacing: 6) {
            Text(DebtPlanTracking.monthLabel(row.month).firstUppercased)
                .fontWeight(row.isCurrent ? .bold : .regular)
                .frame(maxWidth: .infinity, alignment: .leading)
            Text(row.planned.formatted(.appCurrency)).frame(width: 66, alignment: .trailing)
            Text(paidText)
                .foregroundStyle(paidColor)
                .fontWeight(row.paid.map { $0 > 0 } ?? false ? .semibold : .regular)
                .frame(width: 76, alignment: .trailing)
            Text(row.remaining.map { $0.formatted(.appCurrency) } ?? "—")
                .foregroundStyle(row.isProjection ? .secondary : .primary)
                .frame(width: 76, alignment: .trailing)
        }
        .font(.footnote)
        .monospacedDigit()
        .lineLimit(1)
        .minimumScaleFactor(0.7)
    }

    private func statusTitle(_ status: DebtPlanTracking.Status) -> String {
        switch status {
        case .ahead: return L("VAS ADELANTADO")
        case .behind: return L("VAS ATRASADO")
        case .onTrack: return L("VAS AL DÍA")
        }
    }

    private func statusColor(_ status: DebtPlanTracking.Status) -> Color {
        switch status {
        case .ahead, .onTrack: return MonAviBrand.primary
        case .behind: return .orange
        }
    }

    private func statusText(_ progress: DebtPlanTracking.Progress) -> String {
        if progress.monthsLeft == 0 {
            return L("¡Terminaste! 🎉 Ya no tienes deudas.")
        }
        let freedom = progress.monthsLeft.map {
            L("Sin deudas en %@.", DebtPayoffPlanner.monthText(DebtPayoffPlanner.date(afterMonths: $0)))
        } ?? L("Con lo que debes hoy, el plan no alcanza: sube lo extra en «Salir de deudas».")
        switch progress.status {
        case .ahead(let amount):
            return L("Debes %@ menos de lo que decía el plan.", amount.formatted(.appCurrency)) + " " + freedom
        case .behind(let amount):
            return L("Debes %@ más de lo que decía el plan. Un pago extra te pone al día.", amount.formatted(.appCurrency)) + " " + freedom
        case .onTrack:
            return freedom
        }
    }

    // MARK: - Datos

    private func load() async {
        guard let userId = appState.currentUserId else { return }
        await debtsViewModel.refresh(userId: userId)
        guard var loaded = try? await DebtPlanRepository.load(userId: userId) else {
            plan = nil
            progress = nil
            didLoad = true
            return
        }
        let items = DebtPayoffPlanner.items(from: debtsViewModel.debts)
        let total = items.reduce(Decimal(0)) { $0 + $1.balance }
        loaded = await DebtPlanRepository.saveMonthBalance(loaded, total: total)
        let payments = (try? await DebtPlanRepository.payments(userId: userId, since: loaded.startDate)) ?? []
        plan = loaded
        progress = DebtPlanTracking.progress(plan: loaded, currentItems: items, payments: payments)
        didLoad = true
    }

    private func deletePlan() async {
        guard let userId = appState.currentUserId else { return }
        try? await DebtPlanRepository.delete(userId: userId)
        dismiss()
    }
}

private extension String {
    /// «julio 2028» → «Julio 2028».
    var firstUppercased: String {
        guard let first else { return self }
        return first.uppercased() + dropFirst()
    }
}
