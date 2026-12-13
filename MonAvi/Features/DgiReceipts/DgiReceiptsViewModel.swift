import Foundation
import Supabase

/// Texto claro por cada motivo de rechazo del parser — nunca un error
/// tecnico crudo en pantalla.
extension DgiUrlParseError {
    var userMessage: String {
        switch self {
        case .notDgiHost:
            return L("Ese código no es de una factura electrónica.")
        case .missingParams:
            return L("El código QR está incompleto.")
        case .notProduction:
            return L("Ese código es de ambiente de pruebas, no de una factura real.")
        case .cufeWrongLength, .cufeBadPrefix, .cufeMalformed:
            return L("El código de la factura (CUFE) no tiene el formato esperado.")
        case .ambienteMismatch, .jwtFieldMismatch:
            return L("Los datos del código QR no coinciden entre sí — podría estar alterado.")
        case .jwtMalformed:
            return L("No se pudo leer la firma del código QR.")
        }
    }
}

/// Lo que se arma despues de escanear y validar, antes de guardarlo —
/// el usuario todavia tiene que confirmar/editar el monto y la cuenta.
/// `id` = el CUFE: es el identificador real y unico de esta factura, asi
/// que sirve tal cual para `.sheet(item:)`.
struct ScanDraft: Identifiable {
    let parsed: ParsedDgiReceipt
    var merchant: Merchant?
    var amountText: String = ""
    var category: TransactionCategory?
    var mergeCandidate: FinanceTransaction?
    /// Sin uso: si la persona dice que es la factura de ese gasto, se une
    /// como `linkedTransaction` (ver ScanReviewView).
    var mergeWithCandidate: Bool = false
    /// «¿Te dieron factura?» despues de anotar un gasto a mano: la factura
    /// se une a ESE gasto (no se crea otro). Si el monto de la factura es
    /// distinto, el gasto se corrige al de la factura.
    var linkedTransaction: FinanceTransaction?

    /// Resultado de leer la factura completa (`lookup-dgi-receipt`).
    /// `.failed` = no se pudo leer: flujo manual de siempre.
    var lookup: DgiLookupOutcome = .failed
    /// Nombre del comercio segun la factura (si se pudo leer).
    var invoiceMerchantName: String?
    /// Fecha y hora real de la compra (si se pudo leer); si no, la fecha
    /// del QR.
    var authorizedAt: Date?
    /// Con el monto leido de la factura, el campo queda bloqueado hasta
    /// que el usuario toque "Editar".
    var isAmountEditable: Bool = true
    /// "Separar por categoría": un gasto por cada categoria del desglose.
    /// Si la factura trae productos de varias categorias, se separa sola.
    var splitByCategory: Bool = true
    /// Cuanto cashback gana segun los dias desde la compra (completo,
    /// mitad, cuarto o nada si es del mes pasado).
    var cashbackTier: DgiReceiptValidation.CashbackTier = .full

    var id: String { parsed.cufe }

    /// Nombre a mostrar / usar como descripcion del gasto.
    var merchantDisplayName: String? {
        invoiceMerchantName ?? merchant?.name
    }

    var invoiceDetails: DgiInvoiceDetails? {
        if case .confirmed(let details) = lookup { return details }
        return nil
    }

    var isDuplicate: Bool {
        if case .duplicate = lookup { return true }
        return false
    }

    /// Desglose por categoria (≥2) disponible para separar.
    var canSplitByCategory: Bool {
        guard let details = invoiceDetails else { return false }
        let distinct = Set(details.breakdown.filter { $0.amount > 0 }.map(\.categoryName))
        return distinct.count >= 2
    }

    /// Aplica lo que devolvio `lookup-dgi-receipt` al borrador.
    mutating func apply(_ outcome: DgiLookupOutcome) {
        lookup = outcome
        guard case .confirmed(let details) = outcome else { return }
        if let amount = details.amount, amount > 0 {
            amountText = DgiInvoiceLookupLogic.amountText(for: amount)
            isAmountEditable = false
        }
        if let name = details.merchantName {
            invoiceMerchantName = name
        }
        authorizedAt = details.authorizedAt
        // Categoria sugerida por los productos; si no se reconoce, la que
        // ya teniamos por el RUC del comercio (si habia).
        if let suggested = details.suggestedCategory {
            category = suggested
        }
    }
}

@MainActor
final class DgiReceiptsViewModel: ObservableObject {
    @Published private(set) var receipts: [DgiReceipt] = []
    @Published private(set) var isLoading = false
    @Published private(set) var hasConsented: Bool?
    @Published var errorMessage: String?

    private let repository = DgiReceiptsRepository.shared
    private let supabase = SupabaseManager.shared.client

