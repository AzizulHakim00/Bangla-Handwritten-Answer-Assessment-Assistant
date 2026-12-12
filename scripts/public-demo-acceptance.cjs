/* Isolated public-demo profile only. No provider calls or school records. */
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const playwright = require(process.env.PLAYWRIGHT_MODULE || 'playwright');
const engine = process.env.P33_BROWSER_ENGINE || 'chromium';
const base = process.env.P33_BROWSER_URL || 'http://localhost:18085';
const output = process.env.P33_ARTIFACT_DIR || 'target/public-browser';
const widths = [320, 360, 390, 440, 768, 1024, 1440, 1920];
fs.mkdirSync(output, { recursive: true });

async function workspace(page) {
  const response = await page.request.get(base + '/api/workspace');
  assert.equal(response.status(), 200);
  return response.json();
}
async function post(page, route, data) {
  const csrf = await (await page.request.get(base + '/api/csrf')).json();
  return page.request.post(base + route, { data, headers: { [csrf.headerName]: csrf.token } });
}
async function login(page, role) {
  await page.goto(base + '/login');
  await page.getByRole('button', { name: 'Demo ' + role, exact: true }).click();
  await page.waitForURL('**/dashboard');
  assert.equal((await workspace(page)).role, role.toUpperCase());
}
async function switchRole(page, role) {
  await page.goto(base + '/dashboard');
  await page.getByRole('button', { name: 'Switch to ' + role, exact: true }).click();
  await page.waitForURL('**/dashboard');
  await page.getByRole('heading', { name: 'Welcome, ' + role.toUpperCase(), exact: true }).waitFor();
  assert.equal((await workspace(page)).role, role.toUpperCase());
}

(async () => {
  assert.ok(['chromium', 'webkit', 'firefox'].includes(engine));
  const browser = await playwright[engine].launch();
  const context = await browser.newContext();
  const other = await browser.newContext();
  await context.tracing.start({ screenshots: true, snapshots: true, sources: true });
  const page = await context.newPage();
  const errors = [];
  page.on('pageerror', error => errors.push(error.message));
  await context.route('https://fonts.googleapis.com/**', route => route.abort());
  await context.route('https://fonts.gstatic.com/**', route => route.abort());
  try {
    assert.equal((await page.request.get(base + '/api/workspace')).status(), 401);
    await page.goto(base + '/dataset');
    await page.locator('#dataset-samples img').first().waitFor();
    await page.waitForFunction(() => [...document.querySelectorAll('#dataset-samples img')].length === 2 &&
      [...document.querySelectorAll('#dataset-samples img')].every(image => image.complete && image.naturalWidth > 0));
    console.log('PASS public dataset, reference samples, anonymous API denial');
    await login(page, 'Teacher');
    assert.equal((await post(page, '/api/exams', { version: 1 })).status(), 403);
    console.log('PASS public institutional write denial');
    for (const width of widths) {
      await page.setViewportSize({ width, height: 960 });
      for (const route of ['/dashboard', '/scripts', '/exams', '/rubrics', '/practice-packs', '/profile']) {
        await page.goto(base + route);
        await page.locator('h1').waitFor();
        assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), `${route} overflow at ${width}`);
      }
      await page.screenshot({ path: path.join(output, `${engine}-${width}.png`), fullPage: true, animations: 'disabled' });
    }
    console.log('PASS teacher routes at eight viewport widths');
    await switchRole(page, 'Marker');
    const initial = await workspace(page);
    const script = initial.scripts[0];
    await page.goto(base + '/review?script=' + script.id);
    await page.locator('.award-score').first().waitFor();
    for (const field of await page.locator('.award-score').all()) await field.fill('0');
    await page.getByRole('button', { name: 'Submit All Questions', exact: true }).click();
    await page.waitForFunction(() => document.querySelector('#app').textContent.includes('awaiting moderation'));
    assert.equal((await workspace(page)).scripts.find(item => item.id === script.id).status, 'Pending Moderation');
    assert.equal((await post(page, '/api/v1/reviews', { resource_id: script.id, expected_version: 2, decision: 'APPROVE' })).status(), 403);
    const fresh = await other.newPage();
    await login(fresh, 'Marker');
    assert.equal((await workspace(fresh)).scripts.find(item => item.id === script.id).status, 'To Review');
    console.log('PASS UI marking submission, marker approval denial, separate session isolation');
    await switchRole(page, 'Moderator');
    const version = (await workspace(page)).version;
    assert.equal((await post(page, '/api/v1/reviews', { resource_id: script.id, expected_version: version - 1, decision: 'APPROVE' })).status(), 409);
    assert.equal((await post(page, '/api/v1/reviews', { resource_id: script.id, expected_version: version, decision: 'APPROVE' })).status(), 200);
    assert.equal((await post(page, '/api/v1/reviews', { resource_id: script.id, expected_version: version, decision: 'APPROVE' })).status(), 409);
    const bundle = await page.request.get(base + '/api/exports/marks.zip');
    assert.equal(bundle.status(), 200);
    const bytes = await bundle.body();
    assert.equal(bytes.subarray(0, 2).toString(), 'PK');
    fs.writeFileSync(path.join(output, `${engine}-signed-marks.zip`), bytes);
    console.log('PASS independent role approval, stale version conflict, signed ZIP download');
    await page.goto(base + '/profile');
    await page.getByRole('button', { name: 'Sign Out and Reset', exact: true }).click();
    await page.waitForURL('**/login');
    await login(page, 'Marker');
    assert.equal((await workspace(page)).scripts.find(item => item.id === script.id).status, 'To Review');
    assert.deepEqual(errors, []);
    console.log('PASS logout resets demo state and no browser JavaScript errors');
  } finally {
    await page.screenshot({ path: path.join(output, `${engine}-final.png`), fullPage: true }).catch(() => {});
    await context.tracing.stop({ path: path.join(output, `${engine}-trace.zip`) });
    await browser.close();
  }
})().catch(error => { console.error(error); process.exitCode = 1; });
