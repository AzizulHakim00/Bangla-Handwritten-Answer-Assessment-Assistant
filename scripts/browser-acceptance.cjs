/* Run against a fresh local stack. Install Playwright and the selected browser first. */
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const recordedContexts = [];
const browserErrors = [];
const artifactDirectory = process.env.P33_BROWSER_ARTIFACTS || 'target/browser-evidence';
fs.mkdirSync(artifactDirectory, {recursive: true});
const { chromium, webkit, devices } = require(process.env.PLAYWRIGHT_MODULE || 'playwright');
const engine = process.env.P33_BROWSER_ENGINE || 'chromium';
assert.ok(['chromium', 'webkit'].includes(engine), 'Select chromium or webkit');
const iphone = devices['iPhone 16 Pro Max'] || {
  ...devices['iPhone 15 Pro Max'],
  viewport: { width: 440, height: 956 },
  screen: { width: 440, height: 956 },
  deviceScaleFactor: 3,
  isMobile: true,
  hasTouch: true,
};
const testLocalTls = process.env.P33_BROWSER_LOCAL_TLS === '1';
const testIsolatedDemo = testLocalTls || process.env.P33_BROWSER_ISOLATED_DEMO === '1';

const base = process.env.P33_BROWSER_URL || 'http://localhost:8085';
const removeFonts = request => request.abort();

async function signIn(browser, role, mobile = false, passwordOnly = false) {
  const profile = engine === 'webkit' ? iphone : { viewport: { width: 390, height: 844 }, isMobile: true, hasTouch: true };
  const context = await browser.newContext({ ...(mobile ? profile : {}), ignoreHTTPSErrors: testLocalTls });
  await context.tracing.start({screenshots: true, snapshots: true, sources: true});
  const recording = {context, role, index: recordedContexts.length, closed: false};
  recordedContexts.push(recording);
  context.on('close', () => { recording.closed = true; });
  const page = await context.newPage();
  page.setDefaultTimeout(15_000);
  page.on('pageerror', error => { browserErrors.push(error.message); console.error('Page error:', error.message); });
  await page.route('https://fonts.googleapis.com/**', removeFonts);
  await page.route('https://fonts.gstatic.com/**', removeFonts);
  await page.goto(base + '/login');
  const demoButton = page.getByRole('button', { name: new RegExp('^Demo ' + role + '$', 'i') });
  if (testIsolatedDemo && !passwordOnly) {
    if(role==='teacher'){
      const toggle=page.getByRole('switch',{name:'Enable demo login'});
      await toggle.press('Space');
      await page.locator('#demo-toggle[aria-checked="false"]:enabled').waitFor();
      await page.reload();
      assert.equal(await page.locator('.demo-role:visible').count(),0);
      await toggle.click();
      await page.locator('#demo-toggle[aria-checked="true"]:enabled').waitFor();
      assert.equal(await page.locator('.demo-role:visible').count(),3);
    }
    await demoButton.waitFor();
    assert.equal(await demoButton.locator('small').textContent(), role + '@demo.local');
    const order = await page.locator('#login-form button[type=submit]').evaluate(button =>
      !!(button.compareDocumentPosition(document.querySelector('#demo-login-form')) & Node.DOCUMENT_POSITION_FOLLOWING));
    assert.ok(order, 'Demo choices sit below Sign In');
  }
  if (!passwordOnly && await demoButton.isVisible()) {
    await demoButton.click();
  } else {
    await page.getByRole('textbox', { name: 'Email address' }).fill(role + '@school.local');
    await page.locator('[name=password]').fill(process.env[role.toUpperCase() + '_PASSWORD']);
    await page.getByRole('button', { name: 'Sign In', exact: true }).click();
  }
  await page.waitForURL('**/dashboard');
  if (testIsolatedDemo) {
    assert.equal(new URL(page.url()).origin, new URL(base).origin);
    const session = (await context.cookies()).find(cookie => cookie.name === 'JSESSIONID');
    assert.ok(session?.httpOnly, 'Sign-in needs an HttpOnly session cookie');
    assert.equal(session.secure, testLocalTls, 'The session cookie must match the transport');
    const workspace = await (await page.request.get(base + '/api/workspace')).json();
    assert.equal(workspace.user, role + (passwordOnly ? '@school.local' : '@demo.local'));
  }
  await page.getByRole('heading', { name: new RegExp('Welcome, ' + role, 'i') }).waitFor();
  return page;
}

