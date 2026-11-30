import { supabaseAdmin } from "@/lib/supabase-admin";
import ActionForm from "@/components/ActionForm";
import { updateWelcomeMission } from "@/app/(protected)/cupones/welcome-actions";

type Item = { id: string; name: string; partner_merchants: { name: string; status: string } | null };

/// Misión de bienvenida: anotar 3 gastos, escanear la primera factura y
/// crear un presupuesto. Aquí se elige el premio (un cupón o cashback).
export default async function WelcomeMissionSettings() {
  const supabase = supabaseAdmin();
  const [{ data: config }, { data: items }, { data: claims }] = await Promise.all([
    supabase
      .from("app_config")
      .select("key, value")
      .in("key", ["welcome_mission_enabled", "welcome_mission_reward_item_id", "welcome_mission_cashback_cents", "welcome_mission_expires_days"])
      .returns<{ key: string; value: unknown }[]>(),
    supabase
      .from("reward_items")
      .select("id, name, partner_merchants(name, status)")
      .order("created_at", { ascending: false })
      .limit(200)
      .returns<Item[]>(),
    supabase.from("welcome_mission_claims").select("kind").returns<{ kind: string }[]>(),
  ]);

  const value = (key: string) => config?.find((row) => row.key === key)?.value;
  const enabled = value("welcome_mission_enabled") !== false;
  const itemId = typeof value("welcome_mission_reward_item_id") === "string" ? (value("welcome_mission_reward_item_id") as string) : "";
  const cashback = (Number(value("welcome_mission_cashback_cents") ?? 50) / 100).toFixed(2);
  const days = Number(value("welcome_mission_expires_days") ?? 30);
  const activeItems = (items ?? []).filter((item) => item.partner_merchants?.status === "active");
  const coupons = (claims ?? []).filter((claim) => claim.kind === "cupon").length;
  const cashbacks = (claims ?? []).length - coupons;

  return (
    <div className="card">
      <h3>Misión de bienvenida</h3>
      <p className="text-dim">
        Las cuentas nuevas (primeros 30 días) ven en Hoy 3 tareas: anotar 3 gastos, escanear su primera factura y crear un presupuesto. Al
        completarlas reciben este premio una sola vez. Entregados: {coupons} cupones y {cashbacks} de cashback.
      </p>
      <ActionForm action={updateWelcomeMission} className="grid-form" submitLabel="Guardar">
        <div className="field">
          <label>Premio</label>
          <select name="reward_item_id" defaultValue={itemId}>
            <option value="">Cashback de bienvenida (sin cupón)</option>
            {activeItems.map((item) => (
              <option key={item.id} value={item.id}>
                {item.name} · {item.partner_merchants?.name}
              </option>
            ))}
          </select>
        </div>
        <div className="field">
          <label>Cashback si no hay cupón (US$)</label>
          <input type="number" name="cashback" min={0} max={20} step={0.01} defaultValue={cashback} inputMode="decimal" />
        </div>
        <div className="field">
          <label>Días para usar el cupón</label>
          <input type="number" name="expires_days" min={1} max={365} step={1} defaultValue={days} />
        </div>
        <div className="field">
          <label>
            <input type="checkbox" name="enabled" defaultChecked={enabled} /> Misión activa
          </label>
        </div>
      </ActionForm>
    </div>
  );
}
