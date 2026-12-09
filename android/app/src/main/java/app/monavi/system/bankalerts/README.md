# `app.monavi.system.bankalerts`: movimientos del banco en Android

Port de "Movimientos del banco" de iOS (detección automática de compras, pagos y dinero recibido
a partir de los avisos del banco o de la billetera). En iOS el aviso llega por una automatización
de Atajos (`DetectBankMovementIntent`); en Android lo entrega un `NotificationListenerService`
que la persona activa en **Ajustes de Android > Acceso a notificaciones**.

Las pantallas viven en `features/bankalerts` (ver más abajo). La lógica pura que ya estaba
portada sigue en `core/bankalerts` (`BankAlertParser`, `DetectedMovementStore`).

## Cómo funciona

1. Llega una notificación al teléfono. `BankNotificationListener.onNotificationPosted` mira
   **primero el paquete**: si no está en `BankAppAllowlist` o la persona lo apagó en
   "Apps que MonAvi escucha", se descarta sin abrir su contenido.
2. Se ignoran los resúmenes de grupo y las notificaciones fijas (`ongoing`).
3. Se lee el título, el texto y el texto largo **en memoria**. Con una huella SHA-256 de
   app + `Notification.when` + texto (`BankAlertsPrefs.markSeen`) no se cuenta dos veces la
   misma notificación (Android la vuelve a entregar cuando la app la actualiza o el servicio se
   reconecta). Solo se guarda la huella, nunca el texto; vence en 24 h (máx. 200).
4. `BankNotificationReader` decide si es un movimiento:
   - apps de banco o de pagos → `BankAlertParser` (el mismo de iOS);
   - billeteras → `WalletNotificationParser` (comercio en el título, monto y tarjeta en el texto).
5. `DetectedMovementActions.detect` (port de iOS):
   - sin sesión, no hace nada;
   - pago con la billetera y "Anotar mis pagos automáticamente" encendido → se anota solo con
     `TransactionsRepository.add` en la cuenta de esa tarjeta (o la principal) y avisa
     «Gasto anotado ✓»; si parece repetido, no hay cuentas o falla la red, queda por confirmar;
   - si no, queda en `DetectedMovementStore` (que ya junta el mismo movimiento avisado por dos
     apps: mismo monto, tipo y tarjeta en 15 min) y avisa «Pago detectado» / «Ingreso detectado».
6. La notificación de MonAvi (`BankAlertNotifications`, canal `monavi-detectados`) abre
   `monavi://detected?id=<uuid>` → `MainActivity` → `NotificationRouter.handleOpenURL` →
   `DetectedMovementsHost` (en `MainScreen`) abre la revisión. Sus botones **Registrar** y
   **Descartar** van a `DetectedMovementActionReceiver` (no exportado) sin abrir la app;
   **Revisar y editar** abre la revisión.

## Lista de apps permitidas

Una sola lista en `BankAppAllowlist.apps` (paquete, tipo y país). Cada paquete también va en el
`<queries>` del `AndroidManifest.xml` (para saber si está instalada y mostrar su nombre con
`PackageManager`); la prueba `manifestQueriesCoverAllowlist` falla si falta alguno. Los nombres
que se ven en pantalla los da el sistema: el código no tiene nombres de bancos.

| Tipo | Paquetes |
|---|---|
| Billeteras | `com.google.android.apps.walletnfcrel`, `com.samsung.android.spay` |
| Panamá | `com.bgeneral`, `com.banistmo.transaccional.personas`, `net.bac.sbe.android`, `com.bac.bancamovil`, `pa.com.cajadeahorros.personalapp`, `pa.com.banconal.mobile`, `pa.com.globalbank.mobile`, `com.banesco.banescomovilpa.tcmbpa.android`, `com.credicorpbank.credicorp`, `com.stgeorgesbankp.app`, `pa.com.aliado.app`, `com.yappy` |
| Colombia | `co.com.bancolombia.personas.superapp`, `com.nequi.MobileApp`, `com.davivienda.daviviendaapp`, `com.davivienda.daviplataapp`, `com.bancodebogota.bancamovil`, `co.com.bbva.mb`, `com.grupoavaloc1.bancamovil`, `com.grupoavalpo.bancamovil`, `com.grupoavalav1.bancamovil`, `eu.netinfo.colpatria.system`, `com.bcs.retail`, `co.com.lulobank.production`, `co.com.bancofalabella.mobile.omc`, `com.nu.production`, `com.mercadopago.wallet` |

Los paquetes se comprobaron en Google Play (diciembre de 2026). No se incluyó
`com.google.android.gms` (algunos teléfonos antiguos publican ahí los pagos): tiene muchas
otras notificaciones y ampliaría lo que se lee.

## iOS → Kotlin

