import { checkPassword, clientIp, sessionCookie } from '../lib/auth.js';
import { db } from '../lib/db.js';
import { body, handleError, isSafePost, send } from '../lib/http.js';

const MAX_FAILURES = 8;
const WINDOW_MS = 15 * 60 * 1000;

export default async function handler(req, res) {
  try {
    if (!isSafePost(req)) return send(res, 405, { error: 'Method not allowed' });
    const ip = clientIp(req);
    const since = new Date(Date.now() - WINDOW_MS).toISOString();
    if (await db().recentFailures(ip, since) >= MAX_FAILURES) {
      return send(res, 429, { error: 'Too many attempts. Wait 15 minutes.' });
    }
    const { password } = await body(req);
    if (!checkPassword(password)) {
      await db().recordFailure(ip);
      await new Promise((r) => setTimeout(r, 800));
      return send(res, 401, { error: 'Wrong password' });
    }
    await db().logEvent({ action: 'LOGIN', detail: { ip } });
    return send(res, 200, { ok: true }, { 'Set-Cookie': sessionCookie() });
  } catch (e) {
    return handleError(res, e);
  }
}
