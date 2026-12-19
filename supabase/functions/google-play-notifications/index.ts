// Edge Function: google-play-notifications
//
// Recibe las notificaciones para desarrolladores en tiempo real (RTDN) de
// Google Play por una suscripcion push de Pub/Sub (tema play-billing del
// proyecto monavi-play): renovaciones, cancelaciones, periodo de gracia,
// suspension, reembolsos y revocaciones de MonAvi Pro.
//
// Se despliega con verify_jwt = false (Pub/Sub no manda el JWT de Supabase).
// Por eso NUNCA se confia en el contenido del mensaje: solo se usa el
// purchaseToken para preguntarle a Google el estado real
// (purchases.subscriptionsv2), y el usuario sale de la marca
// obfuscatedExternalAccountId que puso la app al comprar o de la fila que ya
// tiene ese token. Un mensaje falso a lo sumo hace que se vuelva a consultar
// a Google una compra real.
//
// Respuestas: 200 = procesado o ignorado (Pub/Sub no reintenta); 500 =
// error temporal (Pub/Sub reintenta con backoff).
//
// Secreto necesario: GOOGLE_PLAY_SERVICE_ACCOUNT_JSON (el mismo de
// verify-google-purchase).
//
// NOTA: no se pudo probar contra un runtime Deno real en este entorno.

import { createClient } from "jsr:@supabase/supabase-js@2";
import {
  fetchSubscription,
  isUuid,
  mapSubscription,
  PACKAGE_NAME,
  PlayApiError,
  PlayNotConfiguredError,
  saveGoogleSubscription,
} from "./play.ts";

const SUPABASE_URL = Deno.env.get("SUPABASE_URL")!;
const SERVICE_ROLE_KEY = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;

// subscriptionNotification.notificationType
const SUBSCRIPTION_REVOKED = 12;

const ok = (note: string) => new Response(JSON.stringify({ ok: true, note }), {
  headers: { "Content-Type": "application/json" },
});

function timingSafeEqual(a: string, b: string): boolean {
  const ea = new TextEncoder().encode(a);
  const eb = new TextEncoder().encode(b);
  let diff = ea.length ^ eb.length;
  for (let i = 0; i < Math.max(ea.length, eb.length); i++) diff |= (ea[i] ?? 0) ^ (eb[i] ?? 0);
  return diff === 0;
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return new Response("Method not allowed", { status: 405 });

  // Opcional: si se configura GOOGLE_RTDN_TOKEN, la URL de la suscripción
  // push de Pub/Sub debe llevar ?token=<ese valor>; si no, se rechaza.
  const expectedToken = Deno.env.get("GOOGLE_RTDN_TOKEN");
  if (expectedToken) {
    const given = new URL(req.url).searchParams.get("token") ?? "";
    if (!timingSafeEqual(given, expectedToken)) return new Response("forbidden", { status: 403 });
  }

  let notification: Record<string, any>;
  try {
    const envelope = await req.json();
    const data = envelope?.message?.data;
    if (typeof data !== "string" || data.length > 20_000) return ok("sin datos");
    notification = JSON.parse(new TextDecoder().decode(Uint8Array.from(atob(data), (c) => c.charCodeAt(0))));
  } catch {
    return ok("mensaje ilegible");
  }

  if (notification?.packageName !== PACKAGE_NAME) return ok("otro paquete");
  if (notification.testNotification) {
    console.log("RTDN de prueba recibida");
    return ok("prueba");
  }

  const supabase = createClient(SUPABASE_URL, SERVICE_ROLE_KEY);

  try {
    // Reembolso o contracargo: la compra queda anulada.
    // Nunca se confía en el mensaje: antes de quitar el Pro se le pregunta a
    // Google por ese token. Si Google dice que sigue vigente, no se toca.
    const voided = notification.voidedPurchaseNotification;
    if (voided && typeof voided.purchaseToken === "string") {
      if (voided.purchaseToken.length > 1000) return ok("token inválido");
      let stillValid = false;
      try {
        const current = mapSubscription(await fetchSubscription(voided.purchaseToken));
        stillValid = current.status === "active" || current.status === "in_grace_period";
      } catch (error) {
        if (error instanceof PlayApiError && [400, 404, 410].includes(error.status)) {
          return ok("token desconocido");
        }
        throw error;
      }
      if (stillValid) return ok("google la ve vigente");
      const { error } = await supabase
        .from("subscriptions")
        .update({ status: "revoked", expires_at: new Date().toISOString(), is_trial: false })
        .eq("google_purchase_token", voided.purchaseToken);
      if (error) throw error;
      return ok("anulada");
    }

    const sub = notification.subscriptionNotification;
    if (!sub || typeof sub.purchaseToken !== "string") return ok("sin suscripcion");

    let purchase;
    try {
      purchase = await fetchSubscription(sub.purchaseToken);
    } catch (error) {
      if (error instanceof PlayApiError && [400, 404, 410].includes(error.status)) {
        console.warn("token desconocido para Google", error.message);
        return ok("token desconocido");
      }
      throw error;
    }
    const mapped = mapSubscription(purchase);

    // Usuario: la marca de la compra, o la fila que ya tiene el token (o el
    // anterior de la cadena, si cambio de plan).
    let userId: string | null = isUuid(mapped.accountId) ? mapped.accountId : null;
    if (!userId) {
      const tokens = [sub.purchaseToken, purchase.linkedPurchaseToken].filter((t): t is string => typeof t === "string");
      const { data, error } = await supabase
        .from("subscriptions")
        .select("user_id")
        .in("google_purchase_token", tokens)
        .limit(1)
        .maybeSingle();
      if (error) throw error;
      userId = data?.user_id ?? null;
    }
    if (!userId) {
      // Compra que la app todavia no verifico: verify-google-purchase la guardara.
      return ok("sin usuario");
    }

    const revoked = Number(sub.notificationType) === SUBSCRIPTION_REVOKED;
    await saveGoogleSubscription(
      supabase,
      userId,
      sub.purchaseToken,
      purchase.linkedPurchaseToken,
      mapped,
      revoked ? "revoked" : undefined,
    );
    return ok(revoked ? "revocada" : mapped.status ?? "pendiente");
  } catch (error) {
    if (error instanceof PlayNotConfiguredError) {
      console.error(error.message);
      return new Response("not configured", { status: 500 });
    }
    // Clave foranea: el usuario de la marca no existe (cuenta borrada).
    if ((error as { code?: string })?.code === "23503") return ok("usuario inexistente");
    console.error(error);
    return new Response("error", { status: 500 });
  }
});
