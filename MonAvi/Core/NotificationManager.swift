import Foundation
import UIKit
import UserNotifications

/// Notificaciones locales (no remotas/push de servidor) — todo lo que
/// dispara una notificacion aqui ya es informacion que el propio
/// dispositivo conoce de antemano (fecha de vencimiento de una factura,
/// el dia fijo de un recurrente) o que acaba de calcular en el momento
/// (el consejo de pago al registrar un ingreso), asi que no hace falta
/// un servidor empujando nada por APNs — el telefono programa sus propios
/// avisos con UNUserNotificationCenter.
///
/// Cada tipo de recordatorio se reprograma por completo (se cancelan los
/// pendientes y se vuelven a crear) cada vez que su ViewModel refresca o
/// cambia algo, usando un identifier estable por registro
/// ("bill-lead-<id>", etc.) — asi nunca quedan duplicados ni recordatorios
/// viejos de algo que ya se borro o se marco como pagado.
enum NotificationManager {
    static let reminderLeadDaysKey = "reminderLeadDays"
    static let defaultLeadDays = 3
    /// Rango razonable para el picker de Ajustes — de 1 a 7 dias.
    static let leadDaysRange = 1...7

    /// iOS limita a 64 notificaciones locales pendientes por app — pasado
    /// ese tope, `add()` falla en silencio y el usuario deja de recibir
    /// avisos sin ningun error visible. Como facturas, cuentas y
    /// recurrentes se programan por separado (cada ViewModel no sabe
    /// cuantas tiene el resto), cada categoria se limita a sus items mas
    /// urgentes (los que vencen antes) para que la suma de las tres nunca
    /// se acerque al limite, incluso con alguien con decenas de cuentas
    /// activas. La ventana avanza sola: cada vez que
    /// el ViewModel refresca se vuelve a elegir el subconjunto mas urgente
    /// vigente en ese momento.
    ///
    /// Presupuesto (todo junto queda en 60 de 64):
    /// - ahorro bloqueado que se libera ("¿Ya está disponible tu dinero?"): 2
    /// - cuentas por pagar: 8 x 3 avisos (antes, el dia, al dia siguiente) = 24
    /// - pago de tarjetas y prestamos: 3 x 2 avisos (3 dias antes, el dia) = 6
    /// - pagos fijos: 8 x 2 avisos (antes, el dia) = 16
    /// - recordatorio diario de anotar: 7
    /// - gastos que se repiten ("¿Este mes ya lo pagaste?"): 2
    /// - fecha de corte de tarjetas (1.1.5): 3 x 1 aviso = 3
    /// - «Escanea la factura de este pago» (1.1.5): 2 (total 62)
    static let maxBills = 8
    static let maxCardPayments = 3
    static let maxCardStatements = 3
    static let maxReceiptScanReminders = 2
    static let remindersPerCardPayment = 2
    static let maxSuggestedRecurring = 2
    static let maxSavingsAvailability = 2
    static let maxRecurring = 8
    static let dailyLogDays = 7

    /// Avisos que puede programar cada categoria por item (ver el desglose
    /// de arriba): cuentas por pagar 3 (antes, el dia, al dia siguiente),
    /// pagos fijos 2, tarjetas 2, y el diario 1 por dia. Se exponen para
    /// poder fijar en un test que la suma nunca pase el tope de iOS (64).
    static let remindersPerBill = 3
    static let remindersPerRecurring = 2

    /// Peor caso de avisos pendientes programados a la vez — debe quedar
    /// holgadamente por debajo de 64 (iOS descarta en silencio los que
    /// pasen de ese tope).
    static var worstCaseScheduledCount: Int {
        maxBills * remindersPerBill
            + maxRecurring * remindersPerRecurring
            + dailyLogDays
            + maxSuggestedRecurring
            + maxCardPayments * remindersPerCardPayment
            + maxSavingsAvailability
            + maxCardStatements
            + maxReceiptScanReminders
    }

    /// Sonido propio de MonAvi para todos los avisos (tres notas que
    /// suben, 1.3 s, en Resources/Sounds). iOS vibra junto con el sonido
    /// segun los ajustes de Sonidos y vibracion del usuario.
    static let brandSound = UNNotificationSound(named: UNNotificationSoundName("monavi-alert.wav"))

    static let dailyLogReminderKey = "dailyLogReminderEnabled"
    /// Hora del recordatorio diario "¿Anotaste tus gastos de hoy?", en
    /// minutos desde la medianoche (la elige el usuario en Ajustes; por
    /// defecto 8:00 p. m.).
    static let dailyLogTimeKey = "dailyLogReminderMinutes"
    static let defaultDailyLogMinutes = 20 * 60

    static var dailyLogMinutes: Int {
        get {
            let stored = UserDefaults.standard.object(forKey: dailyLogTimeKey) as? Int
            return clampedDailyLogMinutes(stored ?? defaultDailyLogMinutes)
        }
        set { UserDefaults.standard.set(clampedDailyLogMinutes(newValue), forKey: dailyLogTimeKey) }
    }

    /// Cualquier valor fuera de 0...1439 (dato corrupto) vuelve a las 8 p. m.
    static func clampedDailyLogMinutes(_ minutes: Int) -> Int {
        (0..<(24 * 60)).contains(minutes) ? minutes : defaultDailyLogMinutes
    }

    static var reminderLeadDays: Int {
        get {
            let stored = UserDefaults.standard.integer(forKey: reminderLeadDaysKey)
            return stored > 0 ? stored : defaultLeadDays
        }
        set {
            UserDefaults.standard.set(newValue, forKey: reminderLeadDaysKey)
        }
    }

    static func authorizationStatus() async -> UNAuthorizationStatus {
        await UNUserNotificationCenter.current().notificationSettings().authorizationStatus
    }

