/* Capture/verify only synthetic localhost data used by the audit. */
const assert = require('node:assert/strict');
const fs = require('node:fs');
const crypto = require('node:crypto');
const { request } = require(process.env.PLAYWRIGHT_MODULE || 'playwright');
const base = process.env.P33_BROWSER_URL;
assert.equal(process.env.P33_PERF_ISOLATED, '1');
assert.ok(base && ['localhost', '127.0.0.1'].includes(new URL(base).hostname));
const folder = 'qa/runtime/recovery-reference';
fs.mkdirSync(folder, { recursive: true });
(async () => {
  const client = await request.newContext({ baseURL: base });
  try {
    const html = await (await client.get('/login')).text();
    const token = html.match(/name="csrf-token" content="([^"]+)"/)[1];
    assert.equal((await client.post('/login', { form: { _csrf: token, demoRole: 'TEACHER' } })).status(), 200);
    const workspace = await (await client.get('/api/workspace')).json();
    const scripts = [];
    for (const script of workspace.scripts) {
      const original = await client.get(`/api/scripts/${script.id}/document`);
      assert.equal(original.status(), 200);
      const hash = crypto.createHash('sha256').update(await original.body()).digest('hex');
      assert.equal(hash, script.sha256);
      scripts.push({ id: script.id, sha256: hash, status: script.status, score: script.score, revision: script.approvedSnapshot?.revisionId });
    }
    if (process.argv[2] === 'capture') {
      fs.writeFileSync(folder + '/scripts.json', JSON.stringify(scripts));
      const response = await client.get('/api/exports/marks.zip');
      assert.equal(response.status(), 200);
      fs.writeFileSync(folder + '/signed.zip', await response.body());
      console.log(`PASS captured ${scripts.length} decrypted original hashes and signed report before backup`);
    } else {
      assert.deepEqual(JSON.parse(JSON.stringify(scripts)), JSON.parse(fs.readFileSync(folder + '/scripts.json')));
      const csrf = await (await client.get('/api/csrf')).json();
      const response = await client.post('/api/verify', { headers: { [csrf.headerName]: csrf.token }, multipart: {
        file: { name: 'signed.zip', mimeType: 'application/zip', buffer: fs.readFileSync(folder + '/signed.zip') }
      } });
      assert.equal(response.status(), 200);
      const result = await response.json();
      assert.equal(result.status, 'VALID');
      console.log(`PASS restored ${scripts.length} original hashes, scores, states, and existing signed report with trusted server keys`);
    }
  } finally { await client.dispose(); }
})().catch(error => { console.error(error); process.exitCode = 1; });
