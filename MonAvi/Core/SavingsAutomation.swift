import Foundation

/// «Págate primero» y «Redondeo» (1.1.5): ahorro casi sin pensarlo.
/// - Págate primero: al anotar un ingreso, MonAvi propone apartar el 10%
///   a una meta con un toque.
/// - Redondeo (opcional): cada gasto se redondea hacia arriba y la
///   diferencia se junta; al llegar a un monto se aporta a la meta elegida.
/// Cuentas puras en `SavingsAutomationMath` (SavingsAutomationTests).
enum SavingsAutomationMath {
    /// Ingresos chicos no se ofrecen (10% de $8 no motiva).
    static var minimumIncome: Decimal { AppCountry.current == .colombia ? 100_000 : 20 }

    /// Lo más que se propone apartar de un ingreso (nivel agresivo, 1.1.7).
    static let maxShare = Decimal(1) / Decimal(5)

    /// Unidad del redondeo: al dólar siguiente, o a los mil pesos.
    static var roundUpUnit: Decimal { AppCountry.current == .colombia ? 1_000 : 1 }

    /// Lo juntado del redondeo se aporta al llegar a esto.
    static var roundUpFlushAmount: Decimal { AppCountry.current == .colombia ? 20_000 : 5 }

    /// Cuánto apartar de un ingreso: el 10% (o `share`: el nivel que eligió,
    /// o menos si le queda poco libre o primero van sus deudas; nunca más
    /// del 20%), redondeado hacia abajo a la unidad (un ingreso de $455
    /// propone $45). nil si no vale la pena.
    static func payYourselfFirstAmount(income: Decimal, share: Decimal = Decimal(1) / Decimal(10)) -> Decimal? {
        let income = abs(income)
        guard income >= minimumIncome, share > 0 else { return nil }
        let unit = roundUpUnit
        var quotient = income * min(share, maxShare) / unit
        var rounded = Decimal()
        NSDecimalRound(&rounded, &quotient, 0, .down)
        let amount = rounded * unit
        return amount > 0 ? amount : nil
    }

    /// Lo que falta para redondear un gasto: $4.35 → $0.65; $5 → 0.
    static func roundUpDifference(expense: Decimal) -> Decimal {
        let value = abs(expense)
        let unit = roundUpUnit
        guard value > 0 else { return 0 }
        let rounded = EmergencyFundLadder.roundUp(value, to: unit)
        return rounded - value
    }
}

/// Una propuesta de «Págate primero» lista para mostrar.
struct PayYourselfFirstOffer: Identifiable, Equatable {
    let id = UUID()
    let userId: UUID
    let goal: SavingsGoal
    let amount: Decimal
    let income: Decimal
}

@MainActor
final class SavingsAutomation: ObservableObject {
    static let shared = SavingsAutomation()

    static let payYourselfFirstKey = "monavi.payYourselfFirst"
    static let roundUpKey = "monavi.roundUp.enabled"
    static let roundUpGoalKey = "monavi.roundUp.goalId"
    private static func pendingKey(_ userId: UUID) -> String { "monavi.roundUp.pending.\(userId.uuidString)" }

    @Published var offer: PayYourselfFirstOffer?

    private init() {}

    static var isPayYourselfFirstOn: Bool {
        UserDefaults.standard.object(forKey: payYourselfFirstKey) as? Bool ?? true
    }

    static var isRoundUpOn: Bool { UserDefaults.standard.bool(forKey: roundUpKey) }

    /// Cuenta reiniciada: lo juntado y la meta elegida eran de lo viejo.
    static func clearLocal(userId: UUID) {
        UserDefaults.standard.removeObject(forKey: pendingKey(userId))
        UserDefaults.standard.removeObject(forKey: roundUpGoalKey)
    }

    static func pendingRoundUp(userId: UUID) -> Decimal {
        UserDefaults.standard.string(forKey: pendingKey(userId)).flatMap { Decimal(string: $0) } ?? 0
    }

    private static func setPendingRoundUp(_ value: Decimal, userId: UUID) {
        UserDefaults.standard.set(NSDecimalNumber(decimal: value).stringValue, forKey: pendingKey(userId))
    }