    /// Si el usuario da permiso, de una vez se registra para push
    /// (APNs) — el token llega al AppDelegate y lo sube PushTokenService.
    @discardableResult
    static func requestAuthorization() async -> Bool {
        let granted = (try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])) ?? false
        if granted {
            await MainActor.run {
                UIApplication.shared.registerForRemoteNotifications()
            }
        }
        return granted
    }

    // MARK: - Limpieza (facturas por cobrar, ya no existen)

    /// La funcion de negocio (facturas a clientes) se quito en 1.0.4: borra
    /// los avisos "Factura por vencer" que hubieran quedado programados.
    static func removeLegacyInvoiceReminders() {
        UNUserNotificationCenter.current().getPendingNotificationRequests { requests in
            let ids = requests.map(\.identifier).filter { $0.hasPrefix("invoice-") }
            if !ids.isEmpty {
                UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: ids)
            }
        }
    }

    // MARK: - Cuentas por pagar

    static func scheduleBillReminders(_ bills: [Bill]) {
        // Los de cuentas que ya no existen (borradas o cuenta reiniciada)
        // también se van: antes seguían llegando avisos de lo viejo.
        removeStale(prefixes: ["bill-lead-", "bill-overdue-", "bill-late-"], keeping: Set(bills.map(\.id)))
        for bill in bills {
            removePending(ids: ["bill-lead-\(bill.id)", "bill-overdue-\(bill.id)", "bill-late-\(bill.id)"])
        }

        // Incluye las que vencieron ayer: todavia les toca el aviso de
        // "vencio ayer" si siguen pendientes.
        let yesterday = Calendar.current.date(byAdding: .day, value: -1, to: Calendar.current.startOfDay(for: Date())) ?? Date()
        let pending = bills
            .filter { $0.status == .pendiente && $0.dueDateValue >= yesterday }
            .sorted { $0.dueDateValue < $1.dueDateValue }
            .prefix(maxBills)

        for bill in pending {
            let leadId = "bill-lead-\(bill.id)"
            let overdueId = "bill-overdue-\(bill.id)"
            let dueDate = bill.dueDateValue
            let amountText = formattedAmount(bill.amount)
            let urgency = (bill.priority == .critica || bill.priority == .alta)
                ? L(" — prioridad %@", bill.priority.displayName.lowercased())
                : ""

            if let leadDate = Calendar.current.date(byAdding: .day, value: -reminderLeadDays, to: dueDate),
               leadDate > Date() {
                schedule(
                    id: leadId,
                    title: L("Cuenta por vencer"),
                    body: L("Recuerda tu pago de %@ por %@ — vence en %@ día%@%@.", "\(bill.name)", "\(amountText)", "\(reminderLeadDays)", "\(reminderLeadDays == 1 ? "" : "s")", "\(urgency)"),
                    date: atReminderHour(leadDate)
                )
            }

            if atReminderHour(dueDate) > Date() {
                schedule(
                    id: overdueId,
                    title: L("Cuenta vence hoy"),
                    body: L("%@ por %@ vence hoy. Cuando la pagues, márcala como pagada en MonAvi.", "\(bill.name)", "\(amountText)"),
                    date: atReminderHour(dueDate),
                    timeSensitive: true
                )
            }

            // Si se marca como pagada antes, el siguiente refresh lo cancela.
            if let lateDate = Calendar.current.date(byAdding: .day, value: 1, to: dueDate),
               atReminderHour(lateDate) > Date() {
                schedule(
                    id: "bill-late-\(bill.id)",
                    title: L("Cuenta vencida"),
                    body: L("%@ por %@ venció ayer y sigue pendiente. ¿Ya la pagaste? Regístralo en MonAvi.", "\(bill.name)", "\(amountText)"),
                    date: atReminderHour(lateDate),
                    timeSensitive: true
                )
            }
        }
    }

    // MARK: - Recurrentes (dia fijo del mes: luz el 20, tarjeta el 15...)

    /// Por cada pago fijo: un aviso `reminderLeadDays` antes (solo gastos)
    /// y otro el mismo dia para que no se olvide registrarlo ("Hoy toca
    /// pagar la luz" / "¿Ya recibiste tu salario?"). Si ese mes ya se
    /// registro, no se avisa.
    static func scheduleRecurringReminders(_ items: [RecurringTransaction]) {
        removeStale(prefixes: ["recurring-due-", "recurring-snooze-", "recurring-"], keeping: Set(items.map(\.id)))
        for item in items {
            removePending(ids: ["recurring-\(item.id)", "recurring-due-\(item.id)"])
        }

        let calendar = Calendar.current
        let candidates = items
            .filter(\.active)
            // Las diarias no llevan aviso: uno cada dia seria ruido y se
            // comeria el tope de 64 avisos pendientes de iOS.
            .filter { $0.frequency != .daily }
            .compactMap { item -> (item: RecurringTransaction, dueDate: Date)? in
                let next: Date?
                switch item.frequency {
                case .weekly:
                    next = nextOccurrence(weekday: item.weekday ?? 2)
                case .monthly, .daily:
                    next = nextOccurrence(dayOfMonth: item.dayOfMonth)
                }
                guard let dueDate = next else { return nil }
                if let lastLoggedOn = item.lastLoggedOn,
                   calendar.isDate(lastLoggedOn, equalTo: dueDate, toGranularity: item.loggingGranularity) {
                    return nil // ya registrado en este periodo
                }
                return (item, dueDate)
            }
            .sorted { $0.dueDate < $1.dueDate }
            .prefix(maxRecurring)

        // Un "Recordarme más tarde" sigue vivo mientras el pago siga
        // pendiente; si ya se registro (o se desactivo/borro), se cancela.
        let pendingIds = Set(candidates.map(\.item.id))
        removePending(ids: items.filter { !pendingIds.contains($0.id) }.map { recurringSnoozeId($0.id) })

        for candidate in candidates {
            let item = candidate.item
            let amountText = formattedAmount(item.amount)

            if !item.movementType.isInflow,
               let leadDate = calendar.date(byAdding: .day, value: -reminderLeadDays, to: candidate.dueDate),
               atReminderHour(leadDate) > Date() {
                schedule(
                    id: "recurring-\(item.id)",
                    title: L("Pago fijo por vencer"),
                    body: L("Recuerda tu pago de %@ por %@ — vence en %@ día%@.", "\(item.name)", "\(amountText)", "\(reminderLeadDays)", "\(reminderLeadDays == 1 ? "" : "s")"),
                    date: atReminderHour(leadDate)
                )
            }

            if atReminderHour(candidate.dueDate) > Date() {
                let isIncome = item.movementType.isInflow
                schedule(
                    id: "recurring-due-\(item.id)",
                    title: isIncome ? L("¿Ya recibiste %@?", "\(item.name)") : L("Hoy toca pagar %@", "\(item.name)"),
                    body: isIncome
                        ? L("Hoy es el día de %@ (%@). ¿Ya lo recibiste? Mantén presionado para registrarlo.", "\(item.name)", "\(amountText)")
                        : L("%@, normalmente %@. ¿Ya lo pagaste? Mantén presionado para registrarlo; si fue otro monto, elige «Pagué otro monto».", "\(item.name)", "\(amountText)"),
                    date: atReminderHour(candidate.dueDate),
                    timeSensitive: !isIncome,
                    categoryIdentifier: isIncome ? recurringIncomeCategory : recurringExpenseCategory,
                    userInfo: [recurringIdKey: item.id.uuidString]
                )
            }
        }
    }

    // MARK: - Acciones del aviso de recurrente ("Sí, ya lo pagué")

    /// Categorias de notificacion con botones: una para gastos ("Sí, ya lo
    /// pagué") y otra para ingresos ("Sí, ya lo recibí"), las dos con
    /// "Recordarme más tarde" (+2 h).
    static let recurringExpenseCategory = "RECURRING_DUE_EXPENSE"
    static let recurringIncomeCategory = "RECURRING_DUE_INCOME"
    static let recurringConfirmAction = "RECURRING_CONFIRM"
    static let recurringSnoozeAction = "RECURRING_SNOOZE"
    /// "Pagué otro monto": iOS muestra un campo para escribirlo en la misma
    /// notificacion (la luz, el agua... no son iguales cada mes).
    static let recurringOtherAmountAction = "RECURRING_OTHER_AMOUNT"
    static let recurringIdKey = "recurringId"
    static let recurringSnoozeInterval: TimeInterval = 2 * 60 * 60

    static func recurringSnoozeId(_ id: UUID) -> String { "recurring-snooze-\(id)" }

    // MARK: - Ahorro bloqueado que se libera

    static let savingsCategory = "SAVINGS_AVAILABLE"
    static let savingsTransferAction = "SAVINGS_TRANSFER"
    static let savingsNotYetAction = "SAVINGS_NOT_YET"
    private static let savingsIdsKey = "monavi.savingsAvailabilityIds"

    static func savingsId(_ accountId: UUID) -> String { "savings-available-\(accountId)" }

    /// El dia que el dinero queda libre (a las 9): "¿Ya está disponible tu
    /// dinero de Ahorros?". Solo cuentas con fecha de bloqueo y con dinero;
    /// sin bloqueo no se avisa (siempre esta disponible).
    static func scheduleSavingsAvailability(_ accounts: [Account], now: Date = Date()) {
        removePending(ids: UserDefaults.standard.stringArray(forKey: savingsIdsKey) ?? [])
        let upcoming = accounts.compactMap { account -> (Account, Date)? in
            guard account.balance > 0, let day = SavingsAvailability.date(from: account.availableOn) else { return nil }
            let at = atReminderHour(day)
            return at > now ? (account, at) : nil
        }
        .sorted { $0.1 < $1.1 }
        .prefix(maxSavingsAvailability)

        var ids: [String] = []
        for (account, date) in upcoming {
            let id = savingsId(account.id)
            schedule(
                id: id,
                title: L("¿Ya está disponible tu dinero de %@?", "\(account.name)"),
                body: L("Hoy es la fecha que marcaste para %@ (%@). Si ya está libre, pásalo a otra cuenta, como tu cuenta principal.", "\(account.name)", "\(formattedAmount(account.balance))"),
                date: date,
                categoryIdentifier: savingsCategory,
                userInfo: ["screen": "account_transfer", "accountId": account.id.uuidString]
            )
            ids.append(id)
        }
        UserDefaults.standard.set(ids, forKey: savingsIdsKey)
    }

    // MARK: - El guardián: cuenta en negativo

    static let negativeBalanceId = "guard-negative-balance"

    /// Si una cuenta (banco, efectivo, ahorros) quedó en negativo, al día
    /// siguiente a las 9 se recuerda: no se puede gastar dinero que no hay.
    /// Se reprograma cada vez que se abre Hoy; si ya se corrigió, se borra.
    static func scheduleNegativeBalanceReminder(_ negativeAccounts: [Account], now: Date = Date()) {
        removePending(ids: [negativeBalanceId])
        guard let account = negativeAccounts.min(by: { $0.balance < $1.balance }),
              let tomorrow = Calendar.current.date(byAdding: .day, value: 1, to: Calendar.current.startOfDay(for: now))
        else { return }
        let others = negativeAccounts.count - 1
        schedule(
            id: negativeBalanceId,
            title: L("«%@» sigue en negativo", "\(account.name)"),
            body: L("Está en -%@%@. No se puede gastar dinero que no hay: ¿te falta anotar un ingreso o el gasto salió de otra cuenta? Toca para revisarlo.", formattedAmount(abs(account.balance)), others > 0 ? (others == 1 ? L(" y hay 1 cuenta más en negativo") : L(" y hay %@ cuentas más en negativo", "\(others)")) : ""),
            date: atReminderHour(tomorrow)
        )
    }

    static func removeSavingsAvailability(accountId: UUID) {
        removePending(ids: [savingsId(accountId)])
    }

    /// "Aún no": se vuelve a preguntar en una semana (se mueve la fecha).
    @MainActor
    static func snoozeSavingsAvailability(userInfo: [AnyHashable: Any]) async {
        guard let idText = userInfo["accountId"] as? String, let accountId = UUID(uuidString: idText),
              let nextWeek = Calendar.current.date(byAdding: .day, value: 7, to: Calendar.current.startOfDay(for: Date()))
        else { return }
        do {
            try await AccountTransfers.setAvailableOn(nextWeek, accountId: accountId)
            sendImmediate(
                id: "savings-snoozed-\(accountId)",
                title: L("Te preguntamos en una semana"),
                body: L("Cambiamos la fecha a %@. Puedes cambiarla en Ajustes > Cuentas.", "\(SavingsAvailability.label(SavingsAvailability.string(from: nextWeek)) ?? "la próxima semana")")
            )
            NotificationCenter.default.post(name: .recurringLoggedFromNotification, object: nil)
        } catch {
            sendImmediate(
                id: "savings-snoozed-\(accountId)",
                title: L("No se pudo cambiar la fecha"),
                body: L("Abre MonAvi para cambiar cuándo estará disponible tu dinero."),
                userInfo: ["screen": "home"]
            )
        }
    }

    // MARK: - Pago de tarjetas y prestamos

    private static let cardPaymentIdsKey = "monavi.cardPaymentReminderIds"

    /// "Tu tarjeta vence el 15: debes $1,600 (mínimo $80)". 3 dias antes y el
    /// mismo dia a las 9. Al tocarlo se abre "Pagar tarjeta" para elegir de
    /// que cuenta sale el pago. No se avisa si ese pago ya se registro.
    static func scheduleCardPayments(_ debts: [Debt], now: Date = Date()) {
        removePending(ids: UserDefaults.standard.stringArray(forKey: cardPaymentIdsKey) ?? [])
        let calendar = Calendar.current
        let due = debts.compactMap { debt -> (Debt, Date)? in
            guard debt.status != .paidOff, debt.balance > 0, let day = debt.paymentDay,
                  let date = CreditCardSchedule.nextDueDate(paymentDay: day, now: now, calendar: calendar),
                  !CardPaymentTracker.isPaid(debtId: debt.id, due: date, calendar: calendar)
            else { return nil }
            return (debt, date)
        }
        .sorted { $0.1 < $1.1 }
        .prefix(maxCardPayments)

        var ids: [String] = []
        for (debt, date) in due {
            let what = debt.isCard ? L("tu %@", "\(debt.creditor)") : debt.creditor
            let amounts = L("Debes %@ (mínimo %@).", "\(formattedAmount(debt.balance))", "\(formattedAmount(debt.estimatedMinimum))")
            let userInfo: [AnyHashable: Any] = ["screen": "card_payment", "debtId": debt.id.uuidString]
            let dayText = date.formatted(.dateTime.day().month(.wide).locale(.monavi))
            if let before = calendar.date(byAdding: .day, value: -3, to: date), atReminderHour(before) > now {
                let id = "card-before-\(debt.id)"
                schedule(id: id, title: L("En 3 días vence %@", "\(what)"), body: L("%@ Vence el %@. Toca para registrar el pago y de qué cuenta sale.", "\(amounts)", "\(dayText)"), date: atReminderHour(before), userInfo: userInfo)
                ids.append(id)
            }
            if atReminderHour(date) > now {
                let id = "card-due-\(debt.id)"
                schedule(id: id, title: L("Hoy vence %@", "\(what)"), body: L("%@ Toca para registrar el pago y de qué cuenta salió el dinero.", "\(amounts)"), date: atReminderHour(date), timeSensitive: true, userInfo: userInfo)
                ids.append(id)
            }
        }
        // Fecha de corte (1.1.5): 3 días antes, recordar pagar el total.
        for debt in debts.prefix(20) where debt.status != .paidOff && debt.balance > 0 && ids.filter({ $0.hasPrefix("card-statement-") }).count < maxCardStatements {
            guard let day = debt.statementDay,
                  let date = CreditCardSchedule.nextDueDate(paymentDay: day, now: now, calendar: calendar),
                  let before = calendar.date(byAdding: .day, value: -3, to: date),
                  atReminderHour(before) > now
            else { continue }
            let id = "card-statement-\(debt.id)"
            let dayText = date.formatted(.dateTime.day().month(.wide).locale(.monavi))
            schedule(
                id: id,
                title: L("En 3 días corta %@", debt.creditor),
                body: L("Corta el %@. Lo que debas al corte, págalo completo antes de la fecha de pago y no pagas intereses.", dayText),
                date: atReminderHour(before),
                userInfo: ["screen": "card_payment", "debtId": debt.id.uuidString]
            )
            ids.append(id)
        }
        UserDefaults.standard.set(ids, forKey: cardPaymentIdsKey)
    }

    // MARK: - Gastos que se repiten

    /// "Pagaste Luz el 12 de octubre y el 13 de noviembre. ¿Este mes ya lo
    /// pagaste?": al mantener presionado, se responde sin abrir la app.
    static let suggestedCategory = "SUGGESTED_RECURRING"
    static let suggestedSameAction = "SUGGESTED_SAME"
    static let suggestedOtherAction = "SUGGESTED_OTHER"
    static let suggestedNotYetAction = "SUGGESTED_NOT_YET"
    static let suggestedDismissAction = "SUGGESTED_DISMISS"
    private static let suggestedIdsKey = "monavi.suggestedRecurringIds"

    static func suggestedId(_ key: String) -> String { "suggested-recurring-\(key)" }

    /// Proximo momento razonable para avisar: el dia que toca a las 9, o si
    /// ese dia ya paso (se le olvido anotarlo), la proxima vez que den las 9.
    static func suggestedReminderDate(due: Date, now: Date = Date(), calendar: Calendar = .current) -> Date {
        if due > now { return due }
        let todayAtNine = calendar.date(bySettingHour: 9, minute: 0, second: 0, of: now) ?? now
        if todayAtNine > now { return todayAtNine }
        return calendar.date(byAdding: .day, value: 1, to: todayAtNine) ?? now
    }

    static func scheduleSuggestedRecurring(_ suggestions: [RecurringDetector.Suggestion]) {
        let previous = UserDefaults.standard.stringArray(forKey: suggestedIdsKey) ?? []
        removePending(ids: previous)

        var scheduled: [String] = []
        for suggestion in suggestions.prefix(maxSuggestedRecurring) {
            guard let due = suggestion.nextDueDate() else { continue }
            let id = suggestedId(suggestion.id)
            schedule(
                id: id,
                title: L("¿Ya pagaste %@ este mes?", "\(suggestion.name)"),
                body: L("Pagaste %@ %@ (%@). ¿Lo registramos este mes? Mantén presionado para responder si fue el mismo monto u otro.", "\(suggestion.name)", "\(suggestion.datesText)", "\(formattedAmount(suggestion.amount))"),
                date: suggestedReminderDate(due: due),
                categoryIdentifier: suggestedCategory,
                userInfo: [
                    "suggestionKey": suggestion.id,
                    "name": suggestion.name,
                    "amount": NSDecimalNumber(decimal: suggestion.amount).stringValue,
                    "day": suggestion.dayOfMonth,
                    "accountId": suggestion.accountId.uuidString,
                    "category": suggestion.category ?? "",
                ]
            )
            scheduled.append(id)
        }
        UserDefaults.standard.set(scheduled, forKey: suggestedIdsKey)
    }

    /// Respuesta desde la notificacion de un gasto que se repite. Corre en
    /// segundo plano (la sesion de Supabase vive en el llavero).
    @MainActor
    static func handleSuggestedRecurring(action: String, userInfo: [AnyHashable: Any], typedText: String) async {
        guard let key = userInfo["suggestionKey"] as? String,
              let name = userInfo["name"] as? String,
              let amountText = userInfo["amount"] as? String,
              let baseAmount = Decimal(string: amountText),
              let day = userInfo["day"] as? Int,
              let accountText = userInfo["accountId"] as? String,
              let accountId = UUID(uuidString: accountText)
        else { return }
        let category = (userInfo["category"] as? String).flatMap { $0.isEmpty ? nil : $0 }
        removePending(ids: [suggestedId(key)])

        do {
            let userId = try await SupabaseManager.shared.client.auth.session.user.id
            switch action {
            case suggestedDismissAction:
                RecurringSuggestionsModel.markDismissed(key: key, userId: userId)
                return
            case suggestedNotYetAction:
                try await RecurringSuggestionsModel.save(
                    name: name, amount: baseAmount, dayOfMonth: day, accountId: accountId,
                    category: category, userId: userId, logPayment: false
                )
                sendImmediate(
                    id: "suggested-done-\(key)",
                    title: L("Guardado como gasto fijo"),
                    body: L("Te recordaremos %@ el día %@ de cada mes. Cuando lo pagues, regístralo con un toque.", "\(name)", "\(day)")
                )
            default:
                var paid = baseAmount
                if action == suggestedOtherAction {
                    guard let parsed = RecurringAmountParser.parse(typedText) else {
                        sendImmediate(
                            id: "suggested-failed-\(key)",
                            title: L("No entendimos el monto"),
                            body: L("Escribe solo el número, por ejemplo 52.30. Abre MonAvi para registrar %@.", "\(name)"),
                            userInfo: ["screen": "home"]
                        )
                        return
                    }
                    paid = parsed
                }
                try await RecurringSuggestionsModel.save(
                    name: name, amount: paid, dayOfMonth: day, accountId: accountId,
                    category: category, userId: userId, logPayment: true
                )
                sendImmediate(
                    id: "suggested-done-\(key)",
                    title: L("Listo"),
                    body: L("Registramos %@ por %@ y lo guardamos como gasto fijo: te lo recordaremos cada mes.", "\(name)", "\(formattedAmount(paid))")
                )
            }
            NotificationCenter.default.post(name: .recurringLoggedFromNotification, object: nil)
        } catch {
            sendImmediate(
                id: "suggested-failed-\(key)",
                title: L("No se pudo registrar"),
                body: L("Abre MonAvi para registrar %@. Revisa tu conexión a internet.", "\(name)"),
                userInfo: ["screen": "home"]
            )
        }
    }

    /// Se registra una vez al arrancar (NotificationPresenter.install).
    /// Sin opciones en "Sí": iOS corre la accion en segundo plano, sin
    /// abrir la app (la sesion de Supabase vive en el llavero).
    static func registerNotificationCategories() {
        let snooze = UNNotificationAction(
            identifier: recurringSnoozeAction,
            title: L("Recordarme más tarde"),
            options: []
        )
        let paid = UNNotificationAction(
            identifier: recurringConfirmAction,
            title: L("Sí, ya lo pagué"),
            options: []
        )
        let received = UNNotificationAction(
            identifier: recurringConfirmAction,
            title: L("Sí, ya lo recibí"),
            options: []
        )
        let otherPaid = UNTextInputNotificationAction(
            identifier: recurringOtherAmountAction,
            title: L("Pagué otro monto"),
            options: [],
            textInputButtonTitle: L("Registrar"),
            textInputPlaceholder: L("Monto, ej. 52.30")
        )
        let otherReceived = UNTextInputNotificationAction(
            identifier: recurringOtherAmountAction,
            title: L("Recibí otro monto"),
            options: [],
            textInputButtonTitle: L("Registrar"),
            textInputPlaceholder: L("Monto, ej. 480")
        )
        let expense = UNNotificationCategory(
            identifier: recurringExpenseCategory,
            actions: [paid, otherPaid, snooze],
            intentIdentifiers: [],
            options: []
        )
        let income = UNNotificationCategory(
            identifier: recurringIncomeCategory,
            actions: [received, otherReceived, snooze],
            intentIdentifiers: [],
            options: []
        )
        let suggested = UNNotificationCategory(
            identifier: suggestedCategory,
            actions: [
                UNNotificationAction(identifier: suggestedSameAction, title: L("Sí, el mismo monto"), options: []),
                UNTextInputNotificationAction(
                    identifier: suggestedOtherAction,
                    title: L("Sí, pero otro monto"),
                    options: [],
                    textInputButtonTitle: L("Registrar"),
                    textInputPlaceholder: L("Monto, ej. 52.30")
                ),
                UNNotificationAction(identifier: suggestedNotYetAction, title: L("Aún no lo pago"), options: []),
                UNNotificationAction(identifier: suggestedDismissAction, title: L("No es un gasto fijo"), options: [.destructive]),
            ],
            intentIdentifiers: [],
            options: []
        )
        let savings = UNNotificationCategory(
            identifier: savingsCategory,
            actions: [
                UNNotificationAction(identifier: savingsTransferAction, title: L("Sí, pasarlo a otra cuenta"), options: [.foreground]),
                UNNotificationAction(identifier: savingsNotYetAction, title: L("Aún no, pregúntame en una semana"), options: []),
            ],
            intentIdentifiers: [],
            options: []
        )
        UNUserNotificationCenter.current().setNotificationCategories([
            expense, income, suggested, savings,
            DetectedMovementActions.notificationCategoryDefinition,
        ])
    }

    /// "Sí, ya lo pagué/recibí": registra el movimiento igual que el boton
    /// de Hoy (RecurringTransactionsViewModel.logPayment) y avisa con una
    /// notificacion local "Listo: registramos ...".
    @MainActor
    static func confirmRecurringFromNotification(idString: String?, typedAmount: String? = nil) async {
        guard let idString, let id = UUID(uuidString: idString) else { return }
        do {
            let session = try await SupabaseManager.shared.client.auth.session
            let item = try await RecurringTransactionsViewModel.fetchItem(id: id)
            removePending(ids: [recurringSnoozeId(id), "recurring-due-\(id)"])

            if let lastLoggedOn = item.lastLoggedOn,
               Calendar.current.isDate(lastLoggedOn, equalTo: Date(), toGranularity: item.loggingGranularity) {
                let period: String
                switch item.frequency {
                case .monthly: period = L("este mes")
                case .weekly: period = "esta semana"
                case .daily: period = L("hoy")
                }
                sendImmediate(
                    id: "recurring-done-\(id)",
                    title: L("Ya estaba registrado"),
                    body: L("%@ ya está anotado %@ en MonAvi.", "\(item.name)", "\(period)")
                )
                return
            }

            var amount: Decimal?
            if let typedAmount {
                guard let parsed = RecurringAmountParser.parse(typedAmount) else {
                    sendImmediate(
                        id: "recurring-failed-\(id)",
                        title: L("No entendimos el monto"),
                        body: L("Escribe solo el número, por ejemplo 52.30. Abre MonAvi para registrar %@.", "\(item.name)"),
                        userInfo: ["screen": "home"]
                    )
                    return
                }
                amount = parsed
            }
            try await RecurringTransactionsViewModel.logPayment(for: item, userId: session.user.id, amount: amount)
            sendImmediate(
                id: "recurring-done-\(id)",
                title: L("Listo"),
                body: L("Listo: registramos %@ por %@.", "\(item.name)", "\(formattedAmount(amount ?? item.amount))")
            )
            // Si la app esta abierta, Hoy se recarga (DayJournalView).
            NotificationCenter.default.post(name: .recurringLoggedFromNotification, object: nil)
        } catch {
            sendImmediate(
                id: "recurring-failed-\(id)",
                title: L("No se pudo registrar"),
                body: L("Abre MonAvi para registrar este pago fijo. Revisa tu conexión a internet."),
                userInfo: ["screen": "home"]
            )
        }
    }

    /// "Recordarme más tarde": el mismo aviso (con sus botones) en 2 horas.
    static func snoozeRecurring(_ content: UNNotificationContent) {
        guard let idString = content.userInfo[recurringIdKey] as? String,
              let id = UUID(uuidString: idString),
              let copy = content.mutableCopy() as? UNMutableNotificationContent
        else { return }
        let request = UNNotificationRequest(
            identifier: recurringSnoozeId(id),
            content: copy,
            trigger: UNTimeIntervalNotificationTrigger(timeInterval: recurringSnoozeInterval, repeats: false)
        )
        UNUserNotificationCenter.current().add(request)
    }

    private static func sendImmediate(id: String, title: String, body: String, userInfo: [AnyHashable: Any] = [:]) {
        let content = UNMutableNotificationContent()
        content.title = title
        content.body = body
        content.sound = brandSound
        content.threadIdentifier = "monavi-recordatorios"
        content.userInfo = userInfo
        let request = UNNotificationRequest(
            identifier: id,
            content: content,
            trigger: UNTimeIntervalNotificationTrigger(timeInterval: 1, repeats: false)
        )
        UNUserNotificationCenter.current().add(request)
    }

    // MARK: - Recordatorio diario de anotar

    static var isDailyLogReminderEnabled: Bool {
        get { UserDefaults.standard.object(forKey: dailyLogReminderKey) as? Bool ?? true }
        set { UserDefaults.standard.set(newValue, forKey: dailyLogReminderKey) }
    }

    /// Textos del recordatorio diario; rotan un dia tras otro.
    static let dailyLogMessages = [
        L("¿Cómo te fue hoy con tus gastos? Anótalos en 10 segundos y mantén tus buenos hábitos."),
        L("Antes de terminar el día: anota lo que gastaste y mira cómo vas."),
        L("¿Pediste factura fiscal hoy? Escanéala en MonAvi y gana cashback 🧾"),
        L("Tu día en números: ¿cuánto gastaste hoy? Anótalo y mantén tus buenos hábitos."),
        L("Anotar tus gastos te acerca a tus metas y a nuevos cupones 🎁"),
    ]

    /// Recordatorio diario a las 8 p. m. los proximos 7 dias.
    /// Si hoy ya anoto algo, empieza mañana. Se reprograma al abrir la app
    /// y cada vez que se anota un movimiento, asi que no avisa un dia en
    /// que ya anoto.
    static func scheduleDailyLogReminders(loggedToday: Bool) {
        removePending(ids: (0..<dailyLogDays).map { "daily-log-\($0)" })
        guard isDailyLogReminderEnabled else { return }

        let calendar = Calendar.current
        let today = calendar.startOfDay(for: Date())
        let messages = NotificationManager.dailyLogMessages

        for offset in 0..<dailyLogDays {
            if offset == 0 && loggedToday { continue }
            guard
                let day = calendar.date(byAdding: .day, value: offset, to: today),
                let fireDate = calendar.date(
                    bySettingHour: dailyLogMinutes / 60,
                    minute: dailyLogMinutes % 60,
                    second: 0,
                    of: day
                ),
                fireDate > Date()
            else { continue }

            schedule(
                id: "daily-log-\(offset)",
                title: "MonAvi",
                body: messages[offset % messages.count],
                date: fireDate
            )
        }
    }

    // MARK: - Sobrante al terminar de pagar todas las cuentas

    /// Se dispara una sola vez, cuando `BillsViewModel` detecta que ya no
    /// queda ninguna cuenta pendiente y sobro dinero en la cuenta — el
    /// mensaje ya viene armado por `SurplusAdviceService` con datos reales
    /// del cliente (su deuda, su meta de ahorro, o un consejo por rango).
    static func sendSurplusAdvice(_ message: String) {
        let content = UNMutableNotificationContent()
        content.title = L("Te sobró dinero: qué hacer con él")
        content.body = message
        content.sound = brandSound

        let request = UNNotificationRequest(
            identifier: "surplus-advice-\(UUID().uuidString)",
            content: content,
            trigger: UNTimeIntervalNotificationTrigger(timeInterval: 1, repeats: false)
        )
        UNUserNotificationCenter.current().add(request)
    }

    // MARK: - «Escanea la factura de este pago» (1.1.5)

    /// No empieza con "invoice-": esos los borra removeLegacyInvoiceReminders.
    static let receiptScanPrefix = "receipt-scan-"

    static func receiptScanReminderId(transactionId: UUID) -> String {
        receiptScanPrefix + transactionId.uuidString
    }

    /// Cuándo avisar: una hora después del pago. Si eso cae de noche
    /// (22:00 a 7:59), a las 8:30 de la mañana siguiente.
    static func receiptScanFireDate(paidAt: Date, calendar: Calendar = .current) -> Date {
        let candidate = paidAt.addingTimeInterval(3600)
        let hour = calendar.component(.hour, from: candidate)
        guard hour >= 22 || hour < 8 else { return candidate }
        let morningDay = hour >= 22 ? (calendar.date(byAdding: .day, value: 1, to: candidate) ?? candidate) : candidate
        return calendar.date(bySettingHour: 8, minute: 30, second: 0, of: morningDay) ?? candidate
    }

    /// Wallet anotó un pago en un comercio: a la hora, «Escanea la factura
    /// de este pago y gana 1%». Tocarlo abre la cámara unida a ESE gasto
    /// (la factura no crea otro). Solo Panamá (facturas de la DGI). Máximo
    /// 2 pendientes: el más viejo se cae.
    static func scheduleReceiptScanReminder(
        transactionId: UUID,
        merchant: String?,
        amount: Decimal,
        partnerName: String?,
        paidAt: Date = Date()
    ) {
        guard AppCountry.current == .panama else { return }
        let content = UNMutableNotificationContent()
        content.title = L("🧾 Escanea la factura de este pago y gana 1%")
        let money = abs(amount).formatted(.appCurrency)
        let name = merchant?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        if let partnerName {
            content.body = L("Pagaste %@ en %@, comercio aliado. Escanéala y ganas tu cashback más el bono por pagar con tarjeta.", money, partnerName)
        } else if !name.isEmpty {
            content.body = L("Pagaste %@ en %@. Toca y la cámara se abre lista; la factura queda unida a ese gasto.", money, name)
        } else {
            content.body = L("Pagaste %@ con Apple Pay. Toca y la cámara se abre lista; la factura queda unida a ese gasto.", money)
        }
        content.sound = brandSound
        content.threadIdentifier = "monavi-facturas"
        content.userInfo = ["screen": "scan_expense", "transactionId": transactionId.uuidString]

        let interval = max(60, receiptScanFireDate(paidAt: paidAt).timeIntervalSince(Date()))
        let request = UNNotificationRequest(
            identifier: receiptScanReminderId(transactionId: transactionId),
            content: content,
            trigger: UNTimeIntervalNotificationTrigger(timeInterval: interval, repeats: false)
        )
        let center = UNUserNotificationCenter.current()
        center.getPendingNotificationRequests { requests in
            let pending = requests
                .filter { $0.identifier.hasPrefix(receiptScanPrefix) }
                .sorted { nextDate($0) < nextDate($1) }
            let overflow = pending.count - (maxReceiptScanReminders - 1)
            if overflow > 0 {
                center.removePendingNotificationRequests(withIdentifiers: pending.prefix(overflow).map(\.identifier))
            }
            center.add(request)
        }
    }

    private static func nextDate(_ request: UNNotificationRequest) -> Date {
        (request.trigger as? UNTimeIntervalNotificationTrigger)?.nextTriggerDate() ?? .distantFuture
    }

    /// Ya escaneó la factura de ese gasto (o lo borró): el aviso sobra.
    static func cancelReceiptScanReminder(transactionId: UUID) {
        let id = receiptScanReminderId(transactionId: transactionId)
        UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: [id])
        UNUserNotificationCenter.current().removeDeliveredNotifications(withIdentifiers: [id])
    }

    // MARK: - Pago con tarjeta en un comercio aliado (Atajos/Wallet)

    static let partnerCardHintSentKey = "partnerCardHintSent"

    /// Identificador por comercio + dia: "partner-card-super 99-2026-11-07".
    static func partnerCardHintId(merchant: String, date: Date = Date(), calendar: Calendar = .current) -> String {
        let components = calendar.dateComponents([.year, .month, .day], from: date)
        let day = String(format: "%04ld-%02ld-%02ld", components.year ?? 0, components.month ?? 0, components.day ?? 0)
        return "partner-card-\(PartnerMerchantMatcher.normalized(merchant))-\(day)"
    }

    /// Despues de que un Atajo anota un pago con tarjeta en un comercio
    /// aliado: recuerda escanear la factura (la factura DGI es la prueba
    /// del pago con tarjeta y del bono). Maximo uno por comercio por dia.
    static func sendPartnerCardPaymentHint(merchantName: String, date: Date = Date()) {
        let id = partnerCardHintId(merchant: merchantName, date: date)
        let defaults = UserDefaults.standard
        var sent = defaults.stringArray(forKey: partnerCardHintSentKey) ?? []
        guard !sent.contains(id) else { return }
        sent.append(id)
        defaults.set(Array(sent.suffix(30)), forKey: partnerCardHintSentKey)

        let content = UNMutableNotificationContent()
        content.title = L("Pagaste en %@ 💳", "\(merchantName)")
        content.body = L("Escanea tu factura para ganar tu cashback y el bono por pagar con tarjeta.")
        content.sound = brandSound
        content.userInfo = ["screen": NotificationDestination.points.rawValue]

        let request = UNNotificationRequest(
            identifier: id,
            content: content,
            trigger: UNTimeIntervalNotificationTrigger(timeInterval: 1, repeats: false)
        )
        UNUserNotificationCenter.current().add(request)
    }

    // MARK: - Prueba

    /// Desde Ajustes: un aviso de prueba a los 5 segundos para escuchar el
    /// sonido de MonAvi y sentir la vibracion (sirve tambien en el
    /// simulador). Da tiempo de salir de la app para verlo como llega.
    static func sendTestNotification() {
        let content = UNMutableNotificationContent()
        content.title = L("Hoy toca pagar la luz")
        content.body = L("Así te van a llegar los recordatorios de MonAvi: con este sonido y vibración.")
        content.sound = brandSound
        content.threadIdentifier = "monavi-recordatorios"

        let request = UNNotificationRequest(
            identifier: "test-\(UUID().uuidString)",
            content: content,
            trigger: UNTimeIntervalNotificationTrigger(timeInterval: 5, repeats: false)
        )
        UNUserNotificationCenter.current().add(request)
    }

    // MARK: - Con la app abierta

    /// Como se muestra un aviso que llega mientras la app esta abierta.
    /// Antes (1.0.2 y anteriores) todo salia con banner, sonido y vibracion,
    /// y con la app en uso se sentia que "notifica todo". Ahora:
    /// - el aviso de prueba de Ajustes suena y se ve (para eso es);
    /// - el consejo de "te sobró dinero" sale como banner, sin sonido,
    ///   porque se dispara justo al marcar la ultima cuenta como pagada y
    ///   si no, no se veria;
    /// - todo lo demas queda callado en el centro de notificaciones.
    /// Con la app cerrada o en segundo plano iOS no llama a esto y los
    /// avisos llegan como siempre.
    static func foregroundPresentation(for identifier: String) -> UNNotificationPresentationOptions {
        if identifier.hasPrefix("test-") { return [.banner, .list, .sound] }
        if identifier.hasPrefix("surplus-advice-") { return [.banner, .list] }
        // "Movimiento detectado": se ve aunque la app este abierta.
        if identifier.hasPrefix("detected-") { return [.banner, .list] }
        return [.list]
    }

    // MARK: - Helpers

    /// La proxima fecha en que cae `dayOfMonth` — hoy mismo si todavia no
    /// ha pasado este mes, si no el mes que viene. Evita el problema de
    /// que un disparador repetitivo "cada dia X del mes" no sepa manejar
    /// bien restar dias cerca del limite de un mes (28/29/30/31) — en vez
    /// de eso, se reprograma la proxima ocurrencia cada vez que el
    /// ViewModel refresca.
    static func nextOccurrence(dayOfMonth: Int, now: Date = Date(), calendar: Calendar = .current) -> Date? {
        guard let monthStart = calendar.dateInterval(of: .month, for: now)?.start else { return nil }

        // Un pago "el 31" cae el ultimo dia en meses mas cortos (28/29/30),
        // en vez de saltar al mes siguiente.
        func occurrence(inMonthStarting start: Date) -> Date? {
            let daysInMonth = calendar.range(of: .day, in: .month, for: start)?.count ?? 28
            let day = min(max(dayOfMonth, 1), daysInMonth)
            return calendar.date(byAdding: .day, value: day - 1, to: start)
        }

        if let thisMonth = occurrence(inMonthStarting: monthStart),
           thisMonth >= calendar.startOfDay(for: now) {
            return thisMonth
        }
        guard let nextMonthStart = calendar.date(byAdding: .month, value: 1, to: monthStart) else { return nil }
        return occurrence(inMonthStarting: nextMonthStart)
    }

    /// El proximo `weekday` (1 = domingo ... 7 = sabado) — hoy mismo si hoy
    /// es ese dia, si no el de la semana que viene.
    static func nextOccurrence(weekday: Int, now: Date = Date(), calendar: Calendar = .current) -> Date? {
        let today = calendar.startOfDay(for: now)
        let target = min(max(weekday, 1), 7)
        let current = calendar.component(.weekday, from: today)
        let offset = (target - current + 7) % 7
        return calendar.date(byAdding: .day, value: offset, to: today)
    }

    private static func atReminderHour(_ date: Date) -> Date {
        Calendar.current.date(bySettingHour: 9, minute: 0, second: 0, of: date) ?? date
    }

    private static func formattedAmount(_ amount: Decimal) -> String {
        amount.formatted(.appCurrency)
    }

    /// `timeSensitive`: para los avisos del dia de pago (o de un pago
    /// vencido) — iOS los deja sonar y vibrar aunque el usuario tenga
    /// activado un modo de concentracion. El resto son avisos normales.
    private static func schedule(
        id: String,
        title: String,
        body: String,
        date: Date,
        timeSensitive: Bool = false,
        categoryIdentifier: String? = nil,
        userInfo: [AnyHashable: Any] = [:]
    ) {
        let content = UNMutableNotificationContent()
        content.title = title
        content.body = body
        content.sound = brandSound
        content.interruptionLevel = timeSensitive ? .timeSensitive : .active
        content.threadIdentifier = "monavi-recordatorios"
        if let categoryIdentifier {
            content.categoryIdentifier = categoryIdentifier
        }
        content.userInfo = userInfo

        let components = Calendar.current.dateComponents([.year, .month, .day, .hour, .minute], from: date)
        let trigger = UNCalendarNotificationTrigger(dateMatching: components, repeats: false)
        let request = UNNotificationRequest(identifier: id, content: content, trigger: trigger)
        UNUserNotificationCenter.current().add(request)
    }

    /// Avisos programados de registros que ya no están en la lista actual
    /// (ej. "bill-lead-<id>" de una cuenta borrada).
    static func staleIdentifiers(_ identifiers: [String], prefixes: [String], keeping ids: Set<UUID>) -> [String] {
        let ordered = prefixes.sorted { $0.count > $1.count }
        return identifiers.filter { identifier in
            guard let prefix = ordered.first(where: { identifier.hasPrefix($0) }),
                  let id = UUID(uuidString: String(identifier.dropFirst(prefix.count))) else { return false }
            return !ids.contains(id)
        }
    }

    private static func removeStale(prefixes: [String], keeping ids: Set<UUID>) {
        UNUserNotificationCenter.current().getPendingNotificationRequests { requests in
            let stale = staleIdentifiers(requests.map(\.identifier), prefixes: prefixes, keeping: ids)
            if !stale.isEmpty {
                UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: stale)
            }
        }
    }

    /// Cuenta nueva o reiniciada (empieza el onboarding): nada de lo que
    /// este iPhone tenía programado de antes debe llegar.
    static func removeAllScheduled() {
        UNUserNotificationCenter.current().removeAllPendingNotificationRequests()
        UNUserNotificationCenter.current().removeAllDeliveredNotifications()
    }

    private static func removePending(ids: [String]) {
        UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: ids)
    }
}

