"use server";

import { revalidatePath } from "next/cache";
import { requireAdminSession } from "@/lib/admin-session";
import { supabaseAdmin } from "@/lib/supabase-admin";
import { text } from "@/lib/validation";
import type { ActionState } from "@/components/ActionForm";

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/// Misión de bienvenida (0104): qué premio recibe quien la completa.
export async function updateWelcomeMission(_prev: ActionState, formData: FormData): Promise<ActionState> {
  await requireAdminSession();
  const enabled = formData.get("enabled") === "on";
  const itemId = text(formData, "reward_item_id", 40);
  const cashback = Number(text(formData, "cashback", 10).replace("$", "").replace(",", "."));
  const days = Number(text(formData, "expires_days", 4));

  if (itemId && !UUID.test(itemId)) return { error: "Elige un cupón de la lista." };
  if (!Number.isFinite(cashback) || cashback < 0 || cashback > 20) {
    return { error: "El cashback de bienvenida debe ser un monto entre 0 y 20, por ejemplo 0.50." };
  }
  if (!Number.isInteger(days) || days < 1 || days > 365) return { error: "Los días para usar el cupón van de 1 a 365." };

  const now = new Date().toISOString();
  const supabase = supabaseAdmin();
  const { error } = await supabase.from("app_config").upsert(
    [
      { key: "welcome_mission_enabled", value: enabled, updated_at: now },
      { key: "welcome_mission_cashback_cents", value: Math.round(cashback * 100), updated_at: now },
      { key: "welcome_mission_expires_days", value: days, updated_at: now },
    ],
    { onConflict: "key" }
  );
  if (error) return { error: error.message };

  const item = itemId
    ? await supabase.from("app_config").upsert({ key: "welcome_mission_reward_item_id", value: itemId, updated_at: now }, { onConflict: "key" })
    : await supabase.from("app_config").delete().eq("key", "welcome_mission_reward_item_id");
  if (item.error) return { error: item.error.message };

  revalidatePath("/cupones");
  return { message: "Listo: la misión de bienvenida ya usa este premio." };
}
