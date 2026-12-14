-- Server API for the Ventory Pro admin. Tables have RLS on with NO policies, so the public
-- (anon/publishable) key can't touch them directly. The Vercel server calls these SECURITY
-- DEFINER functions, and each one first checks p_secret against the stored SHA-256 hash.

create extension if not exists pgcrypto with schema extensions;

create table if not exists public.admin_config (
  id              integer primary key default 1 check (id = 1),
  api_secret_hash text not null
);
alter table public.admin_config enable row level security;
revoke all on public.admin_config from anon, authenticated;

create or replace function public.vp_check(p_secret text) returns void
language plpgsql security definer set search_path = public, extensions as $$
begin
  if p_secret is null or length(p_secret) < 32 or not exists (
    select 1 from admin_config where id = 1 and api_secret_hash = encode(digest(p_secret, 'sha256'), 'hex')
  ) then
    raise exception 'unauthorized' using errcode = '28000';
  end if;
end $$;

create or replace function public.vp_find_code_by_hash(p_secret text, p_hash text)
returns setof activation_codes language plpgsql security definer set search_path = public as $$
begin perform vp_check(p_secret); return query select * from activation_codes where code_hash = p_hash; end $$;

create or replace function public.vp_find_code_by_key(p_secret text, p_key text)
returns setof activation_codes language plpgsql security definer set search_path = public as $$
begin perform vp_check(p_secret); return query select * from activation_codes where key_id = p_key; end $$;

-- Applies only the keys present in p_patch. If p_expect_status is given, updates only when it matches (race-safe).
create or replace function public.vp_update_code(p_secret text, p_id bigint, p_patch jsonb, p_expect_status text default null)
returns setof activation_codes language plpgsql security definer set search_path = public as $$
begin
  perform vp_check(p_secret);
  return query update activation_codes set
    status           = case when p_patch ? 'status'           then p_patch->>'status'                        else status end,
    assigned_to      = case when p_patch ? 'assigned_to'      then coalesce(p_patch->>'assigned_to', '')     else assigned_to end,
    redeemed_at      = case when p_patch ? 'redeemed_at'      then (p_patch->>'redeemed_at')::timestamptz    else redeemed_at end,
    device_id        = case when p_patch ? 'device_id'        then p_patch->>'device_id'                     else device_id end,
    license_id       = case when p_patch ? 'license_id'       then p_patch->>'license_id'                    else license_id end,
    licensee         = case when p_patch ? 'licensee'         then p_patch->>'licensee'                      else licensee end,
    previous_devices = case when p_patch ? 'previous_devices' then coalesce(array(select jsonb_array_elements_text(p_patch->'previous_devices')), '{}') else previous_devices end
  where id = p_id and (p_expect_status is null or status = p_expect_status)
  returning *;
end $$;

create or replace function public.vp_list_codes(p_secret text, p_status text, p_q text, p_limit integer)
returns setof activation_codes language plpgsql security definer set search_path = public as $$
begin
  perform vp_check(p_secret);
  return query select * from activation_codes
   where (p_status is null or p_status = '' or p_status = 'ALL' or status = p_status)
     and (p_q is null or p_q = '' or key_id ilike '%'||p_q||'%' or code ilike '%'||p_q||'%' or coalesce(device_id,'') ilike '%'||p_q||'%'
          or coalesce(licensee,'') ilike '%'||p_q||'%' or assigned_to ilike '%'||p_q||'%')
   order by serial limit least(greatest(coalesce(p_limit, 200), 1), 1000);
end $$;

create or replace function public.vp_next_unassigned(p_secret text)
returns setof activation_codes language plpgsql security definer set search_path = public as $$
begin perform vp_check(p_secret);
  return query select * from activation_codes where status = 'UNUSED' and assigned_to = '' order by serial limit 1; end $$;

create or replace function public.vp_insert_codes(p_secret text, p_rows jsonb)
returns integer language plpgsql security definer set search_path = public as $$
declare n integer;
begin
  perform vp_check(p_secret);
  insert into activation_codes (serial, key_id, code, code_hash, license_type)
  select (r->>'serial')::int, r->>'key_id', r->>'code', r->>'code_hash', coalesce(r->>'license_type', 'LIFETIME')
  from jsonb_array_elements(p_rows) r;
  get diagnostics n = row_count; return n;
end $$;

create or replace function public.vp_max_serial(p_secret text)
returns integer language plpgsql security definer set search_path = public as $$
begin perform vp_check(p_secret); return coalesce((select max(serial) from activation_codes), 0); end $$;

create or replace function public.vp_insert_subscription(p_secret text, p_row jsonb)
returns setof subscriptions language plpgsql security definer set search_path = public as $$
begin perform vp_check(p_secret);
  return query insert into subscriptions (license_id, plan, device_id, licensee, expires_at)
  values (p_row->>'license_id', p_row->>'plan', p_row->>'device_id', coalesce(p_row->>'licensee',''), (p_row->>'expires_at')::timestamptz)
  returning *; end $$;

create or replace function public.vp_list_subscriptions(p_secret text, p_limit integer)
returns setof subscriptions language plpgsql security definer set search_path = public as $$
begin perform vp_check(p_secret); return query select * from subscriptions order by issued_at desc limit least(coalesce(p_limit,100), 1000); end $$;

create or replace function public.vp_log_event(p_secret text, p_row jsonb)
returns void language plpgsql security definer set search_path = public as $$
begin perform vp_check(p_secret);
  insert into license_events (action, key_id, device_id, license_id, detail)
  values (p_row->>'action', p_row->>'key_id', p_row->>'device_id', p_row->>'license_id', coalesce(p_row->'detail', '{}'::jsonb)); end $$;

create or replace function public.vp_list_events(p_secret text, p_limit integer)
returns setof license_events language plpgsql security definer set search_path = public as $$
begin perform vp_check(p_secret); return query select * from license_events order by at desc limit least(coalesce(p_limit,50), 500); end $$;

create or replace function public.vp_counts(p_secret text)
returns jsonb language plpgsql security definer set search_path = public as $$
begin perform vp_check(p_secret);
  return jsonb_build_object(
    'unused',   (select count(*) from activation_codes where status = 'UNUSED'),
    'redeemed', (select count(*) from activation_codes where status = 'REDEEMED'),
    'revoked',  (select count(*) from activation_codes where status = 'REVOKED'),
    'activeSubscriptions', (select count(*) from subscriptions where expires_at > now())); end $$;

create or replace function public.vp_recent_failures(p_secret text, p_ip text, p_since timestamptz)
returns integer language plpgsql security definer set search_path = public as $$
begin perform vp_check(p_secret); return (select count(*) from admin_login_failures where ip = p_ip and at >= p_since); end $$;

create or replace function public.vp_record_failure(p_secret text, p_ip text)
returns void language plpgsql security definer set search_path = public as $$
begin perform vp_check(p_secret); insert into admin_login_failures (ip) values (p_ip); end $$;

-- Only these functions are callable with the public key; vp_check itself is internal.
do $$ declare f record; begin
  for f in select p.oid::regprocedure as sig, p.proname from pg_proc p join pg_namespace n on n.oid = p.pronamespace
           where n.nspname = 'public' and p.proname like 'vp\_%' loop
    execute format('revoke all on function %s from public, anon, authenticated', f.sig);
    if f.proname <> 'vp_check' then execute format('grant execute on function %s to anon', f.sig); end if;
  end loop;
end $$;
