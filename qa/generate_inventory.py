"""Generate source-derived route and feature inventories for this audit snapshot."""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
QA = ROOT / "qa"
BRANCHES = {"main": ROOT, "public-demo": ROOT.parent / "product33-public-readiness", "mobile-app": ROOT.parent / "product33-mobile-readiness"}


def routes(root):
    found = []
    for source in (root / "src/main/java/com/assessment/controller").glob("*.java"):
        text = source.read_text(encoding="utf-8")
        prefix = re.search(r'@RequestMapping\("([^"]+)"\)', text)
        prefix = prefix.group(1) if prefix else ""
        for match in re.finditer(r'@(Get|Post|Put|Delete|Patch)Mapping\((.*?)\)', text, re.S):
            # Ignore MIME declarations after the path/value argument.
            arguments = match.group(2).split(", produces=")[0]
            for route in re.findall(r'"(/[^\"]*)"', arguments):
                found.append((match.group(1).upper(), prefix + route, source.name))
    return sorted(set(found))


FEATURES = [
    ("Credential login and invalid-password denial", "main", "All", "LoginTest", "PASS"),
    ("Configured TOTP and replay checks", "main", "Teacher/Moderator", "PilotMfaTest; LoginTest", "PASS"),
    ("School/demo tenant separation", "main", "All", "institutional-chromium.txt; institutional-webkit-fresh.txt", "PASS"),
    ("Cross-tenant and unassigned-script denial", "main", "All", "ProductAcceptanceTest", "PASS"),
    ("Exam creation and editing", "main", "Teacher", "ProductAcceptanceTest; institutional-chromium.txt", "PASS"),
    ("Unique exam references and decimal maxima", "main", "Teacher", "AssessmentApiTest; ProductAcceptanceTest", "PASS"),
    ("Rubric totals, versions and signed download", "main", "Teacher", "ProductAcceptanceTest; institutional-chromium.txt", "PASS"),
    ("PDF/image upload and malformed-file denial", "main", "Teacher", "DocumentToolsTest; ProductAcceptanceTest", "PASS"),
    ("Exam/rubric rebinding eligibility", "main", "Teacher", "institutional-chromium.txt; institutional-webkit-fresh.txt", "PASS"),
    ("Reviewer assignment and assignment scopes", "main", "Teacher/Marker/Moderator", "ProductAcceptanceTest", "PASS"),
    ("Original/page/region viewing", "main", "Assigned reviewers", "DocumentToolsTest; institutional-chromium.txt", "PASS"),
    ("Native printed Bengali plus English OCR", "main", "Marker", "maven-jdk21-native-mongo.txt (tessdata_best)", "PASS"),
    ("Native Bengali fast-model exact fixture", "main", "Marker", "maven-native-mongo.txt (U+09F0 substituted for U+09B0)", "FAIL"),
    ("Raw OCR retained separately from human text", "main", "Marker", "DocumentToolsTest; ScriptTranscriptionTest", "PASS"),
    ("Three-page out-of-order answer grouping", "main", "Marker", "institutional-chromium.txt; institutional-webkit-fresh.txt", "PASS"),
    ("Provider faults, fallback and malformed JSON (mocked)", "main", "Marker", "GroqClientTest (10 tests)", "PASS"),
    ("Evidence-bound advisory suggestions", "main", "Marker", "AiAssessmentTest; AssessmentApiTest", "PASS"),
    ("Live vision/text provider credential and JSON contracts", "main", "Operator", "live-provider-smoke.json; two synthetic real-provider requests", "PASS"),
    ("Partial drafts and exact decimal marks", "main", "Marker", "AssessmentApiTest; institutional-chromium.txt", "PASS"),
    ("Submission and independent approval", "main", "Marker/Moderator", "ProductAcceptanceTest; both institutional browsers", "PASS"),
    ("Return and correction", "main", "Marker/Moderator", "AssessmentApiTest; ProductAcceptanceTest", "PASS"),
    ("Appeal reassessment and superseded approvals", "main", "Teacher/Moderator", "ProductAcceptanceTest", "PASS"),
    ("Appeal upholding existing marks", "main", "Teacher/Moderator", "both institutional browsers", "PASS"),
    ("Approved CSV/PDF/ZIP export", "main", "Teacher/Moderator", "ProductAcceptanceTest; both institutional browsers", "PASS"),
    ("Signature alteration/trust/revocation/revision statuses", "main", "All signed-in roles", "ProductAcceptanceTest; ArtifactSignerTest", "PASS"),
    ("AES-GCM tenant binding and key rotation", "main", "Server", "PrivateDataTest; DocumentToolsTest", "PASS"),
    ("Teacher audit-log access", "main", "Teacher", "ProductAcceptanceTest; both institutional browsers", "PASS"),
    ("Assistant role guide, next step and OCR status", "main", "All", "WorkspaceAssistantTest; both institutional browsers", "PASS"),
    ("Job leases, idempotency and stale/reassigned reviewers", "main", "Marker/Worker", "AssessmentApiTest; DocumentToolsTest; ProductAcceptanceTest", "PASS"),
    ("Responsive institutional review and reduced motion", "main", "All", "both institutional browsers; six widths", "PASS"),
    ("Public dataset images and references", "public-demo", "Anonymous", "public-chromium.txt; public-webkit.txt", "PASS"),
    ("Public role switching and independent approval", "public-demo", "All demo roles", "public-chromium.txt; public-webkit.txt", "PASS"),
    ("Public separate-session isolation and logout reset", "public-demo", "All demo roles", "PublicDemoTest; both public browsers", "PASS"),
    ("Public stale versions and institutional write denial", "public-demo", "All demo roles", "both public browsers", "PASS"),
    ("Public Teacher routes at eight viewport widths", "public-demo", "Teacher", "both public browsers; screenshots/traces", "PASS"),
    ("All 25 PDF pack counts, archive mappings and PDF readability", "public-demo", "Teacher", "PracticePackTest (25 combinations + 3 invalid-input tests)", "PASS"),
    ("Real provider practice output and OCR ground-truth round trip", "public-demo", "Teacher", "Live 1x1 text pack passed; no end-to-end OCR pack accuracy study", "BLOCKED"),
    ("Public expiry, revision and global AI abuse boundaries", "public-demo", "Demo", "Configuration/source inspected; exhaustive boundary execution absent", "NOT TESTED"),
    ("Flutter origin validation and responsive login widgets", "mobile-app", "All", "mobile-tests-final.txt (12 tests)", "PASS"),
    ("Flutter full static analysis", "mobile-app", "All", "mobile-analyze-short.txt", "PASS"),
    ("Mobile Java backend regression", "mobile-app", "All", "mobile-maven.txt (79 tests)", "PASS"),
    ("Mobile client against newer main backend", "mobile-app", "All", "mobile-main-compatibility-retest.txt; mobile-own-compatibility.txt", "PASS"),
    ("Physical Android/iPhone workflows", "mobile-app", "All", "No physical device evidence", "BLOCKED"),
    ("iOS unsigned hardware build and simulator startup", "mobile-app", "All", "CI_RESULTS.md; iphone-simulator.png", "PASS"),
    ("Native Android three-role, import/export and trusted verification", "mobile-app", "All", "android-ui-actions.txt; android-verified.png", "PASS"),
    ("Existing hosted public HTTPS/session boundary", "public-demo", "Anonymous", "hosted-readonly.json; original unpatched source", "PASS"),
    ("Live public text and 1x1 practice provider connection", "public-demo", "Teacher", "hosted-ai.json; hosted-pack-validation.json", "PASS"),
    ("Android ARM64 development-signed release APK build", "mobile-app", "All", "mobile-apk.txt (17.3 MiB)", "PASS"),
    ("Dependency advisory scan and compatible security patches", "all", "Operator", "maven-security-final.txt; dependency-osv.json; Boot 4 follow-up strict CI: zero matches", "PASS"),
    ("Evaluator case IDs, Boolean fields, labels and thresholds", "main", "Evaluation operator", "evaluator-retest.txt (14 tests)", "PASS"),
    ("Read-only workspace concurrency through 50 users", "main", "Teacher", "performance.json (910 requests)", "PASS"),
    ("Encrypted backup restore and existing signed report", "main", "Operator", "recovery-restore.json; recovery-after.txt", "PASS"),
    ("Representative consented writer-disjoint handwriting accuracy", "all", "Institution", "No approved real-writer dataset or thresholds", "BLOCKED"),
    ("Default Tesseract public real-handwriting OCR accuracy", "main", "Reviewer", "handwriting-public-benchmark.json; 53 cases / 46 writers; CER 88.19%", "FAIL"),
    ("Optional Orus benchmark reproducibility, not accuracy acceptance", "feature/local-bangla-ocr", "Reviewer", "orus-reproduction.json; 53 cases / 46 writers; CER 25.24%; WER 82.56%", "PASS"),
    ("Orus JPEG/PDF private worker and source geometry guards", "feature/local-bangla-ocr", "Marker", "orus-worker-local.json; test_reader.py; LocalReadingTest; WorkerClientContractTest", "PASS"),
    ("Dedicated Android release signing and missing-key guard", "mobile-app", "Release owner", "android-release-signing.json; direct build and guard checks", "PASS"),
    ("Boot 3 to 4 upgrade, new writes and rollback", "main", "Operator", "upgrade-rollback.json; originals/marks/old and new signatures", "PASS"),
    ("Production HTTPS, rollback and deployment acceptance", "all", "Operator", "No production deployment authorization; Compose unavailable locally", "BLOCKED"),
]


