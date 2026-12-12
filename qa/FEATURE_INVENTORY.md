# Feature inventory

Snapshot: 2026-12-12. A PASS applies only to the behavior named in the row, under the recorded synthetic test environment. It does not imply exhaustive coverage of the larger feature.

Feature | Branch | Role | Test ID | Expected behavior | Actual behavior | Status | Evidence | Defect | Retest result
--- | --- | --- | --- | --- | --- | --- | --- | --- | ---
Credential login and invalid-password denial | main | All | F001 | Credential login and invalid-password denial | Verified named behavior | PASS | LoginTest | â€” | PASS
Configured TOTP and replay checks | main | Teacher/Moderator | F002 | Configured TOTP and replay checks | Verified named behavior | PASS | PilotMfaTest; LoginTest | â€” | PASS
School/demo tenant separation | main | All | F003 | School/demo tenant separation | Verified named behavior | PASS | institutional-chromium.txt; institutional-webkit-fresh.txt | â€” | PASS
Cross-tenant and unassigned-script denial | main | All | F004 | Cross-tenant and unassigned-script denial | Verified named behavior | PASS | ProductAcceptanceTest | â€” | PASS
Exam creation and editing | main | Teacher | F005 | Exam creation and editing | Verified named behavior | PASS | ProductAcceptanceTest; institutional-chromium.txt | â€” | PASS
Unique exam references and decimal maxima | main | Teacher | F006 | Unique exam references and decimal maxima | Verified named behavior | PASS | AssessmentApiTest; ProductAcceptanceTest | â€” | PASS
Rubric totals, versions and signed download | main | Teacher | F007 | Rubric totals, versions and signed download | Verified named behavior | PASS | ProductAcceptanceTest; institutional-chromium.txt | â€” | PASS
PDF/image upload and malformed-file denial | main | Teacher | F008 | PDF/image upload and malformed-file denial | Verified named behavior | PASS | DocumentToolsTest; ProductAcceptanceTest | â€” | PASS
Exam/rubric rebinding eligibility | main | Teacher | F009 | Exam/rubric rebinding eligibility | Verified named behavior | PASS | institutional-chromium.txt; institutional-webkit-fresh.txt | â€” | PASS
Reviewer assignment and assignment scopes | main | Teacher/Marker/Moderator | F010 | Reviewer assignment and assignment scopes | Verified named behavior | PASS | ProductAcceptanceTest | â€” | PASS
Original/page/region viewing | main | Assigned reviewers | F011 | Original/page/region viewing | Verified named behavior | PASS | DocumentToolsTest; institutional-chromium.txt | â€” | PASS
Native printed Bengali plus English OCR | main | Marker | F012 | Native printed Bengali plus English OCR | Verified named behavior | PASS | maven-jdk21-native-mongo.txt (tessdata_best) | â€” | PASS
Native Bengali fast-model exact fixture | main | Marker | F013 | Native Bengali fast-model exact fixture | See evidence and limitations | FAIL | maven-native-mongo.txt (U+09F0 substituted for U+09B0) | ENV-OCR-01 | FAIL
Raw OCR retained separately from human text | main | Marker | F014 | Raw OCR retained separately from human text | Verified named behavior | PASS | DocumentToolsTest; ScriptTranscriptionTest | â€” | PASS
Three-page out-of-order answer grouping | main | Marker | F015 | Three-page out-of-order answer grouping | Verified named behavior | PASS | institutional-chromium.txt; institutional-webkit-fresh.txt | â€” | PASS
Provider faults, fallback and malformed JSON (mocked) | main | Marker | F016 | Provider faults, fallback and malformed JSON (mocked) | Verified named behavior | PASS | GroqClientTest (10 tests) | â€” | PASS
Evidence-bound advisory suggestions | main | Marker | F017 | Evidence-bound advisory suggestions | Verified named behavior | PASS | AiAssessmentTest; AssessmentApiTest | â€” | PASS
Real Groq provider/credential compatibility | main | All | F018 | Real Groq provider/credential compatibility | See evidence and limitations | BLOCKED | Institutional vision/marking not validated; public text/practice only | â€” | BLOCKED
Partial drafts and exact decimal marks | main | Marker | F019 | Partial drafts and exact decimal marks | Verified named behavior | PASS | AssessmentApiTest; institutional-chromium.txt | â€” | PASS
Submission and independent approval | main | Marker/Moderator | F020 | Submission and independent approval | Verified named behavior | PASS | ProductAcceptanceTest; both institutional browsers | â€” | PASS
Return and correction | main | Marker/Moderator | F021 | Return and correction | Verified named behavior | PASS | AssessmentApiTest; ProductAcceptanceTest | â€” | PASS
Appeal reassessment and superseded approvals | main | Teacher/Moderator | F022 | Appeal reassessment and superseded approvals | Verified named behavior | PASS | ProductAcceptanceTest | â€” | PASS
Appeal upholding existing marks | main | Teacher/Moderator | F023 | Appeal upholding existing marks | Verified named behavior | PASS | both institutional browsers | â€” | PASS
Approved CSV/PDF/ZIP export | main | Teacher/Moderator | F024 | Approved CSV/PDF/ZIP export | Verified named behavior | PASS | ProductAcceptanceTest; both institutional browsers | â€” | PASS
Signature alteration/trust/revocation/revision statuses | main | All signed-in roles | F025 | Signature alteration/trust/revocation/revision statuses | Verified named behavior | PASS | ProductAcceptanceTest; ArtifactSignerTest | â€” | PASS
AES-GCM tenant binding and key rotation | main | Server | F026 | AES-GCM tenant binding and key rotation | Verified named behavior | PASS | PrivateDataTest; DocumentToolsTest | â€” | PASS
Teacher audit-log access | main | Teacher | F027 | Teacher audit-log access | Verified named behavior | PASS | ProductAcceptanceTest; both institutional browsers | â€” | PASS
Assistant role guide, next step and OCR status | main | All | F028 | Assistant role guide, next step and OCR status | Verified named behavior | PASS | WorkspaceAssistantTest; both institutional browsers | â€” | PASS
Job leases, idempotency and stale/reassigned reviewers | main | Marker/Worker | F029 | Job leases, idempotency and stale/reassigned reviewers | Verified named behavior | PASS | AssessmentApiTest; DocumentToolsTest; ProductAcceptanceTest | â€” | PASS
Responsive institutional review and reduced motion | main | All | F030 | Responsive institutional review and reduced motion | Verified named behavior | PASS | both institutional browsers; six widths | â€” | PASS
Public dataset images and references | public-demo | Anonymous | F031 | Public dataset images and references | Verified named behavior | PASS | public-chromium.txt; public-webkit.txt | â€” | PASS
Public role switching and independent approval | public-demo | All demo roles | F032 | Public role switching and independent approval | Verified named behavior | PASS | public-chromium.txt; public-webkit.txt | â€” | PASS
Public separate-session isolation and logout reset | public-demo | All demo roles | F033 | Public separate-session isolation and logout reset | Verified named behavior | PASS | PublicDemoTest; both public browsers | â€” | PASS
Public stale versions and institutional write denial | public-demo | All demo roles | F034 | Public stale versions and institutional write denial | Verified named behavior | PASS | both public browsers | â€” | PASS
Public Teacher routes at eight viewport widths | public-demo | Teacher | F035 | Public Teacher routes at eight viewport widths | Verified named behavior | PASS | both public browsers; screenshots/traces | â€” | PASS
All 25 PDF pack counts, archive mappings and PDF readability | public-demo | Teacher | F036 | All 25 PDF pack counts, archive mappings and PDF readability | Verified named behavior | PASS | PracticePackTest (25 combinations + 3 invalid-input tests) | â€” | PASS
Real provider practice output and OCR ground-truth round trip | public-demo | Teacher | F037 | Real provider practice output and OCR ground-truth round trip | See evidence and limitations | BLOCKED | Live 1x1 text pack passed; no end-to-end OCR pack accuracy study | â€” | BLOCKED
Public expiry, revision and global AI abuse boundaries | public-demo | Demo | F038 | Public expiry, revision and global AI abuse boundaries | See evidence and limitations | NOT TESTED | Configuration/source inspected; exhaustive boundary execution absent | â€” | NOT TESTED
Flutter origin validation and responsive login widgets | mobile-app | All | F039 | Flutter origin validation and responsive login widgets | Verified named behavior | PASS | mobile-tests-final.txt (12 tests) | â€” | PASS
Flutter full static analysis | mobile-app | All | F040 | Flutter full static analysis | Verified named behavior | PASS | mobile-analyze-short.txt | â€” | PASS
Mobile Java backend regression | mobile-app | All | F041 | Mobile Java backend regression | Verified named behavior | PASS | mobile-maven.txt (79 tests) | â€” | PASS
Mobile client against newer main backend | mobile-app | All | F042 | Mobile client against newer main backend | Verified named behavior | PASS | mobile-main-compatibility-retest.txt; mobile-own-compatibility.txt | â€” | PASS
Physical Android/iPhone workflows | mobile-app | All | F043 | Physical Android/iPhone workflows | See evidence and limitations | BLOCKED | No physical device evidence | â€” | BLOCKED
iOS unsigned hardware build and simulator startup | mobile-app | All | F044 | iOS unsigned hardware build and simulator startup | Verified named behavior | PASS | CI_RESULTS.md; iphone-simulator.png | â€” | PASS
Native Android three-role, import/export and trusted verification | mobile-app | All | F045 | Native Android three-role, import/export and trusted verification | Verified named behavior | PASS | android-ui-actions.txt; android-verified.png | â€” | PASS
Existing hosted public HTTPS/session boundary | public-demo | Anonymous | F046 | Existing hosted public HTTPS/session boundary | Verified named behavior | PASS | hosted-readonly.json; original unpatched source | â€” | PASS
Live public text and 1x1 practice provider connection | public-demo | Teacher | F047 | Live public text and 1x1 practice provider connection | Verified named behavior | PASS | hosted-ai.json; hosted-pack-validation.json | â€” | PASS
Android ARM64 development-signed release APK build | mobile-app | All | F048 | Android ARM64 development-signed release APK build | Verified named behavior | PASS | mobile-apk.txt (17.3 MiB) | â€” | PASS
Dependency advisory scan and compatible security patches | all | Operator | F049 | Dependency advisory scan and compatible security patches | Verified named behavior | PASS | maven-security-final.txt; dependency-osv.json; Boot 4 follow-up strict CI: zero matches | â€” | PASS
Evaluator case IDs, Boolean fields, labels and thresholds | main | Evaluation operator | F050 | Evaluator case IDs, Boolean fields, labels and thresholds | Verified named behavior | PASS | evaluator-retest.txt (14 tests) | BUG-001â€“004 | PASS
Read-only workspace concurrency through 50 users | main | Teacher | F051 | Read-only workspace concurrency through 50 users | Verified named behavior | PASS | performance.json (910 requests) | â€” | PASS
Encrypted backup restore and existing signed report | main | Operator | F052 | Encrypted backup restore and existing signed report | Verified named behavior | PASS | recovery-restore.json; recovery-after.txt | â€” | PASS
Representative consented writer-disjoint handwriting accuracy | all | Institution | F053 | Representative consented writer-disjoint handwriting accuracy | See evidence and limitations | BLOCKED | No approved real-writer dataset or thresholds | â€” | BLOCKED
Public real-handwriting OCR accuracy | main | Reviewer | F054 | Public real-handwriting OCR accuracy | See evidence and limitations | FAIL | handwriting-public-benchmark.json; 53 cases / 46 writers; CER 88.19% | ENV-OCR-01 | FAIL
Dedicated Android release signing and missing-key guard | mobile-app | Release owner | F055 | Dedicated Android release signing and missing-key guard | Verified named behavior | PASS | android-release-signing.json; direct build and guard checks | â€” | PASS
Boot 3 to 4 upgrade, new writes and rollback | main | Operator | F056 | Boot 3 to 4 upgrade, new writes and rollback | Verified named behavior | PASS | upgrade-rollback.json; originals/marks/old and new signatures | â€” | PASS
Production HTTPS, rollback and deployment acceptance | all | Operator | F057 | Production HTTPS, rollback and deployment acceptance | See evidence and limitations | BLOCKED | No production deployment authorization; Compose unavailable locally | â€” | BLOCKED

Total inventoried behavior groups: 57. Granularity is behavior groups, not individual buttons or every acceptance permutation.
