# Mobile QA report

Follow-up: [PRODUCTION_FOLLOWUP.md](PRODUCTION_FOLLOWUP.md) records the newer framework migration, actual handwriting findings, Android signing and upgrade/rollback evidence. The earlier run details below are historical.

Source: mobile-app `f5cf2b81f5eb3f0537175ca53b9ff7753750f4cd`; QA PR [#5](https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant/pull/5). Flutter 3.50.1, Dart 3.14.0, Java 21, Android SDK 36, NDK 28.2.13676358. Source native runners and API client were inspected; physical devices were not connected.

Check | Status | Evidence / scope
--- | --- | ---
`flutter pub get` | PASS | mobile-pub-short.txt; dependencies resolved
`flutter analyze` | PASS | mobile-analysis-final.txt; no issues
`flutter test` | PASS | mobile-tests-final.txt; 12 tests including misleading origins, exact marks and 360/440/768 responsive login widgets
`flutter build apk --release --target-platform android-arm64` | PASS | mobile-apk.txt; 18,099,960-byte APK, approximately 17.3 MiB
Mobile Java backend full native/MongoDB regression | PASS | mobile-maven-final.txt; 79/79, no skips
Client complete lifecycle against newer main backend | PASS | mobile-main-compatibility-retest.txt
Client complete lifecycle against mobile backend | PASS | mobile-own-compatibility.txt
Android CI analysis/test/build and live API | PASS on final code | CI_RESULTS.md; original environment-isolation failure retained
iOS hardware build/simulator | PASS in CI | iOS hardware build, simulator build, install/launch and screenshot succeeded after retry; no physical-device claim
Native camera capture, file import/cancel, export and bundle verification | PASS on isolated emulator | Android native journey below; permission denial and physical devices not tested
Physical Android/iPhone workflows | BLOCKED | No attached devices; build success is not device testing
Institution-ready signing | BLOCKED | `android/app/build.gradle.kts` intentionally uses development/debug release signing; no institution key/team supplied

The API verifier creates synthetic exams, publishes revised signed rubrics, uploads a three-page out-of-order PDF, runs OCR, saves exact criterion marks, returns/revises/submits/approves, exports and verifies signed bundles, upholds an appeal and reads the audit log. It now derives reviewer emails from actual authenticated users, supporting both school.local and demo.local. The verifier cannot validate native camera/file-picker/back-navigation behavior.

Windows SDK download initially exceeded path limits. Git long-path checkout and a shorter temporary Flutter SDK resolved tooling failures; they are not product defects. Flutter added an iOS generated-directory analyzer exclusion; application/test/tool Dart sources remain analyzed. APK output is retained locally in the mobile clone under `mobile/build/app/outputs/flutter-apk/app-release.apk`. It is a QA development-signed artifact and was not distributed as a production release.

Simulator startup screenshot, visually inspected (sign-in and HTTPS server setup):

![iPhone simulator startup](evidence/iphone-simulator.png)

Android QA APK SHA-256: `c3c2f19749e50571ffb0f24957814ca7d0649678c8286ae6b16e27b5ee96e2bc`.

## Native Android execution, 2026-12-12

PASS within the following synthetic scope: fresh API 36 Google APIs x86_64 emulator, ARM64 release APK through Android ARM translation, 1080Ã—2424, isolated `p33_android_native` database and localhost backend. Existing user AVDs were untouched. The development-signed APK is not a physical ARM device release test.

Teacher signed in, viewed exams/results, cancelled the native file picker, captured the emulator's synthetic camera scene, imported a Bengali PNG through the system picker and uploaded/assigned both originals. Marker opened/expanded the Bengali original and ran OCR; uncertain answer grouping visibly requested manual review. Two unrelated-rubric answers were explicitly reviewed by the human tester with zero marks and explanatory remarks, saved/reloaded, submitted and approved using a separate Moderator login. Zero was a deliberate synthetic manual mark, not an OCR/AI recommendation or an academic accuracy result. Existing fixture marks remained 13.75/20.

The native export picker saved a signed ZIP; the native verifier reimported it and returned **VALID â€” Valid signature and current revision**. Brief disconnection/reconnection retained saved scores. Large text at font scale 1.3, landscape, background/resume and sign-out were exercised. Camera permission denial, exhaustive interruption/accessibility and physical-device behavior remain NOT TESTED. iOS CI verifies build/install/startup only; it does not prove the three-role native workflow on iPhone.

`evidence/android-ui-actions.txt` retains successful actions and driver mistakes: cold-start polling, keyboard/back semantics, a scroll gesture typing into an unsaved field, and an offscreen assertion. Corrected actions passed; these are not reported as application regressions. Leaving the unsaved edit discarded it; previously saved draft marks reloaded correctly. Test backend/database/emulator were stopped after evidence capture; see `evidence/cleanup.json`.

![Android trusted bundle verification](evidence/android-verified.png)

## Dedicated Android release signing

A new owner-local RSA-4096 PKCS12 upload identity signed a direct Flutter ARM64 release build. Certificate and APK verification passed. Missing-key release configuration fails; disposable debug signing requires explicit P33_QA_DEBUG_SIGNING=true. Public certificate/hash evidence: evidence/android-release-signing.json and .txt. Private keystore/passwords are ignored and owner/SYSTEM protected, never uploaded. The signed APK is retained locally at the path in that evidence. Key custody/distribution acceptance and Apple signing remain separate; the user reports no physical device or Apple identity. This supersedes the earlier debug-signed artifact limitation for the new local artifact.
