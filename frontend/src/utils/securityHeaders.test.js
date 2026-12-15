import test from 'node:test';
import assert from 'node:assert/strict';
import { contentSecurityPolicy, originOf, serveConfig } from './securityHeaders.js';

test('only scripts from the own origin, connections only to the own backend', () => {
  const csp = contentSecurityPolicy('https://api.bebetter.example/');
  assert.match(csp, /script-src 'self';/);
  assert.match(csp, /connect-src 'self' https:\/\/api\.bebetter\.example;/);
  assert.match(csp, /form-action 'self' https:\/\/api\.bebetter\.example;/);
  assert.match(csp, /frame-ancestors 'none'/);
  assert.doesNotMatch(csp, /unsafe-eval/);
  assert.doesNotMatch(csp, /script-src[^;]*unsafe-inline/);
});

test('without VITE_API_URL the local backend is allowed', () => {
  assert.match(contentSecurityPolicy(''), /connect-src 'self' http:\/\/localhost:8080;/);
});

test('only http(s) origins are taken from the backend address', () => {
  assert.equal(originOf('https://api.example.org/path?x=1'), 'https://api.example.org');
  assert.equal(originOf('javascript:alert(1)'), null);
  assert.equal(originOf('not a url'), null);
});

test('serve.json sends all security headers for every path', () => {
  const config = serveConfig('');
  assert.equal(config.headers[0].source, '**');
  const keys = config.headers[0].headers.map(h => h.key);
  for (const key of ['Content-Security-Policy', 'Strict-Transport-Security', 'X-Frame-Options',
    'X-Content-Type-Options', 'Referrer-Policy'])
    assert.ok(keys.includes(key), key);
});
