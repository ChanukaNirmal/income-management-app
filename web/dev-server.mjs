/**
 * Local preview server that mimics how Vercel serves this folder:
 *   /api/ledger -> api/ledger.js (serverless function)
 *   everything else -> public/
 * Usage: node dev-server.mjs [port]
 */
import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
const publicDir = path.join(here, 'public');
const port = Number(process.argv[2]) || 4173;

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.webmanifest': 'application/manifest+json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.ico': 'image/x-icon'
};

const { default: createHandler } = await import('./api/ledger.js');

function handlerWrapper(handler) {
  return (req, res) => {
    // Vercel gives functions a parsed body; give ours the same for PUT.
    if (req.method === 'PUT') {
      const chunks = [];
      req.on('data', (c) => chunks.push(c));
      req.on('end', () => {
        req.body = Buffer.concat(chunks).toString('utf8');
        handler(req, res);
      });
    } else {
      handler(req, res);
    }
  };
}

const ledger = handlerWrapper(createHandler);

const server = http.createServer((req, res) => {
  const url = new URL(req.url, 'http://localhost');
  if (url.pathname === '/api/ledger') {
    ledger(req, res);
    return;
  }

  let filePath = path.join(publicDir, decodeURIComponent(url.pathname));
  if (url.pathname === '/' || url.pathname === '') filePath = path.join(publicDir, 'index.html');
  if (!filePath.startsWith(publicDir)) {
    res.statusCode = 403;
    res.end('Forbidden');
    return;
  }
  if (!fs.existsSync(filePath) || fs.statSync(filePath).isDirectory()) {
    // Vercel rewrites unknown paths to index.html for this app.
    filePath = path.join(publicDir, 'index.html');
  }
  res.statusCode = 200;
  res.setHeader('Content-Type', MIME[path.extname(filePath)] || 'application/octet-stream');
  res.end(fs.readFileSync(filePath));
});

server.listen(port, () => {
  console.log(`preview on http://localhost:${port}`);
});
