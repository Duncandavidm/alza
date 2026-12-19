// Edge Function: verify-apple-receipt
//
// Recibe {originalTransactionId} desde la app (despues de una compra o
// restauracion via StoreKit 2), consulta el App Store Server API de Apple
// (GET /inApps/v1/subscriptions/{originalTransactionId}) y hace upsert en
// public.subscriptions con la service role key.
//
// Seguridad: userId SIEMPRE de la sesion validada con Supabase Auth (nunca
// del body). La compra debe ser de esta app (bundleId) y, si trae
// appAccountToken, de esta cuenta (la app compra con appAccountToken = id
// del usuario). Rate limit: 30 llamadas / 10 minutos, y si el limite no se
// puede revisar se rechaza (falla cerrado).
//
// Secrets necesarios (supabase secrets set ...):
//   APPLE_BUNDLE_ID, APPLE_ISSUER_ID, APPLE_KEY_ID, APPLE_PRIVATE_KEY
//   APPLE_ENVIRONMENT (opcional) -> "sandbox" para forzar sandbox; si no se
//                                    pone, intenta produccion y cae a sandbox
//                                    (necesario para la revision de Apple).

import { createClient } from "jsr:@supabase/supabase-js@2";

const SUPABASE_URL = Deno.env.get("SUPABASE_URL")!;
const SERVICE_ROLE_KEY = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const APPLE_BUNDLE_ID = Deno.env.get("APPLE_BUNDLE_ID")!;
const APPLE_ISSUER_ID = Deno.env.get("APPLE_ISSUER_ID")!;
const APPLE_KEY_ID = Deno.env.get("APPLE_KEY_ID")!;
const APPLE_PRIVATE_KEY = Deno.env.get("APPLE_PRIVATE_KEY")!;
const FORCED_ENVIRONMENT = Deno.env.get("APPLE_ENVIRONMENT");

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

/** Valida la sesion con Supabase Auth (firma, vencimiento y que el usuario
 * exista), no solo decodificando el token: asi no depende de que la
 * funcion este desplegada con verify_jwt. */
async function getVerifiedUserId(req: Request, supabase: ReturnType<typeof createClient>): Promise<string | null> {
  const authHeader = req.headers.get("Authorization");
  if (!authHeader?.startsWith("Bearer ")) return null;
  const { data, error } = await supabase.auth.getUser(authHeader.slice(7));
  if (error || !data?.user) return null;
  return data.user.id;
}

