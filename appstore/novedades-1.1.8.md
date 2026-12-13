# Novedades de la versión 1.1.8 (63)

Texto para «Novedades de esta versión» en App Store Connect. Pega cada bloque
en su idioma (Español es el principal; Inglés en la ficha en inglés).

**Español**

```
¡Gracias por usar MonAvi!

• Los botones de abajo ahora tienen color.
• Los avisos de Hoy son más claros: un solo botón y todo alineado.
• Hoy abre completo de una vez.
• Mejoras y correcciones.
```

**English**

```
Thanks for using MonAvi!

• The buttons at the bottom now have color.
• Alerts in Today are clearer: one button and everything aligned.
• Today opens all at once.
• Improvements and fixes.
```

## Qué cambió (para ti, no para la tienda)

- Botones de abajo: los mismos íconos, cada uno con su color (Hoy verde,
  Resumen azul, Presupuestos naranja, Análisis morado, Ajustes gris). El
  nombre del botón tocado sale en verde.
- Hoy (la propuesta con fondo blanco que elegiste):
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
- Si no entró en la 62: Hoy ya no se arma por partes al abrir; sale el logo un momento (máximo 1.5 s) y aparece completo.
- Las demás pantallas siguen igual.

## Antes de mandar a revisión

1. Esperar a que Apple apruebe la 1.1.7 (62).
2. Que la compilación de GitHub (Build) esté en verde.
3. Subir el build 63 desde Xcode (Product → Archive → Distribute) en una versión nueva 1.1.8.
4. Probar en TestFlight: los colores de los botones de abajo, Hoy en modo claro y oscuro, con letra grande (Ajustes → Pantalla y brillo → Tamaño del texto), cerrar cada aviso con la X, «Registrar pago», «Pasarlo a otra cuenta», «Hacerlo», deslizar un movimiento para editar y eliminar.
5. Pegar los textos de arriba y mandar a revisión (lo haces tú).
