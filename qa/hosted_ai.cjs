/* Bounded synthetic public-session check. Never reads provider keys or school data. */
const fs = require('node:fs');
const assert = require('node:assert/strict');
const { chromium } = require('./tools/browser/node_modules/playwright');
(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage();
  const base = 'https://bangla-assessment-demo.onrender.com';
  const results = { checkedAt: new Date().toISOString(), host: base, maxAppAiRequests: 2, checks: [] };
  try {
    await page.goto(base + '/login', { timeout: 60000 });
    assert.ok((await page.content()).includes('public-demo'));
    await page.getByRole('button', { name: 'Demo Teacher', exact: true }).click();
    await page.waitForURL('**/dashboard');
    for (const data of [
      {topic: 'ask', question: 'Explain marker and moderator responsibilities in one short sentence.'},
      {topic: 'practice', question: 'Grade 6 water cycle, synthetic practice only', questionCount: 1, studentCount: 1}
    ]) {
      const csrf = await (await page.request.get(base + '/api/csrf')).json();
      const started = Date.now();
      const response = await page.request.post(base + '/api/assistant', {data, headers: {[csrf.headerName]: csrf.token}, timeout: 120000});
      const reply = await response.json();
      const item = {topic: data.topic, status: response.status(), seconds: (Date.now()-started)/1000, source: reply.source, answer: reply.answer, links: reply.links};
      results.checks.push(item);
      if (data.topic === 'practice') {
        const zip = (reply.links || []).find(x => x.href?.endsWith('practice-pack.zip') || x.url?.endsWith('practice-pack.zip'));
        if (zip) {
          const download = await page.request.get(base + (zip.href || zip.url));
          item.zipStatus = download.status();
          if (download.ok()) { const bytes = await download.body(); fs.writeFileSync('qa/runtime/hosted-synthetic-pack.zip', bytes); item.zipBytes = bytes.length; }
        }
      }
    }
  } catch (error) { results.harnessError = error.message; process.exitCode = 1; }
  finally { fs.writeFileSync('qa/evidence/hosted-ai.json', JSON.stringify(results, null, 2)); console.log(JSON.stringify(results)); await browser.close(); }
})();
