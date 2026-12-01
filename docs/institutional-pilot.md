# Product 33 institutional pilot acceptance

The tested academic build supports human marking, independent moderation and appeals. An examination authority must approve the dataset, acceptance thresholds, deployment and data lifecycle before using it with real examination records.

## Handwriting and reviewer evaluation

1. Get consent and authorization for the intended use. Keep the identity mapping outside this app and assign a pseudonymous writer ID and case ID. Label question boundaries, transcriptions, critical fields, relevant evidence and moderated marks.
2. Agree the minimum number of test cases and writers, the error and evidence targets, the abstention policy, and the reviewer workload targets before looking at the results. Reserve different writers for training, validation and test. Use the same held-out labels for the baseline and candidate.
3. Run the baseline and candidate on those cases. Record the release commit, exact OCR model and rubric policy, engine and language model package versions, hardware, timeouts, failed cases, and image and scan conditions. Compare assisted reviewer time with manual marking. Count missing outputs and retain a row for each test case.
4. Prepare one JSONL file per run. Each row has `case_id`, `writer`, `split`, `reference_transcription`, `ocr_transcription`, and Boolean `abstained`. Add `reference_fields`, `ocr_fields`, `reference_evidence`, `linked_evidence`, `review_corrected`, `review_seconds`, and `manual_seconds` when collecting those measures. Use pseudonymous evidence identifiers shared by the reference and extracted data. Keep raw records in approved storage.
5. Save the approved targets in a JSON object keyed by the metric names reported by the evaluator. Give each metric either a `min` or a `max` number. Use fractions from 0 to 1 for rates, seconds for durations, and counts for `scripts` and `writers`. The command fails the gate when a required metric is missing or fails its target.

```sh
python scripts/evaluate.py candidate.jsonl --baseline baseline.jsonl --targets approved-targets.json
```

Review the metrics with the authority, including difficult handwriting and scan conditions. Engine OCR confidence describes the source reading. It needs calibration and evaluation on representative samples before it can support an institutional threshold. Final marks and approvals remain human decisions.

## Release and recovery

| Check | Evidence to record before accepting the pilot |
| --- | --- |
| Authorization | Approved tenant and role roster, authorized reviewers, secure institutional login, and privileged MFA on the actual HTTPS deployment |
| Data lifecycle | Who can access scans and exports, the retention period per record type, legal holds, backup expiry, and the authority responsible for deletion and reconciliation |
| Load and cost | Measured document and page volume, API p95, OCR job times and failures, reviewer hours, and database, storage and worker costs on the selected deployment |
| Evidence and audit | Successful sample workflow, independent approval, tested archive verification, and audit records with no script text, credentials or candidate names |
| Recovery | A protected, consistent backup of the database and private scripts volume, signing and encryption key recovery, and a restore and rollback rehearsal against the agreed RPO and RTO |

Before upgrading, stop writes during the agreed maintenance window and retain the pre-upgrade commit or image together with a matching, encrypted snapshot. Save the approved configuration and key references in the institution's secret manager. Test the upgrade on a restored copy. Check role access, one original checksum, a previously signed export, and the approval of a new test script before releasing the service to users.

If rollback is required, preserve a protected snapshot of the post-upgrade state for reconciliation. Restore the pre-upgrade snapshot with the matching app image and configuration in an isolated stack, verify signatures and access, then obtain the operator's approval before reopening it. Older binaries predate the new approval provenance format. Reconcile any changes made after the backup with the examination authority before declaring recovery complete.
