import SwiftUI
import UIKit

/// El estudio financiero inicial: pasos cortos que arman el panorama
/// completo del usuario (datos personales, ingresos fijos/variables,
/// cuentas fijas, suscripciones, deudas, ahorros, tolerancia al riesgo y
/// metas) para que el resto de MonAvi pueda aconsejar desde el primer dia,
/// inspirado en el detalle del prompt original de la version web.
struct OnboardingView: View {
    @EnvironmentObject private var appState: AppState
    @StateObject private var viewModel = OnboardingViewModel()
    @State private var step = 0
    /// Para la animación: hacia adelante entra por la derecha.
    @State private var goingForward = true
    /// Todo guardado: fiesta de bienvenida antes de entrar a la app.
    @State private var isCelebrating = false

    private let totalSteps = 16

    var body: some View {
        NavigationStack {
            ZStack {
                background
                VStack(spacing: 0) {
                    header
                    Form {
                        switch step {
                        case 0: welcomeStep
                        case 1: personalInfoStep
                        case 2: accountStep
                        case 3: fixedIncomeStep
                        case 4: variableIncomeStep
                        case 5: commonBillsStep
                        case 6: subscriptionsStep
                        case 7: otherFixedItemsStep
                        case 8: debtsStep
                        case 9: savingsStep
                        case 10: riskToleranceStep
                        case 11: shortTermGoalsStep
                        case 12: longTermGoalsStep
                        case 13: budgetsStep
                        case 14: shortcutsStep
                        default: summaryStep
                        }
                    }
                    .scrollContentBackground(.hidden)
                    .scrollDismissesKeyboard(.interactively)
                    .id(step)
                    .transition(.push(from: goingForward ? .trailing : .leading))
                }
            }
            .safeAreaInset(edge: .bottom) { bottomBar }
            .toolbar(.hidden, for: .navigationBar)
            .alert("Algo salió mal", isPresented: .constant(viewModel.errorMessage != nil)) {
                Button("OK") { viewModel.errorMessage = nil }
            } message: {
                Text(viewModel.errorMessage ?? "")
            }
        }
        .interactiveDismissDisabled()
        .overlay {
            if isCelebrating {
                OnboardingCelebrationView(name: viewModel.fullName.trimmingCharacters(in: .whitespaces)) {
                    appState.markOnboardingCompleted()
                }
                .transition(.opacity)
            }
        }
        .animation(.easeInOut(duration: 0.35), value: isCelebrating)
    }

    // MARK: - Marco

    private var background: some View {
        ZStack {
            Color(.systemGroupedBackground)
            LinearGradient(
                colors: [MonAviBrand.primary.opacity(0.14), Color(.systemGroupedBackground).opacity(0)],
                startPoint: .top,
                endPoint: .center
            )
        }
        .ignoresSafeArea()
    }

