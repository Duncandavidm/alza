# Novedades de la versión 1.1.7 (56)

Texto para «Novedades de esta versión» en App Store Connect. Pega cada bloque
en su idioma (Español es el principal; Inglés en la ficha en inglés).

**Español**

```
¡Gracias por usar MonAvi!

• MonAvi en inglés queda más completo: niveles, insignias, resumen, onboarding y el widget «Tu día» ahora salen en inglés.
• En inglés, eliminar tu cuenta ya acepta la palabra DELETE.
• Los montos se leen bien en inglés: «$10 of $50».
• Mejoras y correcciones.
```

**English**

```
Thanks for using MonAvi!

• MonAvi in English is more complete: levels, badges, summary, onboarding and the "Your day" widget are now in English.
• Deleting your account now accepts the word DELETE.
• Amounts read naturally: "$10 of $50".
• Improvements and fixes.
```

## Qué cambió (para ti, no para la tienda)

- Eliminar cuenta: en inglés pedía escribir DELETE pero solo aceptaba ELIMINAR. Ahora acepta las dos.
- Montos y progresos decían «de» en inglés («$10 de $50»). Ahora «of».
- El aviso «Ya te enviamos un código» se reconoce en los dos idiomas (en inglés no arrancaba la espera antes de pedir otro código).
- Traducidos al inglés: widget «Tu día» (Hoy, Mes, Te queda, mov.), nombres de nivel, «insignias», «Ganado N veces», cashback pendiente, comparaciones del resumen, leyenda «Gastos fijos / Libre», salarios del onboarding y el aviso de usar menos del 30% del cupo.
- En español la app se ve igual que en 1.1.6.

## Antes de mandar a revisión

1. Que la compilación de GitHub (Build) esté en verde.
2. Subir el build 56 desde Xcode (Product → Archive → Distribute).
3. Probar en TestFlight con el iPhone en inglés: Ajustes → Idioma → English, y revisar Nivel e insignias, Resumen y el widget «Tu día».
4. Pegar los textos de arriba y mandar a revisión (lo haces tú).
