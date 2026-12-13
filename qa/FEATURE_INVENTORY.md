# Feature inventory

Snapshot: 2026-12-12. A PASS applies only to the behavior named in the row, under the recorded synthetic test environment. It does not imply exhaustive coverage of the larger feature.

Feature | Branch | Role | Test ID | Expected behavior | Actual behavior | Status | Evidence | Defect | Retest result
--- | --- | --- | --- | --- | --- | --- | --- | --- | ---
Credential login and invalid-password denial | main | All | F001 | Credential login and invalid-password denial | Verified named behavior | PASS | LoginTest | — | PASS
Configured TOTP and replay checks | main | Teacher/Moderator | F002 | Configured TOTP and replay checks | Verified named behavior | PASS | PilotMfaTest; LoginTest | — | PASS
School/demo tenant separation | main | All | F003 | School/demo tenant separation | Verified named behavior | PASS | institutional-chromium.txt; institutional-webkit-fresh.txt | — | PASS
Cross-tenant and unassigned-script denial | main | All | F004 | Cross-tenant and unassigned-script denial | Verified named behavior | PASS | ProductAcceptanceTest | — | PASS
Exam creation and editing | main | Teacher | F005 | Exam creation and editing | Verified named behavior | PASS | ProductAcceptanceTest; institutional-chromium.txt | — | PASS
Unique exam references and decimal maxima | main | Teacher | F006 | Unique exam references and decimal maxima | Verified named behavior | PASS | AssessmentApiTest; ProductAcceptanceTest | — | PASS
Rubric totals, versions and signed download | main | Teacher | F007 | Rubric totals, versions and signed download | Verified named behavior | PASS | ProductAcceptanceTest; institutional-chromium.txt | — | PASS
PDF/image upload and malformed-file denial | main | Teacher | F008 | PDF/image upload and malformed-file denial | Verified named behavior | PASS | DocumentToolsTest; ProductAcceptanceTest | — | PASS
Exam/rubric rebinding eligibility | main | Teacher | F009 | Exam/rubric rebinding eligibility | Verified named behavior | PASS | institutional-chromium.txt; institutional-webkit-fresh.txt | — | PASS
Reviewer assignment and assignment scopes | main | Teacher/Marker/Moderator | F010 | Reviewer assignment and assignment scopes | Verified named behavior | PASS | ProductAcceptanceTest | — | PASS
Original/page/region viewing | main | Assigned reviewers | F011 | Original/page/region viewing | Verified named behavior | PASS | DocumentToolsTest; institutional-chromium.txt | — | PASS
Native printed Bengali plus English OCR | main | Marker | F012 | Native printed Bengali plus English OCR | Verified named behavior | PASS | maven-jdk21-native-mongo.txt (tessdata_best) | — | PASS
Native Bengali fast-model exact fixture | main | Marker | F013 | Native Bengali fast-model exact fixture | See evidence and limitations | FAIL | maven-native-mongo.txt (U+09F0 substituted for U+09B0) | ENV-OCR-01 | FAIL
Raw OCR retained separately from human text | main | Marker | F014 | Raw OCR retained separately from human text | Verified named behavior | PASS | DocumentToolsTest; ScriptTranscriptionTest | — | PASS
Three-page out-of-order answer grouping | main | Marker | F015 | Three-page out-of-order answer grouping | Verified named behavior | PASS | institutional-chromium.txt; institutional-webkit-fresh.txt | — | PASS
Provider faults, fallback and malformed JSON (mocked) | main | Marker | F016 | Provider faults, fallback and malformed JSON (mocked) | Verified named behavior | PASS | GroqClientTest (10 tests) | — | PASS
Evidence-bound advisory suggestions | main | Marker | F017 | Evidence-bound advisory suggestions | Verified named behavior | PASS | AiAssessmentTest; AssessmentApiTest | — | PASS
Live vision/text provider credential and JSON contracts | main | Operator | F018 | Live vision/text provider credential and JSON contracts | Verified named behavior | PASS | live-provider-smoke.json; two synthetic real-provider requests | — | PASS
Partial drafts and exact decimal marks | main | Marker | F019 | Partial drafts and exact decimal marks | Verified named behavior | PASS | AssessmentApiTest; institutional-chromium.txt | — | PASS
Submission and independent approval | main | Marker/Moderator | F020 | Submission and independent approval | Verified named behavior | PASS | ProductAcceptanceTest; both institutional browsers | — | PASS
Return and correction | main | Marker/Moderator | F021 | Return and correction | Verified named behavior | PASS | AssessmentApiTest; ProductAcceptanceTest | — | PASS
Appeal reassessment and superseded approvals | main | Teacher/Moderator | F022 | Appeal reassessment and superseded approvals | Verified named behavior | PASS | ProductAcceptanceTest | — | PASS
Appeal upholding existing marks | main | Teacher/Moderator | F023 | Appeal upholding existing marks | Verified named behavior | PASS | both institutional browsers | — | PASS
Approved CSV/PDF/ZIP export | main | Teacher/Moderator | F024 | Approved CSV/PDF/ZIP export | Verified named behavior | PASS | ProductAcceptanceTest; both institutional browsers | — | PASS
Signature alteration/trust/revocation/revision statuses | main | All signed-in roles | F025 | Signature alteration/trust/revocation/revision statuses | Verified named behavior | PASS | ProductAcceptanceTest; ArtifactSignerTest | — | PASS
AES-GCM tenant binding and key rotation | main | Server | F026 | AES-GCM tenant binding and key rotation | Verified named behavior | PASS | PrivateDataTest; DocumentToolsTest | — | PASS
Teacher audit-log access | main | Teacher | F027 | Teacher audit-log access | Verified named behavior | PASS | ProductAcceptanceTest; both institutional browsers | — | PASS
Assistant role guide, next step and OCR status | main | All | F028 | Assistant role guide, next step and OCR status | Verified named behavior | PASS | WorkspaceAssistantTest; both institutional browsers | — | PASS
Job leases, idempotency and stale/reassigned reviewers | main | Marker/Worker | F029 | Job leases, idempotency and stale/reassigned reviewers | Verified named behavior | PASS | AssessmentApiTest; DocumentToolsTest; ProductAcceptanceTest | — | PASS
Responsive institutional review and reduced motion | main | All | F030 | Responsive institutional review and reduced motion | Verified named behavior | PASS | both institutional browsers; six widths | — | PASS
Public dataset images and references | public-demo | Anonymous | F031 | Public dataset images and references | Verified named behavior | PASS | public-chromium.txt; public-webkit.txt | — | PASS
Public role switching and independent approval | public-demo | All demo roles | F032 | Public role switching and independent approval | Verified named behavior | PASS | public-chromium.txt; public-webkit.txt | — | PASS
Public separate-session isolation and logout reset | public-demo | All demo roles | F033 | Public separate-session isolation and logout reset | Verified named behavior | PASS | PublicDemoTest; both public browsers | — | PASS
Public stale versions and institutional write denial | public-demo | All demo roles | F034 | Public stale versions and institutional write denial | Verified named behavior | PASS | both public browsers | — | PASS
Public Teacher routes at eight viewport widths | public-demo | Teacher | F035 | Public Teacher routes at eight viewport widths | Verified named behavior | PASS | both public browsers; screenshots/traces | — | PASS
All 25 PDF pack counts, archive mappings and PDF readability | public-demo | Teacher | F036 | All 25 PDF pack counts, archive mappings and PDF readability | Verified named behavior | PASS | PracticePackTest (25 combinations + 3 invalid-input tests) | — | PASS
Real provider practice output and OCR ground-truth round trip | public-demo | Teacher | F037 | Real provider practice output and OCR ground-truth round trip | See evidence and limitations | BLOCKED | Live 1x1 text pack passed; no end-to-end OCR pack accuracy study | — | BLOCKED
Public expiry, revision and global AI abuse boundaries | public-demo | Demo | F038 | Public expiry, revision and global AI abuse boundaries | See evidence and limitations | NOT TESTED | Configuration/source inspected; exhaustive boundary execution absent | — | NOT TESTED
Flutter origin validation and responsive login widgets | mobile-app | All | F039 | Flutter origin validation and responsive login widgets | Verified named behavior | PASS | mobile-tests-final.txt (12 tests) | — | PASS
Flutter full static analysis | mobile-app | All | F040 | Flutter full static analysis | Verified named behavior | PASS | mobile-analyze-short.txt | — | PASS
Mobile Java backend regression | mobile-app | All | F041 | Mobile Java backend regression | Verified named behavior | PASS | mobile-maven.txt (79 tests) | — | PASS
Mobile client against newer main backend | mobile-app | All | F042 | Mobile client against newer main backend | Verified named behavior | PASS | mobile-main-compatibility-retest.txt; mobile-own-compatibility.txt | — | PASS
Physical Android/iPhone workflows | mobile-app | All | F043 | Physical Android/iPhone workflows | See evidence and limitations | BLOCKED | No physical device evidence | — | BLOCKED
iOS unsigned hardware build and simulator startup | mobile-app | All | F044 | iOS unsigned hardware build and simulator startup | Verified named behavior | PASS | CI_RESULTS.md; iphone-simulator.png | — | PASS
Native Android three-role, import/export and trusted verification | mobile-app | All | F045 | Native Android three-role, import/export and trusted verification | Verified named behavior | PASS | android-ui-actions.txt; android-verified.png | — | PASS
Existing hosted public HTTPS/session boundary | public-demo | Anonymous | F046 | Existing hosted public HTTPS/session boundary | Verified named behavior | PASS | hosted-readonly.json; original unpatched source | — | PASS
Live public text and 1x1 practice provider connection | public-demo | Teacher | F047 | Live public text and 1x1 practice provider connection | Verified named behavior | PASS | hosted-ai.json; hosted-pack-validation.json | — | PASS
Android ARM64 development-signed release APK build | mobile-app | All | F048 | Android ARM64 development-signed release APK build | Verified named behavior | PASS | mobile-apk.txt (17.3 MiB) | — | PASS
Dependency advisory scan and compatible security patches | all | Operator | F049 | Dependency advisory scan and compatible security patches | Verified named behavior | PASS | maven-security-final.txt; dependency-osv.json; Boot 4 follow-up strict CI: zero matches | — | PASS
Evaluator case IDs, Boolean fields, labels and thresholds | main | Evaluation operator | F050 | Evaluator case IDs, Boolean fields, labels and thresholds | Verified named behavior | PASS | evaluator-retest.txt (14 tests) | BUG-001–004 | PASS
Read-only workspace concurrency through 50 users | main | Teacher | F051 | Read-only workspace concurrency through 50 users | Verified named behavior | PASS | performance.json (910 requests) | — | PASS
Encrypted backup restore and existing signed report | main | Operator | F052 | Encrypted backup restore and existing signed report | Verified named behavior | PASS | recovery-restore.json; recovery-after.txt | — | PASS
Representative consented writer-disjoint handwriting accuracy | all | Institution | F053 | Representative consented writer-disjoint handwriting accuracy | See evidence and limitations | BLOCKED | No approved real-writer dataset or thresholds | — | BLOCKED
Default Tesseract public real-handwriting OCR accuracy | main | Reviewer | F054 | Default Tesseract public real-handwriting OCR accuracy | See evidence and limitations | FAIL | handwriting-public-benchmark.json; 53 cases / 46 writers; CER 88.19% | ENV-OCR-01 | FAIL
Optional Orus benchmark reproducibility, not accuracy acceptance | feature/local-bangla-ocr | Reviewer | F055 | Optional Orus benchmark reproducibility, not accuracy acceptance | Verified named behavior | PASS | orus-reproduction.json; 53 cases / 46 writers; CER 25.24%; WER 82.56% | — | PASS
Orus JPEG/PDF private worker and source geometry guards | feature/local-bangla-ocr | Marker | F056 | Orus JPEG/PDF private worker and source geometry guards | Verified named behavior | PASS | orus-worker-local.json; test_reader.py; LocalReadingTest; WorkerClientContractTest | — | PASS
Dedicated Android release signing and missing-key guard | mobile-app | Release owner | F057 | Dedicated Android release signing and missing-key guard | Verified named behavior | PASS | android-release-signing.json; direct build and guard checks | — | PASS
Boot 3 to 4 upgrade, new writes and rollback | main | Operator | F058 | Boot 3 to 4 upgrade, new writes and rollback | Verified named behavior | PASS | upgrade-rollback.json; originals/marks/old and new signatures | — | PASS
Production HTTPS, rollback and deployment acceptance | all | Operator | F059 | Production HTTPS, rollback and deployment acceptance | See evidence and limitations | BLOCKED | No production deployment authorization; Compose unavailable locally | — | BLOCKED

Total inventoried behavior groups: 59. Granularity is behavior groups, not individual buttons or every acceptance permutation.
