# Seguridad de los datos (Data safety) — MonAvi Android 1.0.0

Dónde: Play Console → **Contenido de la app (App content) → Seguridad de los datos**.

Estas respuestas salen de leer el código de Android (no de la app de iPhone):
`android/app/src/main/AndroidManifest.xml`, `data/model`, `data/repo`, `system/bankalerts`,
`system/device/DeviceIdentity.kt`, `features/*` y las funciones de `supabase/functions/`. Al final
está la sección **Revisar** con lo que la política de privacidad dice distinto.

## Cómo cuenta Google «recopilar» y «compartir»

- **Recopilar** = el dato sale del teléfono hacia nuestros servidores o los de un proveedor
  (Supabase guarda la base de datos; Anthropic, la IA; Brevo, los correos). Lo que se procesa solo
  en el teléfono **no** se declara.
- **Compartir** = pasarle datos a **otra empresa** que no trabaja para nosotros. Google dice que
  **no** es compartir: (a) dárselo a un proveedor que lo procesa por encargo nuestro (Supabase,
  Anthropic, Brevo, Vercel), (b) cuando la persona hace algo que claramente lo envía (mostrar su
  canje en la caja de un comercio), (c) datos anónimos y agregados (los estudios de mercado de
  grupos de 5 o más), (d) por obligación legal. Por eso todo va con **Compartido: No**.

## Preguntas generales

| Pregunta | Respuesta |
| --- | --- |
| ¿Tu app recopila o comparte alguno de los tipos de datos del usuario requeridos? | **Sí** |
| ¿Todos los datos del usuario que recopila la app están encriptados en tránsito? | **Sí** (todo va por HTTPS a Supabase; las funciones del servidor hablan con la IA y la DGI por HTTPS) |
| ¿Proporcionas una forma para que los usuarios soliciten que se borren sus datos? | **Sí**: en la app (Ajustes → Eliminar cuenta, borra la cuenta y en cascada todos sus datos) y por correo a hola@maday.app |
| URL para pedir que se borre la cuenta (Play la exige) | `https://monavi.maday.app/support#eliminar-cuenta` (ya tiene los pasos de la app y qué se borra) |
| ¿Quieres borrar solo algunos datos sin borrar la cuenta? (opcional) | **Sí**: cada movimiento, cuenta, presupuesto, deuda, meta y sugerencia se puede borrar en la app; el perfil opcional se puede dejar en blanco en Ajustes → Mi perfil |
| Revisión de seguridad independiente (MASA) | **No** |
| ¿La app es parte de la política de Familias? | No (ver público objetivo en `declaraciones.md`) |

Exportar datos: Ajustes → Exportar / Importar da un CSV con los movimientos y los pagos fijos
(no es una pregunta del formulario, pero sirve si Google pregunta por acceso a los datos).

## Tipos de datos

Leyenda de propósitos de Google: **Funcionalidad** de la app, **Análisis**, **Comunicaciones del
desarrollador**, **Publicidad o marketing**, **Prevención de fraudes, seguridad y cumplimiento**,
**Personalización**, **Administración de la cuenta**.

«Efímero» = Google pregunta si el dato se procesa solo en memoria y no se guarda. Solo se marca
cuando **todo** lo de ese tipo es así.

### Información personal

