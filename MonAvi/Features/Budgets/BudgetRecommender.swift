import Foundation

/// Presupuesto recomendado (1.1.2) con el reparto 60/10/10/10/10 (la misma
/// base del Método MonAvi), sobre el ingreso neto del mes:
///   - Gastos básicos, máximo 60 %: Vivienda 30, Supermercado 12,
///     Servicios 7, Transporte 7, Salud 4 (y los pagos mínimos de deudas).
///   - Lujos 10 %: Comida fuera 3, Salir 2, Compras 1, Ropa 1,
///     Entretenimiento 1, Suscripciones 1, Viajes 0.5, Regalos 0.5.
///   - Formación 10 %: Educación (cursos, libros).
///   - Ahorro 10 % e Inversión 10 %.
/// Ajustes: los pagos fijos reales (alquiler, servicios…) reemplazan el
/// porcentaje de su categoría. Si los básicos pasan del 60 %, se recortan en
/// orden lujos, inversión, formación y, al final, el ahorro, que se queda en
/// al menos un 5 % mientras alcance («mejor un 5 % que se cumple que un 20 %
/// que no»). Si los básicos quedan por debajo del 60 %, lo que sobra va al
/// ahorro. Lógica pura (sin red ni vistas).
enum BudgetRecommender {
    enum Group: Int, CaseIterable, Identifiable {
        case basics, luxuries, education, savings
        var id: Int { rawValue }

        var title: String {
            switch self {
            case .basics: return L("Gastos básicos")
            case .luxuries: return L("Lujos")
            case .education: return L("Formación")
            case .savings: return L("Ahorro e inversión")
            }
        }

        var detail: String {
            switch self {
            case .basics: return L("Vivienda, súper, servicios, transporte, salud y pagos de deudas. Lo ideal: máximo el 60 % de lo que te entra.")
            case .luxuries: return L("Comer fuera, salir, ropa, compras y entretenimiento.")
            case .education: return L("Cursos, libros y todo lo que te haga crecer.")
            case .savings: return L("Apártalo apenas te paguen, antes de gastar.")
            }
        }
    }

    struct Line: Identifiable, Hashable {
        /// rawValue de la categoría, o "_savings" / "_invest" / "_debts".
        let id: String
        let group: Group
        var amount: Decimal
        /// Sale de un pago fijo o de los mínimos de deudas (no del porcentaje).
        let isFixed: Bool

        /// Solo las categorías se vuelven presupuestos; ahorro, inversión y
        /// pagos de deudas son metas.
        var isBudget: Bool { !id.hasPrefix("_") }
        var category: TransactionCategory? { TransactionCategory(rawValue: id) }

        var label: String {
            switch id {
            case "_savings": return L("Ahorro")
            case "_invest": return L("Inversión")
            case "_debts": return L("Pagos mínimos de deudas")
            default: return category?.displayName ?? id
            }
        }

        var emoji: String {
            switch id {
            case "_savings": return "🐷"
            case "_invest": return "📈"
            case "_debts": return "💳"
            default: return category?.emoji ?? "🏷️"
            }
        }
    }

    struct Recommendation {
        let income: Decimal
        let lines: [Line]
        /// Aviso cuando el plan se tuvo que ajustar.
        let note: String?

        func total(_ group: Group) -> Decimal {
            lines.filter { $0.group == group }.reduce(0) { $0 + $1.amount }
        }
    }

    /// Porcentajes exactos (en milésimas, sin pasar por Double).
    private static func perMille(_ value: Int) -> Decimal { Decimal(value) / 1000 }
    static func perMilleValue(_ value: Int) -> Decimal { perMille(value) }

