import { isAuthed } from '../lib/auth.js';
import { db } from '../lib/db.js';
import { body, handleError, isSafePost, send } from '../lib/http.js';
import * as svc from '../lib/service.js';

const GET = {
  me: async () => ({ ok: true }),
  stats: async () => db().counts(),
  codes: async (q) => db().listCodes({ status: q.status, q: (q.q || '').replace(/[^A-Za-z0-9 -]/g, '').slice(0, 40), limit: 500 }),
  subscriptions: async () => db().listSubscriptions(200),
  events: async () => db().listEvents(60),
  publickey: async () => ({ publicKey: svc.publicKey() }),
};

const POST = {
  preview: (b) => svc.preview(b.request),
  redeem: (b) => svc.redeem({ request: b.request, licensee: b.licensee, transfer: !!b.transfer }),
  issue: (b) => svc.issueSubscription({ device: b.device, plan: b.plan, days: b.days, licensee: b.licensee }),
  verify: async (b) => svc.inspect(b.token),
  assignNext: (b) => svc.assignNext(b.assignedTo),
  setAssigned: (b) => svc.setAssigned(b.keyId, b.assignedTo),
  revoke: (b) => svc.setRevoked(b.keyId, !!b.revoked),
  generate: (b) => svc.generateCodes(b.count),
};

export default async function handler(req, res) {
  try {
    if (!isAuthed(req)) return send(res, 401, { error: 'Not signed in' });
    const url = new URL(req.url, 'http://x');
    const action = url.searchParams.get('action') || '';
    if (req.method === 'GET' && GET[action]) {
      return send(res, 200, await GET[action](Object.fromEntries(url.searchParams)));
    }
    if (POST[action]) {
      if (!isSafePost(req)) return send(res, 405, { error: 'Method not allowed' });
      return send(res, 200, await POST[action](await body(req)));
    }
    return send(res, 404, { error: 'Unknown action' });
  } catch (e) {
    return handleError(res, e);
  }
}
