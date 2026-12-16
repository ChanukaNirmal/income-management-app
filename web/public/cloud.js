/**
 * Talks to the Vercel proxy in api/ledger.js, which in turn talks to the shared JSON blob.
 * Read-modify-write is retried the same way CloudStore.update does, because the partner's
 * phone may write at the same moment.
 */

import { cloudFromJson, cloudToJson, SOURCE_OWNER } from './ledger.js';

const ENDPOINT = '/api/ledger';
const TIMEOUT_MS = 25000;

async function request(method, body) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), TIMEOUT_MS);
  try {
    const res = await fetch(ENDPOINT, {
      method,
      headers: body
        ? { 'Content-Type': 'application/json', Accept: 'application/json' }
        : { Accept: 'application/json' },
      body: body ? JSON.stringify(body) : undefined,
      signal: controller.signal,
      cache: 'no-store'
    });
    const text = await res.text();
    if (!res.ok) {
      let message = `Cloud server returned HTTP ${res.status}`;
      try {
        const parsed = JSON.parse(text);
        if (parsed && parsed.error) message = parsed.error;
      } catch { /* keep the status message */ }
      throw new Error(message);
    }
    if (!text.trim()) throw new Error('Cloud server returned an empty response');
    return JSON.parse(text);
  } catch (err) {
    if (err.name === 'AbortError') throw new Error('Cloud connection timed out');
    throw err;
  } finally {
    clearTimeout(timer);
  }
}

export async function fetchCloud() {
  return cloudFromJson(await request('GET'));
}

/**
 * Applies `transform` to the freshest copy of the cloud and writes it back.
 * Retried three times so a simultaneous write from the partner's phone is not lost.
 */
export async function updateCloud(transform) {
  let lastError;
  for (let attempt = 0; attempt < 3; attempt += 1) {
    try {
      const current = await fetchCloud();
      const changed = transform(current) ?? current;
      const next = {
        ...changed,
        schema: 2,
        agency: 'Max Advertising',
        updatedAt: Date.now()
      };
      await request('PUT', cloudToJson(next));
      return next;
    } catch (err) {
      lastError = err;
      if (attempt < 2) await new Promise((r) => setTimeout(r, 600 * (attempt + 1)));
    }
  }
  throw lastError || new Error('Cloud request failed');
}

// ---------------------------------------------------------------- mutations
// These mirror AgencyRepository in the Android agency app.

let idCounter = 0;
function newId(prefix) {
  idCounter += 1;
  const random = globalThis.crypto?.randomUUID
    ? globalThis.crypto.randomUUID().replace(/-/g, '').slice(0, 6)
    : Math.random().toString(36).slice(2, 8);
  return `${prefix}_${Date.now()}${idCounter}_${random}`;
}

/** Owner records a lump sum he paid; the partner app verifies it against the bank SMS. */
export async function recordPayment(amountValue, note, existingState) {
  const value = Number(amountValue);
  if (!(value > 0)) throw new Error('වලංගු මුදලක් ඇතුළත් කරන්න');
  const todayStr = todayIso();
  // The same amount on the same day is a repeat tap, not a second payment.
  const already = (existingState?.payments || []).filter((p) => !p.deleted)
    .some((p) => p.date === todayStr && Math.abs(p.amount - value) < 0.01);
  if (already) return null;

  return updateCloud((state) => {
    const duplicate = state.payments.filter((p) => !p.deleted)
      .some((p) => p.date === todayStr && Math.abs(p.amount - value) < 0.01);
    if (duplicate) return state;
    const now = Date.now();
    const payment = {
      id: newId('pay_owner'),
      date: todayStr,
      amount: value,
      note: (note || '').trim() || 'Max Advertising ගෙවීම',
      verified: false,
      createdBy: SOURCE_OWNER,
      verifiedAt: 0,
      deleted: false,
      updatedAt: now,
      createdAt: now
    };
    return { ...state, payments: [...state.payments, payment] };
  });
}

/** Owner edits a payment; the partner app will ask for confirmation again. */
export async function updatePayment(id, amountValue, note) {
  const value = Number(amountValue);
  if (!(value > 0)) throw new Error('වලංගු මුදලක් ඇතුළත් කරන්න');
  return updateCloud((state) => ({
    ...state,
    payments: state.payments.map((p) => {
      if (p.id !== id) return p;
      if (p.verified) return p;
      return {
        ...p,
        amount: value,
        note: (note || '').trim() || p.note,
        updatedAt: Date.now()
      };
    })
  }));
}

/** A tombstone, so the deletion reaches the partner app too. */
export async function deletePayment(id) {
  return updateCloud((state) => ({
    ...state,
    payments: state.payments.map((p) =>
      p.id === id ? { ...p, deleted: true, updatedAt: Date.now() } : p
    )
  }));
}

function todayIso() {
  const d = new Date();
  const pad = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}
