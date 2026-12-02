import Foundation

/// Lo que necesita el presupuesto recomendado (1.1.2) y sus consejos: el
/// ingreso del mes, los pagos fijos por categoría y los mínimos de deudas.
/// El ingreso que la persona confirmó en «Presupuesto recomendado» manda
/// sobre el calculado (se guarda en este iPhone, por cuenta).
struct BudgetPlanContext: Equatable {
    var income: Decimal
    var fixedByCategory: [String: Decimal]
    var debtMinimums: Decimal
    /// Deudas sin pago mínimo anotado (se estima en 3% del saldo).
    var debtsWithoutMinimum: Int = 0

    static let empty = BudgetPlanContext(income: 0, fixedByCategory: [:], debtMinimums: 0)

    private static func incomeKey(_ userId: UUID) -> String { "monavi.budgetPlanIncome.\(userId.uuidString)" }

    /// Guarda el ingreso que la persona confirmó.
    static func saveIncome(_ income: Decimal, userId: UUID) {
        UserDefaults.standard.set(NSDecimalNumber(decimal: income).stringValue, forKey: incomeKey(userId))
    }

    static func savedIncome(userId: UUID) -> Decimal? {
        UserDefaults.standard.string(forKey: incomeKey(userId)).flatMap { Decimal(string: $0) }
    }

    /// - Parameter preferSaved: false para recalcular el ingreso aunque haya
    ///   uno guardado (la pantalla del recomendado lo muestra para corregirlo).
    @MainActor
    static func load(userId: UUID, preferSaved: Bool = true) async -> BudgetPlanContext {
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
        let computed = fixedIncome > 0 ? fixedIncome : realIncome
        let saved = preferSaved ? savedIncome(userId: userId) : nil

        var fixed: [String: Decimal] = [:]
        // Solo gastos: inversiones y transferencias no se presupuestan, y los
        // pagos de tarjetas ya van en los mínimos de deudas.
        for item in recurring where item.movementType == .gasto {
            let key = item.category ?? TransactionCategory.other.rawValue
            fixed[key, default: 0] += FinancialHealthInputs.monthly(item)
        }
        let activeDebts = debts.filter { $0.status != .paidOff && $0.balance > 0 }
        let minimums = activeDebts.reduce(Decimal(0)) { $0 + $1.estimatedMinimum }
        return BudgetPlanContext(
            income: (saved ?? 0) > 0 ? saved! : computed,
            fixedByCategory: fixed,
            debtMinimums: minimums,
            debtsWithoutMinimum: activeDebts.filter { ($0.minimumPayment ?? 0) <= 0 }.count
        )
    }
}
