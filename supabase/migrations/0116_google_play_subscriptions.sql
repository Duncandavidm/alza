-- Google Play Billing: suscripciones MonAvi Pro compradas desde Android.
--
-- La misma tabla subscriptions (una fila por usuario) guarda ahora también
-- las compras de Google Play. Las escriben solo las Edge Functions
-- verify-google-purchase (después de comprar o restaurar en la app) y
-- google-play-notifications (renovaciones, cancelaciones y reembolsos que
-- Google avisa por Pub/Sub), siempre después de consultar a Google.
--
-- Igual que con Apple (0102): una compra de Google Play = una cuenta MonAvi a
-- la vez. Si otra cuenta reclama el mismo token, Pro pasa a la cuenta nueva,
-- la anterior lo pierde y se abre una revisión de cashback.

alter table public.subscriptions add column if not exists platform text
  check (platform in ('apple', 'google', 'grant'));
alter table public.subscriptions add column if not exists google_purchase_token text;
alter table public.subscriptions add column if not exists google_order_id text;

comment on column public.subscriptions.platform is
  'Tienda de la suscripción vigente: apple, google o grant (Pro regalado). Null en filas viejas de Apple.';
comment on column public.subscriptions.google_purchase_token is
  'purchaseToken de Google Play de la suscripción vigente (el último de la cadena si hubo cambio de plan).';

create unique index if not exists subscriptions_google_token_unique
  on public.subscriptions (google_purchase_token)
  where google_purchase_token is not null;

alter table public.cashback_reviews drop constraint if exists cashback_reviews_reason_check;
alter table public.cashback_reviews add constraint cashback_reviews_reason_check check (reason in (
  'ingreso_inusual', 'ingreso_a_la_medida', 'ingreso_editado', 'muchas_facturas',
  'dispositivo_compartido', 'telefono_repetido', 'apple_id_compartido',
  'dispositivo_reiniciado', 'dispositivo_marcado', 'cuenta_google_compartida', 'manual'));

create or replace function public.subscriptions_one_account_per_google()
returns trigger
language plpgsql
security definer
set search_path to 'public'
as $$
declare
  v_moved int;
begin
  if new.google_purchase_token is null then
    return new;
  end if;
  if tg_op = 'UPDATE' and old.google_purchase_token is not distinct from new.google_purchase_token then
    return new;
  end if;

  update public.subscriptions
     set status = 'expired',
         expires_at = least(coalesce(expires_at, now()), now()),
         google_purchase_token = null,
         google_order_id = null
   where google_purchase_token = new.google_purchase_token
     and user_id <> new.user_id;
  get diagnostics v_moved = row_count;

  if v_moved > 0 then
    perform public.open_cashback_review(new.user_id, 'cuenta_google_compartida',
      jsonb_build_object('previous_accounts', v_moved));
  end if;
  return new;
end;
$$;

revoke execute on function public.subscriptions_one_account_per_google() from public, anon, authenticated;

drop trigger if exists subscriptions_one_account_per_google on public.subscriptions;
create trigger subscriptions_one_account_per_google
  before insert or update of google_purchase_token on public.subscriptions
  for each row execute function public.subscriptions_one_account_per_google();