| Dato | ¿Se recopila? | ¿Se comparte? | ¿Efímero? | Obligatorio u opcional | Para qué | De dónde sale en el código |
| --- | --- | --- | --- | --- | --- | --- |
| Nombre | **Sí** | No | No | **Opcional** (el nombre del onboarding y de Ajustes → Mi perfil se puede dejar en blanco) | Funcionalidad, Personalización (saludo y consejos), Administración de la cuenta | `profiles.full_name` (`OnboardingProfileUpdate`, `ProfileSettingsRow`); también va a la IA si la persona dio permiso |
| Dirección de correo electrónico | **Sí** | No | No | **Obligatorio** (cuenta con correo y contraseña) | Administración de la cuenta, Funcionalidad (códigos por correo), Prevención de fraudes (verificar el correo antes del primer canje) | `AuthRepository.signUp/signIn`, `EmailVerificationRepository`; los correos los manda Brevo como proveedor |
| ID de usuario | **Sí** | No | No | **Obligatorio** | Funcionalidad, Administración de la cuenta, Análisis, Prevención de fraudes | id de la cuenta de Supabase (`user_id` en todas las tablas); código de invitación (`referral_code`) |
| Dirección | No | — | — | — | — | — |
| Número de teléfono | **Sí** | No | No | **Opcional** (Ajustes → Mi perfil) | Funcionalidad (la caja del comercio ve los últimos 4 dígitos para encontrar tu canje), Prevención de fraudes (revisión de cuentas repetidas, migración 0100) | `profiles.phone` (`ProfileSettingsRow`) |
| Raza y etnia, ideas políticas o religiosas, orientación sexual | No | — | — | — | — | — |
| Otra información | **Sí** | No | No | **Opcional** (todo el estudio inicial se puede saltar; solo el país y el idioma los fija la app) | Personalización, Funcionalidad, Análisis, Publicidad o marketing (solo avisos propios y solo si la persona aceptó «Recibir promociones y regalos») | edad, género, estado civil, dependientes, ocupación, metas, tolerancia al riesgo, ingreso variable, país e idioma (`OnboardingProfileUpdate`, `ProfileSettingsRow`) |

### Información financiera

| Dato | ¿Se recopila? | ¿Se comparte? | ¿Efímero? | Obligatorio u opcional | Para qué | De dónde sale |
| --- | --- | --- | --- | --- | --- | --- |
| Información de pago del usuario (número de tarjeta, cuenta bancaria) | **No** | — | — | — | — | La app nunca pide el número de tarjeta ni claves del banco. De las tarjetas solo guarda nombre, cupo, tasa, fechas y, si la persona lo anota, los últimos 4 dígitos (eso va en «Otra información financiera»). Las compras de la suscripción las cobrará Google Play: MonAvi no ve la tarjeta |
| Historial de compras | **Sí** | No | No | **Opcional** (solo si escanea facturas) | Funcionalidad (cashback, «Tus compras», campañas de marcas), Análisis, Personalización, Publicidad o marketing (avisos propios, solo con permiso), Prevención de fraudes (facturas repetidas) | `dgi_receipts`: CUFE, comercio, fecha, monto, forma de pago y productos de la factura (`DgiReceiptsRepository`, función `lookup-dgi-receipt`); canjes y beneficios usados (`RewardsRepository`); estado de la suscripción (`get_entitlement_status`) |
| Puntaje crediticio | No | — | — | — | — | — |
| Otra información financiera | **Sí** | No | No | **Obligatorio** (la app no sirve sin anotar al menos una cuenta y movimientos) | Funcionalidad, Personalización (consejos, presupuesto recomendado, qué pagar primero), Análisis (interno) | cuentas y saldos, movimientos (también los que se confirman desde un aviso del banco), presupuestos, deudas, tarjetas, metas de ahorro, pagos fijos, cuentas por pagar, ingresos y documento de ingresos aprobado, cashback (`TransactionsRepository`, `AccountsRepository`, `BudgetsRepository`, `DebtsRepository`, `SavingsRepository`, `RecurringRepository`, `BillsRepository`, `IncomeVerificationRepository`) |

### Salud y actividad física

No se recopila nada.

### Mensajes

| Dato | ¿Se recopila? | Nota |
| --- | --- | --- |
| Correos electrónicos | No | — |
| SMS o MMS | No | La app no tiene permiso de SMS |
| Otros mensajes en la app | **No** | El **texto de las notificaciones del banco** se lee solo en el teléfono (`BankNotificationListener` → `BankNotificationReader`) y no se guarda ni se envía; solo se guarda una huella SHA-256 local para no contar dos veces el mismo aviso. Lo que llega al servidor es el movimiento que la persona confirma (declarado en «Otra información financiera») |

### Fotos y videos

| Dato | ¿Se recopila? | ¿Se comparte? | ¿Efímero? | Obligatorio u opcional | Para qué | Nota |
| --- | --- | --- | --- | --- | --- | --- |
| Fotos | **Sí** | No | No | **Opcional** | Funcionalidad, Prevención de fraudes (verificar ingresos para el tope de cashback) | Solo la foto del **documento de ingresos** que la persona elige subir (Ajustes → Verificar ingresos, `IncomeVerificationRepository.submit` → bucket privado `income-docs`). La lee la IA si dio permiso y el equipo la revisa; se borra al aprobar o rechazar. Las fotos de facturas (selector de fotos o «Compartir → MonAvi») se leen en el teléfono solo para encontrar el QR y no se suben |
| Videos | No | — | — | — | — | — |