    private var header: some View {
        let info = stepInfo(step)
        return VStack(alignment: .leading, spacing: 14) {
            HStack {
                Button {
                    go(-1)
                } label: {
                    Image(systemName: "chevron.left")
                        .font(.body.weight(.semibold))
                        .foregroundStyle(.primary)
                        .frame(width: 40, height: 40)
                        .background(Circle().fill(Color(.secondarySystemGroupedBackground)))
                }
                .buttonStyle(.plain)
                .opacity(step > 0 ? 1 : 0)
                .disabled(step == 0)
                .accessibilityLabel(Text("Atrás"))

                Spacer()

                Text(L("Paso %@ de %@", "\(step + 1)", "\(totalSteps)"))
                    .font(.footnote.weight(.semibold))
                    .foregroundStyle(.secondary)
                    .monospacedDigit()
            }

            GeometryReader { geometry in
                ZStack(alignment: .leading) {
                    Capsule().fill(MonAviBrand.primary.opacity(0.15))
                    Capsule()
                        .fill(MonAviBrand.primary)
                        .frame(width: geometry.size.width * Double(step + 1) / Double(totalSteps))
                }
            }
            .frame(height: 6)
            .animation(.snappy, value: step)

            HStack(spacing: 14) {
                Image(systemName: info.icon)
                    .font(.title2.weight(.semibold))
                    .foregroundStyle(.white)
                    .frame(width: 54, height: 54)
                    .background(
                        RoundedRectangle(cornerRadius: 16, style: .continuous)
                            .fill(MonAviBrand.headerGradient)
                    )
                    .shadow(color: MonAviBrand.primary.opacity(0.25), radius: 8, y: 4)
                VStack(alignment: .leading, spacing: 3) {
                    Text(info.title)
                        .font(.system(.title2, design: MonAviBrand.fontDesign, weight: .bold))
                        .fixedSize(horizontal: false, vertical: true)
                    Text(info.subtitle)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            .id(step)
            .transition(.opacity)
        }
        .padding(.horizontal, 20)
        .padding(.top, 8)
        .padding(.bottom, 2)
    }

    private var bottomBar: some View {
        let isLast = step == totalSteps - 1
        return Button {
            if isLast {
                Task { await finish() }
            } else {
                go(1)
            }
        } label: {
            HStack(spacing: 8) {
                if viewModel.isSaving {
                    ProgressView().tint(.white)
                } else {
                    Text(isLast ? LocalizedStringKey("Terminar") : LocalizedStringKey("Continuar"))
                    Image(systemName: isLast ? "checkmark" : "arrow.right")
                }
            }
            .font(.headline)
            .foregroundStyle(.white)
            .frame(maxWidth: .infinity)
            .padding(.vertical, 16)
            .background(Capsule().fill(MonAviBrand.primary))
            .shadow(color: MonAviBrand.primary.opacity(0.3), radius: 10, y: 4)
        }
        .buttonStyle(.plain)
        .disabled(viewModel.isSaving)
        .padding(.horizontal, 20)
        .padding(.top, 10)
        .padding(.bottom, 6)
        .background(.ultraThinMaterial)
    }

    private func go(_ delta: Int) {
        let next = min(max(step + delta, 0), totalSteps - 1)
        guard next != step else { return }
        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
        goingForward = delta > 0
        withAnimation(.snappy(duration: 0.35)) { step = next }
    }

    private struct StepInfo {
        let icon: String
        let title: LocalizedStringKey
        let subtitle: LocalizedStringKey
    }

    private func stepInfo(_ step: Int) -> StepInfo {
        switch step {
        case 0: return StepInfo(icon: "hand.wave.fill", title: "Bienvenido a MonAvi", subtitle: "Unas preguntas cortas y tu dinero queda organizado desde hoy.")
        case 1: return StepInfo(icon: "person.fill", title: "Sobre ti", subtitle: "Así te damos consejos para tu etapa de vida.")
        case 2: return StepInfo(icon: "building.columns.fill", title: "Tus cuentas", subtitle: "¿Dónde tienes tu dinero hoy?")
        case 3: return StepInfo(icon: "briefcase.fill", title: "Tu ingreso fijo", subtitle: "Tu salario o lo que recibes siempre igual.")
        case 4: return StepInfo(icon: "chart.line.uptrend.xyaxis", title: "Ingresos extra", subtitle: "Ventas, comisiones o trabajos por tu cuenta.")
        case 5: return StepInfo(icon: "house.fill", title: "Pagos del mes", subtitle: "Luz, agua, alquiler… te los recordamos a tiempo.")
        case 6: return StepInfo(icon: "play.rectangle.fill", title: "Suscripciones", subtitle: "Lo que se cobra solo cada mes.")
        case 7: return StepInfo(icon: "calendar.badge.clock", title: "Otros pagos fijos", subtitle: "Colegio, mesada, préstamos…")
        case 8: return StepInfo(icon: "creditcard.fill", title: "Tus deudas", subtitle: "Te decimos cuál conviene pagar primero.")
        case 9: return StepInfo(icon: "banknote.fill", title: "Tus ahorros", subtitle: "Lo que ya tienes guardado o invertido.")
        case 10: return StepInfo(icon: "chart.pie.fill", title: "Al invertir", subtitle: "¿Cuánto riesgo te sientes cómodo tomando?")
        case 11: return StepInfo(icon: "flag.fill", title: "Metas a corto plazo", subtitle: "Lo que quieres lograr este año.")
        case 12: return StepInfo(icon: "mountain.2.fill", title: "Metas a largo plazo", subtitle: "Lo que quieres lograr en 5 años o más.")
        case 13: return StepInfo(icon: "wallet.pass.fill", title: "Presupuestos", subtitle: "Un límite al mes para lo que más gastas.")
        case 14: return StepInfo(icon: "bolt.fill", title: "Registra sin esfuerzo", subtitle: "MonAvi anota contigo, aun sin abrir la app.")
        default: return StepInfo(icon: "sparkles", title: "Tu foto financiera", subtitle: "Así empiezas. Ahora a mejorarla juntos.")
        }
    }

    // MARK: - Pasos

    @ViewBuilder
    private var welcomeStep: some View {
        Section {
            VStack(alignment: .leading, spacing: 12) {
                Text("Organiza tu dinero y gana mientras lo haces.")
                    .font(.system(.title3, design: MonAviBrand.fontDesign, weight: .semibold))
                    .fixedSize(horizontal: false, vertical: true)
                VStack(alignment: .leading, spacing: 8) {
                    welcomePoint("Tus gastos, ingresos y deudas en un solo lugar")
                    welcomePoint("Consejos hechos para ti, no genéricos")
                    welcomePoint("Cashback y beneficios con tus facturas")
                }
            }
            .padding(.vertical, 6)
        }

        Section("¿Cómo te llamas?") {
            TextField("Tu nombre", text: $viewModel.fullName)
                .textContentType(.givenName)
                .onboardingInput()
        }

        if appState.offersCountryChoice {
            Section {
                CountryPicker(selection: $viewModel.country)
            } header: {
                Text("Elige tu país")
            } footer: {
                Text("Tus montos se mostrarán en \(viewModel.country.currencyName). El país y la moneda quedan fijos en tu cuenta.")
            }
            .onAppear { appState.applyCountry(viewModel.country) }
            .onChange(of: viewModel.country) { _, newValue in
                appState.applyCountry(newValue)
            }
        }
    }

    @ViewBuilder
    private var accountStep: some View {
        Section {
            LabeledField(label: L("Nombre")) {
                TextField("ej. Cuenta de banco, Efectivo", text: $viewModel.accountName)
                    .onboardingInput()
            }
            LabeledField(label: L("¿Cuánto tienes hoy ahí?")) {
                AmountField(placeholder: L("Saldo de hoy"), text: $viewModel.accountBalanceText)
                    .onboardingInput()
            }
        } header: {
            Text("Tu cuenta principal")
        } footer: {
            Text("Donde entra y sale la mayoría de tu dinero. Mira tu app del banco o cuenta tu efectivo: así tu saldo en MonAvi empieza igual al real.")
        }

        ForEach($viewModel.extraAccounts) { $account in
            Section {
                Picker("Tipo", selection: $account.type) {
                    ForEach(AccountDraft.types) { type in
                        Text(Self.accountTypeLabel(type)).tag(type)
                    }
                }
                .pickerStyle(.segmented)
                LabeledField(label: L("Nombre")) {
                    TextField("ej. Efectivo, Ahorros", text: $account.name)
                        .onboardingInput()
                }
                LabeledField(label: L("¿Cuánto tienes hoy ahí?")) {
                    AmountField(placeholder: L("Saldo de hoy"), text: $account.balanceText)
                        .onboardingInput()
                }
                Button(role: .destructive) {
                    withAnimation { viewModel.extraAccounts.removeAll { $0.id == account.id } }
                } label: {
                    Label("Quitar esta cuenta", systemImage: "trash")
                        .font(.subheadline)
                }
            } header: {
                Text("Otra cuenta")
            }
        }

        Section {
            Button {
                withAnimation { viewModel.extraAccounts.append(AccountDraft()) }
            } label: {
                Label("Agregar otra cuenta", systemImage: "plus.circle.fill")
                    .font(.body.weight(.semibold))
            }
        } footer: {
            Text("Otro banco, el efectivo o tus ahorros. Puedes agregar más después en Ajustes > Cuentas.")
        }
    }

    private func welcomePoint(_ text: LocalizedStringKey) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 8) {
            Image(systemName: "checkmark.circle.fill")
                .foregroundStyle(MonAviBrand.primary)
            Text(text)
                .foregroundStyle(.secondary)
                .fixedSize(horizontal: false, vertical: true)
        }
        .font(.subheadline)
    }

