# Ficha de Google Play (MonAvi 1.0.0, `app.monavi`)

Dónde: Play Console → MonAvi → **Crecimiento → Presencia en la tienda → Fichas de la tienda**.
El idioma principal es **Español (Latinoamérica) – es-419**. Después: **Administrar traducciones →
Agregar idiomas → Inglés (Estados Unidos) – en-US** y pega los textos en inglés.

Copia el contenido de cada bloque tal cual. El conteo de caracteres de cada texto lo sacó
`python3 android/play/contar.py` (cuenta letras, espacios y saltos de línea, como Play Console).
Si cambias un texto, vuelve a correrlo.

Reglas que se siguieron: sin nombres de empresas ni de personas, sin rankings ni «la mejor app»,
sin promesas de montos, «dinero» (no «plata»), sin el número de WhatsApp.

---

## Español (Latinoamérica, es-419)

### Nombre de la app (máx. 30)

```
MonAvi: Presupuesto y Cashback
```

Conteo: 30 de 30.

Otra opción, si prefieres dejar margen:

```
MonAvi: Presupuesto y Ahorro
```

Conteo: 28 de 30.

### Descripción breve (máx. 80)

```
Anota tus gastos con tu voz, haz tu presupuesto, sal de deudas y gana cashback.
```

Conteo: 79 de 80.

### Descripción completa (máx. 4000)

> **Antes de pegar:** el bloque «MONAVI PRO» del final va **solo cuando la suscripción ya se pueda
> comprar desde Google Play** (hoy la app Android no tiene Google Play Billing; ver README, paso 0).
> Hay dos versiones: con y sin ese bloque.

**Versión A: sin el bloque de suscripción** (mientras no haya cobro en Android)

```
MonAvi te ayuda a saber a dónde se va tu dinero, hacer un presupuesto según tus ingresos, salir de deudas y ahorrar. Y cuando compras, puedes ganar cashback con tus facturas electrónicas.

ANOTA EN SEGUNDOS
• Di «gasté 12 en almuerzo» y queda anotado con el monto, la categoría y la cuenta. También puedes escribirlo.
• Hoy te muestra tu día: lo que entró, lo que salió y cuánto te queda en cada cuenta.
• Movimientos del banco (opcional): cuando llega el aviso de tu banco, de tu app de pagos o de la billetera de tu teléfono, MonAvi encuentra el monto y el comercio en tu teléfono y te pregunta si quieres registrarlo. Nada se guarda sin que lo confirmes.
• No necesitas conectar tu banco ni dar tus claves.

UN PRESUPUESTO A TU MEDIDA
• MonAvi te propone cuánto destinar a cada categoría según lo que ganas, y tú lo ajustas.
• Presupuestos semanales o mensuales por categoría, con alertas antes de que se te acabe el dinero.
• Cuentas por pagar y pagos fijos con recordatorios, para que nada te tome por sorpresa.

SAL DE DEUDAS
• Anota cada deuda con su saldo, su interés y su pago mínimo.
• Elige el método bola de nieve (de la más pequeña a la más grande) o avalancha (primero la de mayor interés) y mira tu fecha de libertad: el día en que terminas de pagar.
• Tarjetas de crédito con su fecha de corte y su fecha de pago.
• Cuando cobras, MonAvi te sugiere qué pagar primero y por qué.

AHORRA Y AVANZA
• Págate primero: separa tu ahorro apenas cobras y mira crecer tu fondo de emergencia.
• Metas de ahorro con tu progreso a la vista.
• Tu salud financiera cada semana, con el siguiente paso a dar.
• Niveles y retos que premian la constancia.

CONSEJOS, NO SOLO GRÁFICAS
• Pregunta con tus palabras: «¿Cuánto gasté en comida este mes?» y recibe la respuesta con tus números.
• Análisis de tus gastos con inteligencia artificial, solo si das tu permiso.
• El Método MonAvi: un plan paso a paso para ordenar tu dinero.

CASHBACK Y DESCUENTOS
• Escanea el código QR de tus facturas electrónicas de Panamá y gana cashback cuando la factura se verifica.
• Canjea tu cashback y desbloquea descuentos en comercios aliados.
• Cupones por tus buenos hábitos con el dinero.

HECHA PARA TI
• En español o en inglés, con dólares o pesos colombianos.
• Widgets en tu pantalla de inicio y atajos para anotar más rápido.
• Bloqueo con tu huella, tu rostro o el PIN del teléfono.
• Exporta tus movimientos a CSV.

TUS DATOS PROTEGIDOS
• Conexión cifrada y acceso solo a tu propia información.
• Tú decides si usar las funciones con inteligencia artificial, y puedes cambiarlo cuando quieras.
• Puedes eliminar tu cuenta y tus datos desde la app.

MonAvi es una herramienta para organizar tu dinero: no es un banco, no presta dinero y no hace pagos ni transferencias por ti.

MonAvi no está afiliada a la Dirección General de Ingresos (DGI) de Panamá ni a ninguna entidad de gobierno. Para verificar tus facturas, consulta la información pública de facturas electrónicas de la DGI: https://dgi-fep.mef.gob.pa

Términos de uso: https://monavi.maday.app/terms
Política de privacidad: https://monavi.maday.app/privacy
```

