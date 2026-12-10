# Suscripciones en Play Console

Mismos productos y precios que en App Store, con los **mismos ids** (la app ya
los busca así).

En Play Console → MonAvi → **Monetizar → Productos → Suscripciones**:

| Id del producto | Nombre | Plan base | Precio (USD) | Oferta |
|---|---|---|---|---|
| `app.monavi.sub.pro` | MonAvi Pro mensual | renovación automática, cada 1 mes, id del plan: `mensual` | 4.99 | prueba gratis de 1 semana, solo clientes nuevos |
| `app.monavi.sub.pro.annual` | MonAvi Pro anual | renovación automática, cada 1 año, id del plan: `anual` | 49.99 | prueba gratis de 1 semana, solo clientes nuevos |

- Precio: pon USD 4.99 / 49.99 y deja que Play calcule los demás países (o ajusta Colombia a mano como en App Store).
- Activa cada plan base y la oferta.

## Para verificar las compras desde el servidor (lo conecto yo)

1. Play Console → **Configuración → Acceso a la API** (o "Usuarios y permisos")
   → crea o vincula un proyecto de Google Cloud y una **cuenta de servicio**.
2. A esa cuenta de servicio dale en Play Console el permiso **Ver datos
   financieros** y **Administrar pedidos y suscripciones**.
3. En Google Cloud, crea una **clave JSON** de esa cuenta de servicio y
   guárdala como secreto en Supabase (Edge Functions → Secrets) con el nombre
   `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON`. No la pegues en el chat.

Con eso escribo la función `verify-google-purchase` (como `verify-apple-receipt`)
y conecto Play Billing en la app.

## Probar sin pagar

Play Console → Configuración → **Pruebas de licencias**: agrega tu correo de
Google. Con la app instalada desde la prueba interna, las compras salen como de
prueba.
