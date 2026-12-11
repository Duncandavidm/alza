# Contenido de la app: declaraciones de Play Console — MonAvi Android 1.0.0

Dónde: Play Console → MonAvi → **Supervisar y mejorar → Política y programas → Contenido de la app**
(App content). Cada sección de abajo es una tarjeta de esa página. La Seguridad de los datos está
en `seguridad-datos.md`.

---

## 1. Acceso a la app (App access)

Elige: **Toda la funcionalidad o parte de ella está restringida** → **Agregar instrucciones**.

> **Importante:** en Android la app pide la suscripción para pasar del onboarding (pantalla de
> MonAvi Pro) y todavía no se puede comprar desde Google Play. La cuenta de revisión tiene que
> tener **la suscripción activa del lado del servidor** (`get_entitlement_status` devuelve
> `active`), el **correo verificado** (para poder probar un canje), **sin verificación en 2 pasos**,
> el **país Panamá**, el permiso de IA dado y algunos datos de ejemplo (cuentas, movimientos, una
> deuda, una factura). Sin eso el revisor se queda en el paywall y rechaza la app.

Nombre de las instrucciones: `Cuenta de revisión`

Usuario y contraseña: **[cuenta de revisión: la pone David]** (no escribas la contraseña en este
repositorio; pégala solo en Play Console).

Otras instrucciones (en inglés, el revisor las lee así). Play Console admite **máximo 500
caracteres**; este texto tiene 484:

```
Sign in with the email and password above ("Iniciar sesión"). The account has active MonAvi Pro, a verified email and sample data; 2-step verification is off. Try: Today tab mic ("12 dollars on lunch") or +; Budgets, Debts, Savings goals; Ask MonAvi (AI allowed). Rewards: scan a Panamanian receipt QR, or share a receipt image/PDF to MonAvi. Bank transactions: Settings > Bank transactions > "Try it" > "Test with this notice". Purchases aren't available on Android yet; none needed.
```

Marca la casilla **«Los detalles de inicio de sesión… proporcionan acceso completo a todas las
funciones… incluido contenido premium»**, porque la cuenta de revisión tiene MonAvi Pro activo.

Si para cuando subas la app ya hay Google Play Billing, borra la última frase.

---

## 2. Anuncios (Ads)

Pregunta: **¿Tu app contiene anuncios?**

Respuesta recomendada: **No, mi app no contiene anuncios.** No hay ningún SDK de anuncios
(revisado en `android/app/build.gradle.kts`) ni banners ni anuncios de terceros.

> **Decide tú:** la app muestra «Ofertas de marcas» (campañas de cashback extra) y descuentos de
> comercios aliados. Si alguna marca o comercio **le paga a MonAvi** por aparecer en la app, Google
> lo considera publicidad y la respuesta tiene que ser **Sí** (sale la etiqueta «Contiene
> anuncios»). Si solo ponen su premio o su descuento y no le pagan a MonAvi, deja **No**.

## 3. ID de publicidad (Advertising ID)

Pregunta: **¿Tu app usa el ID de publicidad?** → **No**.

Antes de responder, revisa que el permiso `com.google.android.gms.permission.AD_ID` no esté en el
manifiesto final: Android Studio → Build → Analyze APK (o el explorador del App Bundle en Play
Console) → `AndroidManifest.xml`. El manifiesto de la app no lo pide; si alguna librería lo
agregara, quítalo con `tools:node="remove"`.

---

## 4. Clasificación del contenido (cuestionario IARC)

- Correo de contacto para IARC: `hola@maday.app`
- Categoría: **Todas las demás apps — Utilidad, productividad, comunicación u otras** (no es juego,
  no es red social, no es app de noticias ni de educación).