Conteo: 3107 de 4000.

**Versión B: con el bloque de suscripción** (cuando Google Play Billing esté listo). Es la
versión A con este bloque insertado justo antes de «Términos de uso:». No lleva precios ni
duración de la prueba a propósito: los pone Google Play junto al botón de compra y el código no
los fija (los de `StubBillingGateway` son de prueba). Si la oferta final tiene prueba gratis,
puedes agregar «Empieza con una prueba gratis.» al inicio del bloque.

```
MONAVI PRO
MonAvi Pro es una suscripción mensual o anual que se renueva automáticamente. El cobro lo hace Google Play a tu cuenta de Google. Puedes cancelarla cuando quieras en Google Play > Pagos y suscripciones. El cashback, los descuentos y los canjes se activan cuando tu suscripción está activa y ya terminó la prueba gratis, si tuviste una.
```

Conteo del bloque: 346. Versión A + bloque + su línea en blanco: 3455 de 4000.

---

## English (United States, en-US)

### App name (máx. 30)

```
MonAvi: Budget & Cashback
```

Conteo: 25 de 30 (el mismo nombre de la App Store en inglés).

### Short description (máx. 80)

```
Log expenses by voice, build a budget, get out of debt and earn cashback.
```

Conteo: 73 de 80.

### Full description (máx. 4000)

**Version A: without the subscription block**

```
MonAvi helps you see where your money goes, build a budget based on your income, get out of debt and save. And when you shop, you can earn cashback with your electronic receipts.

LOG IN SECONDS
• Say "12 dollars on lunch" and it's logged with the amount, category and account. You can also type it.
• Today shows your day: what came in, what went out and what's left in each account.
• Bank transactions (optional): when a notification arrives from your bank, your payment app or your phone's wallet, MonAvi finds the amount and the merchant on your phone and asks if you want to log it. Nothing is saved unless you confirm.
• No need to connect your bank or share your passwords.

A BUDGET THAT FITS YOU
• MonAvi suggests how much to set aside for each category based on what you earn, and you adjust it.
• Weekly or monthly budgets by category, with alerts before you run out of money.
• Bills and recurring payments with reminders, so nothing catches you off guard.

GET OUT OF DEBT
• Add each debt with its balance, interest rate and minimum payment.
• Choose the snowball method (smallest to largest) or the avalanche method (highest interest first) and see your debt-free date: the day you finish paying.
• Credit cards with their statement and payment dates.
• When you get paid, MonAvi suggests what to pay first and why.

SAVE AND MOVE FORWARD
• Pay yourself first: set your savings aside as soon as you get paid and watch your emergency fund grow.
• Savings goals with your progress in sight.
• Your financial health every week, with the next step to take.
• Levels and challenges that reward consistency.

ADVICE, NOT JUST CHARTS
• Ask in your own words: "How much did I spend on food this month?" and get the answer with your numbers.
• AI analysis of your spending, only if you give permission.
• The MonAvi Method: a step-by-step plan to get your money in order.

CASHBACK AND DISCOUNTS
• Scan the QR code on your electronic receipts from Panama and earn cashback once the receipt is verified.
• Redeem your cashback and unlock discounts at partner stores.
• Coupons for your good money habits.

MADE FOR YOU
• Spanish or English, with US dollars or Colombian pesos.
• Home screen widgets and shortcuts to log faster.
• Lock the app with your fingerprint, your face or your phone's PIN.
• Export your transactions to CSV.

YOUR DATA, PROTECTED
• Encrypted connection and access only to your own information.
• You decide whether to use the AI features, and you can change it anytime.
• You can delete your account and your data from the app.

MonAvi is a tool to organize your money: it is not a bank, it does not lend money and it does not make payments or transfers for you.

MonAvi is not affiliated with Panama's Dirección General de Ingresos (DGI) or with any government entity. To verify your receipts, it checks the DGI's public electronic invoice information: https://dgi-fep.mef.gob.pa

Terms of Use: https://monavi.maday.app/en/terms
Privacy Policy: https://monavi.maday.app/en/privacy
```

