# Prompts para Claude en Chrome: estado de comerciante y Google Play Billing

> Reglas para todos: Chrome nunca escribe contraseñas, códigos de verificación,
> datos bancarios, datos de tarjeta, números fiscales ni el contenido de una
> llave JSON. En esos campos se detiene y espera a que David los escriba.

## 1. Estado de comerciante

```
Estamos en Google Play Console, en la app MonAvi (app.monavi). Quiero dejar guardada la tarjeta «Estado de comerciante» (Ley de Servicios Digitales de la UE). Sigue estos pasos y no escribas contraseñas ni códigos de verificación: si aparece uno, detente y espera a que yo lo escriba.

1. Primero los datos públicos. Ve a Configuración > Detalles de la cuenta de desarrollador (o «Información del desarrollador»). Muéstrame qué dirección, teléfono y correo están marcados como públicos o «se mostrarán en Google Play», sin copiarlos aquí completos.
2. Yo voy a escribir la dirección y el teléfono nuevos de MonAvi en esos campos. No los cambies tú. Cuando te diga «listo», revisa que se guardaron. Si Google pide verificar el teléfono con un código, espera a que yo lo escriba.
3. El correo público debe ser hola@maday.app. Si es otro, cámbialo a ese y guarda.
4. Ahora ve a la tarjeta «Estado de comerciante» (en el Panel o en la configuración de la cuenta). Elige «Soy comerciante»: MonAvi venderá la suscripción MonAvi Pro, así que es una actividad comercial. Revisa que los datos que mostrará sean los nuevos (dirección, teléfono y hola@maday.app) y no los anteriores. Si sale la dirección anterior, detente y avísame antes de guardar.
5. Guarda y confirma la declaración.
6. Al final dime: qué estado quedó, qué datos se mostrarán en la ficha para usuarios de la UE, si quedan avisos o tareas pendientes en el Panel y cuántas de las 12 tareas están completas.
```

## 2. Google Play Billing, parte A (se puede hacer ya)

La parte B (crear las suscripciones y conectar las notificaciones) va después,
cuando exista una versión con la biblioteca de facturación y la función del
servidor esté publicada: Play Console no deja crear suscripciones sin eso.

```
Vamos a preparar el cobro de MonAvi Pro en Google Play para la app MonAvi (app.monavi). Hoy NO se crean suscripciones todavía. Reglas: no escribas datos bancarios, números fiscales, contraseñas, códigos ni datos de tarjeta; en esos campos detente y espera a que yo los escriba. No abras ni copies el contenido de ninguna llave JSON. No cambies nada que no esté en esta lista.

PASO 1. Leer lo que ya cobra iOS (sin cambiar nada).
Abre App Store Connect > MonAvi > Monetización > Suscripciones > grupo «MonAvi Pro». Para cada producto (app.monavi.sub.pro y app.monavi.sub.pro.annual) anota: precio en Estados Unidos y en Panamá, período, y la oferta introductoria (si es prueba gratis, cuánto dura: 1 semana, 2 semanas, 1 mes…) y en qué países aplica. Si no tienes sesión en App Store Connect, sáltate este paso y dímelo.

PASO 2. Perfil de pagos de Google Play.
En Play Console ve a Configuración > Perfil de pagos (o Monetización > Configuración de monetización). Dime si ya hay un perfil de pagos vinculado a la cuenta de desarrollador y en qué país.
- Si no hay, empieza a crearlo y detente en cuanto pida datos de la empresa, dirección fiscal, número fiscal o cuenta bancaria: esos los escribo yo.
- Si dice que el país de la cuenta no admite vender en Google Play, detente y dime el mensaje exacto.

PASO 3. Proyecto de Google Cloud y API.
Abre console.cloud.google.com con la misma cuenta de Google. Si ya existe un proyecto de MonAvi úsalo; si no, crea uno llamado «monavi-play». En ese proyecto, en APIs y servicios > Biblioteca, habilita «Google Play Android Developer API» y «Cloud Pub/Sub API».

PASO 4. Cuenta de servicio para el servidor.
En IAM y administración > Cuentas de servicio, crea una cuenta llamada «monavi-play-billing» (sin roles de proyecto). Copia aquí solo su correo (termina en .iam.gserviceaccount.com).
Luego, en esa cuenta > Claves > Agregar clave > Crear clave nueva > JSON. El archivo se descarga a mi computadora: no lo abras ni copies su contenido. Si la organización bloquea crear claves (política iam.disableServiceAccountKeyCreation), detente y dime el mensaje.

PASO 5. Dar acceso a esa cuenta en Play Console.
En Play Console > Usuarios y permisos > Invitar a usuarios nuevos, pega el correo de la cuenta de servicio. En «Permisos de la app» agrega solo MonAvi con estos permisos:
- Ver información de la app (solo lectura)
- Ver información financiera, pedidos y respuestas a encuestas de cancelación
- Administrar pedidos y suscripciones
Nada de permisos de cuenta (administrador, publicar, etc.). Envía la invitación.

PASO 6. Tema de Pub/Sub para las notificaciones de Play.
En Google Cloud > Pub/Sub > Temas, crea el tema «play-billing» (sin suscripción predeterminada). En sus permisos, agrega la principal google-play-developer-notifications@system.gserviceaccount.com con el rol «Publicador de Pub/Sub». Copia aquí el nombre completo del tema (projects/…/topics/play-billing).
Luego en Play Console > MonAvi > Monetizar con Play > Configuración de la monetización > Notificaciones para desarrolladores en tiempo real: pega ese nombre de tema, elige enviar notificaciones de suscripciones, guarda y pulsa «Enviar notificación de prueba». Dime si salió bien.

AL FINAL dime en una lista: precios y prueba gratis de iOS (paso 1), estado del perfil de pagos, ID del proyecto de Cloud, correo de la cuenta de servicio, si la clave JSON se descargó, si la invitación en Play quedó aceptada o pendiente, el nombre del tema y el resultado de la notificación de prueba. No me muestres datos bancarios ni fiscales.
```

