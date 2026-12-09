-- 0113: «Reiniciar cuenta» (panel > Clientes) borra TODO lo que la persona
-- guardo, para que empiece de cero: tambien tarjetas enlazadas y sus
-- compras, verificacion de ingresos, eventos de cercania, revisiones de
-- cashback y los datos del modulo viejo de facturas a clientes. Las metas
-- del onboarding (corto y largo plazo) se vuelven a preguntar.
-- Se conservan: suscripcion, consentimientos, dispositivos, uso de IA,
-- mision de bienvenida (no se vuelve a cobrar), referidos y el ahorro
-- patrocinado con bancos (lo administra el banco).
create or replace function public.admin_reset_account(p_user_id uuid)
 returns jsonb
 language plpgsql
 security definer
 set search_path to 'public', 'pg_temp'
as $function$
declare
  v_tx integer;
begin
  select count(*) into v_tx from public.transactions where user_id = p_user_id;
  delete from public.habit_coupon_grants where user_id = p_user_id;
  delete from public.reward_unlock_notifications where user_id = p_user_id;
  delete from public.bonus_recipients where user_id = p_user_id;
  delete from public.reward_redemptions where user_id = p_user_id;
  delete from public.points_ledger where user_id = p_user_id;
  delete from public.cashback_reviews where user_id = p_user_id;
  delete from public.savings_contributions where user_id = p_user_id;
  delete from public.dgi_receipt_items where user_id = p_user_id;
  delete from public.dgi_receipts where user_id = p_user_id;
  delete from public.card_transactions where user_id = p_user_id;
  delete from public.linked_cards where user_id = p_user_id;
  delete from public.ai_insights where user_id = p_user_id;
  delete from public.transactions where user_id = p_user_id;
  delete from public.recurring_transactions where user_id = p_user_id;
  delete from public.bills where user_id = p_user_id;
  delete from public.budgets where user_id = p_user_id;
  delete from public.debts where user_id = p_user_id;
  delete from public.savings_goals where user_id = p_user_id;
  delete from public.payment_receipts where user_id = p_user_id;
  delete from public.invoices where user_id = p_user_id;
  delete from public.products where user_id = p_user_id;
  delete from public.business_settings where user_id = p_user_id;
  delete from public.accounts where user_id = p_user_id;
  delete from public.user_categories where user_id = p_user_id;
  delete from public.income_verifications where user_id = p_user_id;
  delete from public.proximity_events where user_id = p_user_id;
  delete from public.edge_function_rate_limits where user_id = p_user_id;
  update public.profiles
     set onboarding_completed_at = null,
         short_term_goals = null,
         long_term_goals = null,
         verified_income = null,
         verified_income_until = null,
         primary_account_id = null
   where id = p_user_id;
  return jsonb_build_object('transactions_deleted', v_tx);
end $function$;