def main():
    lines = ["# Feature inventory", "", "Snapshot: 2026-12-12. A PASS applies only to the behavior named in the row, under the recorded synthetic test environment. It does not imply exhaustive coverage of the larger feature.", "",
             "Feature | Branch | Role | Test ID | Expected behavior | Actual behavior | Status | Evidence | Defect | Retest result", "--- | --- | --- | --- | --- | --- | --- | --- | --- | ---"]
    for i, (name, branch, role, evidence, status) in enumerate(FEATURES, 1):
        defect = "ENV-OCR-01" if status == "FAIL" else "BUG-001–004" if "Evaluator" in name else "—"
        actual = "Verified named behavior" if status == "PASS" else "See evidence and limitations"
        lines.append(f"{name} | {branch} | {role} | F{i:03} | {name} | {actual} | {status} | {evidence} | {defect} | {status}")
    lines += ["", f"Total inventoried behavior groups: {len(FEATURES)}. Granularity is behavior groups, not individual buttons or every acceptance permutation."]
    (QA / "FEATURE_INVENTORY.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    api = ["# API and page route test matrix", "", "Generated from controller annotations. This is a route inventory, not a claim that every request/role/body permutation executed. Security-filter-only `/login` and `/logout`, static resources, and worker-only routes are additional surfaces. See ROLE_PERMISSION_MATRIX.md.", "",
           "Branch | Method | Route | Controller | Complete positive/negative/role permutation coverage", "--- | --- | --- | --- | ---"]
    counts = {}
    for branch, root in BRANCHES.items():
        inventory = routes(root)
        counts[branch] = len(inventory)
        for method, route, controller in inventory:
            api.append(f"{branch} | {method} | `{route}` | {controller} | NOT TESTED exhaustively; suite-level evidence in TEST_EXECUTION_REPORT.md")
    api += ["", "Route counts: " + ", ".join(f"{branch}={count}" for branch, count in counts.items()), "",
            "Direct executed examples: stale version 409; marker approval 403; anonymous workspace 401; public institutional write 403; malformed upload 422; valid signed ZIP 200. Institutional cross-tenant/unassigned concealed 404 and stale approvals are covered by ProductAcceptanceTest. CSRF can return 403 before authentication for unsafe requests lacking a token. Existing exam validation uses 400; versioned validation uses 422. Do not infer one universal status for every invalid body."]
    (QA / "API_TEST_MATRIX.md").write_text("\n".join(api) + "\n", encoding="utf-8")
    print(f"Generated {len(FEATURES)} feature groups and route inventories: {counts}")


if __name__ == "__main__":
    main()
