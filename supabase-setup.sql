-- Cole no Supabase: SQL Editor -> New query -> Run
create table if not exists public.eixo_data (
  user_id uuid primary key references auth.users(id) on delete cascade,
  data jsonb not null default '{}'::jsonb,
  updated_at timestamptz not null default now()
);

alter table public.eixo_data enable row level security;

create policy "eixo_select_own" on public.eixo_data for select to authenticated using (auth.uid() = user_id);
create policy "eixo_insert_own" on public.eixo_data for insert to authenticated with check (auth.uid() = user_id);
create policy "eixo_update_own" on public.eixo_data for update to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id);
create policy "eixo_delete_own" on public.eixo_data for delete to authenticated using (auth.uid() = user_id);
