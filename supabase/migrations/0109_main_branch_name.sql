-- 1.1.3: la sucursal principal (dirección de la ficha) puede tener nombre
-- propio y editarse en el panel como las demás.
alter table public.partner_merchants
  add column if not exists main_branch_name text
  check (main_branch_name is null or char_length(main_branch_name) between 2 and 80);
comment on column public.partner_merchants.main_branch_name is
  'Nombre de la sucursal principal (la dirección de la ficha). null = "Principal".';
