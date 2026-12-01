-- 1.1.2: cuenta principal.
--
-- Cada persona marca una cuenta como principal (la que más usa). La app la
-- usa por defecto al anotar por voz, en «Anotar rápido», en Tocar atrás y
-- Atajos, en los avisos del banco y como «¿de dónde salió el dinero?» al
-- pagar una tarjeta. Se guarda en el perfil (y no en la cuenta) para que en
-- Finanzas en pareja cada uno tenga la suya, aunque sea una cuenta
-- compartida. Si la cuenta se borra, queda sin principal.

alter table public.profiles
  add column if not exists primary_account_id uuid references public.accounts (id) on delete set null;

create or replace function public.set_primary_account(p_account_id uuid)
returns void
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_user uuid := auth.uid();
begin
  if v_user is null then
    raise exception 'Sin sesión';
  end if;
  if p_account_id is not null and not exists (
    select 1 from public.accounts a
     where a.id = p_account_id
       and (a.user_id = v_user or public.is_shared_account(a.id))
  ) then
    raise exception 'Cuenta no válida';
  end if;
  update public.profiles set primary_account_id = p_account_id where id = v_user;
end;
$$;

revoke execute on function public.set_primary_account(uuid) from public, anon;
grant execute on function public.set_primary_account(uuid) to authenticated;
