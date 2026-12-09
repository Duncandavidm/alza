# MonAvi para Android

App nativa (Kotlin + Jetpack Compose) que usa el mismo Supabase que la app de iPhone.

## Abrir y correr

1. Instala Android Studio (Ladybug o más nuevo).
2. **File → Open** y elige la carpeta `android/` del repositorio.
3. Espera a que termine "Gradle sync" y toca ▶︎ con un emulador o un teléfono conectado.

Desde la terminal:

```bash
cd android
./gradlew assembleDebug        # APK de prueba en app/build/outputs/apk/debug/
./gradlew bundleRelease        # AAB para Play Store (necesita la llave de firma)
```

## Qué incluye (fase 1)

- Entrar y crear cuenta con correo y contraseña; recuperar contraseña con código por correo.
- Onboarding corto (nombre, cuenta principal, ahorros, primer presupuesto).
- Hoy, Anotar movimiento (con el guardián de saldo negativo), Resumen del mes y Presupuestos.
- Ajustes: documentos legales, soporte, cerrar sesión y eliminar cuenta.
- Recordatorios locales como en iPhone (cuentas por pagar, fijos, tarjetas, ahorro, anotar el día,
  factura): `app/src/main/java/app/monavi/system/reminders/README.md`.

## Pendiente antes de publicar

- Suscripción con Google Play Billing + verificación en el servidor (`verify-google-purchase`).
- Comercios aliados y canjes (con verificación de correo).
- Escaneo de facturas DGI y cashback.
- Análisis e IA (insights, preguntas, voz).
- Llave de firma de subida (upload key) y ficha de Play Store.

## Widgets, atajos del icono y Ajustes rápidos

Port de `MonAviWidget/` y de los App Shortcuts de iOS (detalle, mapa iOS → Kotlin y diferencias en
[`app/src/main/java/app/monavi/system/widgets/README.md`](app/src/main/java/app/monavi/system/widgets/README.md)):

| iOS | Android |
| --- | --- |
| Widget "Tu día" (DayWidget) | Widget Glance `DayWidget` (2×2, 4×2, 4×4) con Voz / Agregar |
| Widget Presupuestos (BudgetWidget) | Widget Glance `BudgetWidget` (2×2, 4×2) |
| Widget "Escanear factura" (InvoiceScanWidget) | Widget Glance `InvoiceScanWidget` (2×2) → `monavi://scan` |
| `DayWidgetUpdater` + snapshot en el App Group | `MonAviWidgets` + `WidgetSnapshotStore` (JSON en SharedPreferences) |
| App Shortcuts (Siri / Atajos) | Atajos al mantener presionado el icono: Anotar gasto, Anotar con mi voz, Escanear factura |
| Control "Anotar gasto" (Centro de control) | Mosaico "Anotar gasto" de Ajustes rápidos (`QuickAddTileService`) |

No hecho: App Actions de Google Assistant (el equivalente a las frases de Siri y a
`AddMonAviExpenseIntent` / `QuickExpenseIntent`), ni widgets de pantalla bloqueada (los teléfonos
Android no los tienen).
