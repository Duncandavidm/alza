# Publicar MonAvi en Google Play: pasos

Textos listos en esta carpeta: `ficha.md` (tienda), `seguridad-datos.md` (Data safety) y
`declaraciones.md` (el resto de «Contenido de la app»). `contar.py` vuelve a contar los caracteres
de la ficha si cambias un texto.

## Estado en Play Console (11 de diciembre de 2026)

Hecho (pasos 1 a 4, sin publicar nada):
- App `MonAvi` creada (gratis, es-419). Ficha en es-419 y en-US con textos e imágenes.
- Configuración de la tienda: Finanzas, etiqueta «Finanzas personales», hola@maday.app, sitio web.
- Contenido de la app completo: privacidad, acceso (cuenta de revisión de Apple, con Pro de por
  vida), anuncios No, ID de publicidad No, 18+, clasificación ESRB Para todos / PEGI 3 / IARC 3+,
  seguridad de los datos, gobierno No, funciones financieras «Recompensas», salud No.
- Prueba interna: versión **1.0.0 (2)** publicada el 11 de diciembre de 2026 (SDK objetivo 36),
  solo para la lista «Equipo MonAvi». La primera, con SDK 35, Play la rechazó y se descartó.
- Pruebas de licencias: lista «Licencias MonAvi» con hola@maday.app, RESPOND_NORMALLY (vale para
  todas las apps de la cuenta).

Google Play Billing (en curso):
- App: `PlayBillingGateway` (Play Billing Library 8.3) conectado al paywall, desde la versión 1.0.0 (3).
  Mismos IDs que App Store: `app.monavi.sub.pro` (4.99 USD al mes) y `app.monavi.sub.pro.annual`
  (49.99 USD al año), con oferta `prueba-gratis` de 2 semanas.
- Servidor: migración 0116 y Edge Functions `verify-google-purchase` (verifica, confirma y guarda
  Pro) y `google-play-notifications` (renovaciones, cancelaciones y reembolsos por Pub/Sub),
  publicadas el 11 de diciembre de 2026.
- Google Cloud: proyecto `monavi-play` con las APIs habilitadas y la cuenta de servicio
  `monavi-play-billing@monavi-play.iam.gserviceaccount.com`. Su clave JSON se creó el 11 de
  diciembre de 2026 (la política `iam.managed.disableServiceAccountKeyCreation` se apagó solo en
  `monavi-play` para crearla y se volvió a encender). La clave va al secreto
  `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` de Supabase (guardada en base64); el archivo se borra después.
  Probado el 12 de diciembre de 2026: el servidor entra a la API de Google Play.
- Notificaciones en tiempo real: tema `projects/monavi-play/topics/play-billing` (publicador:
  `google-play-developer-notifications@system.gserviceaccount.com`; la política
  `iam.allowedPolicyMemberDomains` se abrió solo en `monavi-play` y se volvió a heredar) y
  suscripción push `play-billing-supabase` hacia `google-play-notifications`. Configurado en Play
  («Solo compras anuladas y suscripciones»); la notificación de prueba llegó con 200.
- Prompts de Chrome: `prompts-chrome-billing.md` (parte A y parte B).
- Perfil de pagos vinculado: «David Cristobal Muñoz Duncan» (Empresa, Panamá).
- Suscripciones activas desde el 12 de diciembre de 2026: `app.monavi.sub.pro` (plan `mensual`,
  4,99 USD) y `app.monavi.sub.pro.annual` (plan `anual`, 49,99 USD), cada una con la oferta
  `prueba-gratis` (2 semanas, clientes nuevos), en 175 países. Ventajas: «Dashboard completo y
  metas», «Consejos con IA», «Cashback por tus facturas en Panamá». En Play Console los precios se
  escriben con coma (4,99): con punto los lee como 499.

Pendiente:
- **Estado de comerciante**: sin guardar. La dirección pública sale del perfil de pagos y está
  amarrada al DUNS: no se cambia. Cambiar solo el teléfono público y guardar la tarjeta si los datos
  se muestran solo en el Espacio Económico Europeo y MonAvi no se distribuye ahí.
- **Cuenta bancaria** en «Cómo recibes los pagos» del perfil de pagos (la agrega David).
- La cuenta de revisión es la misma de Apple: revisarla antes de cada envío a Apple.
- Probar la compra con la cuenta de licencias (hola@maday.app) en la prueba interna.
- Próxima versión: subir `versionCode` (va en 3) en `android/app/build.gradle.kts`.
- Cuando el cobro funcione: «compras digitales» Sí en la clasificación, quitar la última frase de
  las instrucciones de acceso y agregar el bloque de MonAvi Pro a las dos descripciones.

## Pasos

0. **Antes de todo, decide la suscripción.** En Android la app pide MonAvi Pro para pasar del
   onboarding y todavía no se puede comprar (no hay Google Play Billing). Una persona nueva se queda
   en el paywall. Para la prueba interna basta una cuenta con la suscripción activa en el servidor;
   para producción hace falta Billing (o abrir la app sin suscripción en Android).
1. **Crear la app:** Play Console → Crear app → nombre `MonAvi`, idioma predeterminado
   **Español (Latinoamérica)**, **App**, **Gratis**, acepta las declaraciones.
2. **Política de privacidad:** ya está lista (sección 12 de `https://monavi.maday.app/privacy`). Para
   la URL de eliminar la cuenta usa `https://monavi.maday.app/support#eliminar-cuenta`.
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