    private static func accountTypeLabel(_ type: AccountType) -> String {
        switch type {
        case .cash: return L("Efectivo")
        case .savings: return L("Ahorros")
        default: return L("Banco")
        }
    }

    private var fixedIncomeStep: some View {
        Section("¿Tienes un salario u otro ingreso fijo?") {
            Toggle("Si, tengo un ingreso fijo", isOn: $viewModel.hasFixedIncome)
            if viewModel.hasFixedIncome {
                Text("¿Cada cuánto te pagan?")
                    .font(.subheadline)
                Picker("¿Cada cuánto te pagan?", selection: $viewModel.fixedIncomeFrequency) {
                    ForEach(PayFrequency.allCases) { frequency in
                        Text(frequency.displayName).tag(frequency)
                    }
                }
                .pickerStyle(.segmented)

                AmountField(placeholder: viewModel.fixedIncomeFrequency.amountPlaceholder, text: $viewModel.fixedIncomeAmountText)
                    .onboardingInput()

                switch viewModel.fixedIncomeFrequency {
                case .monthly:
                    DayOfMonthField(label: L("Día de pago"), day: $viewModel.fixedIncomeDay)
                case .biweekly:
                    DayOfMonthField(label: L("Primera quincena"), day: $viewModel.fixedIncomeDay)
                    DayOfMonthField(label: L("Segunda quincena"), day: $viewModel.fixedIncomeSecondDay)
                    Text("Si el mes tiene menos días, contamos el último día del mes.")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                case .weekly:
                    Picker("Día de pago", selection: $viewModel.fixedIncomeWeekday) {
                        ForEach([2, 3, 4, 5, 6, 7, 1], id: \.self) { weekday in
                            Text(RecurringTransaction.weekdayName(weekday).capitalized).tag(weekday)
                        }
                    }
                case .daily:
                    Text("Te preguntaremos cada día en Hoy si ya lo recibiste, sin enviarte notificaciones.")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
        }
    }

    private var variableIncomeStep: some View {
        Section("¿Tienes otros ingresos que varían?") {
            Text("Ventas, trabajos independientes, comisiones — cosas que no son siempre el mismo monto.")
                .font(.caption)
                .foregroundStyle(.secondary)
            Toggle("Si, tengo ingresos variables", isOn: $viewModel.hasVariableIncome)
            if viewModel.hasVariableIncome {
                TextField("Cuéntame un poco (opcional)", text: $viewModel.variableIncomeNotes, axis: .vertical)
                    .lineLimit(3...6)
                    .onboardingInput()
            }
        }
    }

    private var commonBillsStep: some View {
        Section("¿Cuales de estas pagas cada mes?") {
            Text("Marca las que apliquen, cambia el nombre si no coincide, y pon cuánto pagas. Si te falta alguna, agrégala abajo.")
                .font(.caption)
                .foregroundStyle(.secondary)

            ForEach($viewModel.commonBills) { $bill in
                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        TextField("Nombre", text: $bill.name)
                        Spacer()
                        Toggle("", isOn: $bill.isEnabled)
                            .labelsHidden()
                    }
                    if bill.isEnabled {
                        AmountField(placeholder: L("Monto mensual"), text: $bill.amountText)
                            .onboardingInput()
                        DayOfMonthField(label: L("Día aproximado"), day: $bill.dayOfMonth)
                    }
                }
                .padding(.vertical, 2)
            }
            .onDelete { viewModel.commonBills.remove(atOffsets: $0) }

            Button {
                viewModel.commonBills.append(
                    CommonBillDraft(name: "", category: .other, isEnabled: true)
                )
            } label: {
                Label("Agregar otra cuenta", systemImage: "plus.circle")
            }
        }
    }

