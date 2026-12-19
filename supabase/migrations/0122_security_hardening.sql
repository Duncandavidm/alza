-- 0122: endurecimiento de seguridad (auditoría completa, diciembre 2026).
--
-- 1. points_balances volvía a ser SECURITY DEFINER (perdió security_invoker
--    al recrearse): cualquiera con la llave pública podía leer los puntos
--    de todos los usuarios. Vuelve a respetar el RLS de points_ledger.
-- 2. Funciones de trigger expuestas como RPC: se quita EXECUTE.
-- 3. profiles: el usuario solo puede editar sus datos personales. Ya no
--    puede marcarse "correo verificado", "ingreso verificado", beneficios
--    desbloqueados, código de referido ni cuenta principal (esos pasan por
--    funciones del servidor).
-- 4. dgi_receipts: el RUC y la fecha salen del propio CUFE y la hora del
--    escaneo la pone el servidor; el usuario no puede inventar montos,
--    fechas ni enlazar movimientos ajenos.
-- 5. MFA real en el servidor: si la persona activó el código de 2 pasos,
--    sus datos solo se leen/escriben con una sesión que pasó ese código
--    (aal2). Antes solo lo pedía la app.
-- 6. Ruta del documento de ingresos: sin "..", solo <uid>/<uuid>.<ext>.
-- 7. Caja de comercios: bloqueo por comercio (no solo por IP) contra
--    adivinar el PIN, la sesión recordada exige comercio activo, y la
--    búsqueda ya no permite reconstruir teléfonos/correos por partes.
-- 8. business-logos: ya no se puede listar el bucket entero.

-- 1 ------------------------------------------------------------------------
alter view public.points_balances set (security_invoker = true);
revoke all on public.points_balances from anon;
grant select on public.points_balances to authenticated;

-- 2 ------------------------------------------------------------------------
revoke execute on function public.reward_items_apply_stock() from public, anon, authenticated;
revoke execute on function public.reward_redemptions_touch_stock() from public, anon, authenticated;
revoke execute on function public.trg_benefits_unlock_from_receipt() from public, anon, authenticated;
revoke execute on function public.trg_benefits_unlock_from_subscription() from public, anon, authenticated;

-- 3 ------------------------------------------------------------------------
revoke insert, update, delete on public.profiles from anon;
revoke update on public.profiles from authenticated;
grant update (
  full_name, has_variable_income, variable_income_notes, onboarding_completed_at,
  age, marital_status, dependents_count, occupation, risk_tolerance,
  short_term_goals, long_term_goals, dgi_scan_consent_at, gender,
  exclude_from_insights, phone, country, language
) on public.profiles to authenticated;

-- 4 ------------------------------------------------------------------------
create or replace function public.dgi_receipts_sanitize_insert()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_uid uuid := auth.uid();
begin
  -- Solo para inserciones de usuarios (las funciones del servidor usan la
  -- llave de servicio y no tienen auth.uid()).
  if v_uid is null then
    return new;
  end if;
  new.cufe := upper(btrim(coalesce(new.cufe, '')));
  if length(new.cufe) <> 66 or left(new.cufe, 2) <> 'FE' or substr(new.cufe, 26, 1) <> '-'
     or substr(new.cufe, 33, 8) !~ '^\d{8}$' then
    raise exception 'Factura no válida' using errcode = '22023';
  end if;
  new.user_id := v_uid;
  new.ruc := ltrim(substr(new.cufe, 6, 20), '0');
  begin
    new.fecha_factura := to_date(substr(new.cufe, 33, 8), 'YYYYMMDD');
  exception when others then
    raise exception 'Factura no válida' using errcode = '22023';
  end;
  new.scanned_at := now();
  new.status := 'pendiente';
  new.confirmed_amount := null;
  new.authorized_at := null;
  new.payment_method := null;
  new.dgi_checked_at := null;
  new.dgi_check_count := 0;
  if new.transaction_id is not null and not exists (
    select 1 from public.transactions t where t.id = new.transaction_id and t.user_id = v_uid
  ) then
    new.transaction_id := null;
  end if;
  return new;
end $$;
revoke execute on function public.dgi_receipts_sanitize_insert() from public, anon, authenticated;

drop trigger if exists dgi_receipts_sanitize_insert on public.dgi_receipts;
create trigger dgi_receipts_sanitize_insert
  before insert on public.dgi_receipts
  for each row execute function public.dgi_receipts_sanitize_insert();

-- 5 ------------------------------------------------------------------------
create or replace function public.mfa_ok()
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select coalesce(auth.jwt() ->> 'aal', 'aal1') = 'aal2'
      or auth.uid() is null
      or not exists (
        select 1 from auth.mfa_factors f
         where f.user_id = auth.uid() and f.status = 'verified'
      );
$$;
revoke execute on function public.mfa_ok() from public, anon;
grant execute on function public.mfa_ok() to authenticated;

