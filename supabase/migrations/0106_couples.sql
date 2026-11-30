-- 1.1.0: Finanzas en pareja.
-- Una pareja (household) de hasta 2 personas que se une con un código de
-- invitación. Cada quien decide qué cuentas y presupuestos comparte:
--  - cuentas compartidas: las dos personas las ven, ven sus movimientos y
--    pueden anotar en ellas (el saldo se mueve para ambos);
--  - presupuestos compartidos: los dos los ven y cuentan los gastos de
--    ambos en las cuentas compartidas.
-- Nadie puede quedarse con la cuenta del otro ni borrarla: dueño = user_id.

create table if not exists public.households (
  id uuid primary key default gen_random_uuid(),
  created_by uuid not null references auth.users(id) on delete cascade,
  invite_code text not null unique check (invite_code ~ '^[A-Z0-9]{6}$'),
  created_at timestamptz not null default now()
);

create table if not exists public.household_members (
  household_id uuid not null references public.households(id) on delete cascade,
  user_id uuid not null unique references auth.users(id) on delete cascade,
  display_name text check (display_name is null or char_length(display_name) <= 40),
  joined_at timestamptz not null default now(),
  primary key (household_id, user_id)
);

alter table public.accounts add column if not exists household_id uuid references public.households(id) on delete set null;
alter table public.budgets add column if not exists household_id uuid references public.households(id) on delete set null;
create index if not exists accounts_household_idx on public.accounts (household_id) where household_id is not null;
create index if not exists budgets_household_idx on public.budgets (household_id) where household_id is not null;

alter table public.households enable row level security;
alter table public.household_members enable row level security;

-- La pareja de quien llama (null si no tiene).
create or replace function public.my_household_id()
returns uuid
language sql stable security definer set search_path = public, pg_temp as $$
  select household_id from public.household_members where user_id = auth.uid();
$$;
revoke execute on function public.my_household_id() from public, anon;
grant execute on function public.my_household_id() to authenticated;

-- ¿La cuenta está compartida con la pareja de quien llama?
create or replace function public.is_shared_account(p_account_id uuid)
returns boolean
language sql stable security definer set search_path = public, pg_temp as $$
  select exists (
    select 1 from public.accounts a
     where a.id = p_account_id
       and a.household_id is not null
       and a.household_id = (select household_id from public.household_members where user_id = auth.uid())
  );
$$;
revoke execute on function public.is_shared_account(uuid) from public, anon;
grant execute on function public.is_shared_account(uuid) to authenticated;

-- Lectura de la pareja.
drop policy if exists households_select_member on public.households;
create policy households_select_member on public.households
  for select using (id = public.my_household_id());
drop policy if exists household_members_select_member on public.household_members;
create policy household_members_select_member on public.household_members
  for select using (household_id = public.my_household_id());

-- Cuentas compartidas: verlas y moverles el saldo (anotar movimientos).
drop policy if exists accounts_select_shared on public.accounts;
create policy accounts_select_shared on public.accounts
  for select using (household_id is not null and household_id = public.my_household_id());
drop policy if exists accounts_update_shared on public.accounts;
create policy accounts_update_shared on public.accounts
  for update using (household_id is not null and household_id = public.my_household_id())
  with check (household_id is not null and household_id = public.my_household_id());

-- La pareja no puede cambiar el dueño ni dejar de compartir una cuenta ajena.
create or replace function public.accounts_guard_owner()
returns trigger
language plpgsql set search_path = public, pg_temp as $$
begin
  if coalesce(auth.role(), '') in ('authenticated', 'anon') and old.user_id is distinct from auth.uid()
     and (new.user_id is distinct from old.user_id or new.household_id is distinct from old.household_id) then
    raise exception 'Solo el dueño de la cuenta puede cambiar esto.' using errcode = 'P0001';
  end if;
  return new;
end $$;
drop trigger if exists accounts_guard_owner on public.accounts;
create trigger accounts_guard_owner before update on public.accounts
  for each row execute function public.accounts_guard_owner();

-- Movimientos de cuentas compartidas: verlos y anotar nuevos (cada quien
-- edita o borra solo los suyos, con la regla de siempre).
drop policy if exists transactions_select_shared on public.transactions;
create policy transactions_select_shared on public.transactions
  for select using (public.is_shared_account(account_id));

-- Presupuestos compartidos: verlos.
drop policy if exists budgets_select_shared on public.budgets;
create policy budgets_select_shared on public.budgets
  for select using (household_id is not null and household_id = public.my_household_id());

-- Código de 6 letras/números sin los que se confunden (0/O, 1/I).
create or replace function public.new_household_code()
returns text
language plpgsql volatile set search_path = public, pg_temp as $$
declare
  alphabet constant text := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  code text;
begin
  loop
    code := '';
    for i in 1..6 loop
      code := code || substr(alphabet, 1 + floor(random() * length(alphabet))::int, 1);
    end loop;
    exit when not exists (select 1 from public.households where invite_code = code);
  end loop;
  return code;
end $$;
revoke execute on function public.new_household_code() from public, anon, authenticated;

-- Crear la pareja (queda con quien la crea y su código para invitar).
create or replace function public.create_household(p_display_name text default null)
returns jsonb
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_uid uuid := auth.uid();
  v_household public.households;
