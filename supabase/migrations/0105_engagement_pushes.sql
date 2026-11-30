-- 1.1.0: avisos que hacen volver.
--  - Bienvenida: días 1, 3 y 7 después de terminar el onboarding, cortos y
--    con datos reales ("Ya llevas $X anotados", "Te faltan $X para
--    desbloquear...").
--  - «Tu semana»: cada domingo, cuánto gastaste, en qué categoría más y
--    cuánto cashback ganaste.
-- Los envía la función engagement-pushes (cron abajo). Este registro evita
-- mandar el mismo aviso dos veces.

create table if not exists public.engagement_push_log (
  user_id uuid not null references auth.users(id) on delete cascade,
  kind text not null,
  sent_at timestamptz not null default now(),
  primary key (user_id, kind)
);
alter table public.engagement_push_log enable row level security;

insert into public.app_config (key, value) values ('engagement_pushes_enabled', 'true'::jsonb)
on conflict (key) do nothing;

-- Candidatos de hoy para los avisos de bienvenida (día 1, 3 o 7).
create or replace function public.engagement_welcome_candidates()
returns table (
  user_id uuid, day integer, language text, country text,
  logged_total numeric, logged_count integer, top_category text,
  balance_cents integer, next_item text, next_merchant text, next_cost integer
)
language sql stable security definer set search_path = public, pg_temp as $$
  with base as (
    select p.id as uid,
           ((now() at time zone 'America/Panama')::date - (p.onboarding_completed_at at time zone 'America/Panama')::date) as day,
           coalesce(p.language, 'es') as language,
           coalesce(p.country, 'PA') as country
      from public.profiles p
     where p.onboarding_completed_at is not null
       and exists (select 1 from public.device_push_tokens d where d.user_id = p.id)
  )
  select b.uid, b.day, b.language, b.country,
         coalesce((select sum(-t.amount) from public.transactions t where t.user_id = b.uid and t.amount < 0 and t.movement_type = 'gasto'), 0),
         coalesce((select count(*)::int from public.transactions t where t.user_id = b.uid), 0),
         (select coalesce(t.category, 'Otro') from public.transactions t
           where t.user_id = b.uid and t.amount < 0 and t.movement_type = 'gasto'
           group by coalesce(t.category, 'Otro') order by sum(-t.amount) desc limit 1),
         coalesce((select pb.confirmed_points from public.points_balances pb where pb.user_id = b.uid), 0),
         nx.name, nx.merchant, nx.cost
    from base b
    left join lateral (
      select ri.name, pm.name as merchant, ri.points_cost as cost
        from public.reward_items ri
        join public.partner_merchants pm on pm.id = ri.merchant_id and pm.status = 'active'
       where ri.status = 'active' and not coalesce(ri.free_benefit, false) and ri.points_cost > 0
         and coalesce(pm.reward_currency, 'cashback') = 'cashback'
         and (ri.available_from is null or ri.available_from <= now())
         and (ri.available_until is null or ri.available_until >= now())
         and ri.points_cost > coalesce((select pb.confirmed_points from public.points_balances pb where pb.user_id = b.uid), 0)
       order by ri.points_cost asc
       limit 1
    ) nx on true
   where b.day in (1, 3, 7)
     and not exists (select 1 from public.engagement_push_log l where l.user_id = b.uid and l.kind = 'welcome-day' || b.day);
$$;
revoke execute on function public.engagement_welcome_candidates() from public, anon, authenticated;

-- «Tu semana»: últimos 7 días de quien tenga gastos y avisos activos.
create or replace function public.engagement_weekly_summaries()
returns table (
  user_id uuid, language text, country text,
  spent numeric, top_category text, top_amount numeric, cashback_cents integer
)
language sql stable security definer set search_path = public, pg_temp as $$
  with spend as (
    select t.user_id, sum(-t.amount) as spent
      from public.transactions t
     where t.amount < 0 and t.movement_type = 'gasto' and t.occurred_at >= now() - interval '7 days'
     group by t.user_id
  ), cat as (
    select distinct on (t.user_id) t.user_id, coalesce(t.category, 'Otro') as category, sum(-t.amount) as amount
      from public.transactions t
     where t.amount < 0 and t.movement_type = 'gasto' and t.occurred_at >= now() - interval '7 days'
     group by t.user_id, coalesce(t.category, 'Otro')
     order by t.user_id, sum(-t.amount) desc
  ), cb as (
    select l.user_id, sum(l.points)::int as points
      from public.points_ledger l
     where l.points > 0 and l.status = 'confirmado'
       and l.source in ('factura', 'tarjeta', 'marca', 'bono', 'referido')
       and l.created_at >= now() - interval '7 days'
     group by l.user_id
  )
  select s.user_id, coalesce(p.language, 'es'), coalesce(p.country, 'PA'),
         s.spent, c.category, c.amount, coalesce(cb.points, 0)
    from spend s
    join public.profiles p on p.id = s.user_id
    left join cat c on c.user_id = s.user_id
    left join cb on cb.user_id = s.user_id
   where exists (select 1 from public.device_push_tokens d where d.user_id = s.user_id)
     and not exists (select 1 from public.engagement_push_log l
                      where l.user_id = s.user_id
                        and l.kind = 'week-' || to_char(now() at time zone 'America/Panama', 'IYYY-IW'));
$$;
revoke execute on function public.engagement_weekly_summaries() from public, anon, authenticated;

-- Bienvenida todos los días a las 11:23 a. m. de Panamá; «Tu semana» los
-- domingos a las 6:07 p. m. de Panamá.
select cron.unschedule(jobid) from cron.job where jobname in ('engagement-welcome', 'engagement-weekly');
select cron.schedule('engagement-welcome', '23 16 * * *', $cron$
  select net.http_post(
    url := 'https://jfhevxztsvnlsuwkwtmd.supabase.co/functions/v1/engagement-pushes',
    headers := jsonb_build_object('Content-Type', 'application/json',
      'x-admin-secret', (select decrypted_secret from vault.decrypted_secrets where name = 'admin_job_secret')),
    body := '{"mode":"welcome"}'::jsonb, timeout_milliseconds := 120000);
$cron$);
select cron.schedule('engagement-weekly', '7 23 * * 0', $cron$
  select net.http_post(
    url := 'https://jfhevxztsvnlsuwkwtmd.supabase.co/functions/v1/engagement-pushes',
    headers := jsonb_build_object('Content-Type', 'application/json',
      'x-admin-secret', (select decrypted_secret from vault.decrypted_secrets where name = 'admin_job_secret')),
    body := '{"mode":"weekly"}'::jsonb, timeout_milliseconds := 120000);
$cron$);
