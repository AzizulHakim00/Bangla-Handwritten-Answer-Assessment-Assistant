# Test execution report

Follow-up: [PRODUCTION_FOLLOWUP.md](PRODUCTION_FOLLOWUP.md) records the newer framework migration, actual handwriting findings, Android signing and upgrade/rollback evidence. The earlier run details below are historical.

Executed 2026-12-11â€“12, Windows x64, Java 21.0.8, Maven 3.9.12, Python 3.13, Node 22.14.0 for isolated npm tools, Playwright 1.57.0, Flutter 3.50.1/Dart 3.14.0, MongoDB 8.0.4 replica set `p33`, Tesseract 5.5.0.20241111 with best Bengali script data and Noto Sans Bengali. Java 23 initial runs are retained as baseline evidence; final Java runs use 21.

## Final local runs

Check | Executed | Passed | Failed | Skipped | Status | Evidence under `qa/evidence/`
--- | ---: | ---: | ---: | ---: | --- | ---
Main Maven verification | 82 | 82 | 0 | 0 | PASS | maven-security-final.txt
Public Maven verification + all practice count combinations | 113 | 113 | 0 | 0 | PASS | public-maven-pack-final.txt
Mobile-branch Maven verification | 79 | 79 | 0 | 0 | PASS | mobile-maven-final.txt
Python evaluator regression | 14 | 14 | 0 | 0 | PASS | evaluator-retest.txt
Flutter tests | 12 | 12 | 0 | 0 | PASS | mobile-tests-final.txt
Total branch test invocations | 300 | 300 | 0 | 0 | PASS within stated scope | Shared tests repeat between branches

Additional checks: `node --check` for frontend and acceptance scripts PASS; frontend smoke renders 12 pages plus empty/login modes PASS; institutional Chromium and WebKit workflow groups PASS; public Chromium and WebKit workflow groups PASS; Flutter analysis PASS; Android ARM64 release APK build PASS (development signed); corrected mobile API scenario PASS against both backends; 910 load requests PASS; encrypted recovery PASS. These are not added to the 300 test-method total.

## Commands and isolation

Run from each branch clone with the locally installed tools on PATH:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\openjdk\jdk-21.0.8'
$env:OCR_NATIVE_TEST='true'
$env:P33_TEST_MONGO_URI='mongodb://localhost:27133/p33_unique_test_database?replicaSet=p33'
$env:TESSDATA_PREFIX='<isolated-tesseract-directory>/tessdata'
$env:JAVA_TOOL_OPTIONS='-Dsun.java2d.fontpath=<isolated-font-directory>'
node --check src/main/resources/static/js/app.js
node scripts/frontend-smoke.cjs
python scripts/test_evaluate.py
python -m unittest discover -s scripts -p 'test_evaluate*.py' -v
mvn -B verify
mvn -B dependency:list -DoutputFile=qa/evidence/dependencies.txt
python qa/dependency_audit.py
```

The replica set was started with an audit-local `mongod` binary, localhost binding, port 27133 and `qa/runtime/db`; initialized with `replSetInitiate` using PyMongo. Existing institutional databases were never used. Native prerequisites were downloaded/extracted into `qa/tools`, not committed. The original Maven offline attempt failed because dependencies were not cached; approved online resolution succeeded.

Institutional browser runs use a fresh server/database for each engine, synthetic passwords, `ASSESSMENT_LOCAL_DEMO=true`, `ASSESSMENT_DEMO_WORKSPACE=true`, `ASSESSMENT_PARTITIONED=true` and AI disabled. Set `PLAYWRIGHT_MODULE` to the isolated installed package, `P33_BROWSER_URL` to the local server and `P33_BROWSER_ISOLATED_DEMO=1`, then run `node scripts/browser-acceptance.cjs` with `P33_BROWSER_ENGINE=chromium` or `webkit`. Chromium used port 18086; WebKit used 18087 and a fresh database. Full latest-code container/TLS results are linked in CI_RESULTS.md.

Public server: `mvn -B spring-boot:run -Dspring-boot.run.profiles=public-demo -Dspring-boot.run.arguments="--server.port=18085 --assessment.storage=target/public-browser-storage"`. Run `node scripts/public-demo-acceptance.cjs` separately for Chromium/WebKit. No MongoDB or provider key is required. Eight widths: 320, 360, 390, 440, 768, 1024, 1440, 1920. Traces/screenshots are under the public clone's `target/public-browser` and retained by public-demo CI.

Mobile commands from `mobile/`: `flutter pub get`, `flutter analyze`, `flutter test`, `flutter build apk --release --target-platform android-arm64`, `dart run tool/verify_backend.dart http://localhost:18087`, and the same verifier against mobile backend port 18089. The SDK clone initially exceeded Windows path limits; enabling Git long paths and using a short temporary SDK location resolved analysis. An automatically added iOS build-directory exclusion is retained. No physical device test is claimed.

