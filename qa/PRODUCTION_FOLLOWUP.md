# Production readiness follow-up â€” 2026-12-12

This follow-up supersedes the earlier dependency, handwriting, signing and upgrade/rollback limitations where new evidence is listed. It does not grant institutional acceptance or represent a deployment.

For the subsequent integrated mobile/spatial/Orus feature branch and its independently reproduced handwriting result, see [LOCAL_OCR_FOLLOWUP.md](LOCAL_OCR_FOLLOWUP.md). Earlier Tesseract and Groq figures remain specific to those engines.

Gate | New work and evidence | Current conclusion
--- | --- | ---
Three conditional Spring advisories | Migrated all three QA branches to Spring Boot 4.0.10 / Framework 7.0.11, Jackson 3.1.8 and Tomcat 11.0.27; adapted request defaults, security-factor assertions, JSON APIs and Mongo configuration | PASS: fresh strict CI scans on all three branches queried 68 runtime coordinates each with zero advisory matches; snapshots are retained
Regression compatibility | Main 82, public 113, mobile 79 Java invocations PASS, native OCR and replica-set tests enabled, zero skips | PASS locally and in CI for Java. Browser CI exposed renamed error-message properties; corrected on all branches and retests tracked on the PRs
Real public handwriting | Entire 53-case held-out split, 46 writers, publisher's writer-disjoint splits verified; pinned dataset/model and per-image hashes in `evidence/handwriting-public-benchmark.json` | Local OCR accuracy is poor: CER 88.19%, WER 133.89%, 7/53 empty predictions. This is a failed accuracy finding, not a passed institutional gate
Android signing | Dedicated RSA-4096 upload identity generated locally with owner/SYSTEM-only access; direct Flutter release build and certificate verified; missing-key release fails and explicit disposable-QA mode succeeds | Build/signing guard PASS; key-custody/distribution acceptance remains an owner responsibility
Upgrade and rollback | Fresh synthetic snapshot copy: Boot 3 baseline â†’ Boot 4 â†’ new mobile review/approval/appeal/export writes â†’ Boot 3 rollback | PASS: original hashes, saved marks and old/new trusted signatures verified; startup observations 8.108 / 7.488 / 12.755 seconds, not contractual RTO/RPO
Physical devices / Apple signing | User reports none available; ADB shows no connected device | Cannot claim physical-device acceptance or Apple distribution signing
Institutional policy and live vision | Live vision/text credential and JSON-contract checks now pass on synthetic input; named institutional labels, thresholds and operational/privacy agreements remain unavailable | Provider connectivity PASS; the intended handwriting comparison stopped at daily quota; 49 paired cases are measured. Institutional marking/privacy acceptance remains unverified

The public benchmark is [ashrafulsohan/bengali-handwritten-text](https://huggingface.co/datasets/ashrafulsohan/bengali-handwritten-text), revision `f3dc369ea79c80619d6c8e1a8ad1e00160320e72`, licensed CC-BY-NC-4.0 and used only for this noncommercial research evaluation. Raw handwriting, transcriptions and demographic metadata are retained only in ignored audit runtime storage. No training, threshold tuning or post-hoc passing criterion was used. WER can exceed 100% because insertions count as errors. These literary-text lines do not establish school-answer grading accuracy.

The result supports keeping source inspection, human transcription verification and independent moderation mandatory. A different OCR/vision candidate must be measured on appropriate held-out labels before an accuracy claim. Existing synthetic tests and successful native exports do not override this result.

Dependency checks now remove stale reports before querying OSV and fail on missing responses or any reported advisory (`--require-clean`). Neither an unavailable scan nor a clean package scan is institutional risk acceptance. The hosted public demo remains on its original revision; no source branch was merged or deployed.

Private Android key material is excluded by `mobile/.gitignore`. It must be transferred to the owner's approved secret storage with a tested recovery process before distribution; do not put passwords or keystores in PRs, logs or release artifacts. Apple distribution still requires an owner-controlled Apple Developer team and provisioning setup.

Spring Boot 4 renamed `server.error.include-message/include-stacktrace` to `spring.web.error.*`. Initial migrated institutional browser runs correctly failed when a rejected positive-mark request lost its useful validation message. The properties were migrated on all branches without weakening the browser assertion. Dedicated public browser workflows, Android/live API and iOS startup/build passed; final corrected-code application/browser checks remain authoritative on each PR.

Live-provider follow-up: credential and synthetic vision/text contracts pass. On the same 49 processed cases, vision CER is 62.42% versus native 88.21%; three invalid/rejected outputs are included. Four intended cases remain daily-quota blocked/unexecuted. The live production-class text advisory check on manually verified synthetic input passed; the full live vision-to-advisory chain was not run after quota exhaustion. Recognition remains too error-prone for an automatic institutional marking claim. See VISION_PROVIDER_VALIDATION.md.
