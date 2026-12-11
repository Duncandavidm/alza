# Prompt para Claude en Chrome: preparar MonAvi en Play Console

Copia todo lo que está entre las líneas y pégalo en Claude en Chrome, con la sesión de Play Console y de GitHub ya abierta.

---

Vas a preparar la app **MonAvi** en Google Play Console. Ya tengo sesión iniciada en Play Console y en GitHub. Trabaja en español y avísame en cada paso qué hiciste.

## Reglas (obligatorias)

1. **Nunca escribas contraseñas, códigos de verificación, datos de tarjeta, claves JSON ni llaves.** Si un campo pide algo así, para y pídeme que lo escriba yo.
2. **No publiques ni envíes nada a revisión.** No toques «Enviar a revisión», «Publicar», «Lanzar en producción» ni «Enviar cambios para revisión». Guardar borradores sí puedes.
3. **No crees precios ni suscripciones** y no aceptes contratos ni pagos sin preguntarme.
4. Si una pantalla no coincide con estas instrucciones, o una respuesta no está en los archivos, **para y pregúntame**. No inventes respuestas.
5. Si Play pide subir un archivo (ícono, gráficos, capturas o el .aab), dime exactamente qué archivo es y espera a que lo suba yo.

## De dónde salen los textos

Todos los textos y respuestas ya están escritos. Ábrelos en GitHub y cópialos tal cual, sin la parte de notas ni comentarios:

- Ficha de la tienda: https://github.com/Duncandavidm/alza/blob/claude/intelligent-archimedes-tundce/android/play/ficha.md
- Contenido de la app (declaraciones): https://github.com/Duncandavidm/alza/blob/claude/intelligent-archimedes-tundce/android/play/declaraciones.md
- Seguridad de los datos: https://github.com/Duncandavidm/alza/blob/claude/intelligent-archimedes-tundce/android/play/seguridad-datos.md

## Paso 1. Crear la app (si todavía no existe)

Play Console → **Crear app**:
- Nombre: `MonAvi`
- Idioma predeterminado: **Español (Latinoamérica) – es-419**
- Tipo: **App**
- Gratis o de pago: **Gratis**
- Las casillas de declaraciones: muéstrame el texto y espera a que te diga que las acepte.

Si la app MonAvi ya existe, ábrela y sigue con el paso 2.

## Paso 2. Ficha principal de la tienda

**Hacer crecer usuarios → Presencia en la tienda → Ficha principal de la tienda** (puede llamarse «Ficha de Play Store»):
- Nombre, descripción breve y descripción completa: copia la sección «Español (Latinoamérica, es-419)» de `ficha.md`.
- Ícono, gráfico de funciones y capturas: **no los subas tú.** Pídemelos. Están en la carpeta `android/play/graficos/` del repositorio:
  - `icono-512.png` como ícono;
  - `grafico-funciones-es.png` como gráfico de funciones;
  - las 8 imágenes de `capturas-es/` como capturas de teléfono, en orden del 01 al 08.
- Guarda.

Después, **Administrar traducciones → Agregar → Inglés (Estados Unidos) – en-US**: copia la sección «English (United States, en-US)» de `ficha.md`. Las imágenes en inglés son `grafico-funciones-en.png` y las de `capturas-en/`; pídemelas igual. Guarda.

## Paso 3. Configuración de la tienda

**Presencia en la tienda → Configuración de la tienda**:
- Categoría y etiquetas: lo que dice la sección «Categoría y etiquetas» de `ficha.md` (categoría Finanzas).
- Detalles de contacto: lo que dice la sección «Datos de contacto» de `ficha.md`.
- Guarda.

## Paso 4. Contenido de la app

**Política y programas → Contenido de la app**. Completa cada tarjeta con `declaraciones.md` y `seguridad-datos.md`, en este orden:

1. **Política de privacidad:** `https://monavi.maday.app/privacy`
2. **Acceso a la app:** elige que parte de la funcionalidad está restringida. Crea las instrucciones «Cuenta de revisión» y pega el texto en inglés de la sección 1 de `declaraciones.md`. **El usuario y la contraseña los escribo yo:** cuando llegues a esos campos, para y avísame.
3. **Anuncios:** **antes de responder, pregúntame** (la sección 2 de `declaraciones.md` explica la duda).
4. **Clasificación del contenido:** cuestionario con las respuestas de la sección 4. Correo: `hola@maday.app`.
5. **Público objetivo:** sección 5.
6. **Seguridad de los datos:** todo `seguridad-datos.md`, tipo por tipo. Si el archivo marca algo como «Revisar» o «Decide tú», pregúntame.
7. **App de gobierno**, **Funciones financieras**, **Apps de salud** y las demás tarjetas: secciones 6 y 7.
8. **ID de publicidad:** sección 3 (respuesta: No).
9. **Eliminación de la cuenta** (si aparece la tarjeta): URL `https://monavi.maday.app/support#eliminar-cuenta`.

Guarda cada tarjeta. Al terminar, dime cuáles quedaron completas y cuáles faltan, y por qué.

## Paso 5. Prueba interna (solo preparar, sin publicar)

**Probar y publicar → Pruebas → Prueba interna**:
- Pestaña **Verificadores**: crea una lista de correos llamada `Equipo MonAvi` y pídeme los correos que van en ella.
- **No crees la versión ni subas el .aab.** Ese archivo todavía no existe porque falta la llave de subida, y la subo yo después.

## Paso 6. Pruebas de licencias

**Configuración → Pruebas de licencias**: pídeme el correo de Google que va ahí, agrégalo y guarda.

## Lo que NO haces en esta sesión

- Suscripciones: Play no deja crearlas hasta que se sube un .aab con Google Play Billing.
- Acceso a la API, cuentas de servicio y claves JSON.
- Firma de apps y llave de subida.
- Publicar, enviar a revisión o pasar a producción.

## Al final

Dame un resumen con tres listas: **listo**, **esperando por mí** (con el motivo) y **pendiente para más adelante**.

---
