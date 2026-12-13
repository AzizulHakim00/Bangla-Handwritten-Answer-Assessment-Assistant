# Benchmark Report

On the repeated public test, 53 samples from 46 writers yielded 636 edits over 5,452 characters, CER 11.67%, WER 35.21%, 0 empty and 50 review flags. Elapsed inference loop 59.69 s. [Run data](../qa/evidence/rc-ocr.json). Historical Tesseract 88.19% / 133.89%, Orus v1 25.24% / 82.56%, v2 13.46% / 39.62%. No new improvement over v3. No independent accuracy or marking claim.

The experimental extended mode ran on the same 53 public images after validation selection. CER 11.21%, WER 34.77%, 49 flagged and 75.87 seconds. This is a repeated comparison with no independent holdout. No change to default worker behavior.