    private var subscriptionsStep: some View {
        Section("¿Qué suscripciones tienes?") {
            Text("Streaming, música, gimnasio, apps — lo que se cobre solo cada mes.")
                .font(.caption)
                .foregroundStyle(.secondary)

            ForEach($viewModel.subscriptions) { $item in
                VStack(alignment: .leading, spacing: 6) {
                    TextField("Nombre (ej. Streaming)", text: $item.name)
                        .onboardingInput()
                    AmountField(placeholder: L("Monto mensual"), text: $item.amountText)
                        .onboardingInput()
                    DayOfMonthField(label: L("Día de cobro"), day: $item.dayOfMonth)
                }
                .padding(.vertical, 2)
            }
            .onDelete { viewModel.subscriptions.remove(atOffsets: $0) }

            Button {
                viewModel.subscriptions.append(CustomFixedItemDraft())
            } label: {
                Label("Agregar suscripción", systemImage: "plus.circle")
            }
        }
    }

    private var otherFixedItemsStep: some View {
        Section("¿Otras cuentas fijas cada mes?") {
            Text("Colegio o matricula de tus hijos, mesada que das, préstamos — lo que se repita mes a mes.")
                .font(.caption)
                .foregroundStyle(.secondary)

            ForEach($viewModel.otherFixedItems) { $item in
                VStack(alignment: .leading, spacing: 6) {
                    TextField("Nombre (ej. Colegio)", text: $item.name)
                        .onboardingInput()
                    AmountField(placeholder: L("Monto mensual"), text: $item.amountText)
                        .onboardingInput()
                    DayOfMonthField(label: L("Día de pago"), day: $item.dayOfMonth)
                }
                .padding(.vertical, 2)
            }
            .onDelete { viewModel.otherFixedItems.remove(atOffsets: $0) }

            Button {
                viewModel.otherFixedItems.append(CustomFixedItemDraft())
            } label: {
                Label("Agregar cuenta fija", systemImage: "plus.circle")
            }
        }
    }

