// Edge Function: engagement-pushes
//
// Avisos que hacen volver (migracion 0105), con x-admin-secret (verify_jwt: false):
//  - {mode: "welcome"} todos los dias: dias 1, 3 y 7 despues del onboarding.
//  - {mode: "weekly"} los domingos: «Tu semana» (gastado, categoria top, cashback).
// Cada aviso se manda una sola vez (engagement_push_log) y en el idioma de
// la persona (profiles.language).

import { createClient } from "jsr:@supabase/supabase-js@2";
import { sendPushToUser } from "./apns.ts";

const SUPABASE_URL = Deno.env.get("SUPABASE_URL")!;
const SERVICE_ROLE_KEY = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const ADMIN_JOB_SECRET = Deno.env.get("ADMIN_JOB_SECRET")!;

type Supabase = ReturnType<typeof createClient>;

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
}

/// Montos en la moneda del pais: "$12.40" (Panama) o "$ 50.000" (Colombia).
export function money(amount: number, country: string): string {
  if (country === "CO") {
    return "$ " + Math.round(amount).toLocaleString("es-CO", { maximumFractionDigits: 0 });
  }
  return "$" + amount.toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

/// El cashback siempre es en centavos de dolar.
const cashback = (cents: number) => "$" + (cents / 100).toFixed(2);

const CATEGORY_EN: Record<string, string> = {
  Ingreso: "Income", Vivienda: "Housing", Comida: "Food", Supermercado: "Groceries", Servicios: "Utilities",
  Transporte: "Transport", Compras: "Shopping", Ropa: "Clothing", Salir: "Going out", Entretenimiento: "Entertainment",
  Suscripciones: "Subscriptions", Salud: "Health", "Educación": "Education", Mascotas: "Pets", Regalos: "Gifts",
  Viajes: "Travel", Ahorro: "Savings", Proveedores: "Suppliers", Transferencias: "Transfers", Otro: "Other",
};
const category = (name: string | null, en: boolean) => (name ? (en ? CATEGORY_EN[name] ?? name : name) : null);

type Message = { title: string; body: string; data: Record<string, unknown> };

type WelcomeRow = {
  user_id: string; day: number; language: string; country: string;
  logged_total: number; logged_count: number; top_category: string | null;
  balance_cents: number; next_item: string | null; next_merchant: string | null; next_cost: number | null;
};

export function welcomeMessage(row: WelcomeRow): Message {
  const en = row.language === "en";
  const total = money(Number(row.logged_total), row.country);
  const top = category(row.top_category, en);
  if (row.day === 1) {
    if (row.logged_count > 0) {
      return en
        ? { title: "Great start! 💪", body: `You've already logged ${total} in ${row.logged_count} entries. Keep going and you'll see where your money goes.`, data: { screen: "home" } }
        : { title: "¡Buen comienzo! 💪", body: `Ya llevas ${total} anotados en ${row.logged_count} movimientos. Sigue así y verás en qué se te va el dinero.`, data: { screen: "home" } };
    }
    return en
      ? { title: "Your first expense is waiting ✍️", body: "Logging it takes 5 seconds: say it out loud or tap +.", data: { screen: "home" } }
      : { title: "Tu primer gasto te espera ✍️", body: "Anotarlo toma 5 segundos: dilo con tu voz o toca el +.", data: { screen: "home" } };
  }
  if (row.day === 3) {
    if (row.next_item && row.next_merchant && row.next_cost) {
      const gap = cashback(row.next_cost - row.balance_cents);
      return en
        ? { title: `Only ${gap} to go 🔓`, body: `to unlock ${row.next_item} at ${row.next_merchant}. Scan your receipts to get there faster.`, data: { screen: "rewards" } }
        : { title: `Te faltan ${gap} 🔓`, body: `para desbloquear ${row.next_item} en ${row.next_merchant}. Escanea tus facturas y llega más rápido.`, data: { screen: "rewards" } };
    }
    return en
      ? { title: "Have you scanned your receipts? 🧾", body: "Every receipt earns you cashback to use at partner stores.", data: { screen: "home" } }
      : { title: "¿Ya escaneaste tus facturas? 🧾", body: "Cada factura te da cashback para usar en comercios aliados.", data: { screen: "home" } };
  }
  // Dia 7
  if (row.logged_count > 0) {
    return en
      ? { title: "Your first week 🎉", body: `You logged ${total}${top ? `; you spend the most on ${top}` : ""}. You're doing great!`, data: { screen: "home" } }
      : { title: "Tu primera semana 🎉", body: `Anotaste ${total}${top ? `; donde más gastas: ${top}` : ""}. ¡Vas muy bien!`, data: { screen: "home" } };
  }
  return en
    ? { title: "Pick it back up today 🎯", body: "Log an expense and complete your welcome mission to earn your reward.", data: { screen: "home" } }
    : { title: "Retoma hoy 🎯", body: "Anota un gasto y completa tu misión de bienvenida para ganar tu premio.", data: { screen: "home" } };
}

type WeeklyRow = {
  user_id: string; language: string; country: string;
  spent: number; top_category: string | null; top_amount: number | null; cashback_cents: number;
};

export function weeklyMessage(row: WeeklyRow): Message {
  const en = row.language === "en";
  const spent = money(Number(row.spent), row.country);
  const top = category(row.top_category, en);
  const topText = top && row.top_amount ? (en ? ` · Most on ${top} (${money(Number(row.top_amount), row.country)})` : ` · Más en ${top} (${money(Number(row.top_amount), row.country)})`) : "";
  const cbText = row.cashback_cents > 0 ? (en ? ` · You earned ${cashback(row.cashback_cents)} in cashback` : ` · Ganaste ${cashback(row.cashback_cents)} de cashback`) : "";
  return en
    ? { title: "Your week in MonAvi 📊", body: `You spent ${spent}${topText}${cbText}.`, data: { screen: "home" } }
    : { title: "Tu semana en MonAvi 📊", body: `Gastaste ${spent}${topText}${cbText}.`, data: { screen: "home" } };
}

async function send(supabase: Supabase, userId: string, kind: string, message: Message): Promise<number> {
  // Primero el registro: si dos corridas se cruzan, solo una manda el aviso.
  const { error } = await supabase.from("engagement_push_log").insert({ user_id: userId, kind });
  if (error) return 0;
  const result = await sendPushToUser(supabase, userId, { ...message, threadId: "monavi-avisos" });
  return result.sent;
}

Deno.serve(async (req) => {
  if (req.headers.get("x-admin-secret") !== ADMIN_JOB_SECRET) return json({ error: "No autorizado" }, 401);
  const supabase = createClient(SUPABASE_URL, SERVICE_ROLE_KEY);
  try {
    const { data: enabled } = await supabase.from("app_config").select("value").eq("key", "engagement_pushes_enabled").maybeSingle();
    if (enabled?.value === false) return json({ skipped: "engagement_pushes_enabled en false" });

    let body: { mode?: string } = {};
    try { body = await req.json(); } catch { /* sin body */ }

    if (body.mode === "weekly") {
      const { data, error } = await supabase.rpc("engagement_weekly_summaries");
      if (error) throw error;
      const week = new Intl.DateTimeFormat("en-CA", { timeZone: "America/Panama" }).format(new Date());
      const kind = "week-" + isoWeek(week);
      let sent = 0;
      for (const row of (data ?? []) as WeeklyRow[]) sent += await send(supabase, row.user_id, kind, weeklyMessage(row));
      return json({ mode: "weekly", candidates: (data ?? []).length, sent });
    }

    const { data, error } = await supabase.rpc("engagement_welcome_candidates");
    if (error) throw error;
    let sent = 0;
    for (const row of (data ?? []) as WelcomeRow[]) sent += await send(supabase, row.user_id, "welcome-day" + row.day, welcomeMessage(row));
    return json({ mode: "welcome", candidates: (data ?? []).length, sent });
  } catch (error) {
    console.error(error);
    return json({ error: String(error) }, 500);
  }
});

/// "2026-11-29" -> "2026-48" (semana ISO, igual que to_char(..., 'IYYY-IW')).
export function isoWeek(dateText: string): string {
  const [y, m, d] = dateText.split("-").map(Number);
  const date = new Date(Date.UTC(y, m - 1, d));
  const day = date.getUTCDay() || 7;
  date.setUTCDate(date.getUTCDate() + 4 - day);
  const yearStart = new Date(Date.UTC(date.getUTCFullYear(), 0, 1));
  const week = Math.ceil(((date.getTime() - yearStart.getTime()) / 86_400_000 + 1) / 7);
  return `${date.getUTCFullYear()}-${String(week).padStart(2, "0")}`;
}
