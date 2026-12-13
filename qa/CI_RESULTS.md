# Continuous integration evidence

Latest live checks: [main QA PR #3](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/pull/3/checks), [public QA PR #4](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/pull/4/checks), [mobile QA PR #5](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/pull/5/checks). Final dependency/test/artifact improvements are published as a subsequent QA revision; use each linked check's head SHA to distinguish revisions.

Initial QA code revision | Workflow | Result | Evidence
--- | --- | --- | ---
Main `be73860bf3cd4f3bd4d67641512bb41f62620247` | Java/native OCR/MongoDB and institutional Chromium/WebKit Compose | PASS | [run 48808563685](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48808563685)
Public `41f75933f1b370ed6e9ff18b3395b65b3d551202` | Dedicated MongoDB-free public Chromium/WebKit | PASS | [run 48808698624](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48808698624)
Public same revision | Java and institutional Compose/browser suite | PASS | [run 48808698824](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48808698824)
Mobile `5c48ce2c8a9eecc5b784d3841a0b56cc038ca203` | Java and institutional Compose/browser suite | PASS | [run 48810808124](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48810808124)
Mobile same revision | Android analysis/test/APK | PASS for Android job | [run 48810808081](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48810808081)
Mobile same revision | Live API backend verification | FAIL, repaired in subsequent revision | Same run; password-only LoginTest inherited demo=true from job environment
Mobile same revision | iOS hardware/simulator | PASS after retry; unsigned hardware build and simulator launch/screenshot | [run 48810807999](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48810807999)

Local final security-patched suites pass 82/113/79 Java invocations, 14 Python tests and 12 Flutter tests, with no skips. `evidence/maven-security-final.txt`, `public-maven-pack-final.txt`, `mobile-maven-final.txt` and the other execution logs record versions and counts. Later GitHub results must be evaluated on their actual code revision; an initial green run is not silently relabeled as final-code CI.

CI now retains Java reports and institutional browser screenshots/traces. Dedicated public CI additionally retains server logs, public traces, signed synthetic ZIPs and a rendered 5x5 practice PDF. Security CI performs pinned/checksummed Gitleaks scanning and publishes an advisory report for resolved runtime dependencies. An advisory-report job is not institutional risk acceptance or a clean vulnerability gate.

## Final executable-code revisions

Branch | Code SHA | Application/role/browser verification | Additional checks
--- | --- | --- | ---
Main | `5805340064587d4fc7d7fe40a379e2aa47e2865d` | [PASS: Java, native OCR, MongoDB, Chromium, WebKit](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48898130125) | [PASS: secret scan and advisory report](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48898130202)
Public demo | `49bc69534cd0554d3170f909a1d356972b0cf4b4` | [PASS: full Java + institutional browsers](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48898257488) | [PASS: dedicated public Chromium/WebKit, after Maven 429 retry](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48898257438); [PASS: security reports](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48898257479)
Mobile | `97abaa1aebe156c3ea61daf7c2fa855ebe15a633` | [PASS: full Java + institutional browsers](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48898382678) | [PASS: Android and live mobile API](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48898382683); [PASS: security reports](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48898382687); [PASS: final-code iOS hardware/simulator](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48898382737)

The public Chromium backend step initially failed before tests because Maven Central returned HTTP 429 for the parent POM; the missing-artifact upload was a consequence. Only the affected job was retried, and both public engines then passed on the same code. This transient dependency-service failure is retained as `evidence/ci-public-transient-failure.json`.

The iOS retry on the preceding mobile revision passed hardware build, simulator build/install/launch and screenshot capture. Flutter application sources are unchanged by the final backend/security revision; the current iOS run separately verifies the final commit. A later evidence-only documentation commit does not change the executable code identified above; live PR checks still identify its exact head SHA.

## Spring Boot 4 follow-up

Main `f44136d`, public `69e2114`, mobile `4a36e85`: Java/native/MongoDB verification passed; public dedicated Chromium/WebKit, mobile Android/live API and iOS build/startup passed. Strict dependency jobs on all three queried 68 coordinates with zero matches. Initial institutional browser jobs failed the positive-mark validation-message assertion because Boot 4 moved error properties; all branches now use spring.web.error.* and retain the assertion. Main secret CI initially matched three public-key fingerprints; an exact-file/exact-values rule passed local full-history retest. Latest corrected heads and checks are visible on PRs #3–#5; earlier failures remain in Actions history.

## Corrected follow-up code and exact CI links

These runs identify the migrated executable code; consult their conclusions directly. A later report-only commit does not change these runtime sources, and its own normal CI remains visible on PR #3.

Branch / revision | Application and institutional browser check | Additional checks
--- | --- | ---
Main `eae19b14a695e338a8fc59df75bb1740a5cccd31` | [Java + Chromium/WebKit](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48940143782) | [Strict dependencies and full-history secret scan](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48940143835)
Public `3d706c75681a94e0eaae91e1b8a47f420132d0e3` | [Java + institutional browsers](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48940280190) | [Dedicated public browsers](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48940280218), [strict security checks](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48940280183)
Mobile `532362ce8a378d169bb61c905b108d7d202ddaf1` | [Java + institutional browsers](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48940289533) | [Android/live API](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48940289259), [iOS build/simulator](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48940289309), [strict security checks](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48940289335)

The exact public-fingerprint rule is on all three branches because full-history scans include other branch histories. It accepts only the three already-public digest values in the exact Android verification report; it does not skip that file or private-key rules.
