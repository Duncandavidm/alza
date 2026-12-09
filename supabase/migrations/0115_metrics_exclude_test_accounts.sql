-- Cuentas que no cuentan en las métricas del panel (Resumen y Clientes):
-- la cuenta de revisión de Apple tiene facturas, cashback, Pro y
-- movimientos de demo que confundían los números. La cuenta y sus datos
-- se quedan (los ve el revisor de Apple); solo se dejan fuera de las
-- estadísticas. El costo de IA sí se sigue contando: es dinero real.

create table if not exists public.metrics_excluded_users (
  user_id uuid primary key references auth.users (id) on delete cascade,
  reason text not null,
  created_at timestamptz not null default now()
);

alter table public.metrics_excluded_users enable row level security;
revoke all on public.metrics_excluded_users from anon, authenticated;

insert into public.metrics_excluded_users (user_id, reason)
select id, 'Cuenta de revisión de Apple (datos de demo)'
from auth.users where lower(email) = 'apple-review@monavi.app'
on conflict (user_id) do nothing;

create or replace function public.admin_customers_stats()
 returns jsonb
 language sql
 stable security definer
 set search_path to 'public', 'pg_temp'
as $function$
with
now_pa as (select (now() at time zone 'America/Panama')::date as today),
excluded as (select user_id from public.metrics_excluded_users),
days as (
  select generate_series((select today from now_pa) - 89, (select today from now_pa), interval '1 day')::date as d
),
weeks as (
  select generate_series(date_trunc('week', (select today from now_pa)::timestamp) - interval '11 weeks',
                         date_trunc('week', (select today from now_pa)::timestamp), interval '1 week')::date as w
),
users as (
  select u.id, (u.created_at at time zone 'America/Panama')::date as d, p.gender, p.age
  from auth.users u left join public.profiles p on p.id = u.id
  where u.id not in (select user_id from excluded)
),
activity as (
  select user_id, (created_at at time zone 'America/Panama')::date as d
  from public.transactions
  where created_at >= now() - interval '60 days' and user_id not in (select user_id from excluded)
),
active30 as (
  select distinct user_id from activity where d > (select today from now_pa) - 30
),
ever_logged as (select distinct user_id from public.transactions where user_id not in (select user_id from excluded)),
older as (select id from users where d <= (select today from now_pa) - 30)
select jsonb_build_object(
  'total', (select count(*) from users),
  'new_30', (select count(*) from users where d > (select today from now_pa) - 30),
  'new_prev_30', (select count(*) from users where d <= (select today from now_pa) - 30 and d > (select today from now_pa) - 60),
  'active_30', (select count(*) from active30),
  'active_prev_30', (select count(distinct user_id) from activity where d <= (select today from now_pa) - 30),
  'older_total', (select count(*) from older),
  'older_retained', (select count(*) from older o join active30 a on a.user_id = o.id),
  'push', (select count(distinct user_id) from public.device_push_tokens where user_id not in (select user_id from excluded)),
  'pro', (select count(*) from public.subscriptions
          where status = 'active' and (expires_at is null or expires_at > now()) and user_id not in (select user_id from excluded)),
  'consent_estudio', (select count(*) from public.current_consents
                      where purpose = 'estudio_mercado' and granted and user_id not in (select user_id from excluded)),
  'consent_ofertas', (select count(*) from public.current_consents
                      where purpose = 'ofertas' and granted and user_id not in (select user_id from excluded)),
  'with_receipt', (select count(distinct user_id) from public.dgi_receipts
                   where status = 'confirmada' and user_id not in (select user_id from excluded)),
  'segments', jsonb_build_object(
    'active', (select count(*) from active30),
    'dormant', (select count(*) from ever_logged e where not exists (select 1 from active30 a where a.user_id = e.user_id)),
    'never', (select count(*) from users u where not exists (select 1 from ever_logged e where e.user_id = u.id))
  ),
  'series_total', (select coalesce(jsonb_agg(jsonb_build_object('d', days.d, 'v', (select count(*) from users u where u.d <= days.d)) order by days.d), '[]') from days),
  'series_signups_weekly', (select coalesce(jsonb_agg(jsonb_build_object('d', weeks.w, 'v', (select count(*) from users u where u.d >= weeks.w and u.d < weeks.w + 7)) order by weeks.w), '[]') from weeks),
  'genders', (select coalesce(jsonb_agg(jsonb_build_object('label', g.label, 'v', g.v) order by g.v desc), '[]') from (
      select coalesce(nullif(initcap(gender), ''), 'Sin dato') as label, count(*) as v from users group by 1) g),
  'ages', (select coalesce(jsonb_agg(jsonb_build_object('label', a.label, 'v', a.v) order by a.ord), '[]') from (
      select case when age is null then 'Sin dato' when age < 25 then 'Menos de 25' when age < 35 then '25 a 34'
                  when age < 45 then '35 a 44' when age < 55 then '45 a 54' else '55 o más' end as label,
             case when age is null then 9 when age < 25 then 1 when age < 35 then 2 when age < 45 then 3
                  when age < 55 then 4 else 5 end as ord,
             count(*) as v
      from users group by 1, 2) a)
);
$function$;

