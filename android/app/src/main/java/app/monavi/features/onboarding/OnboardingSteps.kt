package app.monavi.features.onboarding

import app.monavi.core.FinancialSnapshot
import app.monavi.core.AppCountry
import app.monavi.core.InterestPeriod
import app.monavi.core.SpanishDates
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.ToggleOn
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.monavi.data.model.MaritalStatus
import app.monavi.data.model.ProfileGender
import app.monavi.data.model.RiskTolerance
import app.monavi.ui.components.AmountField
import app.monavi.ui.components.CountryOption
import app.monavi.ui.components.CountryPicker
import app.monavi.ui.components.GroupedSection
import app.monavi.ui.components.LabeledField
import app.monavi.ui.components.PercentField
import app.monavi.ui.components.iosClickable
import app.monavi.ui.components.onboardingInput
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import app.monavi.core.i18n.tr
import app.monavi.core.i18n.AppLanguage

// Los 16 pasos del Form de OnboardingView.swift, sección por sección.

private val IosOrange = androidx.compose.ui.graphics.Color(0xFFFF9500)

@Composable
internal fun OnboardingStepContent(
    step: Int,
    viewModel: OnboardingViewModel,
    offersCountryChoice: Boolean,
    onApplyCountry: (AppCountry) -> Unit,
    animate: Boolean,
) {
    when (step) {
        0 -> WelcomeStep(viewModel, offersCountryChoice, onApplyCountry)
        1 -> PersonalInfoStep(viewModel)
        2 -> AccountStep(viewModel)
        3 -> FixedIncomeStep(viewModel)
        4 -> VariableIncomeStep(viewModel)
        5 -> CommonBillsStep(viewModel)
        6 -> FixedItemsStep(
            header = tr("¿Qué suscripciones tienes?"),
            caption = tr("Streaming, música, gimnasio, apps — lo que se cobre solo cada mes."),
            namePlaceholder = tr("Nombre (ej. Streaming)"),
            dayLabel = tr("Día de cobro"),
            addTitle = tr("Agregar suscripción"),
            items = viewModel.subscriptions,
        )
        7 -> FixedItemsStep(
            header = tr("¿Otras cuentas fijas cada mes?"),
            caption = tr("Colegio o matricula de tus hijos, mesada que das, préstamos — lo que se repita mes a mes."),
            namePlaceholder = tr("Nombre (ej. Colegio)"),
            dayLabel = tr("Día de pago"),
            addTitle = tr("Agregar cuenta fija"),
            items = viewModel.otherFixedItems,
        )
        8 -> DebtsStep(viewModel)
        9 -> SavingsStep(viewModel)
        10 -> RiskToleranceStep(viewModel)
        11 -> GoalsStep(
            viewModel,
            header = tr("Tus metas a corto plazo (1 año)"),
            caption = tr("Ej. crear un fondo de emergencia, liquidar una deuda, organizar el presupuesto."),
            goals = viewModel.shortTermGoals,
        )
        12 -> GoalsStep(
            viewModel,
            header = tr("Tus metas a largo plazo (5+ años)"),
            caption = tr("Ej. educacion de la familia, invertir en bienes raices, independencia financiera."),
            goals = viewModel.longTermGoals,
        )
        13 -> BudgetsStep(viewModel)
        14 -> ShortcutsStep()
        else -> SummaryStep(viewModel, animate)
    }
}

// MARK: - Bienvenida y datos personales

