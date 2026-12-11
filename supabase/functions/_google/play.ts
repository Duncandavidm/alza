// Modulo comun de Google Play para las Edge Functions de MonAvi (se copia
// como play.ts dentro de verify-google-purchase y google-play-notifications
// al desplegar, igual que _ai/ai.ts).
//
// - Token de acceso OAuth con la cuenta de servicio (JWT RS256 firmado con la
//   clave del secreto GOOGLE_PLAY_SERVICE_ACCOUNT_JSON).
// - Estado real de una suscripcion: purchases.subscriptionsv2.get.
// - Confirmar (acknowledge) la compra: si no se confirma en 3 dias, Google
//   la reembolsa sola.
// - Guardar el estado en public.subscriptions sin pisar un Pro vigente de
//   otra tienda (Apple o Pro regalado).
//
// NOTA: no se pudo probar contra un runtime Deno real en este entorno.

import type { SupabaseClient } from "jsr:@supabase/supabase-js@2";

export const PACKAGE_NAME = "app.monavi";
export const PRODUCT_IDS = new Set(["app.monavi.sub.pro", "app.monavi.sub.pro.annual"]);

const API = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${PACKAGE_NAME}`;

export class PlayNotConfiguredError extends Error {}

/** Error de la API de Google con su codigo HTTP (404/410 = token invalido). */
export class PlayApiError extends Error {
  constructor(public status: number, message: string) {
    super(message);
  }
}

interface ServiceAccount {
  client_email: string;
  private_key: string;
  token_uri?: string;
}

let cachedToken: { value: string; expiresAt: number } | null = null;

function serviceAccount(): ServiceAccount {
  const raw = Deno.env.get("GOOGLE_PLAY_SERVICE_ACCOUNT_JSON");
  if (!raw) throw new PlayNotConfiguredError("Falta el secreto GOOGLE_PLAY_SERVICE_ACCOUNT_JSON");
  // Se acepta el JSON tal cual o en base64 (una sola linea, sin comillas: no
  // se corrompe al pegarlo en el panel de Supabase).
  let text = raw.trim();
  if (!text.startsWith("{") && /^[A-Za-z0-9+/=\s]+$/.test(text)) {
    try {
      text = new TextDecoder().decode(Uint8Array.from(atob(text.replace(/\s/g, "")), (c) => c.charCodeAt(0)));
    } catch {
      // sigue con el texto original
    }
  }
  try {
    const parsed = JSON.parse(text);
    if (typeof parsed?.client_email === "string" && typeof parsed?.private_key === "string") {
      return parsed as ServiceAccount;
    }
  } catch {
    // El pegado en el panel a veces altera el JSON (saltos de linea, comillas):
    // se rescatan los dos datos que hacen falta directo del texto.
  }
  const email = text.match(/[A-Za-z0-9._-]+@[A-Za-z0-9-]+\.iam\.gserviceaccount\.com/)?.[0];
  const key = text.match(/-----BEGIN PRIVATE KEY-----[\s\S]*?-----END PRIVATE KEY-----/)?.[0];
  if (email && key) return { client_email: email, private_key: key };
  // Diagnostico sin revelar el secreto.
  throw new PlayNotConfiguredError(
    `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON ilegible (largo ${raw.length}, correo ${email ? "si" : "no"}, ` +
      `llave ${text.includes("BEGIN PRIVATE KEY") ? "inicio" : "sin inicio"}/${text.includes("END PRIVATE KEY") ? "fin" : "sin fin"})`,
  );
}

function base64url(bytes: Uint8Array): string {
  let binary = "";
  for (const b of bytes) binary += String.fromCharCode(b);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

async function importPrivateKey(pem: string): Promise<CryptoKey> {
  const body = pem
    .replace(/\\n/g, "\n")
    .replace(/-----[A-Z ]+-----/g, "")
    .replace(/[^A-Za-z0-9+/=]/g, "");
  const der = Uint8Array.from(atob(body), (c) => c.charCodeAt(0));
  return await crypto.subtle.importKey(
    "pkcs8",
    der,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );
}

/** Token de acceso para la Google Play Android Developer API (cacheado ~55 min). */
export async function accessToken(): Promise<string> {
  if (cachedToken && cachedToken.expiresAt > Date.now() + 60_000) return cachedToken.value;
  const sa = serviceAccount();
  const tokenUri = sa.token_uri ?? "https://oauth2.googleapis.com/token";
  const now = Math.floor(Date.now() / 1000);
  const encoder = new TextEncoder();
  const header = base64url(encoder.encode(JSON.stringify({ alg: "RS256", typ: "JWT" })));
  const claims = base64url(encoder.encode(JSON.stringify({
    iss: sa.client_email,
    scope: "https://www.googleapis.com/auth/androidpublisher",
    aud: tokenUri,
    iat: now,
    exp: now + 3600,
  })));
  const key = await importPrivateKey(sa.private_key);
  const signature = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, encoder.encode(`${header}.${claims}`));
  const assertion = `${header}.${claims}.${base64url(new Uint8Array(signature))}`;

  const response = await fetch(tokenUri, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion }),
  });
  if (!response.ok) throw new Error(`Google OAuth ${response.status}: ${await response.text()}`);
  const data = await response.json();
  cachedToken = { value: data.access_token, expiresAt: Date.now() + Number(data.expires_in ?? 3600) * 1000 };
  return cachedToken.value;
}

export interface SubscriptionPurchaseV2 {
  subscriptionState?: string;
  acknowledgementState?: string;
  latestOrderId?: string;
  linkedPurchaseToken?: string;
  testPurchase?: Record<string, unknown>;
  externalAccountIdentifiers?: { obfuscatedExternalAccountId?: string };
  lineItems?: {
    productId?: string;
    expiryTime?: string;
    latestSuccessfulOrderId?: string;
    offerDetails?: { basePlanId?: string; offerId?: string };
    offerPhase?: { freeTrial?: unknown; introductoryPrice?: unknown; basePrice?: unknown };
  }[];
}

/** purchases.subscriptionsv2.get: el estado autoritativo de la suscripcion. */
export async function fetchSubscription(purchaseToken: string): Promise<SubscriptionPurchaseV2> {
  const token = await accessToken();
  const response = await fetch(`${API}/purchases/subscriptionsv2/tokens/${encodeURIComponent(purchaseToken)}`, {
    headers: { Authorization: `Bearer ${token}` },
  });
  if (!response.ok) throw new PlayApiError(response.status, `subscriptionsv2.get ${response.status}: ${await response.text()}`);
  return await response.json();
}

/** Confirma la compra (si sigue pendiente de confirmar). */
export async function acknowledgeIfNeeded(
  purchase: SubscriptionPurchaseV2,
  productId: string,
  purchaseToken: string,
): Promise<void> {
  if (purchase.acknowledgementState !== "ACKNOWLEDGEMENT_STATE_PENDING") return;
  const token = await accessToken();
  const response = await fetch(
    `${API}/purchases/subscriptions/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(purchaseToken)}:acknowledge`,
    { method: "POST", headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" }, body: "{}" },
  );
  // 400 "already acknowledged" no es un error para nosotros.
  if (!response.ok && response.status !== 400) {
    throw new PlayApiError(response.status, `acknowledge ${response.status}: ${await response.text()}`);
  }
}

export interface MappedSubscription {
  productId: string;
  /** null = no se guarda nada (pago pendiente o sin linea de producto). */
  status: "active" | "in_grace_period" | "expired" | "revoked" | null;
  expiresAt: string | null;
  isTrial: boolean;
  orderId: string | null;
  accountId: string | null;
}

/** Estados de subscriptionsv2 → estados de public.subscriptions. */
export function mapSubscription(purchase: SubscriptionPurchaseV2, now = Date.now()): MappedSubscription {
  const items = (purchase.lineItems ?? []).filter((i) => i.productId && PRODUCT_IDS.has(i.productId));
  // La linea que vence mas tarde es la vigente.
  const item = items.sort((a, b) => Date.parse(b.expiryTime ?? "") - Date.parse(a.expiryTime ?? ""))[0];
  const expiresAt = item?.expiryTime ? new Date(item.expiryTime).toISOString() : null;
  const stillPaid = expiresAt !== null && Date.parse(expiresAt) > now;

  let status: MappedSubscription["status"];
  switch (purchase.subscriptionState) {
    case "SUBSCRIPTION_STATE_ACTIVE":
      status = "active";
      break;
    case "SUBSCRIPTION_STATE_IN_GRACE_PERIOD":
      status = "in_grace_period";
      break;
    // Cancelada: sigue con Pro hasta que se acabe lo que ya pago.
    case "SUBSCRIPTION_STATE_CANCELED":
      status = stillPaid ? "active" : "expired";
      break;
    case "SUBSCRIPTION_STATE_ON_HOLD":
    case "SUBSCRIPTION_STATE_PAUSED":
    case "SUBSCRIPTION_STATE_EXPIRED":
      status = "expired";
      break;
    default:
      // PENDING / PENDING_PURCHASE_CANCELED / desconocido: sin Pro y sin escribir.
      status = null;
  }
  if (!item) status = null;

  const offerId = item?.offerDetails?.offerId ?? "";
  const isTrial = item?.offerPhase?.freeTrial !== undefined && item?.offerPhase?.freeTrial !== null
    ? true
    : /trial|prueba|gratis/i.test(offerId) && status === "active";

  return {
    productId: item?.productId ?? "",
    status,
    expiresAt,
    isTrial,
    orderId: item?.latestSuccessfulOrderId ?? purchase.latestOrderId ?? null,
    accountId: purchase.externalAccountIdentifiers?.obfuscatedExternalAccountId ?? null,
  };
}

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
export const isUuid = (value: unknown): value is string => typeof value === "string" && UUID.test(value);

const isEntitled = (status: string | null | undefined, expiresAt: string | null | undefined) =>
  (status === "active" || status === "in_grace_period") && (!expiresAt || Date.parse(expiresAt) > Date.now());

/**
 * Guarda la suscripcion de Google del usuario. No pisa un Pro vigente que
 * venga de otra compra (Apple, Pro regalado u otro token de Google) con un
 * estado sin acceso: una suscripcion de Google vencida no le quita a nadie el
 * Pro que tiene por otro lado.
 *
 * Devuelve false si no escribio nada por esa regla.
 */
export async function saveGoogleSubscription(
  supabase: SupabaseClient,
  userId: string,
  purchaseToken: string,
  linkedPurchaseToken: string | undefined,
  mapped: MappedSubscription,
  statusOverride?: "revoked",
): Promise<boolean> {
  const status = statusOverride ?? mapped.status;
  if (!status) return false;

  const { data: existing, error: readError } = await supabase
    .from("subscriptions")
    .select("status, expires_at, google_purchase_token")
    .eq("user_id", userId)
    .maybeSingle();
  if (readError) throw readError;

  const sameChain = existing?.google_purchase_token === purchaseToken ||
    (linkedPurchaseToken !== undefined && existing?.google_purchase_token === linkedPurchaseToken);
  if (!isEntitled(status, mapped.expiresAt) && existing && !sameChain && isEntitled(existing.status, existing.expires_at)) {
    return false;
  }

  const { error } = await supabase.from("subscriptions").upsert({
    user_id: userId,
    product_id: mapped.productId || "app.monavi.sub.pro",
    status,
    expires_at: status === "revoked" ? new Date().toISOString() : mapped.expiresAt,
    is_trial: status === "revoked" ? false : mapped.isTrial,
    platform: "google",
    google_purchase_token: purchaseToken,
    google_order_id: mapped.orderId,
    // La fila ya no es de Apple: sin esto el trigger de 0102 podria moverla.
    apple_transaction_id: null,
    apple_original_transaction_id: null,
  });
  if (error) throw error;
  return true;
}
