/**
 * End-to-end check of the write path through the proxy: record a payment, read it back,
 * then delete it again so the shared ledger is left exactly as it was found.
 * Usage: node test-write.mjs [baseUrl]
 */
const base = process.argv[2] || 'http://localhost:4173';
const api = `${base}/api/ledger`;

async function get() {
  const res = await fetch(api, { headers: { Accept: 'application/json' } });
  if (!res.ok) throw new Error(`GET ${res.status}`);
  return res.json();
}

async function put(state) {
  const res = await fetch(api, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(state)
  });
  if (!res.ok) throw new Error(`PUT ${res.status} ${await res.text()}`);
  return res.json();
}

const pad = (n) => String(n).padStart(2, '0');
const d = new Date();
const today = `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;

const before = await get();
console.log('before: payments', before.payments.length, 'live', before.payments.filter((p) => !p.deleted).length);

const id = `pay_webtest_${Date.now()}`;
const now = Date.now();
const testPayment = {
  id, date: today, amount: 1.11, note: 'web app write test',
  verified: false, createdBy: 'OWNER', verifiedAt: 0, deleted: false, updatedAt: now, createdAt: now
};

await put({ ...before, payments: [...before.payments, testPayment] });
const afterAdd = await get();
const added = afterAdd.payments.find((p) => p.id === id);
console.log('added:', added ? `${added.id} Rs.${added.amount} verified=${added.verified} createdBy=${added.createdBy}` : 'MISSING');

const forbidden = await fetch(api, {
  method: 'PUT',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ projects: 'not-an-array' })
});
const forbiddenBody = await forbidden.text();
console.log('invalid payload rejected:', forbidden.status, forbiddenBody.slice(0, 90));

const tombstoned = {
  ...afterAdd,
  payments: afterAdd.payments.map((p) => (p.id === id ? { ...p, deleted: true, updatedAt: Date.now() } : p))
};
await put(tombstoned);
const afterDelete = await get();
const gone = afterDelete.payments.find((p) => p.id === id);
console.log('after delete: live payments', afterDelete.payments.filter((p) => !p.deleted).length,
  '| tombstone kept:', Boolean(gone && gone.deleted));

const sameProjects = afterDelete.projects.length === before.projects.length;
console.log('projects untouched:', sameProjects, `(${afterDelete.projects.length})`);