/// Decide como se ven los avisos con la app abierta (ver
/// `NotificationManager.foregroundPresentation(for:)`) y maneja los toques
/// en las notificaciones. Se instala una vez al arrancar la app (MonAviApp).
final class NotificationPresenter: NSObject, UNUserNotificationCenterDelegate {
    static let shared = NotificationPresenter()

    func install() {
        UNUserNotificationCenter.current().delegate = self
        NotificationManager.registerNotificationCategories()
    }

    // Se usan las versiones con completionHandler (no las async): iOS llama
    // a las async fuera del hilo principal y su completion tambien queda
    // fuera, lo que cierra la app con "Call must be made on main thread"
    // al tocar una notificacion. Aqui todo se resuelve en el hilo principal.
    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        // Con la app abierta no se interrumpe (1.0.3): ver
        // `NotificationManager.foregroundPresentation(for:)`.
        let options = NotificationManager.foregroundPresentation(for: notification.request.identifier)
        Task { @MainActor in
            // iOS no siempre vibra con la app abierta: solo el aviso de
            // prueba (el unico que suena en primer plano) vibra a mano.
            if options.contains(.sound) {
                UINotificationFeedbackGenerator().notificationOccurred(.warning)
            }
            completionHandler(options)
        }
    }

    /// El usuario toco la notificacion: si trae un destino ("screen"),
    /// la app abre esa pantalla (ej. Puntos al sumar puntos). Los botones
    /// del aviso de un pago fijo ("Sí, ya lo pagué" / "Recordarme más
    /// tarde") se resuelven aqui; se le avisa a iOS que termino solo
    /// despues de registrar el movimiento.
    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        let content = response.notification.request.content
        let action = response.actionIdentifier
        let typedText = (response as? UNTextInputNotificationResponse)?.userText ?? ""
        Task { @MainActor in
            switch action {
            case NotificationManager.recurringConfirmAction:
                let idString = content.userInfo[NotificationManager.recurringIdKey] as? String
                await NotificationManager.confirmRecurringFromNotification(idString: idString)
            case NotificationManager.savingsTransferAction:
                NotificationRouter.shared.open(screen: "account_transfer", userInfo: content.userInfo)
            case NotificationManager.savingsNotYetAction:
                await NotificationManager.snoozeSavingsAvailability(userInfo: content.userInfo)
            case NotificationManager.suggestedSameAction,
                 NotificationManager.suggestedOtherAction,
                 NotificationManager.suggestedNotYetAction,
                 NotificationManager.suggestedDismissAction:
                await NotificationManager.handleSuggestedRecurring(action: action, userInfo: content.userInfo, typedText: typedText)
            case NotificationManager.recurringOtherAmountAction:
                let idString = content.userInfo[NotificationManager.recurringIdKey] as? String
                await NotificationManager.confirmRecurringFromNotification(idString: idString, typedAmount: typedText)
            case NotificationManager.recurringSnoozeAction:
                NotificationManager.snoozeRecurring(content)
            case DetectedMovementActions.registerAction:
                await DetectedMovementActions.registerFromNotification(
                    idString: content.userInfo[DetectedMovementActions.idKey] as? String
                )
            case DetectedMovementActions.dismissAction:
                DetectedMovementActions.dismiss(idString: content.userInfo[DetectedMovementActions.idKey] as? String)
            default:
                let screen = content.userInfo["screen"] as? String
                NotificationRouter.shared.open(screen: screen, userInfo: content.userInfo)
            }
            completionHandler()
        }
    }
}

extension Notification.Name {
    /// Se registro un pago fijo desde el boton de la notificacion: Hoy se
    /// recarga si esta abierta.
    static let recurringLoggedFromNotification = Notification.Name("MonAviRecurringLoggedFromNotification")
}