| Pregunta del cuestionario | Respuesta |
| --- | --- |
| Violencia (cualquier tipo, también caricaturesca o de fantasía) | No |
| Miedo / contenido que asusta | No |
| Sexualidad, desnudez, contenido sexual | No |
| Apuestas o juegos de azar con dinero real, o simulados | **No** (el cashback se gana por facturas verificadas; no hay azar, sorteos ni apuestas) |
| Lenguaje vulgar u ofensivo | No |
| Drogas, alcohol o tabaco (referencias, uso o venta) | No |
| Humor grosero | No |
| Discriminación | No |
| ¿Los usuarios pueden interactuar o intercambiar contenido entre sí (chat, publicaciones, fotos)? | **No** (no hay chat ni contenido entre personas; el código de invitación solo da cashback) |
| ¿La app comparte la ubicación física actual del usuario con otros usuarios? | **No** (la app no usa la ubicación) |
| ¿La app comparte información personal del usuario con terceros? | **No** (ver nota) |
| ¿La app permite comprar productos digitales? | **Sí** si ya hay Google Play Billing (suscripción MonAvi Pro). **No** mientras no se pueda comprar en Android. Cambia la respuesta cuando se active el cobro |
| ¿La app incluye o promociona contenido en línea que no viene en la descarga (por ejemplo, contenido generado por IA)? | **Sí.** La app trae del servidor los comercios aliados, sus descuentos y beneficios, y muestra respuestas y consejos generados por IA (Pregunta a MonAvi, análisis). Es contenido de finanzas personales y de comercios aliados; no hay contenido de otros usuarios |
| ¿Incluye recompensas en metálico, tarjetas regalo, jugar para ganar, criptomonedas convertibles o activos digitales transferibles (NFT)? | **No.** El cashback no es dinero en efectivo: no se puede retirar, transferir ni cambiar por dinero, y solo se usa en los comercios aliados para canjear productos o desbloquear descuentos (lo dicen los términos de uso). Es un programa de lealtad |
| ¿La app es principalmente informativa o educativa? | **No.** Es una herramienta de finanzas personales; los consejos y las guías son un complemento |
| ¿Es un navegador web o buscador? / ¿Da acceso libre a internet? | No |
| ¿Promociona o vende productos para mayores de edad (alcohol, tabaco, armas)? | No |
| ¿La app es principalmente de noticias? | No |

Nota sobre «comparte información personal»: el comercio aliado ve el nombre de pila con la
inicial del apellido y los últimos 4 dígitos del teléfono **solo cuando la persona muestra su canje
en la caja** (acción de la persona). Si prefieres ser más estricto, responde **Sí**; la
clasificación de edad no cambia, solo agrega el aviso «Comparte información».

Clasificación esperada: **Apto para todo público / PEGI 3 / ESRB Everyone**.

---

## 5. Público objetivo y contenido (Target audience)

| Pregunta | Respuesta |
| --- | --- |
| Grupos de edad objetivo | **Solo 18 años o más** (marca «18 y más»; no marques ningún grupo menor) |
| ¿La app podría atraer a niños sin querer? | **No** (finanzas personales, sin personajes, juegos ni lenguaje para niños) |
| Ficha de la tienda: ¿está pensada para niños? | No |

Con 18+ la app queda fuera de la política de Familias. Ojo: la política de privacidad y los
términos dicen que menores pueden usarla con permiso de sus padres (por la clasificación 4+ de la
App Store); eso no impide elegir 18+, pero conviene alinearlos (ver Revisar en
`seguridad-datos.md`, punto 11).

---

## 6. Funciones financieras (Financial features)

Pregunta: **¿Qué funciones financieras ofrece tu app?**

MonAvi es una app de **finanzas personales**: la persona anota sus gastos, ingresos, deudas,
presupuestos y metas, recibe consejos y gana cashback por facturas. **No** es banco, **no** presta
dinero, **no** guarda dinero, **no** mueve dinero ni hace pagos, **no** es billetera, **no** invierte,
**no** tiene criptomonedas ni seguros.

Qué marcar:

- Si la lista trae una opción de **administración de finanzas personales / presupuesto / control de
  gastos** (o «asesoría financiera» / «gestión de deudas»), marca **solo esa(s)**.
- **No** marques: Banca, Préstamos personales (ni de ningún tipo), Adelantos de salario, Compra
  ahora y paga después, Pagos móviles o billeteras digitales, Transferencias o remesas, Inversión
  o acciones, Criptomonedas, Seguros, Tarjetas de crédito (emisión).
- Si ninguna opción encaja, marca **«Mi app no ofrece ninguna de estas funciones financieras»**.

Lo que se marcó en Play Console (la lista no trae finanzas personales ni presupuesto): **solo
«Recompensas, puntos, programas de fidelidad y otros incentivos»**, por el cashback. No se marcó
«Asesoramiento financiero»: MonAvi da consejos generales, no es un asesor con licencia, y esa opción
puede pedir documentos de registro.

Si Play Console pide una descripción (en inglés):

```
MonAvi is a personal finance manager. Users log their own income, expenses, budgets, debts and savings goals (manually, by voice or by confirming a bank notification on the device), get spending insights and a debt payoff plan, and earn cashback by scanning verified electronic receipts, redeemable for discounts at partner stores. MonAvi is not a bank or a lender: it does not hold, lend, transfer or invest money, does not process payments, and does not connect to users' bank accounts.
```

Préstamos personales: si aparece la pregunta aparte, **No ofrece préstamos**. La sección «Deudas»
solo sirve para que la persona anote las deudas que ya tiene y planee cómo pagarlas.

---

## 7. Otras tarjetas de «Contenido de la app»

