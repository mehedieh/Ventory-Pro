const $ = (id) => document.getElementById(id);
const el = (tag, cls, text) => { const e = document.createElement(tag); if (cls) e.className = cls; if (text != null) e.textContent = text; return e; };

async function api(action, data) {
  const opts = data === undefined ? {} : {
    method: 'POST', headers: { 'Content-Type': 'application/json', 'X-Ventory-Admin': '1' }, body: JSON.stringify(data),
  };
  const res = await fetch(`/api/admin?action=${action}`, { credentials: 'same-origin', ...opts });
  const body = await res.json().catch(() => ({}));
  if (res.status === 401) { showLogin(); throw new Error('Please sign in'); }
  if (!res.ok) throw new Error(body.error || `Error ${res.status}`);
  return body;
}

let toastTimer;
function toast(msg) {
  const t = $('toast'); t.textContent = msg; t.classList.remove('hidden');
  clearTimeout(toastTimer); toastTimer = setTimeout(() => t.classList.add('hidden'), 2600);
}
async function copy(text, label = 'Copied') {
  try { await navigator.clipboard.writeText(text); toast(label); }
  catch { prompt('Copy this:', text); }
}
async function share(text) {
  if (navigator.share) { try { await navigator.share({ text }); return; } catch { return; } }
  copy(text);
}
const fmt = (iso) => iso ? new Date(iso).toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' }) : '';
function note(target, kind, text) { target.className = `note ${kind}`; target.textContent = text; target.classList.remove('hidden'); }

/* ---------------- auth ---------------- */
function showLogin() { $('login').classList.remove('hidden'); $('app').classList.add('hidden'); $('tabs').classList.add('hidden'); }
function showApp() { $('login').classList.add('hidden'); $('app').classList.remove('hidden'); $('tabs').classList.remove('hidden'); refreshStats(); }

$('loginBtn').onclick = async () => {
  $('loginErr').classList.add('hidden');
  $('loginBtn').disabled = true;
  try {
    const res = await fetch('/api/login', { method: 'POST', headers: { 'Content-Type': 'application/json', 'X-Ventory-Admin': '1' }, body: JSON.stringify({ password: $('pw').value }) });
    const body = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(body.error || 'Sign-in failed');
    $('pw').value = ''; showApp();
  } catch (e) { note($('loginErr'), 'bad', e.message); }
  finally { $('loginBtn').disabled = false; }
};
$('pw').addEventListener('keydown', (e) => { if (e.key === 'Enter') $('loginBtn').click(); });
$('logoutBtn').onclick = async () => { await fetch('/api/logout', { method: 'POST' }); showLogin(); };

/* ---------------- tabs ---------------- */
const tabs = ['activate', 'subs', 'codes', 'tools'];
document.querySelectorAll('#tabs button').forEach((b) => b.onclick = () => {
  document.querySelectorAll('#tabs button').forEach((x) => x.classList.toggle('on', x === b));
  tabs.forEach((t) => $(`tab-${t}`).classList.toggle('hidden', t !== b.dataset.t));
  $('result').classList.add('hidden');
  if (b.dataset.t === 'codes') loadCodes();
  if (b.dataset.t === 'subs') loadSubs();
  if (b.dataset.t === 'tools') loadTools();
  window.scrollTo({ top: 0 });
});

async function refreshStats() {
  try {
    const s = await api('stats');
    $('sUnused').textContent = s.unused; $('sRedeemed').textContent = s.redeemed; $('sSubs').textContent = s.activeSubscriptions;
  } catch { /* handled */ }
}

/* ---------------- result card ---------------- */
let lastMsg = '', lastKey = '';
function showResult(r, title, sub) {
  lastKey = r.token;
  lastMsg = `Your Ventory Pro license key:\n\n${r.token}\n\nOpen Ventory Pro → Settings → Premium → paste this into Step 2 → tap Activate. It works offline.`;
  $('resTitle').textContent = title; $('resSub').textContent = sub; $('resKey').textContent = r.token;
  $('result').classList.remove('hidden');
  $('result').scrollIntoView({ behavior: 'smooth', block: 'start' });
  refreshStats();
}
$('copyMsg').onclick = () => copy(lastMsg, 'Message copied');
$('copyKey').onclick = () => copy(lastKey, 'Key copied');
$('shareBtn').onclick = () => share(lastMsg);
$('waBtn').onclick = () => window.open(`https://wa.me/?text=${encodeURIComponent(lastMsg)}`, '_blank', 'noopener');

/* ---------------- give a code ---------------- */
let giveMsg = '';
$('giveBtn').onclick = async () => {
  $('giveBtn').disabled = true;
  try {
    const r = await api('assignNext', { assignedTo: $('buyer').value });
    giveMsg = `Your Ventory Pro activation code:\n${r.code}\n\nOpen Ventory Pro → Settings → Premium → enter this code in Step 1 → tap "Send to developer" and send me the request.`;
    $('giveCode').textContent = `${r.keyId} · ${r.assignedTo}\n${r.code}`;
    $('giveOut').classList.remove('hidden');
    refreshStats();
  } catch (e) { toast(e.message); }
  finally { $('giveBtn').disabled = false; }
};
$('giveCopy').onclick = () => copy(giveMsg, 'Message copied');
$('giveShare').onclick = () => share(giveMsg);

