import SwiftUI
import Supabase

/// «Tu plan en 4 pasos» > Ahorro automático (1.1.7): en qué orden ahorrar,
/// cuánto apartar de cada ingreso (con la simulación de cada nivel) y los
/// interruptores de «Págate primero» y «Redondeo».
struct AutoSavingsView: View {
    @EnvironmentObject private var appState: AppState
    @StateObject private var goalsViewModel = SavingsGoalsViewModel()
    // Mismas claves que SavingsAutomation y Metas de ahorro.
    @AppStorage("monavi.payYourselfFirst") private var payYourselfFirst = true
    @AppStorage("monavi.roundUp.enabled") private var roundUp = false
    @AppStorage(AutoSavingsPlanner.levelKey) private var levelRaw = 0
    @State private var snapshot: FinancialSnapshot?
    @State private var accounts: [Account] = []
    @State private var didLoad = false

    private var level: AutoSavingsLevel? { AutoSavingsLevel(rawValue: levelRaw) }

    var body: some View {
        List {
            if !didLoad {
                MonAviCatLoader(message: L("Armando tu plan…"))
                    .padding(.vertical, 40)
            } else if let snapshot {
                content(snapshot)
            } else {
                ContentUnavailableView("No se pudo cargar", systemImage: "wifi.exclamationmark")
            }
        }
        .navigationTitle("Ahorro automático")
        .navigationBarTitleDisplayMode(.inline)
        .task { await load() }
        .refreshable { await load() }
    }