async function checkSpatialHero(page) {
  const preview = page.getByRole('region', { name: 'Interactive assessment workflow' });
  const surface = preview.getByRole('group', { name: 'Rotate the sample answer sheet' });
  const assess = preview.getByRole('button', { name: 'Assess', exact: true });
  assert.equal(await preview.getByRole('button', { name: 'Prepare', exact: true }).getAttribute('aria-pressed'), 'true');
  await surface.press('ArrowRight');
  assert.equal(await assess.getAttribute('aria-pressed'), 'true');
  assert.equal(await preview.getByRole('link', { name: 'Open review queue' }).getAttribute('href'), '/scripts?status=To+Review');

  const box = await surface.boundingBox();
  await page.mouse.move(box.x + box.width * 0.65, box.y + box.height * 0.5);
  await page.mouse.down();
  await page.mouse.move(box.x + box.width * 0.65 - 30, box.y + box.height * 0.5, { steps: 4 });
  await page.mouse.up();
  const yaw = await surface.evaluate(el => parseFloat(el.style.getPropertyValue('--yaw')));
  assert.ok(Math.abs(yaw + 10) < 0.2, 'A short horizontal drag should rotate the sheet by about 10 degrees');
  await preview.getByRole('button', { name: 'Reset 3D view' }).click();
  assert.equal(await surface.evaluate(el => el.style.getPropertyValue('--yaw')), '0deg');

  await page.mouse.move(box.x + box.width * 0.65, box.y + box.height * 0.5);
  await page.mouse.down();
  await page.mouse.move(box.x + box.width * 0.65 - 80, box.y + box.height * 0.5, { steps: 7 });
  await page.mouse.up();
  assert.equal(await preview.getByRole('button', { name: 'Approve', exact: true }).getAttribute('aria-pressed'), 'true');
  await page.getByRole('link', { name: 'Recent scripts', exact: true }).click();
  await page.waitForURL('**/dashboard#recent-scripts');
}

async function artifact(page, button) {
  const [download] = await Promise.all([page.waitForEvent('download'), page.getByRole('button', { name: button, exact: true }).click()]);
  assert.equal(await download.failure(), null);
  return download.path();
}

async function saveWorkspace(page, path, fields) {
  const token = await (await page.request.get(base + '/api/csrf')).json();
  const workspace = await (await page.request.get(base + '/api/workspace')).json();
  const response = await page.request.post(base + path, {
    headers: { [token.headerName]: token.token }, data: { ...fields, version: workspace.version }
  });
  assert.ok(response.ok(), await response.text());
  return response.json();
}

async function testRubricEligibility(teacher, key) {
  const details = { name: 'Mixed maxima ' + key, subject: 'Bangla', reference: 'MIX-' + key,
    date: '2026-11-25', questions: 2, items: [{ description: 'First question', maximum: 10 }, { description: 'Second question', maximum: 10 }] };
  const exams = await saveWorkspace(teacher, '/api/exams', details);
  const exam = exams.exams.find(item => item.reference === 'MIX-' + key).id;
  await saveWorkspace(teacher, '/api/rubrics', { exam, question: 0, criteria: [{ text: 'Default criterion', marks: 10 }] });
  details.items[1].maximum = 5;
  await saveWorkspace(teacher, '/api/exams/' + exam, details);
  await teacher.goto(base + '/upload?exam=' + exam);
  const options = teacher.locator('select[name=rubricScope] option');
  await options.filter({ hasText: 'Question 1 only' }).waitFor({ state: 'attached' });
  assert.equal(await options.filter({ hasText: 'Question 2 only' }).count(), 0);
  assert.equal(await options.filter({ hasText: 'Whole exam' }).count(), 0);
  await saveWorkspace(teacher, '/api/rubrics', { exam, question: 2, criteria: [{ text: 'Second criterion', marks: 5 }] });
  await teacher.reload();
  await options.filter({ hasText: 'Whole exam' }).waitFor({ state: 'attached' });
  await options.filter({ hasText: 'Question 2 only' }).waitFor({ state: 'attached' });
}