create or replace function public.assert_mfa()
returns void
language plpgsql
stable
security definer
set search_path = ''
as $$
begin
  if not public.mfa_ok() then
    raise exception 'Confirma tu código de verificación en dos pasos' using errcode = '42501';
  end if;
end $$;
revoke execute on function public.assert_mfa() from public, anon;
grant execute on function public.assert_mfa() to authenticated;

-- Política restrictiva en cada tabla pública con RLS que tenga políticas
-- para usuarios: además de "es mío", exige el segundo paso si lo activó.
do $$
declare
  r record;
begin
  for r in
    select distinct c.relname
      from pg_class c
      join pg_namespace n on n.oid = c.relnamespace
      join pg_policy p on p.polrelid = c.oid
     where n.nspname = 'public' and c.relkind = 'r' and c.relrowsecurity
       and p.polpermissive
  loop
    execute format('drop policy if exists mfa_required on public.%I', r.relname);
    execute format(
      'create policy mfa_required on public.%I as restrictive for all to authenticated using ((select public.mfa_ok())) with check ((select public.mfa_ok()))',
      r.relname);
  end loop;
end $$;

-- Las funciones que mueven dinero, premios o la cuenta también lo exigen.
do $$
declare
  fn text;
  v_oid oid;
  v_def text;
begin
  foreach fn in array array[
    'redeem_reward', 'use_benefit', 'claim_welcome_mission', 'apply_referral_code',
    'finish_apple_link', 'start_apple_link', 'close_finance_account',
    'delete_finance_account', 'join_family_group', 'submit_income_verification',
    'set_primary_account'
  ] loop
    for v_oid in select oid from pg_proc where pronamespace = 'public'::regnamespace and proname = fn loop
      v_def := pg_get_functiondef(v_oid);
      if position('public.assert_mfa()' in v_def) = 0 then
        v_def := regexp_replace(v_def, '(\mbegin\M)', '\1' || E'\n  perform public.assert_mfa();', 'i');
        execute v_def;
      end if;
    end loop;
  end loop;
end $$;

-- 6 ------------------------------------------------------------------------
do $$
declare
  v_def text;
