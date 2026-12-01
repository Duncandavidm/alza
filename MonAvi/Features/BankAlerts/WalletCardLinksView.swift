import SwiftUI

/// «Tus tarjetas» (1.1.2): qué cuenta de MonAvi usa cada tarjeta de Wallet
/// (o cada aviso del banco por sus 4 dígitos). El enlace se crea solo la
/// primera vez que se revisa un pago de esa tarjeta; aquí se cambia o se quita.
struct WalletCardLinksView: View {
    @ObservedObject private var store = DetectedMovementStore.shared
    @State private var accounts: [Account] = []
    @State private var isLoading = true

    var body: some View {
        List {
            if store.cardLinks.isEmpty {
                Section {
                    Text("Todavía no hay tarjetas enlazadas. Cuando revises el primer «Pago detectado» de una tarjeta, elige su cuenta y deja activado «Usar siempre esta cuenta».")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
            } else {
                Section {
                    ForEach(store.cardLinks) { link in
                        Picker(selection: binding(for: link)) {
                            ForEach(accounts) { account in
                                Text(account.name).tag(account.id)
                            }
                            if !accounts.contains(where: { $0.id == link.accountId }) {
                                Text("Cuenta borrada").tag(link.accountId)
                            }
                        } label: {
                            Label(link.label, systemImage: "creditcard.fill")
                        }
                        .disabled(isLoading)
                    }
                    .onDelete { offsets in
                        let links = store.cardLinks
                        for index in offsets { store.forget(card: links[index].key) }
                    }
                } footer: {
                    Text("Cada pago con esa tarjeta llega a esta cuenta. Desliza para quitar un enlace.")
                }
            }

            Section {
                Text("Para que MonAvi sepa con qué tarjeta pagaste, en la automatización de Atajos elige la variable **Tarjeta o pase** en «Tarjeta (opcional)».")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
        .navigationTitle("Tus tarjetas")
        .navigationBarTitleDisplayMode(.inline)
        .task { await loadAccounts() }
    }

    private func binding(for link: DetectedMovementStore.CardLink) -> Binding<UUID> {
        Binding(
            get: { link.accountId },
            set: { store.remember(card: link.key, label: link.label, accountId: $0) }
        )
    }

    private func loadAccounts() async {
        defer { isLoading = false }
        guard let session = try? await SupabaseManager.shared.client.auth.session else { return }
        accounts = (try? await SupabaseManager.shared.client
            .from("accounts")
            .select()
            .eq("user_id", value: session.user.id)
            .order("created_at", ascending: true)
            .execute()
            .value) ?? []
    }
}
