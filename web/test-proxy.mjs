// Local harness: runs the Vercel-style handler against a fake req/res.
import { createRequire } from 'node:module';
const require = createRequire(import.meta.url);
const handler = require('./api/ledger.js');

function mockReq(method, body, origin) {
  const headers = { origin: origin || 'http://localhost:3000' };
  const req = {
    method,
    headers,
    body,
    on(event, cb) {
      if (event === 'data') cb(body || '');
      if (event === 'end') cb();
      return req;
    }
  };
  return req;
}

function mockRes() {
  const out = { statusCode: 200, headers: {}, body: '' };
  out.setHeader = (k, v) => (out.headers[k] = v);
  out.end = (b) => (out.body = b || '');
  return out;
}

async function call(method, body) {
  const res = mockRes();
  await handler(mockReq(method, body), res);
  return res;
}

const which = process.argv[2];

if (which === 'get') {
  const res = await call('GET');
  const data = JSON.parse(res.body);
  const live = data.projects.filter((p) => !p.deleted);
  const paid = data.payments.filter((p) => !p.deleted && p.verified);
  console.log('status', res.statusCode, 'cors', res.headers['Access-Control-Allow-Origin']);
  console.log('projects', live.length, 'billed', live.reduce((s, p) => s + p.amount, 0));
  console.log('paid', paid.reduce((s, p) => s + p.amount, 0));
} else if (which === 'opt') {
  const res = await call('OPTIONS');
  console.log('status', res.statusCode, JSON.stringify(res.headers));
} else if (which === 'bad') {
  const res = await call('PUT', JSON.stringify({ hello: 'world' }));
  console.log('status', res.statusCode, res.body);
} else if (which === 'method') {
  const res = await call('DELETE');
  console.log('status', res.statusCode, res.body);
}
