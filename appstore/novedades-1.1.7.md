# Novedades de la versión 1.1.7 (57)

Texto para «Novedades de esta versión» en App Store Connect. Pega cada bloque
en su idioma (Español es el principal; Inglés en la ficha en inglés).

**Español**

```
¡Gracias por usar MonAvi!

• Al escanear una factura, si tienes varias cuentas te preguntamos de cuál salió el gasto. Te sugerimos la cuenta según la forma de pago de la factura.
• MonAvi en inglés queda más completo: niveles, insignias, resumen, onboarding y el widget «Tu día» ahora salen en inglés.
• En inglés, eliminar tu cuenta ya acepta la palabra DELETE.
• Los montos se leen bien en inglés: «$10 of $50».
• Mejoras y correcciones.
```

**English**

```
Thanks for using MonAvi!

• When you scan a receipt and have several accounts, we ask which one the expense came from. We suggest one based on the payment method on the receipt.
• MonAvi in English is more complete: levels, badges, summary, onboarding and the "Your day" widget are now in English.
• Deleting your account now accepts the word DELETE.
• Amounts read naturally: "$10 of $50".
• Improvements and fixes.
```

## Qué cambió (para ti, no para la tienda)

- Factura escaneada: el gasto se guardaba en la cuenta principal sin preguntar (la fila «Cuenta» estaba al final y era fácil no verla). Ahora «Cuenta» va justo debajo del monto y, con 2 o más cuentas, al tocar «Aceptar» sale «¿De qué cuenta salió?». La cuenta sugerida sale de la forma de pago de la factura (Tarjeta Crédito → tarjeta; Débito, Clave o ACH → cuenta bancaria; Efectivo → efectivo); si no se puede saber, la principal. Los préstamos ya no salen como opción.
- Eliminar cuenta: en inglés pedía escribir DELETE pero solo aceptaba ELIMINAR. Ahora acepta las dos.
- Montos y progresos decían «de» en inglés («$10 de $50»). Ahora «of».
- El aviso «Ya te enviamos un código» se reconoce en los dos idiomas (en inglés no arrancaba la espera antes de pedir otro código).
- Traducidos al inglés: widget «Tu día» (Hoy, Mes, Te queda, mov.), nombres de nivel, «insignias», «Ganado N veces», cashback pendiente, comparaciones del resumen, leyenda «Gastos fijos / Libre», salarios del onboarding y el aviso de usar menos del 30% del cupo.
- Fuera de la factura escaneada, en español la app se ve igual que en 1.1.6.

## Antes de mandar a revisión

1. Que la compilación de GitHub (Build) esté en verde.
2. Subir el build 57 desde Xcode (si ya subiste el 56, el 57 lo reemplaza; elige el 57 en la versión 1.1.7) (Product → Archive → Distribute).
3. Probar en TestFlight escaneando una factura con 2 o más cuentas: que pregunte «¿De qué cuenta salió?» y que el gasto quede en la cuenta elegida.
4. Probar en TestFlight con el iPhone en inglés: Ajustes → Idioma → English, y revisar Nivel e insignias, Resumen y el widget «Tu día».
5. Pegar los textos de arriba y mandar a revisión (lo haces tú).
