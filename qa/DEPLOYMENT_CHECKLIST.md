# Deployment checklist

Follow-up: [PRODUCTION_FOLLOWUP.md](PRODUCTION_FOLLOWUP.md) records the newer framework migration, actual handwriting findings, Android signing and upgrade/rollback evidence. The earlier run details below are historical.

Item | Status | Evidence / required next gate
--- | --- | ---
Refresh branch heads and preserve divergence | PASS | Recorded main/public/mobile SHAs; no blind merges
Dedicated review branches and draft PRs | PASS | PRs #3, #4, #5 target their own source branches
Java 21 / native OCR / disposable replica-set suites | PASS | Three local full Maven runs with zero skips; patch reruns tracked separately
Institutional Chromium + WebKit | PASS | Local fresh databases and successful CI
MongoDB-free public profile | PASS | Local startup, PublicDemoTest, dedicated two-engine CI
Compose network/security configuration review | PASS (source inspection only) | Mongo/worker unpublished; isolated networks; nonprivileged worker limits; loopback application port
`docker compose up --build` locally | BLOCKED | Docker executable/usable CLI not available in audit shell; CI executes disposable Compose
Fresh install / upgrade / operator rollback on actual target | NOT TESTED | Existing Render public demo inspected; institutional target upgrade/rollback and deployment acceptance remain unexecuted
Encrypted restore rehearsal | PASS for synthetic snapshot | AES-GCM archive, BSON/indexes, five private files; 0.826s data restore; originals and old signed report verified after app restart
Institutional RTO/RPO | BLOCKED | No agreed targets; measured tiny synthetic drill is not institutional capacity evidence
Hosted public HTTPS and session flags | PASS in observed scope | Five HTTPS checks, secure cookie flags and matching deployed-source JS; full proxy trust/production DB verification not established
Public demo live AI connectivity | PASS for two bounded requests | Existing configured provider, new isolated synthetic session; institutional vision/privacy acceptance remains blocked
Real handwriting / retention policy / institutional thresholds | BLOCKED | Requires authority-provided approvals/data
Android/iOS artifacts and signing | See MOBILE_QA_REPORT.md | Debug signing is not institution-ready release signing
Owner approval to merge/deploy | BLOCKED | Intentionally not requested until critical gates are satisfied; nothing merged/deployed

Before any future deployment: choose the reviewed branch/commit, provision authenticated TLS MongoDB, protect encryption/signing/MFA keys, disable local/demo login for institutional data, configure HTTPS/secure cookies and verify the actual proxy trust boundary. Rehearse upgrade and rollback with a protected consistent snapshot and verify original hashes, current approvals, independent reviewer permissions and existing signatures. Do not apply test database deletion commands to institutional records.

## Existing hosted public demo

User selected Render's My Workspace. Read-only inspection found `bangla-assessment-demo`, Singapore free instance, public-demo profile, source branch `deploy/public-assessment-demo`, live source commit `59a3171de93a373f3637893a224fe94bcb00ab19`, deployed 2026-12-08. The service remains on that original source revision, including its older dependencies; none of the QA PR fixes have been deployed. Auto-deploy follows the unchanged source branch. No Render settings, secrets or deployment state were changed, and environment values were not read.

Five anonymous HTTPS checks passed: dataset/login/app JavaScript/sample JSON returned 200; unauthenticated workspace returned 401. The JavaScript SHA-256 matches the deployed source. HSTS, CSP, SAMEORIGIN and Secure/HttpOnly/SameSite=Lax session flags were observed. First free-instance wake-up timed out after 60 seconds; warm checks completed in 0.085â€“0.139 seconds. No explicit HTTP health-check path is configured (default TCP check). These are availability/configuration observations, not an uptime or load guarantee. See `evidence/hosted-readonly.json`.

Two bounded AI application requests used a new isolated public Teacher session and synthetic prompts: a role question and a 1-question Ã— 1-student practice pack. Both returned HTTP 200 and source `Groq AI`; the pack ZIP downloaded successfully. All three generated PDFs parsed/rendered as one page each; the Bangla student page was visually inspected and its ground-truth question mapping validated. No API key was read and no school records were used. Institutional vision/marking, quota exhaustion, provider privacy acceptance and full OCR accuracy remain unverified. See `evidence/hosted-ai.json` and `evidence/hosted-pack-validation.json`.

## Upgrade/write/rollback follow-up

On a fresh copy of the synthetic restored database and private storage, Boot 3→4 preserved original hashes, scores and old trusted reports. The mobile client then completed new review/approval/appeal/export writes; rollback to Boot 3 verified all three originals, current saved states and the new signed report. All checks pass in evidence/upgrade-rollback.json. Startup observations (8.108s baseline, 7.488s upgrade, 12.755s rollback) are not institutional RTO/RPO commitments. The actual hosted source was unchanged.
