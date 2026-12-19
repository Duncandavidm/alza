import SwiftUI

struct RootView: View {
    @EnvironmentObject private var appState: AppState
    @Environment(\.scenePhase) private var scenePhase
    @ObservedObject private var lock = BiometricLock.shared
    @ObservedObject private var celebrations = CelebrationCenter.shared
    @ObservedObject private var savingsAutomation = SavingsAutomation.shared
    @ObservedObject private var extraIncome = ExtraIncomeAdvisor.shared
    /// Tapa de privacidad sin Face ID: se pone al ir al fondo, se quita al volver.
    @State private var privacyCover = false
    @ObservedObject private var homeReadiness = HomeReadiness.shared

    /// Que pantalla toca mostrar. Todos los estados de "todavia no se
    /// sabe" caen en `.loading`, asi la misma BrandLoadingView se queda
    /// en pantalla (sin reiniciar su animacion) mientras se resuelven
    /// sesion -> MFA -> suscripcion -> onboarding.
    private enum Screen: Hashable {
        case loading
        case auth
        case mfaChallenge
        case onboarding
        case paywall
        case dashboard
        case loadFailed
    }

    private var screen: Screen {
        if appState.isLoadingSession { return .loading }
        if !appState.isSignedIn || appState.isHoldingAuthScreen { return .auth }
        if appState.mfaStatus == .unknown { return .loading }
        if appState.mfaStatus == .challengeRequired { return .mfaChallenge }
        if appState.onboardingStatus == .unknown { return .loading }
        if appState.onboardingStatus == .failed { return .loadFailed }
        if appState.onboardingStatus == .pending { return .onboarding }
        // Mientras se esta consultando la suscripcion (y todavia no hay
        // un estado conocido) no se muestra el paywall, para que no
        // "parpadee" antes del dashboard. Si la consulta falla, el estado
        // queda en .unknown pero ya sin consulta en curso -> paywall como
        // antes.
        if appState.subscriptionStatus == .unknown && appState.isCheckingSubscription { return .loading }
        if !appState.subscriptionStatus.isEntitled { return .paywall }
        return .dashboard
    }

    var body: some View {
        // El contenido va en una caja (AnyView) para que los modificadores
        // de abajo no copien todas las pantallas en la pila del hilo
        // principal (1 MB en el iPhone; ver DashboardTabView).
        AnyView(screenStack)
        // Idioma nuevo (Ajustes > Idioma): toda la app se vuelve a armar en
        // ese idioma, como recien abierta.
        .id(appState.languageRevision)
        .overlay {
            if appState.isRestartingForLanguage {
                BrandLoadingView()
                    .transition(.opacity)
            }
        }
        .animation(.easeInOut(duration: 0.3), value: appState.isRestartingForLanguage)
        .animation(.easeInOut(duration: 0.35), value: screen)
        .overlay {
            // Bloqueo con Face ID (Ajustes > Seguridad). Nunca encima de la
            // pantalla de error: "Cerrar sesión" tiene que quedar a mano.
            if lock.isEnabled && screen != .auth && screen != .loading && screen != .loadFailed {
                if lock.isLocked {
                    BiometricLockView(lock: lock, interactive: true)
                        .transition(.opacity)
                } else if scenePhase != .active {
                    BiometricLockView(lock: lock, interactive: false)
                }
            } else if privacyCover && !lock.isAuthenticating
                        && (screen == .dashboard || screen == .onboarding) {
                // Sin Face ID igual se tapan saldos y montos en el selector
                // de apps. Entra y sale con un fundido corto, sin parpadeo.
                BiometricLockView(lock: lock, interactive: false)
                    .transition(.opacity)
            }
        }
        .animation(.easeInOut(duration: 0.25), value: lock.isLocked)
        // Fiestas (meta de ahorro, mes en presupuesto, mision cumplida).
        .celebration($celebrations.event)
        // «Págate primero» (1.1.5): entró un ingreso, ¿apartas el 10%?
        .alert(
            L("¿Te pagas primero?"),
            isPresented: Binding(
                get: { savingsAutomation.offer != nil && screen == .dashboard },
                set: { if !$0 { savingsAutomation.decline() } }
            ),
            presenting: savingsAutomation.offer
        ) { offer in
            Button(L("Apartar %@", offer.amount.formatted(.appCurrency))) {
                Task { await savingsAutomation.accept(offer) }
            }
            Button(L("Ahora no"), role: .cancel) { savingsAutomation.decline() }
            Button(L("No volver a preguntar")) { savingsAutomation.neverAskAgain() }
        } message: { offer in
            // Menos del 10 %: es lo que le cabe con sus pagos fijos y deudas.
            if offer.amount < (SavingsAutomationMath.payYourselfFirstAmount(income: offer.income) ?? 0) {
                Text(L("Entraron %@. Aparta %@ para «%@»: es lo que te cabe hoy con tus pagos fijos y deudas.", offer.income.formatted(.appCurrency), offer.amount.formatted(.appCurrency), offer.goal.name))
            } else {
                Text(L("Entraron %@. Aparta el 10%% para «%@» antes de gastarlo.", offer.income.formatted(.appCurrency), offer.goal.name))
            }
        }
        // Ingreso extra (1.1.7): qué hacer con ese dinero.
        .alert(
            extraIncome.offer.map { ExtraIncomeLogic.title($0.plan, monthly: false) } ?? "",
            isPresented: Binding(
                get: { extraIncome.offer != nil && screen == .dashboard },
                set: { if !$0, let offer = extraIncome.offer { extraIncome.dismiss(offer) } }
            ),
            presenting: extraIncome.offer
        ) { offer in
            if offer.plan.hasActions {
                Button(L("Hacerlo")) { Task { await extraIncome.accept(offer) } }
                Button(L("Ahora no"), role: .cancel) { extraIncome.dismiss(offer) }
                Button(L("No volver a preguntar")) { extraIncome.neverAskAgain() }
            } else {
                Button(L("Entendido"), role: .cancel) { extraIncome.dismiss(offer) }
            }
        } message: { offer in
            Text(ExtraIncomeLogic.message(offer.plan))
        }
        .onChange(of: scenePhase) { _, phase in
            lock.handleScenePhase(phase)
            if phase == .background {
                privacyCover = true
            } else if phase == .inactive && !privacyCover {
                // Al deslizar hacia el selector de apps la app queda
                // inactiva y su tarjeta se ve en vivo: se tapa ya.
                withAnimation(.easeIn(duration: 0.15)) { privacyCover = true }
            } else if phase == .active && privacyCover {
                withAnimation(.easeOut(duration: 0.3)) { privacyCover = false }
            }
            if phase == .active { checkBenefitsCelebration() }
        }
        .onChange(of: screen) { old, new in
            // Recien inicio sesion con su clave o Apple: no pedir Face ID encima.
            if old == .auth && new != .auth { lock.clearAfterSignIn() }
            if old == .dashboard && new != .dashboard { HomeReadiness.shared.reset() }
            if new == .dashboard { checkBenefitsCelebration() }
        }
        // Terminó la prueba gratis y empezó el plan pagado.
        .onChange(of: appState.isInFreeTrial) { _, _ in checkBenefitsCelebration() }
        .onChange(of: lock.isLocked) { _, locked in
            if !locked { checkBenefitsCelebration() }
        }
        // Se cerró la cámara después de guardar una factura.
        .onReceive(NotificationCenter.default.publisher(for: .invoiceScanSessionEnded)) { _ in
            checkBenefitsCelebration()
        }
    }

