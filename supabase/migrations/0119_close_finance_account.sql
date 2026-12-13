-- 0119: cerrar una cuenta sin perder el historial (1.1.7).
--
-- «Eliminar esta cuenta» borraba la cuenta y sus movimientos (o los
-- pasaba a otra, cambiando el historial). Ahora la cuenta se CIERRA:
-- deja de verse en la app (iPhone, Android y versiones viejas, porque lo
-- hace la seguridad de la tabla), pero sus movimientos se quedan y los
-- resúmenes de meses pasados no cambian.
--
-- Antes de cerrar, la app pregunta a dónde pasa el dinero (transferencia
-- normal) y la razón. close_finance_account pasa a la cuenta elegida lo
-- que dependía de la cerrada (pagos e ingresos fijos, facturas, metas,
-- tarjetas de Wallet y la cuenta principal). Una tarjeta o un préstamo
-- solo se cierran sin deuda. delete_finance_account queda para la 1.1.6.

alter table public.accounts
  add column if not exists closed_at timestamptz,
  add column if not exists closed_reason text,
  add column if not exists closed_note text;

do $$ begin
  alter table public.accounts add constraint accounts_closed_reason_check
    check (closed_reason is null or closed_reason in ('unused', 'purpose_done', 'not_needed', 'other'));
exception when duplicate_object then null; end $$;

-- Las cerradas no se ven ni se cambian desde la app; se siguen pudiendo
-- crear y borrar las propias como antes.
drop policy if exists accounts_all_own on public.accounts;
drop policy if exists accounts_select_open on public.accounts;
drop policy if exists accounts_insert_own on public.accounts;
drop policy if exists accounts_update_open on public.accounts;
drop policy if exists accounts_delete_own on public.accounts;
create policy accounts_select_open on public.accounts for select
  using ((select auth.uid()) = user_id and closed_at is null);
create policy accounts_insert_own on public.accounts for insert
  with check ((select auth.uid()) = user_id and closed_at is null);
create policy accounts_update_open on public.accounts for update
  using ((select auth.uid()) = user_id and closed_at is null)
  with check ((select auth.uid()) = user_id);
create policy accounts_delete_own on public.accounts for delete
  using ((select auth.uid()) = user_id);

create or replace function public.close_finance_account(
  p_account_id uuid,
  p_move_to uuid,
  p_reason text,
  p_note text default null,
  p_clear_balance boolean default false
)
returns jsonb
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_uid uuid := auth.uid();
  v_account public.accounts%rowtype;
  v_primary_changed boolean := false;
begin
  if v_uid is null then
    raise exception 'No autorizado' using errcode = '42501';
  end if;
  select * into v_account from public.accounts
   where id = p_account_id and user_id = v_uid and closed_at is null;
  if not found then
    raise exception 'Cuenta no encontrada' using errcode = 'P0001';
  end if;
  if p_reason is null or p_reason not in ('unused', 'purpose_done', 'not_needed', 'other') then
    raise exception 'Elige por qué cierras la cuenta.' using errcode = 'P0001';
  end if;
  if p_move_to is null or p_move_to = p_account_id
     or not exists (select 1 from public.accounts
                     where id = p_move_to and user_id = v_uid and closed_at is null) then
    raise exception 'Elige otra cuenta tuya para lo que dependía de esta.' using errcode = 'P0001';
  end if;

  if v_account.balance <> 0 then
    if v_account.type in ('credit_card', 'loan') then
      raise exception 'Esta cuenta todavía tiene deuda. Págala antes de cerrarla.' using errcode = 'P0001';
    end if;
    if not p_clear_balance then
      raise exception 'Primero pasa el dinero a otra cuenta.' using errcode = 'P0001';
    end if;
    -- «Ya no tengo ese dinero»: queda en $0 sin anotarse como gasto.
    update public.accounts set balance = 0, updated_at = now() where id = p_account_id;
  end if;

  perform set_config('monavi.moving_account', 'on', true);
  update public.recurring_transactions set account_id = p_move_to
   where account_id = p_account_id and user_id = v_uid;
  update public.bills set account_id = p_move_to
   where account_id = p_account_id and user_id = v_uid;
  perform set_config('monavi.moving_account', 'off', true);
  update public.savings_goals set account_id = p_move_to
   where account_id = p_account_id and user_id = v_uid;
  update public.linked_cards set account_id = p_move_to
   where account_id = p_account_id;
  update public.profiles set primary_account_id = p_move_to
   where id = v_uid and primary_account_id = p_account_id;
  v_primary_changed := found;

  update public.accounts
     set closed_at = now(),
         closed_reason = p_reason,
         closed_note = nullif(left(btrim(coalesce(p_note, '')), 300), ''),
         available_on = null,
         updated_at = now()
   where id = p_account_id;

  return jsonb_build_object('primary_changed', v_primary_changed);
end $$;
revoke all on function public.close_finance_account(uuid, uuid, text, text, boolean) from public, anon;
grant execute on function public.close_finance_account(uuid, uuid, text, text, boolean) to authenticated;