| Tarjeta | Respuesta |
| --- | --- |
| App de gobierno | **No.** MonAvi no es del gobierno ni está afiliada a ninguna entidad de gobierno. La descripción de la tienda no nombra a ninguna institución. Si en la revisión Google pregunta por el escaneo de facturas, se puede agregar a la descripción una línea genérica: «MonAvi no está afiliada a ninguna entidad de gobierno.» |
| Apps de salud | No es una app de salud (marca «Mi app no tiene funciones de salud») |
| App de noticias | No |
| Rastreo de contactos / estado de COVID-19 | No |
| Política de privacidad | `https://monavi.maday.app/privacy` |
| Apps de VPN, apuestas, préstamos | No aplica |

---

## 8. Permisos y aviso destacado

Play Console solo tiene **formulario propio** para algunos permisos (SMS, registro de llamadas,
ubicación en segundo plano, todos los archivos, `QUERY_ALL_PACKAGES`, alarmas exactas, servicios en
primer plano, fotos y videos, accesibilidad). **MonAvi no pide ninguno de esos:**

- no pide SMS ni registro de llamadas;
- no pide ubicación;
- no pide `QUERY_ALL_PACKAGES`: usa `<queries>` con la lista exacta de apps de bancos;
- no pide `SCHEDULE_EXACT_ALARM` ni `USE_EXACT_ALARM`: los recordatorios usan
  `setAndAllowWhileIdle` (`AlarmReminderEngine`);
- no pide `READ_MEDIA_IMAGES`: usa el selector de fotos del sistema (`PickVisualMedia`);
- no tiene servicios en primer plano ni de accesibilidad.

Por eso es probable que Play Console no muestre ningún formulario de permisos. Los textos de abajo
sirven igual: para el campo **«Notas para el revisor»** al enviar la versión, para responder si
Google pregunta por correo, y para el video que a veces pide el revisor. Van en inglés porque así
los piden.

### 8.1 Acceso a notificaciones (`NotificationListenerService` / `BIND_NOTIFICATION_LISTENER_SERVICE`)

Para qué: «Movimientos del banco». Cuando llega una notificación de una app de banco, de pagos o de
billetera **de una lista fija** (`BankAppAllowlist`, la misma del `<queries>`), MonAvi lee en el
teléfono el título y el texto, encuentra el monto, el comercio y los últimos 4 dígitos, y muestra
«Pago detectado» para que la persona lo registre o lo descarte. Las notificaciones de cualquier
otra app se descartan sin abrir su contenido. El texto no se guarda ni se sube; solo se guarda el
movimiento que la persona confirma (o el pago con la billetera, si encendió «Anotar mis pagos
automáticamente»). Es opcional y se activa desde Ajustes → Movimientos del banco.

Justificación (inglés):

```
MonAvi is a personal finance app. Its optional "Bank transactions" feature uses NotificationListenerService so users don't have to type every purchase: when a notification arrives from one of a fixed list of banking, payment or phone-wallet apps, MonAvi reads its title and text on the device to find the amount, the merchant and the card's last 4 digits, and shows a "Payment detected" notification so the user can log or dismiss the transaction. Notifications from any app outside that list (messages, email, social media) are discarded without reading their content. The notification text is processed only on the device and is never stored or sent to any server; only the transaction the user confirms is saved to their account. Before sending the user to the system's notification access screen, the app shows an in-app disclosure explaining what is read, why, and what is stored, and the user can revoke access at any time in Android settings.
```

Aviso destacado que **ya muestra la app** antes del botón (pantalla Ajustes → Movimientos del
banco, sección «Qué lee MonAvi y por qué», `features/bankalerts/BankAlertsScreen.kt`,
`DisclosureSection`). Texto exacto en español:

```
Qué lee MonAvi y por qué

Acceso a notificaciones desactivado

MonAvi lee el título y el texto de las notificaciones solo de las apps de bancos, de pagos y de billetera de la lista de abajo. Las de cualquier otra app (mensajes, correo, redes) se ignoran sin leerlas.

Las usa para una sola cosa: encontrar el monto, el comercio y los últimos 4 dígitos de la tarjeta de cada compra, pago o dinero recibido, y preguntarte si quieres registrarlo.

Todo pasa en tu teléfono: el texto de la notificación no se guarda ni se envía a ningún servidor. Solo se guarda en tu cuenta el movimiento que confirmes (o el pago con tu billetera, si eliges anotarlo solo).

[Aceptar y activar el acceso]

Android te pedirá permitir el acceso a notificaciones para MonAvi. Puedes quitarlo cuando quieras.
```

El mismo aviso en inglés (así sale con la app en inglés, de `assets/i18n/en.json`):

