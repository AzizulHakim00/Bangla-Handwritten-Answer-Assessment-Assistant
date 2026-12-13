# Final Security Audit

Defensive review organized around [OWASP ASVS](https://owasp.org/www-project-application-security-verification-standard/). No certification. Synthetic testing only.

| Boundary and threat | Countermeasure and evidence | Residual risk |
|---|---|---|
| Session and demo access | SecurityConfig, LocalDemoLoginTest, IsolatedDemoLoginTest, PilotMfaTest | Switch is session-local. Operator disable and session termination required for global lockdown. |
| Cross-tenant marking and exports | AccessScope, ProductAcceptanceTest, DocumentToolsTest | Verify full institutional membership and revocation lifecycle |
| Identity in pages | DocumentService masked renders and restricted raw access, ReleaseBoundaryTest | Header only. Previously stored OCR, irregular identities and original access require separate review |
| Parser and worker | Restricted document worker and catalog checks | Host isolation, resource exhaustion, quarantine and deletion need commissioning |
| Fabricated evidence | AiAssessmentTest and NegativeEvidenceTest, moderator separation | Rule coverage is incomplete. Hosted processing blocked pending consent |
| Stored data and reports | PrivateDataTest, ArtifactSignerTest, synthetic restore | Production custody, revocation recovery and retention unresolved |
| Supply chain | CI security scan and model hash pins | Review built image, notices, dependency changes and external terms before release |

Treat any credentials previously shared in chat as exposed. Revoke and replace outside the repository. Do not put them in examples, logs or CI evidence. Full denial-of-service resilience, formal ASVS coverage and institutional operations remain unverified.
