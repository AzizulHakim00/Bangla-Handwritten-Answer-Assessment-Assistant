# Bangla Assessment for Android

This Flutter app connects to the Spring Boot assessment server. It uses the same school accounts, assignments, MongoDB records, Bengali OCR, and signed result bundles as the web workspace.

| Role | Mobile workflows |
| --- | --- |
| Teacher | Create and edit exams, publish signed rubrics, upload or photograph scripts, assign reviewers, open appeals, export results, and inspect the audit log |
| Marker | Open assigned scripts, view pages and regions, run automatic or region OCR, confirm Bangla transcription, save scores and linked evidence, and submit for moderation |
| Moderator | Inspect submitted marks, return a revision, approve final marks, decide appeals, and export or verify signed results |

## Run on a Windows PC and Android phone

1. Start the existing local Docker stack in the repository root. Confirm its sign-in page opens at [http://localhost:8085/login](http://localhost:8085/login).
2. For a local demo, enable `ASSESSMENT_LOCAL_DEMO=true` in the server's `.env` and apply the change with the existing updater. This exposes the three demo roles on the loopback development connection.
3. Enable USB debugging on the phone, connect it to the PC, and accept the phone's USB debugging prompt.
4. Run these commands from PowerShell. They use Android SDK Platform-Tools and an APK in Downloads.

```powershell
adb devices
adb reverse tcp:8085 tcp:8085
adb install -r "$HOME\Downloads\Bangla-Assessment-Android.apk"
```

5. Open **Bangla Assessment** and choose a demo role. The local address is `http://127.0.0.1:8085`. Keep the PC server running and the USB connection active. Each role uses the same records in the local backend.

For a deployed school server, expand **Server connection**, enter its HTTPS origin, and use your school credentials. Open **Use authenticator code** when your account requires it. The capture and file paths use the device camera and Android file picker. Exports are saved to the location you choose.

## Build and verify

Use [Flutter 3.50.1](https://github.com/flutter/flutter/tree/3.50.1) with Android SDK 36 and Java 21. Run from this directory.

```sh
flutter pub get
flutter analyze
flutter test
flutter build apk --release --target-platform android-arm64
```

The APK is generated at `build/app/outputs/flutter-apk/app-release.apk`. This repository's APK is signed with a development key and targets 64-bit ARM Android phones. An institutional or store release needs its own signing key.

Run `dart run tool/verify_backend.dart` against a **fresh local demo stack** to exercise exam and rubric updates, exam-specific upload, three-page OCR, draft scores, moderator return and approval, exports, appeal resolution, and audit events. The test creates synthetic records. Add a localhost URL argument when using a different port.
