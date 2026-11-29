import SwiftUI
import Supabase

/// Lo que devuelve household_overview (0106).
struct HouseholdOverview: Decodable, Equatable {
    struct Member: Decodable, Equatable, Identifiable {
        let userId: UUID
        let name: String?
        let isMe: Bool

        var id: UUID { userId }

        enum CodingKeys: String, CodingKey {
            case userId = "user_id"
            case name
            case isMe = "is_me"
        }
    }

    let inHousehold: Bool
    let inviteCode: String?
    let members: [Member]?

    enum CodingKeys: String, CodingKey {
        case inHousehold = "in_household"
        case inviteCode = "invite_code"
        case members
    }

    var partner: Member? { members?.first { !$0.isMe } }
}

@MainActor
final class CoupleViewModel: ObservableObject {
    @Published private(set) var overview: HouseholdOverview?
    @Published private(set) var accounts: [Account] = []
    @Published private(set) var budgets: [Budget] = []
    @Published private(set) var isWorking = false
    @Published var errorMessage: String?

    private let supabase = SupabaseManager.shared.client

    private struct RPCResult: Decodable {
        let ok: Bool
        let error: String?
    }

    func refresh(userId: UUID) async {
        do {
            overview = try await supabase.rpc("household_overview").execute().value
            accounts = try await supabase
                .from("accounts").select()
                .eq("user_id", value: userId)
                .order("created_at", ascending: true)
                .execute().value
            budgets = try await supabase
                .from("budgets").select()
                .eq("user_id", value: userId)
                .order("created_at", ascending: true)
                .execute().value
        } catch {
            errorMessage = L("No se pudo cargar: %@", error.localizedDescription)
        }
    }

    func create(userId: UUID) async {
        await run(userId: userId) {
            try await self.supabase.rpc("create_household").execute().value
        }
    }

    func join(code: String, userId: UUID) async {
        let cleaned = code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        guard cleaned.count == 6 else {
            errorMessage = L("El código tiene 6 letras y números.")
            return
        }
        await run(userId: userId) {
            try await self.supabase.rpc("join_household", params: ["p_code": cleaned]).execute().value
        }
        if overview?.inHousehold == true {
            CelebrationCenter.shared.celebrate(CelebrationEvent(
                emoji: "💞",
                title: L("¡Ya son pareja en MonAvi!"),
                message: L("Elige qué cuentas y presupuestos quieres compartir.")
            ))
        }
    }

    func leave(userId: UUID) async {
        await run(userId: userId) {
            try await self.supabase.rpc("leave_household").execute().value
        }
    }

    private func run(userId: UUID, _ call: @escaping () async throws -> RPCResult) async {
        isWorking = true
        defer { isWorking = false }
        do {
            let result = try await call()
            if !result.ok {
                errorMessage = result.error ?? L("Algo salió mal. Intenta de nuevo.")
            }
        } catch {
            errorMessage = L("Algo salió mal. Intenta de nuevo.")
        }
        await refresh(userId: userId)
    }

    private struct ShareParams: Encodable {
        let id: UUID
        let shared: Bool
        let key: String

        func encode(to encoder: Encoder) throws {
            var container = encoder.container(keyedBy: DynamicKey.self)
            try container.encode(id, forKey: DynamicKey(key))
            try container.encode(shared, forKey: DynamicKey("p_shared"))
        }
    }

    private struct DynamicKey: CodingKey {
        let stringValue: String
        init(_ value: String) { stringValue = value }
        init?(stringValue: String) { self.stringValue = stringValue }
        var intValue: Int? { nil }
        init?(intValue: Int) { nil }
    }

    func setShared(_ account: Account, _ shared: Bool, userId: UUID) async {
        do {
            try await supabase
                .rpc("set_account_shared", params: ShareParams(id: account.id, shared: shared, key: "p_account_id"))
                .execute()
        } catch {
            errorMessage = L("No se pudo cambiar: %@", error.localizedDescription)
        }
        await refresh(userId: userId)
    }

    func setShared(_ budget: Budget, _ shared: Bool, userId: UUID) async {
        do {
            try await supabase
                .rpc("set_budget_shared", params: ShareParams(id: budget.id, shared: shared, key: "p_budget_id"))
                .execute()
        } catch {
            errorMessage = L("No se pudo cambiar: %@", error.localizedDescription)
        }
        await refresh(userId: userId)
    }
}

