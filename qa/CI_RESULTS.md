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
Mobile same revision | iOS hardware/simulator | Initial runner assignment cancelled; retry executing | [run 48810807999](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48810807999)

Local final security-patched suites pass 82/113/79 Java invocations, 14 Python tests and 12 Flutter tests, with no skips. `evidence/maven-security-final.txt`, `public-maven-pack-final.txt`, `mobile-maven-final.txt` and the other execution logs record versions and counts. Later GitHub results must be evaluated on their actual code revision; an initial green run is not silently relabeled as final-code CI.

CI now retains Java reports and institutional browser screenshots/traces. Dedicated public CI additionally retains server logs, public traces, signed synthetic ZIPs and a rendered 5x5 practice PDF. Security CI performs pinned/checksummed Gitleaks scanning and publishes an advisory report for resolved runtime dependencies. An advisory-report job is not institutional risk acceptance or a clean vulnerability gate.
