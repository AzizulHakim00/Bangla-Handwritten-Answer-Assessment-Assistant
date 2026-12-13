# PR 8 engineering review

Baseline 219fe89416da55760fd36be0903df9a6f4c64c1d. This follow-up stays on release/product33-final-candidate.

| Finding | Change | Regression evidence |
|---|---|---|
| Client parity | Flutter and web send confirmation, header and per-page rectangles. Masked reviewer downloads hidden. | mobile/test/identity_test.dart and scripts/browser-acceptance.cjs |
| Privacy | Required for configured institutional membership, pilot, commercial, institutional profiles and explicit opt-in. Restrict originals and use protected renders in local and worker OCR. | InstitutionPrivacyTest, ReleaseBoundaryTest, ProductAcceptanceTest |
| Evaluation integrity | Exact projection, consent registry, typed bounds, image and writer consistency | evaluation/test_score.py |
| Required CI | Pinned RapidFuzz and explicit evaluation suite in verify | .github/workflows/verify.yml |
| Acceptance | Approved target reference, mandatory test metrics and nonzero failure status | evaluation/test_score.py and PROPOSED_ACCEPTANCE_TARGETS.json |
| Commercial restrictions | Effective settings, credential rejection, release marker and worker profile check before document transfer | ReleaseBoundaryTest and compose.commercial.yaml |
| Clean recovery | Encrypted fixture generated from the signed assessment workflow, fresh database and storage, independent signature verification | RecoveryDrill.java and qa/rc_drill.py |

Local evidence included Java 97/97 on a disposable replica set with native OCR, 13 Flutter tests, Dart analysis, 6 scoring tests, 17 prior evaluator tests, 6 provider tests, 12 OCR tests and frontend smoke. The Windows Docker daemon was unavailable. The independent Docker launcher and browser checks run on GitHub. The PR body links the exact runs. Earlier rehearsal results remain historical.

## Decision

Development merge is eligible for independent review after the final required checks succeed. No authorization to merge or deploy is implied. Institution and commercial release remain blocked by external approvals, independent data, retention and key custody, physical devices, distribution signing and model rights. Human confirmation is necessary to locate identifying content. No institutional acceptance or improved OCR accuracy is claimed. The worker profile check does not replace image provenance or network isolation.
