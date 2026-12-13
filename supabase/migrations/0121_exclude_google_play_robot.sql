-- 0121: el robot de pruebas de Google Play no cuenta en las métricas.
--
-- Cada build de Android que se sube a Play lo prueba un robot de Google:
-- abre la app en un teléfono de Google, se registra con datos inventados
-- («Alex», test@example.com…) y recorre las pantallas. Esas cuentas no
-- consiguen nada (sin correo verificado no hay canjes ni cashback, y el
-- teléfono compartido abre una revisión), pero inflaban «clientes nuevos».
--
-- Se reconocen por la sesión: app de Android (cliente ktor) y dirección de
-- internet de Google. También las otras cuentas del mismo teléfono de
-- prueba. Se marcan en metrics_excluded_users (0115): la cuenta y sus
-- datos se quedan, solo dejan de contar en las estadísticas. Una tarea
-- revisa cada hora.

create or replace function public.mark_google_play_test_accounts()
 returns integer
 language plpgsql
 security definer
 set search_path to 'public', 'auth', 'pg_temp'
as $function$
declare
  v_reason constant text := 'Robot de pruebas de Google Play';
  v_count integer := 0;
  v_more integer;
  v_google cidr[] := array[
    '74.125.0.0/16', '66.249.64.0/19', '64.233.160.0/19', '66.102.0.0/20',
    '72.14.192.0/18', '108.177.0.0/17', '173.194.0.0/16', '209.85.128.0/17',
    '216.239.32.0/19'
  ]::cidr[];
begin
  insert into public.metrics_excluded_users (user_id, reason)
  select distinct s.user_id, v_reason
  from auth.sessions s
  where s.user_agent ilike 'ktor-client%'
    and s.ip is not null
    and s.ip <<= any (v_google)
  on conflict (user_id) do nothing;
  get diagnostics v_count = row_count;

  -- Las demás cuentas creadas en el mismo teléfono de prueba.
  insert into public.metrics_excluded_users (user_id, reason)
  select distinct d.user_id, v_reason
  from public.user_devices d
  where d.device_id like 'android-%'
    and d.device_id in (
      select d2.device_id
      from public.user_devices d2
      join public.metrics_excluded_users m on m.user_id = d2.user_id and m.reason = v_reason
    )
  on conflict (user_id) do nothing;
  get diagnostics v_more = row_count;

  return v_count + v_more;
end $function$;

revoke all on function public.mark_google_play_test_accounts() from public, anon, authenticated;

select public.mark_google_play_test_accounts();

select cron.unschedule(jobid) from cron.job where jobname = 'mark-google-play-test-accounts';
select cron.schedule('mark-google-play-test-accounts', '19 * * * *', $cron$
  select public.mark_google_play_test_accounts();
$cron$);
