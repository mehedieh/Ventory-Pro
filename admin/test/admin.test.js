import { test, before } from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import { execFileSync } from 'node:child_process';
import * as L from '../lib/license.js';
import { setDb } from '../lib/db.js';
import * as svc from '../lib/service.js';
import { isAuthed, sessionCookie } from '../lib/auth.js';
import adminHandler from '../api/admin.js';
import loginHandler from '../api/login.js';

// Test-only key (private bytes 0..31) — same key as the Python/Kotlin test vectors.
const seed = Buffer.from([...Array(32).keys()]);
const pkcs8 = Buffer.concat([Buffer.from('302e020100300506032b657004220420', 'hex'), seed]);
const TEST_KEY = crypto.createPrivateKey({ key: pkcs8, format: 'der', type: 'pkcs8' }).export({ format: 'pem', type: 'pkcs8' });
const DEVICE = 'ABCDEFGHJKLMNPQR';

before(() => {
  process.env.LICENSE_SIGNING_KEY = TEST_KEY;
  process.env.SESSION_SECRET = 'x'.repeat(40);
  process.env.ADMIN_PASSWORD = 'correct horse battery';
});

function fakeDb(codes) {
  const rows = codes.map((code, i) => ({ id: i + 1, serial: i + 1, key_id: `VPK-${String(i + 1).padStart(4, '0')}`, code,
    code_hash: L.codeHash(code), status: 'UNUSED', assigned_to: '', device_id: null, licensee: null, previous_devices: [] }));
  const events = []; const subs = []; const failures = [];
  return {
    rows, events, subs,
    findCodeByHash: async (h) => rows.find((r) => r.code_hash === h) || null,
    findCodeByKeyId: async (k) => rows.find((r) => r.key_id === k) || null,
    updateCode: async (id, patch, expect) => { const r = rows.find((x) => x.id === id); if (!r || (expect && r.status !== expect)) return null; Object.assign(r, patch); return r; },
    listCodes: async () => rows,
    nextUnassigned: async () => rows.find((r) => r.status === 'UNUSED' && !r.assigned_to) || null,
    insertCodes: async (n) => { n.forEach((r) => rows.push({ id: rows.length + 1, status: 'UNUSED', assigned_to: '', previous_devices: [], ...r })); return n.length; },
    maxSerial: async () => Math.max(0, ...rows.map((r) => r.serial)),
    insertSubscription: async (s) => { subs.push(s); return s; },
    listSubscriptions: async () => subs,
    logEvent: async (e) => { events.push(e); },
    listEvents: async () => events,
    counts: async () => ({ unused: rows.filter((r) => r.status === 'UNUSED').length }),
    recentFailures: async (ip) => failures.filter((f) => f === ip).length,
    recordFailure: async (ip) => { failures.push(ip); },
  };
}

const request = (code, device = DEVICE) => {
  const body = L.normalizeCode(code).slice('VENT-PRO-'.length);
  return `VPR1.${body}.${device}.${L.checkSymbol(`${body.replace(/-/g, '')}.${device}`, 'VPR1')}`;
};

test('matches the Python/Kotlin vectors', () => {
  assert.equal(L.publicKeyB64(L.loadPrivateKey(TEST_KEY)), 'A6EHv/POEL4dcN0Y50vAmWfk1jCbpQ1fHdyGZBJVMbg=');
  assert.equal(request('VENT-PRO-LKQX-F93Q-NR9N-KQL7'), 'VPR1.LKQX-F93Q-NR9N-KQL7.ABCDEFGHJKLMNPQR.R');
  const pyLifetime = 'VPL1.eyJkZXYiOiJBQkNERUZHSEpLTE1OUFFSIiwiZXhwIjowLCJpYXQiOjE3MDAwMDAwMDAsImtpZCI6IlZQSy0wMDAxIiwibGlkIjoiTC1URVNUMDAwMDAxIiwibmFtZSI6IlRlc3QgU2hvcCIsInBsYW4iOiJMSUZFVElNRSIsInYiOjF9.UWj_F2U5CI1bgLIyyAjUzB3c-i6UkPx_fHsZp9ggEecnJ94_zh3s6QyAeHSOqJrlJZ62Yp3PtZSm3eLYDnqXBQ';
  assert.equal(L.verifyToken(pyLifetime, L.loadPrivateKey(TEST_KEY)).name, 'Test Shop');
});

test('tokens signed here verify in the Python tool', () => {
  const key = L.loadPrivateKey(TEST_KEY);
  const tok = L.signToken(key, L.makePayload({ plan: 'MONTHLY', device: DEVICE, licensee: 'Shop' }));
  const py = `import sys,base64;sys.path.insert(0,'../licensing/tools');import ventory_license as vl
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PublicKey
print(vl.verify_token(sys.argv[1], Ed25519PublicKey.from_public_bytes(base64.b64decode(sys.argv[2])))['plan'])`;
  const out = execFileSync('python3', ['-c', py, tok, L.publicKeyB64(key)]).toString().trim();
  assert.equal(out, 'MONTHLY');
});

test('codes and requests reject typos', () => {
  const c = L.newCode();
  assert.equal(L.normalizeCode(c.toLowerCase().replace(/-/g, ' ')), c);
  assert.throws(() => L.normalizeCode(c.slice(0, -1) + (c.endsWith('A') ? 'B' : 'A')), /checksum/);
  const r = request(c);
  assert.deepEqual(L.parseRequest(`Hi! ${r} thanks`), { code: c, device: DEVICE });
  assert.throws(() => L.parseRequest(r.slice(0, -1) + (r.endsWith('A') ? 'B' : 'A')), /incomplete/);
});

