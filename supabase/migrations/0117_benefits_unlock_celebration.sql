-- Beneficios en comercios aliados: se desbloquean con las dos cosas,
-- plan pagado (no la prueba gratis) y al menos una factura escaneada.
--
-- profiles guarda cuándo pasó (benefits_unlocked_at), por qué
-- (benefits_unlock_via: 'receipt' = escaneó con el plan pagado, 'plan' =
-- empezó el plan pagado ya con factura, 'existing' = ya los tenía antes de
-- 1.1.7), si la app ya lo celebró (benefits_celebrated_at) y si ya se le
-- avisó por push (benefits_unlock_push_at, lo marca apple-notifications).
--
-- my_benefits() sigue devolviendo 'unlocked' como antes (factura
-- escaneada) para las versiones viejas de la app, y suma 'active',
-- 'needs_paid_plan', 'trial_ends_at', 'celebrate' y 'unlock_via' para 1.1.7.

alter table public.profiles
  add column if not exists benefits_unlocked_at timestamptz,
  add column if not exists benefits_unlock_via text,
  add column if not exists benefits_celebrated_at timestamptz,
  add column if not exists benefits_unlock_push_at timestamptz;

create or replace function public.has_paid_plan(p_user uuid)
returns boolean
language sql stable security definer set search_path = public, pg_temp as $$
  select exists (
    select 1 from public.subscriptions
     where user_id = p_user and status in ('active', 'in_grace_period') and not coalesce(is_trial, false)
  );
$$;
revoke all on function public.has_paid_plan(uuid) from public, anon, authenticated;

create or replace function public.benefits_active(p_user uuid)
returns boolean
language sql stable security definer set search_path = public, pg_temp as $$
  select coalesce(public.has_scanned_receipt(p_user), false) and public.has_paid_plan(p_user);
$$;
revoke all on function public.benefits_active(uuid) from public, anon, authenticated;

-- Marca el desbloqueo la primera vez que se cumplen las dos cosas.
create or replace function public.sync_benefits_unlock(p_user uuid, p_via text)
returns void
language plpgsql volatile security definer set search_path = public, pg_temp as $$
begin
  if p_user is null then return; end if;
  if public.benefits_active(p_user) then
    update public.profiles
       set benefits_unlocked_at = now(), benefits_unlock_via = p_via
     where id = p_user and benefits_unlocked_at is null;
  end if;
end;
$$;
revoke all on function public.sync_benefits_unlock(uuid, text) from public, anon, authenticated;

create or replace function public.trg_benefits_unlock_from_subscription()
returns trigger
language plpgsql security definer set search_path = public, pg_temp as $$
begin
  begin
    perform public.sync_benefits_unlock(new.user_id, 'plan');
  exception when others then
    raise warning 'sync_benefits_unlock (suscripción): %', sqlerrm;
  end;
  return new;
end;
$$;

create or replace function public.trg_benefits_unlock_from_receipt()
returns trigger
language plpgsql security definer set search_path = public, pg_temp as $$
begin
  begin
    perform public.sync_benefits_unlock(new.user_id, 'receipt');
  exception when others then
    raise warning 'sync_benefits_unlock (factura): %', sqlerrm;
  end;
  return new;
end;
$$;

drop trigger if exists benefits_unlock_subscription on public.subscriptions;
create trigger benefits_unlock_subscription
  after insert or update of status, is_trial on public.subscriptions
  for each row execute function public.trg_benefits_unlock_from_subscription();

drop trigger if exists benefits_unlock_receipt on public.dgi_receipts;
create trigger benefits_unlock_receipt
  after insert or update of status on public.dgi_receipts
  for each row execute function public.trg_benefits_unlock_from_receipt();

-- Quien ya los tenía: se marca sin push; la app 1.1.7 lo celebra una vez.
update public.profiles
   set benefits_unlocked_at = now(), benefits_unlock_via = 'existing'
 where benefits_unlocked_at is null and public.benefits_active(id);

