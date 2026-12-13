# Offline OCR follow-up — 2026-12-12

Reviewed PR #6 at `05d60a465af67eee524f89758a0e1423804f7925`, preserving its integrated mobile client, spatial workspace and opt-in noncommercial Orus engine. The source `main`, public deployment and mobile branches are unchanged. This follow-up is proposed separately against the feature branch.

## Orus v3 word recognition

**Upgrade desktop installations by rerunning `python ocr/setup_model.py` in the OCR environment.** Rebuild Docker workers and finish queued jobs before switching. Setup checks the SHA-256 of [ashrafulsohan's training metadata](https://huggingface.co/datasets/ashrafulsohan/bengali-handwritten-text/tree/f3dc369ea79c80619d6c8e1a8ad1e00160320e72/data/train) and extracts 2,384 normalized words for offline use under [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/). No student pages are sent. Model and data remain limited to noncommercial use.

The reader groups nearby line fragments and retries disputed lines at two wider scales. It aligns spaces and votes among observed whole words. Training vocabulary increases the weight of readings supported by multiple views. The word vote preserves the anchor for numbers and four common negations. Earlier recognition can still misread them. A draft can combine words from different readings. Verify each draft against the image and check names, numbers and negation manually.

Settings were selected on 49 validation samples (10.53% character error, 34.22% word error). The same 53 public test images from 46 writers were evaluated repeatedly. V2 had 734 character edits and 39.62% word error. V3 had 636 edits over 5,452 reference characters (11.67%) and 35.21% word error. All returned text and 50 had a review flag. Local time excluding model load increased from 11.06 to 15.97 seconds. The intermediate word vote without vocabulary measured 12.09% character and 37.09% word error. No validation or test labels were supplied to recognition. Upstream training overlap remains unknown. This benchmark does not establish exam accuracy.

After setup use `python ocr/benchmark.py data/test balanced word_vote` to compare. See `qa/evidence/orus-vote-validation.json` and `qa/evidence/orus-vote-test.json`. The following sections document earlier versions.

## Balanced Orus v2

The desktop reader and opt-in Orus worker now group nearby fragments of a single handwritten line, use a smaller detector input for landscape crops, and compare five vertical margins. They select an observed reading by agreement and confidence, then remove spaces before common punctuation. A line without majority agreement gets a review score capped at 79%. Treat the displayed score as a review aid, not a calibrated probability. Check the original for omissions, especially on tables and multi-column pages. The default application engine remains Tesseract.

Settings were selected on 49 validation images (12.70% character error, 40.46% word error). On the same 53 hash-checked public test images from 46 writers, character errors fell from 1,376 to 734 out of 5,452 reference characters (25.24% to 13.46%). Word error fell from 82.56% to 39.62%. All samples returned text and 49 had at least one review flag. Runtime rose from 4.8 to 11.06 seconds on this machine, excluding model loading. This is a repeated public benchmark, with unknown upstream training overlap. Real exam accuracy and marking quality remain unverified.

Reproduce with `python ocr/benchmark.py data/test balanced` after setup. The previous `padded` mode remains available for comparison. See `qa/evidence/orus-balanced-validation.json` and `qa/evidence/orus-balanced-test.json`. Finish queued jobs before switching versions. The new engine identifier keeps earlier drafts distinguishable.

## Earlier padded model checks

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
