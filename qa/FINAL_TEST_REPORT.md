# Final Test Report

## Scope

Implementation commit 9c62d538362d812612fa121865d8fb72ad079820. [Draft PR 8 and current checks](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/pull/8/checks). Historical claims in earlier QA reports apply to their own commits. No real records or production changes.

| Check | Result and limits |
|---|---|
| Pre-edit Windows | Maven 86 passed and three conditional skips. Evaluator 17, reader 11, frontend smoke passed |
| Candidate Windows | Maven verify 90 passed, three conditional skips. Flutter 12 passed. JavaScript syntax and twelve routes plus empty review passed. Three additional evaluation arithmetic tests passed |
| [Application CI](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/49109369523) | 93 Java, zero skipped, 17 evaluation and 6 provider tests. Chromium and WebKit passed |
| [Worker CI](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/49109369543) | Offline worker passed |
| [Security CI](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/49109369562) | Passed configured checks |
| [Android CI](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/49109369498) | Build and live client scenario passed. Distribution signature unverified for this revision |
| [Apple CI](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/49109369512) | Unsigned hardware build passed, simulator pending at report time. No physical phone or Apple distribution signature |
| [Recovery](evidence/rc-restore.json) | AES-GCM fixture, 43 documents, 6 secondary indexes and 5 storage files compared with prior restored copy in 1.164 s. This excludes server startup, key retrieval and operational cutover |
| [Rollback](evidence/rc-rollback.json) | Boot 3 to 4 to 3 passed. Prior mobile verification client completed three roles, rubric update, three-page OCR, 13.75/20, return, approval, signed reports, appeal and audit against candidate. Three original digests, scores and report trust verified after rollback |
| [Load](FINAL_PERFORMANCE_REPORT.md) | 740 reads, zero errors. Ten sessions |
| [OCR](FINAL_AI_EVALUATION.md) | Repeated public samples only |

Run mvn verify, node scripts/frontend-smoke.cjs, python -m unittest evaluation.test_score and flutter test from mobile for the latter. See .github/workflows for native fixtures, replica set and browser dependencies. Interrupted recovery, full provider and quota matrix, physical devices, privileged administration, comprehensive accessibility and approved institutional acceptance remain open.

Follow-up research changes — 12 local reader tests passed including extended mode. Desktop syntax checked. Graphical interaction on Windows remains unverified. See the PR checks for the final revision.