## Baselines, failure accounting and exclusions

- Original Python suite: 2 PASS. New regression baseline: 10 methods, 28 failed subcases and 8 errors; those are subcases, not 36 separate product defects. Final suite: 14 PASS.
- Initial main Maven: 82 invocations, 79 passed, 2 failed native prerequisites, 1 skipped MongoDB lifecycle. With replica set: 80 passed/2 native failures/0 skipped. Best-model Java 21: all 82 passed.
- Windows fast-model Bengali fixture still has retained FAIL evidence. No normalization hack or relaxed assertion was introduced to hide it.
- One WebKit attempt reused Chromium's nonempty workspace and failed an empty-queue expectation. The fresh-database rerun passed.
- Public logout harness first expected a redirect query parameter the app intentionally removes; corrected to the actual `/login` contract, retaining the state-reset assertion.
- Recovery harness first compared omitted JSON fields with JavaScript `undefined`; serialization-normalized comparison passed, including original hashes and signature checks.
- Dependency packaging initially tried to replace JARs held by audit app processes. Those synthetic processes were stopped and packaging was rerun; tests had already passed. This was an audit-environment file lock, not a code/test skip.
- CI mobile backend first inherited demo-mode settings and failed the password-only login assertion. Explicit test configuration fixes the setup; original security assertions remain.

Individual blocked/unexecuted scenario counts are not established for the exhaustive brief. See RELEASE_READINESS.md for six external gate groups and FEATURE_INVENTORY.md for behavior-group statuses. A green suite is not evidence that every role/route/body/concurrency permutation was exercised.

## Additional native and hosted evidence

Native Android emulator journey passed: three roles, camera/file picker, manual review, saved draft recovery, approval, signed export and trusted VALID verification; landscape, 1.3 text scale and background/resume exercised. Driver mistakes/retries are retained in android-ui-actions.txt. iOS final-code build/simulator startup passed in CI. Five anonymous hosted GETs and two bounded synthetic public Groq requests passed, including 1Ã—1 generated pack download/render/map validation. These scenario groups are additional to the 300 automated test invocations. Hosted QA patches were not deployed. See MOBILE_QA_REPORT.md and DEPLOYMENT_CHECKLIST.md.

Follow-up inventory: 57 behavior groups — 49 PASS, 2 FAIL (fast-model exact fixture and actual public handwriting accuracy), 5 BLOCKED and 1 NOT TESTED. These group statuses are separate from 300 final automated branch-suite invocations (shared tests repeat). The real handwriting benchmark adds 53 measured cases, not 53 passing accuracy assertions. See CI_RESULTS.md for exact migrated-code runs and FOLLOWUP_CHANGED_FILES.json for branch-specific changed paths.

Live-provider follow-up adds six passing offline probe regression methods, two successful synthetic provider calls, and one passing production-class live text-advisory check with manually verified synthetic input. The handwriting study is incomplete: 49 processed cases (46 valid + three invalid/rejected outputs counted as empty), four quota-blocked/unexecuted. Do not add provider requests to unit-test-method totals or report all 53 handwriting cases as completed.
