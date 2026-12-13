# Final Bug Register

[Inherited defects and historical retests](BUG_REGISTER.md) remain part of this register. New entries below distinguish reproduced failures from design gaps.

| ID | Observation and cause | Disposition | Evidence |
|---|---|---|---|
| RC01 | Eligible sign-in had no per-session choice | Added CSRF preference and checked it at authentication | LocalDemoLoginTest, Flutter, browser |
| RC02 | Phrase matching could reward a negated phrase | Reject listed caution terms within the sentence | NegativeEvidenceTest, partial for semantic contradictions |
| RC03 | A visible name could survive pseudonymous assignment | Mask confirmed header before rendering and OCR, restrict original | ReleaseBoundaryTest, still open outside header |
| RC04 | Research credentials and engine could coexist with a commercial label | Startup guard and separate restricted Compose | ReleaseBoundaryTest, deployment verification pending |
| RC05 | Passive file checks allowed interactive PDF structures | Additional PDFBox checks | Partial, full corpus pending |
| RC06 | Rehearsal refused duplicate server.address | Removed duplicated launch option, repeated on clean copy | rc-rollback.json PASS |
| RC07 | High word error despite voting | Retain human correction | rc-ocr.json OPEN |