@Composable
private fun WelcomeStep(viewModel: OnboardingViewModel, offersCountryChoice: Boolean, onApplyCountry: (AppCountry) -> Unit) {
    val type = MonAviTheme.type
    FormSection {
        row {
            Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    tr("Organiza tu dinero y gana mientras lo haces."),
                    style = type.title3.weight(FontWeight.SemiBold).rounded(),
                    color = MonAviTheme.colors.label,
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WelcomePoint(tr("Tus gastos, ingresos y deudas en un solo lugar"))
                    WelcomePoint(tr("Consejos hechos para ti, no genéricos"))
                    WelcomePoint(tr("Cashback y beneficios con tus facturas"))
                }
            }
        }
    }

    FormSection(header = tr("¿Cómo te llamas?")) {
        row {
            OnbTextField(viewModel.fullName, { viewModel.fullName = it }, tr("Tu nombre"), Modifier.fillMaxWidth().onboardingInput(), capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words)
        }
    }

    if (offersCountryChoice) {
        LaunchedEffect(viewModel.country) { onApplyCountry(viewModel.country) }
        GroupedSection(
            header = tr("Elige tu país"),
            footer = tr("Tus montos se mostrarán en %@. El país y la moneda quedan fijos en tu cuenta.", viewModel.country.currencyName),
        ) {
            CountryPicker(
                selectedCode = viewModel.country.raw,
                onSelect = { option -> AppCountry.fromRaw(option.code)?.let { viewModel.country = it } },
                countries = AppCountry.available.map { CountryOption(it.raw, it.flag, it.countryName, it.currencyName) },
            )
        }
    }
}

@Composable
private fun WelcomePoint(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Filled.CheckCircle, null, tint = MonAviBrand.primary, modifier = Modifier.padding(top = 1.dp).size(17.dp))
        Text(text, style = MonAviTheme.type.subheadline, color = MonAviTheme.colors.secondaryLabel)
    }
}

@Composable
private fun PersonalInfoStep(viewModel: OnboardingViewModel) {
    FormSection(header = tr("Tu panorama personal")) {
        row { CaptionText(tr("Esto nos ayuda a dar consejos acordes a tu etapa de vida, no genericos.")) }
        row {
            OnbTextField(viewModel.ageText, { viewModel.ageText = it }, tr("Edad"), Modifier.fillMaxWidth().onboardingInput(), keyboardType = KeyboardType.Number)
        }
        row {
            MenuPicker(
                title = tr("Estado civil"),
                selected = viewModel.maritalStatus,
                options = listOf<MaritalStatus?>(null) + MaritalStatus.entries,
                label = { it?.displayName ?: tr("Prefiero no decir") },
                onSelect = { viewModel.maritalStatus = it },
            )
        }
        row {
            MenuPicker(
                title = tr("Género"),
                selected = viewModel.gender,
                options = listOf<ProfileGender?>(null) + ProfileGender.entries,
                label = { it?.displayName ?: tr("Sin especificar") },
                onSelect = { viewModel.gender = it },
            )
        }
        row {
            OnbTextField(
                viewModel.dependentsCountText,
                { viewModel.dependentsCountText = it },
                tr("Cuántos dependen de ti (hijos, etc.)"),
                Modifier.fillMaxWidth().onboardingInput(),
                keyboardType = KeyboardType.Number,
            )
        }
        row {
            OnbTextField(
                viewModel.occupation,
                { viewModel.occupation = it },
                tr("A qué te dedicas (ej. dueño de un negocio, empleado...)"),
                Modifier.fillMaxWidth().onboardingInput(),
                singleLine = false,
                minLines = 2,
            )
        }
    }
}

// MARK: - Cuentas e ingresos

