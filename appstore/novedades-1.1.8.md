# Novedades de la versión 1.1.8 (63)

Texto para «Novedades de esta versión» en App Store Connect. Pega cada bloque
en su idioma (Español es el principal; Inglés en la ficha en inglés).

**Español**

```
¡Gracias por usar MonAvi!

• Hoy tiene un diseño nuevo: más claro, más aire y lo importante primero.
• «Para hacer hoy» junta tus pagos y avisos en un solo lugar.
• Hoy abre completo de una vez.
• Mejoras y correcciones.
```

**English**

```
Thanks for using MonAvi!

• Today has a new look: clearer, more space and the important things first.
• "To do today" brings your payments and alerts together.
• Today opens all at once.
• Improvements and fixes.
```

## Qué cambió (para ti, no para la tienda)

- Pase de diseño (aprobado con el antes/después de Hoy). Medidas comunes en
  `MonAvi/Core/UI/DesignSystem.swift`:
  - Espaciado de 8 en 8: 16 dentro de cada tarjeta, 24 entre secciones, 12 entre tarjetas de una sección, márgenes de 16.
  - Un solo radio, 16 (continuo), en tarjetas y botones.
  - Cada aviso es la misma tarjeta: ícono en círculo, título grande, una línea corta, un solo botón lleno y lo secundario como texto («Aún no», «Ahora no»). La X es igual en todas (círculo de 28, arriba a la derecha).
  - Fondo gris claro y tarjetas blancas (en modo oscuro, negro y gris oscuro); el texto gris sube de tono para leerse mejor. El naranja de los avisos de pago es más oscuro para que el texto blanco del botón se lea.
  - Dos letras: SF redondeada para títulos y montos, SF normal para el resto.
- Hoy:
  - Títulos de sección: «Tus cuentas», «Tus presupuestos del mes», «Para hacer hoy» y «Tus movimientos».
  - «Para hacer hoy» junta los vencimientos de tarjetas, «¿Ya está libre tu dinero?», el dinero extra, los gastos fijos que se repiten, las cuentas por pagar y los recordatorios del día. No sale si no hay nada.
  - Los movimientos van en una tarjeta blanca, con una rayita entre uno y otro.
  - Textos más cortos: «¿Ya está libre tu dinero de Banco General?» / «Se liberaba el 2 de diciembre. Tienes $1,843.42.» / «Pasarlo a otra cuenta».
  - En «¿Ya pagaste Luz este mes?» quedan «Sí, $55», «Otro monto» y «Más» (adentro: «Aún no lo pago» y «No es un gasto fijo»).
  - Si con letra grande los botones no caben en una línea, van uno debajo del otro.
- Si no entró en la 62: Hoy ya no se arma por partes al abrir; sale el logo un momento (máximo 1.5 s) y aparece completo.
- Las demás pantallas (Resumen, Presupuestos, Análisis, Ajustes, Premios) siguen igual por ahora; van después, una por una.

## Antes de mandar a revisión

1. Esperar a que Apple apruebe la 1.1.7 (62).
2. Que la compilación de GitHub (Build) esté en verde.
3. Subir el build 63 desde Xcode (Product → Archive → Distribute) en una versión nueva 1.1.8.
4. Probar en TestFlight: Hoy en modo claro y oscuro, con letra grande (Ajustes → Pantalla y brillo → Tamaño del texto), cerrar cada aviso con la X, «Registrar pago», «Pasarlo a otra cuenta», «Hacerlo», deslizar un movimiento para editar y eliminar.
5. Pegar los textos de arriba y mandar a revisión (lo haces tú).