    private var personalInfoStep: some View {
        Section("Tu panorama personal") {
            Text("Esto nos ayuda a dar consejos acordes a tu etapa de vida, no genericos.")
                .font(.caption)
                .foregroundStyle(.secondary)

            TextField("Edad", text: $viewModel.ageText)
                .keyboardType(.numberPad)
                .onboardingInput()

            Picker("Estado civil", selection: $viewModel.maritalStatus) {
                Text("Prefiero no decir").tag(MaritalStatus?.none)
                ForEach(MaritalStatus.allCases) { status in
                    Text(status.displayName).tag(Optional(status))
                }
            }

            Picker("Género", selection: $viewModel.gender) {
                Text("Sin especificar").tag(ProfileGender?.none)
                ForEach(ProfileGender.allCases) { gender in
                    Text(gender.displayName).tag(Optional(gender))
                }
            }

            TextField("Cuántos dependen de ti (hijos, etc.)", text: $viewModel.dependentsCountText)
                .keyboardType(.numberPad)
                .onboardingInput()

            TextField("A qué te dedicas (ej. dueño de un negocio, empleado...)", text: $viewModel.occupation, axis: .vertical)
                .lineLimit(2...4)
                .onboardingInput()
        }
    }

    private var debtsStep: some View {
        Section("¿Tienes deudas activas?") {
            Text("Tarjetas de crédito, préstamos, sobregiros — con esto MonAvi te puede avisar cuál pagar primero según la tasa de interés y si está en mora.")
                .font(.caption)
                .foregroundStyle(.secondary)

            ForEach($viewModel.debts) { $debt in
                VStack(alignment: .leading, spacing: 6) {
                    LabeledField(label: L("Nombre de la deuda")) {
                        TextField("ej. Tarjeta de crédito, préstamo", text: $debt.creditor)
                            .onboardingInput()
                    }
                    LabeledField(label: L("¿Cuánto debes hoy?")) {
                        AmountField(placeholder: L("Saldo actual"), text: $debt.balanceText)
                            .onboardingInput()
                    }
                    LabeledField(label: L("Cupo total (si es tarjeta)")) {
                        AmountField(placeholder: "ej. 3000", text: $debt.creditLimitText)
                            .onboardingInput()
                    }
                    if let use = DebtDraftMath.utilization(debt) {
                        Text(L("Usas el %@ de tu cupo%@", FinancialSnapshot.percent(use), use > 0.3 ? L(" — lo ideal es usar menos del 30% del cupo") : ""))
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(use > 0.3 ? .orange : MonAviBrand.primary)
                    }
                    OptionalDayOfMonthField(label: L("Día de pago (opcional)"), text: $debt.paymentDayText)
                    LabeledField(label: L("Tasa de interés (opcional)")) {
                        HStack {
                            PercentField(placeholder: debt.interestPeriod == .annual ? "ej. 24" : "ej. 2", text: $debt.interestRateText)
                                .onboardingInput()
                            Picker("", selection: $debt.interestPeriod) {
                                ForEach(InterestPeriod.allCases) { period in
                                    Text(period.label).tag(period)
                                }
                            }
                            .pickerStyle(.segmented)
                            .frame(maxWidth: 170)
                        }
                    }
                    LabeledField(label: L("Pago mínimo (opcional)")) {
                        AmountField(placeholder: "ej. 60", text: $debt.minimumPaymentText)
                            .onboardingInput()
                    }
                    Toggle("Está en mora / atrasada", isOn: $debt.isOverdue)
                }
                .padding(.vertical, 6)
            }
            .onDelete { viewModel.debts.remove(atOffsets: $0) }

            Button {
                viewModel.debts.append(DebtDraft(creditor: viewModel.debts.isEmpty ? L("Tarjeta de crédito") : ""))
            } label: {
                Label("Agregar deuda", systemImage: "plus.circle")
            }
        }
    }

