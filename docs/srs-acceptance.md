# Product 33 SRS acceptance

This record maps the supplied Product 33 SRS to the application and its verification. The demo uses synthetic records and independently checked Bangla transcription samples. See the [setup and test commands](../README.md).

| SRS requirement | Implemented workflow and verification |
| --- | --- |
| FR01 | Institutional sign-in and logout, tenant membership and role checks. `LoginTest`, `LocalDemoLoginTest` and `PilotMfaTest` exercise credential, demo and MFA behavior. |
| FR02–FR03 | Create and edit exams, validate per-question maxima, publish signed rubric versions, and keep the rubric used by each upload. Verified by Chromium and `ProductAcceptanceTest`. |
| FR04–FR05 | Assign an upload to a specific exam or rubric, validate and retain the original with its SHA-256, assign reviewers, and store one or more page regions per answer. Verified by Chromium, `DocumentToolsTest` and `ProductAcceptanceTest`. |
| FR06–FR08 | Request OCR by region or script, inspect each page, preserve raw text, save verified Bangla text separately, and link advisory marks to source evidence. The Chromium test uploads a three-page PDF, confirms that explicitly numbered answers written out of order reach the right question, and opens page-linked OCR in review. Engine confidence is attached to the page or region when available. Inconclusive extraction enters manual review. Additional coverage comes from `DocumentToolsTest`, `ScriptTranscriptionTest` and `ProductAcceptanceTest`. |
| FR09–FR11 | Save drafts, submit exact decimal marks, review as the assigned moderator, return for correction, and resolve appeals while retaining prior approvals. Chromium opens an appeal as teacher, upholds it as moderator, and verifies that the original signed report is still current. `AssessmentApiTest` and `ProductAcceptanceTest` also cover reassessment and revised marks. |
| FR12–FR13 | Download approved CSV or PDF by exam, or download a ZIP whose PDF and manifest contain verified signed approvals. New approvals bind per-question OCR result, model and job input hash and suggestion policy version when recorded. Provenance records avoid raw answer text. The Verify page checks the trusted issuer, digest and revision. Verified by Chromium, `DocumentToolsTest`, `ArtifactSignerTest` and `ProductAcceptanceTest`. |
| FR14–FR16 | Inspect the tenant audit log as a teacher, track stable jobs across retries, and scope scripts, reports and downloads by tenant and assignment. Verified by Chromium, `WorkspaceServiceTest`, `DocumentToolsTest` and `ProductAcceptanceTest`. |

| SRS requirement | Implementation and pilot dependency |
| --- | --- |
| NFR01–NFR03, NFR09 | Bangla transcription, manual fallback, responsive review and keyboard controls. Chromium covers desktop and mobile. The recorded p95 is for the declared prototype workspace load. |
| NFR04–NFR07 | Persisted jobs with leases, modular service and worker code, encrypted backup recovery and atomic versioned decimal marks. The demo restore used a disposable replica set. |
| NFR08, NFR10 | Tenant-scoped confidential data and a handwriting evaluation script. Retention and deletion policy, evaluated handwriting samples and pass thresholds require institutional approval. |
| SEC01–SEC04 | BCrypt, login attempt limits, tenant and reviewer checks on requests and OCR jobs, session controls, CSRF, pilot MFA and an HTTPS deployment profile. |
| SEC05–SEC07 | AES-GCM protects stored scripts and derived text. Upload checks precede processing in the isolated document worker. Original and signed artifact digests use SHA-256. |
| SEC08–SEC10 | Ed25519 signatures for rubrics, approvals and mark sheets, with separate signing and encryption keys, rotation and revocation. |
| SEC11–SEC14 | Pseudonymous candidate tokens, assignment scopes, independent approval, stable retries, evidence-bound advisory marks, restricted audit and encrypted recovery. |

## SRS acceptance cases

| Case | Verification evidence |
| --- | --- |
| TC01 | The unreadable script enters manual review and has no default mark. |
| TC02 | The API rejects 11 marks against a 10-mark maximum. |
| TC03 | An appeal changes 6 to 7, retains both revisions and marks the old verified bundle superseded. |
| TC04 | Credential tests deny incorrect passwords. Worker tests also confirm that queued jobs from disabled markers cannot read documents. |
| TC05 | Cross-tenant and unassigned access to scripts and jobs is denied. |
| TC06 | A marker cannot approve a submission. A moderator cannot approve their own work. |
| TC07 | After the first approval, a second request with the same expected version gets HTTP 409. |
| TC08 | The API rejects a malformed PDF. Upload validation also checks media type, size, page count and image dimensions before queuing OCR. |
| TC09 | An expired lease is reclaimed without replacing verified text or duplicating the completion event. Identical idempotency keys and payloads return the same job ID. |
| TC10 | Altered manifests and artifacts are rejected. Unknown and revoked keys have separate statuses. |
| TC11 | An original with altered ciphertext is denied. The AES-GCM test covers tenant binding and key rotation. |
| TC12 | Instruction-like text in a transcription produces no unsupported score. |
| TC13 | Unsigned legacy approvals stay out of signed exports and past bundles containing a current unsigned approval are marked unavailable. An altered approval or an examination without eligible records cannot produce a signed ZIP. |
| TC14 | The r6 synthetic encrypted backup drill restored an original checksum, approved revision, upheld appeal, role permissions and signing trust in eight seconds. See [recovery instructions](../README.md#backup-and-recovery). |
| TC15 | Chromium exercises desktop and mobile review layouts, and the report filter is keyboard operable. See [prototype performance results](../README.md#prototype-acceptance-results) for the measured workload. |

## Institutional pilot acceptance

The institution must approve the retention and deletion policy, deployment and recovery procedures, and pass thresholds. Follow the [institutional pilot guide](institutional-pilot.md) for paired evaluation on consented, writer-disjoint handwriting and for the deployment, recovery and rollback rehearsal. The SRS supplies proposed targets for performance and recovery. Demo results cover the documented test workload.
