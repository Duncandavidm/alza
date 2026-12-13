-- 0118: «Ocultar mi correo» de Apple sin perder la cuenta.
--
-- Apple siempre manda el mismo usuario para el mismo Apple ID, así que
-- quien entra con Apple vuelve a su cuenta aunque oculte el correo. El
-- problema es quien ya tenía cuenta con su correo y contraseña y luego
-- entra con Apple ocultando el correo: Supabase no puede saber que es la
-- misma persona y le crea una cuenta nueva vacía.
--
-- Flujo (1.1.7): la app ve el correo @privaterelay.appleid.com en una
-- cuenta recién creada y pregunta «¿Ya tenías cuenta?».
--   1. Con la sesión de Apple, start_apple_link() da un boleto de un uso.
--   2. La persona escribe su correo y entra con el código de 6 dígitos
--      (la sesión pasa a su cuenta de siempre, amr = otp).
--   3. Con esa sesión, finish_apple_link(boleto) pasa el inicio de sesión
--      de Apple a su cuenta y borra la cuenta nueva vacía.
-- Desde ahí, entre con Apple o con su correo, siempre llega a la misma.

create table if not exists public.apple_link_tickets (
  token_hash text primary key,
  apple_user_id uuid not null references auth.users (id) on delete cascade,
  created_at timestamptz not null default now()
);
alter table public.apple_link_tickets enable row level security;
-- Sin políticas: solo las dos funciones de abajo la tocan.
revoke all on public.apple_link_tickets from anon, authenticated;

-- Cuenta que se puede unir: entró solo con Apple, con correo oculto, y no
-- tiene movimientos ni facturas propias.
create or replace function public.apple_link_is_empty_hidden_account(p_user uuid)
returns boolean
language sql
stable
security definer
set search_path = public, pg_temp
as $$
  select exists (
      select 1 from auth.users u
       where u.id = p_user
         and lower(u.email) like '%@privaterelay.appleid.com'
    )
    and not exists (select 1 from auth.identities i where i.user_id = p_user and i.provider <> 'apple')
    and not exists (select 1 from public.transactions t where t.user_id = p_user)
    and not exists (select 1 from public.dgi_receipts d where d.user_id = p_user)
    and not exists (select 1 from public.card_transactions c where c.user_id = p_user);
$$;
revoke all on function public.apple_link_is_empty_hidden_account(uuid) from public, anon, authenticated;

create or replace function public.start_apple_link()
returns text
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_user uuid := auth.uid();
  v_token text;
begin
  if v_user is null then
    raise exception 'No autorizado' using errcode = '28000';
  end if;
  if not public.apple_link_is_empty_hidden_account(v_user) then
    raise exception 'Esta cuenta no se puede unir' using errcode = 'P0001';
  end if;
  delete from public.apple_link_tickets
   where apple_user_id = v_user or created_at < now() - interval '1 day';
  v_token := replace(gen_random_uuid()::text || gen_random_uuid()::text, '-', '');
  insert into public.apple_link_tickets (token_hash, apple_user_id)
  values (encode(sha256(convert_to(v_token, 'UTF8')), 'hex'), v_user);
  return v_token;
end $$;
revoke all on function public.start_apple_link() from public, anon;
grant execute on function public.start_apple_link() to authenticated;

create or replace function public.finish_apple_link(p_ticket text)
returns boolean
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_user uuid := auth.uid();
  v_apple uuid;
begin
  if v_user is null then
    raise exception 'No autorizado' using errcode = '28000';
  end if;
  -- Solo justo después de entrar con el código del correo.
  if not jsonb_path_exists(coalesce(auth.jwt() -> 'amr', '[]'::jsonb),
       '$[*] ? (@.method == "otp" || @.method == "magiclink")') then
    raise exception 'Verifica el código que enviamos a tu correo' using errcode = 'P0001';
  end if;

  delete from public.apple_link_tickets
   where token_hash = encode(sha256(convert_to(coalesce(p_ticket, ''), 'UTF8')), 'hex')
     and created_at > now() - interval '30 minutes'
  returning apple_user_id into v_apple;
  if v_apple is null then
    raise exception 'El enlace venció. Vuelve a entrar con Apple.' using errcode = 'P0001';
  end if;
  if v_apple = v_user then
    return true;
  end if;
  if not public.apple_link_is_empty_hidden_account(v_apple) then
    raise exception 'Esta cuenta no se puede unir' using errcode = 'P0001';
  end if;
  -- Su cuenta ya tiene otro Apple ID: no se mezclan.
  if exists (select 1 from auth.identities where user_id = v_user and provider = 'apple') then
    raise exception 'Tu cuenta ya tiene otro Apple ID' using errcode = 'P0001';
  end if;

  -- Si pagó el plan desde la cuenta nueva, el plan se va con él.
  if not exists (select 1 from public.subscriptions where user_id = v_user) then
    update public.subscriptions set user_id = v_user where user_id = v_apple;
  end if;

  update auth.identities set user_id = v_user, updated_at = now()
   where user_id = v_apple and provider = 'apple';
  update auth.users
     set raw_app_meta_data = jsonb_set(
           coalesce(raw_app_meta_data, '{}'::jsonb), '{providers}',
           (select coalesce(jsonb_agg(distinct p), '[]'::jsonb) from (
              select jsonb_array_elements_text(coalesce(raw_app_meta_data -> 'providers', '[]'::jsonb)) p
              union select 'apple') s)),
         updated_at = now()
   where id = v_user;

  -- La cuenta nueva quedó vacía: se borra (sus sesiones y datos se van con ella).
  delete from auth.users where id = v_apple;
  return true;
end $$;
revoke all on function public.finish_apple_link(text) from public, anon;
grant execute on function public.finish_apple_link(text) to authenticated;