function answerPdf(pages) {
  const refs = pages.map((_, index) => (4 + 2 * index) + ' 0 R');
  const objects = ['<< /Type /Catalog /Pages 2 0 R >>',
    `<< /Type /Pages /Count ${pages.length} /Kids [${refs.join(' ')}] >>`,
    '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>'];
  for (const lines of pages) {
    const contentRef = objects.length + 2;
    objects.push(`<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 3 0 R >> >> /Contents ${contentRef} 0 R >>`);
    const text = lines.map(line => `(${line.replace(/[\\()]/g, '\\$&')}) Tj`).join('\n0 -54 Td\n');
    const stream = `BT /F1 25 Tf 54 689 Td\n${text}\nET\n`;
    objects.push(`<< /Length ${Buffer.byteLength(stream)} >>\nstream\n${stream}endstream`);
  }
  let pdf = '%PDF-1.4\n';
  const offsets = ['0000000000 65535 f '];
  for (const [index, object] of objects.entries()) {
    offsets.push(String(Buffer.byteLength(pdf)).padStart(10, '0') + ' 00000 n ');
    pdf += `${index + 1} 0 obj\n${object}\nendobj\n`;
  }
  const xref = Buffer.byteLength(pdf);
  pdf += `xref\n0 ${offsets.length}\n${offsets.join('\n')}\ntrailer\n<< /Size ${offsets.length} /Root 1 0 R >>\nstartxref\n${xref}\n%%EOF\n`;
  return Buffer.from(pdf);
}

async function testWholeScriptOcr(teacher, marker, key) {
  const reference = 'OCR-' + key;
  const candidate = 'PAGES-' + key;
  const exams = await saveWorkspace(teacher, '/api/exams', {
    reference, name: 'Whole script ' + key, subject: 'Bangla', date: '2026-11-30', questions: 2,
    items: [{ description: 'Definition', maximum: 10 }, { description: 'Method', maximum: 10 }]
  });
  const exam = exams.exams.find(record => record.reference === reference).id;
  await saveWorkspace(teacher, '/api/rubrics', { exam, question: 0, criteria: [{ text: 'Explanation', marks: 10 }] });
  const pdf = answerPdf([
    ['Question 2: LIGHT ENERGY', '1. WATER IS REQUIRED'],
    ['CHLOROPHYLL ABSORBS LIGHT'],
    ['Question 1: FOOD PRODUCTION']
  ]);
  await teacher.goto(base + '/upload?exam=' + exam);
  await teacher.locator('select[name=rubricScope]').selectOption('all');
  await teacher.locator('#files').setInputFiles({ name: 'three-page-assessment.pdf', mimeType: 'application/pdf', buffer: pdf });
  await teacher.getByLabel('Candidate code for file 1').fill(candidate);
  await teacher.getByRole('button', { name: 'Upload Scripts' }).click();
  await teacher.waitForURL(url => url.pathname === '/scripts' && url.searchParams.get('exam') === exam);
  const review = await teacher.getByRole('row').filter({ hasText: candidate }).locator('.script-link').getAttribute('href');
  await marker.goto(base + review);
  await marker.getByRole('button', { name: 'Auto OCR & Assess' }).click();
  await marker.getByText('Ready to verify · 100%', { exact: true }).waitFor({ timeout: 90_000 });
  const workspace = await (await marker.request.get(base + '/api/workspace')).json();
  const script = workspace.scripts.find(record => record.candidateToken === candidate);
  assert.deepEqual(script.automationPages.map(page => page.page), [1, 2, 3]);
  for (const page of script.automationPages) {
    assert.ok(Number.isFinite(page.ocrConfidence) && page.ocrConfidence >= 0 && page.ocrConfidence <= 100);
  }
  const [first, second] = script.answers.map(answer => answer.ocrJob);
  assert.match(first.candidate, /FOOD PRODUCTION/i);
  assert.doesNotMatch(first.candidate, /LIGHT ENERGY/i);
  assert.match(second.candidate, /CHLOROPHYLL ABSORBS LIGHT/i);
  assert.doesNotMatch(second.candidate, /FOOD PRODUCTION/i);
  assert.deepEqual(first.sourceSpans.map(span => span.source.page), [3]);
  assert.deepEqual(second.sourceSpans.map(span => span.source.page), [1, 2]);
  await marker.getByRole('tab', { name: 'Script OCR' }).click();
  await marker.getByText('Page 2 · OCR available', { exact: true }).click();
  await marker.locator('[data-ocr-page="2"]').getByText(/Source OCR confidence: .*%/).waitFor();
  assert.match(await marker.getByLabel('Page 2 OCR text').inputValue(), /CHLOROPHYLL ABSORBS LIGHT/i);
  await marker.getByRole('button', { name: 'View Page 2' }).click();
  assert.equal(await marker.locator('#viewer-page').inputValue(), '2');
  await marker.locator('[data-ocr-page="2"]').getByRole('button', { name: 'Append to Current Answer' }).click();
  assert.match(await marker.getByLabel('Verified transcription').inputValue(), /CHLOROPHYLL ABSORBS LIGHT/i);
  console.log('Three-page PDF routed out-of-order answers to their own drafts and opened page-linked OCR in review.');
}