    static let basicsShares: [(TransactionCategory, Decimal)] = [
        (.housing, perMille(300)), (.groceries, perMille(120)), (.utilities, perMille(70)),
        (.transport, perMille(70)), (.health, perMille(40)),
    ]
    static let luxuriesShares: [(TransactionCategory, Decimal)] = [
        (.food, perMille(30)), (.goingOut, perMille(20)), (.shopping, perMille(10)), (.clothing, perMille(10)),
        (.entertainment, perMille(10)), (.subscriptions, perMille(10)), (.travel, perMille(5)), (.gifts, perMille(5)),
    ]
    static let educationShare: Decimal = perMille(100)
    static let savingsShare: Decimal = perMille(100)
    static let investShare: Decimal = perMille(100)
    /// Lo mínimo que se intenta apartar aunque los básicos sean altos.
    static let savingsFloorShare: Decimal = perMille(50)

    /// Pagos fijos que no son gasto del mes (no se presupuestan).
    static let notBudgeted: Set<String> = [
        TransactionCategory.income.rawValue, TransactionCategory.transfers.rawValue,
        TransactionCategory.savings.rawValue, TransactionCategory.suppliers.rawValue,
    ]

    /// - Parameters:
    ///   - income: lo que entra al mes (neto).
    ///   - fixedByCategory: pagos fijos al mes por categoría (alquiler en
    ///     "Vivienda", luz y agua en "Servicios"…).
    ///   - debtMinimums: suma de los pagos mínimos de tarjetas y préstamos.
    static func recommend(
        income: Decimal,
        fixedByCategory: [String: Decimal] = [:],
        debtMinimums: Decimal = 0,
        wholeUnit: Decimal = 5
    ) -> Recommendation {
        guard income > 0 else { return Recommendation(income: 0, lines: [], note: nil) }
        func nice(_ value: Decimal) -> Decimal {
            guard value > 0 else { return 0 }
            return (value / wholeUnit).roundedTo(0) * wholeUnit
        }
        func floorToUnit(_ value: Decimal) -> Decimal {
            guard value > 0 else { return 0 }
            var units = value / wholeUnit
            var result = Decimal()
            NSDecimalRound(&result, &units, 0, .down)
            return result * wholeUnit
        }
        let fixed = fixedByCategory.filter { $0.value > 0 && !notBudgeted.contains($0.key) }
        let educationKey = TransactionCategory.education.rawValue
        let basicsKeys = Set(basicsShares.map(\.0.rawValue))
        let luxuryKeys = Set(luxuriesShares.map(\.0.rawValue))

        // 1. Gastos básicos: el pago fijo real o el porcentaje.
        var basics: [Line] = basicsShares.map { category, share in
            if let amount = fixed[category.rawValue] {
                return Line(id: category.rawValue, group: .basics, amount: amount.roundedTo(2), isFixed: true)
            }
            return Line(id: category.rawValue, group: .basics, amount: nice(income * share), isFixed: false)
        }
        // Pagos fijos de otras categorías (Mascotas, Otro, propias): van al
        // grupo que les toca; si no se sabe, a los básicos.
        var extraLuxuries: [Line] = []
        var educationLines: [Line] = []
        if let amount = fixed[educationKey] {
            educationLines.append(Line(id: educationKey, group: .education, amount: amount.roundedTo(2), isFixed: true))
        }
        for (key, amount) in fixed.sorted(by: { $0.key < $1.key })
        where !basicsKeys.contains(key) && !luxuryKeys.contains(key) && key != educationKey {
            // Sin grupo (una categoría propia de ahorro o inversión): no es gasto.
            guard let keyGroup = group(forCategory: key) else { continue }
            switch keyGroup {
            case .luxuries:
                extraLuxuries.append(Line(id: key, group: .luxuries, amount: amount.roundedTo(2), isFixed: true))
            case .education:
                educationLines.append(Line(id: key, group: .education, amount: amount.roundedTo(2), isFixed: true))
            case .basics, .savings:
                basics.append(Line(id: key, group: .basics, amount: amount.roundedTo(2), isFixed: true))
            }
        }
        // Los pagos mínimos de deudas son parte de los básicos.
        if debtMinimums > 0 {
            basics.append(Line(id: "_debts", group: .basics, amount: debtMinimums.roundedTo(2), isFixed: true))
        }
        let basicsTotal = basics.reduce(Decimal(0)) { $0 + $1.amount }

        // 2. Lujos: los gustos fijos (una suscripción) cuentan dentro del 10 %;
        // lo que queda se reparte entre los demás.
        var fixedLuxuries = extraLuxuries.reduce(Decimal(0)) { $0 + $1.amount }
        var flexibleDefault = Decimal(0)
        for (category, share) in luxuriesShares {
            if let amount = fixed[category.rawValue] {
                fixedLuxuries += amount.roundedTo(2)
            } else {
                flexibleDefault += nice(income * share)
            }
        }
        let luxuriesDefault = nice(income * luxuriesShares.reduce(Decimal(0)) { $0 + $1.1 })
        var luxuries = max(min(flexibleDefault, luxuriesDefault - fixedLuxuries), 0)

        // Formación: si ya paga algo fijo, cuenta dentro del 10 %.
        let educationFixed = educationLines.reduce(Decimal(0)) { $0 + $1.amount }
        var education = fixed[educationKey] != nil ? 0 : max(nice(income * educationShare) - educationFixed, 0)
        var invest = nice(income * investShare)
        var savings = nice(income * savingsShare)
        let savingsFloor = nice(income * savingsFloorShare)

        // 3. Si no alcanza, se recorta en orden: lujos, inversión, formación
        // (lo que no es pago fijo) y el ahorro, primero hasta el 5 %.
        var room = income - basicsTotal - fixedLuxuries - educationFixed - luxuries - education - invest - savings
        func cut(_ value: inout Decimal, downTo floor: Decimal = 0) {
            guard room < 0, value > floor else { return }
            let amount = min(value - floor, -room)
            value -= amount
            room += amount
        }
        cut(&luxuries)
        cut(&invest)
        cut(&education)
        cut(&savings, downTo: savingsFloor)
        cut(&savings)
        let overspent = room < 0
        invest = floorToUnit(invest)
        education = floorToUnit(education)

        // 4. Lujos por categoría: los fijos con su monto real; los demás,
        // proporcionales a lo que quedó (sin pasarse).
        let scale: Decimal = flexibleDefault > 0 ? luxuries / flexibleDefault : 0
        let flexibleShares = luxuriesShares.filter { fixed[$0.0.rawValue] == nil }
        var flexibleAmounts: [TransactionCategory: Decimal] = [:]
        for (category, share) in flexibleShares {
            flexibleAmounts[category] = scale >= 1 ? nice(income * share) : floorToUnit(income * share * scale)
        }
        // Lo que se perdió al redondear hacia abajo se reparte de a una unidad
        // entre las que quedaron más lejos de su parte.
        var remainder = luxuries - flexibleAmounts.values.reduce(Decimal(0), +)
        func gap(_ item: (TransactionCategory, Decimal)) -> Decimal {
            let target: Decimal = income * item.1 * scale
            return target - (flexibleAmounts[item.0] ?? 0)
        }
        while remainder >= wholeUnit,
              let neediest = flexibleShares.max(by: { gap($0) < gap($1) }) {
            flexibleAmounts[neediest.0, default: 0] += wholeUnit
            remainder -= wholeUnit
        }
        var luxuryLines: [Line] = luxuriesShares.map { category, _ in
            if let amount = fixed[category.rawValue] {
                return Line(id: category.rawValue, group: .luxuries, amount: amount.roundedTo(2), isFixed: true)
            }
            return Line(id: category.rawValue, group: .luxuries, amount: flexibleAmounts[category] ?? 0, isFixed: false)
        }
        // Las de $0 se quedan: así se ve que existen y se les puede poner
        // algo si alcanza (1.1.3).
        luxuryLines += extraLuxuries
        let luxuriesTotal = luxuryLines.reduce(Decimal(0)) { $0 + $1.amount }

        // Formación siempre aparece (aunque este mes quede en $0).
        if fixed[educationKey] == nil {
            educationLines.insert(Line(id: educationKey, group: .education, amount: education, isFixed: false), at: 0)
        }
        let educationTotal = educationLines.reduce(Decimal(0)) { $0 + $1.amount }

        // 5. Lo que sobra (básicos bajo el 60 %, redondeos) va al ahorro.
        let leftover = income - basicsTotal - luxuriesTotal - educationTotal - invest - savings
        if leftover > 0 { savings += floorToUnit(leftover) }

        var note: String?
        if overspent {
            note = L("Tus pagos fijos, gastos básicos y deudas pasan de lo que te entra. Revisa si puedes bajar algún pago fijo o anotar algún ingreso que falte.")
        } else if basicsTotal > income * perMille(600) {
            note = L("Tus gastos básicos se llevan el %@ de tus ingresos (lo ideal es máximo el 60 %%); por eso lo demás queda más bajo.", percentText(basicsTotal / income))
        }

        var lines = basics + luxuryLines + educationLines
        // El ahorro también aparece siempre: lo que se baje de otro va aquí.
        lines.append(Line(id: "_savings", group: .savings, amount: savings, isFixed: false))
        if invest > 0 { lines.append(Line(id: "_invest", group: .savings, amount: invest, isFixed: false)) }
        return Recommendation(income: income, lines: lines, note: note)
    }

