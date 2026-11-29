import SwiftUI

/// Campo de monto con el signo de $ siempre visible a la izquierda, para que
/// quede claro de un vistazo que ahi se escribe dinero (antes era un
/// TextField pelado con solo un placeholder gris, facil de pasar por alto).
struct AmountField: View {
    let placeholder: String
    @Binding var text: String

    var body: some View {
        HStack(spacing: 4) {
            Text("$")
                .font(.body.weight(.semibold))
                .foregroundStyle(.secondary)
            TextField(placeholder, text: $text)
                .keyboardType(.decimalPad)
        }
    }
}

/// Igual que AmountField pero con % a la derecha — para tasas de interes.
struct PercentField: View {
    let placeholder: String
    @Binding var text: String

    var body: some View {
        HStack(spacing: 4) {
            TextField(placeholder, text: $text)
                .keyboardType(.decimalPad)
            Text("%")
                .font(.body.weight(.semibold))
                .foregroundStyle(.secondary)
        }
    }
}

/// Dia del mes (1-31): se toca la cajita y debajo se abre la rueda de
/// numeros de iOS para elegirlo (sin escribir). En meses mas cortos,
/// 29/30/31 cuentan como el ultimo dia del mes.
struct DayOfMonthField: View {
    let label: String
    @Binding var day: Int
    @State private var isExpanded = false

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack {
                Text(label)
                Spacer()
                DayChip(text: L("Día %@", "\(day)"), isPlaceholder: false, isExpanded: isExpanded) {
                    withAnimation(.snappy) { isExpanded.toggle() }
                }
            }
            if isExpanded {
                Picker(label, selection: $day) {
                    ForEach(1...31, id: \.self) { value in
                        Text(L("Día %@", "\(value)")).tag(value)
                    }
                }
                .pickerStyle(.wheel)
                .labelsHidden()
                .frame(height: 140)
                .clipped()
                if day > 28 {
                    Text("Si el mes tiene menos días, contamos el último día del mes.")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
        }
    }
}

/// Igual, pero el dia es opcional ("" = no lo sabe): para el dia de pago
/// de una deuda. La rueda trae "No lo sé" arriba.
struct OptionalDayOfMonthField: View {
    let label: String
    @Binding var text: String
    @State private var isExpanded = false

    /// 0 = no lo sabe.
    private var day: Binding<Int> {
        Binding(
            get: { Int(text.filter(\.isNumber)).flatMap { (1...31).contains($0) ? $0 : nil } ?? 0 },
            set: { text = $0 == 0 ? "" : String($0) }
        )
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack {
                Text(label)
                Spacer()
                DayChip(
                    text: day.wrappedValue == 0 ? L("Elegir") : L("Día %@", "\(day.wrappedValue)"),
                    isPlaceholder: day.wrappedValue == 0,
                    isExpanded: isExpanded
                ) {
                    withAnimation(.snappy) { isExpanded.toggle() }
                }
            }
            if isExpanded {
                Picker(label, selection: day) {
                    Text("No lo sé").tag(0)
                    ForEach(1...31, id: \.self) { value in
                        Text(L("Día %@", "\(value)")).tag(value)
                    }
                }
                .pickerStyle(.wheel)
                .labelsHidden()
                .frame(height: 140)
                .clipped()
            }
        }
    }
}

/// La cajita "Día 15" que abre y cierra la rueda.
private struct DayChip: View {
    let text: String
    let isPlaceholder: Bool
    let isExpanded: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                Text(text)
                    .font(.body.weight(.semibold))
                    .monospacedDigit()
                Image(systemName: isExpanded ? "chevron.up" : "chevron.up.chevron.down")
                    .font(.caption2.weight(.bold))
            }
            .foregroundStyle(isPlaceholder ? Color.secondary : MonAviBrand.primaryDark)
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
            .background(Capsule().fill(MonAviBrand.primary.opacity(isExpanded ? 0.18 : 0.1)))
        }
        .buttonStyle(.plain)
    }
}

extension View {
    /// Campo con fondo propio (para que se vea que ahi se escribe): el
    /// onboarding lo usa en todos sus campos de texto y montos.
    func onboardingInput() -> some View {
        padding(.horizontal, 12)
            .padding(.vertical, 10)
            .background(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .fill(Color(.tertiarySystemFill))
            )
            .overlay(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .stroke(MonAviBrand.primary.opacity(0.18), lineWidth: 1)
            )
    }
}

/// Etiqueta chica arriba de un campo: el placeholder solo se cortaba
/// ("Interés /mes (op...") cuando habia dos campos en la misma fila.
struct LabeledField<Content: View>: View {
    let label: String
    @ViewBuilder var content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label)
                .font(.caption)
                .foregroundStyle(.secondary)
            content
        }
    }
}

enum DebtDraftMath {
    static func utilization(_ debt: DebtDraft) -> Double? {
        guard let balance = OnboardingViewModel.amount(debt.balanceText), balance > 0,
              let limit = OnboardingViewModel.amount(debt.creditLimitText), limit > 0 else { return nil }
        return NSDecimalNumber(decimal: balance / limit).doubleValue
    }
}
