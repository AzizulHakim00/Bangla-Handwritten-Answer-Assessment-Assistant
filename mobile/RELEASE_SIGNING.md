# Android release signing

Release builds require a complete owner-controlled `android/keystore/key.properties` and matching keystore. These files are ignored by Git. The properties are `storeFile` (relative to `android/`), `storePassword`, `keyAlias` and `keyPassword`. Keep the directory private, recoverable and outside uploaded CI artifacts. Do not rotate or regenerate an existing identity without a distribution/key-recovery plan.

`flutter build apk --release --target-platform android-arm64` uses the configured production signing identity. A missing configuration fails a release task; it no longer silently substitutes the Android debug identity. For disposable QA builds only, `P33_QA_DEBUG_SIGNING=true` explicitly enables debug signing, as used by the non-distribution CI job. The CI artifact is not a store release.

For this audit, a dedicated RSA-4096 PKCS12 upload identity was created locally with owner/SYSTEM-only access; no institution or Apple identity was invented. `qa/PRODUCTION_FOLLOWUP.md` in the main audit PR records its public certificate and verification evidence. Transfer private material through the owner's approved secret storage and test recovery before distribution. Do not put it in releases or PRs.

Verify the final APK with Android Build Tools: `apksigner verify --verbose --print-certs <release.apk>`. Match its SHA-256 certificate to the approved identity. Keep the final APK hash with the release record. Play App Signing enrollment, app-store approval and physical-device acceptance are separate steps.

iOS unsigned CI/simulator success does not provide an Apple distribution certificate or provisioning profile. An owner-controlled Apple Developer team is still required; none was available during this audit.
