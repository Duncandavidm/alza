-- 0120: «Tu plan en 4 pasos» > Salir de deudas (1.1.7).
--
-- debt_plans: el plan que la persona eligió (estrategia, cuánto paga de
-- más al mes, lo que paga en total al mes y las deudas como estaban al
-- empezar), para comparar mes a mes si va adelantada o atrasada. Uno por
-- persona; elegir otro lo reemplaza. month_balances guarda lo que debía al
-- final de cada mes ({"2027-01": 5543.10}), lo escribe la app al abrir el
-- plan y al registrar un pago.
--
-- debt_payments: cada pago de deuda que se registra en la app (botón de
-- pago, voz, consejo de ingreso extra). Llena la columna «Pagaste» de la
-- tabla de seguimiento. Los movimientos de dinero siguen en transactions.

create table if not exists public.debt_plans (
  user_id uuid primary key references auth.users (id) on delete cascade,
  strategy text not null check (strategy in ('snowball', 'avalanche', 'hybrid')),
  extra numeric(14, 2) not null default 0 check (extra >= 0),
  monthly_budget numeric(14, 2) not null check (monthly_budget >= 0),
  started_on date not null,
  start_debts jsonb not null default '[]'::jsonb,
  month_balances jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

alter table public.debt_plans enable row level security;
drop policy if exists debt_plans_own on public.debt_plans;
create policy debt_plans_own on public.debt_plans
  for all to authenticated
  using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);

create table if not exists public.debt_payments (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  debt_id uuid references public.debts (id) on delete set null,
  amount numeric(14, 2) not null check (amount > 0),
  paid_on date not null default current_date,
  created_at timestamptz not null default now()
);

create index if not exists debt_payments_user_paid_idx on public.debt_payments (user_id, paid_on);
create index if not exists debt_payments_debt_idx on public.debt_payments (debt_id);

alter table public.debt_payments enable row level security;
drop policy if exists debt_payments_select_own on public.debt_payments;
drop policy if exists debt_payments_insert_own on public.debt_payments;
drop policy if exists debt_payments_delete_own on public.debt_payments;
create policy debt_payments_select_own on public.debt_payments
  for select to authenticated
  using ((select auth.uid()) = user_id);
-- Solo pagos a deudas propias.
create policy debt_payments_insert_own on public.debt_payments
  for insert to authenticated
  with check (
    (select auth.uid()) = user_id
    and (debt_id is null or exists (
      select 1 from public.debts d where d.id = debt_id and d.user_id = (select auth.uid())
    ))
  );
create policy debt_payments_delete_own on public.debt_payments
  for delete to authenticated
  using ((select auth.uid()) = user_id);

-- «Reiniciar cuenta» (0113) también borra el plan y sus pagos.
do $$
declare
  v_def text;
begin
  v_def := pg_get_functiondef('public.admin_reset_account(uuid)'::regprocedure);
  if position('debt_plans' in v_def) = 0 then
    v_def := replace(
      v_def,
      'delete from public.debts where user_id = p_user_id;',
      'delete from public.debt_payments where user_id = p_user_id;
  delete from public.debt_plans where user_id = p_user_id;
  delete from public.debts where user_id = p_user_id;'
    );
    execute v_def;
  end if;
end $$;