### Lo que hace David después de la parte A (no Chrome)

En Supabase > Edge Functions > Secrets, crear el secreto
`GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` y pegar ahí el contenido completo del
archivo JSON descargado. Después borrar el archivo de la computadora. Nunca
pegarlo en el chat ni en el repo.

## 3. Google Play Billing, parte B (crear las suscripciones y conectar)

Requisitos antes de pegarlo:
- Perfil de pagos vinculado a Play (sin eso Play no deja poner precios).
- AAB 1.0.0 (3) descargado del artefacto `monavi-play-aab` de GitHub Actions
  (trae la biblioteca de facturación).
- Pasos 5 y 6 de la parte A hechos.

Precios y prueba copiados de App Store Connect (11 de diciembre de 2026):
mensual 4.99 USD y anual 49.99 USD, ambos con 2 semanas gratis.

```
Vamos a crear las suscripciones de MonAvi Pro en Google Play y conectarlas al servidor. Reglas: no escribas contraseñas, códigos, datos bancarios ni de tarjeta. No actives ningún precio ni suscripción hasta mostrarme el resumen del paso 4 y recibir mi «sí». No toques Producción.

PASO 1. Subir la versión con la biblioteca de facturación.
Play Console > MonAvi > Probar y publicar > Pruebas > Prueba interna > Crear versión. Te voy a indicar el archivo AAB 1.0.0 (3) para subir (el selector de archivos lo manejo yo si hace falta). Notas de la versión (es-419): «Suscripción MonAvi Pro con Google Play.» Revisa, guarda y publica en la prueba interna. Dime si sale algún error o advertencia nueva.

PASO 2. Suscripción mensual.
Monetizar con Play > Productos > Suscripciones > Crear suscripción.
- ID del producto: app.monavi.sub.pro
- Nombre: MonAvi Pro mensual
- Ficha (es-419): beneficios «Dashboard completo y metas», «Consejos con IA», «Cashback en comercios aliados de Panamá»; descripción «Todo tu dinero bajo control.»
Agrega un plan base:
- ID: mensual · Renovación automática · Período de facturación: 1 mes
- Precio: 4.99 USD como precio base; deja que Play convierta los demás países. Luego revisa que Panamá y Estados Unidos queden en 4.99 USD y dime el precio que quedó en Colombia.
- Período de gracia y suspensión: deja los valores predeterminados.
Agrega una oferta a ese plan base:
- ID: prueba-gratis · Elegibilidad: adquisición de clientes nuevos, «Nunca tuvo ninguna suscripción» · Fase: prueba gratis de 2 semanas.

PASO 3. Suscripción anual.
Igual que el paso 2, con:
- ID del producto: app.monavi.sub.pro.annual · Nombre: MonAvi Pro anual
- Plan base ID: anual · Renovación automática · 1 año · 49.99 USD (Panamá y Estados Unidos en 49.99 USD)
- Oferta ID: prueba-gratis · misma elegibilidad · prueba gratis de 2 semanas.

PASO 4. Antes de activar, muéstrame un resumen: los dos productos, sus planes base, precios en Panamá, Estados Unidos y Colombia, y las ofertas con su duración y elegibilidad. Espera mi «sí». Con mi «sí», activa los dos planes base y las dos ofertas.

PASO 5. Notificaciones al servidor.
En Google Cloud (proyecto monavi-play) > Pub/Sub > Temas > play-billing > Crear suscripción:
- ID: play-billing-supabase · Tipo de entrega: Push
- Extremo: https://jfhevxztsvnlsuwkwtmd.supabase.co/functions/v1/google-play-notifications
- Sin autenticación · Plazo de confirmación 60 s · Política de reintentos: retirada exponencial · el resto como viene.
Crea la suscripción. Luego vuelve a Play Console > Configuración de la monetización > Notificaciones en tiempo real, pulsa «Enviar notificación de prueba» y dime si en Pub/Sub la suscripción play-billing-supabase la entregó sin errores (métricas o «Mensajes sin confirmar» en 0).

AL FINAL dime: estado de la versión 1.0.0 (3), los dos productos con sus precios y ofertas activas, y el resultado de la notificación de prueba.
```
