# Offline OCR follow-up — 2026-12-12

Reviewed PR #6 at `05d60a465af67eee524f89758a0e1423804f7925`, preserving its integrated mobile client, spatial workspace and opt-in noncommercial Orus engine. The source `main`, public deployment and mobile branches are unchanged. This follow-up is proposed separately against the feature branch.

## Completed locally

- Recreated all 53 held-out inputs from the earlier local benchmark, checked every image hash, and reused its reference labels only for scoring. The padded engine reproduced **1,376 edits / 5,452 characters = 25.2384% CER**, **82.5607% WER**, zero empty outputs and 36 flagged samples, exactly matching PR #6. See [orus-reproduction.json](evidence/orus-reproduction.json). This repeats a public literary-handwriting benchmark; it does not establish exam-marking accuracy or unknown upstream training overlap.
- Fixed explicit crop mode returning no reading for square inputs. It now reads the complete selected crop regardless of aspect ratio. The default padded benchmark behavior is unchanged.
- Reject incomplete recognizer batches instead of silently truncating with `zip`, invalid confidence values, unsupported modes and non-grayscale inputs.
- Reject unknown `ASSESSMENT_LOCAL_OCR` values instead of silently falling back to Tesseract. Unset/blank and explicit `tesseract` retain the default.
- Five Python regression methods pass, covering crop behavior, padding-to-source mapping, incomplete batches and invalid inputs.
- Seven focused Java methods pass with the default engine and again with Orus selected. The HTTP contract tests reject a mismatched worker model and oversized output and preserve the expected engine's draft. Existing malformed-line and key-preservation tests also pass.
- Actual packaged Java worker → private Python subprocess → CPU model requests pass for synthetic Bengali **JPEG and PDF**. Each returns Bengali text, two source-bounded lines and the correct engine identifier. Missing authorization is rejected with 403 and a malformed document with 422. See [orus-worker-local.json](evidence/orus-worker-local.json). No database, student record or final mark was used. The disposable worker was stopped.
- All 17 evaluator tests, six provider-probe tests, JavaScript syntax and frontend route smoke pass. No provider credentials or paid API calls are needed for this follow-up.
- The resolved Python runtime advisory scan reports no known vulnerabilities. See [orus-python-audit.json](evidence/orus-python-audit.json). The added workflow repeats that scan on Linux; Java dependency and history secret scans remain separate required workflows.

## Container acceptance

The prior PR's green browser CI runs default Tesseract, so it does not establish that `Dockerfile.orus` executes successfully. The new **Verify offline Bangla OCR** workflow installs/hash-checks the pinned model, runs Python regression checks and starts the worker through the documented `compose.yaml` + `compose.orus.yaml` combination. It retains the read-only filesystem, private network, dropped capabilities and memory/PID limits. The synthetic JPEG/PDF/authentication probe runs inside that private container using its service DNS name, with the probe/font mounted read-only and results in the existing writable temporary filesystem. No worker port is exposed.

The first container CI attempt built the image successfully but its host-side readiness probe could not reach the internal-only worker. That failed attempt is retained in [run 48986322390](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/actions/runs/48986322390); the probe now runs inside the private network instead of adding external access.

Actual workflow results and the `offline-ocr-worker` artifact are authoritative for container acceptance. Local Docker execution is unavailable on this machine. Existing application/browser/security workflows remain required; the added worker check does not replace them.

## Remaining acceptance work

The model/source license permits noncommercial use only. Obtain the appropriate rights before any commercial use. The measured error rate still requires correction against the original; a confidence score is not proof of correctness. Consented exam samples, independent examiner labels/marks, locked institutional thresholds, review-time evidence, operational acceptance, physical devices and Apple distribution identity remain unavailable. The four unprocessed Groq samples remain a separate incomplete provider study. Nothing is merged or deployed by this follow-up.
