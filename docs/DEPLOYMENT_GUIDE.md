# Deployment Guide

Use disposable local data for development and a fresh isolated replica set in CI. Keep the Render demo synthetic on its dedicated branch. My Workspace showed bangla-assessment-demo running 59a3171de93a373f3637893a224fe94bcb00ab19 during inspection. This candidate is not live.

For staging configure separate DNS, trusted TLS, secure cookies, trusted proxy forwarding, pilot MFA and institution accounts. Disable demo globally with ASSESSMENT_DISABLE_DEMO=true and both demo flags false. Authenticate MongoDB over TLS. Keep worker and storage off ingress. Deny unapproved egress. Verify backups, health, data volumes, index migration and trust anchors before traffic. Pin audited images by digest. Test login, review, exports and rollback after every update. Require operator and examination authority sign-off for production. Local Compose alone is unsuitable.
