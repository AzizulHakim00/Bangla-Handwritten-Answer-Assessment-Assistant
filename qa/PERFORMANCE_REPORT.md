# Performance and recovery report

Read-only localhost synthetic smoke load, 2026-12-11. Windows workstation, a single teacher session, small disposable partitioned MongoDB workspace, AI disabled. These are request concurrency levels, not 50 independent institutions or realistic reviewer/OCR load. Different branches, model data and later dependency patches require separate capacity qualification.

Concurrency | Requests | Median ms | p95 ms | p99 ms
---: | ---: | ---: | ---: | ---:
1 | 10 | 47.74 | 106.63 | 106.63
5 | 50 | 67.88 | 138.86 | 140.98
10 | 100 | 70.34 | 141.77 | 184.59
25 | 250 | 85.66 | 655.76 | 664.74
50 | 500 | 127.03 | 237.90 | 247.00

All 910 GET `/api/workspace` requests returned 200. Small sample size and concurrent workstation activity explain nonmonotonic tail values; do not fit a production capacity curve to this run. Reproduce with `P33_PERF_ISOLATED=1`, localhost `P33_BROWSER_URL`, `PLAYWRIGHT_MODULE`, then `node qa/performance.cjs`. The script refuses nonlocal targets and issues no grading mutations. Raw data: `evidence/performance.json`.

Recorded application startup: public demo 3.562 seconds, institutional 3.341 seconds on the earlier baseline; a later Java-21 WebKit server took 6.623 seconds. This is process startup logging, not host/container cold provisioning. OCR-per-page percentiles, database query percentiles, memory/CPU profiles, mixed upload/download throughput, AI throughput and 50 independent session load remain NOT TESTED comprehensively. No performance acceptance target was supplied.

Encrypted recovery rehearsal: paused the known synthetic app before copying database/private storage. `qa/recovery_rehearsal.py` serialized BSON records and indexes plus five private files, encrypted the archive with AES-256-GCM, restored into new empty `p33_restore_20261211` storage/database, compared restored hashes/counts and started the restored application. Data import/file restoration took **0.826 seconds**; restored application startup logged **4.454 seconds**. Node verification then checked decrypted original hashes, saved scores/states/revisions and a previously generated signed report against restored trusted server keys (`VALID`). These separate measurements are not an end-to-end institutional RTO.

The snapshot contained 43 records: 2 workspaces, 4 exams, 6 rubric versions, 2 scripts, 2 jobs and 27 audit events. No writes occurred after the synthetic app was paused; measured sample loss was zero. Keys, ciphertext and restore files remain in ignored `qa/runtime`, not the repository. This custom functional rehearsal is not a MongoDB production backup tool, point-in-time recovery solution, disaster-scale benchmark or completed operator rollback exercise. Institutional RTO/RPO and retention approvals remain BLOCKED.