async function checkRateLimit(
  supabase: ReturnType<typeof createClient>,
  userId: string,
  functionName: string,
  maxRequests: number,
  windowSeconds: number,
): Promise<boolean> {
  const { data, error } = await supabase.rpc("check_and_increment_rate_limit", {
    p_user_id: userId,
    p_function_name: functionName,
    p_max_requests: maxRequests,
    p_window_seconds: windowSeconds,
  });
  if (error) {
    console.error("rate limit check failed", error);
    return false;
  }
  return data === true;
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response(null, { headers: CORS_HEADERS });
  }

  try {
    const supabase = createClient(SUPABASE_URL, SERVICE_ROLE_KEY);
    const userId = await getVerifiedUserId(req, supabase);
    if (!userId) {
      return jsonResponse({ error: "No autorizado" }, 401);
    }

    const body = await req.json();
    const originalTransactionId = body?.originalTransactionId;
    if (typeof originalTransactionId !== "string" || !/^\d{1,30}$/.test(originalTransactionId)) {
      return jsonResponse({ error: "originalTransactionId invalido" }, 400);
    }

    const allowed = await checkRateLimit(supabase, userId, "verify-apple-receipt", 30, 600);
    if (!allowed) {
      return jsonResponse({ error: "Demasiadas solicitudes, intenta en unos minutos." }, 429);
    }

    const jwt = await createAppleServerJWT();
    const statusInfo = await fetchSubscriptionStatus(originalTransactionId, jwt);
    const lastTransaction = findLastTransaction(statusInfo, originalTransactionId);
    if (!lastTransaction) {
      return jsonResponse({ error: "No se encontro la suscripcion en Apple." }, 404);
    }

    const decoded = decodeJWSPayload(lastTransaction.signedTransactionInfo);
    const renewalInfo = lastTransaction.signedRenewalInfo
      ? decodeJWSPayload(lastTransaction.signedRenewalInfo)
      : null;

    // La compra tiene que ser de esta app y de esta persona: la app compra
    // con appAccountToken = id del usuario. Si el token es de OTRA cuenta
    // que sigue existiendo, no se comparte el Pro (evita pasarse el numero
    // de transaccion entre personas o quitarselo al dueno real).
    if (decoded.bundleId && decoded.bundleId !== APPLE_BUNDLE_ID.trim()) {
      return jsonResponse({ error: "Compra no válida para esta app." }, 403);
    }
    const token = typeof decoded.appAccountToken === "string" ? decoded.appAccountToken.toLowerCase() : null;
    if (token && token !== userId.toLowerCase()) {
      const { data: owner } = await supabase.auth.admin.getUserById(token);
      if (owner?.user) {
        console.warn("apple purchase token belongs to another account", { userId });
        return jsonResponse({ error: "Esta suscripción pertenece a otra cuenta de MonAvi." }, 403);
      }
    }

    const status = mapStatus(lastTransaction.status);
    // En gracia, Apple sigue dando acceso hasta gracePeriodExpiresDate (no
    // hasta expiresDate, que ya quedo en el pasado — por eso fallo el cobro
    // en primer lugar). Fuera de gracia, expiresDate es la fecha real.
    const expiresAtMillis = status === "in_grace_period" && renewalInfo?.gracePeriodExpiresDate
      ? renewalInfo.gracePeriodExpiresDate
      : decoded.expiresDate;
    const expiresAt = expiresAtMillis ? new Date(expiresAtMillis).toISOString() : null;

    const { error } = await supabase.from("subscriptions").upsert({
      user_id: userId,
      product_id: decoded.productId,
      status,
      apple_transaction_id: decoded.transactionId,
      apple_original_transaction_id: decoded.originalTransactionId,
      expires_at: expiresAt,
      is_trial: isFreeTrial(decoded),
    });
    if (error) throw error;

    return jsonResponse({ status, expiresAt });
  } catch (error) {
    console.error(error);
    return jsonResponse({ error: "No pudimos verificar la compra. Intenta de nuevo." }, 500);
  }
});

/** Prueba gratis: la transaccion vigente es la oferta introductoria
 * (offerType 1) gratuita (offerDiscountType FREE_TRIAL o precio 0). Durante
 * la prueba no se pueden canjear descuentos ni bonos (migracion 0096). */
function isFreeTrial(transaction: unknown): boolean {
  const t = (transaction ?? {}) as Record<string, unknown>;
  return Number(t.offerType) === 1 && (t.offerDiscountType === "FREE_TRIAL" || Number(t.price) === 0);
}

/** Estados del App Store Server API (campo "status" en lastTransactions):
 * 1 activa, 2 expirada, 3 en reintento de cobro (sin gracia configurada o
 * ya agotada — sin acceso), 4 en periodo de gracia de facturacion (CON
 * acceso), 5 revocada (reembolso). */
function mapStatus(appleStatus: number): string {
  switch (appleStatus) {
    case 1: return "active";
    case 4: return "in_grace_period";
    case 5: return "revoked";
    case 2:
    case 3:
      return "expired";
    default:
      return "unknown";
  }
}

interface LastTransaction {
  status: number;
  signedTransactionInfo: string;
  signedRenewalInfo?: string;
}

/** GET /inApps/v1/subscriptions/{originalTransactionId}: trae el estado
 * real de la suscripcion (activa/gracia/expirada/revocada). */