### Archivos y documentos

| Dato | ¿Se recopila? | ¿Se comparte? | ¿Efímero? | Obligatorio u opcional | Para qué | Nota |
| --- | --- | --- | --- | --- | --- | --- |
| Archivos y documentos | **Sí** | No | No | **Opcional** | Funcionalidad, Prevención de fraudes | El **PDF del documento de ingresos** (mismo flujo que la foto). Las facturas en PDF se leen en el teléfono (ML Kit en el dispositivo) y no se suben. El CSV que se importa se lee en el teléfono; lo que se sube son los movimientos (ya declarados) |

### Audio

| Dato | ¿Se recopila? | Nota |
| --- | --- | --- |
| Grabaciones de voz o sonido | **No** | MonAvi no recibe el audio: el reconocimiento de voz del sistema (`SpeechRecognizer`) le entrega a la app **solo el texto**. Ese texto se declara en «Otro contenido generado por el usuario». El permiso de micrófono es para que el reconocedor del sistema escuche (ver Revisar, punto 4) |
| Archivos de música, otros archivos de audio | No | — |

### Ubicación, contactos, calendario, historial web

| Dato | ¿Se recopila? |
| --- | --- |
| Ubicación aproximada | No |
| Ubicación precisa | No |
| Contactos | No |
| Eventos del calendario | No |
| Historial de navegación web | No |

### Actividad en la app

| Dato | ¿Se recopila? | ¿Se comparte? | ¿Efímero? | Obligatorio u opcional | Para qué | Nota |
| --- | --- | --- | --- | --- | --- | --- |
| Interacciones con la app | **Sí** | No | No | **Obligatorio** (pasa solo al usar la app) | Análisis, Funcionalidad (límites de uso justo de la IA, cupones por buenos hábitos, misión de bienvenida), Personalización, Publicidad o marketing (avisos propios, solo con permiso), Prevención de fraudes | fechas de registros, facturas y canjes, beneficios usados, cuántas veces usa la IA (`my_ai_quota`, `ai_record_usage`), decisiones de permisos (`user_consents`) |
| Historial de búsqueda en la app | No | — | — | — | — | — |
| Apps instaladas | **No** | — | — | — | — | La app revisa en el teléfono cuáles de las apps de bancos de su lista (`<queries>` del manifiesto) están instaladas, para mostrarlas en «Apps que MonAvi escucha». Esa lista no sale del teléfono (`BankAlertsPrefs`) |
| Otro contenido generado por el usuario | **Sí** | No | No | **Opcional** | Funcionalidad (anotar por voz, responder preguntas, soporte), Personalización | notas y descripciones de movimientos, categorías propias, el texto dictado que no entiende el lector local (`parse-voice-transaction`), las preguntas a la IA (`ask-finances`, no se guardan), sugerencias de Ajustes (`feedback_suggestions`) |
| Otras acciones | No | — | — | — | — | — |

### Información y rendimiento de la app

