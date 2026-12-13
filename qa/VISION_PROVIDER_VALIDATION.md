# Live vision-provider validation â€” 2026-12-12

The owner supplied an approved Groq credential. It was entered through a hidden prompt, kept in process memory and used only with the provider's HTTPS authorization header. It was not saved in source, environment files, command-line arguments, reports or Git. Since it was shared in chat, rotate it after these tests; no key is reproduced here.

## Completed synthetic checks

Two generation requests completed successfully:

- `qwen/qwen3.8-27b`: processed a synthetic Bengali student-page image, returned HTTP 200 and valid nonempty transcription blocks with text, normalized source rectangles and Boolean uncertainty flags. This matches the existing AiAssessment block contract.
- `openai/gpt-oss-20b`: returned HTTP 200 and the requested JSON text-response structure.

Evidence: `evidence/live-provider-smoke.json`. These checks prove credential/model/structured-output connectivity; they do not certify handwriting or marking accuracy. The provider currently lists Qwen as a preview model, so this is evaluation evidence.

## Handwriting comparison

The same pinned 53-case public held-out split was selected for comparison with the existing app prompt and its 1600-pixel bicubic/JPEG preparation policy. Ground-truth text is never sent to the provider. The completion cap is 1,500 tokens per case; rejected quota requests receive only a bounded retry. Provider token-reset headers are respected, and generation/request/time/cost bounds stop the run rather than omitting cases. Missing or invalid outputs remain in the metrics.

The current local baseline is CER 88.19% / WER 133.89%. The partial measured comparison and four quota-blocked cases are recorded below; the synthetic smoke test is not accuracy evidence. Raw licensed research images, references and model transcriptions remain in ignored runtime storage. Only aggregate metrics, case IDs, hashes and non-secret operational evidence are published.

## Reproduction and local use

Run `java qa/PrepareVisionInputs.java`, then `python qa/live_provider_smoke.py` and `python qa/live_handwriting_benchmark.py` from the audit checkout. The commands prompt privately when GROQ_API_KEY is not already configured. `--resume` continues only unexecuted cases from a saved bounded run, preserving completed predictions and usage; it does not rerun cases based on their accuracy.

The existing application selects the provider path when its private runtime configuration supplies `ASSESSMENT_AI_ENABLED=true` and `GROQ_API_KEY`. Do not commit the credential or use the app-login password field for it. These audit probes do not alter the hosted service or release default configuration. Preserve original scans, human transcription verification and independent moderation.

## Measured results

The daily vision quota stopped the intended 53-case study. There are **49 completed provider cases** (46 schema-valid readings plus three invalid/rejected outputs counted as empty) and **four quota-blocked/unexecuted cases**. The partial comparison uses the same 49 cases for both pipelines; it does not silently remove the three bad outputs.

Pipeline | Cases / writers | Character error rate | Word error rate
--- | --- | --- | ---
Tesseract baseline | 49 / 42 | 88.21% | 134.65%
Groq vision, bounded one pass | 49 / 42 | 62.42% | 93.37%

Character error decreased by **25.79 percentage points** on these cases, but remains high. No automatic-marking or institutional-readiness claim follows from this improvement. The provider reports a 200,000-token daily vision allowance; further vision requests stopped at that limit. Quota retries reused completed outputs and did not select retries by their accuracy. Resume only the four quota-blocked/unexecuted cases after the allowance resets or is legitimately increased; a different API key in the same project does not establish additional quota.

The benchmark's reported token-equivalent cost estimate is **$0.1156**, not a billing statement. Reference transcriptions were never sent to the model. The missing-case-inclusive 53-row diagnostics remain in `live-handwriting-benchmark.json` for failure accounting; they are not a completed 53-case recognition result. The paired comparison and its limitations are in `live-vision-comparison.json`.

## Production-class advisory check

Because vision quota was exhausted, the production-class probe explicitly used **manually verified synthetic text** and one live `openai/gpt-oss-20b` request. Real GroqClient.text and AiAssessment.suggest returned ADVISORY with one supported criterion; exact quote/source and mark bounds passed, and the final human mark was unchanged. No new vision call, full live OCR-to-grading chain or marking-accuracy certification is claimed for this check. See `evidence/live-ai-pipeline.json`.

Six offline regression checks pass for credential/account-message redaction and malformed block/coordinate rejection. The source and reports contain no supplied API key. Since the key was posted in chat, rotate it after testing and configure any replacement privately. No hosted settings or source branches were changed, merged or deployed.