```
What MonAvi reads and why

Notification access off

MonAvi reads the title and text of notifications only from the bank, payment and wallet apps in the list below. Notifications from any other app (messages, email, social media) are ignored without being read.

It uses them for one thing only: finding the amount, the merchant and the card's last 4 digits for each purchase, payment or money received, and asking whether you want to log it.

Everything happens on your phone: the notification text is never saved or sent to any server. Only the transaction you confirm is saved to your account (or your wallet payment, if you choose to log it automatically).

[Accept and turn on access]

Android will ask you to allow notification access for MonAvi. You can remove it at any time.
```

> **Punto dudoso:** el aviso tiene el botón «Aceptar y activar el acceso» pero **no tiene un botón
> para decir que no** (la persona puede volver atrás). La política de Google pide que el aviso deje
> aceptar o rechazar con una acción clara. Recomiendo agregar un botón «Ahora no» debajo (cambio de
> código, no se hizo aquí). Además, la política de privacidad tiene que describir este uso (ver
> Revisar en `seguridad-datos.md`, punto 2).

Si el revisor pide un video: graba Ajustes → Movimientos del banco → se ve el aviso → «Aceptar y
activar el acceso» → pantalla del sistema → activar MonAvi → volver → «Pruébalo» con el texto de
ejemplo → llega «Pago detectado» → «Registrar».

### 8.2 Cámara (`CAMERA`)

Para qué: escanear el código QR de las facturas electrónicas (Facturas que suman). La imagen se
procesa en el teléfono (ML Kit en el dispositivo); solo se envía el código de la factura (CUFE). Se
pide al abrir el escáner, no al iniciar la app. La cámara es opcional en el teléfono
(`android:required="false"`).

```
MonAvi uses the camera only when the user opens the receipt scanner, to read the QR code printed on Panamanian electronic receipts and verify them for cashback. Images are processed on the device and are not uploaded or stored; only the receipt's code is sent to MonAvi's server. The permission is requested when the scanner is opened, and the user can also pick a receipt image or PDF instead.
```

### 8.3 Micrófono (`RECORD_AUDIO`)

Para qué: anotar un movimiento o hacer una pregunta diciéndolo («gasté 12 en almuerzo»). El
reconocimiento lo hace el servicio de voz del sistema (`SpeechRecognizer`), que le devuelve a
MonAvi solo el texto. MonAvi no graba, no guarda ni sube audio. Se pide al tocar el micrófono.

```
MonAvi uses the microphone only when the user taps the microphone button to log a transaction or ask a question by voice. Speech is converted to text by the device's speech recognition service; MonAvi receives only the text and never records, stores or uploads audio. The permission is requested the first time the user taps the microphone, and the app works fully without it (transactions can be typed).
```

### 8.4 Notificaciones (`POST_NOTIFICATIONS`, Android 13+)

Para qué: recordatorios que la persona activa (cuentas por pagar, pagos fijos, fechas de pago de
tarjetas, ahorro, anotar el día, escanear la factura) y el aviso «Pago detectado / Ingreso
detectado» de Movimientos del banco. Son notificaciones locales (no hay push en Android todavía).

```
MonAvi posts local notifications for reminders the user turns on (bills due, recurring payments, credit card payment dates, savings and daily logging reminders) and for "Payment detected" alerts from the optional bank transactions feature, with Log / Review / Dismiss actions. Notifications are scheduled on the device; the user can turn each reminder type off in the app or block notifications in Android settings.
```

### 8.5 Arranque y alarmas (`RECEIVE_BOOT_COMPLETED`; sin alarmas exactas)

Para qué: al reiniciar el teléfono o actualizar la app, Android borra las alarmas; MonAvi las
vuelve a programar para que los recordatorios sigan llegando (`ReminderBootReceiver`). No usa
`SCHEDULE_EXACT_ALARM` ni `USE_EXACT_ALARM`, así que no hay declaración de alarmas exactas.

```
MonAvi uses RECEIVE_BOOT_COMPLETED only to re-schedule the user's local reminders after the device restarts or the app is updated, because Android clears scheduled alarms. Reminders use inexact alarms (setAndAllowWhileIdle); the app does not request SCHEDULE_EXACT_ALARM or USE_EXACT_ALARM and does not start any background service at boot.
```

### 8.6 Otros permisos del manifiesto (no necesitan declaración)

| Permiso | Para qué |
| --- | --- |
| `INTERNET` | Hablar con el servidor de MonAvi |
| `VIBRATE` | Vibración corta al celebrar un logro |
| `USE_BIOMETRIC` (lo agrega la librería de biometría) | Bloquear la app con huella, rostro o PIN (Ajustes → Seguridad) |
| `<queries>` de apps de bancos | Saber cuáles de las apps de la lista están instaladas, para mostrarlas en «Apps que MonAvi escucha» (no es `QUERY_ALL_PACKAGES`) |
| `BIND_QUICK_SETTINGS_TILE` (del mosaico) | Mosaico «Anotar gasto» en Ajustes rápidos |