async function main() {
  const browser = await (engine === 'webkit' ? webkit : chromium).launch(
    engine === 'chromium' && process.env.CHROMIUM_PATH ? { executablePath: process.env.CHROMIUM_PATH } : {});
  try {
    const key = Date.now().toString();
    const examName = 'Bangla assessment updated ' + key;
    const teacher = await signIn(browser, 'teacher');
    await checkSpatialHero(teacher);
    await teacher.getByRole('button', { name: 'Assistant', exact: true }).click();
    const helper = teacher.getByRole('dialog', { name: 'Assessment Assistant' });
    await helper.getByRole('button', { name: 'Next step', exact: true }).click();
    await helper.getByText('Start by creating an exam', { exact: false }).waitFor();
    await helper.getByRole('button', { name: 'Role guide' }).click();
    await helper.getByText('Create the exam and set the maximum', { exact: false }).waitFor();
    await helper.getByRole('button', { name: 'Close assistant' }).click();

    if (testIsolatedDemo) {
      const school = await signIn(browser, 'teacher', false, true);
      const privateExam = 'PRIVATE-' + key;
      await saveWorkspace(school, '/api/exams', {
        reference: privateExam, name: 'School workspace', subject: 'Bangla', date: '2026-11-30', questions: 1,
        items: [{ description: 'Test school exam', maximum: 10 }]
      });
      const demo = await (await teacher.request.get(base + '/api/workspace')).json();
      assert.ok(!demo.exams.some(exam => exam.reference === privateExam), 'Demo cannot see school exams');
      console.log('Demo and school sign-ins use separate workspaces.');
      await school.context().close();
      const motion = await browser.newContext({ignoreHTTPSErrors: testLocalTls, reducedMotion: 'reduce'});
      const page = await motion.newPage();
      await page.goto(base + '/login');
      assert.equal(await page.locator('.login-card').evaluate(el => getComputedStyle(el).animationName), 'none');
      await motion.close();
    }
    await teacher.getByRole('link', { name: 'Create Exam' }).click();
    await teacher.getByLabel('Exam name').fill('Bangla assessment ' + key);
    await teacher.getByLabel('Subject').fill('Bangla');
    await teacher.getByLabel('Exam reference').fill('P33-' + key);
    await teacher.getByLabel('Exam date').fill('2026-11-25');
    await teacher.getByLabel('Question 1 description').fill('সালোকসংশ্লেষণ ব্যাখ্যা করো।');
    let examRequests = 0;
    let releaseExam;
    const examGate = new Promise(resolve => { releaseExam = resolve; });
    await teacher.route('**/api/exams', async route => {
      if (route.request().method() === 'POST') {
        examRequests++;
        await examGate;
      }
      await route.continue();
    });
    await teacher.locator('#exam-form').getByRole('button', { name: 'Create Exam', exact: true }).click();
    await teacher.locator('#exam-form').evaluate(form => form.requestSubmit());
    releaseExam();
    await teacher.getByRole('heading', { name: 'Bangla assessment ' + key }).waitFor();
    assert.equal(examRequests, 1, 'Repeated submission must create the exam once');
    await teacher.unroute('**/api/exams');
    const examCard = teacher.locator('.exam-card').filter({ hasText: 'Bangla assessment ' + key });
    await examCard.getByRole('button', { name: 'Edit Exam' }).click();
    await teacher.getByLabel('Exam name').fill(examName);
    await teacher.getByRole('button', { name: 'Save Exam Update' }).click();
    await teacher.getByRole('heading', { name: examName }).waitFor();
    await teacher.goto(base + '/rubrics');
    await teacher.locator('#rubric-form select[name=exam]').selectOption({ label: examName });
    await teacher.getByLabel('Criterion 1').fill('Definition of photosynthesis');
    await teacher.getByLabel('Evidence hints').fill('সালোকসংশ্লেষণ');
    await teacher.getByRole('button', { name: 'Publish Signed Version' }).click();
    await teacher.getByRole('heading', { name: 'Published Versions' }).waitFor();
    await teacher.getByLabel('Criterion 1').fill('Updated photosynthesis definition');
    const [updated] = await Promise.all([
      teacher.waitForResponse(response => response.url().endsWith('/api/rubrics') && response.request().method() === 'POST'),
      teacher.getByRole('button', { name: 'Save Rubric Update' }).click()
    ]);
    assert.ok(updated.ok(), 'Rubric update failed: ' + updated.status());
    await teacher.getByText('Rubric update saved and signed.').waitFor();
    await teacher.reload();
    await teacher.getByLabel('Criterion 1').waitFor();
    assert.equal(await teacher.getByLabel('Criterion 1').inputValue(), 'Updated photosynthesis definition');
    const raster = await teacher.evaluate(() => {
      const canvas = document.createElement('canvas');
      canvas.width = 850;
      canvas.height = 220;
      const ctx = canvas.getContext('2d');
      ctx.fillStyle = 'white';
      ctx.fillRect(0, 0, 850, 220);
      ctx.fillStyle = 'black';
      ctx.font = 'bold 50px sans-serif';
      ctx.fillText('POWERED BY LIGHT', 40, 110);
      return canvas.toDataURL('image/png').split(',')[1];
    });
    await teacher.goto(base + '/upload');
    await teacher.locator('#upload-exam').selectOption({ label: examName + ' · P33-' + key });
    await teacher.locator('select[name=rubricScope]').selectOption('all');
    await teacher.locator('#files').setInputFiles({ name: 'synthetic.png', mimeType: 'image/png', buffer: Buffer.from(raster, 'base64') });
    await teacher.locator('#mask-regions').fill('1,0,0,10,5');
    await teacher.locator('#mask-confirm').check();
    await teacher.locator('#mask-percent').fill('1');
    assert.equal(await teacher.locator('#mask-confirm').isChecked(), false);
    await teacher.locator('#mask-confirm').check();
    await teacher.getByLabel('Candidate code for file 1').fill('BD-' + key);
    await teacher.getByRole('button', { name: 'Upload Scripts' }).click();
    await teacher.waitForURL(url => url.pathname === '/scripts' && url.searchParams.has('exam'));
    const row = teacher.getByRole('row').filter({ hasText: 'BD-' + key });
    await row.waitFor();
    const review = await row.locator('.script-link').getAttribute('href');
    const scriptId = new URL(review, base).searchParams.get('script');

    console.log('Teacher created the exam, published a signed rubric and uploaded an assigned script.');
    const marker = await signIn(browser, 'marker');
    await marker.goto(base + review);
    await marker.getByRole('heading', { name: 'Review & Assess Answer' }).waitFor();
    assert.ok(await marker.locator('.workbench').evaluate(el =>
      el.querySelector('.document').getBoundingClientRect().right <= el.querySelector('.transcription').getBoundingClientRect().left));
    assert.equal(await marker.getByText('Download original document').count(), 0);
    assert.equal((await marker.request.get(base + '/api/scripts/' + scriptId + '/document')).status(), 403);
    await marker.waitForFunction(() => document.querySelector('#review-image')?.naturalWidth > 0);
    await marker.locator('#review-image').evaluate(image => window.acceptanceOriginalPage = image);
    await marker.getByRole('tab', { name: 'Rubric & Score' }).click();
    await marker.getByRole('tab', { name: 'OCR Text' }).click();
    assert.ok(await marker.locator('#review-image').evaluate(image => image === window.acceptanceOriginalPage));
    await marker.getByRole('button', { name: 'Expand answer' }).click();
    assert.equal(await marker.locator('.document').evaluate(el => getComputedStyle(el).position), 'fixed');
    await marker.getByRole('button', { name: 'Expand answer' }).click();
    await marker.getByRole('button', { name: 'Add Answer Region' }).click();
    await marker.waitForFunction(() => document.querySelector('#modal')?.dataset.loadedPage === '1');
    await marker.getByRole('button', { name: 'Save Region' }).click();
    await marker.getByRole('button', { name: 'Region 1 · Page 1' }).waitFor();
    await marker.getByRole('button', { name: 'Run Region OCR' }).click();
    await marker.getByLabel('Unverified OCR draft').waitFor({ timeout: 45_000 });
    assert.match(await marker.getByLabel('Unverified OCR draft').inputValue(), /POWERED BY LIGHT/i);
    await marker.getByRole('button', { name: 'Auto OCR & Assess' }).click();
    await marker.getByText('Ready to verify · 100%', { exact: true }).waitFor({ timeout: 45_000 });
    await marker.getByRole('button', { name: 'Assistant', exact: true }).click();
    const markerHelper = marker.getByRole('dialog', { name: 'Assessment Assistant' });
    await markerHelper.getByRole('button', { name: 'OCR status' }).click();
    await markerHelper.getByText('OCR is ready to verify.', { exact: false }).waitFor();
    await markerHelper.getByRole('button', { name: 'Close assistant' }).click();

    const draft = await marker.getByLabel('Unverified OCR draft').inputValue();
    assert.match(draft, /POWERED BY LIGHT/i);
    const text = 'সালোকসংশ্লেষণ হলো খাদ্য তৈরির প্রক্রিয়া।';
    await marker.getByLabel('Verified transcription').fill(text);
    assert.equal(await marker.getByLabel('Verified transcription').inputValue(), text);
    await marker.getByRole('button', { name: 'Save Question' }).click();
    await marker.getByText('Question draft saved.').waitFor();
    const [suggestionResponse] = await Promise.all([
      marker.waitForResponse(response => response.url().endsWith('/suggestion')),
      marker.getByRole('button', { name: 'Generate Suggestions' }).click()
    ]);
    assert.ok(suggestionResponse.ok(), 'Suggestion request failed: ' + suggestionResponse.status());
    const visibleAnswer = (await suggestionResponse.json()).scripts.find(script => script.id === scriptId).answers[0];
    assert.equal(visibleAnswer.ocr, text, 'Verified text persisted at the server');
    assert.equal(visibleAnswer.criteria[0].hint, 'সালোকসংশ্লেষণ', 'Rubric hint persisted at the server');
    assert.equal(visibleAnswer.regions?.length, 1, 'Evidence region persisted at the server');
    const current = visibleAnswer.suggestion;
    assert.equal(current.status, 'ADVISORY', JSON.stringify(current));
    assert.equal(current.criteria[0].score, 10);
    await marker.locator('.suggestion-list').getByText(/10 suggested marks/).waitFor();
    await marker.getByLabel('Updated photosynthesis definition · Max 10').fill('6.25');
    await marker.getByRole('button', { name: 'Save Question' }).click();
    await marker.locator('#review-feedback').getByText('Positive marks need an exact excerpt', { exact: false }).waitFor();
    await marker.getByLabel('Supporting excerpt').fill('সালোকসংশ্লেষণ');
    await marker.getByLabel('Remarks').fill('Definition provided with partial explanation.');
    const teacherWorkspace = await (await teacher.request.get(base + '/api/workspace')).json();
    const exam = teacherWorkspace.exams.find(record => record.name === examName);
    const csrf = await (await teacher.request.get(base + '/api/csrf')).json();
    const republished = await teacher.request.post(base + '/api/rubrics', { headers: { [csrf.headerName]: csrf.token },
      data: { version: teacherWorkspace.version, exam: exam.id, question: 1,
        criteria: [{ text: 'Future uploads only', marks: 10 }] } });
    assert.ok(republished.ok(), await republished.text());
    await marker.getByRole('button', { name: 'Save Question' }).click();
    await marker.locator('#review-feedback').getByText(/Your draft is still here/).waitFor();
    assert.equal(await marker.getByLabel('Updated photosynthesis definition · Max 10').inputValue(), '6.25');
    assert.equal(await marker.getByLabel('Supporting excerpt').inputValue(), 'সালোকসংশ্লেষণ');
    await marker.getByRole('button', { name: 'Submit All Questions' }).click();
    await marker.getByText('Submitted for moderation.', { exact: true }).waitFor();

    console.log('Marker received isolated OCR, verified Bangla text and submitted a fractional mark.');
    const moderator = await signIn(browser, 'moderator');
    await moderator.getByRole('navigation', { name: 'Main navigation' }).getByText('Moderation').click();
    const submission = moderator.locator('.moderation-row').filter({ hasText: examName });
    await submission.getByRole('button', { name: 'Approve Final Marks' }).click();
    await moderator.getByText('Final marks approved.', { exact: true }).waitFor();
    await moderator.getByRole('navigation', { name: 'Main navigation' }).getByText('Reports').click();
    const examination = moderator.getByLabel('Examination', { exact: true });
    await examination.selectOption(exam.id);
    await moderator.waitForURL(url => url.searchParams.get('exam') === exam.id);
    assert.equal(new URL(moderator.url()).searchParams.get('exam'), exam.id);
    const report = await artifact(moderator, 'Signed Bundle');
    await moderator.goto(base + '/verify');
    await moderator.getByLabel('Signed ZIP bundle').setInputFiles(report);
    await moderator.getByRole('button', { name: 'Verify Bundle' }).click();
    await moderator.getByText('Valid signature and current revision.').waitFor();

    await teacher.goto(base + '/reports');
    await teacher.getByRole('button', { name: 'Open Appeal', exact: true }).click();
    await teacher.getByLabel('Reason').fill('Recheck the award against the original page.');
    await teacher.getByRole('button', { name: 'Confirm', exact: true }).click();
    await teacher.getByText(/Appeal Open.*Recheck the award/).waitFor();
    await moderator.goto(base + '/reports');
    await moderator.getByRole('button', { name: 'Uphold Prior Decision', exact: true }).click();
    await moderator.getByLabel('Reason').fill('The original evidence supports the prior award.');
    const [decision] = await Promise.all([
      moderator.waitForResponse(response => /\/appeals(?:\/resolve)?$/.test(response.url()) && response.request().method() === 'POST'),
      moderator.getByRole('button', { name: 'Confirm', exact: true }).click()
    ]);
    assert.ok(decision.ok(), 'Appeal decision failed: ' + new URL(decision.url()).pathname + ' (' + decision.status() + ')');
    await moderator.getByText(/Appeal Resolved.*prior award/).waitFor();
    await moderator.goto(base + '/verify');
    await moderator.getByLabel('Signed ZIP bundle').setInputFiles(report);
    await moderator.getByRole('button', { name: 'Verify Bundle' }).click();
    await moderator.getByText('Valid signature and current revision.').waitFor();

    await teacher.getByRole('link', { name: 'Audit Log' }).click();
    await teacher.getByRole('heading', { name: 'Audit Log' }).waitFor();
    await teacher.getByRole('row').filter({ hasText: scriptId }).getByText('MARKS APPROVED', { exact: true }).waitFor();
    await teacher.getByRole('row').filter({ hasText: scriptId }).getByText('ASSESSMENT COMPLETED', { exact: true }).waitFor();
    await teacher.getByRole('row').filter({ hasText: scriptId }).getByText('APPEAL UPHELD', { exact: true }).waitFor();

    const mobile = await signIn(browser, 'marker', true);
    const approveStage = mobile.getByRole('button', { name: 'Approve', exact: true });
    await approveStage.tap();
    assert.equal(await approveStage.getAttribute('aria-pressed'), 'true');
    assert.ok(await mobile.getByRole('link', { name: 'Verify a result' }).isVisible());
    await mobile.goto(base + review);
    await mobile.getByRole('heading', { name: 'Review & Assess Answer' }).waitFor();
    const widths = await mobile.evaluate(() => ({
      page: document.documentElement.clientWidth,
      rendered: document.documentElement.scrollWidth
    }));
    assert.ok(widths.rendered <= widths.page + 1, 'Mobile review has horizontal page overflow');
    assert.equal(await mobile.getByRole('button', { name: 'Submit All Questions' }).count(), 0);
    assert.ok(await mobile.locator('.workbench').evaluate(el =>
      el.querySelector('.document').getBoundingClientRect().bottom <= el.querySelector('.transcription').getBoundingClientRect().top));
    assert.ok(await mobile.locator('.review-main').evaluate(el =>
      el.querySelector('.transcription').getBoundingClientRect().bottom <= el.querySelector('.decision').getBoundingClientRect().top));
    for (const width of [320, 360, 440, 768, 1024, 1440]) {
      await teacher.setViewportSize({width, height: 956});
      for (const route of ['/dashboard', '/scripts', '/rubrics']) {
        await teacher.goto(base + route);
        await teacher.locator('main h1').waitFor();
        const overflow = await teacher.evaluate(() => document.documentElement.scrollWidth > innerWidth + 1);
        assert.equal(overflow, false, route + ' overflows at ' + width + 'px');
      }
      await mobile.setViewportSize({width, height: 956});
      await mobile.goto(base + review);
      await mobile.locator('.workbench').waitFor();
      assert.equal(await mobile.evaluate(() => document.documentElement.scrollWidth > innerWidth + 1), false,
        'Review overflows at ' + width + 'px');
    }
    await mobile.setViewportSize({width: 956, height: 440});
    await mobile.goto(base + review);
    await mobile.locator('.workbench').waitFor();
    assert.equal(await mobile.evaluate(() => document.documentElement.scrollWidth > innerWidth + 1), false,
      'Landscape phone review overflows');
    assert.equal(await mobile.locator('.workspace-sidebar').evaluate(header => {
      const account = header.querySelector('.account').getBoundingClientRect();
      return [...header.querySelectorAll('nav a')].some(link => {
        const bounds = link.getBoundingClientRect();
        return bounds.left < account.right && bounds.right > account.left &&
          bounds.top < account.bottom && bounds.bottom > account.top;
      });
    }), false, 'Landscape account controls overlap the sidebar links');
    await teacher.setViewportSize({width: 1280, height: 900});
    await mobile.emulateMedia({reducedMotion: 'reduce'});
    assert.equal(await mobile.locator('.button').first().evaluate(el => getComputedStyle(el).transitionDuration), '0s');
    console.log('Responsive screens passed at 320, 360, 440, 768, 1024 and 1440 CSS pixels.');
    await teacher.goto(base + '/scripts?status=Approved');
    await teacher.locator('#status-filter').waitFor();
    assert.equal(await teacher.locator('#status-filter').inputValue(), 'Approved');
    for (const status of await teacher.locator('#script-table .badge').allTextContents()) {
      assert.equal(status, 'Approved', 'Dashboard status links must filter the initial table');
    }
    await teacher.locator('#status-filter').selectOption('Pending Moderation');
    await teacher.reload();
    await teacher.locator('#status-filter').waitFor();
    assert.equal(await teacher.locator('#status-filter').inputValue(), 'Pending Moderation');
    await testRubricEligibility(teacher, key);
    await testWholeScriptOcr(teacher, marker, key);
    console.log('Passed ' + engine + ' desktop and mobile workflow, isolated OCR, decimal marking, and signed bundle verification.');
    assert.deepEqual(browserErrors, [], 'Browser JavaScript errors must be investigated');
  } finally {
    for (const recording of recordedContexts.filter(item => !item.closed)) {
      const name = `${engine}-${recording.role}-${recording.index}`;
      for (const [index, page] of recording.context.pages().entries())
        await page.screenshot({path: path.join(artifactDirectory, `${name}-${index}.png`), fullPage: true, animations: 'disabled'}).catch(error => console.error('Screenshot capture:', error.message));
      await recording.context.tracing.stop({path: path.join(artifactDirectory, `${name}-trace.zip`)}).catch(error => console.error('Trace capture:', error.message));
    }
    await browser.close();
  }
}

main().catch(error => { console.error(error); process.exitCode = 1; });
