# Bug register

ID | Severity | Reproduction / actual baseline | Expected | Root cause / repair | Regression / retest
--- | --- | --- | --- | --- | ---
BUG-001 | P1 evaluation integrity | `evaluate([case, case])` counts duplicate IDs twice | Reject duplicates before aggregation | IDs were checked only in paired comparison; validate all rows/splits | `test_bug_001_duplicate_case_ids`; PASS
BUG-002 | P1 evaluation integrity | `abstained=3` produces rate 3.0 (300%) | Strict JSON Boolean | Python counters accepted arbitrary numerics; require exact bool type | `test_bug_002_strict_boolean_abstention`; PASS
BUG-003 | P1 evaluation integrity | Negative review time lowers mean and can pass gate | Finite nonnegative paired durations | No duration schema validation; reject negative, Boolean, infinite and missing pair values | `test_bug_003_negative_review_duration`; PASS
BUG-004 | P1 evaluation integrity | Standalone rows without `case_id` are accepted | Unique nonempty ID in every evaluation | Standalone path omitted paired-only validation | `test_bug_004_missing_case_id`; PASS
BUG-005 | P2 verification compatibility | Mobile `verify_backend.dart` logs into demo.local then assigns school.local reviewers; upload fails | Use authenticated tenant reviewer identities | Hardcoded email constants; derive marker/moderator from sign-in response | `mobile-main-compatibility-retest.txt`, `mobile-own-compatibility.txt`; PASS
ENV-OCR-01 | P2 deployment/evaluation constraint | tessdata_fast Bengali emits Assamese U+09F0 in an exact Bengali fixture despite blacklist | Preserve correct Bengali letter | Model/platform behavior; no raw-output rewriting or assertion relaxation | tessdata_best on Java 21 passes; fast-model run remains FAIL evidence
BUG-006 | P2 test reliability | CI live-API job inherits `ASSESSMENT_LOCAL_DEMO=true`, causing the password-only login test to fail | Explicitly isolate the tested login mode | Add explicit false demo properties to the normal LoginTest; retain demo-test overrides and security assertions | All branch final suites PASS with inherited demo environment reproduced
DEP-001 | P1 dependency hardening | Baseline OSV matches in transitive dependencies | Supported patched dependencies and resolved actionable advisories | Test Spring Boot 3.5.16 / PDFBox 3.0.8 on separate QA branches | Compatible patches pass all branch suites; remaining three conditional Spring matches disclosed in SECURITY_AUDIT.md

Additional evaluator hardening: reject malformed row objects, writer/split identifiers, text labels, evidence IDs, non-Boolean correction flags, missing predictions, duplicate JSON properties, nonstandard nonfinite JSON constants, numeric overflow and invalid target domains. Empty OCR strings remain valid missing predictions and contribute errors. CER can exceed one because of insertions; true probability rates cannot have thresholds outside [0,1]. Fourteen evaluator test methods pass; subcases are not inflated into a test-method count.

Baseline regression run: 10 new test methods, 28 failing subcases and 8 errors (`baseline-regressions.txt`). This is not 36 distinct product defects. There were four preconfirmed evaluator root causes plus related missing schema checks. No P0 application defect was demonstrated. Release approval remains withheld for unexecuted gates and unresolved advisory assessment.

## Production follow-up findings

ID | Severity | Actual behavior | Repair / evidence | Current result
--- | --- | --- | --- | ---
MIG-001 | P2 migration regression | Boot 4 ignored old server.error properties, hiding positive-mark validation feedback in the browser | Migrate to spring.web.error.*, preserve the exact browser assertion; corrected main Chromium/WebKit CI passed | FIXED
OCR-REAL-001 | P1 for institutional handwriting automation | 53 held-out public handwriting cases / 46 writers: CER 88.19%, WER 133.89%, seven empty predictions | Actual licensed noncommercial benchmark, pinned data/model/image hashes; no threshold tuning or unvalidated model substitution | FAIL accuracy limitation remains; human verification required

The three earlier Spring package matches are removed in the migrated runtime; fresh strict CI reports zero matches across 68 coordinates per branch. This does not resolve the independent handwriting accuracy finding or certify physical-device/Apple/institutional acceptance.

Live vision comparison narrows OCR-REAL-001: 49 paired processed cases yielded native CER 88.21% and vision CER 62.42%, including three invalid/rejected model outputs. Four cases remain blocked by daily quota. This is measured improvement, with a remaining accuracy limitation; no automatic release acceptance.
