# Annotation Guidelines

Store private UTF-8 JSONL, one question-page per row. Include writer and script pseudonyms, page, question, split, permission reference, source, image_sha256, language, conditions, rubric version, criteria, teacher_marks, moderated, maximum, verified, raw, suggestion (null on abstention), predicted_question, evidence and predicted_evidence (canonical span IDs), regions and predicted_regions (matched IDs after IoU ≥ 0.5), boxes in normalized x,y,width,height and iou. Store source span offsets against immutable text. For multi-page scores run score analysis once at question level to avoid repeated weighting.

Two teachers independently transcribe and grade before adjudication. Preserve disagreement, unreadability and all revisions. Record numbers_correct, numbers_total, negations_correct, negations_total, lines_correct, lines_total, manual_seconds, assisted_seconds, correction_seconds, ocr_seconds, override and corrected. Mark unobserved fields separately and exclude incomplete rows with a recorded reason. Never enter a zero for an abstention.

## Strict scoring projection

Retain rich annotations privately. Export only the fields in evaluation/score.py FIELDS to the scorer. Include auto_finalized, corrected and override as JSON booleans. IDs are nonempty normalized strings without spaces. Use a lowercase 64-character SHA-256 for each physical page. Multiple questions on that page must share its digest. Do not reuse it for other pages. Use unique string lists for region and evidence IDs. predicted_question and suggestion may be null. All times are finite and nonnegative. Reference marks must be in range. Record actual invalid predictions without clipping. See test_score.py for synthetic arithmetic fixtures.
