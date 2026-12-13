import SwiftUI
import UIKit
import Supabase

/// «Ocultar mi correo» de Apple (0118). Apple siempre manda el mismo
/// usuario para el mismo Apple ID, pero si alguien ya tenía cuenta con su
/// correo y entra con Apple ocultándolo, Supabase le crea una cuenta nueva
/// vacía. Al ver ese correo oculto en una cuenta recién creada, la app
/// pregunta «¿Ya tenías cuenta?»: con su correo y un código de 6 dígitos
/// entra a su cuenta de siempre y el servidor le une el inicio con Apple.
enum AppleAccountLinkLogic {
    /// Dominio de los correos que crea Apple al ocultar el correo real.
    static let hiddenEmailDomain = "@privaterelay.appleid.com"
    /// Cuenta «recién creada»: solo a esas se les pregunta.
    static let newAccountWindow: TimeInterval = 10 * 60

    static func isHiddenAppleEmail(_ email: String?) -> Bool {
        guard let email else { return false }
        return email.trimmingCharacters(in: .whitespacesAndNewlines)
            .lowercased()
            .hasSuffix(hiddenEmailDomain)
    }

    /// Preguntar solo si Apple ocultó el correo y la cuenta se acaba de
    /// crear (quien ya usaba MonAvi con Apple vuelve a su cuenta solo).
    static func shouldAsk(email: String?, createdAt: Date, now: Date = Date()) -> Bool {
        isHiddenAppleEmail(email) && now.timeIntervalSince(createdAt) < newAccountWindow
    }

    static func isPlausibleEmail(_ email: String) -> Bool {
        let parts = email.split(separator: "@", omittingEmptySubsequences: false)
        return parts.count == 2 && !parts[0].isEmpty && parts[1].contains(".")
    }

    /// Supabase no manda código porque no hay cuenta con ese correo
    /// (`shouldCreateUser: false`).
    static func isNoAccountError(_ text: String) -> Bool {
        let lower = text.lowercased()
        return lower.contains("signups not allowed") || lower.contains("otp_disabled")
            || lower.contains("user not found") || lower.contains("user_not_found")
    }
}

@MainActor
final class AppleAccountLinkService {
    static let shared = AppleAccountLinkService()
    private let supabase = SupabaseManager.shared.client
    private init() {}

    /// Con la sesión de Apple (cuenta nueva): boleto de un uso.
    func startTicket() async throws -> String {
        try await supabase.rpc("start_apple_link").execute().value
    }

    /// Manda el código al correo de siempre. No crea cuentas.
    func sendCode(to email: String) async throws {
        try await supabase.auth.signInWithOTP(email: email, shouldCreateUser: false)
    }

    /// Entra a la cuenta de siempre (la sesión cambia a esa cuenta).
    func verify(email: String, code: String) async throws {
        _ = try await supabase.auth.verifyOTP(email: email, token: code, type: .email)
    }

    /// Ya en su cuenta: le pasa el inicio con Apple y borra la vacía.
    func finish(ticket: String) async throws {
        _ = try await supabase.rpc("finish_apple_link", params: ["p_ticket": ticket]).execute()
    }
}

@MainActor
final class AppleAccountLinkViewModel: ObservableObject {
    enum Step { case askEmail, enterCode }

    @Published private(set) var step: Step = .askEmail
    @Published var email = ""
    @Published var code = ""
    @Published private(set) var isWorking = false
    @Published private(set) var cooldownRemaining = 0
    @Published private(set) var didFinish = false
    @Published var errorMessage: String?

    private var ticket: String?
    private var sentTo = ""
    private var cooldownTask: Task<Void, Never>?
    private let service = AppleAccountLinkService.shared

    var resendTitle: String { EmailVerificationLogic.resendTitle(remainingSeconds: cooldownRemaining) }
    var canResend: Bool { cooldownRemaining == 0 && !isWorking }
    var sentExplanation: String { L("Te enviamos un código de 6 dígitos a %@.", sentTo) }