    static func percentText(_ ratio: Decimal) -> String {
        "\(Int((NSDecimalNumber(decimal: ratio).doubleValue * 100).rounded()))%"
    }
}

// MARK: - En qué grupo del reparto entra cada categoría

extension BudgetRecommender {
    /// Supervivencia (máximo 60 %): casa, coche y transporte, comida del
    /// súper, servicios (luz, agua, internet), salud y seguros, mascotas.
    /// «Otro» también: casi siempre son pagos (teléfono, colegio, cuotas).
    static let basicsCategories: Set<TransactionCategory> = [
        .housing, .groceries, .utilities, .transport, .health, .pets, .other,
    ]
    /// Lujos (10 %): restaurantes, salidas, cine y ocio, ropa, compras,
    /// viajes, regalos y los gastos hormiga (suscripciones).
    static let luxuriesCategories: Set<TransactionCategory> = [
        .food, .goingOut, .entertainment, .clothing, .shopping, .travel, .gifts, .subscriptions,
    ]

    private static let basicsWords = [
        "alquiler", "renta", "hipoteca", "casa", "hogar", "luz", "agua", "internet", "telefono",
        "celular", "seguro", "colegio", "escuela", "guarderia", "medic", "farmacia", "doctor", "hospital",
        "gasolina", "combustible", "autobus", "metro", "taxi", "pasaje", "peaje", "estacionamiento", "parking",
        "deuda", "prestamo", "cuota", "mascota", "perro", "gato", "veterin", "condominio", "mantenimiento",
        "donacion", "iglesia", "diezmo", "bebe", "panal", "mortgage", "insurance", "school",
        "pharmacy", "fuel", "loan",
    ]
    private static let educationWords = [
        "curso", "libro", "clase", "idioma", "formacion", "capacitacion", "diplomado",
        "maestria", "universidad", "certificacion", "course", "book", "class", "tuition", "training",
    ]
    private static let savingsWords = ["ahorro", "inversion", "invertir", "saving", "invest", "fondo"]

