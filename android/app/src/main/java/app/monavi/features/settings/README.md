# Ajustes (grupo F) — port de iOS 1.1.5 (52)

La pestaña Ajustes y todo lo que se abre desde ella. `SettingsScreen` lleva su propio
`NavigationStack` (pila de `SettingsRoute`, animación lateral, atrás con el botón o el sistema).
Cada pantalla tiene una parte con estado (lee/escribe con `data/repo`) y un `...Content` sin
estado que usan las capturas (`SettingsScreenshotTest` → `android/screenshots-f/`).

## iOS → Kotlin

| iOS | Kotlin |
|---|---|
| Features/Settings/SettingsView.swift | SettingsScreen.kt (`SettingsScreen`, `SettingsContent`, `SettingsDestinations`) |
| Features/Settings/ProfileSettingsView.swift | ProfileSettingsScreen.kt (`ProfileSettingsLogic` = reglas del ViewModel) |
| Features/Settings/ReferralView.swift | ReferralScreen.kt |
| Features/Settings/IncomeVerificationView.swift | IncomeVerificationScreen.kt |
| Features/Settings/CategoriesView.swift (+ UserCategoryEditorView) | CategoriesScreen.kt |
| Features/Settings/DataPortabilityView.swift + ViewModel | DataPortabilityScreen.kt (usa `core.CSVTransactions`) |
| Features/Settings/FeedbackView.swift + ViewModel | FeedbackScreen.kt |
| Features/Settings/DeleteAccountView.swift | DeleteAccountScreen.kt |
| Features/Settings/MarketStudyConsentView.swift (PrivacySettingsSection, ConsentToggleRow, MarketStudyConsentView, MarketStudyConsentPrompt) | PrivacySettings.kt (`MarketStudyConsentScreen` es pública para Cashback) |
| Features/Security/SecuritySettingsView.swift (fila "Seguridad") | SecuritySettingsRoute.kt: abre `features/security/SecuritySettingsScreen` (grupo A) con la barra y el atrás de Ajustes |
| Core/NotificationManager.swift (claves, permiso, aviso de prueba) | SettingsPreferences.kt, SettingsNotifications.kt |
| Core/BiometricLock.swift | features/security/BiometricLock.kt (grupo A); `SettingsKeys.BIOMETRIC_LOCK_ENABLED` = `BiometricLock.ENABLED_KEY` |
| Features/Settings/VoiceBackTapGuideView.swift, ControlCenterGuideView.swift | no portadas (solo iPhone, ver abajo) |
| controles de UIKit sin par en ui/components (Stepper, Picker menú/segmentado, alerta, hoja, botones de vidrio) | SettingsComponents.kt (internos del módulo) |

## Preferencias compartidas

SharedPreferences `"monavi"` (el mismo archivo que `BiometricLock` de features/security), mismas claves que
`UserDefaults` de iOS: `isAdvancedMode`, `monavi.hideSavingsCardInHoy`,
`monavi.hideBudgetInviteInHoy`, `monavi.hideWelcomeMissionInHoy`, `reminderLeadDays` (1–7, 3),
`dailyLogReminderEnabled` (true), `dailyLogReminderMinutes` (1200), `marketStudyConsentPrompted-<UUID>`.
Se escriben como Boolean/Int; al leer se acepta también texto. Hoy y los recordatorios deben leer
las mismas. `monavi.biometricLock.enabled` la escribe y lee solo `BiometricLock` (Ajustes no la toca).

## Destinos de otros grupos

`SettingsDestinations` abre las pantallas que porta otro grupo, ya conectadas: Cuentas
(`AccountsEntry`), Cuentas por pagar (`BillsEntry`), Deudas (`DebtsEntry`), Cashback
(`CashbackEntry`), Recurrentes (`RecurringEntry`), Metas de ahorro (`SavingsGoalsEntry`) y la hoja
Verificar correo (`EmailVerificationSheet`) y Movimientos del banco (`BankAlertsEntry`, etapa 3).
Ya no queda ningún "Próximamente" en Ajustes. `SettingsScreen(onBack = …)` muestra «atrás» en la
raíz cuando Hoy la empuja desde el engrane (como el `NavigationLink` de iOS).

## Movimientos del banco (etapa 3)

La fila "Movimientos del banco, solos" abre `features/bankalerts/BankAlertsEntry`. La lógica vive
en `system/bankalerts` (ver su README: lista de apps permitidas, flujo, política de Google Play).