| Dato | ¿Se recopila? | ¿Se comparte? | ¿Efímero? | Obligatorio u opcional | Para qué | Nota |
| --- | --- | --- | --- | --- | --- | --- |
| Registros de fallas | **No** | — | — | — | — | La app **no** sube reportes propios en Android (`DiagnosticsRepository` no se usa y no hay Crashlytics ni Firebase). La página de datos de ML Kit (https://developers.google.com/ml-kit/android-data-disclosure) solo habla de códigos de error de la función, no de informes de fallos ni trazas |
| Diagnóstico | **Sí** (por ML Kit) | No | No | Obligatorio | Análisis | ML Kit (`barcode-scanning` y `text-recognition`, funciones «agrupadas») manda a Google datos del dispositivo y de la app, métricas de rendimiento como la latencia y códigos de error, «para el diagnóstico y el análisis de uso». No los pasa a terceros y van por HTTPS |
| Otros datos de rendimiento | No | — | — | — | — | — |

### Identificadores del dispositivo u otros

| Dato | ¿Se recopila? | ¿Se comparte? | ¿Efímero? | Obligatorio u opcional | Para qué | Nota |
| --- | --- | --- | --- | --- | --- | --- |
| ID del dispositivo u otros identificadores | **Sí** | No | No | **Obligatorio** (se manda solo una vez por sesión) | Prevención de fraudes, seguridad y cumplimiento (detectar muchas cuentas en el mismo teléfono para el cashback) y **Análisis** (ML Kit usa identificadores por instalación) | `DeviceIdentity.id` = `"android-" + ANDROID_ID` (o un UUID guardado si no hay), enviado con la RPC `register_device` (`AppState`). No se usa el ID de publicidad. No hay token de push en Android (no hay FCM) |

Método de creación de cuentas: **Nombre de usuario y contraseña** (correo y contraseña; en Android no hay inicio de sesión con Google ni con Apple. El código por correo sirve solo para verificar el correo y recuperar la contraseña).

Pregunta opcional «¿Ofreces una forma de pedir que se borren algunos datos sin eliminar la cuenta?»: **se deja en blanco**. Play pide una URL solo para eso y el sitio no tiene una página así. Dentro de la app se pueden borrar movimientos, cuentas, deudas y metas uno por uno. Si más adelante se agrega esa sección al sitio, se puede contestar Sí con su enlace.

## Resumen para revisar rápido (lo que queda marcado)

- Información personal: Nombre (opc.), Correo (oblig.), ID de usuario (oblig.), Teléfono (opc.), Otra información (opc.).
- Información financiera: Historial de compras (opc.), Otra información financiera (oblig.).
- Fotos (opc.). Archivos y documentos (opc.).
- Actividad en la app: Interacciones (oblig.), Otro contenido generado por el usuario (opc.).
- Información y rendimiento: Diagnóstico (oblig., por ML Kit). Registros de fallas: No.
- ID del dispositivo u otros (oblig.).
- **Nada compartido.** Todo cifrado en tránsito. Se puede pedir que se borre.

## Qué pasa con la IA, la DGI y los comercios (para responder si Google pregunta)

- **IA (Anthropic, proveedor):** solo si la persona tocó «Permitir» en «Funciones con IA»
  (`ConsentPurpose.IA`; el servidor lo vuelve a revisar en `_ai/ai.ts`). `ask-finances` y
  `generate-insights` mandan el perfil, las cuentas, los movimientos, presupuestos, pagos fijos,
  cuentas por pagar y deudas; `parse-voice-transaction` manda el texto dictado (el servidor solo lee el país y el idioma
  del perfil para entenderlo);
  `prioritize-payments`, cuentas por pagar, pagos fijos, cuentas y deudas; `read-income-document`,
  el documento de ingresos. Anthropic no lo usa para entrenar. Es un proveedor: no es «compartir».
- **DGI de Panamá:** el servidor consulta la página pública de la factura con su CUFE (el código
  del QR). No manda nombre, correo ni ningún dato de la persona. No es «compartir».
- **Tipo de cambio:** `exchange-rate` manda a un servicio público solo el monto y las dos monedas,
  sin datos de la persona.
- **Comercio aliado:** cuando la persona muestra un canje o beneficio en la caja, el comercio ve su
  nombre de pila con la inicial del apellido, los últimos 4 dígitos de su teléfono, el código y el
  beneficio. Es una acción de la persona: no es «compartir».
- **Marcas y estudios de mercado:** solo reciben totales de grupos de 5 personas o más, sin datos
  que identifiquen a nadie. No es «compartir».

---

## Revisar (la política de privacidad no coincide con la app Android)

> **Actualizado el 10 de diciembre de 2026:** la política ya tiene la sección 12 «Si usas MonAvi en Android» (puntos 1–6, 8, 11 y 12), la página de soporte ya explica cómo eliminar la cuenta (punto 9) y las funciones de IA ya no mandan el teléfono ni otros datos del perfil que no sirven para aconsejar (punto 7). Queda pendiente el punto 10.

La política que se publica en `https://monavi.maday.app/privacy` sale de
`admin/legal/privacy.html` (también `privacy.en.html`). **`docs/privacy.html` ya no es la política:
solo redirige a esa URL.** La política está escrita para iPhone y no menciona Android. Google
revisa que la política cuente lo mismo que este formulario, así que conviene actualizarla
**antes** de enviar la app a revisión.

1. **No habla de Android ni de Google Play.** Dice «iPhone», «Keychain», «MetricKit», «Apple
   procesa los pagos», «Iniciar sesión con Apple», «Apple Wallet». Falta una sección (o un párrafo
   en cada punto) para Android.
2. **Lectura de notificaciones (lo más importante).** La política solo describe la automatización
   de Atajos de iOS y dice «Correos o mensajes de texto: No… los avisos… que le pasa una
   automatización». En Android la app lee con `NotificationListenerService` el título y el texto de
   las notificaciones de las apps de bancos, pagos y billeteras de su lista. Google exige que la
   política diga qué se lee, para qué, que se procesa en el teléfono, que el texto no se guarda ni
   se sube y cómo apagarlo (lo mismo que ya dice la pantalla «Qué lee MonAvi y por qué»).
3. **ID del dispositivo.** La política dice «un identificador aleatorio… creado por la app y
   guardado en el llavero del iPhone» y DeviceCheck de Apple. En Android se manda `ANDROID_ID`
   (con el prefijo `android-`), que sobrevive a reinstalar la app y solo cambia al restablecer el
   teléfono. Hay que decirlo.
4. **Voz.** La política dice que el audio se convierte en texto «con el reconocimiento de voz de
   iOS». En Android lo hace el servicio de reconocimiento de voz del teléfono (normalmente el de
   Google), que puede procesar el audio en sus servidores según su propia política. MonAvi sigue
   sin recibir ni guardar el audio. Hay que decirlo así.
5. **Diagnóstico.** La política dice que se recopilan informes de MetricKit y que «no usamos SDK de
   analítica ni de publicidad de terceros». En Android la app no sube diagnósticos, pero usa ML Kit
   de Google, que manda a Google datos de uso y errores de la librería. Conviene nombrarlo (ver la
   fila de diagnóstico arriba).
6. **Notificaciones push.** La política dice que guarda «el identificador de notificaciones que
   entrega Apple». En Android no hay token de push (no hay FCM): solo recordatorios locales. Los
   avisos del servidor («ganaste cashback», promociones) no llegan a Android por ahora.
7. **Lo que la IA recibe del perfil.** La pantalla «Funciones con IA» de la app dice que se manda
   «tu perfil (nombre, edad, ocupación y metas)». Pero `ask-finances` y `generate-insights` mandan
   **toda** la fila de `profiles` menos `user_id`, `created_at` y `updated_at`
   (`compact([profile])`), o sea que también va el **teléfono**, el género, el estado civil, los
   dependientes, el código de invitación y la fecha de verificación del correo. O se quitan esas
   columnas en las funciones (recomendado: el teléfono no le sirve a la IA) o se corrige el texto
   de la app y de la política.
8. **Pagos.** «Los pagos los procesa Apple; nunca vemos tu tarjeta»: agregar Google Play cuando
   exista el cobro en Android. La página de soporte también explica solo cómo cancelar en iPhone.
9. **Eliminar la cuenta.** La página `https://monavi.maday.app/support` dice que para eliminar la
   cuenta hay que escribir a hola@maday.app, pero la app ya tiene Ajustes → Eliminar cuenta. Google
   pide una URL que explique los pasos y qué se borra y qué se guarda: agregar ahí «En la app:
   Ajustes → Eliminar cuenta» y lo que se conserva.
10. **Lo que se conserva al borrar.** La política dice que todo se borra de inmediato salvo lo que
    pida la ley. `delete-account` borra en cascada, pero `card_transactions.user_id` queda en
    `null` a propósito (no se borra la fila). Si esas filas pueden identificar a alguien, nombrarlo.
11. **Menores de edad.** La política habla de la «clasificación 4+ en la App Store» y deja usar la
    app a menores con permiso. En Play se recomienda público objetivo **18 años o más** (ver
    `declaraciones.md`). Ajustar el texto para Android.
12. **Widgets.** «Lo que se queda en tu iPhone» habla del widget de iOS; en Android los widgets
    guardan un resumen en el teléfono (`WidgetSnapshotStore`) y se borra al cerrar sesión. Agregar.
