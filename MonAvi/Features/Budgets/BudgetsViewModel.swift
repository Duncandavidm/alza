import Foundation
import Supabase
import WidgetKit

@MainActor
final class BudgetsViewModel: ObservableObject {
    @Published private(set) var progresses: [BudgetProgress] = []
    @Published private(set) var isLoading = false
    @Published var errorMessage: String?
    /// Ingreso, pagos fijos y mínimos de deudas para el presupuesto
    /// recomendado y sus consejos (1.1.2).
    @Published var plan: BudgetPlanContext = .empty

    func loadPlan(userId: UUID) async {
        plan = await BudgetPlanContext.load(userId: userId)
    }

    private let supabase = SupabaseManager.shared.client

    func refresh(userId: UUID) async {
        isLoading = true
        defer { isLoading = false }

        do {
            // Propios y los que comparte la pareja (RLS, 0106).
            let loaded: [Budget] = try await supabase
                .from("budgets")
                .select()
                .order("created_at", ascending: true)
                .execute()
                .value
            let budgets = loaded.filter { $0.userId == userId } + loaded.filter { $0.userId != userId }

            var results: [BudgetProgress] = []
            for budget in budgets {
                results.append(BudgetProgress(budget: budget, spent: try await spent(for: budget, userId: userId)))
            }
            progresses = results
            publishWidgetSnapshot()
        } catch {
            errorMessage = L("No se pudieron cargar tus presupuestos: %@", "\(error.localizedDescription)")
        }
    }

    /// Le pasa al widget de pantalla de inicio lo que necesita para
    /// pintarse, via el App Group compartido, y le avisa a WidgetKit que
    /// hay datos nuevos para que se redibuje ya mismo (sin esto se
    /// quedaria con el snapshot viejo hasta su proximo refresh por
    /// timeline, que puede tardar).
    private func publishWidgetSnapshot() {
        let items = progresses.enumerated().map { index, progress in
            BudgetWidgetSnapshot.Item(
                category: progress.budget.category,
                emoji: CategoryDisplay.emoji(for: progress.budget.category) ?? "🛍️",
                colorHex: BudgetColorPalette.color(for: progress.budget, index: index).hexString,
                spent: NSDecimalNumber(decimal: progress.spent).doubleValue,
                limitAmount: NSDecimalNumber(decimal: progress.budget.limitAmount).doubleValue,
                ratio: progress.ratio
            )
        }
        BudgetWidgetSnapshot(items: items, updatedAt: Date()).save()
        WidgetCenter.shared.reloadAllTimelines()
    }

    private func spent(for budget: Budget, userId: UUID) async throws -> Decimal {
        let range = budget.period.currentRange(containing: Date())

        // Compartido: cuenta lo de los dos (lo propio + lo que la pareja
        // anota en cuentas compartidas, que es lo que la base deja ver).
        var query = supabase
            .from("transactions")
            .select()
        if !budget.isShared {
            query = query.eq("user_id", value: userId)
        }
        let rows: [FinanceTransaction] = try await query
            .eq("category", value: budget.category)
            .gte("occurred_at", value: range.start)
            .lt("occurred_at", value: range.end)
            .execute()
            .value

        return rows
            .filter { $0.amount < 0 }
            .reduce(Decimal(0)) { $0 + abs($1.amount) }
    }

