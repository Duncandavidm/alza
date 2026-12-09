-- 0111 (1.1.5): «Premios por avanzar». Dos reglas nuevas de cupones por
-- buenos habitos, que MonAvi crea en el panel (Cupones):
--   * 'deuda_pagada': termino de pagar una deuda (saldo en 0 o marcada
--     pagada). La deuda debe tener al menos 30 dias. Uno por deuda.
--   * 'escalon_emergencia': su fondo de emergencia llego al monto minimo
--     de la regla (ej. 500 = el primer escalon). Uno por meta y regla, asi
--     se puede crear una regla por escalon.
-- Igual que las demas, se entregan en el job diario (award-habit-points).

alter table public.habit_coupon_rules drop constraint if exists habit_coupon_rules_rule_type_check;
alter table public.habit_coupon_rules add constraint habit_coupon_rules_rule_type_check
  check (rule_type = any (array['ahorro_ingresos', 'meta_a_tiempo', 'presupuestos', 'dias_registrados',
                                'salud_financiera', 'semana_completa', 'todos', 'deuda_pagada', 'escalon_emergencia']));

create or replace function public.habit_rule_reason(p_rule habit_coupon_rules)
 returns text
 language sql
 immutable
 set search_path to 'public', 'pg_temp'
as $function$
  select case p_rule.rule_type
    when 'ahorro_ingresos' then 'por ahorrar el ' || rtrim(to_char(p_rule.threshold, 'FM999990.##'), '.') || '% de tus ingresos en el mes'
    when 'meta_a_tiempo' then 'por cumplir una meta de ahorro a tiempo'
    when 'presupuestos' then 'por cumplir todos tus presupuestos del mes'
    when 'dias_registrados' then 'por anotar tus movimientos ' || trim(to_char(p_rule.threshold, 'FM990')) || ' días del mes'
    when 'semana_completa' then 'por anotar tus movimientos todos los días de la semana'
    when 'deuda_pagada' then 'por terminar de pagar una deuda'
    when 'escalon_emergencia' then 'por llegar a $' || rtrim(rtrim(to_char(p_rule.threshold, 'FM999G999G990D00'), '0'), '.') || ' en tu fondo de emergencia'
    when 'todos' then 'por ser de MonAvi'
    else 'por tener una salud financiera de ' || trim(to_char(p_rule.threshold, 'FM990')) || '/100 o más'
  end;
$function$;

create or replace function public.issue_habit_coupons()
 returns table(user_id uuid, redemption_id uuid, rule_name text, coupon_name text, merchant text, reason text, expires_at timestamp with time zone, image_url text)
 language plpgsql
 security definer
 set search_path to 'public', 'pg_temp'
as $function$
#variable_conflict use_column
declare
  v_rule public.habit_coupon_rules;
  v_item public.reward_items;
  v_merchant public.partner_merchants;
  v_month date := ((now() at time zone 'America/Panama') - interval '1 month')::date;
  v_period text := to_char(((now() at time zone 'America/Panama') - interval '1 month'), 'YYYY-MM');
  -- Semana pasada (lunes a domingo, hora de Panama).
  v_week_start date := date_trunc('week', (now() at time zone 'America/Panama') - interval '7 days')::date;
  v_week text := to_char(date_trunc('week', (now() at time zone 'America/Panama') - interval '7 days'), 'IYYY-"S"IW');
  v_candidate record;
  v_issued integer;
  v_redemption uuid;
  v_metrics jsonb;
  v_ok boolean;
