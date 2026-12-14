// License business logic: same rules as scripts/sign_license.py, but backed by Supabase.
import { db } from './db.js';
import {
  LicenseError, activationLink, codeHash, loadPrivateKey, makePayload, newCode, normalizeCode,
  parseRequest, publicKeyB64, signToken, validDeviceId, verifyToken,
} from './license.js';

const key = () => loadPrivateKey(process.env.LICENSE_SIGNING_KEY);
const result = (token, extra) => ({ token, link: activationLink(token), ...extra });

export async function redeem({ request, licensee, transfer = false }) {
  const { code, device } = parseRequest(request);
  const row = await db().findCodeByHash(codeHash(code));
  if (!row) throw new LicenseError('This code was never issued. Check for typos or a fake code.');
  if (row.status === 'REVOKED') throw new LicenseError(`${row.key_id} has been revoked.`);
  if (row.status === 'REDEEMED' && row.device_id !== device && !transfer) {
    throw new LicenseError(`${row.key_id} is already active on another device (${row.device_id}). Only use "Move to new phone" if this is the same customer.`);
  }
  const payload = makePayload({ plan: 'LIFETIME', device, keyId: row.key_id, licensee: licensee || row.licensee });
  const token = signToken(key(), payload);
  const now = new Date().toISOString();
  const action = row.status === 'UNUSED' ? 'REDEEM' : row.device_id === device ? 'REISSUE' : 'TRANSFER';
  const prevDevice = row.device_id;
  let updated;
  if (row.status === 'UNUSED') {
    updated = await db().updateCode(row.id, {
      status: 'REDEEMED', redeemed_at: now, device_id: device, license_id: payload.lid, licensee: payload.name || null,
    }, 'UNUSED');
    if (!updated) throw new LicenseError('This code was just redeemed by another request. Refresh and check.');
  } else {
    const moved = prevDevice !== device;
    updated = await db().updateCode(row.id, {
      device_id: device, license_id: payload.lid, licensee: payload.name || row.licensee,
      previous_devices: moved ? [...(row.previous_devices || []), prevDevice] : row.previous_devices,
      ...(moved ? { redeemed_at: now } : {}),
    });
  }
  await db().logEvent({ action, key_id: row.key_id, device_id: device, license_id: payload.lid, detail: { licensee: payload.name || '' } });
  return result(token, { action, keyId: row.key_id, device, plan: 'LIFETIME', licensee: payload.name || '' });
}

export async function issueSubscription({ device, plan, days, licensee }) {
  if (!['MONTHLY', 'YEARLY'].includes(plan)) throw new LicenseError('Plan must be MONTHLY or YEARLY');
  const d = days ? Number(days) : undefined;
  if (d !== undefined && (!Number.isFinite(d) || d < 1 || d > 3700)) throw new LicenseError('Days must be between 1 and 3700');
  const payload = makePayload({ plan, device: validDeviceId(device), days: d, licensee });
  const token = signToken(key(), payload);
  await db().insertSubscription({
    license_id: payload.lid, plan, device_id: payload.dev, licensee: payload.name || '',
    expires_at: new Date(payload.exp * 1000).toISOString(),
  });
  await db().logEvent({ action: 'ISSUE_' + plan, device_id: payload.dev, license_id: payload.lid, detail: { days: d || null, licensee: payload.name || '' } });
  return result(token, { action: 'ISSUE', plan, device: payload.dev, expiresAt: payload.exp * 1000, licensee: payload.name || '' });
}

export function inspect(token) {
  const p = verifyToken(token, key());
  return { valid: true, payload: p };
}

/** Describe a request without changing anything (preview before redeeming). */
export async function preview(request) {
  const { code, device } = parseRequest(request);
  const row = await db().findCodeByHash(codeHash(code));
  if (!row) return { code, device, known: false };
  return { code, device, known: true, keyId: row.key_id, status: row.status, boundDevice: row.device_id, licensee: row.licensee, assignedTo: row.assigned_to };
}

export async function assignNext(assignedTo) {
  const row = await db().nextUnassigned();
  if (!row) throw new LicenseError('No unused codes left. Generate more.');
  const name = String(assignedTo || '').trim().slice(0, 80) || 'Reserved';
  const updated = await db().updateCode(row.id, { assigned_to: name }, 'UNUSED');
  if (!updated) throw new LicenseError('That code was just taken; try again.');
  await db().logEvent({ action: 'ASSIGN', key_id: row.key_id, detail: { assigned_to: name } });
  return { keyId: row.key_id, code: row.code, assignedTo: name };
}

export async function setAssigned(keyId, assignedTo) {
  const row = await db().findCodeByKeyId(keyId);
  if (!row) throw new LicenseError('Code not found');
  await db().updateCode(row.id, { assigned_to: String(assignedTo || '').slice(0, 80) });
  return { ok: true };
}

export async function setRevoked(keyId, revoked) {
  const row = await db().findCodeByKeyId(keyId);
  if (!row) throw new LicenseError('Code not found');
  const status = revoked ? 'REVOKED' : (row.device_id ? 'REDEEMED' : 'UNUSED');
  await db().updateCode(row.id, { status });
  await db().logEvent({ action: revoked ? 'REVOKE' : 'UNREVOKE', key_id: keyId });
  return { ok: true, status };
}

export async function generateCodes(count) {
  const n = Number(count);
  if (!Number.isInteger(n) || n < 1 || n > 500) throw new LicenseError('Generate between 1 and 500 codes at a time');
  const start = await db().maxSerial();
  const rows = [];
  const seen = new Set();
  while (rows.length < n) {
    const code = newCode();
    if (seen.has(code)) continue;
    seen.add(code);
    const serial = start + rows.length + 1;
    rows.push({ serial, key_id: `VPK-${String(serial).padStart(4, '0')}`, code, code_hash: codeHash(code), license_type: 'LIFETIME' });
  }
  await db().insertCodes(rows);
  await db().logEvent({ action: 'GENERATE', detail: { count: n, from: start + 1 } });
  return { generated: n, from: start + 1, to: start + n, codes: rows.map((r) => ({ keyId: r.key_id, code: r.code })) };
}

export function publicKey() { return publicKeyB64(key()); }
export { normalizeCode };