begin
  if v_uid is null then raise exception 'No autorizado'; end if;
  if exists (select 1 from public.household_members where user_id = v_uid) then
    return jsonb_build_object('ok', false, 'error', 'Ya estás en una pareja.');
  end if;
  insert into public.households (created_by, invite_code) values (v_uid, public.new_household_code())
  returning * into v_household;
  insert into public.household_members (household_id, user_id, display_name)
  values (v_household.id, v_uid, nullif(left(trim(coalesce(p_display_name, '')), 40), ''));
  return jsonb_build_object('ok', true, 'household_id', v_household.id, 'invite_code', v_household.invite_code);
end $$;
revoke execute on function public.create_household(text) from public, anon;
grant execute on function public.create_household(text) to authenticated;

-- Unirse con el código (máximo 2 personas).
create or replace function public.join_household(p_code text, p_display_name text default null)
returns jsonb
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_uid uuid := auth.uid();
  v_household public.households;
begin
  if v_uid is null then raise exception 'No autorizado'; end if;
  if exists (select 1 from public.household_members where user_id = v_uid) then
    return jsonb_build_object('ok', false, 'error', 'Ya estás en una pareja.');
  end if;
  select * into v_household from public.households where invite_code = upper(trim(coalesce(p_code, ''))) for update;
  if v_household.id is null then
    return jsonb_build_object('ok', false, 'error', 'Ese código no existe. Revísalo con tu pareja.');
  end if;
  if (select count(*) from public.household_members where household_id = v_household.id) >= 2 then
    return jsonb_build_object('ok', false, 'error', 'Esa pareja ya está completa.');
  end if;
  insert into public.household_members (household_id, user_id, display_name)
  values (v_household.id, v_uid, nullif(left(trim(coalesce(p_display_name, '')), 40), ''));
  return jsonb_build_object('ok', true, 'household_id', v_household.id);
end $$;
revoke execute on function public.join_household(text, text) from public, anon;
grant execute on function public.join_household(text, text) to authenticated;

-- Salir: lo propio deja de compartirse al instante.
create or replace function public.leave_household()
returns jsonb
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_uid uuid := auth.uid();
  v_household uuid;
begin
  if v_uid is null then raise exception 'No autorizado'; end if;
  select household_id into v_household from public.household_members where user_id = v_uid;
  if v_household is null then return jsonb_build_object('ok', true); end if;
  update public.accounts set household_id = null where user_id = v_uid and household_id = v_household;
  update public.budgets set household_id = null where user_id = v_uid and household_id = v_household;
  delete from public.household_members where user_id = v_uid;
  if not exists (select 1 from public.household_members where household_id = v_household) then
    delete from public.households where id = v_household;
  end if;
  return jsonb_build_object('ok', true);
end $$;
revoke execute on function public.leave_household() from public, anon;
grant execute on function public.leave_household() to authenticated;

-- Compartir o dejar de compartir una cuenta o un presupuesto propio.
create or replace function public.set_account_shared(p_account_id uuid, p_shared boolean)
returns void
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_household uuid := public.my_household_id();
begin
  if auth.uid() is null then raise exception 'No autorizado'; end if;
  if p_shared and v_household is null then raise exception 'Primero crea o únete a una pareja.'; end if;
  update public.accounts set household_id = case when p_shared then v_household else null end
   where id = p_account_id and user_id = auth.uid();
  if not found then raise exception 'Solo puedes compartir tus propias cuentas.'; end if;
end $$;
revoke execute on function public.set_account_shared(uuid, boolean) from public, anon;
grant execute on function public.set_account_shared(uuid, boolean) to authenticated;

create or replace function public.set_budget_shared(p_budget_id uuid, p_shared boolean)
returns void
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_household uuid := public.my_household_id();
begin
  if auth.uid() is null then raise exception 'No autorizado'; end if;
  if p_shared and v_household is null then raise exception 'Primero crea o únete a una pareja.'; end if;
  update public.budgets set household_id = case when p_shared then v_household else null end
   where id = p_budget_id and user_id = auth.uid();
  if not found then raise exception 'Solo puedes compartir tus propios presupuestos.'; end if;
end $$;
revoke execute on function public.set_budget_shared(uuid, boolean) from public, anon;
grant execute on function public.set_budget_shared(uuid, boolean) to authenticated;

-- Resumen para la pantalla «Finanzas en pareja».
create or replace function public.household_overview()
returns jsonb
language sql stable security definer set search_path = public, pg_temp as $$
  select case when h.id is null then jsonb_build_object('in_household', false)
  else jsonb_build_object(
    'in_household', true,
    'household_id', h.id,
    'invite_code', h.invite_code,
    'members', (select coalesce(jsonb_agg(jsonb_build_object(
                  'user_id', m.user_id,
                  'name', coalesce(m.display_name, split_part(coalesce(p.full_name, ''), ' ', 1)),
                  'is_me', m.user_id = auth.uid()) order by m.joined_at), '[]'::jsonb)
                from public.household_members m left join public.profiles p on p.id = m.user_id
               where m.household_id = h.id)
  ) end
  from (select 1) one
  left join public.households h on h.id = public.my_household_id();
$$;
revoke execute on function public.household_overview() from public, anon;
grant execute on function public.household_overview() to authenticated;