    func searchAccount() async {
        let trimmed = email.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        errorMessage = nil
        guard AppleAccountLinkLogic.isPlausibleEmail(trimmed) else {
            errorMessage = L("Escribe un correo valido.")
            return
        }
        guard !AppleAccountLinkLogic.isHiddenAppleEmail(trimmed) else {
            errorMessage = L("Escribe tu correo de siempre, no el que creó Apple.")
            return
        }
        isWorking = true
        defer { isWorking = false }
        do {
            if ticket == nil { ticket = try await service.startTicket() }
            try await service.sendCode(to: trimmed)
            sentTo = trimmed
            code = ""
            step = .enterCode
            startCooldown()
        } catch {
            let text = EmailVerificationLogic.errorText(error)
            if AppleAccountLinkLogic.isNoAccountError(text) {
                errorMessage = L("No encontramos una cuenta con ese correo. Revísalo o toca «Soy nuevo».")
            } else {
                errorMessage = EmailVerificationLogic.sendErrorMessage(forErrorText: text)
                if EmailVerificationLogic.isRecentlySent(errorMessage) {
                    sentTo = trimmed
                    step = .enterCode
                    startCooldown()
                }
            }
        }
    }

    func resend() async {
        guard canResend, !sentTo.isEmpty else { return }
        isWorking = true
        errorMessage = nil
        defer { isWorking = false }
        do {
            try await service.sendCode(to: sentTo)
            startCooldown()
        } catch {
            errorMessage = EmailVerificationLogic.sendErrorMessage(
                forErrorText: EmailVerificationLogic.errorText(error)
            )
            if EmailVerificationLogic.isRecentlySent(errorMessage) { startCooldown() }
        }
    }

    func changeEmail() {
        stop()
        cooldownRemaining = 0
        errorMessage = nil
        code = ""
        step = .askEmail
    }

    func codeChanged(_ newValue: String) {
        let sanitized = EmailVerificationLogic.sanitizedCode(newValue)
        if sanitized != newValue {
            code = sanitized
            return
        }
        if !sanitized.isEmpty { errorMessage = nil }
        if EmailVerificationLogic.isComplete(sanitized) {
            Task { await verify(sanitized) }
        }
    }

    private func verify(_ submitted: String) async {
        guard !isWorking, !didFinish else { return }
        isWorking = true
        defer { isWorking = false }
        do {
            try await service.verify(email: sentTo, code: submitted)
        } catch {
            UINotificationFeedbackGenerator().notificationOccurred(.error)
            errorMessage = EmailVerificationLogic.verifyErrorMessage(
                forErrorText: EmailVerificationLogic.errorText(error)
            )
            code = ""
            return
        }
        // Ya está en su cuenta de siempre. Si unir Apple falla, igual
        // entra; la próxima vez puede entrar con su correo.
        if let ticket {
            try? await service.finish(ticket: ticket)
        }
        UINotificationFeedbackGenerator().notificationOccurred(.success)
        stop()
        didFinish = true
    }

    private func startCooldown() {
        cooldownTask?.cancel()
        cooldownRemaining = EmailVerificationLogic.resendCooldownSeconds
        cooldownTask = Task { [weak self] in
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 1_000_000_000)
                guard let self, !Task.isCancelled else { return }
                if self.cooldownRemaining <= 1 {
                    self.cooldownRemaining = 0
                    return
                }
                self.cooldownRemaining -= 1
            }
        }
    }

    func stop() {
        cooldownTask?.cancel()
        cooldownTask = nil
    }
}

/// Se muestra justo después de entrar con Apple con el correo oculto, en
/// una cuenta recién creada. Mismo estilo que «Confirma tu correo».
struct AppleAccountLinkSheet: View {
    @Environment(\.dismiss) private var dismiss
    @StateObject private var viewModel = AppleAccountLinkViewModel()
    @FocusState private var focused: Bool

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    switch viewModel.step {
                    case .askEmail: askEmail
                    case .enterCode: enterCode
                    }