    /// «¡Desbloqueaste tus beneficios!» si toca (plan pagado + factura).
    private func checkBenefitsCelebration() {
        guard screen == .dashboard, !appState.isInFreeTrial, !lock.isLocked else { return }
        let userId = appState.currentUserId
        Task { await BenefitsCelebration.check(userId: userId) }
    }
    private var screenStack: some View {
        ZStack {
            switch screen {
            case .loading:
                // La animación de carga va abajo, fuera del switch.
                Color.clear
            case .auth:
                AuthView()
                    .transition(.opacity)
            case .mfaChallenge:
                MFAChallengeView()
                    .transition(.opacity)
            case .onboarding:
                OnboardingView()
                    .transition(.opacity)
            case .paywall:
                PaywallView(subscriptionStore: appState.subscriptionStore)
                    .transition(.opacity)
            case .dashboard:
                DashboardTabView()
                    // Pais/moneda nuevos: se redibuja todo con la moneda nueva.
                    .id(appState.country)
                    .transition(.opacity)
                    // Si algo tarda, Hoy se muestra igual a los `maxWait` segundos.
                    .task {
                        try? await Task.sleep(nanoseconds: UInt64(HomeReadiness.maxWait * 1_000_000_000))
                        homeReadiness.markReady()
                    }
            case .loadFailed:
                StartupErrorView()
                    .transition(.opacity)
            }

            // Una sola animación de carga desde el arranque hasta que Hoy
            // está completo (HomeReadiness). Antes eran dos (la de carga y
            // otra encima de Hoy) que se cruzaban y la animación volvía a
            // empezar: eso se veía como un parpadeo al abrir la app.
            if showsBrandLoading {
                BrandLoadingView()
                    .transition(.opacity)
                    .zIndex(1)
            }
        }
    }

    private var showsBrandLoading: Bool {
        screen == .loading || (screen == .dashboard && !homeReadiness.isReady)
    }
}

/// No se pudo terminar de cargar la cuenta al abrir la app (p. ej. sin
/// conexion). Antes esto dejaba la pantalla de carga para siempre, sin
/// ningun boton; ahora siempre hay salida.
private struct StartupErrorView: View {
    @EnvironmentObject private var appState: AppState
    @State private var isWorking = false

    var body: some View {
        ZStack {
            BrandLoadingView(message: L("No pudimos cargar tu cuenta"))

            VStack(spacing: 12) {
                Spacer()
                Text("Revisa tu conexión a internet e inténtalo de nuevo.")
                    .font(.footnote)
                    .foregroundStyle(MonAviBrand.onDarkSurface.opacity(0.85))
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 32)

                Button {
                    Task {
                        isWorking = true
                        await appState.retryLoading()
                        isWorking = false
                    }
                } label: {
                    Text("Reintentar")
                        .font(.system(.headline, design: MonAviBrand.fontDesign))
                        .frame(maxWidth: .infinity)
                        .frame(height: 52)
                }
                .buttonStyle(.borderedProminent)
                .tint(.white)
                .foregroundStyle(MonAviBrand.primary)

                Button("Cerrar sesión") {
                    Task {
                        isWorking = true
                        await appState.signOut()
                        isWorking = false
                    }
                }
                .font(.system(.subheadline, design: MonAviBrand.fontDesign))
                .foregroundStyle(MonAviBrand.onDarkSurface)
            }
            .disabled(isWorking)
            .padding(.horizontal, 32)
            .padding(.bottom, 48)
        }
    }
}
