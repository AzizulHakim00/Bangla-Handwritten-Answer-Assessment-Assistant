/* Read-only synthetic workspace load. Explicit isolated localhost opt-in required. */
const assert = require('node:assert/strict');
const { request } = require(process.env.PLAYWRIGHT_MODULE || 'playwright');
const { performance } = require('node:perf_hooks');
const base = process.env.P33_BROWSER_URL;
assert.equal(process.env.P33_PERF_ISOLATED, '1', 'Run only against an isolated synthetic stack');
assert.ok(base && ['localhost', '127.0.0.1'].includes(new URL(base).hostname));
(async () => {
  const client = await request.newContext({ baseURL: base });
  try {
    const html = await (await client.get('/login')).text();
    const token = html.match(/name="csrf-token" content="([^"]+)"/)[1];
    assert.equal((await client.post('/login', { form: { _csrf: token, demoRole: 'TEACHER' } })).status(), 200);
    const reports = [];
    for (const concurrency of [1, 5, 10, 25, 50]) {
      const latencies = [];
      const started = performance.now();
      await Promise.all(Array.from({ length: concurrency }, async () => {
        for (let i = 0; i < 10; i++) {
          const before = performance.now();
          const response = await client.get('/api/workspace');
          assert.equal(response.status(), 200);
          await response.body();
          latencies.push(performance.now() - before);
        }
      }));
      latencies.sort((a, b) => a - b);
      const p = fraction => Number(latencies[Math.ceil(fraction * latencies.length) - 1].toFixed(2));
      reports.push({ concurrency, requests: latencies.length, median_ms: p(.5), p95_ms: p(.95), p99_ms: p(.99), elapsed_ms: Number((performance.now() - started).toFixed(2)) });
    }
    console.log(JSON.stringify({ workload: 'one synthetic tenant, teacher session, read-only GET /api/workspace', reports }, null, 2));
  } finally { await client.dispose(); }
})().catch(error => { console.error(error); process.exitCode = 1; });
