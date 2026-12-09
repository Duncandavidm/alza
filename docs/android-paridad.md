# MonAvi Android: paridad con iOS 1.1.5 (52)

Objetivo: que la app de Android haga lo mismo y se vea igual que la de iPhone en la versión 1.1.5 (52), usando el mismo Supabase.

Punto de partida: `android/` (Kotlin + Jetpack Compose, unas 2.200 líneas) ya tiene entrar y crear cuenta, onboarding corto, Hoy, Anotar movimiento, Resumen, Presupuestos y Ajustes básicos. iOS tiene unas 43.700 líneas en 238 archivos.

## Estructura

Android copia la estructura de iOS para que cada archivo tenga su par:

| iOS | Android |
|---|---|
| `MonAvi/Core/Models/*` | `app/monavi/data/model/*` |
| `MonAvi/Core/Supabase/*` y los repositorios de cada pantalla | `app/monavi/data/repo/*` |
| `MonAvi/Core/*.swift` (lógica pura) | `app/monavi/core/*` con sus pruebas en `app/src/test/.../core/*` |
| `MonAvi/Core/UI/*`, `Brand.swift` | `app/monavi/ui/theme/*`, `app/monavi/ui/components/*` |
| `MonAvi/Features/<Pantalla>/*` | `app/monavi/features/<pantalla>/*` |
| `MonAviTests/*` (357 pruebas) | `app/src/test/java/app/monavi/**` (JUnit, mismos casos) |

## Etapas

### Etapa 1: base
1. **Datos:** todos los modelos y repositorios. Son 29 tablas, las RPC (`get_entitlement_status` y otras) y las funciones de Supabase que usa iOS.
2. **Lógica:** la lógica pura de `Core`, con las pruebas de `MonAviTests` portadas. Incluye GoalPlanner, DebtPayoffPlanner, FinancialSnapshot, EmergencyFund, SavingsAutomation, SavingsChallenges, MoneyGuard, CreditCardMath, Cashback, CSV, RecurringDetector, SimpleVoiceParser, VoiceQuestionDetector, los parsers de alertas bancarias y de la DGI, y HabitEngine.
3. **Diseño:** colores, tipografía, componentes y animaciones de `Brand.swift` y `Core/UI`. La barra de pestañas es igual a la de iOS: Hoy, Resumen, Presupuestos, Análisis y Ajustes.

### Etapa 2: pantallas (en paralelo por carpeta)
| Grupo | Carpetas de iOS |
|---|---|
| A | Auth, Security (MFA), Onboarding, Paywall |
| B | Dashboard (Hoy, Anotar, voz, cierre del día, transferencias) |
| C | Summary, Budgets, Recurring, Bills |
| D | Debts, Savings, Insights, Levels |
| E | Rewards, Points, DgiReceipts (escáner de QR) |
| F | Settings, BankAlerts |

### Etapa 3: funciones del sistema
| iOS | Android |
|---|---|
| StoreKit + `verify-apple-receipt` | Google Play Billing + nueva función `verify-google-purchase` |
| APNs (`send-push`) | Firebase Cloud Messaging (FCM) |
| Widgets (Día, Presupuesto, Escanear factura) | Widgets con Jetpack Glance |
| Tocar atrás, Siri, Atajos, Centro de control | Mosaico de Ajustes rápidos, accesos directos de la app y botón del widget |
| Alertas del banco por Wallet y Atajos | Lectura de notificaciones de las apps del banco (NotificationListenerService) |
| DeviceCheck | Play Integrity |
| Face ID | Huella o rostro (BiometricPrompt) |
| Wallet Pass de canjes | Código QR en la app (Google Wallet necesita una cuenta de emisor) |
| Reconocimiento de voz | SpeechRecognizer + `parse-voice-transaction` |

### Etapa 4: publicación
Llave de firma, ficha de Play Store, capturas, política de privacidad, clasificación de contenido y compilación en CI.

## Fuera de esta versión
- App de reloj: el equivalente sería Wear OS. Se deja para después.

## Lo que tiene que hacer David
- En Play Console: crear la app, los productos de suscripción (mismos precios que en App Store) y la cuenta de servicio para verificar compras.
- En Firebase: crear el proyecto para las notificaciones.
- Las llaves (FCM, cuenta de servicio de Play) se guardan como secretos en Supabase. Nunca se pegan en el chat.
