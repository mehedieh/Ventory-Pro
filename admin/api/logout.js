import { clearCookie } from '../lib/auth.js';
import { send } from '../lib/http.js';

export default function handler(req, res) {
  return send(res, 200, { ok: true }, { 'Set-Cookie': clearCookie() });
}