    /// El grupo de una categoría (fija o propia). nil para lo que no es un
    /// gasto del mes (ingresos, ahorro, proveedores, transferencias).
    static func group(forCategory key: String) -> Group? {
        if let category = TransactionCategory(rawValue: key) {
            if basicsCategories.contains(category) { return .basics }
            if luxuriesCategories.contains(category) { return .luxuries }
            if category == .education { return .education }
            return nil
        }
        // Categoría propia: por las palabras de su nombre; si no se sabe, lujo.
        // Se compara el comienzo de cada palabra («facebook» no es «book»).
        let words = key.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: nil)
            .lowercased()
            .split(whereSeparator: { !$0.isLetter })
            .map(String.init)
        func has(_ list: [String]) -> Bool { words.contains { word in list.contains { word.hasPrefix($0) } } }
        if has(savingsWords) { return nil }
        if has(educationWords) { return .education }
        if has(basicsWords) { return .basics }
        return .luxuries
    }

    /// Lo máximo recomendado para un grupo cada mes.
    static func cap(for group: Group, income: Decimal) -> Decimal {
        switch group {
        case .basics: return income * perMille(600)
        case .luxuries: return income * luxuriesShares.reduce(Decimal(0)) { $0 + $1.1 }
        case .education: return income * educationShare
        case .savings: return income * (savingsShare + investShare)
        }
    }

    static func capPercent(for group: Group) -> String {
        switch group {
        case .basics: return "60%"
        case .luxuries, .education: return "10%"
        case .savings: return "20%"
        }
    }
}