    func refresh(userId: UUID) async {
        isLoading = true
        defer { isLoading = false }

        async let consentTask = fetchConsent(userId: userId)
        async let receiptsTask: [DgiReceipt] = (try? await repository.fetchAll(userId: userId)) ?? []

        hasConsented = await consentTask
        receipts = await receiptsTask
    }

    private func fetchConsent(userId: UUID) async -> Bool {
        struct Row: Decodable {
            let dgiScanConsentAt: Date?
            enum CodingKeys: String, CodingKey { case dgiScanConsentAt = "dgi_scan_consent_at" }
        }
        guard
            let row: Row = try? await supabase
                .from("profiles")
                .select("dgi_scan_consent_at")
                .eq("id", value: userId)
                .single()
                .execute()
                .value
        else { return false }
        return row.dgiScanConsentAt != nil
    }

    func giveConsent(userId: UUID) async {
        struct Update: Encodable {
            let dgiScanConsentAt: Date
            enum CodingKeys: String, CodingKey { case dgiScanConsentAt = "dgi_scan_consent_at" }
        }
        do {
            try await supabase
                .from("profiles")
                .update(Update(dgiScanConsentAt: Date()))
                .eq("id", value: userId)
                .execute()
            hasConsented = true
        } catch {
            errorMessage = L("No se pudo guardar tu confirmación: %@", "\(error.localizedDescription)")
        }
    }

    enum ScanProcessResult {
        case invalid(String)
        case ready(ScanDraft)
    }

    /// Todo lo que pasa ENTRE escanear y mostrar la pantalla de revision:
    /// parseo, validaciones de frescura/duplicado propio, y el intento de
    /// autocompletar comercio/categoria por RUC. Nunca toca la DGI real
    /// (eso es Fase 2).
    func processScan(raw: String, userId: UUID) async -> ScanProcessResult {
        let parsed: ParsedDgiReceipt
        switch CufeParser.parse(raw) {
        case .success(let value):
            parsed = value
        case .failure(let error):
            return .invalid(error.userMessage)
        }

        let cashbackTier: DgiReceiptValidation.CashbackTier
        switch DgiReceiptValidation.checkFreshness(fechaISO: parsed.fields.fechaISO) {
        case .future:
            return .invalid(L("Esta factura tiene fecha futura — revisa que sea el código correcto."))
        case .tooOld:
            return .invalid(L("Esta factura es de un mes anterior — solo se pueden registrar facturas del mes en curso (o del mes pasado durante los primeros %@ días del mes).", "\(DgiReceiptValidation.previousMonthGraceDays)"))
        case .invalidDate:
            return .invalid(L("No se pudo leer la fecha de la factura."))
        case .ok(let tier):
            cashbackTier = tier
        }

        if await repository.isAlreadyScannedByMe(cufe: parsed.cufe, userId: userId) {
            return .invalid(L("Ya escaneaste esta factura antes."))
        }

        let merchant = await repository.merchant(forRUC: parsed.fields.ruc)
        var draft = ScanDraft(parsed: parsed, merchant: merchant)
        draft.cashbackTier = cashbackTier
        if let categoryRaw = merchant?.category {
            draft.category = TransactionCategory(rawValue: categoryRaw)
        }
        return .ready(draft)
    }

    /// Escaneo rapido: igual que `processScan` + `lookupInvoice`, pero la
    /// consulta de la factura completa arranca apenas se sabe que la factura
    /// es valida y nueva, al mismo tiempo que se busca el comercio (antes iba
    /// una cosa despues de la otra). La duplicada se descarta antes, sin
    /// consultar a la DGI.
    func scanAndLookup(raw: String, userId: UUID) async -> ScanProcessResult {
        guard case .success(let parsed) = CufeParser.parse(raw),
              case .ok = DgiReceiptValidation.checkFreshness(fechaISO: parsed.fields.fechaISO),
              !(await repository.isAlreadyScannedByMe(cufe: parsed.cufe, userId: userId))
        else {
            // Invalida, vieja o duplicada: processScan arma el mensaje.
            return await processScan(raw: raw, userId: userId)
        }
        async let outcome = DgiInvoiceLookupService.lookup(cufe: parsed.cufe, timeoutSeconds: Self.lookupTimeout)
        let merchant = await repository.merchant(forRUC: parsed.fields.ruc)
        var draft = ScanDraft(parsed: parsed, merchant: merchant)
        if case .ok(let tier) = DgiReceiptValidation.checkFreshness(fechaISO: parsed.fields.fechaISO) {
            draft.cashbackTier = tier
        }
        if let categoryRaw = merchant?.category {
            draft.category = TransactionCategory(rawValue: categoryRaw)
        }
        draft.apply(await outcome)
        return .ready(draft)
    }

