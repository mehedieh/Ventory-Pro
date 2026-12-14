// Ventory Pro license format. Byte-compatible with licensing/tools/ventory_license.py
// and the app's LicenseCodec.kt.
import crypto from 'node:crypto';

export const ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
const CODE_PREFIX = 'VENT-PRO-';
export const PLANS = ['LIFETIME', 'MONTHLY', 'YEARLY'];
export const PLAN_DAYS = { MONTHLY: 31, YEARLY: 366 };

export class LicenseError extends Error {}

export function checkSymbol(body, domain) {
  const d = crypto.createHash('sha256').update(`${domain}|${body}`, 'ascii').digest();
  return ALPHABET[d[0] % 32];
}

export function newCode() {
  let body = '';
  for (let i = 0; i < 15; i++) body += ALPHABET[crypto.randomInt(32)];
  body += checkSymbol(body, 'VENT-PRO');
  return CODE_PREFIX + body.match(/.{4}/g).join('-');
}

export function normalizeCode(raw) {
  let s = String(raw || '').toUpperCase().replace(/[^A-Z0-9]/g, '');
  if (s.startsWith('VENTPRO')) s = s.slice(7);
  if (s.length !== 16 || [...s].some((c) => !ALPHABET.includes(c))) throw new LicenseError('Activation code must be 16 symbols (no O, 0, I or 1).');
  if (checkSymbol(s.slice(0, 15), 'VENT-PRO') !== s[15]) throw new LicenseError('Activation code checksum is wrong (typo?).');
  return CODE_PREFIX + s.match(/.{4}/g).join('-');
}

export const codeHash = (code) => crypto.createHash('sha256').update(normalizeCode(code)).digest('hex');

export function validDeviceId(id) {
  const d = String(id || '').trim().toUpperCase();
  if (d.length !== 16 || [...d].some((c) => !ALPHABET.includes(c))) throw new LicenseError('Device ID must be the 16-symbol ID shown on the customer\'s Premium screen.');
  return d;
}

/** Parse "VPR1.<code body>.<device>.<check>" (whitespace / surrounding text tolerated). */
export function parseRequest(text) {
  const m = String(text || '').match(/VPR1\.[A-Za-z0-9-]+\.[A-Za-z0-9]+\.[A-Za-z0-9]/);
  if (!m) throw new LicenseError('No activation request found. It starts with VPR1.');
  const [, body, device, chk] = m[0].split('.');
  const code = normalizeCode(body);
  const dev = validDeviceId(device);
  if (checkSymbol(`${body.replace(/-/g, '').toUpperCase()}.${dev}`, 'VPR1') !== chk.toUpperCase()) {
    throw new LicenseError('Activation request is incomplete or was changed. Ask the customer to copy it again.');
  }
  return { code, device: dev };
}

const b64u = (buf) => Buffer.from(buf).toString('base64url');

export function loadPrivateKey(pem) {
  if (!pem) throw new Error('LICENSE_SIGNING_KEY is not configured');
  const key = crypto.createPrivateKey(pem.includes('\\n') ? pem.replace(/\\n/g, '\n') : pem);
  if (key.asymmetricKeyType !== 'ed25519') throw new Error('LICENSE_SIGNING_KEY is not an Ed25519 key');
  return key;
}

export function publicKeyB64(privateKey) {
  const der = crypto.createPublicKey(privateKey).export({ format: 'der', type: 'spki' });
  return der.subarray(der.length - 32).toString('base64');
}

export function makePayload({ plan, device, keyId, days, licensee, now = Date.now() }) {
  if (!PLANS.includes(plan)) throw new LicenseError('Unknown plan');
  const iat = Math.floor(now / 1000);
  const payload = {
    v: 1,
    lid: 'L-' + crypto.randomBytes(6).toString('hex').toUpperCase(),
    plan,
    dev: validDeviceId(device),
    iat,
    exp: plan === 'LIFETIME' ? 0 : iat + Math.round((days || PLAN_DAYS[plan]) * 86400),
  };
  if (keyId) payload.kid = keyId;
  if (licensee) payload.name = String(licensee).slice(0, 60);
  return payload;
}

export function signToken(privateKey, payload) {
  const body = b64u(JSON.stringify(payload));
  const signed = `VPL1.${body}`;
  return `${signed}.${b64u(crypto.sign(null, Buffer.from(signed, 'ascii'), privateKey))}`;
}

export function verifyToken(token, privateOrPublicKey) {
  const parts = String(token || '').trim().split('.');
  if (parts.length !== 3 || parts[0] !== 'VPL1') throw new LicenseError('Not a Ventory Pro license key');
  const pub = crypto.createPublicKey(privateOrPublicKey);
  const ok = crypto.verify(null, Buffer.from(`${parts[0]}.${parts[1]}`, 'ascii'), pub, Buffer.from(parts[2], 'base64url'));
  if (!ok) throw new LicenseError('Signature is NOT valid for this signing key');
  return JSON.parse(Buffer.from(parts[1], 'base64url').toString('utf8'));
}

export const activationLink = (token) => `ventorypro://activate?license=${encodeURIComponent(token)}`;