test('redeem: once per device, reissue on same device, transfer only when asked', async () => {
  const code = L.newCode(); const db = fakeDb([code]); setDb(db);
  const r1 = await svc.redeem({ request: request(code), licensee: 'Rahman Electronics' });
  assert.equal(r1.action, 'REDEEM');
  assert.equal(L.verifyToken(r1.token, L.loadPrivateKey(TEST_KEY)).dev, DEVICE);
  assert.equal(db.rows[0].status, 'REDEEMED');
  const r2 = await svc.redeem({ request: request(code) });
  assert.equal(r2.action, 'REISSUE');
  assert.equal(L.verifyToken(r2.token, L.loadPrivateKey(TEST_KEY)).name, 'Rahman Electronics');
  const other = 'ZZZZZZZZZZZZZZZZ';
  await assert.rejects(svc.redeem({ request: request(code, other) }), /another device/);
  const r3 = await svc.redeem({ request: request(code, other), transfer: true });
  assert.equal(r3.action, 'TRANSFER');
  assert.deepEqual(db.rows[0].previous_devices, [DEVICE]);
  await assert.rejects(svc.redeem({ request: request(L.newCode()) }), /never issued/);
  await svc.setRevoked(db.rows[0].key_id, true);
  await assert.rejects(svc.redeem({ request: request(code, other) }), /revoked/);
});

test('subscriptions, assignment and generation', async () => {
  const db = fakeDb([L.newCode(), L.newCode()]); setDb(db);
  const s = await svc.issueSubscription({ device: DEVICE.toLowerCase(), plan: 'YEARLY' });
  const p = L.verifyToken(s.token, L.loadPrivateKey(TEST_KEY));
  assert.equal(p.exp - p.iat, 366 * 86400);
  await assert.rejects(svc.issueSubscription({ device: 'SHORT', plan: 'MONTHLY' }), /16-symbol/);
  const a = await svc.assignNext('Karim 017');
  assert.equal(a.keyId, 'VPK-0001');
  assert.equal((await svc.assignNext('x')).keyId, 'VPK-0002');
  await assert.rejects(svc.assignNext('y'), /No unused/);
  const g = await svc.generateCodes(3);
  assert.deepEqual([g.from, g.to], [3, 5]);
  assert.deepEqual(g.codes.map((c) => c.keyId), ['VPK-0003', 'VPK-0004', 'VPK-0005']);
  g.codes.forEach((c) => assert.equal(L.normalizeCode(c.code), c.code));
  assert.equal(new Set(db.rows.map((r) => r.code)).size, 5);
});

function mockRes() {
  const res = { statusCode: 200, headers: {}, body: '', setHeader(k, v) { this.headers[k.toLowerCase()] = v; }, end(b) { this.body = b; } };
  return res;
}
const json = (res) => JSON.parse(res.body);

test('API requires login and blocks cross-site POSTs', async () => {
  setDb(fakeDb([L.newCode()]));
  let res = mockRes();
  await adminHandler({ method: 'GET', url: '/api/admin?action=stats', headers: {} }, res);
  assert.equal(res.statusCode, 401);

  res = mockRes();
  await loginHandler({ method: 'POST', url: '/api/login', headers: { 'content-type': 'application/json', 'x-ventory-admin': '1' }, body: { password: 'nope' } }, res);
  assert.equal(res.statusCode, 401);

  res = mockRes();
  await loginHandler({ method: 'POST', url: '/api/login', headers: { 'content-type': 'application/json', 'x-ventory-admin': '1' }, body: { password: 'correct horse battery' } }, res);
  assert.equal(res.statusCode, 200);
  const cookie = res.headers['set-cookie'].split(';')[0];
  assert.match(res.headers['set-cookie'], /HttpOnly; Secure; SameSite=Strict/);

  res = mockRes();
  await adminHandler({ method: 'GET', url: '/api/admin?action=stats', headers: { cookie } }, res);
  assert.equal(json(res).unused, 1);

  res = mockRes(); // form-style POST without header is refused even with cookie
  await adminHandler({ method: 'POST', url: '/api/admin?action=generate', headers: { cookie, 'content-type': 'application/x-www-form-urlencoded' }, body: {} }, res);
  assert.equal(res.statusCode, 405);

  res = mockRes();
  await adminHandler({ method: 'POST', url: '/api/admin?action=redeem', headers: { cookie, 'content-type': 'application/json', 'x-ventory-admin': '1' }, body: { request: 'garbage' } }, res);
  assert.equal(res.statusCode, 400);
  assert.match(json(res).error, /VPR1/);
});

test('session cookie expires and resists tampering', () => {
  const c = sessionCookie().split(';')[0];
  assert.ok(isAuthed({ headers: { cookie: c } }));
  assert.ok(!isAuthed({ headers: { cookie: c.slice(0, -2) + 'xx' } }));
  assert.ok(!isAuthed({ headers: { cookie: c } }, Date.now() + 13 * 3600 * 1000));
});

test('login is rate limited', async () => {
  setDb(fakeDb([]));
  const req = { method: 'POST', url: '/api/login', headers: { 'content-type': 'application/json', 'x-ventory-admin': '1', 'x-forwarded-for': '9.9.9.9' }, body: { password: 'bad' } };
  for (let i = 0; i < 8; i++) await loginHandler(req, mockRes());
  const res = mockRes();
  await loginHandler({ ...req, body: { password: 'correct horse battery' } }, res);
  assert.equal(res.statusCode, 429);
});
