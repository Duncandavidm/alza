import SwiftUI

/// Muestra "Tu foto financiera": diagnóstico, números clave y el plan de
/// hasta 3 pasos. Va dentro de un Form/List (son Sections).
struct FinancialSnapshotSections: View {
    let snapshot: FinancialSnapshot
    var name: String = ""
    /// Al final del onboarding: decir donde volver a verlo.
    var showRevisitHint = true

    var body: some View {
        Section {
            VStack(alignment: .leading, spacing: 12) {
                if snapshot.hasEnoughData {
                    Text(name.isEmpty ? L("Tu salud financiera") : L("%@, tu salud financiera", name))
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.secondary)
                    HStack(spacing: 10) {
                        Text(snapshot.health.emoji)
                            .font(.system(size: 34))
                        Text(snapshot.health.title)
                            .font(.title.bold())
                            .foregroundStyle(snapshot.health.color)
                    }
                    Text(snapshot.health.summary)
                        .font(.subheadline)
                        .fixedSize(horizontal: false, vertical: true)
                    HealthLevelLadder(current: snapshot.health)
                        .padding(.top, 2)
                } else {
                    Text("🩺")
                        .font(.system(size: 44))
                    Text("Anota tus ingresos para conocer tu salud financiera")
                        .font(.title3.bold())
                        .fixedSize(horizontal: false, vertical: true)
                }
                Text(snapshot.sourceText)
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .padding(.vertical, 6)
        }

        if snapshot.hasEnoughData {
            Section {
                SnapshotLineRow(line: snapshot.nextStep, bold: true)
            } header: {
                if let next = snapshot.health.next {
                    Text(L("Para pasar a %@ %@", next.emoji, next.title))
                } else {
                    Text("Tu siguiente reto")
                }
            }

            Section("Lo que medimos") {
                ForEach(snapshot.indicators) { indicator in
                    HStack(spacing: 10) {
                        Circle()
                            .fill(indicator.level.color)
                            .frame(width: 10, height: 10)
                        Text(indicator.title)
                            .font(.subheadline)
                        Spacer(minLength: 8)
                        Text(indicator.value)
                            .font(.subheadline.weight(.semibold))
                            .multilineTextAlignment(.trailing)
                    }
                    .padding(.vertical, 2)
                }
            }
        }

        if let alert = snapshot.debtAlert {
            Section {
                DebtAlertCard(alert: alert)
            }
        }

        if snapshot.totalDebt > 0 {
            Section("Tus deudas frente a tus ingresos") {
                DebtVersusIncomeRows(snapshot: snapshot)
            }
        }

        if snapshot.income > 0 {
            Section {
                MoneySplitBar(snapshot: snapshot)
                    .padding(.vertical, 6)
            } header: {
                Text("A dónde va tu ingreso fijo")
            }
        }

        if let utilization = snapshot.creditUtilization {
            Section("Uso de tus tarjetas") {
                CreditUseRow(utilization: utilization, balance: snapshot.debts.filter { ($0.creditLimit ?? 0) > 0 }.reduce(0) { $0 + $1.balance },
                             limit: snapshot.debts.reduce(0) { $0 + ($1.creditLimit ?? 0) })
            }
        }

        Section("Lo que vemos") {
            ForEach(snapshot.observations) { line in
                SnapshotLineRow(line: line)
            }
        }

        Section {
            ForEach(snapshot.plan) { line in
                SnapshotLineRow(line: line, bold: true)
            }
        } header: {
            Text("Cómo vamos a mejorar")
        } footer: {
            Text(showRevisitHint
                 ? L("MonAvi te va a recordar tus pagos fijos y te avisará cómo vas. Puedes volver a ver este análisis en Análisis > Tu salud financiera.")
                 : L("Se calcula con tus pagos fijos, deudas y cuentas en MonAvi. Si algo cambió, actualízalo y vuelve aquí."))
        }
    }
}

extension FinancialSnapshot.Health {
    var color: Color {
        switch self {
        case .atRisk: return .red
        case .needsWork: return .orange
        case .onTrack: return Color(red: 0.85, green: 0.65, blue: 0.0)
        case .healthy: return MonAviBrand.primary
        }
    }
}

/// Los 4 niveles en fila; el actual resaltado.
struct HealthLevelLadder: View {
    let current: FinancialSnapshot.Health

    var body: some View {
        VStack(spacing: 6) {
            HStack(spacing: 4) {
                ForEach(FinancialSnapshot.Health.allCases) { level in
                    Capsule()
                        .fill(level.color.opacity(level == current ? 1 : 0.2))
                        .frame(height: level == current ? 10 : 8)
                }
            }
            HStack(spacing: 4) {
                ForEach(FinancialSnapshot.Health.allCases) { level in
                    Text(level.title)
                        .font(.caption2.weight(level == current ? .bold : .regular))
                        .foregroundStyle(level == current ? level.color : Color.secondary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                        .frame(maxWidth: .infinity)
                }
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(L("Nivel: %@", current.title))
    }
}

private struct SnapshotLineRow: View {
    let line: FinancialSnapshot.Line
    var bold = false

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 10) {
            Text(line.emoji)
            Text(line.text)
                .font(bold ? .subheadline.weight(.semibold) : .subheadline)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.vertical, 2)
    }
}

/// Barra de 100% partida en gastos fijos, deudas y lo que queda libre.
private struct MoneySplitBar: View {
    let snapshot: FinancialSnapshot
    @State private var appeared = false

