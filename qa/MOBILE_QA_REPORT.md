# Mobile QA report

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
Android CI analysis/test/build | PASS on first QA code commit | CI_RESULTS.md; live-API job initially failed environment isolation and is separately corrected
iOS hardware build/simulator | BLOCKED/PENDING CI | No local macOS/Xcode; initial macos-26 job acquired no runner and was cancelled with zero steps; retry requested
Camera/files permission denial/cancellation on actual device | NOT TESTED | Source inspected; no device/emulator execution evidence
Physical Android/iPhone workflows | BLOCKED | No attached devices; build success is not device testing
Institution-ready signing | BLOCKED | `android/app/build.gradle.kts` intentionally uses development/debug release signing; no institution key/team supplied

The API verifier creates synthetic exams, publishes revised signed rubrics, uploads a three-page out-of-order PDF, runs OCR, saves exact criterion marks, returns/revises/submits/approves, exports and verifies signed bundles, upholds an appeal and reads the audit log. It now derives reviewer emails from actual authenticated users, supporting both school.local and demo.local. The verifier cannot validate native camera/file-picker/back-navigation behavior.

Windows SDK download initially exceeded path limits. Git long-path checkout and a shorter temporary Flutter SDK resolved tooling failures; they are not product defects. Flutter added an iOS generated-directory analyzer exclusion; application/test/tool Dart sources remain analyzed. APK output is retained locally in the mobile clone under `mobile/build/app/outputs/flutter-apk/app-release.apk`. It is a QA development-signed artifact and was not distributed as a production release.
