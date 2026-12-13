# Offline Bangla review

For noncommercial research only. Orus weights and source are fetched from [Mahir Hami Abrar's release](https://huggingface.co/mhabrar/Orus-OCR-V0/tree/61c1d7dd5a320a62adfc5d22ac9ee45a351b1f05). Keep its [license](https://huggingface.co/mhabrar/Orus-OCR-V0/blob/61c1d7dd5a320a62adfc5d22ac9ee45a351b1f05/LICENSE) with all copies. The CPU pipeline uses the FP32 recognizer, language model and Indra line detector. It omits the handwriting classifier and picture filter. Drawings, equations, tables and multiple columns need manual inspection.

## Orus v3 word recognition

**Upgrade desktop installations by rerunning `python ocr/setup_model.py` in the OCR environment.** Rebuild Docker workers and finish queued jobs before switching. Setup checks the SHA-256 of [ashrafulsohan's training metadata](https://huggingface.co/datasets/ashrafulsohan/bengali-handwritten-text/tree/f3dc369ea79c80619d6c8e1a8ad1e00160320e72/data/train) and extracts 2,384 normalized words for offline use under [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/). No student pages are sent. Model and data remain limited to noncommercial use.

The reader groups nearby line fragments and retries disputed lines at two wider scales. It aligns spaces and votes among observed whole words. Training vocabulary increases the weight of readings supported by multiple views. The word vote preserves the anchor for numbers and four common negations. Earlier recognition can still misread them. A draft can combine words from different readings. Verify each draft against the image and check names, numbers and negation manually.

Settings were selected on 49 validation samples (10.53% character error, 34.22% word error). The same 53 public test images from 46 writers were evaluated repeatedly. V2 had 734 character edits and 39.62% word error. V3 had 636 edits over 5,452 reference characters (11.67%) and 35.21% word error. All returned text and 50 had a review flag. Local time excluding model load increased from 11.06 to 15.97 seconds. The intermediate word vote without vocabulary measured 12.09% character and 37.09% word error. No validation or test labels were supplied to recognition. Upstream training overlap remains unknown. This benchmark does not establish exam accuracy.

After setup use `python ocr/benchmark.py data/test balanced word_vote` to compare. See `qa/evidence/orus-vote-validation.json` and `qa/evidence/orus-vote-test.json`. The following sections document earlier versions.

## Balanced Orus v2

The desktop reader and opt-in Orus worker now group nearby fragments of a single handwritten line, use a smaller detector input for landscape crops, and compare five vertical margins. They select an observed reading by agreement and confidence, then remove spaces before common punctuation. A line without majority agreement gets a review score capped at 79%. Treat the displayed score as a review aid, not a calibrated probability. Check the original for omissions, especially on tables and multi-column pages. The default application engine remains Tesseract.

Settings were selected on 49 validation images (12.70% character error, 40.46% word error). On the same 53 hash-checked public test images from 46 writers, character errors fell from 1,376 to 734 out of 5,452 reference characters (25.24% to 13.46%). Word error fell from 82.56% to 39.62%. All samples returned text and 49 had at least one review flag. Runtime rose from 4.8 to 11.06 seconds on this machine, excluding model loading. This is a repeated public benchmark, with unknown upstream training overlap. Real exam accuracy and marking quality remain unverified.

Reproduce with `python ocr/benchmark.py data/test balanced` after setup. The previous `padded` mode remains available for comparison. See `qa/evidence/orus-balanced-validation.json` and `qa/evidence/orus-balanced-test.json`. Finish queued jobs before switching versions. The new engine identifier keeps earlier drafts distinguishable.

## Windows desktop

With Python 3.13 x64 including Tk, from the project root run

```powershell
python -m venv .venv
.venv\Scripts\python -m pip install -r ocr/requirements.txt
.venv\Scripts\python ocr/setup_model.py
.venv\Scripts\python ocr/desktop.py
```

Initial setup downloads dependencies and checks the model hashes. After setup, reading and editing work offline. Open an image or PDF. Select any detected line to see where it came from. Amber flags mark estimates below 80%, a review aid that can miss mistakes. Read the original including skipped lines. Edit the draft, visit every page and save UTF-8 text. Corrections stay in memory until export. The desktop app never submits marks or synchronizes with the server.

## Spring Boot and Docker

Use the normal local .env setup. From the root run

```powershell
docker compose -f compose.yaml -f compose.orus.yaml up -d --build
```

This opt-in configuration runs on x86-64, disables hosted AI and uses a private CPU worker. Open http://localhost:8085/login and sign in as the assigned marker. Use Run Region OCR or Auto OCR & Assess. In the draft or extracted pages select a line to highlight the source. Copy the draft, correct it and save your verified transcription. Always verify before marking. Region boxes map to the original crop after reversing rotation and padding. Review any incomplete reads manually.

Finish pending jobs before switching engines. Run `docker compose -f compose.yaml up -d --build` to revert to Tesseract. No silent switch occurs during a job. Signatures on old approvals retain their original provenance.

An unset/blank `ASSESSMENT_LOCAL_OCR` or explicit `tesseract` selects the default; `orus` selects this optional engine. Other values are rejected to avoid silent engine changes. Run `python -m unittest discover -s ocr -p 'test_*.py' -v` after model setup for crop, source-bound and incomplete-output regression checks. GitHub's **Verify offline Bangla OCR** workflow additionally executes the actual read-only worker through this Compose overlay with synthetic Bengali JPEG/PDF requests. Its artifact records protocol checks, not handwriting or marking acceptance.

## Earlier padded model benchmark

The [noncommercial dataset](https://huggingface.co/datasets/ashrafulsohan/bengali-handwritten-text/tree/f3dc369ea79c80619d6c8e1a8ad1e00160320e72) contains cropped literary handwriting. Validation on 49 samples gave 29.10% character error for standard detection, 35.18% with CLAHE and 24.46% with replicated borders. Padding applies to wide inputs with width at least 1.4 times height. All 53 test image hashes were checked against the earlier baseline. Reference labels are used only for scoring. Training overlap with upstream models is unknown.

| Held-out test, 46 writers | Character error | Word error | Empty |
| --- | ---: | ---: | ---: |
| Existing Tesseract report | 88.19% | 133.89% | 7 |
| Padded Orus | 25.24% | 82.56% | 0 |

36 of 53 samples had at least one line flagged. This test does not measure exam accuracy or grading quality. The 49-case Groq study is a separate partial run. CER uses NFC-normalized code points, WER uses whitespace tokens. Insertions can raise either above 100%.

To reproduce, download the pinned dataset's data/validation and data/test folders with metadata.jsonl and the original JPGs. Run `python ocr/benchmark.py data/validation auto contrast padded` then `python ocr/benchmark.py data/test padded` in the prepared environment. See qa/evidence/orus-*.json. The timer excludes model loading. Each Java worker request starts its own bounded subprocess.

## Before grading real exams

Use consented anonymized samples, separate writers across splits, and lock the test set. Get independent verbatim labels and criterion marks from two examiners. Measure number and negation errors, evidence precision and recall, marking disagreement, and paired review times. Define acceptance thresholds before scoring. Do not automatically repair students’ factual errors. Keep human review and moderation mandatory.

## Experimental desktop comparison

Select extra views before opening a document. The mode stays fixed across its pages. Select a line and choose Compare original reading to inspect the unnormalized first view alongside the combined draft. Edits stay separate. Neither is guaranteed correct. Reproduce using python ocr/benchmark.py data/validation extended.

The experimental extended mode ran on the same 53 public images after validation selection. CER 11.21%, WER 34.77%, 49 flagged and 75.87 seconds. This is a repeated comparison with no independent holdout. No change to default worker behavior.