// MARK: - Consejos al crear o cambiar un presupuesto

/// Al subir un presupuesto, si el grupo pasa de lo recomendado, sugiere
/// bajar otro del mismo grupo; al bajarlo, impulsa a mandar la diferencia al
/// ahorro. Nunca obliga: la persona guarda lo que quiera.
struct BudgetAdvice: Equatable {
    enum Tone: Equatable { case good, caution, save }
    let tone: Tone
    let message: String
    /// Otro presupuesto del mismo grupo que conviene bajar, y cuánto (en su periodo).
    let lowerBudgetId: UUID?
    let lowerBy: Decimal
}

enum BudgetAdvisor {
    static var unit: Decimal { AppCountry.current == .colombia ? 10_000 : 5 }

    static func monthly(_ amount: Decimal, period: BudgetPeriod) -> Decimal {
        period == .weekly ? (amount * 52 / 12).roundedTo(2) : amount
    }

    static func monthly(_ budget: Budget) -> Decimal {
        monthly(budget.limitAmount, period: budget.period)
    }

    /// Redondea a la unidad entera (5, o 10 000 en Colombia).
    static func round(_ value: Decimal, _ mode: NSDecimalNumber.RoundingMode) -> Decimal {
        guard value > 0 else { return 0 }
        var units = value / unit
        var result = Decimal()
        NSDecimalRound(&result, &units, 0, mode)
        return result * unit
    }

    /// Lo que ya está comprometido cada mes sin tener presupuesto: los
    /// mínimos de deudas y los pagos fijos de categorías sin presupuesto.
    static func committed(plan: BudgetPlanContext, budgetCategories: Set<String>) -> [BudgetRecommender.Group: Decimal] {
        var result: [BudgetRecommender.Group: Decimal] = [:]
        if plan.debtMinimums > 0 { result[.basics, default: 0] += plan.debtMinimums }
        for (key, amount) in plan.fixedByCategory
        where amount > 0 && !budgetCategories.contains(key) && !BudgetRecommender.notBudgeted.contains(key) {
            guard let group = BudgetRecommender.group(forCategory: key) else { continue }
            result[group, default: 0] += amount
        }
        return result
    }