    @ViewBuilder
    private var budgetsStep: some View {
        Section {
            Text("Ponle un límite al mes a lo que más gastas. En Hoy verás cuánto llevas en cada uno, justo debajo del total del día.")
                .font(.caption)
                .foregroundStyle(.secondary)
            if viewModel.snapshot.freeMoney > 0 {
                Text("Después de tus pagos fijos te quedan unos \(FinancialSnapshot.money(viewModel.snapshot.freeMoney)) libres al mes.")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(MonAviBrand.primary)
            }
            ForEach($viewModel.budgets) { $budget in
                HStack(spacing: 8) {
                    Text(budget.emoji)
                    TextField("Nombre de la categoría", text: $budget.name)
                        .textInputAutocapitalization(.sentences)
                    AmountField(placeholder: L("Sin límite"), text: $budget.limitText)
                        .multilineTextAlignment(.trailing)
                        .frame(maxWidth: 140)
                }
            }
            .onDelete { viewModel.budgets.remove(atOffsets: $0) }

            Menu {
                ForEach(BudgetDraft.addable.filter { category in
                    !viewModel.budgets.contains { $0.trimmedName == category.rawValue }
                }) { category in
                    Button("\(category.emoji) \(category.rawValue)") {
                        viewModel.budgets.append(BudgetDraft(category: category))
                    }
                }
                Button("🏷️ Otra (escribe el nombre)") {
                    viewModel.budgets.append(BudgetDraft())
                }
            } label: {
                Label("Agregar categoría", systemImage: "plus.circle")
            }
        } header: {
            Text("¿Quieres agregar presupuestos?")
        } footer: {
            Text("Es opcional: deja vacío lo que no quieras limitar. Toca un nombre para cambiarlo o desliza para quitarlo. Puedes agregar o cambiar presupuestos cuando quieras en la pestaña Presupuestos.")
        }
    }

    /// «Registra sin esfuerzo»: muestra los atajos que ya tiene MonAvi
    /// (Centro de control, doble toque atrás, widgets y avisos del banco).
    /// Solo informa; se configuran después en Ajustes > Automatizaciones.
    private var shortcutsStep: some View {
        Section {
            ControlCenterShowcase()
                .listRowInsets(EdgeInsets(top: 12, leading: 12, bottom: 12, trailing: 12))
            Label("Botones en el Centro de control: «Anotar gasto» y «Escanear factura».", systemImage: "switch.2")
            Label("Toca dos veces atrás del iPhone y dilo con tu voz, aun con la pantalla bloqueada.", systemImage: "hand.tap.fill")
            Label("Widgets «Tu día» y «Escanear factura» en la pantalla de inicio y la bloqueada.", systemImage: "apps.iphone")
            Label("Los avisos de tu banco y tus pagos con tarjeta quedan listos para confirmar.", systemImage: "bell.badge.fill")
        } header: {
            Text("Registra sin esfuerzo")
        } footer: {
            Text("Configúralos cuando quieras en Ajustes > Automatizaciones.")
        }
        .font(.subheadline)
    }

