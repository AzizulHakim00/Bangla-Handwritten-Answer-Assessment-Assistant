# Live vision-provider validation — 2026-12-12

The owner supplied an approved Groq credential. It was entered through a hidden prompt, kept in process memory and used only with the provider's HTTPS authorization header. It was not saved in source, environment files, command-line arguments, reports or Git. Since it was shared in chat, rotate it after these tests; no key is reproduced here.

## Completed synthetic checks

Two generation requests completed successfully:

- `qwen/qwen3.8-27b`: processed a synthetic Bengali student-page image, returned HTTP 200 and valid nonempty transcription blocks with text, normalized source rectangles and Boolean uncertainty flags. This matches the existing AiAssessment block contract.
- `openai/gpt-oss-20b`: returned HTTP 200 and the requested JSON text-response structure.

Evidence: `evidence/live-provider-smoke.json`. These checks prove credential/model/structured-output connectivity; they do not certify handwriting or marking accuracy. The provider currently lists Qwen as a preview model, so this is evaluation evidence.

## Handwriting comparison

The same pinned 53-case public held-out split is being compared with the existing app prompt and its 1600-pixel bicubic/JPEG preparation policy. Ground-truth text is never sent to the provider. The completion cap is 1,500 tokens per case; rejected quota requests receive only a bounded retry. Provider token-reset headers are respected, and generation/request/time/cost bounds stop the run rather than omitting cases. Missing or invalid outputs remain in the metrics.

The current local baseline is CER 88.19% / WER 133.89%. Final vision metrics must come from a completed comparison, not the synthetic smoke test. Raw licensed research images, references and model transcriptions remain in ignored runtime storage. Only aggregate metrics, case IDs, hashes and non-secret operational evidence are published.

## Reproduction and local use

Run `java qa/PrepareVisionInputs.java`, then `python qa/live_provider_smoke.py` and `python qa/live_handwriting_benchmark.py` from the audit checkout. The commands prompt privately when GROQ_API_KEY is not already configured. `--resume` continues only unexecuted cases from a saved bounded run, preserving completed predictions and usage; it does not rerun cases based on their accuracy.

The existing application selects the provider path when its private runtime configuration supplies `ASSESSMENT_AI_ENABLED=true` and `GROQ_API_KEY`. Do not commit the credential or use the app-login password field for it. These audit probes do not alter the hosted service or release default configuration. Preserve original scans, human transcription verification and independent moderation.
