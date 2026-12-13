# Novedades de la versión 1.1.7 (60)

Texto para «Novedades de esta versión» en App Store Connect. Pega cada bloque
en su idioma (Español es el principal; Inglés en la ficha en inglés).

**Español**

```
¡Gracias por usar MonAvi!

• Al escanear una factura, si tienes varias cuentas te preguntamos de cuál salió el gasto. Te sugerimos la cuenta según la forma de pago de la factura.
• Los avisos de próximos pagos de tarjetas y préstamos en Hoy ya se pueden cerrar con la X.
• Cuando desbloqueas los descuentos en comercios aliados te avisamos y lo celebramos. Si escaneaste tu factura durante la prueba gratis, ves en Premios que ya casi están listos.
• MonAvi en inglés queda más completo: niveles, insignias, resumen, onboarding y el widget «Tu día» ahora salen en inglés.
• En inglés, eliminar tu cuenta ya acepta la palabra DELETE.
• Los montos se leen bien en inglés: «$10 of $50».
• Si entras con Apple ocultando tu correo y ya tenías cuenta, te ayudamos a llegar a ella con un código y quedan unidas.
• Mejoras y correcciones.
```

**English**

```
Thanks for using MonAvi!

• When you scan a receipt and have several accounts, we ask which one the expense came from. We suggest one based on the payment method on the receipt.
• Upcoming card and loan payment alerts in Today can now be closed with the X.
• When you unlock discounts at partner stores, we let you know and celebrate it. If you scanned your receipt during the free trial, Rewards shows they're almost ready.
• MonAvi in English is more complete: levels, badges, summary, onboarding and the "Your day" widget are now in English.
• Deleting your account now accepts the word DELETE.
• Amounts read naturally: "$10 of $50".
• If you sign in with Apple hiding your email and already had an account, we help you reach it with a code and link them.
• Improvements and fixes.
```

## Qué cambió (para ti, no para la tienda)

- Factura escaneada: el gasto se guardaba en la cuenta principal sin preguntar (la fila «Cuenta» estaba al final y era fácil no verla). Ahora «Cuenta» va justo debajo del monto y, con 2 o más cuentas, al tocar «Aceptar» sale «¿De qué cuenta salió?». La cuenta sugerida sale de la forma de pago de la factura (Tarjeta Crédito → tarjeta; Débito, Clave o ACH → cuenta bancaria; Efectivo → efectivo); si no se puede saber, la principal. Los préstamos ya no salen como opción.
- Avisos de próximos pagos en Hoy («Tarjeta de crédito vence en 2 días», «Préstamo vence en 5 días»): ahora tienen X. Cerrado no vuelve a salir para ese vencimiento; el día que vence («Hoy vence…») sale una vez más por si no se ha pagado, y también se cierra. Con el vencimiento del mes siguiente vuelve a salir solo.
- Beneficios en comercios aliados: se desbloqueaban sin aviso. Ahora se activan cuando se cumplen las dos cosas: plan pagado y al menos una factura escaneada. Ese momento sale una sola vez una fiesta «¡Desbloqueaste tus beneficios!» con el botón «Ver mis beneficios» (y una notificación si pasa porque terminó la prueba gratis). Si escaneó durante la prueba, en Premios ve la tarjeta «Tus descuentos ya casi están listos» con lo que falta, y los beneficios con candado y «🔒 Pronto». El servidor ya está listo (la parte de la notificación funciona desde hoy, también con 1.1.6); la 1.1.6 sigue viendo los beneficios como antes.
- «Ocultar mi correo» de Apple: quien ya tenía cuenta con su correo y entraba con Apple ocultándolo quedaba en una cuenta nueva vacía. Ahora, si la app ve el correo oculto en una cuenta recién creada, pregunta «¿Ya tenías cuenta en MonAvi?». Escribe su correo, le llega un código de 6 dígitos, entra a su cuenta de siempre y el inicio con Apple queda unido a ella (la cuenta vacía se borra). Si no hay cuenta con ese correo, se le dice; con «Soy nuevo, empezar» sigue como cualquier usuario. Quien ya usaba MonAvi con Apple no ve nada: Apple siempre manda el mismo usuario y vuelve solo a su cuenta. El servidor ya está listo (0118).
- Eliminar cuenta: en inglés pedía escribir DELETE pero solo aceptaba ELIMINAR. Ahora acepta las dos.
- Montos y progresos decían «de» en inglés («$10 de $50»). Ahora «of».
- El aviso «Ya te enviamos un código» se reconoce en los dos idiomas (en inglés no arrancaba la espera antes de pedir otro código).
- Traducidos al inglés: widget «Tu día» (Hoy, Mes, Te queda, mov.), nombres de nivel, «insignias», «Ganado N veces», cashback pendiente, comparaciones del resumen, leyenda «Gastos fijos / Libre», salarios del onboarding y el aviso de usar menos del 30% del cupo.
- Fuera de la factura escaneada, los avisos con X, los beneficios y la pregunta del correo oculto, en español la app se ve igual que en 1.1.6.

## Antes de mandar a revisión

1. Que la compilación de GitHub (Build) esté en verde.
2. Subir el build 60 desde Xcode (si ya subiste el 56 al 59, el 60 los reemplaza; elige el 60 en la versión 1.1.7) (Product → Archive → Distribute).
3. Probar en TestFlight escaneando una factura con 2 o más cuentas: que pregunte «¿De qué cuenta salió?» y que el gasto quede en la cuenta elegida. Cerrar con la X un aviso de próximo pago en Hoy y ver que no vuelve al abrir la app. Al abrir 1.1.7 por primera vez con el plan pagado y una factura escaneada, debe salir una vez «¡Desbloqueaste tus beneficios!» y «Ver mis beneficios» debe abrir Premios. Para probar el correo oculto: con una cuenta de correo y contraseña ya creada, entra con un Apple ID que nunca haya usado MonAvi, elige «Ocultar mi correo», escribe el correo de esa cuenta y el código: debes quedar en esa cuenta, y al cerrar sesión y volver a entrar con Apple también.
4. Probar en TestFlight con el iPhone en inglés: Ajustes → Idioma → English, y revisar Nivel e insignias, Resumen y el widget «Tu día».
5. Pegar los textos de arriba y mandar a revisión (lo haces tú).