    @ViewBuilder
    private func content(_ snapshot: FinancialSnapshot) -> some View {
        let userId = appState.currentUserId
        let emergency = userId.flatMap { EmergencyFund.goal(in: goalsViewModel.goals, userId: $0) }
        let saved = emergency?.currentAmount ?? 0
        let spending = snapshot.monthlySpending
        let suggested = AutoSavingsPlanner.suggestedLevel(snapshot)
        let target = AutoSavingsPlanner.nextTarget(saved: saved, monthlySpending: spending)
        let otherGoals = goalsViewModel.goals.filter { goal in
            !(userId.map { EmergencyFund.isEmergencyGoal(goal, userId: $0) } ?? false)
        }

        Section {
            ForEach(AutoSavingsPlanner.hierarchy(saved: saved, monthlySpending: spending, totalDebt: snapshot.totalDebt, hasGoals: !otherGoals.isEmpty)) { step in
                HStack(spacing: 12) {
                    ZStack {
                        Circle()
                            .fill(step.status == .upcoming ? Color(.tertiarySystemFill) : MonAviBrand.primary)
                            .frame(width: 30, height: 30)
                        if step.status == .done {
                            Image(systemName: "checkmark").font(.caption.weight(.bold)).foregroundStyle(.white)
                        } else {
                            Text("\(step.number)").font(.footnote.weight(.bold))
                                .foregroundStyle(step.status == .current ? .white : .secondary)
                        }
                    }
                    VStack(alignment: .leading, spacing: 2) {
                        Text(step.title)
                            .font(.body.weight(step.status == .current ? .semibold : .regular))
                        Text(step.detail)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
                .padding(.vertical, 2)
            }
        } header: {
            Text("En qué orden ahorrar")
        } footer: {
            Text(accountHint(emergency))
        }

        Section {
            if snapshot.income > 0 {
                ForEach(AutoSavingsLevel.allCases) { option in
                    let simulation = AutoSavingsPlanner.simulate(income: snapshot.income, level: option, saved: saved, target: target)
                    Button {
                        levelRaw = option.rawValue
                        payYourselfFirst = true
                    } label: {
                        levelRow(simulation, isChosen: level == option, isSuggested: option == suggested, target: target, saved: saved)
                    }
                    .buttonStyle(.plain)
                }
            } else {
                Text("Anota tus ingresos fijos para calcular cuánto apartar.")
                    .foregroundStyle(.secondary)
            }
        } header: {
            Text("¿Cuánto apartar de cada ingreso?")
        } footer: {
            if snapshot.income > 0 {
                Text(levelFooter(suggested: suggested, snapshot: snapshot))
            }
        }

        Section {
            Toggle(isOn: $payYourselfFirst) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Págate primero")
                    Text(level.map { L("Cuando anotes un ingreso, te propongo apartar el %@ con un toque.", $0.percentText) }
                         ?? L("Cuando anotes un ingreso, te propongo apartar hasta el 10% a tu meta, según lo que te quede libre, con un toque."))
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
            Toggle(isOn: $roundUp) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Redondeo")
                    Text("Cada gasto se redondea hacia arriba y la diferencia se junta para tu meta.")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
            NavigationLink {
                SavingsGoalsView()
            } label: {
                Label("Mis metas de ahorro", systemImage: "target")
            }
        } header: {
            Text("Actívalo")
        } footer: {
            if payYourselfFirst, let level, snapshot.income > 0 {
                Text(L("Activo: unos %@ al mes van a tu ahorro antes de gastar.", AutoSavingsPlanner.monthly(income: snapshot.income, level: level).formatted(.appCurrency)))
            }
        }

        Section {
            Text("Cada vez que te suban el ingreso o termines de pagar una deuda, sube un nivel. Así ahorras más sin sentirlo.")
                .font(.subheadline)
            if let level, let next = level.next, snapshot.income > 0 {
                Button {
                    levelRaw = next.rawValue
                    payYourselfFirst = true
                } label: {
                    Text(L("Subir a %@ (%@): %@ al mes", next.title, next.percentText, AutoSavingsPlanner.monthly(income: snapshot.income, level: next).formatted(.appCurrency)))
                }
            }
        } header: {
            Text("Sube poco a poco")
        } footer: {
            Text("Es una guía educativa con tus datos, no asesoría financiera.")
        }
    }

    private func levelRow(_ simulation: AutoSavingsPlanner.Simulation, isChosen: Bool, isSuggested: Bool, target: Decimal, saved: Decimal) -> some View {
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: isChosen ? "checkmark.circle.fill" : "circle")
                .font(.title3)
                .foregroundStyle(isChosen ? MonAviBrand.primary : Color(.tertiaryLabel))
            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 6) {
                    Text(L("%@ · %@", simulation.level.title, simulation.level.percentText))
                        .font(.body.weight(.semibold))
                    if isSuggested {
                        Text("Te cabe hoy")
                            .font(.caption2.weight(.bold))
                            .padding(.horizontal, 7)
                            .padding(.vertical, 2)
                            .background(MonAviBrand.primary.opacity(0.12), in: Capsule())
                            .foregroundStyle(MonAviBrand.primaryDark)
                    }
                }
                Text(L("%@ al mes · en 6 meses %@ · en 1 año %@", simulation.monthly.formatted(.appCurrency), simulation.sixMonths.formatted(.appCurrency), simulation.twelveMonths.formatted(.appCurrency)))
                    .font(.caption)
                    .foregroundStyle(.secondary)
                if let months = simulation.monthsToTarget, months > 0 {
                    Text(L("Llegas a %@ en %@", target.formatted(.appCurrency), DebtPayoffPlanner.durationText(months)))
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(MonAviBrand.primaryDark)
                }
            }
            Spacer(minLength: 0)
        }
        .contentShape(Rectangle())
        .padding(.vertical, 2)
    }

    private func levelFooter(suggested: AutoSavingsLevel, snapshot: FinancialSnapshot) -> String {
        if GoalPlanner.debtsFirst(snapshot) || suggested == .small {
            return L("Hoy tus pagos fijos y deudas se llevan buena parte de lo que entra: empieza con el pequeño y sube cuando termines una deuda.")
        }
        return L("Calculado con tu ingreso de %@ al mes. Elige uno y «Págate primero» te propondrá ese porcentaje.", snapshot.income.formatted(.appCurrency))
    }

    /// Dónde guardar el fondo de emergencia.
    private func accountHint(_ emergency: SavingsGoal?) -> String {
        if let emergency, let accountId = emergency.accountId, let account = accounts.first(where: { $0.id == accountId }) {
            return L("Tu fondo de emergencia se guarda en «%@». Bien: aparte del dinero del día a día.", account.name)
        }
        if let reserve = accounts.first(where: { $0.type.isReserve }) {
            return L("Lo ideal es guardar el fondo de emergencia aparte del día a día, por ejemplo en «%@».", reserve.name)
        }
        return L("Lo ideal es guardar el fondo de emergencia en una cuenta de ahorro aparte, que no uses para el día a día.")
    }

    // MARK: - Datos

    private func load() async {
        guard let userId = appState.currentUserId else { return }
        await goalsViewModel.refresh(userId: userId)
        if let loaded = try? await FinancialHealthLoader.load(userId: userId) {
            snapshot = loaded.snapshot
        }
        let rows: [Account]? = try? await SupabaseManager.shared.client
            .from("accounts").select().eq("user_id", value: userId).execute().value
        accounts = rows ?? accounts
        didLoad = true
    }
}
