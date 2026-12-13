// Push por APNs para apple-notifications (copia corta de
// verify-dgi-receipt/apns.ts: solo el envio a una persona). Usa los mismos
// secrets APNS_KEY_ID, APNS_TEAM_ID, APNS_PRIVATE_KEY y APNS_BUNDLE_ID;
// si faltan, no envia nada y la funcion sigue normal.

import type { SupabaseClient } from "jsr:@supabase/supabase-js@2";

const APNS_KEY_ID = Deno.env.get("APNS_KEY_ID");
const APNS_TEAM_ID = Deno.env.get("APNS_TEAM_ID");
const APNS_PRIVATE_KEY = Deno.env.get("APNS_PRIVATE_KEY");
const APNS_BUNDLE_ID = Deno.env.get("APNS_BUNDLE_ID") ?? "app.monavi";

export interface PushMessage {
  title: string;
  body: string;
  data?: Record<string, unknown>;
  en?: { title: string; body: string };
}

function base64Url(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function base64UrlJson(value: unknown): string {
  return base64Url(new TextEncoder().encode(JSON.stringify(value)));
}

async function providerToken(): Promise<string> {
  const pem = (APNS_PRIVATE_KEY ?? "")
    .replace(/-----BEGIN [^-]+-----/g, "")
    .replace(/-----END [^-]+-----/g, "")
    .replace(/\s+/g, "");
  const der = Uint8Array.from(atob(pem), (char) => char.charCodeAt(0));
  const key = await crypto.subtle.importKey("pkcs8", der, { name: "ECDSA", namedCurve: "P-256" }, false, ["sign"]);
  const signingInput = `${base64UrlJson({ alg: "ES256", kid: APNS_KEY_ID })}.${
    base64UrlJson({ iss: APNS_TEAM_ID, iat: Math.floor(Date.now() / 1000) })
  }`;
  const signature = new Uint8Array(
    await crypto.subtle.sign({ name: "ECDSA", hash: "SHA-256" }, key, new TextEncoder().encode(signingInput)),
  );
  return `${signingInput}.${base64Url(signature)}`;
}

/// Envia `message` a todos los iPhone de la persona, en su idioma. Nunca
/// lanza: un fallo de push no debe tumbar la actualizacion de la suscripcion.
export async function sendPushToUser(
  supabase: SupabaseClient,
  userId: string,
  message: PushMessage,
): Promise<{ sent: number; failed: number }> {
  if (!(APNS_KEY_ID && APNS_TEAM_ID && APNS_PRIVATE_KEY)) return { sent: 0, failed: 0 };

  const { data: tokens, error } = await supabase
    .from("device_push_tokens")
    .select("token, environment")
    .eq("user_id", userId);
  if (error || !tokens || tokens.length === 0) return { sent: 0, failed: 0 };

  let jwt: string;
  try {
    jwt = await providerToken();
  } catch (signError) {
    console.error("APNs: no se pudo firmar el token", String(signError));
    return { sent: 0, failed: tokens.length };
  }

  const { data: profile } = await supabase.from("profiles").select("language").eq("id", userId).maybeSingle();
  const english = message.en && (profile as { language?: string } | null)?.language === "en";
  const text = english && message.en ? message.en : message;
  const payload = JSON.stringify({
    aps: {
      alert: { title: text.title, body: text.body },
      sound: "monavi-alert.wav",
      "thread-id": "monavi-puntos",
      "interruption-level": "active",
    },
    ...(message.data ?? {}),
  });

  let sent = 0;
  let failed = 0;
  for (const row of tokens as { token: string; environment: string }[]) {
    const host = row.environment === "production" ? "https://api.push.apple.com" : "https://api.sandbox.push.apple.com";
    try {
      const response = await fetch(`${host}/3/device/${row.token}`, {
        method: "POST",
        headers: {
          authorization: `bearer ${jwt}`,
          "apns-topic": APNS_BUNDLE_ID,
          "apns-push-type": "alert",
          "apns-priority": "10",
          "content-type": "application/json",
        },
        body: payload,
      });
      if (response.ok) {
        sent++;
        continue;
      }
      failed++;
      const reason = await response.text();
      if (response.status === 410 || reason.includes("BadDeviceToken") || reason.includes("Unregistered")) {
        await supabase.from("device_push_tokens").delete().eq("token", row.token);
      } else {
        console.error("APNs rechazo el envio", response.status, reason);
      }
    } catch (networkError) {
      failed++;
      console.error("APNs: error de red", String(networkError));
    }
  }
  return { sent, failed };
}
