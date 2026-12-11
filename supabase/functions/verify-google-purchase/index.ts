// Edge Function: verify-google-purchase
//
// La app Android la llama despues de comprar o de "Restaurar compras" con
// Google Play Billing: {productId, purchaseToken}. Consulta el estado real en
// Google (purchases.subscriptionsv2), confirma la compra (acknowledge) y
// guarda Pro en public.subscriptions con la service role key. Responde
// {status, expiresAt}; la app solo da Pro si status es active o
// in_grace_period (y luego relee get_entitlement_status).
//
// Seguridad (ver supabase/functions/README_SECURITY.md):
// - userId SIEMPRE del JWT verificado (nunca del body).
// - Nunca se confia en lo que manda el cliente: el estado, el producto y la
//   fecha salen de la respuesta de Google.
// - La compra lleva obfuscatedAccountId = id del usuario de MonAvi; si es de
//   otra cuenta se rechaza (409). Un token sin esa marca (codigo canjeado en
//   Play Store) se acepta y el trigger de 0116 lo quita de cualquier otra
//   cuenta (y abre revision de cashback).
// - Rate limit: 30 llamadas / 10 minutos.
//
// Secreto necesario: GOOGLE_PLAY_SERVICE_ACCOUNT_JSON (contenido completo
// del JSON de la cuenta de servicio con acceso a MonAvi en Play Console).
//
// NOTA: no se pudo probar contra un runtime Deno real en este entorno.

import { createClient } from "jsr:@supabase/supabase-js@2";
import {
  acknowledgeIfNeeded,
  fetchSubscription,
  mapSubscription,
  PlayApiError,
  PlayNotConfiguredError,
  PRODUCT_IDS,
  saveGoogleSubscription,
} from "./play.ts";

const SUPABASE_URL = Deno.env.get("SUPABASE_URL")!;
const SERVICE_ROLE_KEY = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;

const CORS_HEADERS = {
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json", ...CORS_HEADERS },
  });
}

function getVerifiedUserId(req: Request): string | null {
  const authHeader = req.headers.get("Authorization");
  if (!authHeader?.startsWith("Bearer ")) return null;
  const parts = authHeader.slice(7).split(".");
  if (parts.length !== 3) return null;
  try {
    const payload = JSON.parse(atob(parts[1].replace(/-/g, "+").replace(/_/g, "/")));
    return typeof payload.sub === "string" ? payload.sub : null;
  } catch {
    return null;
  }
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response(null, { headers: CORS_HEADERS });

  try {
    const userId = getVerifiedUserId(req);
    if (!userId) return jsonResponse({ error: "No autorizado" }, 401);

    const body = await req.json().catch(() => null);
    const productId = body?.productId;
    const purchaseToken = body?.purchaseToken;
    if (typeof productId !== "string" || !PRODUCT_IDS.has(productId)) {
      return jsonResponse({ error: "productId invalido" }, 400);
    }
    if (typeof purchaseToken !== "string" || purchaseToken.length < 10 || purchaseToken.length > 1000) {
      return jsonResponse({ error: "purchaseToken invalido" }, 400);
    }

    const supabase = createClient(SUPABASE_URL, SERVICE_ROLE_KEY);
    const { data: allowed, error: rateError } = await supabase.rpc("check_and_increment_rate_limit", {
      p_user_id: userId,
      p_function_name: "verify-google-purchase",
      p_max_requests: 30,
      p_window_seconds: 600,
    });
    if (rateError) console.error("rate limit check failed", rateError);
    else if (allowed !== true) return jsonResponse({ error: "Demasiadas solicitudes, intenta en unos minutos." }, 429);

    const purchase = await fetchSubscription(purchaseToken);
    const mapped = mapSubscription(purchase);

    if (mapped.accountId && mapped.accountId !== userId) {
      return jsonResponse({ error: "Esta compra pertenece a otra cuenta de MonAvi." }, 409);
    }
    if (mapped.productId && mapped.productId !== productId) {
      console.warn("productId del cliente distinto al de Google", productId, mapped.productId);
    }

    if (mapped.status === "active" || mapped.status === "in_grace_period") {
      await acknowledgeIfNeeded(purchase, mapped.productId, purchaseToken);
    }
    await saveGoogleSubscription(supabase, userId, purchaseToken, purchase.linkedPurchaseToken, mapped);

    return jsonResponse({
      status: mapped.status ?? "pending",
      expiresAt: mapped.expiresAt,
      test: purchase.testPurchase !== undefined,
    });
  } catch (error) {
    if (error instanceof PlayNotConfiguredError) {
      console.error(error.message);
      return jsonResponse({ error: "Las compras de Google Play todavia no estan configuradas." }, 503);
    }
    if (error instanceof PlayApiError && (error.status === 404 || error.status === 410 || error.status === 400)) {
      console.error(error.message);
      return jsonResponse({ error: "Google Play no reconoce esta compra." }, 404);
    }
    console.error(error);
    return jsonResponse({ error: "Error interno" }, 500);
  }
});