/// Ajustes > Finanzas en pareja: una pareja de 2 que se une con un código.
/// Cada quien elige qué cuentas y presupuestos comparte; lo demás sigue
/// siendo solo suyo.
struct CoupleView: View {
    @EnvironmentObject private var appState: AppState
    @StateObject private var viewModel = CoupleViewModel()
    @State private var code = ""
    @State private var isConfirmingLeave = false
    @FocusState private var isCodeFocused: Bool

    var body: some View {
        List {
            if let overview = viewModel.overview {
                if overview.inHousehold {
                    householdSections(overview)
                } else {
                    introSections
                }
            } else {
                HStack {
                    Spacer()
                    ProgressView()
                    Spacer()
                }
                .listRowBackground(Color.clear)
            }
        }
        .navigationTitle("Finanzas en pareja")
        .navigationBarTitleDisplayMode(.inline)
        .task { await refresh() }
        .refreshable { await refresh() }
        .disabled(viewModel.isWorking)
        .alert("Algo salió mal", isPresented: Binding(get: { viewModel.errorMessage != nil }, set: { if !$0 { viewModel.errorMessage = nil } })) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(viewModel.errorMessage ?? "")
        }
        .confirmationDialog("¿Salir de la pareja?", isPresented: $isConfirmingLeave, titleVisibility: .visible) {
            Button("Salir", role: .destructive) {
                Task {
                    guard let userId = appState.currentUserId else { return }
                    await viewModel.leave(userId: userId)
                }
            }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text("Lo que compartiste deja de verse para tu pareja al instante. Tus cuentas y movimientos siguen siendo tuyos.")
        }
    }

    private func refresh() async {
        guard let userId = appState.currentUserId else { return }
        await viewModel.refresh(userId: userId)
    }

    // MARK: - Sin pareja

    @ViewBuilder
    private var introSections: some View {
        Section {
            VStack(spacing: 12) {
                Text(verbatim: "💞")
                    .font(.system(size: 56))
                Text("Ordenen el dinero juntos")
                    .font(.system(.title3, design: MonAviBrand.fontDesign, weight: .bold))
                Text("Compartan las cuentas y los presupuestos que quieran: los dos ven los saldos y los gastos al momento. Lo que no compartas sigue siendo solo tuyo.")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 8)

            Button {
                Task {
                    guard let userId = appState.currentUserId else { return }
                    await viewModel.create(userId: userId)
                }
            } label: {
                HStack(spacing: 8) {
                    Image(systemName: "person.2.fill")
                    Text("Crear nuestra pareja")
                }
                .font(.headline)
                .foregroundStyle(.white)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 14)
                .background(Capsule().fill(MonAviBrand.primary))
            }
            .buttonStyle(.plain)
            .listRowBackground(Color.clear)
            .listRowInsets(EdgeInsets(top: 4, leading: 0, bottom: 4, trailing: 0))
        }

        Section {
            VStack(spacing: 14) {
                // El texto se limpia al escribir (mayúsculas, solo letras y
                // números, máximo 6) desde el propio binding.
                TextField("ABC234", text: Binding(
                    get: { code },
                    set: { newValue in
                        code = String(newValue.uppercased().filter { $0.isASCII && ($0.isLetter || $0.isNumber) }.prefix(6))
                    }
                ))
                .focused($isCodeFocused)
                .keyboardType(.asciiCapable)
                .textInputAutocapitalization(.characters)
                .autocorrectionDisabled()
                .submitLabel(.join)
                .onSubmit { join() }
                .multilineTextAlignment(.center)
                .font(.system(size: 30, weight: .bold, design: .monospaced))
                .tracking(6)
                .padding(.vertical, 12)
                .background(
                    RoundedRectangle(cornerRadius: 14, style: .continuous)
                        .fill(Color(.tertiarySystemFill))
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 14, style: .continuous)
                        .stroke(isCodeFocused ? MonAviBrand.primary : Color.clear, lineWidth: 2)
                )
                .contentShape(Rectangle())
                .onTapGesture { isCodeFocused = true }

                Button(action: join) {
                    HStack(spacing: 8) {
                        Image(systemName: "heart.fill")
                        Text("Unirme a mi pareja")
                    }
                    .font(.headline)
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 14)
                    .background(Capsule().fill(code.count == 6 ? MonAviBrand.primary : Color.gray.opacity(0.4)))
                }
                .buttonStyle(.plain)
                .disabled(code.count != 6)
            }
            .padding(.vertical, 6)
        } header: {
            Text("¿Tu pareja ya te mandó un código?")
        } footer: {
            Text("Escribe las 6 letras y números que te mandó.")
        }
    }

    private func join() {
        guard code.count == 6 else { return }
        isCodeFocused = false
        Task {
            guard let userId = appState.currentUserId else { return }
            await viewModel.join(code: code, userId: userId)
        }
    }

    // MARK: - Con pareja

    @ViewBuilder
    private func householdSections(_ overview: HouseholdOverview) -> some View {
        Section {
            ForEach(overview.members ?? []) { member in
                HStack {
                    Image(systemName: member.isMe ? "person.crop.circle.fill" : "heart.circle.fill")
                        .foregroundStyle(MonAviBrand.primary)
                        .font(.title3)
                    Text(member.isMe ? L("Tú") : (member.name?.isEmpty == false ? member.name! : L("Tu pareja")))
                    Spacer()
                }
            }
        } header: {
            Text("Pareja")
        }

        if overview.partner == nil, let inviteCode = overview.inviteCode {
            Section {
                VStack(spacing: 10) {
                    Text("Invita a tu pareja con este código")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                    Text(verbatim: inviteCode)
                        .font(.system(size: 34, weight: .bold, design: .monospaced))
                        .tracking(6)
                        .textSelection(.enabled)
                    ShareLink(item: L("Únete a nuestras finanzas en pareja en MonAvi: abre Ajustes > Finanzas en pareja y escribe el código %@", inviteCode)) {
                        HStack(spacing: 8) {
                            Image(systemName: "square.and.arrow.up")
                            Text("Enviar invitación")
                        }
                        .font(.headline)
                        .foregroundStyle(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 13)
                        .background(Capsule().fill(MonAviBrand.primary))
                    }
                    .buttonStyle(.plain)
                    .padding(.top, 4)
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 8)
            } footer: {
                Text("Tu pareja abre MonAvi en su teléfono, va a Ajustes > Finanzas en pareja y escribe el código.")
            }
        }

        Section {
            if viewModel.accounts.isEmpty {
                Text("Todavía no tienes cuentas.")
                    .foregroundStyle(.secondary)
            }
            ForEach(viewModel.accounts) { account in
                Toggle(isOn: Binding(
                    get: { account.isShared },
                    set: { shared in
                        Task {
                            guard let userId = appState.currentUserId else { return }
                            await viewModel.setShared(account, shared, userId: userId)
                        }
                    }
                )) {
                    Label(account.name, systemImage: AccountIcon.symbol(for: account.type))
                }
                .tint(MonAviBrand.primary)
            }
        } header: {
            Text("Cuentas que compartes")
        } footer: {
            Text("Tu pareja ve el saldo y los movimientos de estas cuentas, y puede anotar gastos en ellas. Solo tú puedes dejar de compartirlas o eliminarlas.")
        }

        Section {
            if viewModel.budgets.isEmpty {
                Text("Todavía no tienes presupuestos.")
                    .foregroundStyle(.secondary)
            }
            ForEach(viewModel.budgets) { budget in
                Toggle(isOn: Binding(
                    get: { budget.isShared },
                    set: { shared in
                        Task {
                            guard let userId = appState.currentUserId else { return }
                            await viewModel.setShared(budget, shared, userId: userId)
                        }
                    }
                )) {
                    Text(verbatim: "\(CategoryDisplay.emoji(for: budget.category) ?? "🛍️") \(CategoryDisplay.label(for: budget.category))")
                }
                .tint(MonAviBrand.primary)
            }
        } header: {
            Text("Presupuestos que compartes")
        } footer: {
            Text("Un presupuesto compartido suma tus gastos y los que tu pareja anote en las cuentas compartidas.")
        }

        Section {
            Button("Salir de la pareja", role: .destructive) {
                isConfirmingLeave = true
            }
        }
    }
}
