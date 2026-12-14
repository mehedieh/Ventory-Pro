// Data access via Supabase PostgREST RPC. Tables are closed by RLS; every vp_* function verifies
// SUPABASE_API_SECRET (stored only as a SHA-256 hash in the database). No SDK dependency.
let override = null;
export const setDb = (db) => { override = db; };

async function rpc(fn, args = {}) {
  const url = process.env.SUPABASE_URL;
  const key = process.env.SUPABASE_PUBLISHABLE_KEY;
  const secret = process.env.SUPABASE_API_SECRET;
  if (!url || !key || !secret) throw new Error('SUPABASE_URL, SUPABASE_PUBLISHABLE_KEY and SUPABASE_API_SECRET must be set');
  const res = await fetch(`${url.replace(/\/$/, '')}/rest/v1/rpc/${fn}`, {
    method: 'POST',
    headers: { apikey: key, 'Content-Type': 'application/json', Accept: 'application/json' },
    body: JSON.stringify({ p_secret: secret, ...args }),
  });
  const text = await res.text();
  if (!res.ok) {
    let msg = text;
    try { msg = JSON.parse(text).message || text; } catch { /* keep text */ }
    throw new Error(`Database error: ${msg}`);
  }
  return text ? JSON.parse(text) : null;
}

const first = (rows) => (Array.isArray(rows) ? rows[0] || null : rows);

const supabaseDb = {
  findCodeByHash: async (hash) => first(await rpc('vp_find_code_by_hash', { p_hash: hash })),
  findCodeByKeyId: async (keyId) => first(await rpc('vp_find_code_by_key', { p_key: keyId })),
  updateCode: async (id, patch, expectStatus) =>
    first(await rpc('vp_update_code', { p_id: id, p_patch: patch, p_expect_status: expectStatus || null })),
  listCodes: ({ status, q, limit = 200 }) => rpc('vp_list_codes', { p_status: status || null, p_q: q || null, p_limit: limit }),
  nextUnassigned: async () => first(await rpc('vp_next_unassigned')),
  insertCodes: (rows) => rpc('vp_insert_codes', { p_rows: rows }),
  maxSerial: () => rpc('vp_max_serial'),
  insertSubscription: async (row) => first(await rpc('vp_insert_subscription', { p_row: row })),
  listSubscriptions: (limit = 100) => rpc('vp_list_subscriptions', { p_limit: limit }),
  logEvent: (row) => rpc('vp_log_event', { p_row: row }),
  listEvents: (limit = 50) => rpc('vp_list_events', { p_limit: limit }),
  counts: () => rpc('vp_counts'),
  recentFailures: (ip, sinceIso) => rpc('vp_recent_failures', { p_ip: ip, p_since: sinceIso }),
  recordFailure: (ip) => rpc('vp_record_failure', { p_ip: ip }),
};

export const db = () => override || supabaseDb;