    private var savingsStep: some View {
        Section("¿Tienes ahorros o inversiones actuales?") {
            Toggle("Si, tengo algo ahorrado", isOn: $viewModel.hasSavings)
            if viewModel.hasSavings {
                AmountField(placeholder: L("¿Cuánto tienes ahorrado/invertido?"), text: $viewModel.savingsAmountText)
                    .onboardingInput()
                TextField("¿Dónde lo tienes? (ej. Cuenta de ahorros, plazo fijo)", text: $viewModel.savingsNote)
                    .onboardingInput()
                Toggle("Está bloqueado hasta una fecha", isOn: $viewModel.savingsLocked)
                if viewModel.savingsLocked {
                    DatePicker("Disponible desde", selection: $viewModel.savingsAvailableOn, displayedComponents: .date)
                    Text("Plazo fijo, ahorro navideño… Ese día te preguntamos si ya está disponible. Si no tiene bloqueo, el dinero siempre está disponible.")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                Text("Lo verás como una cuenta más en Hoy y en Ajustes > Cuentas.")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
        }
    }

    private var riskToleranceStep: some View {
        Section("¿Qué tanto riesgo te sientes cómodo tomando al invertir?") {
            Picker("Tolerancia al riesgo", selection: $viewModel.riskTolerance) {
                Text("Prefiero no decir").tag(RiskTolerance?.none)
                ForEach(RiskTolerance.allCases) { tolerance in
                    Text(tolerance.displayName).tag(Optional(tolerance))
                }
            }
            .pickerStyle(.inline)
            .labelsHidden()
        }
    }

    private var shortTermGoalsStep: some View {
        Section("Tus metas a corto plazo (1 año)") {
            Text("Ej. crear un fondo de emergencia, liquidar una deuda, organizar el presupuesto.")
                .font(.caption)
                .foregroundStyle(.secondary)

            ForEach($viewModel.shortTermGoals) { $goal in
                TextField("Una meta", text: $goal.text)
                    .onboardingInput()
            }
            .onDelete { viewModel.shortTermGoals.remove(atOffsets: $0) }

            Button {
                viewModel.shortTermGoals.append(GoalDraft())
            } label: {
                Label("Agregar meta", systemImage: "plus.circle")
            }
        }
    }

    private var longTermGoalsStep: some View {
        Section("Tus metas a largo plazo (5+ años)") {
            Text("Ej. educacion de la familia, invertir en bienes raices, independencia financiera.")
                .font(.caption)
                .foregroundStyle(.secondary)

            ForEach($viewModel.longTermGoals) { $goal in
                TextField("Una meta", text: $goal.text)
                    .onboardingInput()
            }
            .onDelete { viewModel.longTermGoals.remove(atOffsets: $0) }

            Button {
                viewModel.longTermGoals.append(GoalDraft())
            } label: {
                Label("Agregar meta", systemImage: "plus.circle")
            }
        }
    }

    /// Ultimo paso: "Tu foto financiera" con todo lo que contesto y el plan
    /// para mejorar, antes de crear la cuenta y los pagos fijos.
    @ViewBuilder
    private var summaryStep: some View {
        FinancialSnapshotSections(snapshot: viewModel.snapshot, name: viewModel.fullName.trimmingCharacters(in: .whitespaces))

        Section {
            Text(L("Al tocar Terminar creamos tu cuenta \"%@\"%@, y anotamos tus pagos fijos para recordártelos%@.",
                   viewModel.accountName,
                   (viewModel.namedExtraAccounts.isEmpty ? "" : L(", tus otras cuentas")) + (viewModel.hasSavings ? L(" y tu cuenta de ahorros") : ""),
                   viewModel.budgets.contains { (OnboardingViewModel.amount($0.limitText) ?? 0) > 0 } ? L(", además de tus presupuestos del mes") : ""))
                .font(.footnote)
                .foregroundStyle(.secondary)
        }
    }

    private func finish() async {
        guard let userId = appState.currentUserId else { return }
        let success = await viewModel.finish(userId: userId)
        // 1.1.0: ya no se pide escanear la primera factura al terminar; la
        // persona recién empieza y todavía no ha gastado ni anotado ingresos.
        if success {
            // Primero la fiesta; al tocar "Empezar a ganar" entra a la app.
            isCelebrating = true
        }
    }
}

// MARK: - Fiesta de bienvenida

/// Al terminar el onboarding: lluvia de emojis y lo que viene (cashback,
/// beneficios, cupones). "Empezar a ganar" entra a la app.
private struct OnboardingCelebrationView: View {
    let name: String
    let onStart: () -> Void
    @State private var appeared = false

    var body: some View {
        ZStack {
            MonAviBrand.headerGradient
                .ignoresSafeArea()
            EmojiParty()

            VStack(spacing: 20) {
                Spacer()
                Text(verbatim: "🎁")
                    .font(.system(size: 84))
                    .scaleEffect(appeared ? 1 : 0.2)
                    .rotationEffect(.degrees(appeared ? 0 : -30))
                    .accessibilityHidden(true)

                VStack(spacing: 10) {
                    Text(name.isEmpty ? L("¡Todo listo!") : L("¡Todo listo, %@!", name))
                        .font(.system(.largeTitle, design: MonAviBrand.fontDesign, weight: .heavy))
                        .multilineTextAlignment(.center)
                    Text("Estás a punto de empezar a ganar premios.")
                        .font(.title3.weight(.semibold))
                        .multilineTextAlignment(.center)
                        .opacity(0.9)
                }
                .foregroundStyle(.white)
                .opacity(appeared ? 1 : 0)
                .offset(y: appeared ? 0 : 20)

                VStack(alignment: .leading, spacing: 14) {
                    perk("🧾", "Escanea tus facturas y gana cashback")
                    perk("🔓", "Desbloquea descuentos y bonos en comercios aliados")
                    perk("🏆", "Gana cupones por tus buenos hábitos")
                }
                .padding(20)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(
                    RoundedRectangle(cornerRadius: 22, style: .continuous)
                        .fill(Color.white.opacity(0.12))
                )
                .opacity(appeared ? 1 : 0)
                .offset(y: appeared ? 0 : 30)

                Spacer()

                Button(action: onStart) {
                    HStack(spacing: 8) {
                        Text("Empezar a ganar")
                        Image(systemName: "arrow.right")
                    }
                    .font(.headline)
                    .foregroundStyle(MonAviBrand.primaryDark)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 16)
                    .background(Capsule().fill(Color.white))
                    .shadow(color: .black.opacity(0.2), radius: 12, y: 6)
                }
                .buttonStyle(.plain)
                .opacity(appeared ? 1 : 0)
            }
            .padding(24)
        }
        .onAppear {
            UINotificationFeedbackGenerator().notificationOccurred(.success)
            withAnimation(.spring(response: 0.6, dampingFraction: 0.6).delay(0.15)) {
                appeared = true
            }
        }
    }

    private func perk(_ emoji: String, _ text: LocalizedStringKey) -> some View {
        HStack(spacing: 12) {
            Text(verbatim: emoji)
                .font(.title2)
                .accessibilityHidden(true)
            Text(text)
                .font(.body.weight(.semibold))
                .foregroundStyle(.white)
                .fixedSize(horizontal: false, vertical: true)
        }
    }
}

/// Lluvia de emojis de fiesta: primero un estallido desde abajo y luego
/// caen sin parar. Se dibuja en un Canvas (liviano).
private struct EmojiParty: View {
    private struct Particle {
        let emoji: String
        let x: Double        // 0...1 del ancho
        let delay: Double    // segundos
        let speed: Double    // puntos por segundo al caer
        let size: Double
        let sway: Double
        let spin: Double
        let burstAngle: Double
        let burstSpeed: Double
    }

