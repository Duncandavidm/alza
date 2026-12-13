# Novedades de la versión 1.1.7 (63)

Texto para «Novedades de esta versión» en App Store Connect. Pega cada bloque
en su idioma (Español es el principal; Inglés en la ficha en inglés).

**Español**

```
¡Gracias por usar MonAvi!

• Nuevo «Tu plan en 4 pasos»: arma tu plan para salir de deudas y ahorra en automático.
• ¿Pagaste con Apple Pay y te dieron factura? Escanéala y se une a ese gasto.
• Te decimos qué hacer con el dinero extra que te entra.
• Ahora puedes cerrar una cuenta sin perder su historial.
• Hoy más limpio: avisos cortos que se cierran con la X, y abre completo de una vez.
• Cada sección del menú de abajo tiene su propio color, para encontrarla de un vistazo.
• Mejoras y correcciones.
```

**English**

```
Thanks for using MonAvi!

• New "Your 4-step plan": build your plan to get out of debt and save automatically.
• Paid with Apple Pay and got a receipt? Scan it and it's linked to that expense.
• We tell you what to do with extra money you receive.
• You can now close an account without losing its history.
• A cleaner Today: short alerts you can close with the X, and it opens all at once.
• Each section in the bottom menu has its own color, so you can find it at a glance.
• Improvements and fixes.
```

## Qué cambió (para ti, no para la tienda)