Conteo: 3010 de 4000.

**Version B: with the subscription block** (insert right before "Terms of Use:")

```
MONAVI PRO
MonAvi Pro is an auto-renewing monthly or yearly subscription. Payment is charged to your Google account through Google Play. You can cancel anytime in Google Play > Payments & subscriptions. Cashback, discounts and redemptions unlock once your subscription is active and your free trial, if you had one, has ended.
```

Conteo del bloque: 326. Version A + bloque + su línea en blanco: 3338 de 4000.

---

## Categoría y etiquetas

Dónde: **Presencia en la tienda → Configuración de la tienda** (Store settings).

- Tipo de app: **App** (no juego).
- Categoría: **Finanzas** (Finance).
- Etiquetas (hasta 5, se eligen de la lista que da Play Console; elige las que más se parezcan):
  1. Presupuesto / Budgeting
  2. Control de gastos / Expense tracker
  3. Finanzas personales / Personal finance
  4. Ahorro / Savings
  5. Administración del dinero / Money management

  Si la lista no trae alguna, cámbiala por «Gestión de deudas» o «Recompensas / cashback» si aparecen.
  No elijas etiquetas de banca, préstamos, pagos, inversión ni criptomonedas.

## Datos de contacto (Store settings → Detalles de contacto)

| Campo | Valor |
| --- | --- |
| Correo electrónico (obligatorio) | `hola@maday.app` (es `Config.SUPPORT_EMAIL`) |
| Sitio web | `https://monavi.maday.app` |
| Teléfono | Déjalo vacío |

## Política de privacidad (App content → Política de privacidad)

```
https://monavi.maday.app/privacy
```

Play Console guarda una sola URL para todos los idiomas. Antes de enviar a revisión, la política
tiene que hablar de Android (ver «Revisar» en `seguridad-datos.md`).

## Recursos gráficos (no son texto, pero Play los pide para publicar)

- Ícono 512 × 512 PNG (32 bits, con transparencia).
- Gráfico de funciones (feature graphic) 1024 × 500 JPG o PNG, sin transparencia.
- Mínimo 2 capturas de teléfono (recomendado 4 a 8), en vertical, de 1080 × 1920 o más. Hay
  capturas de diseño en `android/screenshots-*`, pero conviene sacarlas de un teléfono real con
  datos de ejemplo (sin datos reales de nadie).
- En ninguna imagen va el logo de LG, nombres de empresas, de bancos ni de personas, ni el número
  de WhatsApp. Ninguna imagen dice «la mejor», «#1» ni muestra precios.

Textos sugeridos para las capturas (iguales a los de la App Store):

| # | Pantalla | Español | English |
|---|----------|---------|---------|
| 1 | Hoy con el día lleno | Sabe a dónde va tu dinero | Know where your money goes |
| 2 | Anotar por voz (escuchando) | Dilo y MonAvi lo anota | Just say it. MonAvi logs it. |
| 3 | Deudas con la fecha de libertad | Mira el día en que sales de deudas | See your debt-free date |
| 4 | Presupuestos con la alerta | Presupuestos que te avisan a tiempo | Budgets that warn you in time |
| 5 | Factura escaneada con cashback | Escanea tu factura y gana cashback | Scan your receipt, earn cashback |
| 6 | Pregúntale a MonAvi | Pregunta por tu dinero | Ask about your money, get advice |