    /// - Parameters:
    ///   - others: los demás presupuestos de la persona (sin el que se edita).
    ///   - oldLimit: 0 si es un presupuesto nuevo.
    static func advice(
        category: String,
        period: BudgetPeriod,
        oldLimit: Decimal,
        newLimit: Decimal,
        others: [Budget],
        plan: BudgetPlanContext
    ) -> BudgetAdvice? {
        let income = plan.income
        guard income > 0, newLimit > 0, let group = BudgetRecommender.group(forCategory: category) else { return nil }
        let newMonthly = monthly(newLimit, period: period)
        let oldMonthly = monthly(oldLimit, period: period)
        let committedByGroup = committed(plan: plan, budgetCategories: Set(others.map(\.category) + [category]))
        let sameGroup = others.filter { BudgetRecommender.group(forCategory: $0.category) == group }
        let groupTotal = sameGroup.reduce(Decimal(0)) { $0 + monthly($1) } + newMonthly + (committedByGroup[group] ?? 0)
        let cap = BudgetRecommender.cap(for: group, income: income)
        let budgeted = others
            .filter { BudgetRecommender.group(forCategory: $0.category) != nil }
            .reduce(Decimal(0)) { $0 + monthly($1) } + newMonthly
            + committedByGroup.values.reduce(Decimal(0), +)
        let toSave = income - budgeted
        let saveShare = toSave / income
        let money: (Decimal) -> String = { $0.formatted(.appCurrency) }
        let pct = BudgetRecommender.percentText

        if newMonthly > oldMonthly {
            if groupTotal > cap {
                let excess = groupTotal - cap
                // Se sugiere bajar el más grande que no sea un pago fijo (no
                // se le pide bajar el alquiler) y sin dejarlo en cero.
                let candidates = sameGroup.filter {
                    monthly($0) > unit && (plan.fixedByCategory[$0.category] ?? 0) == 0
                }
                if let biggest = candidates.max(by: { monthly($0) < monthly($1) }) {
                    let byMonthly = min(excess, monthly(biggest) - unit)
                    let inPeriod = biggest.period == .weekly ? byMonthly * 12 / 52 : byMonthly
                    let byInPeriod = min(round(inPeriod, .up), biggest.limitAmount - unit)
                    if byInPeriod > 0 {
                        return BudgetAdvice(
                            tone: .caution,
                            message: L("Con este cambio, «%@» suma %@ al mes, más del %@ recomendado (%@). Para cuidar tus finanzas, baja %@ en %@.",
                                       group.title, money(groupTotal), BudgetRecommender.capPercent(for: group), money(cap),
                                       money(byInPeriod), CategoryDisplay.label(for: biggest.category)),
                            lowerBudgetId: biggest.id,
                            lowerBy: byInPeriod
                        )
                    }
                }
                return BudgetAdvice(
                    tone: .caution,
                    message: L("Con este presupuesto, «%@» pasa del %@ recomendado (%@ al mes). Lo recomendado es mantenerlo dentro de ese límite y ahorrar la diferencia.",
                               group.title, BudgetRecommender.capPercent(for: group), money(cap)),
                    lowerBudgetId: nil,
                    lowerBy: 0
                )
            }
            if toSave < 0 {
                return BudgetAdvice(
                    tone: .caution,
                    message: L("Tus presupuestos ya suman más de lo que te entra (%@ al mes). Baja alguno para que te quede algo para ahorrar.", money(income)),
                    lowerBudgetId: nil,
                    lowerBy: 0
                )
            }
            if saveShare < BudgetRecommender.savingsShare + BudgetRecommender.investShare {
                return BudgetAdvice(
                    tone: .caution,
                    message: L("Sigues dentro de lo recomendado para «%@», pero para ahorrar e invertir te quedan %@ al mes (%@). Lo ideal es apartar el 20 %%.",
                               group.title, money(toSave), pct(saveShare)),
                    lowerBudgetId: nil,
                    lowerBy: 0
                )
            }
            return BudgetAdvice(
                tone: .good,
                message: L("Vas bien: «%@» suma %@ de %@ recomendados, y te quedan %@ al mes para ahorrar e invertir.",
                           group.title, money(groupTotal), money(cap), money(toSave)),
                lowerBudgetId: nil,
                lowerBy: 0
            )
        }
        if newMonthly < oldMonthly {
            let freed = oldMonthly - newMonthly
            return BudgetAdvice(
                tone: .save,
                message: L("Liberaste %@ al mes. Mándalos a tu ahorro apenas te paguen: así apartas %@ al mes (%@ de lo que te entra).",
                           money(freed), money(max(toSave, 0)), pct(max(saveShare, 0))),
                lowerBudgetId: nil,
                lowerBy: 0
            )
        }
        return nil
    }