@Composable
private fun AccountStep(viewModel: OnboardingViewModel) {
    FormSection(
        header = tr("Tu cuenta principal"),
        footer = tr("Donde entra y sale la mayoría de tu dinero. Mira tu app del banco o cuenta tu efectivo: así tu saldo en MonAvi empieza igual al real."),
    ) {
        row {
            LabeledField(tr("Nombre"), Modifier.fillMaxWidth()) {
                OnbTextField(viewModel.accountName, { viewModel.accountName = it }, tr("ej. Cuenta de banco, Efectivo"), Modifier.fillMaxWidth().onboardingInput())
            }
        }
        row {
            LabeledField(tr("¿Cuánto tienes hoy ahí?"), Modifier.fillMaxWidth()) {
                AmountField(tr("Saldo de hoy"), viewModel.accountBalanceText, { viewModel.accountBalanceText = it }, Modifier.fillMaxWidth().onboardingInput())
            }
        }
    }

    viewModel.extraAccounts.forEach { account ->
        FormSection(header = tr("Otra cuenta")) {
            row {
                SegmentedPicker(AccountDraft.types, account.type, { AccountDraft.typeLabel(it) }, { account.type = it })
            }
            row {
                LabeledField(tr("Nombre"), Modifier.fillMaxWidth()) {
                    OnbTextField(account.name, { account.name = it }, tr("ej. Efectivo, Ahorros"), Modifier.fillMaxWidth().onboardingInput())
                }
            }
            row {
                LabeledField(tr("¿Cuánto tienes hoy ahí?"), Modifier.fillMaxWidth()) {
                    AmountField(tr("Saldo de hoy"), account.balanceText, { account.balanceText = it }, Modifier.fillMaxWidth().onboardingInput())
                }
            }
            row {
                Row(
                    Modifier.fillMaxWidth().iosClickable { viewModel.extraAccounts.removeAll { it.id == account.id } },
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Delete, null, tint = MonAviTheme.colors.systemRed, modifier = Modifier.size(20.dp))
                    Text(tr("Quitar esta cuenta"), style = MonAviTheme.type.subheadline, color = MonAviTheme.colors.systemRed)
                }
            }
        }
    }

    FormSection(footer = tr("Otro banco, el efectivo o tus ahorros. Puedes agregar más después en Ajustes > Cuentas.")) {
        row { AddRowButton(tr("Agregar otra cuenta"), { viewModel.extraAccounts.add(AccountDraft()) }, filled = true, bold = true) }
    }
}

@Composable
private fun FixedIncomeStep(viewModel: OnboardingViewModel) {
    FormSection(header = tr("¿Tienes un salario u otro ingreso fijo?")) {
        row { FormToggle(tr("Si, tengo un ingreso fijo"), viewModel.hasFixedIncome) { viewModel.hasFixedIncome = it } }
        if (viewModel.hasFixedIncome) {
            row { RowText(tr("¿Cada cuánto te pagan?"), style = MonAviTheme.type.subheadline) }
            row {
                SegmentedPicker(PayFrequency.entries, viewModel.fixedIncomeFrequency, { it.displayName }, { viewModel.fixedIncomeFrequency = it })
            }
            row {
                AmountField(
                    viewModel.fixedIncomeFrequency.amountPlaceholder,
                    viewModel.fixedIncomeAmountText,
                    { viewModel.fixedIncomeAmountText = it },
                    Modifier.fillMaxWidth().onboardingInput(),
                )
            }
            when (viewModel.fixedIncomeFrequency) {
                PayFrequency.MONTHLY -> row {
                    DayOfMonthField(tr("Día de pago"), viewModel.fixedIncomeDay, { viewModel.fixedIncomeDay = it })
                }
                PayFrequency.BIWEEKLY -> {
                    row { DayOfMonthField(tr("Primera quincena"), viewModel.fixedIncomeDay, { viewModel.fixedIncomeDay = it }) }
                    row { DayOfMonthField(tr("Segunda quincena"), viewModel.fixedIncomeSecondDay, { viewModel.fixedIncomeSecondDay = it }) }
                    row { CaptionText(tr("Si el mes tiene menos días, contamos el último día del mes.")) }
                }
                PayFrequency.WEEKLY -> row {
                    MenuPicker(
                        title = tr("Día de pago"),
                        selected = viewModel.fixedIncomeWeekday,
                        options = listOf(2, 3, 4, 5, 6, 7, 1),
                        label = { weekday -> SpanishDates.weekdayName(weekday).replaceFirstChar { it.titlecase(AppLanguage.current.formattingLocale) } },
                        onSelect = { viewModel.fixedIncomeWeekday = it },
                    )
                }
                PayFrequency.DAILY -> row {
                    CaptionText(tr("Te preguntaremos cada día en Hoy si ya lo recibiste, sin enviarte notificaciones."))
                }
            }
        }
    }
}

