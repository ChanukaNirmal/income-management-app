/**
 * Ledger logic, ported line for line from the Kotlin core so the web app and the Android
 * apps always agree on the figures:
 *   core/.../Models.kt, JsonCodec.kt, Money.kt, DateLabels.kt, CloudStore.kt
 */

export const SOURCE_ME = 'ME';
export const SOURCE_OWNER = 'OWNER';

const MONTHS = [
  'ජනවාරි', 'පෙබරවාරි', 'මාර්තු', 'අප්‍රේල්', 'මැයි', 'ජූනි',
  'ජූලි', 'අගෝස්තු', 'සැප්තැම්බර්', 'ඔක්තෝබර්', 'නොවැම්බර්', 'දෙසැම්බර්'
];

/** "Rs. 1,234.50" — same as Money.format in Kotlin. */
export function money(amount) {
  const n = Number(amount) || 0;
  return 'Rs. ' + n.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

/** "1,234.50" without the prefix, for prefilling inputs. */
export function plainMoney(amount) {
  const n = Number(amount) || 0;
  return n.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

function pad(n) { return String(n).padStart(2, '0'); }

/** Local calendar date as YYYY-MM-DD (never UTC, which would shift a Sri Lankan evening). */
export function today() {
  const d = new Date();
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

export function monthKey(date) {
  return date && date.length >= 7 ? date.slice(0, 7) : today().slice(0, 7);
}

/** "දෙසැම්බර් 2026" */
export function monthLabel(key) {
  const parts = String(key || '').split('-');
  const month = Number(parts[1]);
  if (!parts[0] || !month || month < 1 || month > 12) return key;
  return `${MONTHS[month - 1]} ${parts[0]}`;
}

/** "13 දෙසැ" */
export function shortDate(date) {
  const m = /^(\d{4})-(\d{2})-(\d{2})/.exec(String(date || ''));
  if (!m) return date || '';
  const month = Number(m[2]);
  return `${Number(m[3])} ${MONTHS[month - 1].slice(0, 3)}`;
}

export function isoDate(timestamp) {
  if (!timestamp || timestamp <= 0) return today();
  const d = new Date(Number(timestamp));
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

// ---------------------------------------------------------------- models

export function projectFromJson(o) {
  return {
    id: String(o.id ?? ''),
    date: String(o.date ?? ''),
    description: String(o.description ?? ''),
    amount: Number(o.amount) || 0,
    imported: Boolean(o.imported),
    deleted: Boolean(o.deleted),
    updatedAt: Number(o.updatedAt) || 0,
    createdAt: Number(o.createdAt) || 0
  };
}

export function paymentFromJson(o) {
  const verifiedAt = Number(o.verifiedAt) || 0;
  const date = String(o.date ?? '').trim() ||
    isoDate(verifiedAt || Number(o.claimedAt) || 0 || Number(o.updatedAt) || 0);
  return {
    id: String(o.id ?? ''),
    date,
    amount: Number(o.amount) || 0,
    note: String(o.note ?? ''),
    verified: Boolean(o.verified) || o.status === 'VERIFIED',
    // Older payloads have no createdBy; they were always recorded by the partner.
    createdBy: String(o.createdBy ?? SOURCE_ME),
    verifiedAt,
    deleted: Boolean(o.deleted),
    updatedAt: Number(o.updatedAt) || 0,
    createdAt: Number(o.createdAt ?? o.updatedAt) || 0
  };
}

/**
 * Parses the shared blob. Schema 1 marked each project DUE / CLAIMED / VERIFIED; those flags
 * are converted into payments so old payloads still add up.
 */
export function cloudFromJson(root) {
  const src = root && typeof root === 'object' ? root : {};
  const projects = Array.isArray(src.projects) ? src.projects.filter(Boolean).map(projectFromJson) : [];
  const payments = Array.isArray(src.payments) ? src.payments.filter(Boolean).map(paymentFromJson) : [];

  const schema = Number(src.schema ?? 1);
  if (Array.isArray(src.projects) && schema < 2) {
    for (const o of src.projects) {
      if (!o) continue;
      const status = String(o.status ?? '');
      if (status !== 'CLAIMED' && status !== 'VERIFIED') continue;
      const amount = Number(o.amount) || 0;
      if (amount <= 0) continue;
      const at = status === 'VERIFIED' ? Number(o.verifiedAt) || 0 : Number(o.claimedAt) || 0;
      const id = 'pay_' + String(o.id ?? '');
      if (payments.some((p) => p.id === id)) continue;
      const updatedAt = Number(o.updatedAt) || 0;
      payments.push({
        id,
        date: isoDate(at > 0 ? at : updatedAt),
        amount,
        note: String(o.description ?? ''),
        verified: status === 'VERIFIED',
        createdBy: SOURCE_OWNER,
        verifiedAt: status === 'VERIFIED' ? at : 0,
        deleted: false,
        updatedAt,
        createdAt: at
      });
    }
  }

  return {
    schema: schema || 1,
    agency: String(src.agency ?? 'Max Advertising'),
    updatedAt: Number(src.updatedAt) || 0,
    projects,
    payments
  };
}

/** Writes exactly the shape Kotlin's JsonCodec produces, so the Android apps can read it back. */
export function cloudToJson(state) {
  return {
    schema: state.schema ?? 2,
    agency: state.agency ?? 'Max Advertising',
    updatedAt: state.updatedAt ?? 0,
    projects: (state.projects || []).map((p) => ({
      id: p.id,
      date: p.date,
      description: p.description,
      amount: p.amount,
      imported: Boolean(p.imported),
      deleted: Boolean(p.deleted),
      updatedAt: p.updatedAt,
      createdAt: p.createdAt
    })),
    payments: (state.payments || []).map((p) => ({
      id: p.id,
      date: p.date,
      amount: p.amount,
      note: p.note ?? '',
      verified: Boolean(p.verified),
      createdBy: p.createdBy ?? SOURCE_ME,
      verifiedAt: p.verifiedAt ?? 0,
      deleted: Boolean(p.deleted),
      updatedAt: p.updatedAt ?? 0,
      createdAt: p.createdAt ?? 0
    }))
  };
}

// ---------------------------------------------------------------- totals

export function liveProjects(state) {
  return (state.projects || []).filter((p) => !p.deleted);
}

export function livePayments(state) {
  return (state.payments || []).filter((p) => !p.deleted);
}

/** Everything billed for Max Advertising. */
export function billed(state) {
  return liveProjects(state).reduce((sum, p) => sum + p.amount, 0);
}

/** Money already received and confirmed by the partner app. */
export function paid(state) {
  return livePayments(state).filter((p) => p.verified).reduce((sum, p) => sum + p.amount, 0);
}

/** Recorded by the owner but not confirmed yet. */
export function awaiting(state) {
  return livePayments(state).filter((p) => !p.verified).reduce((sum, p) => sum + p.amount, 0);
}

export function due(state) {
  return billed(state) - paid(state);
}
