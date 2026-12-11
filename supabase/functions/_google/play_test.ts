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
