# Hoy / Dashboard (grupo B) — port de iOS 1.1.5 (52)

La pestaña **Hoy** y todo lo que se abre desde ella y no es de otro grupo: Anotar movimiento
(teclado, categorías, voz, editar/borrar), el diario del día, Cerrar el día, las tarjetas de Hoy,
Cuentas (lista, detalle, nueva cuenta, pasar dinero, pagar tarjeta), las fiestas y «¿Te pagas
primero?» (los avisos que iOS pone en `RootView`). Reemplaza al viejo `ui/today` (borrado);
`ui/main/MainScreen.kt` solo cambió la línea de la pestaña 0 → `DashboardScreen()`.

Las pantallas hablan con los repositorios a través de `DashboardBackend`
(`RepositoryDashboardBackend` en la app, `FakeDashboardBackend` en las pruebas); nunca con Supabase.
La lógica viene de `core/` (DaySummary, BudgetCalculator, PrimaryAccount, VoiceDebtMatcher,
GoalPlanner, CategorySuggester, ReviewPrompter, …).

## iOS → Kotlin

| iOS (MonAvi/Features/Dashboard) | Kotlin (features/dashboard) |
|---|---|
| DayJournalView.swift | DayJournalScreen.kt (`DashboardScreen`, `DayJournalHost`, `DayJournalContent`, `HoyRoute`, `HoySheet`, `HoyActions`) + DayJournalCards.kt (tarjetas: misión de bienvenida, cuenta principal, avisos de presupuesto/deuda, ¿pagaste X hoy?, cuentas por pagar, ahorro, presupuestos, guardia, verificación de ingresos) |
| DayJournalViewModel.swift | DayJournalModel.kt (`DayJournalModel`: carga, totales, avisos, misión, cerrar el día, quickAdd/update/delete) |
| QuickAddView.swift | QuickAddSheet.kt (`QuickAddSheet`, `QuickAddState`, `QuickAddContent`, oferta de primera factura, «¿Te dieron factura?», hoja «Esta cuenta no tiene ese dinero») |
| CategoryPickerSheet.swift | QuickAddSheet.kt (`CategoryPickerSheet`, `CategoryPickerContent`) |
| AddTransactionView.swift | QuickAddSheet.kt (Anotar/Editar con `existingTransaction`; iOS ya usa QuickAdd para editar) |
| DayCloseSummaryView.swift | DayCloseSheet.kt |
| VoiceListeningView.swift | VoiceListening.kt (escuchando / error / respuesta, `rememberVoiceRecognizer`, `rememberMicPermission`) |
| (VoiceTransactionRecognizer en Core) | VoiceRecognizer.kt (`VoiceTransactionRecognizer` + `AndroidSpeechEngine` con `SpeechRecognizer`) |
| WelcomeMissionCard.swift | DayJournalCards.kt (`WelcomeMissionCard`) |
| DashboardView.swift + DashboardViewModel.swift | AccountsScreen.kt (`AccountsEntry`, búsqueda por texto/#etiqueta, balance total, movimientos recientes) |
| AddAccountView.swift | AccountsScreen.kt (`AddAccountSheet`, formulario de tarjeta/préstamo con cupo, interés, pago mínimo y día de pago) |
| (AccountDetailView dentro de DashboardView.swift) | AccountDetailScreen.kt (`AccountDetailEntry`: principal, tipo, ajustar saldo, renombrar, bloqueo hasta fecha, historial, borrar) |
| AccountTransferView.swift | AccountDetailScreen.kt (`AccountTransferSheet`, `TransferDefaults`) y `CardPaymentSheet` (pagar tarjeta / pago de deuda) |
| DashboardTabView.swift | no portado: las pestañas son `ui/main/MainScreen.kt` (otro dueño); ver «Diferencias» |
| VoiceCaptureView.swift | no portado (captura a pantalla completa de Siri / widget / Tocar atrás) |
| AmountKeypad, MovementTypePicker, MovementSavingOverlay, ReceiptStampView, CartLoadingView, FloatingBillsBackground, BudgetCandyBar | ya estaban en `ui/components` (se usan desde aquí) |
| RootView.swift (fiestas + «¿Te pagas primero?») | AppOverlays.kt (`AppOverlays`, `CelebrationCenter`, `PayYourselfFirstAlert`) |
| Core/SavingsAutomation.swift (Págate primero, redondeo) | AppOverlays.kt (`SavingsAutomationCenter`) |
| — | DashboardBackend.kt (acceso a repos), DashboardPlatform.kt (SharedPreferences, claves, no-ops), DashboardDestinations.kt, DashboardUi.kt y FormRows.kt (piezas de UI del paquete) |

## Composables de entrada (públicos)

- `DashboardScreen(destinations = DashboardDestinations(), backend = RepositoryDashboardBackend)` — la pestaña Hoy. Se envuelve en `AppOverlays` (no hace nada si `MainScreen` ya lo montó) y llama a `DashboardStores.install(context)` (también lo hace `MonAviApp`).
- `AccountsEntry(onBack, backend = …)` — pantalla Cuentas (también Ajustes > Cuentas).
- `QuickAddEntry(onDismiss, existing, initialMovementType, accounts)` — Anotar/editar fuera de Hoy (Resumen; «Registrar ingreso» de la revisión de una factura).
- `AccountDetailEntry(account, onBack, onChanged = {}, backend = …)` — detalle de una cuenta.
- `AppOverlays(automation = SavingsAutomationCenter.shared, showPayYourselfFirst = true) { … }` — las fiestas y «¿Te pagas primero?» sobre toda la app; `MainScreen` lo monta una vez.
- `CelebrationCenter.celebrate(…)` (la misma fuente que `features/insights`) y `SavingsAutomationCenter.shared.didAdd(transaction, scope)` — `didAdd` lo llama `TransactionsRepository.onAdded` después de cada movimiento nuevo (como iOS en `TransactionsRepository.add`), conectado en `MonAviApp`; nadie más tiene que llamarlo.
- `HoyRequests.pendingQuickAdd` — pedido de abrir Anotar (monavi://add, monavi://voice); lo llena `MainScreen`.

## Destinos de otros grupos (`DashboardDestinations`)

Ya conectados a las pantallas reales (las pruebas pueden pasar otros en `DashboardScreen(destinations = …)`).

| Destino | Tipo | Grupo |
|---|---|---|
| `settings` | push (`onBack`) | F — `SettingsScreen(onBack)`, con «atrás» en la raíz |
| `pointsHub` (regalo de la barra, «Canjear premios») | push | E — `PointsEntry` |
| `invoiceScan(linkTo: FinanceTransaction?, onDismiss)` (botón de escanear, «¿Te dieron factura?», primera factura) | hoja | E — `DgiScanEntry` |
| `dgiConsent(onAccepted, onDismiss)` (antes del primer escaneo) | hoja | E — `DgiConsentEntry` |
| `addBudget(progresses)`, `budgetDetail(budgetId, progresses)` | hoja | C — `AddBudgetEntry`, `BudgetDetailByIdEntry` |
| `bills` (Cuentas por pagar) | push | C — `BillsEntry` |
| `paymentAdvice(advice, items, onDismiss)` (después de anotar un ingreso) | hoja | C — `PaymentAdviceEntry` |
| `savingsGoals`, `financialHealth`, `spendingInsights` | push | D — `SavingsGoalsEntry`, `FinancialHealthEntry`, `SpendingInsightsEntry` |
| `savingsContribution` («Aportar a meta», menú del +) | hoja | D — `QuickSavingsContributionSheet` |
| `incomeVerification` | push | ya existe en features/settings |

«Pago de deuda» (menú del +) usa la hoja propia `CardPaymentSheet`, igual que iOS.

## Preferencias compartidas

Archivo `"monavi"` con las claves de `UserDefaults` de iOS (`DashboardKeys`):
`monavi.primaryPromptDismissed`, `monavi.guardDismissed`, `monavi.hideWelcomeMissionInHoy`,
`monavi.hideSavingsCardInHoy`, `monavi.hideBudgetInviteInHoy`, `monavi.firstInvoiceOffered`,
`monavi.review.moments`, `monavi.askInvoiceAfterExpense`, `isAdvancedMode`,
`monavi.debtAlertDismissedTitle/At`, `monavi.healthLevelDismissedAt`, `monavi.closedDays.<UUID>`,
`monavi.recurringSuggestions.dismissed.<UUID>`, `monavi.celebrated.budgetMonth.<año>-<mes>`, y las
de core (cuenta principal, Págate primero, redondeo, estrategia de deudas). `DashboardStores.install`
conecta `MonAviStores.standard/shared` a ese archivo (idempotente; lo llama `MonAviApp.onCreate`).

## Solo Apple → Android

- **WidgetKit:** `WidgetRefresher.refresh()` arma el widget "Tu día" (`DayWidgetUpdater`) y `publishBudgets` el de Presupuestos: ver `system/widgets/README.md`.
- **Notificaciones locales** (recordatorio del día, tarjetas, ahorro disponible, sugeridos, saldo negativo): Hoy llama a `Reminders` de `system/reminders`, como iOS a `NotificationManager`.
- **Live Activities, Siri / Atajos, Wallet, Tocar atrás:** omitidos (por eso no está `VoiceCaptureView`).
- **Hápticos:** las fiestas y el «guardado» usan `CelebrationFeedback` de `ui/components`.
- **Voz:** `SFSpeechRecognizer` → `SpeechRecognizer` de Android (es-PA). El manifiesto ganó el permiso `RECORD_AUDIO` y el `<queries>` de `RecognitionService` (Android 11+). El permiso se pide la primera vez que se toca el micrófono.

## Diferencias con iOS (y por qué)

- **DetectedMovementsCard** (alertas del banco): `features/bankalerts/DetectedMovementsTodayCard`, debajo de los presupuestos, solo viendo hoy.
- **Pestañas / enlaces profundos:** la barra de `DashboardTabView` vive en `ui/main/MainScreen.kt`, que también atiende `NotificationRouter` para monavi://scan, monavi://add, monavi://voice y las facturas compartidas (`ui/main/AppLinks.kt`). monavi://voice abre Anotar escuchando (no hay `VoiceCaptureView`). Los destinos de los avisos locales (Premios, Canjes, pagar tarjeta, pasar dinero, escanear factura) los abre `ReminderHost` de `system/reminders`; los de las push llegan con las push.
- **Aviso de cancelación de la suscripción:** necesita `willAutoRenew` de Play Billing; queda el gancho `HoyUiState.showCancellation` sin datos.
- **Consentimiento de IA en la voz:** como iOS, `AIConsentCenter.requestIfNeeded` muestra la hoja de permiso (el `AIConsentHost` de `MainScreen`) y, si dice que no, el mensaje de error.
- **Conversión de moneda** de AddTransaction omitida; las cuentas en otra moneda se muestran con la moneda de la app.
- **Día de pago** de tarjetas: menú (`MenuPickerRow`) en vez de la rueda de iOS.
- **Sin dinero:** no suena el háptico de advertencia.
- **Ajustes desde Hoy:** el destino por defecto abre `SettingsScreen`, que no tiene botón de atrás propio (atrás del sistema sí funciona).
- **Visual:** alertas y hojas con los componentes del módulo (sin desenfoque real); el monto de Anotar se achica si no caben los avisos (equivale a `.minimumScaleFactor(0.5)`); en las capturas de Robolectric las alertas salen sin el fondo oscurecido.

## Pruebas

- `DashboardLogicTest` (18): avisos de Anotar y guardia de saldo, chips y sugerencia de categoría (con espera), factura bloqueada al editar, voz, momentos de reseña, quickAdd y saldos, totales y avisos de Hoy, cuenta principal, cerrar el día, misión, fiesta de presupuesto, `VoiceDebtMatcher`, `TransferDefaults`, Págate primero y redondeo.
- `DashboardScreenshotTest` (26) → `android/screenshots-b/`: Hoy (arriba, presupuestos, movimientos, oscuro, nuevo con misión, avisos, búsqueda), Anotar (gasto, vacío, sin dinero, ingreso, editar factura, opciones sin dinero, categorías, primera factura), voz (escuchando, error, respuesta), Cuentas (lista, detalle, nueva tarjeta, pasar dinero, pagar tarjeta), Cerrar el día (hoy, ayer) y «¿Te pagas primero?».