    /// Lo llama TransactionsRepository después de guardar un movimiento.
    func didAdd(_ transaction: NewTransaction, id: UUID) {
        switch transaction.movementType {
        case .ingreso where transaction.amount > 0:
            Task {
                // Ingreso extra (no es de los fijos): consejo de qué hacer
                // con él en vez del 10 % de «Págate primero» (1.1.7).
                if await ExtraIncomeAdvisor.shared.offerIfExtra(transactionId: id, transaction: transaction) { return }
                guard Self.isPayYourselfFirstOn,
                      let amount = SavingsAutomationMath.payYourselfFirstAmount(income: transaction.amount) else { return }
                await prepareOffer(userId: transaction.userId, amount: amount, income: transaction.amount)
            }
        case .gasto where Self.isRoundUpOn:
            let difference = SavingsAutomationMath.roundUpDifference(expense: transaction.amount)
            guard difference > 0 else { return }
            let pending = Self.pendingRoundUp(userId: transaction.userId) + difference
            Self.setPendingRoundUp(pending, userId: transaction.userId)
            if pending >= SavingsAutomationMath.roundUpFlushAmount {
                Task { await flushRoundUp(userId: transaction.userId) }
            }
        default:
            break
        }
    }

    /// A qué meta va el ahorro: el fondo de emergencia si lo hay; si no, la
    /// próxima meta sin cumplir.
    static func suggestedGoal(in goals: [SavingsGoal], userId: UUID) -> SavingsGoal? {
        if let emergency = EmergencyFund.goal(in: goals, userId: userId), !emergency.isAchieved {
            return emergency
        }
        return goals.filter { !$0.isAchieved }.min { $0.targetDateValue < $1.targetDateValue }
    }

    private func prepareOffer(userId: UUID, amount: Decimal, income: Decimal) async {
        var amount = amount
        if let level = AutoSavingsPlanner.chosenLevel {
            // Eligió cuánto apartar en «Ahorro automático»: se respeta.
            guard let chosen = SavingsAutomationMath.payYourselfFirstAmount(income: income, share: level.share) else { return }
            amount = chosen
        } else if let snapshot = try? await FinancialHealthLoader.load(userId: userId).snapshot {
            // Lo que le cabe: si le queda poco libre o primero van sus deudas,
            // se propone menos (o nada) en vez del 10 % de siempre.
            let share = GoalPlanner.payYourselfFirstShare(snapshot)
            guard let fitting = SavingsAutomationMath.payYourselfFirstAmount(income: income, share: share) else { return }
            amount = fitting
        }
        let viewModel = SavingsGoalsViewModel()
        await viewModel.refresh(userId: userId)
        guard let goal = Self.suggestedGoal(in: viewModel.goals, userId: userId) else { return }
        // Que la hoja del ingreso termine de cerrarse antes de preguntar.
        try? await Task.sleep(nanoseconds: 700_000_000)
        offer = PayYourselfFirstOffer(userId: userId, goal: goal, amount: amount, income: income)
    }

    /// «Apartar»: un toque y queda en la meta.
    func accept(_ offer: PayYourselfFirstOffer) async {
        self.offer = nil
        let viewModel = SavingsGoalsViewModel()
        await viewModel.refresh(userId: offer.userId)
        let goal = viewModel.goals.first { $0.id == offer.goal.id } ?? offer.goal
        do {
            try await viewModel.contribute(to: goal, amount: offer.amount, userId: offer.userId)
            // Si con esto no llegó a la meta, igual se celebra el hábito.
            if CelebrationCenter.shared.event == nil {
                CelebrationCenter.shared.celebrate(CelebrationEvent(
                    emoji: "💪",
                    title: L("¡Te pagaste primero!"),
                    message: L("Apartaste %@ para «%@» antes de gastar. Así se construye el ahorro.", offer.amount.formatted(.appCurrency), goal.name)
                ))
            }
        } catch {
            // Sin conexión o error: no se pierde nada, solo no se aparta.
        }
    }

    func decline() {
        offer = nil
    }

    func neverAskAgain() {
        offer = nil
        UserDefaults.standard.set(false, forKey: Self.payYourselfFirstKey)
    }

    /// Aporta lo juntado del redondeo a su meta (o a la sugerida).
    func flushRoundUp(userId: UUID) async {
        let pending = Self.pendingRoundUp(userId: userId)
        guard pending > 0 else { return }
        let viewModel = SavingsGoalsViewModel()
        await viewModel.refresh(userId: userId)
        let chosen = UserDefaults.standard.string(forKey: Self.roundUpGoalKey).flatMap(UUID.init(uuidString:))
        guard let goal = viewModel.goals.first(where: { $0.id == chosen })
                ?? Self.suggestedGoal(in: viewModel.goals, userId: userId) else { return }
        // Se descuenta antes de aportar para no aportar dos veces si llegan
        // dos gastos seguidos.
        Self.setPendingRoundUp(0, userId: userId)
        do {
            try await viewModel.contribute(to: goal, amount: pending, userId: userId)
        } catch {
            Self.setPendingRoundUp(Self.pendingRoundUp(userId: userId) + pending, userId: userId)
        }
    }
}
