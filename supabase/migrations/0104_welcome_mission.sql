-- 1.1.0: Misión de bienvenida. Tarjeta en Hoy con 3 tareas:
--   1) anotar 3 gastos, 2) escanear la primera factura, 3) crear un presupuesto.
-- Al completarlas, el servidor verifica y entrega una sola vez:
--   - el cupón elegido en el panel (app_config.welcome_mission_reward_item_id), o
--   - si no hay cupón configurado (o su comercio no está activo), cashback de
--     bienvenida (app_config.welcome_mission_cashback_cents, 50 = $0.50).

create table if not exists public.welcome_mission_claims (
  user_id uuid primary key references auth.users(id) on delete cascade,
  kind text not null check (kind in ('cupon', 'cashback')),
  redemption_id uuid references public.reward_redemptions(id) on delete set null,
  cashback_cents integer,
  claimed_at timestamptz not null default now()
);
alter table public.welcome_mission_claims enable row level security;
drop policy if exists welcome_mission_claims_select_own on public.welcome_mission_claims;
create policy welcome_mission_claims_select_own on public.welcome_mission_claims
  for select using (user_id = auth.uid());

insert into public.app_config (key, value) values
  ('welcome_mission_enabled', 'true'::jsonb),
  ('welcome_mission_days', '30'::jsonb),
  ('welcome_mission_cashback_cents', '50'::jsonb),
  ('welcome_mission_expires_days', '30'::jsonb)
on conflict (key) do nothing;

-- Solo para cuentas nuevas (creadas en los últimos welcome_mission_days días).
create or replace function public.welcome_mission_eligible(p_uid uuid)
returns boolean
language sql stable security definer set search_path = public, pg_temp as $$
  select exists(
    select 1 from auth.users u
     where u.id = p_uid
       and u.created_at > now() - make_interval(days => coalesce((select (value::text)::int from public.app_config where key = 'welcome_mission_days'), 30))
  );
$$;
revoke execute on function public.welcome_mission_eligible(uuid) from public, anon, authenticated;

-- Progreso de la misión de la persona que llama.
create or replace function public.welcome_mission_status()
returns jsonb
language plpgsql stable security definer set search_path = public, pg_temp as $$
declare
  v_uid uuid := auth.uid();
  v_expenses integer;
  v_invoice boolean;
  v_budget boolean;
  v_claim public.welcome_mission_claims;
  v_item public.reward_items;
  v_merchant public.partner_merchants;
  v_reward text;
begin
  if v_uid is null then raise exception 'No autorizado'; end if;
  select count(*) into v_expenses from public.transactions
   where user_id = v_uid and amount < 0 and movement_type = 'gasto';
  select exists(select 1 from public.dgi_receipts where user_id = v_uid) into v_invoice;
  select exists(select 1 from public.budgets where user_id = v_uid) into v_budget;
  select * into v_claim from public.welcome_mission_claims where user_id = v_uid;

  select * into v_item from public.reward_items
   where id = nullif(trim(both '"' from coalesce((select value::text from public.app_config where key = 'welcome_mission_reward_item_id'), '')), '')::uuid;
  if v_item.id is not null then
    select * into v_merchant from public.partner_merchants where id = v_item.merchant_id and status = 'active';
  end if;
  if v_merchant.id is not null then
    v_reward := v_item.name || ' en ' || v_merchant.name;
  end if;

  return jsonb_build_object(
    'enabled', coalesce((select value = 'true'::jsonb from public.app_config where key = 'welcome_mission_enabled'), true)
               and (v_claim.user_id is not null or public.welcome_mission_eligible(v_uid)),
    'expenses', least(v_expenses, 3),
    'invoice', v_invoice,
    'budget', v_budget,
    'claimed', v_claim.user_id is not null,
    'reward', v_reward,
    'cashback_cents', coalesce((select (value::text)::int from public.app_config where key = 'welcome_mission_cashback_cents'), 50)
  );
end $$;
revoke execute on function public.welcome_mission_status() from public, anon;
grant execute on function public.welcome_mission_status() to authenticated;

-- Cobra el premio si las 3 tareas están cumplidas (una sola vez).
create or replace function public.claim_welcome_mission()
returns jsonb
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_uid uuid := auth.uid();
  v_item public.reward_items;
  v_merchant public.partner_merchants;
  v_days integer;
  v_cents integer;
  v_redemption uuid;
begin
  if v_uid is null then raise exception 'No autorizado'; end if;
  if coalesce((select value = 'false'::jsonb from public.app_config where key = 'welcome_mission_enabled'), false) then
    return jsonb_build_object('ok', false, 'error', 'La misión de bienvenida no está activa.');
  end if;
  -- Un intento a la vez por persona.
  if not public.welcome_mission_eligible(v_uid) then
    return jsonb_build_object('ok', false, 'error', 'La misión de bienvenida es para cuentas nuevas.');
  end if;
  perform pg_advisory_xact_lock(hashtext('welcome_mission:' || v_uid::text));
  if exists(select 1 from public.welcome_mission_claims where user_id = v_uid) then
    return jsonb_build_object('ok', false, 'error', 'Ya recibiste tu premio de bienvenida.');
  end if;
  if (select count(*) from public.transactions where user_id = v_uid and amount < 0 and movement_type = 'gasto') < 3
     or not exists(select 1 from public.dgi_receipts where user_id = v_uid)
     or not exists(select 1 from public.budgets where user_id = v_uid) then
    return jsonb_build_object('ok', false, 'error', 'Todavía te faltan tareas de la misión.');
  end if;

  select * into v_item from public.reward_items
   where id = nullif(trim(both '"' from coalesce((select value::text from public.app_config where key = 'welcome_mission_reward_item_id'), '')), '')::uuid;
  if v_item.id is not null then
    select * into v_merchant from public.partner_merchants where id = v_item.merchant_id and status = 'active';
  end if;

  if v_merchant.id is not null then
    v_days := coalesce((select (value::text)::int from public.app_config where key = 'welcome_mission_expires_days'), 30);
    insert into public.reward_redemptions (user_id, reward_item_id, merchant_id, points_cost, code, status,
        expires_at, currency, source, gift_message)
    values (v_uid, v_item.id, v_item.merchant_id, greatest(v_item.points_cost, 0), public.new_redemption_code(), 'emitido',
        now() + make_interval(days => v_days), coalesce(v_merchant.reward_currency, 'cashback'), 'regalo',
        'Cupón de bienvenida por completar tu misión en MonAvi')
    returning id into v_redemption;
    insert into public.welcome_mission_claims (user_id, kind, redemption_id) values (v_uid, 'cupon', v_redemption);
    return jsonb_build_object('ok', true, 'kind', 'cupon', 'reward', v_item.name, 'merchant', v_merchant.name,
                              'redemption_id', v_redemption);
  end if;

  v_cents := coalesce((select (value::text)::int from public.app_config where key = 'welcome_mission_cashback_cents'), 50);
  insert into public.points_ledger (user_id, source, external_ref, points, status, metadata)
  values (v_uid, 'bono', 'bienvenida:' || v_uid, v_cents, 'confirmado', jsonb_build_object('name', 'Misión de bienvenida'))
  on conflict (source, external_ref) do nothing;
  insert into public.welcome_mission_claims (user_id, kind, cashback_cents) values (v_uid, 'cashback', v_cents);
  return jsonb_build_object('ok', true, 'kind', 'cashback', 'cashback_cents', v_cents);
end $$;
revoke execute on function public.claim_welcome_mission() from public, anon;
grant execute on function public.claim_welcome_mission() to authenticated;
