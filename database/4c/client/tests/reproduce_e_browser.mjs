/**
 * Archivo: reproduce_e_browser.mjs. Modulo certificados.
 * Reproduce el consumidor historico E sin cambiarlo; solo API simulada.
 * Angular debe estar ya supervisado en loopback; ningun acceso Oracle.
 */
import { sessionFixture } from './session_http_fixture.mjs';
import { mkdtemp, writeFile, readFile } from 'node:fs/promises';
import { spawn } from 'node:child_process';
const fixture = await sessionFixture();
const out = await mkdtemp('/tmp/opencode/sigi4c-e-reproduce-');
try {
  const originalBrowser = process.argv[2];
  if (!originalBrowser) throw new Error('An explicit archived E browser path is required.');
  await writeFile(out + '/E-authorization.json', JSON.stringify({ phase: 'SIMULATED_ONLY',
    personId: 11, participationId: 8, businessCommitAuthorized: true,
    activeUntil: new Date(Date.now() + 120000).toISOString() }), { mode: 0o600 });
  const child = spawn(process.execPath, [originalBrowser, out],
    { stdio: 'ignore' });
  const exit = await new Promise(resolve => child.once('close', resolve));
  const result = JSON.parse(await readFile(out + '/E-browser-result.json', 'utf8'));
  await writeFile(out + '/reproduction.json', JSON.stringify({ exit, result, events: fixture.state.events,
    posts: fixture.state.posts }, null, 2), { mode: 0o600 });
  console.log(JSON.stringify({ out, exit, result, events: fixture.state.events, posts: fixture.state.posts }, null, 2));
} finally { await fixture.close(); }