    /// Cuánto conviene ponerle a una categoría nueva (al mes): el monto del
    /// presupuesto recomendado si es una categoría fija, sin pasar de lo que
    /// le queda libre a su grupo; si es propia, lo que le queda libre.
    static func recommendedMonthly(for category: String, plan: BudgetPlanContext, existing: [Budget]) -> Decimal? {
        guard plan.income > 0, let group = BudgetRecommender.group(forCategory: category) else { return nil }
        let others = existing.filter { $0.category != category }
        let committedByGroup = committed(plan: plan, budgetCategories: Set(others.map(\.category) + [category]))
        let used = others
            .filter { BudgetRecommender.group(forCategory: $0.category) == group }
            .reduce(Decimal(0)) { $0 + monthly($1) } + (committedByGroup[group] ?? 0)
        let room = round(BudgetRecommender.cap(for: group, income: plan.income) - used, .down)
        guard room > 0 else { return nil }
        if TransactionCategory(rawValue: category) != nil {
            let recommendation = BudgetRecommender.recommend(
                income: plan.income,
                fixedByCategory: plan.fixedByCategory,
                debtMinimums: plan.debtMinimums,
                wholeUnit: unit
            )
            if let line = recommendation.lines.first(where: { $0.id == category }), line.amount > 0 {
                return min(line.amount, room)
            }
        }
        return room
    }
}


// MARK: - Plan para equilibrarte (1.1.3)

/// Cuando el dinero no alcanza (o lo básico pasa del 60 %), no basta con
/// avisar: pasos concretos, con sus números, siguiendo el orden del método
/// en que se basa el reparto 60/10/10/10/10:
///   1. Conocer la foto real (anotar gastos, gastos hormiga, cifras reales).
///   2. Presupuesto: lo básico (deudas incluidas) hasta el 60 %; revisar
///      tarifas, seguros y súper.
///   3. Control: cancelar lo que no se usa y esperar 24 h antes de comprar.
///   4. Fondo de emergencia: al menos 3 meses de gastos, con el ahorro de
///      los primeros meses.
///   5. Acabar con las deudas: pagar siempre todas las cuotas, ordenarlas de
///      menor a mayor cuota (la de interés muy alto primero) y, al terminar
///      una, pasar esa cuota a la siguiente. No volver a la deuda mala.
///   6. Ahorro automático el día de cobro (10 %, o 5 % para empezar).
struct BudgetBalancePlan {
    enum Action { case debts, fixedPayments }

    struct Step: Identifiable {
        let id: Int
        let emoji: String
        let text: String
        var action: Action? = nil
    }

    /// Lo que falta al mes para cubrir lo básico, los pagos fijos y los
    /// mínimos de deudas (0 si alcanza pero está apretado).
    let gap: Decimal
    let steps: [Step]

