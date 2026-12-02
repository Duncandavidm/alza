import Foundation

/// Comercio aliado y su oferta activa — catalogo de solo lectura para la
/// app (se administra desde el panel admin o el Table Editor, ver
/// migracion 0024_card_linked_offers.sql).
struct PartnerMerchant: Codable, Identifiable, Hashable {
    let id: UUID
    var name: String
    var ruc: String
    var status: String
    /// Ficha publica del comercio (migracion 0031): logo, enlace de
    /// mapas, categoria y direccion. Opcionales — el panel las llena
    /// cuando el comercio entra al catalogo de canje.
    var logoUrl: String?
    var mapsUrl: String?
    var category: String?
    var address: String?
    let createdAt: Date
    let updatedAt: Date
    /// En que moneda canjea sus premios (migracion 0036): `cashback` o
    /// `puntos`. Opcional por si llega en null o un select no la trae —
    /// usa `currency`, que cae en `.cashback`.
    var rewardCurrency: RewardCurrency? = nil
    /// Otras sucursales del comercio (migracion 0076). La direccion de la
    /// ficha es la principal. nil/[] = una sola ubicacion.
    var branches: [MerchantBranch]? = nil
    /// Nombre de la sucursal principal (0109). nil = "Principal".
    var mainBranchName: String? = nil

    enum CodingKeys: String, CodingKey {
        case id
        case name
        case ruc
        case status
        case logoUrl = "logo_url"
        case mapsUrl = "maps_url"
        case category
        case address
        case createdAt = "created_at"
        case updatedAt = "updated_at"
        case rewardCurrency = "reward_currency"
        case branches = "merchant_branches"
        case mainBranchName = "main_branch_name"
    }

    /// Moneda de canje del comercio (cashback si no viene).
    var currency: RewardCurrency { rewardCurrency ?? .cashback }

    /// Sucursales extra ordenadas como en el panel.
    var sortedBranches: [MerchantBranch] {
        (branches ?? []).sorted { ($0.sortOrder ?? 0, $0.name) < ($1.sortOrder ?? 0, $1.name) }
    }
}

/// Una sucursal de un comercio aliado (`merchant_branches`, 0076).
struct MerchantBranch: Codable, Identifiable, Hashable {
    let id: UUID
    var name: String
    var address: String?
    var mapsUrl: String?
    var sortOrder: Int?

    enum CodingKeys: String, CodingKey {
        case id, name, address
        case mapsUrl = "maps_url"
        case sortOrder = "sort_order"
    }
}

enum PartnerOfferType: String, Codable {
    case percent
    case fixed
}

struct PartnerMerchantOffer: Codable, Identifiable, Hashable {
    let id: UUID
    let merchantId: UUID
    var offerType: PartnerOfferType
    var value: Decimal
    var minAmount: Decimal?
    var startsAt: Date
    var endsAt: Date?
    var budgetTotalPoints: Int?
    var budgetSpentPoints: Int
    var status: String

    enum CodingKeys: String, CodingKey {
        case id
        case merchantId = "merchant_id"
        case offerType = "offer_type"
        case value
        case minAmount = "min_amount"
        case startsAt = "starts_at"
        case endsAt = "ends_at"
        case budgetTotalPoints = "budget_total_points"
        case budgetSpentPoints = "budget_spent_points"
        case status
    }

    /// Texto corto para la tarjeta de la oferta ("5% de cashback" /
    /// "$0.80 de cashback por compra"). En ofertas fijas `value` son
    /// puntos = centavos de cashback.
    var summaryText: String {
        switch offerType {
        case .percent:
            return L("%@%% de cashback", "\(value.formatted(.number.precision(.fractionLength(0))))")
        case .fixed:
            return L("%@ de cashback por compra", "\(Cashback.format(cents: NSDecimalNumber(decimal: value).intValue))")
        }
    }
}

/// Lo que ve "Ofertas cerca": el comercio con su oferta activa ya unida
/// (nil si no tiene ninguna vigente ahorita).
struct PartnerOffer: Identifiable {
    let merchant: PartnerMerchant
    let offer: PartnerMerchantOffer?

    var id: UUID { merchant.id }
}
