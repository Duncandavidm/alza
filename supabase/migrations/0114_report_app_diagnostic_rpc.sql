-- La app subia cada reporte de MetricKit convirtiendolo antes en AnyJSON.
-- Un reporte de cierre o de bloqueo trae el arbol de llamadas anidado
-- cientos de niveles; decodificarlo de forma recursiva en el telefono
-- desbordaba la pila y cerraba la app. Ese cierre generaba otro reporte
-- igual de profundo y la app entraba en un bucle: abria y se cerraba sola
-- (1.1.5 build 52).
--
-- Desde 1.1.6 la app manda el JSON como texto plano y es Postgres quien lo
-- convierte a jsonb. Si no se puede convertir (demasiado profundo o roto),
-- se guarda recortado como texto para no perder el reporte.
-- security invoker: inserta como el propio usuario y respeta la politica
-- app_diagnostics_insert_own, los checks de tamano y los limites de 0060.
create or replace function public.report_app_diagnostic(
  p_kind text,
  p_app_version text,
  p_os_version text,
  p_payload text
) returns void
language plpgsql
security invoker
set search_path = public
as $$
declare
  v_payload jsonb;
begin
  if auth.uid() is null then
    return;
  end if;
  if p_kind not in ('metric', 'diagnostic') then
    return;
  end if;

  begin
    v_payload := p_payload::jsonb;
    if pg_column_size(v_payload) > 190000 then
      v_payload := jsonb_build_object('truncated', true, 'raw', left(p_payload, 150000));
    end if;
  exception when others then
    v_payload := jsonb_build_object('unparsed', true, 'raw', left(coalesce(p_payload, ''), 150000));
  end;

  insert into public.app_diagnostics (user_id, kind, app_version, os_version, payload)
  values (auth.uid(), p_kind, left(p_app_version, 40), left(p_os_version, 80), v_payload);
end;
$$;

revoke all on function public.report_app_diagnostic(text, text, text, text) from public, anon;
grant execute on function public.report_app_diagnostic(text, text, text, text) to authenticated;
