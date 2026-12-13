# Role permission matrix

Snapshot: 2026-12-11. Derived from `SecurityConfig`, `AccessScope`, controller checks and executed suites. This is the intended/source-observed contract; the full Cartesian product of every route, account state and tenant has NOT TESTED coverage. `API_TEST_MATRIX.md` lists controller routes.

Surface | Anonymous | Teacher | Marker | Moderator | Additional resource restriction | Evidence
--- | --- | --- | --- | --- | --- | ---
Login, static CSS/JS/images | Allow | Allow | Allow | Allow | CSRF on login POST | LoginTest; both browser suites
Public dataset/samples | Allow in public branch | Allow | Allow | Allow | Synthetic assets only | PublicDemoTest; dedicated browsers
Workspace/CSRF/profile | API 401; page redirect | Allow | Allow | Allow | Tenant scoped; reviewer view filters scripts/jobs/exams | ProductAcceptanceTest; browser role logins
Create/edit exam, publish rubric, upload, assign, bind | Deny | Allow | Deny | Deny | Published rubric and expected version; active reviewer in same tenant | ProductAcceptanceTest; institutional browsers
Original, document info/pages | Deny | Tenant access | Assigned only | Assigned only | Unknown/inaccessible script concealed as 404 | ProductAcceptanceTest; DocumentToolsTest
Save regions | Deny | Tenant access | Assigned only | Deny | Before review/finalization restrictions apply | Controller/AccessScope inspected; negative permutations NOT TESTED exhaustively
OCR/suggestion/jobs/review | Deny | Deny | Assigned only | Deny | Active marker, valid rubric/version/state; jobs recheck requester | AssessmentApiTest; DocumentToolsTest; ProductAcceptanceTest
Approve/return/versioned reviews | Deny | Deny | Deny | Assigned only | Independent reviewer; cannot approve own marking; stale version 409 | ProductAcceptanceTest; institutional/public browsers
Open appeal | Deny | Allow | Deny | Allow | Previously approved record; state/version checks | ProductAcceptanceTest; institutional browsers
Resolve appeal | Deny | Deny | Deny | Assigned only | Reason required; retain/supersede approval according to decision | ProductAcceptanceTest; institutional browsers
CSV/PDF/signed ZIP/reports | Deny | Allow | Deny | Assigned scope | Tenant and exam selection; ZIP requires signed approvals | ProductAcceptanceTest; institutional browsers
Audit log | Deny | Allow | Deny | Deny | Teacher tenant; validated offset/limit | ProductAcceptanceTest; institutional browsers
Assistant | Deny | Allow | Allow | Allow | Read-only advice; role/tenant context; provider calls opt-in | WorkspaceAssistantTest
Practice packs/download | Deny | Public branch only | Deny | Deny | Owner user + tenant + browser session; bounded downloads | Public WorkspaceAssistantTest
Public institutional mutations | Deny | Deny | Deny | Deny | Public allowlist permits sample review, versioned moderation, assistant only | PublicDemoTest; dedicated browsers
Worker validate/page/OCR | No bearer: 403 | Not a browser API | Not a browser API | Not a browser API | Private network and constant-time bearer comparison | DocumentWorkerServer inspected; DocumentToolsTest

Disabled accounts are rejected at login; queued work rechecks active membership. Configurable institutional tenants cannot use the reserved demo namespace. Separate-session public marks and logout reset were directly tested; actual 15-minute expiry, all stale-tab interleavings and multi-instance demo budgets remain NOT TESTED.

Unsafe unauthenticated requests without a CSRF token may return 403 before the API 401 handler. Form login uses redirects. Avoid describing these as inconsistent without checking the request's authentication and CSRF state.