| iOS | Kotlin |
|---|---|
| `Core/BankAlerts/DetectBankMovementIntent.swift` (`DetectBankMovementIntent`, automatización de Atajos) | `BankNotificationListener.kt` (servicio) + `BankNotificationReader.kt` |
| `DetectedMovementActions.detect / detectPayment / keepForConfirmation / registerAutomatically` | `DetectedMovementActions.detect` (la billetera entra por el mismo camino) |
| `DetectedMovementActions.suggestedAccountId / suggestedCategory / alreadyLogged` | `DetectedMovementRules.kt` (puro, con pruebas) |
| `DetectedMovementActions.register / registerFromNotification / dismiss` | `DetectedMovementActions.kt` |
| `walletAutoRegisterKey` (`monavi.walletAutoRegister`) | `BankAlertsPrefs.walletAutoRegister` (misma clave) |
| `UNNotificationCategory` "Registrar / Revisar y editar / Descartar" | `BankAlertNotifications.kt` + `DetectedMovementActionReceiver.kt` |
| `userInfo["screen": "detected", "detectedId"]` | `monavi://detected?id=…` (`DetectedMovementLinks.kt`, `NotificationRouter`) |
| `Notification.Name.detectedMovementsChanged` | `DetectedMovementActions.revision` (estado de Compose) |
| Automatización "Transacción" de Wallet (Apple Pay) | notificación de la billetera del teléfono (`WalletNotificationParser`) |
| `Features/BankAlerts/BankAlertsGuideView.swift` | `features/bankalerts/BankAlertsScreen.kt` |
| `Features/BankAlerts/DetectedMovementViews.swift` (`DetectedMovementsCard`, `DetectedMovementReviewView`) | `features/bankalerts/DetectedMovementViews.kt` (+ `DetectedMovementsTodayCard` en Hoy) |
| `Features/BankAlerts/WalletCardLinksView.swift` | `features/bankalerts/WalletCardLinksScreen.kt` |
| `Features/Points/WalletAutomationGuideView.swift` (interruptor y enlace a «Tus tarjetas») | sección "Pagos con tu billetera" de `BankAlertsScreen` |

## Política de Google Play (acceso a notificaciones)

- **Aviso claro dentro de la app** (Prominent Disclosure): antes del botón que abre
  `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`, la sección "Qué lee MonAvi y por qué" dice qué
  se lee (título y texto de las notificaciones de las apps de la lista), para qué (encontrar
  monto, comercio y últimos 4 dígitos para preguntarte si registrarlo), qué se guarda y qué no
  (el texto nunca se guarda ni se sube) y cómo apagarlo. El botón dice "Aceptar y activar el
  acceso"; la decisión final es de la persona en la pantalla del sistema.
- **Uso limitado**: solo las apps de la lista (y solo las encendidas); todo se procesa en el
  teléfono; al servidor solo llega el movimiento que se confirma (o el pago con la billetera si
  se eligió anotarlo solo), igual que un movimiento escrito a mano.
- **Formulario de Play Console**: hay que declarar el uso del permiso
  `BIND_NOTIFICATION_LISTENER_SERVICE` (función principal: registrar movimientos del banco) y en
  la sección de Seguridad de los datos, "Información financiera > Historial de compras" recogida
  solo cuando la persona confirma. La política de privacidad debe describir este uso.
- El estado (activado o desactivado) se lee al volver a la pantalla (`LifecycleResumeEffect`).

## Diferencias con iOS

- **Fuente del aviso:** notificaciones de las apps de la lista, no SMS ni correo (Android no deja
  leer SMS para esto y el correo no pasa por notificaciones de forma fiable). La guía de Atajos
  (Notificación / SMS / Correo) se reemplaza por el acceso a notificaciones y la lista de apps.
- **Apple Pay → billetera del teléfono:** se lee la notificación de pago de la billetera. La
  tarjeta se enlaza por los últimos 4 dígitos si la notificación los trae (así el mismo pago
  avisado por la billetera y por el banco se cuenta una vez); si no, por su nombre
  (`wallet:<nombre>`, como iOS).
- **Comercio aliado y factura:** iOS busca el comercio aliado (`partner_merchants`) y programa
  «Escanea la factura de este pago» (`NotificationManager.scheduleReceiptScanReminder`). En
  Android todavía no: esos recordatorios son del trabajo de recordatorios.
- **Límite de gasto** en la revisión (presupuesto del mes): no se portó todavía.
- **Cerrar sesión:** `AppState` ya llama a `DetectedMovementStore.clearAll()`; las huellas y las
  apps elegidas son del teléfono y se quedan.
- **Origen:** en los avisos del banco se muestra el nombre de la app que da el sistema; en la
  billetera, "Wallet".

## Pruebas (JVM)

`app/src/test/java/app/monavi/system/bankalerts/`:

- `BankNotificationReaderTests`: lista de apps (lo que no está se ignora; apps apagadas; el
  manifiesto cubre la lista), avisos reales en español con dólares (B/., USD, US$) y pesos
  colombianos ($85.900,00), dinero recibido, billetera (pesos, inglés, comercio en el texto,
  reembolsos, avisos que no son pagos), códigos/promociones/rechazos, y repetidos (huella,
  vencimiento, el mismo pago por la billetera y el banco).
- `DetectedMovementRulesTests`: cuenta y categoría sugeridas, "parece que ya lo anotaste" y el
  enlace monavi://detected.
