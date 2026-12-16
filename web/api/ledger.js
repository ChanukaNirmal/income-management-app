/**
 * The ledger lives in one shared JSON blob that the Android apps also use.
 * The blob host sends no CORS headers, so the browser cannot read it directly.
 * This proxy runs on Vercel, where there is no browser CORS check, and adds the
 * CORS headers the web app needs.
 *
 * GET  /api/ledger  -> the current blob
 * PUT  /api/ledger  -> replace the blob (the body is validated first)
 *
 * The blob id can be overridden with the LEDGER_BLOB_ID environment variable.
 */

const BLOB_BASE = 'https://superjsonblob.com/api/jsonBlob';
const DEFAULT_BLOB_ID = '972f20ae-531c-468a-9b62-c8e441c439fc';

function blobId() {
  return process.env.LEDGER_BLOB_ID || DEFAULT_BLOB_ID;
}

function cors(origin) {
  // The data is the owner's own ledger and holds no bank details, so any origin may read it.
  return {
    'Access-Control-Allow-Origin': origin || '*',
    'Access-Control-Allow-Methods': 'GET, PUT, OPTIONS',
    'Access-Control-Allow-Headers': 'Content-Type',
    'Access-Control-Max-Age': '86400',
    Vary: 'Origin',
    'Cache-Control': 'no-store'
  };
}

function send(res, status, body, origin, extra) {
  res.statusCode = status;
  res.setHeader('Content-Type', 'application/json; charset=utf-8');
  const headers = cors(origin);
  Object.keys(headers).forEach((k) => res.setHeader(k, headers[k]));
  if (extra) Object.keys(extra).forEach((k) => res.setHeader(k, extra[k]));
  res.end(typeof body === 'string' ? body : JSON.stringify(body));
}

function readBody(req) {
  return new Promise((resolve, reject) => {
    if (req.body !== undefined && req.body !== null) {
      // Vercel may already have parsed the body.
      resolve(typeof req.body === 'string' ? req.body : JSON.stringify(req.body));
      return;
    }
    let raw = '';
    req.on('data', (chunk) => {
      raw += chunk;
      if (raw.length > 5_000_000) {
        reject(new Error('Payload too large'));
        req.destroy();
      }
    });
    req.on('end', () => resolve(raw));
    req.on('error', reject);
  });
}

/** Rejects anything that is not a recognisable ledger, so a bad write cannot wipe the books. */
function validate(text) {
  let data;
  try {
    data = JSON.parse(text);
  } catch {
    return { error: 'Body is not valid JSON' };
  }
  if (!data || typeof data !== 'object' || Array.isArray(data)) {
    return { error: 'Body must be a JSON object' };
  }
  if (!Array.isArray(data.projects) || !Array.isArray(data.payments)) {
    return { error: 'projects and payments must be arrays' };
  }
  const badProject = data.projects.find(
    (p) => !p || typeof p.id !== 'string' || !p.id || typeof p.amount !== 'number' || !isFinite(p.amount)
  );
  if (badProject) return { error: 'A project is missing its id or amount' };
  const badPayment = data.payments.find(
    (p) => !p || typeof p.id !== 'string' || !p.id || typeof p.amount !== 'number' || !isFinite(p.amount)
  );
  if (badPayment) return { error: 'A payment is missing its id or amount' };
  if (data.projects.length > 20000 || data.payments.length > 20000) {
    return { error: 'Too many records' };
  }
  return { data };
}

module.exports = async function handler(req, res) {
  const origin = req.headers.origin;

  if (req.method === 'OPTIONS') {
    res.statusCode = 204;
    const headers = cors(origin);
    Object.keys(headers).forEach((k) => res.setHeader(k, headers[k]));
    res.end();
    return;
  }

  const url = `${BLOB_BASE}/${encodeURIComponent(blobId())}`;

  try {
    if (req.method === 'GET') {
      const upstream = await fetch(url, {
        headers: { Accept: 'application/json' },
        cache: 'no-store'
      });
      const text = await upstream.text();
      if (!upstream.ok) {
        return send(res, 502, { error: `Cloud server returned HTTP ${upstream.status}` }, origin);
      }
      return send(res, 200, text, origin);
    }

    if (req.method === 'PUT') {
      const raw = await readBody(req);
      const checked = validate(raw);
      if (checked.error) return send(res, 400, { error: checked.error }, origin);

      const upstream = await fetch(url, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json; charset=utf-8', Accept: 'application/json' },
        body: raw,
        cache: 'no-store'
      });
      const text = await upstream.text();
      if (!upstream.ok) {
        return send(res, 502, { error: `Cloud server returned HTTP ${upstream.status}` }, origin);
      }
      return send(res, 200, text || '{}', origin);
    }

    return send(res, 405, { error: 'Method not allowed' }, origin, { Allow: 'GET, PUT, OPTIONS' });
  } catch (err) {
    const message = err && err.message ? err.message : 'Cloud request failed';
    return send(res, 502, { error: message.slice(0, 160) }, origin);
  }
};