- Factura escaneada: el gasto se guardaba en la cuenta principal sin preguntar (la fila «Cuenta» estaba al final y era fácil no verla). Ahora «Cuenta» va justo debajo del monto y, con 2 o más cuentas, al tocar «Aceptar» sale «¿De qué cuenta salió?». La cuenta sugerida sale de la forma de pago de la factura (Tarjeta Crédito → tarjeta; Débito, Clave o ACH → cuenta bancaria; Efectivo → efectivo); si no se puede saber, la principal. Los préstamos ya no salen como opción.
- Avisos de próximos pagos en Hoy («Tarjeta de crédito vence en 2 días», «Préstamo vence en 5 días»): ahora tienen X. Cerrado no vuelve a salir para ese vencimiento; el día que vence («Hoy vence…») sale una vez más por si no se ha pagado, y también se cierra. Con el vencimiento del mes siguiente vuelve a salir solo. «¿Ya está disponible tu dinero?» también tiene X: vuelve a la semana si no se hizo nada (o antes, si cambias la fecha). «Este mes te entraron… extra» también: la X es igual que «Ahora no».
- Beneficios en comercios aliados: se desbloqueaban sin aviso. Ahora se activan cuando se cumplen las dos cosas: plan pagado y al menos una factura escaneada. Ese momento sale una sola vez una fiesta «¡Desbloqueaste tus beneficios!» con el botón «Ver mis beneficios» (y una notificación si pasa porque terminó la prueba gratis). Si escaneó durante la prueba, en Premios ve la tarjeta «Tus descuentos ya casi están listos» con lo que falta, y los beneficios con candado y «🔒 Pronto». El servidor ya está listo (la parte de la notificación funciona desde hoy, también con 1.1.6); la 1.1.6 sigue viendo los beneficios como antes.
- «Ocultar mi correo» de Apple: quien ya tenía cuenta con su correo y entraba con Apple ocultándolo quedaba en una cuenta nueva vacía. Ahora, si la app ve el correo oculto en una cuenta recién creada, pregunta «¿Ya tenías cuenta en MonAvi?». Escribe su correo, le llega un código de 6 dígitos, entra a su cuenta de siempre y el inicio con Apple queda unido a ella (la cuenta vacía se borra). Si no hay cuenta con ese correo, se le dice; con «Soy nuevo, empezar» sigue como cualquier usuario. Quien ya usaba MonAvi con Apple no ve nada: Apple siempre manda el mismo usuario y vuelve solo a su cuenta. El servidor ya está listo (0118).
- Ingresos extra: «Págate primero» parte de los ingresos fijos; si los pagos fijos y las deudas se los llevan, calculaba 0 y no decía nada aunque entrara dinero extra. Ahora un ingreso que no se parece (±10 %) a los ingresos fijos guardados es extra: al anotarlo (voz o a mano) sale «Te entraron $375 extra» con qué hacer, según sus datos: con deuda, 80 % a la deuda que más cobra (si cobran igual, la más chica) y el resto a su meta o como colchón; sin deuda, 70 % a la meta y el resto libre. «Hacerlo» registra el abono y el aporte. En Hoy queda la tarjeta «Este mes te entraron $X extra» con lo que todavía no tiene plan. Sin ingresos fijos guardados no sale (no se puede saber qué es extra).
- Cerrar cuenta (reemplaza «Eliminar esta cuenta»): pregunta a dónde pasa el dinero (transferencia, o «Ya no tengo ese dinero» que la deja en $0 sin anotarlo como gasto) y la razón (Ya no la uso, Cumplió su propósito, No era necesaria, Otra razón). Sus pagos fijos, metas, tarjetas de Wallet y la cuenta principal pasan a la elegida. Tarjetas y préstamos solo se cierran sin deuda. La cuenta deja de verse en todos lados (también en 1.1.6 y Android, lo hace el servidor, 0119) pero sus movimientos se quedan. Al pasar todo un ahorro a otra cuenta, pregunta «¿Cierras esta cuenta?». Con «Cumplió su propósito» hay una pequeña fiesta.
- Ahorro bloqueado: al elegir la fecha, debajo sale «Se libera el 2 de diciembre de 2027 (en 12 meses)». Tu ahorro estaba guardado con 2027 sin querer; ya se corrigió a 2026 y Hoy pregunta si ya está disponible.
- «Tu plan en 4 pasos» (en Análisis → Tu plan, encima de «Los 7 pasos»): 1 Diagnóstico, 2 Salir de deudas, 3 Más ingresos, 4 Ahorro automático. Los pasos 1 y 3 (con IA: ingresos y fugas de dinero, idea extra y aumento de sueldo) salen con «Pronto»; son la fase 2.
  - Salir de deudas: tu fecha de libertad, «Extra al mes» con − / + (y una sugerencia según lo que te queda libre), la tabla de las 3 formas (interés, cuándo terminas la primera y cuándo quedas libre, más «Solo mínimos») y la recomendada con su porqué. Con tus deudas (las dos al 2 % al mes) las tres cuestan igual y recomienda empezar por la de $1,801. Sin pago mínimo anotado usa el 3 % del saldo y lo dice. «Seguir este plan» lo guarda (servidor listo, 0120).
  - Tu plan de pagos: cuánto te falta pagar este mes (con «Registrar un pago»), qué pagar cada mes hasta quedar libre, y el seguimiento (Plan, Pagaste, Te queda), que se llena solo con los pagos de deuda que registras (botón, voz o consejo de ingreso extra). Arriba dice si vas adelantado, atrasado o al día.
  - Ahorro automático: en qué orden ahorrar (colchón inicial, deudas, fondo de 3 a 6 meses, metas), los niveles Pequeño 5 %, Medio 10 % y Agresivo 20 % con lo que apartas al mes, lo que juntas en 6 meses y en un año y cuándo llegas a tu colchón; «Te cabe hoy» marca el que aguanta tu bolsillo. Al elegir uno, «Págate primero» propone ese porcentaje de cada ingreso. También están los interruptores de «Págate primero» y «Redondeo» y dónde conviene guardar el fondo.
  - En Deudas hay un acceso nuevo: «Compara 3 formas y arma tu plan de pagos».
- Factura de un pago con Wallet: el gasto se anotaba solo y la factura solo se podía unir con el aviso de una hora después; si la tenías en la mano, había que borrar el gasto y escanearla de nuevo. Ahora:
  - Al tocar «Gasto anotado ✓» se abre Hoy con «¿Te dieron factura?» (Escanear factura / Ahora no). Escaneada, queda unida a ese gasto y ya no llega el aviso de la hora. Solo Panamá; si ese gasto ya tiene factura, no pregunta.
  - Al tocar un gasto sin factura en Hoy, «Editar movimiento» tiene el botón «Escanear la factura de este gasto».
  - Si escaneas desde el botón de la cámara y ese día hay un gasto del mismo monto sin factura, pregunta «¿Es la factura de este gasto?» (Unir a ese gasto / Es otro gasto). Si la lees con el monto, pregunta enseguida; si escribes el monto a mano, pregunta al tocar «Aceptar».
- Botones de abajo: los mismos íconos, cada uno con su color (Hoy verde,
  Resumen azul, Presupuestos naranja, Análisis morado, Ajustes gris). El
  nombre del botón tocado sale en verde.
