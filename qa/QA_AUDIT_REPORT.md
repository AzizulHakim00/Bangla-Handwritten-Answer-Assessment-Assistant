# Product 33 engineering audit

Follow-up: [PRODUCTION_FOLLOWUP.md](PRODUCTION_FOLLOWUP.md) records the newer framework migration, actual handwriting findings, Android signing and upgrade/rollback evidence. The earlier run details below are historical.

Audit started 2026-12-11 and continued 2026-12-12 (Asia/Dhaka). Verdict: **NOT READY for institutional production approval**. Substantial synthetic engineering verification passes; remaining institutional, signing, platform and exhaustive-coverage gates are explicitly recorded below and in RELEASE_READINESS.md.

## Source snapshots and isolation

Branch | Refreshed source SHA | QA branch | Pull request
--- | --- | --- | ---
main | `385a51ed0558af996c56b92b3512aa824455a170` | `qa/product33-audit-20261211` | [#3](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/pull/3)
deploy/public-assessment-demo | `59a3171de93a373f3637893a224fe94bcb00ab19` | `qa/public-demo-audit-20261211` | [#4](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/pull/4)
mobile-app | `f5cf2b81f5eb3f0537175ca53b9ff7753750f4cd` | `qa/mobile-audit-20261211` | [#5](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/pull/5)

Public demo remains 16 commits ahead of main. Mobile remains 17 ahead and 5 behind main. The r6/r7 verification, workspace-assistant, check-live-chat and assessment-experience branches are ancestors of main. `ui/spatial-assessment-workspace` has three additional commits; its spatial UI was subsequently incorporated/reworked in the public lineage. It is an alternate UI experiment, not justification to overwrite the retained product design. Supported public practice packs and native mobile code remain on their own reviewed branches.

The original Rajon-v2 directory contains an unrelated Rust project and failed filesystem creation probes. It was not overwritten. Three isolated clones were created under this chat's writable visualization directory (`product33`, `product33-public`, `product33-mobile`). Synthetic MongoDB databases use localhost:27133 with `p33_*` names; no production database URI or student records were used; two later synthetic public AI checks used the existing hosted configuration without reading credentials. Tools, private keys and encrypted drill backups are excluded from Git.

## Architecture and traced functionality

Thymeleaf `app.html` supplies CSRF/security metadata; `app.js`, assistant JavaScript and CSS render role-specific workflows. `SecurityConfig`, `InstitutionAccounts`, `LocalDemoLogin`, `PilotMfa` and `AccessScope` enforce session, role, tenant and reviewer boundaries. AssessmentApi owns exams/rubrics/uploads/assignment/review/appeal transitions; ProductApi supplies versioned marking/review endpoints. DocumentApi/DocumentService/NativeOcr handle validated originals, page rendering and OCR; the separate bearer-authenticated document worker provides deployment isolation. AssessmentJobs and AssessmentJobWorker persist idempotent leased work. AiAssessment, Suggestions, GroqClient and WorkspaceAssistant provide advisory AI and role guidance.

WorkspaceService/WorkspaceRepository support aggregate and partitioned MongoDB records; partitioned writes use transactions and version checks. WorkspacePrivacy/PrivateData protect documents and derived text with tenant-bound AES-GCM. ArtifactSigner and ReportService bind rubrics/approvals/exports to Ed25519 signatures and SHA-256. PublicDemoWorkspace supplies bounded session copies without MongoDB; PracticePack/PracticePdf generate synthetic Bangla packs. Flutter uses the same authenticated APIs through `mobile/lib/api.dart`; platform runners provide camera/import/export integration. Docker Compose separates app, private document worker, database and optional Caddy TLS.

The feature matrix identifies 57 behavior groups and covers those groups rather than claiming every individual button/permutation. Controller inventories contain 43 main, 46 public and 42 mobile-branch page/API routes. Authentication filters, static resources and worker endpoints are additional surfaces. See FEATURE_INVENTORY.md, API_TEST_MATRIX.md and ROLE_PERMISSION_MATRIX.md for trace/evidence boundaries.

## Completed engineering changes

- Fixed all four evaluator integrity defects; added strict schema, label, duration and threshold validation, duplicate-JSON rejection and numeric-overflow handling. Fourteen evaluator tests pass.
- Fixed the mobile verifier's hardcoded school reviewer identities; the corrected client completes the lifecycle against both mobile and newer main backends.
- Made the password-only login test explicitly independent of inherited demo-mode environment variables. This preserves its original assertions and the separate demo-login tests.
- Updated Spring Boot 3.5.7 â†’ 3.5.16, PDFBox 3.0.5 â†’ 3.0.8, and compatible Jackson 2.21.9, Tomcat 10.1.63 and Log4j 2.25.6 patches on all three QA branches. Final OSV output still contains three conditional Spring advisories; see SECURITY_AUDIT.md.
- Added independent public-demo Chromium/WebKit acceptance and CI artifacts. Added 25 count-combination practice-pack tests and three invalid-input tests; generated PDFs are parsed/rendered and ground-truth mappings checked.
- Retained institutional browser screenshots/traces and Java test reports in CI. Mobile CI now executes backend tests with native OCR/replica-set integration rather than skipped-test packaging.
- Added reproducible bounded performance, dependency-reporting and isolated encrypted recovery scripts.

## Evidence and limits

Final local automated test methods/invocations: main Java 82, public Java 113, mobile Java 79, Python 14, Flutter 12: **300 passed, zero failed, zero skipped** for those final runs. This total sums branch suites and includes shared tests repeated across branches; it is not 300 unique product behaviors. Four browser workflows passed before the final dependency update; current-code CI results are recorded in CI_RESULTS.md. Additional load checks completed 910 successful read-only requests. iOS hardware and simulator build/launch also passed in hosted CI; the startup screenshot was visually inspected.

Historical failures are preserved: evaluator baseline subcases; missing native prerequisites; fast-model Bengali substitution; WebKit reused-workspace setup; Flutter SDK path limits; recovery optional-field comparison; Windows JAR locks; and mobile CI demo-environment leakage. Successful retests do not erase these records. The fast-model difference remains a deployment constraint.

Encrypted recovery restored 43 synthetic records across six collections, indexes and five private files; application-level checks compared decrypted original hashes, scores, states and an existing signed report. This is a small functional rehearsal, not an institutional RTO/RPO guarantee. Real handwriting/institutional vision AI, physical devices, production signing, full proxy/database acceptance and target upgrade/rollback and every security/API/accessibility permutation remain blocked or not fully tested. Nothing was merged or deployed.

Final executable-code CI is green for main, public demo, Android/live mobile API and institutional browser suites on all three branches. Exact revisions and the separate iOS run are linked in CI_RESULTS.md. Source-history secret scanning is clean after the one documented synthetic-filename false-positive rule.

Android native Teacherâ†’Markerâ†’Moderator workflow, camera/import, saved draft recovery, approval, ZIP export and trusted native verification passed on the isolated API 36 emulator. Hosted public HTTPS/session flags and two bounded live Groq text/practice requests passed; hosted source remains the original unpatched public revision. See MOBILE_QA_REPORT.md and DEPLOYMENT_CHECKLIST.md for exact scope.

Production follow-up: the three Spring advisory matches were removed by the tested Boot 4 migration (fresh 68-coordinate strict scans: zero matches). Dedicated Android signing and synthetic upgrade/write/rollback now pass. Real public handwriting evaluation exposed poor OCR (CER 88.19%); physical-device, Apple, institutional vision/accuracy and operational-policy acceptance remain unavailable. See PRODUCTION_FOLLOWUP.md.
