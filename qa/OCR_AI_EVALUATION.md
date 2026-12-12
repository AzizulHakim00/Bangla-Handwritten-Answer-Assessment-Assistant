# OCR and AI evaluation

Latest optional offline engine: [LOCAL_OCR_FOLLOWUP.md](LOCAL_OCR_FOLLOWUP.md) records independent reproduction of PR #6's 53-case Orus benchmark (25.24% CER / 82.56% WER), source geometry/error guards and actual synthetic JPEG/PDF worker execution. The older Tesseract and Groq findings below remain engine-specific historical evidence.

Follow-up: [PRODUCTION_FOLLOWUP.md](PRODUCTION_FOLLOWUP.md) records the newer framework migration, actual handwriting findings, Android signing and upgrade/rollback evidence. The earlier run details below are historical.

Status: synthetic/local engineering checks PASS with the recorded best-model environment; institutional handwriting accuracy BLOCKED.

- Native engine: Tesseract 5.5.0.20241111; Bengali script model from `tesseract-ocr/tessdata_best`; Noto Sans Bengali regular fixture font. Java 21.0.8, Windows x64.
- `OCR_NATIVE_TEST=true` executes both native tests. `maven-jdk21-native-mongo.txt` records 82 passing tests and no skips. Public and mobile backend runs likewise enable native tests.
- The first fast-model/native run produced U+09F0 instead of U+09B0 in the fixture's conjunct. Keep `maven-native-mongo.txt` as FAIL evidence. The exact assertion was unchanged; switching to the best model passed. CI's Linux model/platform is tested separately, not assumed equivalent to Windows.
- The three-page browser fixture validates answer grouping out of question order, page references and preserved human text. Its deterministic PDF text layer does not measure handwriting recognition accuracy.
- GroqClientTest executes deterministic provider fault/fallback tests. AiAssessmentTest exercises evidence-linked advice and unsafe/instruction-like source handling. Suggestions do not independently approve marks.
- Live public Groq: two bounded synthetic application requests PASS through the existing configured hosted demo (ask + 1Ãƒâ€”1 practice). No credential values read. Evidence: hosted-ai.json and hosted-pack-validation.json. Institutional vision/marking, quota behavior and privacy acceptance remain unverified.
- Printed/synthetic Bengali, English terms, malformed documents, uncertainty/manual review and raw/verified separation have automated evidence. A representative matrix of glare, rotation, genuine writers, equations, low resolution, crossed-out content and 100-page OCR is NOT TESTED exhaustively.
- Practice pack schema and PDF logic have mocked Java tests; dedicated browsers load its Teacher page. All 25 question/student combinations now pass deterministic archive/mapping/PDF parsing/rendering tests (PracticePackTest, 28 invocations including invalid-input tests). The 5x5 student PDF was visually inspected. One live 1Ãƒâ€”1 pack generated and all three PDFs rendered; student page visually inspected with valid answer mapping. Generated diversity, full OCR ground-truth round trip and visual inspection of every generated page remain NOT TESTED.

Evaluator repair requires nonempty unique IDs across all splits, one split per writer, strict labels/Booleans and paired finite nonnegative durations. Missing OCR predictions must be retained as empty strings. `python -m unittest discover -s scripts -p 'test_evaluate*.py' -v` passes 14 methods. No consented real-writer dataset, preapproved thresholds, writer-disjoint CER/WER study or reviewer time study was supplied; no handwriting accuracy claim is made.

## Actual handwriting benchmark follow-up

The complete public held-out split of ashrafulsohan/bengali-handwritten-text was executed: 53 samples, 46 writers, verified writer-disjoint splits, pinned revision/model and image hashes. Current local OCR yielded CER 88.19%, WER 133.89% (insertions can exceed 100%), and seven empty predictions. This exposes poor real-handwriting recognition and does not pass an accuracy gate. No passing threshold was invented. Raw licensed research data stays in ignored runtime storage; results and reproducible runner are committed. See PRODUCTION_FOLLOWUP.md and evidence/handwriting-public-benchmark.json. A locally usable vision-provider credential and institutional marking labels/criteria remain unavailable.

Live-provider follow-up: credential and synthetic vision/text contracts pass. On the same 49 processed cases, vision CER is 62.42% versus native 88.21%; three invalid/rejected outputs are included. Four intended cases remain daily-quota blocked/unexecuted. The live production-class text advisory check on manually verified synthetic input passed; the full live vision-to-advisory chain was not run after quota exhaustion. Recognition remains too error-prone for an automatic institutional marking claim. See VISION_PROVIDER_VALIDATION.md.