- Hoy (build 63, la propuesta con fondo blanco que elegiste):
  - Fondo blanco y avisos con su color de siempre (naranja, verde).
  - Cada aviso: un solo botón lleno y lo secundario como texto («Aún no», «Ahora no»). El texto y el botón empiezan en la misma línea.
  - Los avisos con botones muestran solo el título y los botones, sin el texto de explicación (VoiceOver sí lo lee).
  - La X es igual en todas las tarjetas (un circulito arriba a la derecha).
  - El mismo radio en tarjetas y botones, y un poco más de aire entre secciones.
  - Textos más cortos: «¿Ya está libre tu dinero de Banco General?» / «Se liberaba el 2 de diciembre. Tienes $1,843.42.» / «Pasarlo a otra cuenta».
  - En «¿Ya pagaste Luz este mes?» quedan «Sí, $55», «Otro monto» y «Más» (adentro: «Aún no lo pago» y «No es un gasto fijo»).
  - El naranja de «Registrar pago» es más oscuro para que se lea mejor.
  - Si con letra grande los botones no caben en una línea, van uno debajo del otro.
  - Las barras de presupuesto y la lista de movimientos siguen igual.
- Hoy ya no se arma por partes al abrir; sale el logo un momento (máximo 1.5 s) y aparece completo.
- Fuera de Hoy, las demás pantallas siguen igual de diseño.
- Eliminar cuenta: en inglés pedía escribir DELETE pero solo aceptaba ELIMINAR. Ahora acepta las dos.
- Montos y progresos decían «de» en inglés («$10 de $50»). Ahora «of».
- El aviso «Ya te enviamos un código» se reconoce en los dos idiomas (en inglés no arrancaba la espera antes de pedir otro código).
- Traducidos al inglés: widget «Tu día» (Hoy, Mes, Te queda, mov.), nombres de nivel, «insignias», «Ganado N veces», cashback pendiente, comparaciones del resumen, leyenda «Gastos fijos / Libre», salarios del onboarding y el aviso de usar menos del 30% del cupo.
- Fuera de la factura escaneada, los avisos con X, los beneficios, la pregunta del correo oculto, el consejo de ingresos extra, cerrar cuenta, «Tu plan en 4 pasos» y la factura de los pagos con Wallet, en español la app se ve igual que en 1.1.6.

## Antes de mandar a revisión

1. Que la compilación de GitHub (Build) esté en verde.
2. Quitar de revisión la 1.1.7 con el build 62 y subir el build 63 desde Xcode (Product → Archive → Distribute). En la versión 1.1.7 elige el build 63.
3. Probar en TestFlight los colores de los botones de abajo y Hoy (modo claro y oscuro, letra grande, cerrar cada aviso con la X). Escanear una factura con 2 o más cuentas: que pregunte «¿De qué cuenta salió?» y que el gasto quede en la cuenta elegida. Cerrar con la X un aviso de próximo pago en Hoy y ver que no vuelve al abrir la app. Al abrir 1.1.7 por primera vez con el plan pagado y una factura escaneada, debe salir una vez «¡Desbloqueaste tus beneficios!» y «Ver mis beneficios» debe abrir Premios. Para probar el correo oculto: con una cuenta de correo y contraseña ya creada, entra con un Apple ID que nunca haya usado MonAvi, elige «Ocultar mi correo», escribe el correo de esa cuenta y el código: debes quedar en esa cuenta, y al cerrar sesión y volver a entrar con Apple también. Anotar un ingreso que no sea de los fijos y ver el consejo; revisar la tarjeta «Este mes te entraron…» en Hoy. En Hoy, «Sí, pasarlo a otra cuenta» en el ahorro del 2 de diciembre: al pasar todo debe preguntar «¿Cierras esta cuenta?». Cerrar una cuenta de prueba y ver que sus movimientos siguen en el historial. En Análisis → Tu plan → «Salir de deudas»: mover el extra, tocar otra forma, «Seguir este plan», registrar un pago de deuda y ver que aparece en «Pagaste». En «Ahorro automático», elegir un nivel y anotar un ingreso fijo: debe proponer ese porcentaje. Pagar con Apple Pay, tocar «Gasto anotado ✓» y escanear la factura: debe quedar un solo gasto, con la factura. Tocar un gasto sin factura en Hoy y ver «Escanear la factura de este gasto». Escanear desde el botón de la cámara la factura de un gasto ya anotado: debe preguntar «¿Es la factura de este gasto?».
4. Probar en TestFlight con el iPhone en inglés: Ajustes → Idioma → English, y revisar Nivel e insignias, Resumen y el widget «Tu día».
5. Pegar los textos de arriba y mandar a revisión (lo haces tú).
