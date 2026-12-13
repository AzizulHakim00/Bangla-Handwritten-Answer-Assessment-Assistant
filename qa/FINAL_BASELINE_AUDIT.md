# Release baseline, 13 December 2026

GitHub returned 14 heads and seven open PRs, no closed PRs. The starting checkout was clean. PR 6 has parents 2b882b1, b1875ea and 532362c. PR 7 descends from it. PRs 1, 2, 3 and 5 are ancestors. Base the candidate on PR 7 and keep PR 4 and the live public branch separate. No production migration. The blueprint PDF and separate external compliance audit were unavailable. This review uses the supplied execution request, repository SRS and prior QA evidence.

Fresh Windows baseline before edits — Maven verify 89 discovered, 86 passed, three conditional native/database skips. Evaluator 17 passed, offline reader 11 passed and frontend smoke rendered 12 routes plus empty review. Earlier CI in PR 7 is historical. Counts below compare each head with the starting PR 7 commit.

| Branch | SHA | Unique to branch | Unique to PR 7 | Different paths |
|---|---|---:|---:|---:|
| codex/assessment-r6-verification | b5fac53b730d8a68e91718a24776e59ec1d336ce | 0 | 60 | 234 |
| codex/assessment-r7-verification | 2c4df0afb16b3596cb99f06da46e07e147aea32f | 0 | 55 | 225 |
| deploy/public-assessment-demo | 59a3171de93a373f3637893a224fe94bcb00ab19 | 13 | 38 | 233 |
| feat/check-live-chat | 385a51ed0558af996c56b92b3512aa824455a170 | 0 | 41 | 210 |
| feat/workspace-assistant | 75566796166ed59cee74c619f544a053ed5c2530 | 0 | 42 | 210 |
| feature/local-bangla-ocr | 05d60a465af67eee524f89758a0e1423804f7925 | 0 | 4 | 26 |
| improve/assessment-experience | 9909cd36da823757f3826a9674f7ae04e8e165d7 | 0 | 44 | 214 |
| main | 385a51ed0558af996c56b92b3512aa824455a170 | 0 | 41 | 210 |
| mobile-app | f5cf2b81f5eb3f0537175ca53b9ff7753750f4cd | 0 | 29 | 163 |
| qa/local-ocr-followup-20261212 | 4fe86453246ce7575dcec663b6f0e29b4f8a791e | 0 | 0 | 0 |
| qa/mobile-audit-20261211 | 532362ce8a378d169bb61c905b108d7d202ddaf1 | 0 | 24 | 138 |
| qa/product33-audit-20261211 | 2b882b1f0fed93b909873193bf6ac996057ccb69 | 0 | 30 | 106 |
| qa/public-demo-audit-20261211 | 3d706c75681a94e0eaae91e1b8a47f420132d0e3 | 18 | 38 | 220 |
| ui/spatial-assessment-workspace | b1875ea17c390c466a20cc646522a4d81d75a2e7 | 0 | 38 | 206 |

- PR 7 open 4fe86453246ce7575dcec663b6f0e29b4f8a791e into feature/local-bangla-ocr
- PR 6 open 05d60a465af67eee524f89758a0e1423804f7925 into main
- PR 5 open 532362ce8a378d169bb61c905b108d7d202ddaf1 into mobile-app
- PR 4 open 3d706c75681a94e0eaae91e1b8a47f420132d0e3 into deploy/public-assessment-demo
- PR 3 open 2b882b1f0fed93b909873193bf6ac996057ccb69 into main
- PR 2 open b1875ea17c390c466a20cc646522a4d81d75a2e7 into main
- PR 1 open f5cf2b81f5eb3f0537175ca53b9ff7753750f4cd into main
