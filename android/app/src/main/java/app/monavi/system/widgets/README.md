# Widgets, atajos del icono y mosaico de Ajustes rápidos

Port de `MonAviWidget/` (WidgetKit), `MonAvi/Core/DayWidgetUpdater.swift`,
`MonAvi/Shared/DayWidgetSnapshot.swift`, `MonAvi/Shared/BudgetWidgetSnapshot.swift` y de los App
Shortcuts / controles de iOS (`MonAvi/Core/MonAviShortcuts.swift`, `QuickAddControl`).

Los widgets usan **Jetpack Glance** (`androidx.glance:glance-appwidget:1.1.1`). El mosaico y los
atajos viven en `app.monavi.system.shortcuts` y en `res/xml/shortcuts.xml`.

## Cómo fluyen los datos

Igual que en iOS: **la app escribe un snapshot y el widget solo lo lee**; el widget nunca habla con
Supabase.

1. Hoy (`DayJournalModel` / `DayJournalScreen`) llama `WidgetRefresher.refresh()` al recargarse y
   después de anotar, corregir o eliminar un movimiento → `MonAviWidgets.refreshDay()` pide los
   movimientos del mes (`TransactionsRepository.fetchSince`, tope 1500, como iOS), arma el
   `DayWidgetSnapshot` y lo guarda. Las llamadas seguidas se juntan en una (400 ms).
2. Presupuestos (`BudgetsViewModel`) y Hoy (al cargar sus presupuestos) llaman
   `MonAviWidgets.publishBudgets(progresses)` → `BudgetWidgetSnapshot`.
3. `WidgetSnapshotStore` guarda ambos como JSON (kotlinx.serialization) en el archivo de
   SharedPreferences `monavi_widgets`, con las mismas claves que el App Group de iOS
   (`day_widget_snapshot_v1`, `budget_widget_snapshot_v1`, `day_widget_hide_amounts`).
4. `MonAviWidgets` sube `revision` y llama `GlanceAppWidget.updateAll()`: los widgets abiertos
   vuelven a leer el snapshot (`widgetRevision()` + `remember`).
5. Al cerrar sesión, eliminar la cuenta o empezar de cero (`AppState`), `MonAviWidgets.clear()`
   borra los snapshots y el ojo y redibuja (vacíos). Al cambiar de país se redibujan (moneda).

`MonAviWidgets.install(context)` se llama en `MonAviApp.onCreate`. Sin eso (pruebas en la JVM) todas
las funciones son no-op, así que las pantallas pueden llamar `WidgetRefresher` sin cuidado.

## iOS → Kotlin

