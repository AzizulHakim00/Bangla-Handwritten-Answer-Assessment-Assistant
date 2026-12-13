# Final Performance Report

Fresh synthetic loopback run. Ten distinct teacher sessions across school and isolated demo workspaces. Existing restored fixture plus 5,000 audit rows per tenant. Four waves per level alternating workspace and 25-row audit pages. Client wall times include JSON parsing. Nearest-rank milliseconds.

| Concurrent requests | Total | Errors | p50 | p95 | p99 |
|---:|---:|---:|---:|---:|---:|
| 10 | 40 | 0 | 89.3 | 187.1 | 260.6 |
| 25 | 100 | 0 | 143.2 | 270.3 | 275.7 |
| 50 | 200 | 0 | 184.1 | 409.4 | 449.7 |
| 100 | 400 | 0 | 321.8 | 528.7 | 572.4 |

See rc-load.cjs and evidence/rc-load.json. Requests above ten shared sessions. These are short read bursts. Sustained independent 25–100 user sessions, writes, upload/export percentiles, OCR queue saturation, CPU, memory, storage growth and database profiling remain NOT TESTED. No production capacity claim.
