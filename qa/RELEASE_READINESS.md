# Release readiness

**Verdict: NOT READY for institutional accuracy/distribution acceptance.**

Latest integrated feature review: [LOCAL_OCR_FOLLOWUP.md](LOCAL_OCR_FOLLOWUP.md). The optional Orus engine's 53-case result was independently reproduced at 25.24% CER and 82.56% WER; the 88.19% figure below describes default Tesseract. Actual local JPEG/PDF worker checks pass. The dedicated Orus container workflow supplies separate container evidence; the default browser suite does not exercise that engine. Human correction and institutional acceptance remain required.

See [PRODUCTION_FOLLOWUP.md](PRODUCTION_FOLLOWUP.md) for the latest work. All three Java branch suites pass on Spring Boot 4 / Framework 7.0.11, replacing the three affected Spring package versions. Fresh strict dependency CI scanned 68 coordinates per branch with zero matches. Corrected-code browser CI is tracked on the PRs. Dedicated Android signing and a synthetic upgrade/write/rollback rehearsal now have successful evidence.

The real public handwriting benchmark completed and exposed poor current local OCR: CER 88.19%, WER 133.89% on 53 held-out samples from 46 writers, including seven empty outputs. No institutional accuracy threshold or manual-review workload study was supplied. The system must retain human verification and independent approval; this finding cannot be labeled an accuracy pass.

The user reports no physical devices or Apple signing identity. Physical-device testing, Apple distribution, institutional vision accuracy/privacy acceptance, key custody and operational policies remain unverified. Existing hosted public-demo checks pass in their stated scope; it remains on the original unpatched source revision. Nothing has been merged or deployed.

Live-provider follow-up: credential and synthetic vision/text contracts pass. On the same 49 processed cases, vision CER is 62.42% versus native 88.21%; three invalid/rejected outputs are included. Four intended cases remain daily-quota blocked/unexecuted. The live production-class text advisory check on manually verified synthetic input passed; the full live vision-to-advisory chain was not run after quota exhaustion. Recognition remains too error-prone for an automatic institutional marking claim. See VISION_PROVIDER_VALIDATION.md.
