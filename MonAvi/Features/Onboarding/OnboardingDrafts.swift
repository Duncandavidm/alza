import Foundation

/// Otra cuenta ademas de la principal (otro banco, efectivo, ahorros):
/// el paso de cuentas deja agregar varias.
struct AccountDraft: Identifiable {
    let id = UUID()
    var name: String = ""
    var balanceText: String = ""
    var type: AccountType = .cash

    /// Tipos que se ofrecen al empezar.
    static let types: [AccountType] = [.checking, .cash, .savings]
}

/// Cuenta fija comun (luz, alquiler, agua...) que el usuario activa y le
/// pone monto/dia si aplica a su caso.
struct CommonBillDraft: Identifiable {
    let id = UUID()
    var name: String
    var category: TransactionCategory
    var isEnabled: Bool = false
    var amountText: String = ""
    var dayOfMonth: Int = 1

    static func defaults() -> [CommonBillDraft] {
        [
            CommonBillDraft(name: L("Luz"), category: .utilities),
            CommonBillDraft(name: L("Alquiler / Renta"), category: .housing),
            CommonBillDraft(name: L("Agua"), category: .utilities),
            CommonBillDraft(name: L("Teléfono"), category: .utilities),
            CommonBillDraft(name: "Internet", category: .utilities),
        ]
    }
}

/// Item de lista abierta: suscripciones (streaming, gym...) u otras cuentas
/// fijas (colegio, mesada...) que el usuario agrega el mismo.
struct CustomFixedItemDraft: Identifiable {
    let id = UUID()
    var name: String = ""
    var amountText: String = ""
    var dayOfMonth: Int = 1
}

/// Deuda que el usuario agrega en el paso de deudas (tarjetas de credito,
/// prestamos, sobregiros).
struct DebtDraft: Identifiable {
    let id = UUID()
    var creditor: String = ""
    var balanceText: String = ""
    /// Cupo total, solo para tarjetas de credito: con esto se calcula
    /// cuanto del cupo se esta usando (salud financiera).
    var creditLimitText: String = ""
    /// Dia del mes en que vence el pago ("" = no lo sabe).
    var paymentDayText: String = ""
    var interestRateText: String = ""
    /// La tasa se escribe como la da el banco: al año (lo normal) o al mes.
    var interestPeriod: InterestPeriod = .annual
    var minimumPaymentText: String = ""
    var isOverdue: Bool = false
}

/// Un presupuesto mensual por categoria ("" = sin presupuesto ahi).
struct BudgetDraft: Identifiable {
    let id = UUID()
    /// Nombre de la categoria: se puede cambiar. Si no coincide con una
    /// categoria fija, al guardar se crea como categoria propia.
    var name: String
    var emoji: String
    var limitText: String = ""

    init(category: TransactionCategory) {
        // En el idioma de la app (1.1.2); al guardar se usa el rawValue.
        name = category.displayName
        emoji = category.emoji
    }

    init(customName: String = "", emoji: String = "🏷️") {
        name = customName
        self.emoji = emoji
    }

    var trimmedName: String { String(name.trimmingCharacters(in: .whitespacesAndNewlines).prefix(40)) }

    /// La categoria fija con ese nombre, o nil si es propia.
    var builtIn: TransactionCategory? {
        TransactionCategory(rawValue: trimmedName)
            ?? TransactionCategory.allCases.first { $0.displayName.caseInsensitiveCompare(trimmedName) == .orderedSame }
    }

    /// Las categorias donde mas se suele gastar dia a dia.
    static func defaults() -> [BudgetDraft] {
        [.food, .groceries, .transport, .goingOut, .shopping, .entertainment].map { BudgetDraft(category: $0) }
    }

    /// Categorias fijas de gasto que se pueden agregar al presupuesto.
    static let addable: [TransactionCategory] = [
        .food, .groceries, .transport, .goingOut, .shopping, .entertainment, .housing, .utilities,
        .clothing, .subscriptions, .health, .education, .pets, .gifts, .travel, .other,
    ]
}

/// Una meta de texto libre (corto o largo plazo), ej. "liquidar las
/// tarjetas de credito".
struct GoalDraft: Identifiable {
    let id = UUID()
    var text: String = ""
    /// Cuánto dinero necesita para esa meta (1.1.5). Con monto, la meta
    /// se crea en Metas de ahorro y la app orienta hacia ella.
    var amountText: String = ""
}

/// "¿Cada cuánto te pagan?" en el paso de ingreso fijo del onboarding.
/// Quincenal se guarda como dos recurrentes mensuales (ver
/// OnboardingViewModel.fixedIncomeRecurrences).
enum PayFrequency: String, CaseIterable, Identifiable {
    case monthly
    case biweekly
    case weekly
    case daily

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .monthly: return L("Mensual")
        case .biweekly: return L("Quincenal")
        case .weekly: return L("Semanal")
        case .daily: return L("Diario")
        }
    }

    var amountPlaceholder: String {
        switch self {
        case .monthly: return L("¿Cuánto te pagan al mes?")
        case .biweekly: return L("¿Cuánto te pagan cada quincena?")
        case .weekly: return L("¿Cuánto te pagan cada semana?")
        case .daily: return L("¿Cuánto ganas por día, más o menos?")
        }
    }
}