    /// Si la DGI tarda, no se hace esperar: la revision abre sin monto y el
    /// servidor lo completa al verificar la factura.
    static let lookupTimeout: Double = 8

    /// Lee la factura completa (monto, comercio, productos) para
    /// prellenar la revision. Nunca falla: si no se puede, el borrador
    /// queda igual y el usuario escribe el monto como siempre.
    func lookupInvoice(for draft: ScanDraft) async -> ScanDraft {
        let outcome = await DgiInvoiceLookupService.lookup(cufe: draft.parsed.cufe, timeoutSeconds: Self.lookupTimeout)
        var enriched = draft
        enriched.apply(outcome)
        return enriched
    }

    /// Se llama cuando el usuario ya escribio un monto, para ofrecer
    /// fusionar en vez de duplicar si hay algo parecido ese mismo dia.
    func mergeCandidate(for draft: ScanDraft, userId: UUID, amount: Decimal) async -> FinanceTransaction? {
        await repository.duplicateCandidate(
            userId: userId,
            date: draft.parsed.fields.fechaISODate,
            amount: amount
        )
    }

    /// Guarda el escaneo: fusiona con `mergeCandidate` si el usuario lo
    /// acepto, separa en un gasto por categoria si lo pidio, o crea un
    /// gasto nuevo. Siempre crea la fila de `dgi_receipts` como
    /// 'pendiente' (el cashback se acredita despues, en el servidor).
    func confirmScan(
        draft: ScanDraft,
        userId: UUID,
        accountId: UUID,
        amount: Decimal
    ) async throws {
        let occurredAt = draft.authorizedAt ?? draft.parsed.fields.fechaISODate
        // Sin monto (la DGI aun no la publica) tambien se guarda: el gasto
        // queda en $0 y el servidor lo actualiza con el valor de la DGI al
        // verificar la factura.
        let merchantName = draft.merchantDisplayName ?? "Factura \(draft.parsed.fields.ruc)"
        let splitLines: [DgiCategorySplitLine] = (draft.linkedTransaction == nil && draft.splitByCategory && draft.canSplitByCategory)
            ? DgiInvoiceLookupLogic.splitLines(breakdown: draft.invoiceDetails?.breakdown ?? [], total: amount)
            : []

        let transactionId: UUID
        if let linked = draft.linkedTransaction {
            if amount > 0 && linked.amount.magnitude != amount {
                try await TransactionsRepository.shared.update(
                    linked,
                    magnitude: amount,
                    movementType: linked.movementType,
                    category: linked.category,
                    description: linked.description
                )
            }
            transactionId = linked.id
            // Ya escaneó la factura de ese pago: el «Escanea la factura» sobra.
            NotificationManager.cancelReceiptScanReminder(transactionId: linked.id)
        } else if splitLines.count >= 2 {
            var createdIds: [UUID] = []
            for line in splitLines {
                let created = try await TransactionsRepository.shared.add(
                    NewTransaction(
                        userId: userId,
                        accountId: accountId,
                        amount: MovementType.gasto.signedAmount(from: line.amount),
                        movementType: .gasto,
                        category: line.category?.rawValue,
                        description: DgiInvoiceLookupLogic.splitDescription(merchant: merchantName, categoryName: line.categoryName),
                        occurredAt: occurredAt
                    )
                )
                createdIds.append(created.id)
            }
            let largest = DgiInvoiceLookupLogic.indexOfLargest(splitLines.map(\.amount)) ?? 0
            transactionId = createdIds[largest]
        } else if draft.mergeWithCandidate, let candidate = draft.mergeCandidate {
            transactionId = candidate.id
        } else {
            let created = try await TransactionsRepository.shared.add(
                NewTransaction(
                    userId: userId,
                    accountId: accountId,
                    amount: MovementType.gasto.signedAmount(from: amount),
                    movementType: .gasto,
                    category: draft.category?.rawValue,
                    description: merchantName,
                    occurredAt: occurredAt
                )
            )
            transactionId = created.id
        }

        _ = try await repository.add(
            NewDgiReceipt(
                userId: userId,
                transactionId: transactionId,
                merchantId: draft.merchant?.id,
                parsed: draft.parsed
            )
        )

        receipts = (try? await repository.fetchAll(userId: userId)) ?? receipts
    }

    func delete(_ receipt: DgiReceipt) async {
        do {
            try await repository.delete(receipt)
            receipts.removeAll { $0.id == receipt.id }
        } catch {
            errorMessage = L("No se pudo borrar: %@", "\(error.localizedDescription)")
        }
    }
}

private extension CufeFields {
    var fechaISODate: Date {
        DgiReceiptDateFormat.date(from: fechaISO)
    }
}