@Composable
private fun VariableIncomeStep(viewModel: OnboardingViewModel) {
    FormSection(header = tr("¿Tienes otros ingresos que varían?")) {
        row { CaptionText(tr("Ventas, trabajos independientes, comisiones — cosas que no son siempre el mismo monto.")) }
        row { FormToggle(tr("Si, tengo ingresos variables"), viewModel.hasVariableIncome) { viewModel.hasVariableIncome = it } }
        if (viewModel.hasVariableIncome) {
            row {
                OnbTextField(
                    viewModel.variableIncomeNotes,
                    { viewModel.variableIncomeNotes = it },
                    tr("Cuéntame un poco (opcional)"),
                    Modifier.fillMaxWidth().onboardingInput(),
                    singleLine = false,
                    minLines = 3,
                )
            }
        }
    }
}

// MARK: - Pagos fijos

@Composable
private fun CommonBillsStep(viewModel: OnboardingViewModel) {
    FormSection(header = tr("¿Cuales de estas pagas cada mes?")) {
        row { CaptionText(tr("Marca las que apliquen, cambia el nombre si no coincide, y pon cuánto pagas. Si te falta alguna, agrégala abajo.")) }
        viewModel.commonBills.forEach { bill ->
            row(onDelete = { viewModel.commonBills.removeAll { it.id == bill.id } }) {
                Column(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OnbTextField(bill.name, { bill.name = it }, tr("Nombre"), Modifier.weight(1f))
                        app.monavi.ui.components.IosSwitch(checked = bill.isEnabled, onCheckedChange = { bill.isEnabled = it })
                    }
                    if (bill.isEnabled) {
                        AmountField(tr("Monto mensual"), bill.amountText, { bill.amountText = it }, Modifier.fillMaxWidth().onboardingInput())
                        DayOfMonthField(tr("Día aproximado"), bill.dayOfMonth, { bill.dayOfMonth = it })
                    }
                }
            }
        }
        row {
            AddRowButton(tr("Agregar otra cuenta"), {
                viewModel.commonBills.add(CommonBillDraft("", app.monavi.data.model.TransactionCategory.OTHER, isEnabled = true))
            })
        }
    }
}

@Composable
private fun FixedItemsStep(
    header: String,
    caption: String,
    namePlaceholder: String,
    dayLabel: String,
    addTitle: String,
    items: MutableList<CustomFixedItemDraft>,
) {
    FormSection(header = header) {
        row { CaptionText(caption) }
        items.toList().forEach { item ->
            row(onDelete = { items.removeAll { it.id == item.id } }) {
                Column(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OnbTextField(item.name, { item.name = it }, namePlaceholder, Modifier.fillMaxWidth().onboardingInput())
                    AmountField(tr("Monto mensual"), item.amountText, { item.amountText = it }, Modifier.fillMaxWidth().onboardingInput())
                    DayOfMonthField(dayLabel, item.dayOfMonth, { item.dayOfMonth = it })
                }
            }
        }
        row { AddRowButton(addTitle, { items.add(CustomFixedItemDraft()) }) }
    }
}

// MARK: - Deudas y ahorros

