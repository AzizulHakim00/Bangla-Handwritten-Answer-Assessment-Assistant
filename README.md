# Product 33 · Bangla Handwritten Answer Assessment Assistant

## Integrated release candidate

[Draft review](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/pull/8) · [Local installation](docs/INSTALLATION_GUIDE.md) · [Release decision](qa/FINAL_RELEASE_READINESS.md) · [Traceability](qa/FINAL_PRODUCT33_COMPLIANCE.md)

On eligible login screens, **Enable demo login** shows or hides Teacher, Marker and Moderator shortcuts together. Web changes are enforced for that session and survive refresh. Mobile changes apply on the current sign-in screen. Set ASSESSMENT_DISABLE_DEMO=true and recreate the server to block all new demo sign-ins across clients. End existing sessions separately. Use only synthetic data in demo mode.

For uploads with a uniform identity header, confirm the same top percentage is safe on every page. [Read the limitations](docs/TEACHER_GUIDE.md). [Commercial restrictions](docs/COMMERCIAL_OCR_STRATEGY.md) apply. Institutional release remains on hold.


Academic assessment prototype for Southeast University’s Cryptography and Network Security course. Teachers prepare exams and publish signed rubrics. Assigned markers review the handwriting and submit criterion marks. Assigned moderators independently approve, return or resolve an appeal.

## Free local handwriting review

[Run the offline Windows reader or enable the Orus worker](ocr/README.md). The optional noncommercial CPU model needs no API key. On the same 53 public handwriting images the measured character error rate was 11.67% with Orus v3 versus 13.46% with balanced Orus v2 versus 25.24% with padded Orus and 88.19% in the earlier Tesseract run. Word error fell from 39.62% to 35.21% in v3. Existing desktop installations need to rerun model setup. Check every draft against its source before marking. The default Compose setup retains Tesseract.

## Optional Groq assessment pilot

Set `ASSESSMENT_AI_ENABLED=true` and `GROQ_API_KEY` in the server's `.env` and recreate the `app` container. Use only anonymized scripts approved for processing with Groq. The default models are `qwen/qwen3.8-27b` for page images and `openai/gpt-oss-20b` for answer grouping and rubric suggestions. Both model IDs can be overridden with the variables shown in `.env.example`. The container keeps its normal local OCR mode when AI is disabled.

Set `GROQ_API_FALLBACK_KEY` in the same file to try a second authorized credential when Groq rejects the primary credential, rate-limits the request, or is temporarily unavailable. Keys in the same Groq organization share quota. If only the fallback key is set, the server uses it directly.

Sign in as Marker and open a script. **Auto OCR & Assess** saves each page, groups answer fragments, and proposes criterion marks tied to the source. Unreadable lines and uncertain answer assignments need manual review. If you change the transcription, save it and select **Generate Suggestions** to check that answer again. Markers save their decisions and Moderators approve final marks. Provider quota delays are retried in the background. Large grouping requests can require manual review. Questions with more than three hand-selected regions use local OCR for those regions and AI for rubric suggestions.

## Assessment Assistant

Open **Assistant** after signing in. **Next step** checks your assigned work and **OCR status** reads the current script's whole-document OCR job. **Role guide** gives step-by-step help for Teacher, Marker, or Moderator. These shortcuts work with local OCR and without a Groq key.

With `ASSESSMENT_AI_ENABLED=true` and a configured Groq key, you can ask questions in English or Bangla. The helper sends the typed question, the previous typed question, and its role guide to the existing Groq text model. Queue information, script records, and OCR output stay in the application for this chat feature. If Groq is unavailable, the helper displays the role guide. The assistant can open the appropriate page for you. Assessment and moderation decisions remain with the assigned roles.

