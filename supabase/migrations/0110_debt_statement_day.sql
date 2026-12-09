-- 1.1.5: día de corte de la tarjeta, para avisar unos días antes y
-- recomendar pagar el total (así no se pagan intereses).
alter table public.debts
  add column if not exists statement_day smallint
  check (statement_day is null or statement_day between 1 and 31);
comment on column public.debts.statement_day is
  'Día del mes en que corta la tarjeta (1-31). null = no lo puso.';
