# Grupo A: entrar, seguridad, onboarding y paywall

Port de MonAvi iOS 1.1.5 (build 52). Los textos son los de iOS en español.

## iOS → Kotlin

| iOS | Android |
| --- | --- |
| App/RootView.swift (`screen`, `StartupErrorView`, bloqueo encima) | ui/AppRoot.kt (`AppRoot`, `StartupErrorScreen`) |
| App/AppState.swift (sesión, 2 pasos, suscripción, onboarding, país) | ui/AppState.kt (`AppState`, `resolveRootScreen`, `RootBackend`) |
| Features/Auth/AuthView.swift, AuthHeaderShape.swift | features/auth/AuthScreen.kt (+ ui/components `AuthHeaderShape`) |
| Features/Auth/AuthViewModel.swift | features/auth/AuthViewModel.kt, AuthGateway.kt |
| Features/Auth/PasswordReset.swift, PasswordResetSheet.swift | core/AuthLogic.kt (`PasswordResetLogic`), PasswordReset.kt |
| Features/Auth/EmailVerification.swift, EmailVerificationSheet.swift | core/AuthLogic.kt (`EmailVerificationLogic`), EmailVerification.kt (`EmailVerificationSheet`, público para Premios/Perfil); features/auth/AuthLogic.kt solo clasifica los errores de supabase-kt (`authErrorText`) |
| Features/Auth/RevealablePasswordField.swift | ui/components `RevealablePasswordField` (ya existía) |
| Core/PasswordPolicy.swift | core/AuthLogic.kt (`PasswordPolicy`) |
| Core/BiometricLock.swift | features/security/BiometricLock.kt (`BiometricLock`, `BiometricPromptAuthenticator`) |
| (BiometricLockView en RootView) | features/security/BiometricLockScreen.kt |
| Features/Security/MFAChallengeView.swift | features/security/MFAChallengeScreen.kt |
| Features/Security/SecuritySettingsView.swift | features/security/SecuritySettingsScreen.kt |
| Features/Onboarding/OnboardingView.swift | features/onboarding/OnboardingScreen.kt (marco, fiesta), OnboardingSteps.kt (16 pasos) |
| Features/Onboarding/OnboardingViewModel.swift | features/onboarding/OnboardingViewModel.kt (`OnboardingBackend` sobre data/repo) |
| Features/Onboarding/OnboardingDrafts.swift | features/onboarding/OnboardingDrafts.kt |
| Features/Onboarding/OnboardingFields.swift | features/onboarding/OnboardingFields.kt (+ ui/components `AmountField`, `DayChip`…) |
| Shared/FinancialSnapshotView.swift (modelo y secciones) | modelo: `core.FinancialSnapshot`; secciones: features/onboarding/FinancialSnapshotSections.kt (también las usa Análisis) |
| Features/Settings/ControlCenterGuideView.swift (`ControlCenterShowcase`) | features/onboarding/ControlCenterShowcase.kt |
| Core/GoalPlanner, DebtPayoffPlanner, CreditCardMath, SavingsAutomationMath, AppCountry, RecurringAmountParser | app.monavi.core (`AppCountry`, `CreditCardMath`, `InterestPeriod`, `savings.GoalPlanner`…); OnboardingMath.kt solo guarda ayudas de `Decimal` |
| Features/Budgets/BudgetRecommender.swift (`recommend`) | `core.budgets.BudgetRecommender` |
| Features/Paywall/PaywallView.swift, PaywallMarquee.swift | features/paywall/PaywallScreen.kt (+ ui/components `MarqueeRow`) |
| Core/SubscriptionStore.swift (StoreKit) | features/paywall/PaywallStore.kt + BillingGateway.kt (`StubBillingGateway`) |
| MonAvi.storekit (precios) | `StubBillingGateway`: 4.99 USD/mes y 49.99 USD/año, 1 semana gratis |

Pruebas: app/src/test/java/app/monavi/features/** y ui/AppStateTest.kt. Capturas:
features/GroupAScreenshotTest.kt → android/screenshots-a/.

## Diferencias con iOS y pendientes

- **Sin Sign in with Apple** (no existe en Android) ni separador "o con tu correo". No hay Google.
- **Compras**: `BillingGateway` es un stub. "Empieza gratis", "Restaurar compras" y "Canjear código"
  muestran "Las suscripciones desde Android todavía no están disponibles…". Falta Google Play
  Billing y crear en Play Console los productos `app.monavi.sub.pro` y `app.monavi.sub.pro.annual`
  (más la prueba de 1 semana), y un verificador del lado del servidor equivalente a
  `verify-apple-receipt`. "Canjear código" (offer codes de App Store) no tiene equivalente directo.
- El mensaje "No se encontraron los productos… App Store Connect…" se dejó igual que iOS.
- **Bloqueo**: BiometricPrompt con `BIOMETRIC_WEAK | DEVICE_CREDENTIAL`. Misma clave
  (`monavi.biometricLock.enabled`), apagado por defecto, se bloquea al abrir y al volver
  (gracia 0), tapa el contenido en "recientes" (además `setRecentsScreenshotEnabled(false)` en
  API 33+). Los textos de método ("tu huella", "tu rostro", "el bloqueo de pantalla") y el pie de
  Seguridad dicen "teléfono" en vez de "iPhone"/Face ID.
- **Seguridad en Ajustes**: `SecuritySettingsScreen` está lista; enlazarla desde Ajustes es del grupo de Ajustes.
- **Onboarding, paso 14 ("Registra sin esfuerzo")**: copia exacta de iOS, que habla del Centro de
  control, el doble toque atrás del iPhone y widgets. En Android serían Ajustes rápidos y widgets:
  decisión de producto pendiente.
- `startFreshOnThisDevice`, el cierre de sesión y el arranque ya usan core (`PrimaryAccount`,
  `DetectedMovementStore.clearAll`, `EmergencyFund`/redondeo/`SavingsChallengeStore`). Quedan
  `TODO(etapa 3)` porque no están en core: borrar el token de push antes de cerrar sesión,
  registro del dispositivo y DeviceCheck. Los avisos programados se borran con
  `Reminders.removeAllScheduled()` y los widgets con `MonAviWidgets.clear()` al reiniciar la
  cuenta y también al cerrar sesión.
- Idioma fijo "es" (`AppState.APP_LANGUAGE`; `AppLanguage` no está en core); no hay cambio de idioma ni "reinicio".
- El país es `core.AppCountry` (guardado en el almacén compartido), así que el formato de montos de
  todas las pantallas que usan `core.MoneyFormat` sigue el país que elige la raíz. Leer montos usa
  `AppCountry.parseAmount` de core (como `Decimal(string:)`: toma el número del inicio del texto).
- Sin hápticos en las hojas de Entrar; la fiesta del onboarding sí usa `CelebrationFeedback`.
- «Págate primero» (alerta de RootView) y la `.celebration` global no están en la raíz: son de otros grupos.
- Precio con `es-US` ("$4.99"), igual que el formato de iOS en Panamá.
