# Api Reference

Use session cookies and CSRF for mutations. Read /api/workspace for the scoped version. Preserve request payload and Idempotency-Key across job retries. Refresh and reconcile stale versions on 409. Do not resubmit changed content under the same key.

| Method and path | Contract |
|---|---|
| POST /api/v1/p33/script-assessments | script_id and rubric_version. Returns 202 with job_id. |
| GET /api/v1/jobs/{id} | state, progress, attempts, model_version, input_hash, rubric_version and output_refs |
| POST /api/v1/p33/mark-reviews | MarkRequest with answer_id, score, rationale and expected_version. See ProductApi for supplemental fields. |
| POST /api/v1/reviews | Independent review using ProductApi review record and current version |
| POST /api/uploads | Multipart version, exam, files and optional maskHeaderPercent 1 to 50 with maskConfirmed=true. Applies to every page. |
| GET /api/audit | Teacher access with offset and limit |
| POST /login/demo-preference | CSRF-protected session preference on demo-eligible servers |

See [controller contracts](../src/main/java/com/assessment/controller/ProductApi.java) and [QA matrix](../qa/API_TEST_MATRIX.md). Error envelope and pagination remain endpoint-specific.

Upload extension for both clients — maskRegions is an optional multiline multipart string of page,left,top,width,height integer percentages. See TEACHER_GUIDE.md. Institutional accounts, pilot, commercial and explicitly restricted configurations require confirmed coverage of every page. Malformed and incomplete requests return 400. Masking any part of a script restricts original bytes to teachers. Historical unmasked scripts are withheld from institutional reviewers pending privacy review.