create or replace function public.admin_dashboard_stats()
 returns jsonb
 language sql
 stable security definer
 set search_path to 'public', 'pg_temp'
as $function$
with
now_pa as (select (now() at time zone 'America/Panama')::date as today),
excluded as (select user_id from public.metrics_excluded_users),
days as (
  select generate_series((select today from now_pa) - 29, (select today from now_pa), interval '1 day')::date as d
),
weeks as (
  select generate_series(date_trunc('week', (select today from now_pa)::timestamp) - interval '11 weeks',
                         date_trunc('week', (select today from now_pa)::timestamp), interval '1 week')::date as w
),
users as (
  select id, (created_at at time zone 'America/Panama')::date as d from auth.users
  where id not in (select user_id from excluded)
),
activity as (
  select user_id, (created_at at time zone 'America/Panama')::date as d
  from public.transactions
  where created_at >= now() - interval '60 days' and user_id not in (select user_id from excluded)
),
receipts as (
  select user_id, status, (scanned_at at time zone 'America/Panama')::date as d from public.dgi_receipts
  where user_id not in (select user_id from excluded)
),
redeemed as (
  select user_id, source, merchant_id, points_cost, (delivered_at at time zone 'America/Panama')::date as d
  from public.reward_redemptions where status = 'entregado' and user_id not in (select user_id from excluded)
),
ledger as (
  select source, points, (created_at at time zone 'America/Panama')::date as d
  from public.points_ledger
  where status = 'confirmado' and created_at >= now() - interval '60 days' and user_id not in (select user_id from excluded)
)
select jsonb_build_object(
  'users_total', (select count(*) from users),
  'users_new_7', (select count(*) from users where d > (select today from now_pa) - 7),
  'users_new_prev_7', (select count(*) from users where d <= (select today from now_pa) - 7 and d > (select today from now_pa) - 14),
  'users_new_30', (select count(*) from users where d > (select today from now_pa) - 30),
  'users_new_prev_30', (select count(*) from users where d <= (select today from now_pa) - 30 and d > (select today from now_pa) - 60),
  'active_1', (select count(distinct user_id) from activity where d = (select today from now_pa)),
  'active_7', (select count(distinct user_id) from activity where d > (select today from now_pa) - 7),
  'active_30', (select count(distinct user_id) from activity where d > (select today from now_pa) - 30),
  'active_prev_30', (select count(distinct user_id) from activity where d <= (select today from now_pa) - 30),
  'pro_active', (select count(*) from public.subscriptions
                 where status = 'active' and (expires_at is null or expires_at > now()) and user_id not in (select user_id from excluded)),
  'receipts_total', (select count(*) from receipts where status = 'confirmada'),
  'receipts_30', (select count(*) from receipts where d > (select today from now_pa) - 30),
  'receipts_prev_30', (select count(*) from receipts where d <= (select today from now_pa) - 30 and d > (select today from now_pa) - 60),
  'receipts_pending', (select count(*) from receipts where status = 'pendiente'),
  'cashback_earned_30', (select coalesce(sum(points), 0) from ledger
                          where points > 0 and source in ('factura', 'tarjeta', 'marca', 'bono', 'referido') and d > (select today from now_pa) - 30),
  'cashback_earned_prev_30', (select coalesce(sum(points), 0) from ledger
                          where points > 0 and source in ('factura', 'tarjeta', 'marca', 'bono', 'referido') and d <= (select today from now_pa) - 30),
  'cashback_spent_30', (select coalesce(-sum(points), 0) from ledger where points < 0 and source = 'canje' and d > (select today from now_pa) - 30),
  'redemptions_30', (select count(*) from redeemed where source = 'canje' and d > (select today from now_pa) - 30),
  'benefits_30', (select count(*) from redeemed where source = 'beneficio' and d > (select today from now_pa) - 30),
  'coupons_used_30', (select count(*) from redeemed where source = 'regalo' and d > (select today from now_pa) - 30),
  'coupons_issued_30', (select count(*) from public.reward_redemptions
                        where source = 'regalo' and created_at >= now() - interval '30 days' and user_id not in (select user_id from excluded)),
  'uses_prev_30', (select count(*) from redeemed where d <= (select today from now_pa) - 30 and d > (select today from now_pa) - 60),
  'merchants_active', (select count(*) from public.partner_merchants where status = 'active'),
  'merchants_hidden', (select count(*) from public.partner_merchants where status <> 'active'),
  'applications_new', (select count(*) from public.merchant_applications where status = 'nueva'),
  'referrals_30', (select count(*) from public.referrals
                   where created_at >= now() - interval '30 days' and referrer_id not in (select user_id from excluded)),
  'ai_cost_30', (select coalesce(round(sum(cost_usd)::numeric, 2), 0) from public.ai_usage where created_at >= now() - interval '30 days'),
  'push_devices', (select count(distinct user_id) from public.device_push_tokens where user_id not in (select user_id from excluded)),
  'series_signups', (select coalesce(jsonb_agg(jsonb_build_object('d', days.d, 'v', (select count(*) from users u where u.d = days.d)) order by days.d), '[]') from days),
  'series_active', (select coalesce(jsonb_agg(jsonb_build_object('d', days.d, 'v', (select count(distinct a.user_id) from activity a where a.d = days.d)) order by days.d), '[]') from days),
  'series_receipts', (select coalesce(jsonb_agg(jsonb_build_object('d', days.d, 'v', (select count(*) from receipts r where r.d = days.d)) order by days.d), '[]') from days),
  'series_uses_weekly', (select coalesce(jsonb_agg(jsonb_build_object('d', weeks.w, 'v', (select count(*) from redeemed x where x.d >= weeks.w and x.d < weeks.w + 7)) order by weeks.w), '[]') from weeks),
  'funnel', jsonb_build_object(
    'registered', (select count(*) from users),
    'logged', (select count(distinct user_id) from public.transactions where user_id not in (select user_id from excluded)),
    'scanned', (select count(distinct user_id) from receipts where status = 'confirmada'),
    'redeemed', (select count(distinct user_id) from redeemed)
  ),
  'top_merchants', (select coalesce(jsonb_agg(t order by t.uses desc), '[]') from (
      select pm.name, count(*) as uses
      from redeemed x join public.partner_merchants pm on pm.id = x.merchant_id
      where x.d > (select today from now_pa) - 30
      group by pm.name order by count(*) desc limit 5) t)
);
$function$;
