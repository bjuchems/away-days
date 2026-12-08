import { createServer, request } from 'node:http';
import { createReadStream } from 'node:fs';
import { stat } from 'node:fs/promises';
import { extname, resolve, sep } from 'node:path';

const root = resolve('public');
const types = { '.js': 'text/javascript', '.css': 'text/css', '.html': 'text/html', '.woff2': 'font/woff2', '.json': 'application/json' };
const server = createServer(async (req, res) => {
  let url;
  try {
    url = new URL(req.url, 'http://localhost');
  } catch {
    res.writeHead(400).end();
    return;
  }
  if (url.pathname.startsWith('/api/')) {
    const headers = {};
    for (const key of ['authorization', 'content-type', 'traceparent', 'tracestate']) {
      if (req.headers[key]) headers[key] = req.headers[key];
    }
    const traceId = /^00-([a-f0-9]{32})-[a-f0-9]{16}-[a-f0-9]{2}$/.exec(headers.traceparent ?? '')?.[1];
    res.on('finish', () => console.info('Management API', req.method, res.statusCode, 'traceId=' + (traceId ?? 'unavailable')));
    const upstream = request({ hostname: 'user-management-service', port: 8080, path: url.pathname + url.search,
      method: req.method, headers, timeout: 20000 }, response => {
      res.writeHead(response.statusCode, { 'content-type': response.headers['content-type'] ?? 'application/json',
        'cache-control': 'no-store' });
      response.pipe(res);
    });
    upstream.on('timeout', () => upstream.destroy());
    upstream.on('error', () => { if (!res.headersSent) res.writeHead(502); res.end(); });
    req.pipe(upstream);
    return;
  }
  if (url.pathname === '/config.json') {
    res.writeHead(200, { 'content-type': 'application/json', 'cache-control': 'no-store' });
    res.end(JSON.stringify({ url: process.env.KEYCLOAK_URL }));
    return;
  }
  const file = resolve(root, '.' + (['/', '/account'].includes(url.pathname) ? '/index.html' : url.pathname));
  if (file.startsWith(root + sep) && (await stat(file).catch(() => undefined))?.isFile()) {
    res.writeHead(200, { 'content-type': types[extname(file)] ?? 'application/octet-stream',
      'x-content-type-options': 'nosniff' });
    createReadStream(file).on('error', () => res.destroy()).pipe(res);
  } else {
    res.writeHead(404).end();
  }
});
server.listen(4200);
process.once('SIGTERM', () => server.close());
