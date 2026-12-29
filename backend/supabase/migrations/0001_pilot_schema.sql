-- KidsTracer pilot schema (DRAFT - not applied anywhere yet).
-- Design: a parent signs in with email (Supabase Auth). Each parent owns child profiles. Children never
-- sign in. Only derived learning events are stored: no raw strokes, photos or audio.
-- Every row a child owns is reachable only through its parent; the API never trusts a client-sent owner id.

create table public.children (
  id          uuid primary key default gen_random_uuid(),
  parent_id   uuid not null references auth.users(id) on delete cascade,
  nickname    text not null check (char_length(nickname) between 1 and 40),
  age_band    text not null check (age_band in ('5','6','7','8')),
  grade       text,
  locale      text not null default 'en',
  created_at  timestamptz not null default now()
);
create index on public.children(parent_id);

create table public.consent_records (
  id          uuid primary key default gen_random_uuid(),
  parent_id   uuid not null references auth.users(id) on delete cascade,
  child_id    uuid not null references public.children(id) on delete cascade,
  purpose     text not null check (purpose in ('sync_progress','ai_explanations','parent_summary','share_samples')),
  granted     boolean not null,
  notice_version text not null,
  created_at  timestamptz not null default now()
);
create index on public.consent_records(child_id, purpose, created_at desc);

-- One row per finished activity. event_id is made on the phone, so a retried upload cannot create duplicates.
create table public.learning_events (
  event_id    uuid primary key,
  child_id    uuid not null references public.children(id) on delete cascade,
  item_id     text not null,                 -- e.g. letter:B, number:5, op:ADD
  activity    text not null,                 -- trace | lesson | quiz | abacus
  correct     int  not null default 0,
  total       int  not null default 0,
  hints_used  int  not null default 0,
  scores      jsonb not null default '{}'::jsonb,  -- derived metrics only (path, direction, start, order, completion)
  eval_version text not null default '1',
  occurred_at timestamptz not null,
  received_at timestamptz not null default now()
);
create index on public.learning_events(child_id, occurred_at desc);

create table public.mastery_records (
  child_id    uuid not null references public.children(id) on delete cascade,
  item_id     text not null,
  level       text not null check (level in ('INTRODUCED','PRACTISING','DEVELOPING','MASTERED','RETAINED')),
  streak      int  not null default 0,
  attempts    int  not null default 0,
  due_at      timestamptz,
  updated_at  timestamptz not null default now(),
  primary key (child_id, item_id)
);

-- Metering for the server-side limits and the monthly cost cap.
create table public.ai_usage (
  id            bigint generated always as identity primary key,
  child_id      uuid not null references public.children(id) on delete cascade,
  feature       text not null check (feature in ('tutor','parent_summary')),
  provider      text not null,
  model         text not null,
  input_tokens  int not null default 0,
  output_tokens int not null default 0,
  cost_micro_usd bigint not null default 0,
  created_at    timestamptz not null default now()
);
create index on public.ai_usage(child_id, created_at desc);

create table public.audit_logs (
  id          bigint generated always as identity primary key,
  actor_id    uuid,
  action      text not null,
  resource    text not null,
  created_at  timestamptz not null default now()
);

-- ---- Row Level Security: a parent sees and changes only their own children's rows ----
alter table public.children        enable row level security;
alter table public.consent_records enable row level security;
alter table public.learning_events enable row level security;
alter table public.mastery_records enable row level security;
alter table public.ai_usage        enable row level security;
alter table public.audit_logs      enable row level security;

create policy children_owner on public.children
  for all using (parent_id = auth.uid()) with check (parent_id = auth.uid());

create policy consent_owner on public.consent_records
  for all using (parent_id = auth.uid())
  with check (parent_id = auth.uid() and exists (select 1 from public.children c where c.id = child_id and c.parent_id = auth.uid()));

create policy events_owner on public.learning_events
  for all using (exists (select 1 from public.children c where c.id = child_id and c.parent_id = auth.uid()))
  with check (exists (select 1 from public.children c where c.id = child_id and c.parent_id = auth.uid()));

create policy mastery_owner on public.mastery_records
  for all using (exists (select 1 from public.children c where c.id = child_id and c.parent_id = auth.uid()))
  with check (exists (select 1 from public.children c where c.id = child_id and c.parent_id = auth.uid()));

-- Parents may read their usage but never write it; only the server (service role, never in the APK) inserts.
create policy usage_read on public.ai_usage
  for select using (exists (select 1 from public.children c where c.id = child_id and c.parent_id = auth.uid()));

-- audit_logs: no policy for anon/authenticated users, so only the server can read or write it.
