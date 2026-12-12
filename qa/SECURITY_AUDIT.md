# Security audit

Follow-up: [PRODUCTION_FOLLOWUP.md](PRODUCTION_FOLLOWUP.md) records the newer framework migration, actual handwriting findings, Android signing and upgrade/rollback evidence. The earlier run details below are historical.

Scope: source review and synthetic isolated tests, not a production penetration-test attestation. No real credentials, institutional records or external AI inputs were used. Known evaluator-integrity P1 defects are fixed; general production approval remains withheld.

## Verified controls

Credential/disabled-account rejection, BCrypt, configured TOTP/replay behavior, CSRF, role restrictions, tenant/assignment scopes, independent approval and optimistic versions have automated evidence in LoginTest, PilotMfaTest, AssessmentApiTest, ProductAcceptanceTest and browser workflows. PrivateDataTest/DocumentToolsTest exercise AES-GCM integrity/tenant binding and key rotation. ArtifactSignerTest and lifecycle tests exercise trusted keys, tampering, revocation, superseded and unavailable/legacy signatures. Upload paths validate type/signature/size/pages/pixels before OCR; the private worker uses a bearer token, bounded queue, process/container limits and private network. Public sessions use copied synthetic state and deny institutional writes.

Client rendering escapes source/assistant text; assistant context is role/tenant bound and advisory. Public practice-pack downloads check session ownership, user and tenant. Production cookies/proxy headers depend on deployment configuration and were not certified on an actual public domain. Source input constraints restrict CSV candidate/exam/tenant codes to bounded identifiers; legacy-data CSV mutation fuzzing remains NOT TESTED.

## Dependency scan and changes

`qa/dependency_audit.py` queries OSV using Maven coordinates from the executable JAR plus the resolved runtime dependency list. The initial embedded-metadata-only baseline queried 20 coordinates and found advisory matches in six packages; it omitted libraries without Maven metadata. The final expanded scan queries 56 runtime coordinates and still reports three advisories in two Spring packages. These are retained in `evidence/dependency-osv.json`, not suppressed or renamed PASS.

QA POMs use Spring Boot 3.5.16, PDFBox 3.0.8, Jackson BOM 2.21.9, Tomcat 10.1.63 and Log4j 2.25.6. Available versions were verified against Maven Central metadata. Full Java suites pass after these changes. The final scan has no remaining Jackson, Tomcat, Log4j, Logback or Spring Data matches. A package scanner alone does not establish exploitability or absence of undisclosed vulnerabilities.

Remaining advisory | Package | Documented trigger | Source reachability assessment | Status
--- | --- | --- | --- | ---
[GHSA-549f-4rpc-3rw9](https://github.com/advisories/GHSA-549f-4rpc-3rw9) | spring-web 6.2.19 | EscapedErrors no-argument field-error rendering | No EscapedErrors/getFieldErrors/getFieldError usage found in application sources | BLOCKED package fix; trigger absent in reviewed code
[GHSA-j9f9-w8pj-32f8](https://github.com/advisories/GHSA-j9f9-w8pj-32f8) | spring-webmvc 6.2.19 | Server-Sent Events with view fragments | No SSE emitter/event-stream/view-fragment route implemented | BLOCKED package fix; trigger absent in reviewed code
[GHSA-pc63-qcmh-9cmg](https://github.com/advisories/GHSA-pc63-qcmh-9cmg) | spring-webmvc 6.2.19 | XsltView plus wildcard implicit view resolution | Thymeleaf explicit `app`/`dataset` view names; no XsltView or wildcard implicit-view route | BLOCKED package fix; trigger absent in reviewed code

The public fixed 6.2.x release is not available from Maven Central for these matches; advisories identify enterprise 6.2.20 or the newer 7.x framework line. A major Spring Boot/Jackson migration was not substituted for a tested compatible patch. Institutional acceptance needs an explicit dependency-risk decision, an appropriately supported fixed runtime, or a separately validated major upgrade. Recheck reachability whenever SSE, XSLT or escaped field-error views are added.

## Unverified security work

Exhaustive API-role/disabled-user/session-expiry permutations, multi-instance login/MFA throttling, actual HTTPS/proxy trust, full browser accessibility/security fuzzing, malicious-PDF/ZIP corpus testing, container-image and Flutter-native dependency scanning are NOT TESTED comprehensively. No finding from these unexecuted checks is represented as PASS. Existing synthetic tests are not a substitute for a production security assessment and institutional retention/key-management approval.

## Secret scan evidence

Gitleaks 8.30.1 scanned all 67 source-history commits (about 1.18 MB). One generic-key match was a historical Java test assertion listing `Teacher_Answer_Key.pdf` and `Student_01.pdf`, not a credential. The original redacted finding is retained. `.gitleaks.toml` requires both that exact test path and the synthetic filename pattern; it does not exempt the test file from other credential rules. The triaged full-history scan and working-patch scan pass. CI repeats checksum-verified secret scanning and publishes the unsuppressed dependency advisory report; its reporting job is explicitly not release approval.

Existing hosted public demo: anonymous API denial, HSTS/CSP/frame headers and Secure/HttpOnly/SameSite=Lax session flags observed. Its deployed source is still the original public revision; QA dependency fixes are not live. No environment values or institutional records were read. Full proxy/database/security acceptance remains open.

## Current patched-runtime follow-up

Spring Boot 4.0.10 / Framework 7.0.11 replaces the affected 6.2.19 packages on all three QA branches. Fresh strict CI OSV scans queried 68 runtime coordinates per branch and returned zero matches, with no advisory suppression. See dependency-osv.json, dependency-osv-public.json and dependency-osv-mobile.json under evidence/. Earlier three-match evidence is retained as dependency-osv-boot3.json. Scanner failures remove stale reports and fail the check.

Three initial secret-scanner matches were the SHA-256/SHA-1/MD5 fingerprints of the Android public key in its verification report. The new rule requires the exact report path and one of those three exact public fingerprint values. It does not exempt the file or private key material. Full-history local retest passes; see evidence/followup-gitleaks-triaged.json. CI retests this correction. The Android keystore/password files are ignored and owner/SYSTEM protected.
