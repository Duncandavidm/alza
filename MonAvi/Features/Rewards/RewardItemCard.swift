import SwiftUI

/// Tarjeta de un producto canjeable. El producto es lo principal: el
/// nombre del comercio arriba, la foto grande, y abajo el nombre del
/// producto, la descripcion, el costo y las acciones.
struct RewardItemCard: View {
    let item: RewardItem
    /// Saldo en la moneda del comercio (`item.currency`): centavos de
    /// cashback o puntos por habitos.
    let balance: Int
    let isRedeeming: Bool
    let onDirections: () -> Void
    let onRedeem: () -> Void

    private var missingPoints: Int {
        RewardsMath.pointsMissing(cost: item.pointsCost, balance: balance)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            merchantHeader
            RewardPhotoView(urlString: item.photoUrl, cornerRadius: 20, placeholderSymbol: item.kind.placeholderSymbol)
                .overlay(alignment: .topLeading) { remainingBadge }
            productInfo
            actions
        }
        .padding(16)
        .background(
            RoundedRectangle(cornerRadius: 24, style: .continuous)
                .fill(Color(.secondarySystemGroupedBackground))
        )
    }

    private var merchantHeader: some View {
        HStack(spacing: 10) {
            MerchantLogoView(urlString: item.merchant?.logoUrl, name: item.merchantName, size: 36)
            VStack(alignment: .leading, spacing: 1) {
                Text(item.merchantName)
                    .font(.system(.title3, design: MonAviBrand.fontDesign, weight: .bold))
                    .lineLimit(1)
                if let category = item.merchant?.category, !category.isEmpty {
                    Text(category)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
            }
            Spacer(minLength: 8)
            // Solo los comercios viejos en puntos llevan etiqueta: lo normal
            // (1.0.3) es cashback.
            if item.currency == .puntos {
                RewardCurrencyBadge(currency: item.currency)
            }
        }
    }

    /// "Quedan 5" sobre la foto si el canje tiene cupo.
    @ViewBuilder
    private var remainingBadge: some View {
        if let text = RewardsMath.remainingText(item.remaining) {
            Label(text, systemImage: "flame.fill")
                .font(.caption.weight(.bold))
                .padding(.horizontal, 10)
                .padding(.vertical, 5)
                .background(.orange, in: Capsule())
                .foregroundStyle(.white)
                .padding(10)
        }
    }

    private var productInfo: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .firstTextBaseline, spacing: 8) {
                Text(item.name)
                    .font(.headline)
                    .fixedSize(horizontal: false, vertical: true)
                Spacer(minLength: 8)
                RewardPointsPill(points: item.pointsCost, currency: item.currency)
            }
            if let description = item.itemDescription, !description.isEmpty {
                Text(description)
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            if let minPurchase = item.minPurchaseText {
                Label(minPurchase, systemImage: "cart")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
        }
    }

    private var actions: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 10) {
                Button(action: onDirections) {
                    Label("Cómo llegar", systemImage: "map.fill")
                        .lineLimit(1)
                        .minimumScaleFactor(0.75)
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
                .tint(MonAviBrand.primary)

                Button(action: onRedeem) {
                    Label(item.isUnlockable ? L("Desbloquear") : L("Canjear"),
                          systemImage: item.isUnlockable ? "lock.open.fill" : "gift.fill")
                        .lineLimit(1)
                        .minimumScaleFactor(0.75)
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .tint(MonAviBrand.primary)
                .disabled(missingPoints > 0 || isRedeeming)
            }
            .font(.subheadline.weight(.semibold))
            .controlSize(.large)
            .dynamicTypeSize(...DynamicTypeSize.xLarge)

            if missingPoints > 0 {
                RewardProgressBar(balance: balance, cost: item.pointsCost, currency: item.currency)
            }
        }
    }
}
