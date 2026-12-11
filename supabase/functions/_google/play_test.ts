// deno test supabase/functions/_google/play_test.ts
import { assertEquals } from "jsr:@std/assert@1";
import { isUuid, mapSubscription } from "./play.ts";

const NOW = Date.parse("2026-12-11T12:00:00Z");
const line = (expiryTime: string, extra: Record<string, unknown> = {}) => ({
  productId: "app.monavi.sub.pro.annual",
  expiryTime,
  latestSuccessfulOrderId: "GPA.1",
  ...extra,
});

Deno.test("activa con prueba gratis", () => {
  const m = mapSubscription({
    subscriptionState: "SUBSCRIPTION_STATE_ACTIVE",
    externalAccountIdentifiers: { obfuscatedExternalAccountId: "u1" },
    lineItems: [line("2026-12-25T12:00:00Z", { offerPhase: { freeTrial: {} }, offerDetails: { basePlanId: "anual", offerId: "prueba-gratis" } })],
  }, NOW);
  assertEquals(m.status, "active");
  assertEquals(m.isTrial, true);
  assertEquals(m.productId, "app.monavi.sub.pro.annual");
  assertEquals(m.accountId, "u1");
  assertEquals(m.expiresAt, "2026-12-25T12:00:00.000Z");
});

Deno.test("cancelada pero pagada sigue activa; vencida no", () => {
  assertEquals(mapSubscription({ subscriptionState: "SUBSCRIPTION_STATE_CANCELED", lineItems: [line("2026-12-20T00:00:00Z")] }, NOW).status, "active");
  assertEquals(mapSubscription({ subscriptionState: "SUBSCRIPTION_STATE_CANCELED", lineItems: [line("2026-12-01T00:00:00Z")] }, NOW).status, "expired");
});

Deno.test("gracia, suspension y pendiente", () => {
  assertEquals(mapSubscription({ subscriptionState: "SUBSCRIPTION_STATE_IN_GRACE_PERIOD", lineItems: [line("2026-12-12T00:00:00Z")] }, NOW).status, "in_grace_period");
  assertEquals(mapSubscription({ subscriptionState: "SUBSCRIPTION_STATE_ON_HOLD", lineItems: [line("2026-12-01T00:00:00Z")] }, NOW).status, "expired");
  assertEquals(mapSubscription({ subscriptionState: "SUBSCRIPTION_STATE_PENDING", lineItems: [line("2026-12-20T00:00:00Z")] }, NOW).status, null);
});

Deno.test("ignora productos que no son MonAvi Pro", () => {
  const m = mapSubscription({ subscriptionState: "SUBSCRIPTION_STATE_ACTIVE", lineItems: [{ productId: "otro", expiryTime: "2027-01-01T00:00:00Z" }] }, NOW);
  assertEquals(m.status, null);
});

Deno.test("isUuid", () => {
  assertEquals(isUuid("6f1c0a2e-1b2c-4d3e-8f90-123456789abc"), true);
  assertEquals(isUuid("u1"), false);
});

Deno.test("rescata correo y llave de un JSON mal pegado", async () => {
  const kp = await crypto.subtle.generateKey(
    { name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" },
    true,
    ["sign"],
  );
  const der = new Uint8Array(await crypto.subtle.exportKey("pkcs8", kp.privateKey));
  const b64 = btoa(String.fromCharCode(...der)).match(/.{1,64}/g)!.join("\\n");
  // Comillas tipograficas y sin comas: JSON.parse falla.
  const broken = `{ “type”: "service_account" "client_email": "a-b@monavi-play.iam.gserviceaccount.com", "private_key": "-----BEGIN PRIVATE KEY-----\\n${b64}\\n-----END PRIVATE KEY-----\\n" }`;
  Deno.env.set("GOOGLE_PLAY_SERVICE_ACCOUNT_JSON", broken);
  const sent: string[] = [];
  const realFetch = globalThis.fetch;
  globalThis.fetch = (async (_u: string, init: RequestInit) => {
    sent.push(String(init.body));
    return new Response(JSON.stringify({ access_token: "ok", expires_in: 3600 }));
  }) as typeof fetch;
  try {
    const { accessToken } = await import("./play.ts");
    assertEquals(await accessToken(), "ok");
    const assertion = new URLSearchParams(sent[0]).get("assertion")!;
    const claims = JSON.parse(atob(assertion.split(".")[1].replace(/-/g, "+").replace(/_/g, "/")));
    assertEquals(claims.iss, "a-b@monavi-play.iam.gserviceaccount.com");
  } finally {
    globalThis.fetch = realFetch;
  }
});

Deno.test("acepta el JSON en base64", async () => {
  const kp = await crypto.subtle.generateKey(
    { name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" },
    true,
    ["sign"],
  );
  const der = new Uint8Array(await crypto.subtle.exportKey("pkcs8", kp.privateKey));
  const pem = `-----BEGIN PRIVATE KEY-----\n${btoa(String.fromCharCode(...der)).match(/.{1,64}/g)!.join("\n")}\n-----END PRIVATE KEY-----\n`;
  const json = JSON.stringify({ type: "service_account", client_email: "b64@monavi-play.iam.gserviceaccount.com", private_key: pem }, null, 2);
  const b64 = btoa(json).match(/.{1,76}/g)!.join("\n"); // como lo da `base64` en la terminal
  Deno.env.set("GOOGLE_PLAY_SERVICE_ACCOUNT_JSON", b64);
  const sent: string[] = [];
  const realFetch = globalThis.fetch;
  globalThis.fetch = (async (_u: string, init: RequestInit) => {
    sent.push(String(init.body));
    return new Response(JSON.stringify({ access_token: "ok2", expires_in: 1 }));
  }) as typeof fetch;
  try {
    const { accessToken } = await import("./play.ts?b64");
    assertEquals(await accessToken(), "ok2");
    const claims = JSON.parse(atob(new URLSearchParams(sent[0]).get("assertion")!.split(".")[1].replace(/-/g, "+").replace(/_/g, "/")));
    assertEquals(claims.iss, "b64@monavi-play.iam.gserviceaccount.com");
  } finally {
    globalThis.fetch = realFetch;
  }
});
