-- Ventory Pro license admin schema. Run once in Supabase → SQL Editor.
-- Row Level Security is ON with NO policies: the public anon key can read nothing.
-- Only the server (Vercel functions, using the service-role key) can access these tables.

create table if not exists public.activation_codes (
  id               bigint generated always as identity primary key,
  serial           integer      not null unique,
  key_id           text         not null unique,
  code             text         not null unique,
  code_hash        text         not null unique,
  license_type     text         not null default 'LIFETIME',
  status           text         not null default 'UNUSED' check (status in ('UNUSED', 'REDEEMED', 'REVOKED')),
  assigned_to      text         not null default '',
  created_at       timestamptz  not null default now(),
  redeemed_at      timestamptz,
  device_id        text,
  license_id       text,
  licensee         text,
  previous_devices text[]       not null default '{}'
);
create index if not exists activation_codes_status_idx on public.activation_codes (status, serial);

create table if not exists public.subscriptions (
  id          bigint generated always as identity primary key,
  license_id  text        not null unique,
  plan        text        not null check (plan in ('MONTHLY', 'YEARLY')),
  device_id   text        not null,
  licensee    text        not null default '',
  issued_at   timestamptz not null default now(),
  expires_at  timestamptz not null
);
create index if not exists subscriptions_device_idx on public.subscriptions (device_id);

create table if not exists public.license_events (
  id         bigint generated always as identity primary key,
  at         timestamptz not null default now(),
  action     text        not null,
  key_id     text,
  device_id  text,
  license_id text,
  detail     jsonb       not null default '{}'::jsonb
);
create index if not exists license_events_at_idx on public.license_events (at desc);

create table if not exists public.admin_login_failures (
  id  bigint generated always as identity primary key,
  ip  text        not null,
  at  timestamptz not null default now()
);
create index if not exists admin_login_failures_ip_idx on public.admin_login_failures (ip, at);

alter table public.activation_codes     enable row level security;
alter table public.subscriptions        enable row level security;
alter table public.license_events       enable row level security;
alter table public.admin_login_failures enable row level security;
revoke all on public.activation_codes, public.subscriptions, public.license_events, public.admin_login_failures from anon, authenticated;