/* ---------------- redeem ---------------- */
let previewTimer, previewOk = false;
$('req').addEventListener('input', () => { clearTimeout(previewTimer); previewTimer = setTimeout(runPreview, 350); });
$('pasteReq').onclick = async () => {
  try { $('req').value = await navigator.clipboard.readText(); runPreview(); } catch { toast('Long-press the box and paste instead'); }
};
async function runPreview() {
  const box = $('preview'); previewOk = false; $('redeemBtn').disabled = true; $('transferRow').classList.add('hidden'); $('transfer').checked = false;
  const v = $('req').value.trim();
  if (!v) { box.classList.add('hidden'); return; }
  try {
    const p = await api('preview', { request: v });
    if (!p.known) return note(box, 'bad', `Code ${p.code} was never issued by you. Do not activate.`);
    if (p.status === 'REVOKED') return note(box, 'bad', `${p.keyId} is revoked.`);
    if (p.status === 'UNUSED') { note(box, 'ok', `${p.keyId} · unused ✓  Device ${p.device}${p.assignedTo ? ` · given to ${p.assignedTo}` : ''}`); previewOk = true; }
    else if (p.boundDevice === p.device) { note(box, 'ok', `${p.keyId} is already active on this same phone. A new key will be issued (reinstall).`); previewOk = true; }
    else {
      note(box, 'warn', `${p.keyId} is already active on another phone (${p.boundDevice}${p.licensee ? `, ${p.licensee}` : ''}). Only continue if the same customer changed phones.`);
      $('transferRow').classList.remove('hidden');
    }
    if (p.licensee && !$('licensee').value) $('licensee').value = p.licensee;
    else if (p.assignedTo && !$('licensee').value) $('licensee').value = p.assignedTo;
  } catch (e) { note(box, 'bad', e.message); }
  $('redeemBtn').disabled = !previewOk;
}
$('transfer').onchange = () => { $('redeemBtn').disabled = !$('transfer').checked; };
$('redeemBtn').onclick = async () => {
  $('redeemBtn').disabled = true;
  try {
    const r = await api('redeem', { request: $('req').value, licensee: $('licensee').value, transfer: $('transfer').checked });
    const what = { REDEEM: 'Activated', REISSUE: 'Re-issued (same phone)', TRANSFER: 'Moved to new phone' }[r.action] || r.action;
    showResult(r, 'Lifetime license key ready', `${what} · ${r.keyId} · device ${r.device}`);
    $('req').value = ''; $('licensee').value = ''; $('preview').classList.add('hidden'); $('transferRow').classList.add('hidden');
  } catch (e) { toast(e.message); $('redeemBtn').disabled = false; }
};

/* ---------------- subscriptions ---------------- */
$('dev').addEventListener('input', () => { $('dev').value = $('dev').value.toUpperCase().replace(/[^A-Z0-9]/g, ''); });
$('issueBtn').onclick = async () => {
  $('issueBtn').disabled = true;
  try {
    const r = await api('issue', { device: $('dev').value, plan: $('plan').value, days: $('days').value || undefined, licensee: $('subName').value });
    showResult(r, `${r.plan === 'MONTHLY' ? 'Monthly' : 'Yearly'} subscription key ready`, `Device ${r.device} · valid until ${new Date(r.expiresAt).toLocaleDateString()}`);
    $('dev').value = ''; $('days').value = ''; $('subName').value = '';
    loadSubs();
  } catch (e) { toast(e.message); }
  finally { $('issueBtn').disabled = false; }
};
async function loadSubs() {
  const list = $('subList'); list.textContent = '';
  try {
    const rows = await api('subscriptions');
    if (!rows.length) list.append(el('p', 'muted', 'No subscriptions yet.'));
    rows.forEach((s) => {
      const left = Math.ceil((new Date(s.expires_at) - Date.now()) / 86400000);
      const it = el('div', 'item');
      const top = el('div', 'top');
      top.append(el('b', null, s.licensee || s.device_id), el('span', `tag ${left > 0 ? 'UNUSED' : 'REVOKED'}`, left > 0 ? `${left} days left` : 'Expired'));
      it.append(top, el('div', 'muted mono', `${s.plan} · ${s.device_id} · until ${fmt(s.expires_at)}`));
      list.append(it);
    });
  } catch (e) { list.append(el('p', 'muted', e.message)); }
}

