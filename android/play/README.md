# Publicar MonAvi en Google Play: pasos

Textos listos en esta carpeta: `ficha.md` (tienda), `seguridad-datos.md` (Data safety) y
`declaraciones.md` (el resto de «Contenido de la app»). `contar.py` vuelve a contar los caracteres
de la ficha si cambias un texto.

0. **Antes de todo, decide la suscripción.** En Android la app pide MonAvi Pro para pasar del
   onboarding y todavía no se puede comprar (no hay Google Play Billing). Una persona nueva se queda
   en el paywall. Para la prueba interna basta una cuenta con la suscripción activa en el servidor;
   para producción hace falta Billing (o abrir la app sin suscripción en Android).
1. **Crear la app:** Play Console → Crear app → nombre `MonAvi`, idioma predeterminado
   **Español (Latinoamérica)**, **App**, **Gratis**, acepta las declaraciones.
2. **Política de privacidad primero:** actualiza `admin/legal/privacy.html` (y `privacy.en.html`)
   con los puntos de «Revisar» de `seguridad-datos.md` y la página de soporte con los pasos para
   eliminar la cuenta. Publica el sitio.
3. **Contenido de la app** (Política y programas → Contenido de la app), en este orden, con
   `declaraciones.md`: Política de privacidad, Acceso a la app (pega aquí la cuenta de revisión),
   Anuncios, Clasificación del contenido, Público objetivo, Seguridad de los datos (con
   `seguridad-datos.md`), App de gobierno, Funciones financieras, Apps de salud, ID de publicidad.
4. **Ficha de la tienda** (Presencia en la tienda → Ficha principal) con `ficha.md`: nombre,
   descripciones, ícono, gráfico de funciones y capturas. Luego **Administrar traducciones → Inglés
   (EE. UU.)** con los textos en inglés. En Configuración de la tienda: categoría Finanzas,
   etiquetas y contacto.
5. **Firma:** al subir el primer AAB, acepta la firma de apps de Google Play y guarda la llave de
   subida (upload key) fuera del repositorio.
6. **Prueba interna:** Pruebas → Prueba interna → Crear versión → sube
   `./gradlew bundleRelease` (`app-release.aab`, versión 1.0.0, código 1) → agrega tu correo y el de
   los testers → Publicar. Instala desde el enlace de inscripción y prueba en un teléfono real:
   entrar, anotar por voz, escanear una factura, Movimientos del banco, eliminar cuenta.
7. **Producción:** si es una cuenta personal de desarrollador nueva, Google pide antes una prueba
   cerrada con 12 testers durante 14 días. Después, Producción → Crear versión → misma AAB → pega
   en «Notas para el revisor» el texto de acceso a notificaciones (`declaraciones.md`, 8.1) →
   Enviar a revisión.
