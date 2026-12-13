# Novedades de la versión 1.1.7 (59)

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
• Improvements and fixes.
```

## Qué cambió (para ti, no para la tienda)

- Factura escaneada: el gasto se guardaba en la cuenta principal sin preguntar (la fila «Cuenta» estaba al final y era fácil no verla). Ahora «Cuenta» va justo debajo del monto y, con 2 o más cuentas, al tocar «Aceptar» sale «¿De qué cuenta salió?». La cuenta sugerida sale de la forma de pago de la factura (Tarjeta Crédito → tarjeta; Débito, Clave o ACH → cuenta bancaria; Efectivo → efectivo); si no se puede saber, la principal. Los préstamos ya no salen como opción.
- Avisos de próximos pagos en Hoy («Tarjeta de crédito vence en 2 días», «Préstamo vence en 5 días»): ahora tienen X. Cerrado no vuelve a salir para ese vencimiento; el día que vence («Hoy vence…») sale una vez más por si no se ha pagado, y también se cierra. Con el vencimiento del mes siguiente vuelve a salir solo.
- Beneficios en comercios aliados: se desbloqueaban sin aviso. Ahora se activan cuando se cumplen las dos cosas: plan pagado y al menos una factura escaneada. Ese momento sale una sola vez una fiesta «¡Desbloqueaste tus beneficios!» con el botón «Ver mis beneficios» (y una notificación si pasa porque terminó la prueba gratis). Si escaneó durante la prueba, en Premios ve la tarjeta «Tus descuentos ya casi están listos» con lo que falta, y los beneficios con candado y «🔒 Pronto». El servidor ya está listo (la parte de la notificación funciona desde hoy, también con 1.1.6); la 1.1.6 sigue viendo los beneficios como antes.
- Eliminar cuenta: en inglés pedía escribir DELETE pero solo aceptaba ELIMINAR. Ahora acepta las dos.
- Montos y progresos decían «de» en inglés («$10 de $50»). Ahora «of».
- El aviso «Ya te enviamos un código» se reconoce en los dos idiomas (en inglés no arrancaba la espera antes de pedir otro código).
- Traducidos al inglés: widget «Tu día» (Hoy, Mes, Te queda, mov.), nombres de nivel, «insignias», «Ganado N veces», cashback pendiente, comparaciones del resumen, leyenda «Gastos fijos / Libre», salarios del onboarding y el aviso de usar menos del 30% del cupo.
- Fuera de la factura escaneada, los avisos con X y los beneficios, en español la app se ve igual que en 1.1.6.

## Antes de mandar a revisión

1. Que la compilación de GitHub (Build) esté en verde.
2. Subir el build 59 desde Xcode (si ya subiste el 56, 57 o 58, el 59 los reemplaza; elige el 59 en la versión 1.1.7) (Product → Archive → Distribute).
3. Probar en TestFlight escaneando una factura con 2 o más cuentas: que pregunte «¿De qué cuenta salió?» y que el gasto quede en la cuenta elegida. Cerrar con la X un aviso de próximo pago en Hoy y ver que no vuelve al abrir la app. Al abrir 1.1.7 por primera vez con el plan pagado y una factura escaneada, debe salir una vez «¡Desbloqueaste tus beneficios!» y «Ver mis beneficios» debe abrir Premios.
4. Probar en TestFlight con el iPhone en inglés: Ajustes → Idioma → English, y revisar Nivel e insignias, Resumen y el widget «Tu día».
5. Pegar los textos de arriba y mandar a revisión (lo haces tú).