-- La app ya mostró la celebración (una sola vez, en cualquier teléfono).
create or replace function public.mark_benefits_celebrated()
returns void
language sql volatile security definer set search_path = public, pg_temp as $$
  update public.profiles
     set benefits_celebrated_at = coalesce(benefits_celebrated_at, now())
   where id = auth.uid();
$$;
revoke all on function public.mark_benefits_celebrated() from public, anon;
grant execute on function public.mark_benefits_celebrated() to authenticated;

-- apple-notifications: true una sola vez si hay que avisar por push (ya
-- desbloqueó, la app no lo ha celebrado y no se le ha avisado).
create or replace function public.claim_benefits_unlock_push(p_user uuid)
returns boolean
language plpgsql volatile security definer set search_path = public, pg_temp as $$
declare
  v_claimed boolean;
begin
  update public.profiles
     set benefits_unlock_push_at = now()
   where id = p_user
     and benefits_unlocked_at is not null
     and benefits_celebrated_at is null
     and benefits_unlock_push_at is null
     and public.benefits_active(p_user)
  returning true into v_claimed;
  return coalesce(v_claimed, false);
end;
$$;
revoke all on function public.claim_benefits_unlock_push(uuid) from public, anon, authenticated;

create or replace function public.my_benefits()
returns jsonb
language sql
stable
security definer
set search_path = public, pg_temp
as $function$
  select jsonb_build_object(
    'unlocked', coalesce(public.has_scanned_receipt(auth.uid()), false),
    'active', public.benefits_active(auth.uid()),
    'needs_paid_plan', coalesce(public.has_scanned_receipt(auth.uid()), false) and not public.has_paid_plan(auth.uid()),
    'trial_ends_at', (select s.expires_at from public.subscriptions s
                       where s.user_id = auth.uid() and s.is_trial and s.status in ('active', 'in_grace_period')
                       order by s.expires_at desc nulls last limit 1),
    'celebrate', coalesce((select p.benefits_unlocked_at is not null and p.benefits_celebrated_at is null
                             from public.profiles p where p.id = auth.uid()), false)
                 and public.benefits_active(auth.uid()),
    'unlock_via', (select p.benefits_unlock_via from public.profiles p where p.id = auth.uid()),
    'benefits', coalesce(jsonb_agg(jsonb_build_object(
        'item', to_jsonb(ri) || jsonb_build_object(
          'partner_merchants', (to_jsonb(pm) - 'redeem_pin_set_at' - 'announced_at') || jsonb_build_object(
            'merchant_branches', coalesce((
              select jsonb_agg(jsonb_build_object('id', b.id, 'name', b.name, 'address', b.address,
                                                  'maps_url', b.maps_url, 'sort_order', b.sort_order)
                               order by b.sort_order, b.name)
              from public.merchant_branches b where b.merchant_id = pm.id and b.status = 'active'), '[]'::jsonb))),
        'uses_in_period', u.uses,
        'available_again_at', case when u.uses >= ri.per_user_limit
                                   then public.benefit_period_end(ri.per_user_period) end,
        'used_up', u.uses >= ri.per_user_limit and ri.per_user_period = 'siempre',
        'active_redemption', (
          select to_jsonb(rr) from public.reward_redemptions rr
          where rr.user_id = auth.uid() and rr.reward_item_id = ri.id and rr.source = 'beneficio'
            and rr.status = 'emitido' and rr.expires_at > now()
          order by rr.created_at desc limit 1)
      ) order by pm.name, ri.sort_order, ri.name), '[]'::jsonb)
  )
  from public.reward_items ri
  join public.partner_merchants pm on pm.id = ri.merchant_id
  cross join lateral (select public.benefit_uses_in_period(auth.uid(), ri) as uses) u
  where auth.uid() is not null and ri.free_benefit and ri.status = 'active' and pm.status = 'active'
    and public.reward_item_in_window(ri);
$function$;