async function fetchSubscriptionStatus(originalTransactionId: string, jwt: string) {
  const environments = FORCED_ENVIRONMENT === "sandbox"
    ? ["https://api.storekit-sandbox.itunes.apple.com"]
    : ["https://api.storekit.itunes.apple.com", "https://api.storekit-sandbox.itunes.apple.com"];

  let lastError: unknown;
  for (const base of environments) {
    const response = await fetch(`${base}/inApps/v1/subscriptions/${originalTransactionId}`, {
      headers: { Authorization: `Bearer ${jwt}` },
    });
    if (response.ok) {
      return await response.json();
    }
    lastError = new Error(`${base} -> ${response.status} ${await response.text()}`);
    // 401 en produccion es normal mientras la app no este publicada; 404 es
    // una compra de otro entorno. En ambos casos se prueba el siguiente.
    if (![400, 401, 404].includes(response.status)) break;
  }
  // 404 al final: la compra no existe en Apple (por ejemplo una compra de
  // prueba local de Xcode, que nunca llega a los servidores).
  if (/-> (400|404)/.test(String(lastError))) return { data: [] };
  throw lastError;
}

/** Busca, entre los grupos de suscripcion, la transaccion que coincide con
 * el originalTransactionId que mando el cliente. */
function findLastTransaction(
  statusInfo: { data?: { lastTransactions?: LastTransaction[] }[] },
  originalTransactionId: string,
): LastTransaction | null {
  for (const group of statusInfo.data ?? []) {
    for (const tx of group.lastTransactions ?? []) {
      const decoded = decodeJWSPayload(tx.signedTransactionInfo);
      if (decoded.originalTransactionId === originalTransactionId) return tx;
    }
  }
  return null;
}

/** Decodifica el payload base64url de una JWS (llega directo de Apple por
 * HTTPS, autenticado con nuestra llave). */
function decodeJWSPayload(jws: string): {
  productId: string;
  transactionId: string;
  originalTransactionId: string;
  expiresDate?: number;
  revocationDate?: number;
  gracePeriodExpiresDate?: number;
  bundleId?: string;
  appAccountToken?: string;
  environment?: string;
} {
  const [, payload] = jws.split(".");
  const json = atob(payload.replace(/-/g, "+").replace(/_/g, "/"));
  return JSON.parse(json);
}

/** Firma un JWT ES256 para autenticarse contra el App Store Server API. */
async function createAppleServerJWT(): Promise<string> {
  const header = { alg: "ES256", kid: APPLE_KEY_ID.trim(), typ: "JWT" };
  const now = Math.floor(Date.now() / 1000);
  const payload = {
    iss: APPLE_ISSUER_ID.trim(),
    iat: now,
    exp: now + 60 * 20,
    aud: "appstoreconnect-v1",
    bid: APPLE_BUNDLE_ID.trim(),
  };

  const encoder = new TextEncoder();
  const headerB64 = base64url(encoder.encode(JSON.stringify(header)));
  const payloadB64 = base64url(encoder.encode(JSON.stringify(payload)));
  const signingInput = `${headerB64}.${payloadB64}`;

  const key = await importApplePrivateKey(APPLE_PRIVATE_KEY);
  const signature = await crypto.subtle.sign(
    { name: "ECDSA", hash: "SHA-256" },
    key,
    encoder.encode(signingInput),
  );

  return `${signingInput}.${base64url(new Uint8Array(signature))}`;
}

async function importApplePrivateKey(pem: string): Promise<CryptoKey> {
  // El secret puede venir pegado con "\n" literales, comillas o espacios:
  // se queda solo con el base64 entre los encabezados.
  const pkcs8 = pem
    .replace(/\\n/g, "\n")
    .replace(/-----[A-Z ]+-----/g, "")
    .replace(/[^A-Za-z0-9+/=]/g, "");
  if (pkcs8.length < 100) throw new Error("APPLE_PRIVATE_KEY vacia o mal pegada");
  const binary = Uint8Array.from(atob(pkcs8), (c) => c.charCodeAt(0));

  return await crypto.subtle.importKey(
    "pkcs8",
    binary,
    { name: "ECDSA", namedCurve: "P-256" },
    false,
    ["sign"],
  );
}

function base64url(bytes: Uint8Array): string {
  let str = btoa(String.fromCharCode(...bytes));
  return str.replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}