                    if let errorMessage = viewModel.errorMessage {
                        Text(errorMessage)
                            .font(.footnote)
                            .foregroundStyle(MonAviBrand.alert)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
                .padding(24)
            }
            .navigationTitle("Tu cuenta")
            .navigationBarTitleDisplayMode(.inline)
        }
        .presentationDetents([.large])
        .interactiveDismissDisabled(viewModel.isWorking)
        .onChange(of: viewModel.code) { _, newValue in
            viewModel.codeChanged(newValue)
        }
        .onChange(of: viewModel.step) { _, _ in focused = true }
        .onChange(of: viewModel.didFinish) { _, finished in
            if finished { dismiss() }
        }
        .onDisappear { viewModel.stop() }
    }

    private var askEmail: some View {
        VStack(alignment: .leading, spacing: 20) {
            Image(systemName: "person.crop.circle.badge.questionmark")
                .font(.system(size: 44))
                .foregroundStyle(MonAviBrand.primary)
                .accessibilityHidden(true)

            VStack(alignment: .leading, spacing: 8) {
                Text("¿Ya tenías cuenta en MonAvi?")
                    .font(.system(.title2, design: MonAviBrand.fontDesign, weight: .bold))
                Text("Elegiste ocultar tu correo con Apple. Si ya tenías cuenta, escribe tu correo y te enviamos un código para entrar a ella. Así siempre llegas a tu cuenta, entres con Apple o con tu correo.")
                    .font(.system(.subheadline, design: MonAviBrand.fontDesign))
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
            }

            TextField("Tu correo", text: $viewModel.email)
                .textContentType(.emailAddress)
                .keyboardType(.emailAddress)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .focused($focused)
                .padding(.horizontal, 16)
                .frame(height: 50)
                .background(RoundedRectangle(cornerRadius: 14).fill(Color(.secondarySystemBackground)))
                .onSubmit { Task { await viewModel.searchAccount() } }

            Button {
                Task { await viewModel.searchAccount() }
            } label: {
                Group {
                    if viewModel.isWorking {
                        ProgressView()
                    } else {
                        Text("Buscar mi cuenta")
                            .font(.system(.headline, design: MonAviBrand.fontDesign))
                    }
                }
                .frame(maxWidth: .infinity)
                .frame(height: 50)
            }
            .buttonStyle(.borderedProminent)
            .tint(MonAviBrand.primary)
            .disabled(viewModel.isWorking || viewModel.email.trimmingCharacters(in: .whitespaces).isEmpty)

            Button {
                dismiss()
            } label: {
                Text("Soy nuevo, empezar")
                    .font(.system(.subheadline, design: MonAviBrand.fontDesign, weight: .semibold))
                    .frame(maxWidth: .infinity)
                    .frame(height: 44)
            }
            .disabled(viewModel.isWorking)
        }
    }

    private var enterCode: some View {
        VStack(alignment: .leading, spacing: 20) {
            Image(systemName: "envelope.badge.fill")
                .font(.system(size: 44))
                .foregroundStyle(MonAviBrand.primary)
                .accessibilityHidden(true)

            VStack(alignment: .leading, spacing: 8) {
                Text("Revisa tu correo")
                    .font(.system(.title2, design: MonAviBrand.fontDesign, weight: .bold))
                Text(viewModel.sentExplanation)
                    .font(.system(.subheadline, design: MonAviBrand.fontDesign))
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
            }

            TextField("000000", text: $viewModel.code)
                .keyboardType(.numberPad)
                .textContentType(.oneTimeCode)
                .font(.system(size: 34, weight: .semibold, design: .monospaced))
                .multilineTextAlignment(.center)
                .focused($focused)
                .disabled(viewModel.isWorking)
                .frame(height: 64)
                .background(RoundedRectangle(cornerRadius: 14).fill(Color(.secondarySystemBackground)))
                .accessibilityLabel("Código de 6 dígitos")

            if viewModel.isWorking {
                HStack(spacing: 8) {
                    ProgressView()
                    Text("Verificando…")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }
            }

            HStack {
                Button {
                    Task { await viewModel.resend() }
                } label: {
                    Text(viewModel.resendTitle)
                        .font(.system(.subheadline, design: MonAviBrand.fontDesign, weight: .semibold))
                        .monospacedDigit()
                }
                .disabled(!viewModel.canResend)

                Spacer()

                Button("Cambiar correo") { viewModel.changeEmail() }
                    .font(.system(.subheadline, design: MonAviBrand.fontDesign))
                    .disabled(viewModel.isWorking)
            }

            Text("Puede tardar unos minutos en llegar. Revisa también la carpeta de spam o promociones.")
                .font(.caption)
                .foregroundStyle(.secondary)
        }
    }
}