    @State private var start = Date()
    private static let emojis = ["🎉", "🎊", "💸", "🧾", "🎁", "⭐️", "💚", "🥳", "💰", "🛍️", "✨", "🏆"]
    private let burst: [Particle]
    private let rain: [Particle]

    init() {
        func random(_ i: Int, _ k: Int) -> Double {
            let value = sin(Double(i) * 12.9898 + Double(k) * 78.233) * 43758.5453
            return value - value.rounded(.down)
        }
        func particle(_ i: Int) -> Particle {
            Particle(
                emoji: Self.emojis[Int(random(i, 1) * Double(Self.emojis.count)) % Self.emojis.count],
                x: random(i, 2),
                delay: random(i, 3) * 4,
                speed: 90 + random(i, 4) * 110,
                size: 22 + random(i, 5) * 18,
                sway: 0.6 + random(i, 6) * 1.6,
                spin: (random(i, 7) - 0.5) * 3,
                burstAngle: (-90 + (random(i, 8) - 0.5) * 110) * .pi / 180,
                burstSpeed: 480 + random(i, 9) * 420
            )
        }
        burst = (0..<28).map { particle($0) }
        rain = (100..<138).map { particle($0) }
    }

    var body: some View {
        TimelineView(.animation) { timeline in
            Canvas { context, size in
                let t = timeline.date.timeIntervalSince(start)

                // Estallido: salen desde abajo al centro y caen con gravedad.
                if t < 3.2 {
                    let gravity = 900.0
                    for p in burst {
                        let x = size.width / 2 + cos(p.burstAngle) * p.burstSpeed * t
                        let y = size.height * 0.92 + sin(p.burstAngle) * p.burstSpeed * t + 0.5 * gravity * t * t
                        draw(p, at: CGPoint(x: x, y: y), angle: p.spin * t, in: &context)
                    }
                }

                // Lluvia continua desde arriba.
                let fallHeight = size.height + 80
                for p in rain where t > p.delay * 0.4 {
                    let elapsed = t - p.delay * 0.4
                    let y = (elapsed * p.speed).truncatingRemainder(dividingBy: fallHeight) - 40
                    let x = p.x * size.width + sin(elapsed * p.sway) * 22
                    draw(p, at: CGPoint(x: x, y: y), angle: p.spin * elapsed, in: &context)
                }
            }
        }
        .allowsHitTesting(false)
        .ignoresSafeArea()
        .accessibilityHidden(true)
        .onAppear { start = Date() }
    }

    private func draw(_ p: Particle, at point: CGPoint, angle: Double, in context: inout GraphicsContext) {
        var copy = context
        copy.translateBy(x: point.x, y: point.y)
        copy.rotate(by: .radians(angle))
        copy.draw(copy.resolve(Text(verbatim: p.emoji).font(.system(size: p.size))), at: .zero)
    }
}
