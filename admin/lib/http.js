import { LicenseError } from './license.js';

export function send(res, status, body, headers = {}) {
  for (const [k, v] of Object.entries(headers)) res.setHeader(k, v);
  res.setHeader('Content-Type', 'application/json; charset=utf-8');
  res.setHeader('Cache-Control', 'no-store');
  res.statusCode = status;
  res.end(JSON.stringify(body));
}

/** POSTs must be JSON and carry a custom header: blocks cross-site form posts (CSRF). */
export function isSafePost(req) {
  return req.method === 'POST'
    && String(req.headers['content-type'] || '').includes('application/json')
    && req.headers['x-ventory-admin'] === '1';
}

export async function body(req) {
  if (req.body && typeof req.body === 'object') return req.body;
  if (typeof req.body === 'string') return JSON.parse(req.body || '{}');
  const chunks = [];
  for await (const c of req) chunks.push(c);
  const text = Buffer.concat(chunks).toString('utf8');
  return text ? JSON.parse(text) : {};
}

export function handleError(res, e) {
  if (e instanceof LicenseError) return send(res, 400, { error: e.message });
  console.error(e);
  return send(res, 500, { error: e.message?.startsWith('Database error') || e.message?.includes('must be set') || e.message?.includes('not configured')
    ? e.message : 'Server error' });
}