| iOS | Kotlin |
|---|---|
| Features/BankAlerts/BankAlertsGuideView.swift | features/bankalerts/BankAlertsScreen.kt (`BankAlertsScreen`) + BankAlertsEntry.kt (pila interna) |
| Features/BankAlerts/WalletCardLinksView.swift | features/bankalerts/WalletCardLinksScreen.kt |
| Features/BankAlerts/DetectedMovementViews.swift | features/bankalerts/DetectedMovementViews.kt (tarjeta, lista "Por confirmar", hoja de revisión) |
| Atajo de Apple Pay + Automatización de Mensajes | system/bankalerts/BankNotificationListener.kt (`NotificationListenerService`) |

- **Divulgación destacada (Google Play):** antes de abrir el acceso a notificaciones del sistema se
  muestra qué se lee, de qué apps, que se procesa en el teléfono y que el texto no se sube; el botón
  "Aceptar y activar el acceso" abre `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS` y al volver
  (`LifecycleResumeEffect`) la pantalla muestra si quedó activado.
- **Diferencias:** en vez del atajo de Apple Pay, los pagos con Google Wallet se leen de su
  notificación (sección "Pagos con tu billetera", interruptor "Anotar mis pagos automáticamente"); los avisos del banco
  llegan por notificación de la app del banco, no por SMS ni correo. La persona elige qué apps
  detectadas escuchar.

## Diferencias con iOS (y por qué)

- **Solo iPhone, ocultas:** "Registra con doble toque" (Tocar atrás + Atajos + Siri),
  "Botones del Centro de control" y "Pagos con Apple Pay". El pie de Automatizaciones queda en su
  primera frase. La etapa 3 agrega el mosaico de Ajustes rápidos y accesos directos.
  El Ajustes de iOS 1.1.5 no tiene selector de ícono ni filas de Apple Watch: no hay nada que mapear.
- **Idioma:** la fila muestra "Español" sin selector: Android todavía no tiene los textos en inglés.
- **Suscripción:** "Administrar suscripción" y "Restaurar compras" abren las suscripciones de
  Google Play; "Canjear código" abre `play.google.com/redeem`. El estado sale de
  `get_entitlement_status`; sin Play Billing no se sabe si se renovará, así que con suscripción
  activa se muestra "Renueva <fecha de vencimiento>" (nunca el aviso de "no se va a renovar").
- **Textos cambiados por la plataforma:** "Califica MonAvi en Google Play" (App Store),
  "Activar en Ajustes de Android" (iOS) y enlaces compartidos a la ficha de Google Play.
- **Notificaciones:** se guardan las preferencias y se pide el permiso (Android 13+); el aviso de
  prueba llega a los 5 s por el canal `monavi-recordatorios` con el sonido de MonAvi. Los
  recordatorios los programa `system/reminders`, que vuelve a calcularlos al cambiar estas
  preferencias o al dar el permiso. Quitar el token de push al cerrar sesión llega después
  (`TODO`). La hora se elige con el selector de hora de Material.
- **Seguridad:** la pantalla, sus textos y el bloqueo son de features/security (grupo A); Ajustes
  solo la abre.
- **Exportar CSV:** se comparte con la hoja de Android vía FileProvider (`<paquete>.settings.exports`);
  importar usa el selector de documentos (SAF).
- **Categorías:** se leen directo del repositorio y se actualiza la caché de `core.CategoryDisplay`
  (core no tiene la lista compartida `UserCategoriesStore`); el emoji escrito se valida por rangos
  Unicode (aproximación de `isEmojiPresentation`; core no tiene `EmojiRules`).
- **Core:** CSV con `core.CSVTransactions` (el import sigue aceptando finales de línea CRLF), montos con
  `core.MoneyFormat.appCurrency` (según el país), fechas con `core.SpanishDates` ("28 nov 2026"; la hora
  "3:04 p. m." sigue con el formateador de Java porque core no formatea horas), y al cambiar el permiso
  de IA se actualiza `AIConsentCenter.setCached` (features/insights, como en iOS).
- **Pendiente (`TODO(core)`, no está en core):** `UserCategoriesStore`, `EmojiRules`.
- **Visual:** el título grande se va con el scroll y la barra muestra el título inline (como
  `NavigationStack`), sin el estiramiento elástico de iOS; sin desenfoque real del vidrio; menús de `Picker` con el menú de Material; los
  separadores y alturas siguen `ui/components` (44 dp).