    /// nil si el presupuesto ya está sano (básicos dentro del 60 %).
    static func make(
        recommendation r: BudgetRecommender.Recommendation,
        fixedByCategory: [String: Decimal],
        debtMinimums: Decimal,
        debtsWithoutMinimum: Int
    ) -> BudgetBalancePlan? {
        let income = r.income
        guard income > 0 else { return nil }
        let basics = r.total(.basics)
        let fixedOther = r.lines
            .filter { $0.isFixed && $0.group != .basics }
            .reduce(Decimal(0)) { $0 + $1.amount }
        let gap = max(basics + fixedOther - income, 0)
        let basicsCap = BudgetRecommender.cap(for: .basics, income: income)
        guard gap > 0 || basics > basicsCap else { return nil }

        let money: (Decimal) -> String = { $0.roundedTo(0).formatted(.appCurrency) }
        var texts: [(String, String, Action?)] = []

        // 1. La foto real.
        if debtsWithoutMinimum > 0 {
            texts.append(("📝", L("Anota la cuota real de tus deudas (hoy la estimamos en 3% del saldo) y todos tus gastos del mes, también los pequeños: así ves a dónde se va el dinero."), .debts))
        } else {
            texts.append(("📝", L("Anota todos tus gastos del mes, también los pequeños (café, antojos, comisiones): así ves a dónde se va el dinero."), nil))
        }
        // 2. Lo básico hasta el 60 %: el pago fijo que más se pasa.
        let worst = BudgetRecommender.basicsShares
            .compactMap { category, share -> (TransactionCategory, Decimal, Decimal)? in
                guard let amount = fixedByCategory[category.rawValue], amount > income * share else { return nil }
                return (category, amount, income * share)
            }
            .max { ($0.1 - $0.2) < ($1.1 - $1.2) }
        if let worst {
            let (category, amount, ideal) = worst
            texts.append(("🏠", L("Lo básico debe quedar en máximo el 60%% (%@). %@ se lleva el %@ de tus ingresos y lo recomendado es hasta %@: busca bajarlo, y compara tarifas de internet, luz y seguros.",
                               money(basicsCap), category.displayName, BudgetRecommender.percentText(amount / income), money(ideal)), .fixedPayments))
        } else {
            texts.append(("🏠", L("Lo básico debe quedar en máximo el 60%% (%@): compara tarifas de internet, luz y seguros, y prueba un súper más barato.", money(basicsCap)), .fixedPayments))
        }
        // 3. Control: lo que no se usa, fuera; esperar 24 h antes de comprar.
        let fixedLuxuries = r.lines
            .filter { $0.isFixed && $0.group == .luxuries }
            .reduce(Decimal(0)) { $0 + $1.amount }
        texts.append(("⏸️", fixedLuxuries > 0
            ? L("Cancela las suscripciones que no uses (hoy pagas %@ al mes) y, antes de comprar algo, espera 24 horas y pregúntate si lo necesitas.", money(fixedLuxuries))
            : L("Antes de comprar algo, espera 24 horas y pregúntate si lo necesitas. Mientras te equilibras, deja en pausa comer fuera y las compras no necesarias."),
            fixedLuxuries > 0 ? .fixedPayments : nil))
        // 4. Fondo de emergencia.
        let monthlySpend = max(basics, income * BudgetRecommender.perMilleValue(600))
        texts.append(("🛟", L("Arma un fondo de emergencia de al menos 3 meses de gastos (%@) con tu ahorro de los primeros meses, antes de abonar extra a las deudas.", money(monthlySpend * 3)), nil))
        // 5. Deudas: todas al día, de menor a mayor cuota, y encadenar cuotas.
        if debtMinimums > 0 {
            texts.append(("💳", L("Paga siempre todas las cuotas. Ordena tus deudas de menor a mayor cuota (si alguna tiene un interés muy alto, esa primero) y, cuando acabes una, pasa esa cuota a la siguiente. No vuelvas a tomar deuda para consumo."), .debts))
        }
        // 6. Ahorro automático.
        let ten = (income * BudgetRecommender.savingsShare).roundedTo(0)
        let five = (income * BudgetRecommender.savingsFloorShare).roundedTo(0)
        texts.append(("🐷", L("Programa en tu banco que el día de cobro pase el 10%% (%@) a tu cuenta de ahorro. Si hoy no alcanza, empieza con el 5%% (%@).", money(ten), money(five)), nil))

        let steps = texts.enumerated().map { index, item in
            Step(id: index + 1, emoji: item.0, text: item.1, action: item.2)
        }
        return BudgetBalancePlan(gap: gap, steps: steps)
    }
}