@Composable
private fun DebtsStep(viewModel: OnboardingViewModel) {
    val type = MonAviTheme.type
    FormSection(header = tr("¿Tienes deudas activas?")) {
        row {
            CaptionText(tr("Tarjetas de crédito, préstamos, sobregiros — con esto MonAvi te puede avisar cuál pagar primero según la tasa de interés y si está en mora."))
        }
        viewModel.debts.toList().forEach { debt ->
            row(onDelete = { viewModel.debts.removeAll { it.id == debt.id } }) {
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LabeledField(tr("Nombre de la deuda"), Modifier.fillMaxWidth()) {
                        OnbTextField(debt.creditor, { debt.creditor = it }, tr("ej. Tarjeta de crédito, préstamo"), Modifier.fillMaxWidth().onboardingInput())
                    }
                    LabeledField(tr("¿Cuánto debes hoy?"), Modifier.fillMaxWidth()) {
                        AmountField(tr("Saldo actual"), debt.balanceText, { debt.balanceText = it }, Modifier.fillMaxWidth().onboardingInput())
                    }
                    LabeledField(tr("Cupo total (si es tarjeta)"), Modifier.fillMaxWidth()) {
                        AmountField(tr("ej. 3000"), debt.creditLimitText, { debt.creditLimitText = it }, Modifier.fillMaxWidth().onboardingInput())
                    }
                    debt.utilization?.let { use ->
                        val high = use > 0.3
                        Text(
                            tr("Usas el %@ de tu cupo%@", FinancialSnapshot.percent(use), if (high) tr(" — lo ideal es usar menos del 30% del cupo") else ""),
                            style = type.caption.weight(FontWeight.SemiBold),
                            color = if (high) IosOrange else MonAviBrand.primary,
                        )
                    }
                    OptionalDayOfMonthField(tr("Día de pago (opcional)"), debt.paymentDayText) { debt.paymentDayText = it }
                    LabeledField(tr("Tasa de interés (opcional)"), Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            PercentField(
                                if (debt.interestPeriod == InterestPeriod.ANNUAL) tr("ej. 24") else tr("ej. 2"),
                                debt.interestRateText,
                                { debt.interestRateText = it },
                                Modifier.weight(1f).onboardingInput(),
                            )
                            SegmentedPicker(
                                InterestPeriod.entries,
                                debt.interestPeriod,
                                { it.label },
                                { debt.interestPeriod = it },
                                Modifier.widthIn(max = 170.dp),
                            )
                        }
                    }
                    LabeledField(tr("Pago mínimo (opcional)"), Modifier.fillMaxWidth()) {
                        AmountField(tr("ej. 60"), debt.minimumPaymentText, { debt.minimumPaymentText = it }, Modifier.fillMaxWidth().onboardingInput())
                    }
                    FormToggle(tr("Está en mora / atrasada"), debt.isOverdue) { debt.isOverdue = it }
                }
            }
        }
        row {
            AddRowButton(tr("Agregar deuda"), {
                viewModel.debts.add(DebtDraft(creditor = if (viewModel.debts.isEmpty()) tr("Tarjeta de crédito") else ""))
            })
        }
    }
}

/** "1 dic 2026" ("Dec 1, 2026" en inglés), como el DatePicker compacto de iOS. */
internal fun iosMediumDate(date: LocalDate): String = SpanishDates.format(
    date.atStartOfDay(ZoneOffset.UTC).toInstant(),
    ZoneOffset.UTC,
    if (AppLanguage.current == AppLanguage.ENGLISH) "MMM d, yyyy" else "d MMM yyyy",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SavingsStep(viewModel: OnboardingViewModel) {
    var showsDatePicker by remember { mutableStateOf(false) }
    FormSection(header = tr("¿Tienes ahorros o inversiones actuales?")) {
        row { FormToggle(tr("Si, tengo algo ahorrado"), viewModel.hasSavings) { viewModel.hasSavings = it } }
        if (viewModel.hasSavings) {
            row {
                AmountField(
                    tr("¿Cuánto tienes ahorrado/invertido?"),
                    viewModel.savingsAmountText,
                    { viewModel.savingsAmountText = it },
                    Modifier.fillMaxWidth().onboardingInput(),
                )
            }
            row {
                OnbTextField(
                    viewModel.savingsNote,
                    { viewModel.savingsNote = it },
                    tr("¿Dónde lo tienes? (ej. Cuenta de ahorros, plazo fijo)"),
                    Modifier.fillMaxWidth().onboardingInput(),
                )
            }
            row { FormToggle(tr("Está bloqueado hasta una fecha"), viewModel.savingsLocked) { viewModel.savingsLocked = it } }
            if (viewModel.savingsLocked) {
                row {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        RowText(tr("Disponible desde"), Modifier.weight(1f))
                        Box(
                            Modifier
                                .clip(ContinuousRoundedShape(8.dp))
                                .background(MonAviTheme.colors.tertiarySystemFill)
                                .iosClickable { showsDatePicker = true }
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                        ) {
                            Text(iosMediumDate(viewModel.savingsAvailableOn), style = MonAviTheme.type.body, color = MonAviTheme.colors.label)
                        }
                    }
                }
                row {
                    CaptionText(tr("Plazo fijo, ahorro navideño… Ese día te preguntamos si ya está disponible. Si no tiene bloqueo, el dinero siempre está disponible."))
                }
            }
            row { CaptionText(tr("Lo verás como una cuenta más en Hoy y en Ajustes > Cuentas.")) }
        }
    }

    if (showsDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = viewModel.savingsAvailableOn.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        val pickerColors = DatePickerDefaults.colors(
            containerColor = MonAviTheme.colors.secondarySystemGroupedBackground,
            selectedDayContainerColor = MonAviBrand.primary,
            todayDateBorderColor = MonAviBrand.primary,
            todayContentColor = MonAviBrand.primary,
        )
        DatePickerDialog(
            onDismissRequest = { showsDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        viewModel.savingsAvailableOn = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showsDatePicker = false
                }) { Text("OK", color = MonAviBrand.primary, style = MonAviTheme.type.body.weight(FontWeight.SemiBold)) }
            },
            dismissButton = {
                TextButton(onClick = { showsDatePicker = false }) { Text(tr("Cancelar"), color = MonAviBrand.primary, style = MonAviTheme.type.body) }
            },
            colors = pickerColors,
        ) {
            DatePicker(state = state, colors = pickerColors, title = null, headline = null, showModeToggle = false)
        }
    }
}

