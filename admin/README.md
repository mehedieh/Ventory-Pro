# Ventory Pro — License Admin (Vercel + Supabase)

A private, mobile-friendly page for managing activation codes and issuing license keys **from your phone**. It does exactly what `scripts/sign_license.py` does, with Supabase as the registry.

## What it does
* **Activate**: give the next unused code to a buyer (records who got it). Paste a customer's `VPR1…` request → preview (unused / already active / never issued) → **Create license key** → copy, WhatsApp or share.
* **Subscriptions**: issue Monthly/Yearly keys for a Device ID; list with days left.
* **Codes**: browse/search all codes, note who has each one, revoke/restore.
* **Tools**: verify any license key, generate more codes, activity log, public-key check.

## Architecture
```
Phone browser ──► Vercel (static page + Node functions in api/)
                   │  ADMIN_PASSWORD login → HttpOnly, Secure, SameSite=Strict session cookie (12 h)
                   │  LICENSE_SIGNING_KEY (Ed25519) signs keys server-side
                   ▼
                Supabase Postgres ── tables with RLS on and no policies (public key can read nothing)
                                     vp_* SECURITY DEFINER functions, each requiring SUPABASE_API_SECRET
                                     (stored in the DB only as a SHA-256 hash)
```
No npm dependencies. Tests: `npm test` (Node 20+).

## Environment variables (Vercel → Project → Settings → Environment Variables)
| Name | Value |
|---|---|
| `ADMIN_PASSWORD` | your login password (≥ 12 chars) |
| `SESSION_SECRET` | random ≥ 32 chars (changing it signs everyone out) |
| `LICENSE_SIGNING_KEY` | full contents of `licensing/private/license_signing_key.pem` |
| `SUPABASE_URL` | `https://<project-ref>.supabase.co` |
| `SUPABASE_PUBLISHABLE_KEY` | the project's publishable (anon) key |
| `SUPABASE_API_SECRET` | random ≥ 32 chars; its SHA-256 hex goes in `admin_config` |

## Fresh setup (if you ever rebuild it)
1. Supabase → SQL editor: run `supabase/schema.sql`, then `supabase/functions.sql`.
2. `insert into admin_config (id, api_secret_hash) values (1, encode(extensions.digest('<SUPABASE_API_SECRET>', 'sha256'), 'hex'));`
3. Load codes: from Tools → *Generate more codes*, or insert your existing ones (with `code_hash` = SHA-256 of the canonical code).
4. Vercel → New Project → this repo → **Root Directory `admin`**, Framework *Other*, no build command. Add the env vars. Deploy.

## Security notes
* The signing key lives in Vercel's encrypted env vars. Anyone with your Vercel account or admin password can mint licenses, so use a strong password and 2FA on Vercel/GitHub/Supabase.
* Login is rate-limited (8 failures / 15 min / IP). POSTs require JSON and a custom header (CSRF protection). Strict CSP, `noindex`, no-store caching.
* **Revoke** only stops future activation/transfer of a code. A phone that already has a key keeps Premium (keys are verified offline).
* The Supabase database is now the source of truth for redemptions; don't also use the local `registry.json` with `sign_license.py`, or the two will disagree.