To enable and check live chat during a Windows update, use the following command with an existing Groq key in `.env`. The updater verifies a live assistant reply using the isolated demo workspace.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\update-local.ps1 -EnableDemo -EnableLiveChat
```

## Run locally

Requires Docker Desktop or Docker Compose. On Windows, run these commands from the project directory in PowerShell.

```powershell
Copy-Item .env.example .env
docker compose up --build
```

Before starting Compose, set three distinct passwords with at least 12 characters in `.env` and set `ASSESSMENT_WORKER_TOKEN` to a random string of at least 32 characters. With OpenSSL, use `openssl rand -hex 32` for the worker token. Open [http://localhost:8085/login](http://localhost:8085/login).

| Account | Role |
| --- | --- |
| `teacher@school.local` | Create exams, publish rubrics, upload and assign scripts, view approved reports |
| `marker@school.local` | Segment assigned answers, request OCR, verify text, score and submit |
| `moderator@school.local` | Review assigned submissions, return or approve them, resolve appeals and export approved marks |

The localhost Compose login page shows **Demo Teacher**, **Demo Marker**, and **Demo Moderator** for one-click testing. The school-account form appears above the demo choices. Use sample scripts when demo access is on, since anyone with access to the local app can sign in under any demo role. To disable demo access, set `ASSESSMENT_LOCAL_DEMO=false` and `ASSESSMENT_DEMO_WORKSPACE=false` in `.env`. Institutional accounts and authenticator configurations use credential sign-in.

Run `powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\update-local.ps1 -EnableDemo` from the project folder to set up an isolated test workspace. The updater saves the demo settings in `.env` and confirms availability at the localhost login page. If Tailscale Serve already forwards private HTTPS to port 8085, the same demo buttons appear at that address. The Teacher, Moderator, and Marker demo accounts share a separate workspace that starts empty. Create a sample exam as Demo Teacher and upload sample scripts there. The school emails above still sign in to the school workspace.

Compose starts a MongoDB replica set and an isolated PDFBox/Tesseract worker. The application is bound to localhost. MongoDB and the worker have no published host ports. MongoDB uses a named volume. Originals, encryption keys and the signing registry use the private scripts volume. The browser views rendered pages and can download the original after an authorization check.

For Java development, install Java 21, Maven, MongoDB and Tesseract with the `Bengali` script model (`tesseract-ocr-script-beng` on Ubuntu and Debian). Configure the three role passwords and run `mvn spring-boot:run`. Spring Boot listens on port 8080 by default. Set `MONGODB_URI` for your database. Enable `ASSESSMENT_PARTITIONED=true` with a replica set to use the Compose storage layout, or run against a separate standalone development database using the aggregate layout. An existing partitioned database requires replica-set mode.

Upgrading an older Compose installation with a root-owned scripts volume requires adjusting its ownership once. Stop the application and back up the volumes before running `docker compose run --rm --no-deps --user root --entrypoint chown app -R 10001:10001 /data/scripts`. Replica-set mode migrates the existing structured workspace on its first successful write. Previously uploaded plaintext originals remain readable from their legacy location. Newly accepted scripts are always encrypted.

## Update an existing Windows installation

Run this in the original repository folder so Compose uses the same MongoDB and scripts volumes. If you previously started Compose with a custom project name, use that same `COMPOSE_PROJECT_NAME` for the update.

```powershell
git pull --ff-only origin main
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\update-local.ps1
```

The updater keeps existing passwords, generates a missing worker token, builds both images, and adjusts the old scripts volume's file ownership. Open [http://localhost:8085/login](http://localhost:8085/login) and confirm the build version shown by the updater. The Scripts table shows the actual exam, rubric revision, and available actions. Use **Change Exam / Rubric** to correct an existing upload while it is still **To Review**. Teachers configure exams and rubrics, and the assigned marker runs OCR and assessment.

## Complete an assessment

1. Sign in as the teacher. Create an exam with a unique reference, a description and an exact maximum for each question. Use **Edit Exam** to update the saved record.
2. Publish each question’s rubric. Criterion limits must add up to the question maximum. Optional evidence hints accept exact phrases, with `|` between alternatives. Published versions stay available under **Published Versions**.
3. Upload a PDF, PNG or JPEG and choose the exact exam and assessment rubric. Choose **Whole exam** for scripts covering all questions, or choose one published rubric for a single assessment. Each upload retains the chosen rubric revision. Teachers can correct the exam or rubric from the Scripts list before marker review begins.
4. Sign in as the assigned marker and choose **Auto OCR & Assess**. In the local demo, use **Open as Demo Marker** on the teacher’s review screen to stay on the same assigned script. For PDFs up to 100 pages, the automatic job extracts the full document even when a region is saved. A single answer covering the whole script gets one draft from all pages. For question-specific assessment, saved regions take precedence. Multi-answer scripts use detected headings for answers without regions. Use **Run Region OCR** to scan only the current answer’s saved crops. Suggestions link matched rubric phrases to their source. Open **Script OCR** to inspect pages or recover text when a heading could not be read.
5. Review the OCR draft and its source pages. **Use Matched Suggestions** fills supported criteria in the marker draft. Review every criterion and add a reason if you change a suggested score. Save Question persists partial criterion drafts too. To mark directly from the image, select **Mark manually from the original**, choose the evidence region and record why. An unreadable answer starts with an empty score.
6. Submit the script. The assigned moderator can inspect the evidence, approve the submission, or return it with a reason.
7. Open an appeal from **Reports**. The app retains the previous signed approval while reassessment is in progress. A moderator may uphold the previous marks with a reason or independently approve the revised marks.
8. In **Reports**, choose an examination and export CSV, PDF or a **Signed Bundle**. Signed bundles require verified approval signatures. CSV and PDF can also show legacy records labeled as unsigned. Under **Verify**, upload a signed ZIP to check its digest, issuer key and revision status. Teachers can open **Audit Log** from Reports.

## Main API

All endpoints require an authenticated institutional session. POST requests require the CSRF token from `GET /api/csrf`. Candidate and script data are scoped to the tenant and assigned role.

| Request | Fields and result |
| --- | --- |
| `POST /api/v1/p33/script-assessments` | Send `script_id`, `rubric_version` (the script’s `rubricSetVersion`), and the `Idempotency-Key` header. Returns 202 and `job_id`. |
| `GET /api/v1/jobs/{id}` | Returns state, progress, attempt count, input hash, model and output references. |
| `POST /api/v1/p33/mark-reviews` | Send `answer_id`, `score`, `rationale`, `expected_version`, and per-criterion `awards` with `marks`, `evidence` and an optional zero-based `region`. Optional fields include `transcription`, `page`, `manual_review` and `submit`. Returns `revision_id`. |
| `POST /api/v1/reviews` | Send the script or submitted revision ID as `resource_id`, `expected_version`, `decision` (`APPROVE` or `RECHECK`), and a `reason` when returning. Returns a `decision_id`. |
| `GET /api/rubrics/{id}/signed` | Downloads the immutable rubric ZIP by version. |
| `POST /api/verify` | Upload a signed ZIP in multipart field `file`. Returns `VALID`, `ALTERED`, `UNKNOWN_KEY`, `REVOKED_KEY`, `SUPERSEDED` or `UNAVAILABLE`. |

Invalid versioned requests return 422. Stale writes and conflicting idempotency payloads return 409. An unknown or inaccessible resource returns a concealed 404.

## Deployment and verification

- For institutional accounts, set `ASSESSMENT_ACCOUNTS_JSON` to an array with `email`, `tenant`, `role`, `active` and a BCrypt `passwordHash` per member. Use distinct, lower-case email addresses. Single-quote the JSON in Compose’s .env file so BCrypt dollar signs stay literal. Account changes take effect after an application restart, which ends existing sessions.
- For HTTPS, set `ASSESSMENT_HTTPS_HOST`, `ASSESSMENT_SECURE_COOKIES=true` and `ASSESSMENT_FORWARD_HEADERS=framework`, then run `docker compose --profile https up --build`. Caddy needs a certificate trusted by the client. For a public institutional deployment use your verified domain and an authenticated TLS-enabled MongoDB replica set through `MONGODB_URI`.
- To require TOTP for active teachers and moderators, set `ASSESSMENT_PILOT=true` and provide `ASSESSMENT_MFA_SECRETS_JSON` as an email-to-Base64 secret map. Each secret needs at least 20 random bytes. Configure the equivalent Base32 key in the user’s authenticator with a six-digit SHA-1 code and a 30-second period. The prototype blocks OTP replay within the running application.
- The application signs published rubrics and approvals using Ed25519. The report ZIP contains the PDF, signed manifest and public key. An independently trusted key is required to authenticate the issuer. The institutional Verify page checks revision and key status. The PDF uses a detached ZIP signature. For offline verification, install Python’s `cryptography` package and run `python scripts/verify-report.py approved-marks-signed.zip --trusted-key school-public-key.pem`.
- Signing keys and encryption keys are separate. For an offline signing-key rotation or revocation see `python scripts/signing-admin.py --help`. Protect the private volume or supply a 32-byte Base64 `ASSESSMENT_ENCRYPTION_KEY` through your deployment secret manager. Include encryption keys in the protected recovery procedure. To rotate AES keys, add a new version to the single-quoted `ASSESSMENT_ENCRYPTION_KEYS_JSON` map (for example version `"2"` with a distinct 32-byte Base64 key) and set `ASSESSMENT_ENCRYPTION_ACTIVE_VERSION=2`. Keep old keys available for existing encrypted records and originals.

### Backup and recovery

Pause the application for a consistent prototype backup. Capture a gzip `mongodump` of the database and a tar archive of the whole scripts volume, including hidden key and registry files. Age-encrypt the bundle for the recovery operator before moving it to backup storage. Keep external encryption and MFA secrets in the institution’s secret-management backup. Restore the Mongo dump and scripts volume into a fresh isolated stack with the matching key. Verify role access, original SHA-256 checks and a previously signed bundle. Record restore duration and possible data loss against the SRS’s proposed RTO and RPO. Retain or remove assessment records according to the institution’s approved retention schedule.

## Build and acceptance checks

```sh
node --check src/main/resources/static/js/app.js
node scripts/frontend-smoke.cjs
mvn verify
```

For the desktop and mobile browser workflow, install Playwright and Chromium, start a disposable local stack, export the three passwords and run `node scripts/browser-acceptance.cjs`. Use `P33_BROWSER_URL` to override the local address.

GitHub Actions also runs the browser workflow against a disposable Compose stack started by `scripts/update-local.ps1` in PowerShell. It exercises isolated region OCR, the full three-page PDF flow, appeal decisions and signed exports.

Set `OCR_NATIVE_TEST=true` to exercise native OCR. Set `P33_TEST_MONGO_URI` to a **disposable replica-set database** to run the full signed workflow acceptance test. It checks isolated tenant and assignment access, rubric validation, tamper detection, idempotency, manual review without a default zero, score limits, independent approval, stale transitions and the preservation of a 6-mark approval when an appeal changes it to 7.

See the [SRS acceptance record](docs/srs-acceptance.md) for requirement coverage and the [institutional pilot guide](docs/institutional-pilot.md) for the evaluation and release procedure.

### Bangla OCR evaluation

The local worker transcribes the source using Tesseract’s Bengali script model. It renders PDF pages for OCR at up to 180 DPI within the image size limit. The recognition profile excludes the Assamese letters `ৰ` and `ৱ` for this Bangla workflow. The draft preserves English terms that appear in the source. Markers compare the draft with the original and save a verified transcription separately.

On a five-page Bangla demo PDF, the worker extracted text from all five pages. Pages 1 and 5 were scored against direct visual transcriptions using character error rate after NFC and whitespace normalization. Punctuation and Latin substitutions count as errors.

| Reference pages | Previous `ben+eng` pipeline | Bengali script pipeline |
| --- | ---: | ---: |
| Page 1 | 14.55% | 6.55% |
| Page 5 | 20.01% | 11.26% |
| Combined, 2,592 reference characters | 17.82% | 9.38% |

These results describe this one demo PDF. Handwritten Bangla accuracy and reviewer time require a consented, writer-disjoint evaluation. The [pilot guide](docs/institutional-pilot.md#handwriting-and-reviewer-evaluation) describes the evaluator's paired baseline and acceptance-threshold options.

The OCR views show Tesseract's mean word confidence for an available source page or crop. It is an uncalibrated reading estimate. It does not determine rubric scores or approvals. Newly signed approvals include available OCR input and model references and the suggestion policy recorded during marking. Existing signed revisions can still verify, and reports label provenance from earlier approvals `NOT_RECORDED`.

### Prototype acceptance results

Build **2026.12.01-r7** passed 58 Maven tests with native Bengali OCR and a disposable MongoDB replica set, two evaluator checks, and the desktop and mobile Chromium workflow. Tests cover recording OCR confidence, signing per-question provenance, rejecting changes to signed provenance, and re-exporting r6 approvals with legacy provenance marked unavailable.

Build **2026.11.30-r6** passed 57 Maven tests with a disposable MongoDB 7.0.28 replica set and native Bengali OCR enabled. Chromium passed desktop and mobile review, region OCR, a three-page PDF with answers written out of order, and an appeal where the moderator upheld the original signed approval. A fresh upload of the five-page Bangla demo preserved its original SHA-256 and produced five linked Bangla OCR pages held for marker verification.

An AES-GCM-encrypted snapshot of the disposable r6 database and private storage recovered in approximately eight seconds on the Linux test host. The validation checked the original checksum, approved revision, upheld appeal, role permissions and a bundle signed before the backup.

A loopback load check for `GET /api/workspace` used 10 distinct concurrent accounts, 10,000 structured records including 1,000 scripts, and 60 timed requests after warm-up. It measured 525 ms median and 782 ms p95. The Linux test environment had 9 logical CPUs and 9.7 GiB memory. The Java process was configured to use 2 processors and ran with MongoDB 7.0.28.

The academic deployment uses a single application instance. Institution-sized recovery exercises and held-out handwriting evaluation remain pilot acceptance work.