begin
  select pg_get_functiondef(oid) into v_def from pg_proc
   where pronamespace = 'public'::regnamespace and proname = 'submit_income_verification';
  if position('p_path !~' in v_def) = 0 then
    v_def := replace(v_def,
      'if split_part(p_path, ''/'', 1) <> v_user::text then',
      'if p_path is null or p_path !~ (''^'' || v_user::text || ''/[0-9A-Fa-f-]{36}\.(pdf|jpg|jpeg|png|heic)$'')
     or split_part(p_path, ''/'', 1) <> v_user::text then');
    execute v_def;
  end if;
end $$;

-- 7 ------------------------------------------------------------------------
alter table public.redeem_attempts add column if not exists merchant_id uuid;
create index if not exists redeem_attempts_merchant_fail_idx
  on public.redeem_attempts (merchant_id, created_at) where not success;

-- Bloqueo por comercio: 15 PIN fallidos en una hora congelan el ingreso a
-- la caja de ese comercio durante esa hora, venga de la IP que venga.
create or replace function public.merchant_pin_locked(p_merchant_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public, pg_temp
as $$
  select p_merchant_id is not null and (
    select count(*) from public.redeem_attempts
     where merchant_id = p_merchant_id and not success and created_at > now() - interval '1 hour'
  ) >= 15;
$$;
revoke execute on function public.merchant_pin_locked(uuid) from public, anon, authenticated;

create or replace function public.merchant_login(p_ruc text, p_pin text, p_ip_hash text)
returns jsonb
language plpgsql
security definer
set search_path to 'public', 'extensions', 'pg_temp'
as $function$
declare
  v_merchant public.partner_merchants;
  v_failures integer;
  v_match record;
begin
  select count(*) into v_failures from public.redeem_attempts
   where ip_hash = coalesce(p_ip_hash, 'desconocida') and not success and created_at > now() - interval '15 minutes';
  if v_failures >= 10 then
    return jsonb_build_object('ok', false, 'error', 'Demasiados intentos fallidos. Espera 15 minutos e intenta de nuevo.');
  end if;

  select * into v_merchant from public.partner_merchants
   where upper(regexp_replace(ruc, '\s', '', 'g')) = upper(regexp_replace(coalesce(p_ruc, ''), '\s', '', 'g'))
     and status = 'active';

  if public.merchant_pin_locked(v_merchant.id) then
    return jsonb_build_object('ok', false, 'error', 'Por seguridad, la caja de este comercio quedó bloqueada una hora por muchos intentos fallidos. Escríbenos si no fuiste tú.');
  end if;

  select * into v_match from public.redeem_pin_match(v_merchant.id, p_pin);
  if v_merchant.id is null or not coalesce(v_match.matched, false) then
    insert into public.redeem_attempts (ip_hash, code, success, merchant_id)
      values (coalesce(p_ip_hash, 'desconocida'), 'LOGIN', false, v_merchant.id);
    return jsonb_build_object('ok', false, 'error', 'RUC o PIN incorrecto.');
  end if;

  insert into public.redeem_attempts (ip_hash, code, success, merchant_id)
    values (coalesce(p_ip_hash, 'desconocida'), 'LOGIN', true, v_merchant.id);
  return jsonb_build_object('ok', true, 'merchant_id', v_merchant.id, 'merchant', v_merchant.name,
    'branch_id', v_match.branch_id,
    'branch', (select b.name from public.merchant_branches b where b.id = v_match.branch_id),
    'pin_set_at', v_merchant.redeem_pin_set_at);
end $function$;

-- merchant_redeem (código + PIN): mismo bloqueo por comercio.
do $$
declare
  v_def text;
begin
  select pg_get_functiondef(oid) into v_def from pg_proc
   where pronamespace = 'public'::regnamespace and proname = 'merchant_redeem';
  if position('merchant_pin_locked' in v_def) = 0 then
    v_def := replace(v_def,
      '  select * into v_match from public.redeem_pin_match(v_merchant.id, p_pin);',
      '  if public.merchant_pin_locked(v_merchant.id) then
    return jsonb_build_object(''ok'', false, ''error'', ''Por seguridad, la caja de este comercio quedó bloqueada una hora por muchos intentos fallidos.'');
  end if;
  select * into v_match from public.redeem_pin_match(v_merchant.id, p_pin);');
    v_def := replace(v_def,
      '    insert into public.redeem_attempts (ip_hash, code, success)
      values (coalesce(p_ip_hash, ''desconocida''), v_code, false);',
      '    insert into public.redeem_attempts (ip_hash, code, success, merchant_id)
      values (coalesce(p_ip_hash, ''desconocida''), v_code, false, v_merchant.id);');
    execute v_def;
  end if;
end $$;

-- Sesión recordada de la caja: el comercio tiene que seguir activo.
do $$
declare
  v_def text;
begin
  select pg_get_functiondef(oid) into v_def from pg_proc
   where pronamespace = 'public'::regnamespace and proname = 'merchant_redeem_session';
  if position('status = ''active''' in v_def) = 0 then
    v_def := replace(v_def,
      'select * into v_merchant from public.partner_merchants where id = p_merchant_id;',
      'select * into v_merchant from public.partner_merchants where id = p_merchant_id and status = ''active'';');
    execute v_def;
  end if;
end $$;

-- Búsqueda de la caja: teléfono y correo solo con coincidencia completa
-- (antes se podían adivinar dígito por dígito); nombre con comodines
-- escapados y al menos 3 letras.
create or replace function public.merchant_pending_redemptions(p_merchant_id uuid, p_query text default null::text)
returns jsonb
language sql
stable security definer
set search_path to 'public', 'auth', 'pg_temp'
as $function$
  with q as (
    select coalesce(trim(p_query), '') as raw,
           regexp_replace(coalesce(p_query, ''), '\D', '', 'g') as digits,
           replace(replace(replace(coalesce(trim(p_query), ''), '\', '\\'), '%', '\%'), '_', '\_') as esc
  )
  select coalesce(jsonb_agg(row_to_json(x) order by x.expires_at), '[]'::jsonb)
  from (
    select rr.code,
           ri.name as product,
           ri.photo_url,
           rr.source = 'regalo' as is_gift,
           rr.expires_at,
           trim(split_part(coalesce(nullif(p.full_name, ''), 'Cliente'), ' ', 1) || ' ' ||
                coalesce(left(nullif(split_part(p.full_name, ' ', 2), ''), 1) || '.', '')) as customer,
           case when p.phone is not null then '•••• ' || right(regexp_replace(p.phone, '\D', '', 'g'), 4) end as phone_hint
    from public.reward_redemptions rr
    cross join q
    join public.reward_items ri on ri.id = rr.reward_item_id
    left join public.profiles p on p.id = rr.user_id
    left join auth.users u on u.id = rr.user_id
    where rr.merchant_id = p_merchant_id
      and rr.status = 'emitido'
      and rr.expires_at >= now()
      and (
        q.raw = ''
        or (length(q.raw) >= 4 and rr.code ilike '%' || q.esc || '%')
        or (length(q.raw) >= 3 and p.full_name ilike '%' || q.esc || '%')
        or (length(q.digits) >= 8 and right(regexp_replace(coalesce(p.phone, ''), '\D', '', 'g'), length(q.digits)) = q.digits)
        or (position('@' in q.raw) > 0 and lower(u.email) = lower(q.raw))
      )
    order by rr.expires_at
    limit 30
  ) x;
$function$;
revoke execute on function public.merchant_pending_redemptions(uuid, text) from public, anon, authenticated;

-- 8 ------------------------------------------------------------------------
drop policy if exists business_logos_read_all on storage.objects;
create policy business_logos_read_own on storage.objects
  for select to authenticated
  using (bucket_id = 'business-logos' and (storage.foldername(name))[1] = (select auth.uid())::text);
