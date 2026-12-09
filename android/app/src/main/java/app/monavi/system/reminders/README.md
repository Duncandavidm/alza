# system/reminders — recordatorios locales

Port de los avisos locales de iOS: `MonAvi/Core/NotificationManager.swift` (qué se programa y
cuándo), `MonAvi/Core/ReminderScheduler.swift` (volver a programar todo y pedir el permiso) y
`MonAvi/App/AppDelegate.swift` (botones de los avisos, toques y presentación en primer plano).
Mismos textos (`tr(...)` con las claves en español de iOS), mismas horas, mismos ids y mismas
preferencias de Ajustes (`reminderLeadDays`, `dailyLogReminderEnabled`, `dailyLogReminderMinutes`).

## Qué avisos hay

| Aviso | Id (como iOS) | Cuándo |
|---|---|---|
| Cuenta por pagar: antes / el día / vencida | `bill-lead-`, `bill-overdue-`, `bill-late-` + id | N días antes (Ajustes, 3 por defecto), el día y el día después, a las 9:00. Máx. 8 cuentas |
| Gasto o ingreso fijo: antes / el día / posponer 2 h | `recurring-`, `recurring-due-`, `recurring-snooze-` + id | Próxima fecha a las 9:00; no si ya se anotó en ese período ni si es diario |
| Tarjeta: antes / el día / corte | `card-before-`, `card-due-`, `card-statement-` + id | 3 días antes y el día de pago (máx. 3); 3 días antes del corte (máx. 3) |
| Ahorro disponible | `savings-available-` + id de la cuenta | El día en que se puede usar. Máx. 2 |
| Saldo negativo | `guard-negative-balance` | Mañana a las 9:00, con la cuenta más negativa |
| Gasto fijo sugerido | `suggested-recurring-…` | Próxima fecha probable. Máx. 2 |
| Anotar el día | `daily-log-0…` | Hora de Ajustes (20:00 por defecto); se salta hoy si ya anotó |
| Escanear la factura (solo Panamá) | `receipt-scan-` + id del movimiento | 1 h después del pago con tarjeta. Máx. 2 pendientes |
| Pago en comercio aliado / consejo de excedente | `partner-card-…` / `surplus-advice-…` | Al momento (uno por comercio por día) |

Los botones son los de iOS: «Ya lo pagué / Ya lo recibí» y «Recuérdame en 2 h» (fijos),
«Transferir / Aún no» (ahorro) y «Sí, el mismo / Es otro monto / Ahora no» (sugerido).

## De iOS a Kotlin

| iOS | Android |
|---|---|
| Reglas de `NotificationManager.schedule…` (fechas, topes, textos, ids) | `ReminderPlanner` (puro, probado en JVM) + reglas que ya estaban en `core/notifications/NotificationManager` |
| `NotificationManager.schedule…` / `remove…` / `send…` | `ReminderCoordinator`, expuesto como `Reminders.…` (no-op sin motor instalado) |
| `UNNotificationRequest` + disparador | `PlannedReminder` (se guarda en JSON) |
| `UNUserNotificationCenter` (programar, pendientes, borrar) | `ReminderEngine` → `AlarmReminderEngine` (AlarmManager + `ReminderStore`) |
| Mostrar el aviso, categorías y botones | `ReminderNotifier` (canal `monavi-recordatorios`, sonido de MonAvi, `RemoteInput` para «Es otro monto») |
| `userNotificationCenter(_:didReceive:)` (botones) | `ReminderAlarmReceiver` + `ReminderActions` |
| `userNotificationCenter(_:willPresent:)` | `ReminderNotifier.post`: con la app abierta, solo con sonido si `foregroundPresentation` lo pide |
| Tocar el aviso → `NotificationPresenter` / `NotificationRouter` | `MainActivity` → `ReminderIntents` → `AppLinks.openNotification`; `ReminderHost` abre la hoja (Premios, Canjes, pagar tarjeta, pasar dinero, escanear factura) |
| `ReminderScheduler.refreshAll` | `ReminderRefresher.refreshAll` (lo llama `ReminderSystem` al abrir la app, al entrar, al cambiar Ajustes y al dar el permiso) |
| `ReminderScheduler.requestPermissionIfNeeded` | `NotificationPermissionRequest` en `ReminderHost` (Android 13+, una sola vez) |
| (iOS conserva los avisos al reiniciar) | `ReminderBootReceiver`: `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` vuelven a programar lo guardado |

Quién llama: `GroupCReminders.current` (cuentas por pagar y fijos), `GroupDHooks.scheduleCardPayments`
(Deudas), `DayJournalModel` (Hoy: tarjetas, ahorro, sugeridos, saldo negativo),
`TransactionsRepository.onAdded/onDeleted` (anotar el día, factura), `DgiReceiptsViewModel`
(factura escaneada), `AccountsRepository.transfer` (ahorro ya transferido) y `AppState`
(cuenta reiniciada o sesión cerrada → `removeAllScheduled`).

## Diferencias con iOS (y por qué)

- **Hora aproximada.** `setAndAllowWhileIdle` (inexacta) en vez de alarmas exactas: no pide
  `SCHEDULE_EXACT_ALARM`. Con el teléfono en reposo un aviso puede llegar unos minutos tarde.
- **Después de reiniciar** se vuelven a programar los avisos guardados; los que debieron sonar
  hace menos de 1 h salen al momento (menos «anotar el día», que ya no sirve) y los demás se borran.
- **Día de vencimiento de cuentas** leído como día local de `yyyy-MM-dd`. iOS lo lee como medianoche
  UTC y en Panamá avisa un día antes.
- **Sugerido:** Android permite 3 botones por aviso; se omite «No es un gasto fijo» (el manejo existe).
- **Factura:** el texto dice «Pagaste %@ con tu tarjeta…» en vez de mencionar Apple Pay.
- **Cerrar sesión** también borra lo programado (en iOS solo al reiniciar la cuenta), para que no
  lleguen avisos de otra persona.
- `refreshAll` además programa tarjetas, ahorro disponible y saldo negativo: en Android Hoy no
  siempre se abre antes de que suene el siguiente aviso.
- Sin permiso de notificaciones no se programa nada y no falla; al darlo se programa todo.

## No portado aquí

- **Consejo de excedente:** la API (`Reminders.sendSurplusAdvice`) existe, pero
  `SurplusAdviceService.buildAdvice` no está en Android; el TODO sigue en Cuentas por pagar.
- **Movimientos detectados del banco y su factura:** `scheduleReceiptScanReminder` y
  `sendPartnerCardPaymentHint` están listos; los llama la lectura de avisos del banco (otro trabajo).
- **Push (APNs, token del dispositivo)** y la revisión de facturas a las 24 h (la hace el servidor).
- `removeLegacyInvoiceReminders`: en Android no hay avisos viejos que borrar.

## Pruebas

`app/src/test/java/app/monavi/system/reminders/`: `ReminderPlannerTests` (fechas, textos, ids y
topes de cada aviso), `ReminderCoordinatorTests` (borrar lo viejo, Ajustes, factura, comercio
aliado) y `ReminderStoreTests` (guardar y volver a programar después de reiniciar).