    /// Los primeros 10 dias del mes, una sola vez: si el mes pasado quedo
    /// dentro de TODOS sus presupuestos mensuales, fiesta.
    func celebrateLastMonthIfWithinBudget(userId: UUID, now: Date = Date()) async {
        let calendar = Calendar.current
        guard calendar.component(.day, from: now) <= 10,
              let thisMonth = calendar.dateInterval(of: .month, for: now),
              let lastMonthDay = calendar.date(byAdding: .day, value: -1, to: thisMonth.start),
              let lastMonth = calendar.dateInterval(of: .month, for: lastMonthDay)
        else { return }
        let parts = calendar.dateComponents([.year, .month], from: lastMonth.start)
        let key = "monavi.celebrated.budgetMonth.\(parts.year ?? 0)-\(parts.month ?? 0)"
        guard !UserDefaults.standard.bool(forKey: key) else { return }

        // Solo los presupuestos mensuales que ya existian todo el mes pasado.
        let budgets = progresses.map(\.budget).filter { $0.userId == userId && !$0.isShared && $0.period == .monthly && $0.createdAt <= lastMonth.start }
        guard !budgets.isEmpty else { return }
        do {
            let rows: [FinanceTransaction] = try await supabase
                .from("transactions")
                .select()
                .eq("user_id", value: userId)
                .gte("occurred_at", value: lastMonth.start)
                .lt("occurred_at", value: lastMonth.end)
                .execute()
                .value
            let allWithin = budgets.allSatisfy { budget in
                let spent = rows
                    .filter { $0.amount < 0 && $0.category == budget.category }
                    .reduce(Decimal(0)) { $0 + abs($1.amount) }
                return spent <= budget.limitAmount
            }
            UserDefaults.standard.set(true, forKey: key)
            guard allWithin else { return }
            let monthName = lastMonth.start.formatted(.dateTime.month(.wide).locale(Locale.monavi))
            CelebrationCenter.shared.celebrate(CelebrationEvent(
                emoji: "🎯",
                title: L("¡Mes cumplido!"),
                message: L("Cerraste %@ dentro de todos tus presupuestos. ¡Así se hace!", monthName)
            ))
            ReviewPrompter.happyMoment(.budgetMonth)
        } catch {
            // Sin conexion: se intenta en la proxima apertura.
        }
    }

    func addBudget(_ new: NewBudget) async throws {
        let created: Budget = try await supabase
            .from("budgets")
            .insert(new)
            .select()
            .single()
            .execute()
            .value
        progresses.append(BudgetProgress(budget: created, spent: 0))
        publishWidgetSnapshot()
    }

    func deleteBudget(_ budget: Budget) async throws {
        try await supabase.from("budgets").delete().eq("id", value: budget.id).execute()
        progresses.removeAll { $0.id == budget.id }
        publishWidgetSnapshot()
    }

    /// Edita limite y/o color desde BudgetDetailSheet — category/period no
    /// se tocan ahi (cambiarlos de verdad seria crear otro presupuesto).
    func updateBudget(_ budget: Budget, limitAmount: Decimal, color: String?) async throws {
        let updated: Budget = try await supabase
            .from("budgets")
            .update(BudgetUpdate(limitAmount: limitAmount, color: color))
            .eq("id", value: budget.id)
            .select()
            .single()
            .execute()
            .value

        if let index = progresses.firstIndex(where: { $0.id == budget.id }) {
            progresses[index] = BudgetProgress(budget: updated, spent: progresses[index].spent)
        }
        publishWidgetSnapshot()
    }

    /// Promedio de gasto de los ultimos 3 meses ya cerrados (sin contar el
    /// mes en curso, que todavia esta incompleto) — el "prom. $X/mes" que
    /// se muestra en BudgetDetailSheet.
    func averageMonthlySpent(for budget: Budget, userId: UUID) async throws -> Decimal {
        let calendar = Calendar.current
        let startOfThisMonth = calendar.dateInterval(of: .month, for: Date())?.start ?? Date()
        guard let start = calendar.date(byAdding: .month, value: -3, to: startOfThisMonth) else {
            return 0
        }

        let rows: [FinanceTransaction] = try await supabase
            .from("transactions")
            .select()
            .eq("user_id", value: userId)
            .eq("category", value: budget.category)
            .gte("occurred_at", value: start)
            .lt("occurred_at", value: startOfThisMonth)
            .execute()
            .value

        let total = rows
            .filter { $0.amount < 0 }
            .reduce(Decimal(0)) { $0 + abs($1.amount) }

        return total / 3
    }
}