@Composable
private fun RiskToleranceStep(viewModel: OnboardingViewModel) {
    FormSection(header = tr("¿Qué tanto riesgo te sientes cómodo tomando al invertir?")) {
        (listOf<RiskTolerance?>(null) + RiskTolerance.entries).forEach { tolerance ->
            row {
                InlinePickerRow(
                    text = tolerance?.displayName ?: tr("Prefiero no decir"),
                    isSelected = viewModel.riskTolerance == tolerance,
                    onClick = { viewModel.riskTolerance = tolerance },
                )
            }
        }
    }
}

// MARK: - Metas y presupuestos

@Composable
private fun GoalsStep(viewModel: OnboardingViewModel, header: String, caption: String, goals: MutableList<GoalDraft>) {
    FormSection(header = header) {
        row { CaptionText(caption) }
        goals.toList().forEach { goal ->
            row(onDelete = { goals.removeAll { it.id == goal.id } }) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OnbTextField(goal.text, { goal.text = it }, tr("Una meta"), Modifier.fillMaxWidth().onboardingInput())
                    AmountField(tr("¿Cuánto dinero necesitas?"), goal.amountText, { goal.amountText = it }, Modifier.fillMaxWidth().onboardingInput())
                    viewModel.goalMonthlyHint(goal)?.let { hint -> CaptionText(hint, color = MonAviBrand.primary) }
                }
            }
        }
        row { AddRowButton(tr("Agregar meta"), { goals.add(GoalDraft()) }) }
    }
}

