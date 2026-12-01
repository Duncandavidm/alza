-- 1.1.2: se quita «Finanzas en pareja» (0106) por completo.
-- Nadie la usaba (0 parejas, 0 cuentas y 0 presupuestos compartidos).
-- Cada quien vuelve a ver solo lo suyo: se borran los permisos extra, las
-- funciones, las columnas household_id y las tablas.

-- Cuenta principal: solo cuentas propias.
create or replace function public.set_primary_account(p_account_id uuid)
returns void
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_user uuid := auth.uid();
begin
  if v_user is null then
    raise exception 'Sin sesión';
  end if;
  if p_account_id is not null and not exists (
    select 1 from public.accounts a where a.id = p_account_id and a.user_id = v_user
  ) then
    raise exception 'Cuenta no válida';
  end if;
  update public.profiles set primary_account_id = p_account_id where id = v_user;
end;
$$;

-- Permisos para ver o mover lo de la pareja.
drop policy if exists transactions_select_shared on public.transactions;
drop policy if exists accounts_select_shared on public.accounts;
drop policy if exists accounts_update_shared on public.accounts;
drop policy if exists budgets_select_shared on public.budgets;

drop trigger if exists accounts_guard_owner on public.accounts;
drop function if exists public.accounts_guard_owner();

drop function if exists public.household_overview();
drop function if exists public.set_budget_shared(uuid, boolean);
drop function if exists public.set_account_shared(uuid, boolean);
drop function if exists public.leave_household();
drop function if exists public.join_household(text, text);
drop function if exists public.create_household(text);
drop function if exists public.new_household_code();
drop function if exists public.is_shared_account(uuid);

drop index if exists public.accounts_household_idx;
drop index if exists public.budgets_household_idx;
alter table public.accounts drop column if exists household_id;
alter table public.budgets drop column if exists household_id;

drop table if exists public.household_members;
drop table if exists public.households;
drop function if exists public.my_household_id();