/* ---------------- codes ---------------- */
let codeStatus = 'UNUSED', codeTimer;
document.querySelectorAll('#codeFilter button').forEach((b) => b.onclick = () => {
  document.querySelectorAll('#codeFilter button').forEach((x) => x.classList.toggle('on', x === b));
  codeStatus = b.dataset.s; loadCodes();
});
$('codeQ').addEventListener('input', () => { clearTimeout(codeTimer); codeTimer = setTimeout(loadCodes, 300); });
async function loadCodes() {
  const list = $('codeList'); list.textContent = '';
  try {
    const rows = await api(`codes&status=${codeStatus}&q=${encodeURIComponent($('codeQ').value)}`);
    if (!rows.length) list.append(el('p', 'muted', 'No codes here.'));
    rows.forEach((c) => {
      const it = el('div', 'item');
      const top = el('div', 'top');
      top.append(el('b', null, c.key_id), el('span', `tag ${c.status}`, c.status === 'REDEEMED' ? 'ACTIVATED' : c.status));
      const code = el('div', 'mono', c.code); code.style.margin = '4px 0'; code.style.cursor = 'pointer';
      code.onclick = () => copy(c.code, 'Code copied');
      it.append(top, code);
      const info = [c.assigned_to && `Given to ${c.assigned_to}`, c.licensee && `Licensee ${c.licensee}`, c.device_id && `Device ${c.device_id}`, c.redeemed_at && `Activated ${fmt(c.redeemed_at)}`].filter(Boolean).join(' · ');
      if (info) it.append(el('div', 'muted', info));
      const actions = el('div', 'row'); actions.style.marginTop = '8px';
      const edit = el('button', 'soft', 'Note'); edit.onclick = async () => {
        const v = prompt('Given to (name / phone):', c.assigned_to || ''); if (v === null) return;
        try { await api('setAssigned', { keyId: c.key_id, assignedTo: v }); loadCodes(); } catch (e) { toast(e.message); }
      };
      const rev = el('button', c.status === 'REVOKED' ? 'soft' : 'danger', c.status === 'REVOKED' ? 'Restore' : 'Revoke');
      rev.onclick = async () => {
        if (c.status !== 'REVOKED' && !confirm(`Revoke ${c.key_id}? It can no longer be activated or moved. A phone that is already activated keeps working offline.`)) return;
        try { await api('revoke', { keyId: c.key_id, revoked: c.status !== 'REVOKED' }); loadCodes(); refreshStats(); } catch (e) { toast(e.message); }
      };
      actions.append(edit, rev); it.append(actions);
      list.append(it);
    });
  } catch (e) { list.append(el('p', 'muted', e.message)); }
}

/* ---------------- create codes ---------------- */
let newText = '';
async function createCodes(n) {
  if (!Number.isInteger(n) || n < 1 || n > 500) { toast('Enter a number from 1 to 500'); return null; }
  if (!confirm(`Create ${n} new activation code${n > 1 ? 's' : ''}?`)) return null;
  const r = await api('generate', { count: n });
  refreshStats();
  return r;
}
$('newBtn').onclick = async () => {
  $('newBtn').disabled = true;
  try {
    const r = await createCodes(Number($('newCount').value));
    if (!r) return;
    newText = r.codes.map((c) => `${c.keyId}  ${c.code}`).join('\n');
    $('newList').textContent = newText;
    $('newOut').classList.remove('hidden');
    toast(`Created ${r.generated} codes`);
    loadCodes();
  } catch (e) { toast(e.message); }
  finally { $('newBtn').disabled = false; }
};
$('newCopy').onclick = () => copy(newText, 'All codes copied');
$('newShare').onclick = () => share(newText);

/* ---------------- tools ---------------- */
$('verifyBtn').onclick = async () => {
  const out = $('verifyOut'); out.textContent = '';
  try {
    const r = await api('verify', { token: $('verifyIn').value });
    const p = r.payload;
    const lines = [`Valid ✓  ${p.plan}`, `Device ${p.dev}`, `License ${p.lid}${p.kid ? ` · ${p.kid}` : ''}`, `Issued ${new Date(p.iat * 1000).toLocaleString()}`,
      p.exp ? `Expires ${new Date(p.exp * 1000).toLocaleString()}` : 'Never expires', p.name ? `Name ${p.name}` : ''].filter(Boolean);
    const n = el('div'); note(n, 'ok', lines.join('\n')); n.style.whiteSpace = 'pre-line'; out.append(n);
  } catch (e) { const n = el('div'); note(n, 'bad', e.message); out.append(n); }
};
$('genBtn').onclick = async () => {
  try {
    const r = await createCodes(Number($('genCount').value));
    if (r) toast(`Created ${r.codes[0].keyId} to ${r.codes[r.codes.length - 1].keyId}. See the Codes tab.`);
  } catch (e) { toast(e.message); }
};
async function loadTools() {
  try { $('pubKey').textContent = (await api('publickey')).publicKey; } catch { /* */ }
  const ev = $('events'); ev.textContent = '';
  try {
    (await api('events')).forEach((e) => {
      const it = el('div', 'item');
      it.append(el('b', null, e.action), el('div', 'muted', [fmt(e.at), e.key_id, e.device_id, e.detail?.licensee || e.detail?.assigned_to].filter(Boolean).join(' · ')));
      ev.append(it);
    });
  } catch (e) { ev.append(el('p', 'muted', e.message)); }
}

/* ---------------- boot ---------------- */
(async () => {
  const r = await fetch('/api/admin?action=me', { credentials: 'same-origin' });
  if (r.ok) showApp(); else showLogin();
})();
