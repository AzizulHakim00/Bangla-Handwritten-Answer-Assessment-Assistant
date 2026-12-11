# Deployment checklist

Item | Status | Evidence / required next gate
--- | --- | ---
Refresh branch heads and preserve divergence | PASS | Recorded main/public/mobile SHAs; no blind merges
Dedicated review branches and draft PRs | PASS | PRs #3, #4, #5 target their own source branches
Java 21 / native OCR / disposable replica-set suites | PASS | Three local full Maven runs with zero skips; patch reruns tracked separately
Institutional Chromium + WebKit | PASS | Local fresh databases and successful CI
MongoDB-free public profile | PASS | Local startup, PublicDemoTest, dedicated two-engine CI
Compose network/security configuration review | PASS (source inspection only) | Mongo/worker unpublished; isolated networks; nonprivileged worker limits; loopback application port
`docker compose up --build` locally | BLOCKED | Docker executable/usable CLI not available in audit shell; CI executes disposable Compose
Fresh install / upgrade / operator rollback on actual target | NOT TESTED | No hosted target selected or production operator approval
Encrypted restore rehearsal | PASS for synthetic snapshot | AES-GCM archive, BSON/indexes, five private files; 0.826s data restore; originals and old signed report verified after app restart
Institutional RTO/RPO | BLOCKED | No agreed targets; measured tiny synthetic drill is not institutional capacity evidence
Production HTTPS/cookies/forwarded headers | NOT TESTED on production | WebKit local CI checks transport profile; actual domain/certificate/session infrastructure unknown
Real AI credentials and model availability | BLOCKED | No approved credentials or bounded live request budget
Real handwriting / retention policy / institutional thresholds | BLOCKED | Requires authority-provided approvals/data
Android/iOS artifacts and signing | See MOBILE_QA_REPORT.md | Debug signing is not institution-ready release signing
Owner approval to merge/deploy | BLOCKED | Intentionally not requested until critical gates are satisfied; nothing merged/deployed

Before any future deployment: choose the reviewed branch/commit, provision authenticated TLS MongoDB, protect encryption/signing/MFA keys, disable local/demo login for institutional data, configure HTTPS/secure cookies and verify the actual proxy trust boundary. Rehearse upgrade and rollback with a protected consistent snapshot and verify original hashes, current approvals, independent reviewer permissions and existing signatures. Do not apply test database deletion commands to institutional records.