| iOS | Android |
| --- | --- |
| `DayWidgetSnapshot` (Codable, App Group) | `DayWidgetSnapshot` (@Serializable) en `WidgetSnapshots.kt` |
| `DayWidgetUpdater.snapshot(from:now:calendar:)` | `DayWidgetSnapshot.build(transactions, now, calendar)` |
| `DayWidgetUpdater.refresh(userId:)` | `MonAviWidgets.refreshDay()` / `refreshDayNow()` |
| `BudgetWidgetSnapshot` + `BudgetsViewModel.publishWidgetSnapshot()` | `BudgetWidgetSnapshot.build(progresses)` + `MonAviWidgets.publishBudgets()` |
| `UserDefaults(suiteName: "group.app.monavi.shared")` | `WidgetSnapshotStore` (SharedPreferences `monavi_widgets`) |
| `DayWidgetSnapshot.clear()` / `BudgetWidgetSnapshot.clear()` | `MonAviWidgets.clear()` |
| `WidgetCenter.shared.reloadAllTimelines()` | `MonAviWidgets.reloadAll()` (`updateAll`) |
| `DayWidget` (systemSmall/Medium/Large) | `DayWidget` + `DayWidgetReceiver`, `SizeMode.Exact` |
| `ToggleWidgetAmountsIntent` (botón del ojo) | `ToggleWidgetAmountsAction` (`actionRunCallback`) |
| `BudgetWidget` (systemSmall/Medium) | `BudgetWidget` + `BudgetWidgetReceiver` |
| `InvoiceScanWidget` (`widgetURL` monavi://scan) | `InvoiceScanWidget` + `InvoiceScanWidgetReceiver` |
| `Link(destination:)` monavi://voice y monavi://add | `openUrlAction(context, WidgetLinks.VOICE)` / `WidgetLinks.ADD` |
| `configurationDisplayName` / `description` | `android:label` del receiver / `android:description` (`res/values/system_widgets.xml`) |
| `placeholder` / `context.isPreview` | `previewLayout` (`res/layout/widget_preview_*.xml`, Android 12+) y `previewImage` |
| App Shortcuts (`MonAviShortcuts`) | Atajos estáticos del icono (`res/xml/shortcuts.xml`) |
| `QuickAddControl` (Centro de control) | `QuickAddTileService` (Ajustes rápidos) |

## Tamaños

| iOS | Android (celdas) | Notas |
| --- | --- | --- |
| systemSmall | 2×2 | "Tu día": Hoy + Te queda (o Mes). Presupuestos: 1. Escanear factura. |
| systemMedium | 4×2 (por defecto) | "Tu día": totales + Voz/Agregar. Presupuestos: los que quepan (hasta 4). |
| systemLarge | 4×4 | "Tu día": + Recientes (hasta 5, según el alto). |

Los widgets usan `SizeMode.Exact`: el diseño se elige con el tamaño real que informa el launcher, y
en celdas chicas (~110dp de alto) hay una versión compacta. Las capturas de referencia están en
`android/screenshots-ui/widget_*.png` (`./gradlew recordRoborazziDebug --tests 'app.monavi.system.*'`).

Colores: los de `ui/theme` (`MonAviBrand.primary` y `alert`, `label`/`secondaryLabel` claros y
oscuros); el fondo sigue el modo del sistema (`drawable/` y `drawable-night/widget_background.xml`).

## Atajos y mosaico

- **Atajos del icono** (mantener presionado): "Anotar gasto" (`monavi://add`), "Anotar con mi voz"
  (`monavi://voice`) y "Escanear factura" (`monavi://scan`). Iconos adaptables con el glifo en teal.
- **Ajustes rápidos**: mosaico "Anotar gasto" → `monavi://add`. En Android 14+ usa
  `startActivityAndCollapse(PendingIntent)`; antes, el `Intent`.
- Los enlaces los atiende `MainActivity` → `AppLinks` (sin sesión, la app abre la pantalla de entrar
  y el pedido espera, como en iOS).

## Diferencias con iOS

- **Sin pantalla bloqueada ni Centro de control**: los teléfonos Android no tienen widgets en la
  pantalla bloqueada (accessoryCircular/Rectangular/Inline). El control "Escanear factura" del
  Centro de control queda como atajo del icono; "Anotar gasto" como mosaico de Ajustes rápidos.
- **Actualización a medianoche**: iOS vuelve a dibujar a la medianoche exacta. Aquí el widget se
  redibuja cuando la app escribe y cada hora (`updatePeriodMillis`); si el snapshot es de otro día,
  "Hoy" se muestra en $0 al redibujar (`isFromToday`).
- **Barras de presupuesto**: en Android 11 o anterior `LinearProgressIndicator` ignora el color
  (usa el de la marca del sistema); en Android 12+ usa el color del presupuesto.
- **Sin cifras monoespaciadas ni Nunito**: RemoteViews no permite fuentes propias; se usa la del
  sistema.
- **Siri / Google Assistant**: no se portaron las App Actions de Google Assistant (equivalente a
  los App Intents con frases de Siri, `AddMonAviExpenseIntent`, `QuickExpenseIntent`). Queda
  pendiente.