begin
  for v_rule in select * from public.habit_coupon_rules where status = 'active' order by created_at loop
    select * into v_item from public.reward_items where id = v_rule.reward_item_id;
    select * into v_merchant from public.partner_merchants where id = v_item.merchant_id;
    continue when v_item.id is null or v_merchant.id is null or v_merchant.status <> 'active';

    select count(*) into v_issued from public.habit_coupon_grants g where g.rule_id = v_rule.id;

    for v_candidate in
      select u.id as uid,
             case when v_rule.rule_type = 'meta_a_tiempo' then g.id::text
                  when v_rule.rule_type = 'escalon_emergencia' then ge.id::text
                  when v_rule.rule_type = 'deuda_pagada' then d.id::text
                  when v_rule.rule_type = 'todos' then 'todos'
                  when v_rule.rule_type = 'semana_completa' then v_week
                  else v_period end as period_key,
             g.name as goal_name
      from auth.users u
      left join public.savings_goals g
        on v_rule.rule_type = 'meta_a_tiempo' and g.user_id = u.id
       and g.current_amount >= g.target_amount and g.target_amount >= greatest(v_rule.threshold, 1)
       and (g.target_date is null or (now() at time zone 'America/Panama')::date <= g.target_date)
       and g.created_at <= now() - interval '30 days'
      -- 0111: el fondo de emergencia llego a un monto (uno por meta y regla).
      left join public.savings_goals ge
        on v_rule.rule_type = 'escalon_emergencia' and ge.user_id = u.id
       and (translate(lower(ge.name), 'áéíóúü', 'aeiouu') like '%emergencia%' or lower(ge.name) like '%emergency%')
       and ge.current_amount >= greatest(v_rule.threshold, 1)
       and ge.created_at <= now() - interval '30 days'
      -- 0111: termino de pagar una deuda (una por deuda y regla).
      left join public.debts d
        on v_rule.rule_type = 'deuda_pagada' and d.user_id = u.id
       and (d.status = 'paid_off' or d.balance <= 0)
       and d.created_at <= now() - interval '30 days'
      where (v_rule.rule_type <> 'meta_a_tiempo' or g.id is not null)
        and (v_rule.rule_type <> 'escalon_emergencia' or ge.id is not null)
        and (v_rule.rule_type <> 'deuda_pagada' or d.id is not null)
        and (u.banned_until is null or u.banned_until < now())
    loop
      exit when v_rule.max_coupons is not null and v_issued >= v_rule.max_coupons;
      continue when exists (select 1 from public.habit_coupon_grants x
                            where x.rule_id = v_rule.id and x.user_id = v_candidate.uid and x.period_key = v_candidate.period_key);

      if v_rule.rule_type = 'semana_completa' then
        v_ok := (select count(distinct (t.created_at at time zone 'America/Panama')::date)
                   from public.transactions t
                  where t.user_id = v_candidate.uid
                    and (t.created_at at time zone 'America/Panama')::date between v_week_start and v_week_start + 6) >= 7;
      else
        v_metrics := case when v_rule.rule_type = 'todos' then '{}'::jsonb
                          else public.financial_month_metrics(v_candidate.uid, v_month) end;
        v_ok := v_rule.rule_type = 'todos' or (v_metrics->>'logged_days')::int >= v_rule.min_logged_days and case v_rule.rule_type
          when 'ahorro_ingresos' then (v_metrics->>'income')::numeric > 0
                                   and coalesce((v_metrics->>'savings_rate')::numeric, 0) >= v_rule.threshold
          when 'presupuestos' then (v_metrics->>'budgets')::int >= greatest(v_rule.threshold, 1)
                                and (v_metrics->>'budgets_met')::int = (v_metrics->>'budgets')::int
          when 'dias_registrados' then (v_metrics->>'logged_days')::int >= v_rule.threshold
          when 'salud_financiera' then (v_metrics->>'score')::numeric >= v_rule.threshold
          when 'meta_a_tiempo' then true
          when 'escalon_emergencia' then true
          when 'deuda_pagada' then true
          else false end;
        -- No dependen del mes: el minimo de dias se mide en el mes en curso.
        if v_rule.rule_type in ('meta_a_tiempo', 'escalon_emergencia', 'deuda_pagada') then
          v_ok := (public.financial_month_metrics(v_candidate.uid, (now() at time zone 'America/Panama')::date)->>'logged_days')::int
                  >= least(v_rule.min_logged_days, extract(day from (now() at time zone 'America/Panama'))::int);
        end if;
      end if;
      continue when not v_ok;

      insert into public.reward_redemptions (user_id, reward_item_id, merchant_id, points_cost, code, status,
          expires_at, currency, source, gift_message)
      values (v_candidate.uid, v_item.id, v_item.merchant_id, v_item.points_cost, public.new_redemption_code(), 'emitido',
          now() + make_interval(days => v_rule.expires_days), 'cashback', 'regalo',
          coalesce(v_rule.message, '¡Felicidades! Te lo ganaste ' || public.habit_rule_reason(v_rule) || '.'))
      returning id into v_redemption;

      insert into public.habit_coupon_grants (rule_id, user_id, period_key, redemption_id)
      values (v_rule.id, v_candidate.uid, v_candidate.period_key, v_redemption);
      v_issued := v_issued + 1;

      user_id := v_candidate.uid;
      redemption_id := v_redemption;
      rule_name := v_rule.name;
      coupon_name := v_item.name;
      merchant := v_merchant.name;
      reason := public.habit_rule_reason(v_rule);
      expires_at := now() + make_interval(days => v_rule.expires_days);
      image_url := coalesce(v_item.photo_url, v_merchant.logo_url);
      return next;
    end loop;
  end loop;
end $function$;
revoke all on function public.issue_habit_coupons() from public, anon, authenticated;