    private struct Part: Identifiable {
        let id: String
        let value: Decimal
        let color: Color
    }

    private var parts: [Part] {
        let free = max(snapshot.freeMoney, 0)
        return [
            Part(id: "Gastos fijos", value: snapshot.fixedExpenses, color: Color(red: 0.24, green: 0.47, blue: 0.85)),
            Part(id: "Deudas", value: snapshot.debtPayments, color: Color(red: 0.93, green: 0.55, blue: 0.18)),
            Part(id: "Libre", value: free, color: MonAviBrand.primary),
        ].filter { $0.value > 0 }
    }

    var body: some View {
        let total = max(parts.reduce(Decimal(0)) { $0 + $1.value }, 1)
        VStack(alignment: .leading, spacing: 10) {
            GeometryReader { proxy in
                HStack(spacing: 2) {
                    ForEach(parts) { part in
                        RoundedRectangle(cornerRadius: 4)
                            .fill(part.color)
                            .frame(width: max(proxy.size.width * CGFloat((part.value / total).doubleValue) - 2, 4))
                    }
                }
                .frame(width: appeared ? proxy.size.width : 0, alignment: .leading)
                .clipped()
            }
            .frame(height: 14)

            ForEach(parts) { part in
                HStack {
                    Circle().fill(part.color).frame(width: 9, height: 9)
                    Text(L(part.id))
                    Spacer()
                    Text(FinancialSnapshot.money(part.value))
                        .fontWeight(.semibold)
                    Text(FinancialSnapshot.percent((part.value / max(snapshot.income, 1)).doubleValue))
                        .foregroundStyle(.secondary)
                        .frame(width: 44, alignment: .trailing)
                }
                .font(.subheadline)
            }
            if snapshot.freeMoney < 0 {
                Text("Te faltan \(FinancialSnapshot.money(-snapshot.freeMoney)) al mes para cubrir lo fijo.")
                    .font(.footnote.weight(.semibold))
                    .foregroundStyle(.red)
            }
        }
        .onAppear {
            withAnimation(.easeOut(duration: 0.8).delay(0.15)) { appeared = true }
        }
    }
}

/// Cuánto del cupo de tarjeta se está usando (verde hasta 30%).
struct CreditUseRow: View {
    let utilization: Double
    let balance: Decimal
    let limit: Decimal

    private var color: Color {
        utilization > 0.7 ? .red : utilization > 0.3 ? .orange : MonAviBrand.primary
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("Usas el \(FinancialSnapshot.percent(utilization)) de tu cupo")
                    .font(.subheadline.weight(.semibold))
                Spacer()
                Text("\(FinancialSnapshot.money(balance)) de \(FinancialSnapshot.money(limit))")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
            ProgressView(value: min(utilization, 1))
                .tint(color)
            Text(utilization > 0.3 ? L("Lo ideal es usar menos del 30%: cuida tu historial de crédito.") : L("Bien: estás por debajo del 30% recomendado."))
                .font(.caption)
                .foregroundStyle(.secondary)
        }
        .padding(.vertical, 4)
    }
}

/// "Te estás sobreendeudando" / "Estás gastando más de lo que ganas".
struct DebtAlertCard: View {
    let alert: FinancialSnapshot.Alert

    var body: some View {
        HStack(alignment: .top, spacing: 10) {
            Image(systemName: "exclamationmark.triangle.fill")
                .foregroundStyle(.red)
                .font(.title3)
            VStack(alignment: .leading, spacing: 4) {
                Text(alert.title)
                    .font(.subheadline.weight(.bold))
                Text(alert.message)
                    .font(.footnote)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .padding(.vertical, 4)
    }
}

/// Deuda total en % del ingreso mensual y cuánto se llevan los pagos.
private struct DebtVersusIncomeRows: View {
    let snapshot: FinancialSnapshot

    private var levelColor: Color {
        switch snapshot.debtLevel {
        case .critical, .high: return .red
        case .caution: return .orange
        default: return MonAviBrand.primary
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text(snapshot.debtLevel.title)
                    .font(.subheadline.weight(.bold))
                    .foregroundStyle(levelColor)
                Spacer()
                Text(FinancialSnapshot.money(snapshot.totalDebt))
                    .font(.subheadline.weight(.semibold))
            }
            if let total = snapshot.debtToIncome {
                Text("Debes el \(FinancialSnapshot.percent(total)) de lo que ganas en un mes.")
                    .font(.footnote)
            }
            if let payments = snapshot.paymentShare {
                VStack(alignment: .leading, spacing: 4) {
                    HStack {
                        Text("Pagos de deudas")
                        Spacer()
                        Text("\(FinancialSnapshot.percent(payments)) de tus ingresos")
                            .fontWeight(.semibold)
                    }
                    .font(.footnote)
                    ProgressView(value: min(payments / 0.6, 1))
                        .tint(levelColor)
                    Text("Sano: menos de 20% · Cuidado: 20 a 36% · Sobreendeudado: más de 36% de tus ingresos")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }
        }
        .padding(.vertical, 4)
    }
}