@Composable
private fun BudgetsStep(viewModel: OnboardingViewModel) {
    val type = MonAviTheme.type
    FormSection(
        header = tr("¿Quieres agregar presupuestos?"),
        footer = tr("Es opcional: deja vacío lo que no quieras limitar. Toca un nombre para cambiarlo o desliza para quitarlo. Puedes agregar o cambiar presupuestos cuando quieras en la pestaña Presupuestos."),
    ) {
        row {
            CaptionText(tr("Ponle un límite al mes a lo que más gastas. En Hoy verás cuánto llevas en cada uno, justo debajo del total del día."))
        }
        val free = viewModel.snapshot.freeMoney
        if (free.signum() > 0) {
            row {
                Text(
                    tr("Después de tus pagos fijos te quedan unos %@ libres al mes.", FinancialSnapshot.money(free)),
                    style = type.caption.weight(FontWeight.SemiBold),
                    color = MonAviBrand.primary,
                )
            }
        }
        if (viewModel.monthlyFixedIncome > BigDecimal.ZERO) {
            row {
                Row(
                    Modifier.fillMaxWidth().iosClickable { viewModel.fillRecommendedBudgets() },
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.AutoFixHigh, null, tint = MonAviBrand.primary, modifier = Modifier.size(20.dp))
                    Text(tr("Usar el recomendado según mis ingresos"), style = type.subheadline.weight(FontWeight.SemiBold), color = MonAviBrand.primary)
                }
            }
        }
        viewModel.budgets.toList().forEach { budget ->
            row(onDelete = { viewModel.budgets.removeAll { it.id == budget.id } }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(budget.emoji, style = type.body)
                    OnbTextField(budget.name, { budget.name = it }, tr("Nombre de la categoría"), Modifier.weight(1f))
                    Row(Modifier.widthIn(max = 140.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("$", style = type.body.weight(FontWeight.SemiBold), color = MonAviTheme.colors.secondaryLabel)
                        OnbTextField(
                            budget.limitText,
                            { budget.limitText = it },
                            tr("Sin límite"),
                            Modifier.widthIn(min = 80.dp, max = 120.dp),
                            keyboardType = KeyboardType.Decimal,
                            textAlign = TextAlign.End,
                        )
                    }
                }
            }
        }
        row { AddBudgetMenu(viewModel) }
    }
}

@Composable
private fun AddBudgetMenu(viewModel: OnboardingViewModel) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        AddRowButton(tr("Agregar categoría"), { expanded = true })
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = MonAviTheme.colors.secondarySystemGroupedBackground,
        ) {
            BudgetDraft.addable.filter { category -> viewModel.budgets.none { it.builtIn == category } }.forEach { category ->
                DropdownMenuItem(
                    text = { Text("${category.emoji} ${category.displayName}", style = MonAviTheme.type.body, color = MonAviTheme.colors.label) },
                    onClick = {
                        expanded = false
                        viewModel.budgets.add(BudgetDraft(category))
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(tr("🏷️ Otra (escribe el nombre)"), style = MonAviTheme.type.body, color = MonAviTheme.colors.label) },
                onClick = {
                    expanded = false
                    viewModel.budgets.add(BudgetDraft.custom())
                },
            )
        }
    }
}

// MARK: - Atajos y resumen

/**
 * «Registra sin esfuerzo». Los textos son los de iOS tal cual (hablan del
 * Centro de control, el toque atrás del iPhone y los widgets): en Android
 * equivalen a Ajustes rápidos y widgets, decisión de producto pendiente.
 */
@Composable
private fun ShortcutsStep() {
    FormSection(header = tr("Registra sin esfuerzo"), footer = tr("Configúralos cuando quieras en Ajustes > Automatizaciones.")) {
        row(padded = false) { ControlCenterShowcase(Modifier.padding(12.dp)) }
        row { ShortcutLabel(Icons.Filled.ToggleOn, tr("Botones en el Centro de control: «Anotar gasto» y «Escanear factura».")) }
        row { ShortcutLabel(Icons.Filled.TouchApp, tr("Toca dos veces atrás del iPhone y dilo con tu voz, aun con la pantalla bloqueada.")) }
        row { ShortcutLabel(Icons.Filled.Apps, tr("Widgets «Tu día» y «Escanear factura» en la pantalla de inicio y la bloqueada.")) }
        row { ShortcutLabel(Icons.Filled.NotificationsActive, tr("Los avisos de tu banco y tus pagos con tarjeta quedan listos para confirmar.")) }
    }
}

@Composable
private fun ShortcutLabel(icon: ImageVector, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MonAviBrand.primary, modifier = Modifier.size(22.dp))
        Text(text, style = MonAviTheme.type.subheadline, color = MonAviTheme.colors.label)
    }
}

@Composable
private fun SummaryStep(viewModel: OnboardingViewModel, animate: Boolean) {
    FinancialSnapshotSections(snapshot = viewModel.snapshot, name = viewModel.fullName.trim(), animate = animate)
    FormSection {
        row { Text(viewModel.finishExplanation, style = MonAviTheme.type.footnote, color = MonAviTheme.colors.secondaryLabel) }
    }
}
