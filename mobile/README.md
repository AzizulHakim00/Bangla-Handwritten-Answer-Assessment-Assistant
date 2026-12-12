# Bangla Assessment mobile

This Flutter app connects to the Spring Boot assessment server. It uses the same school accounts, assignments, MongoDB records, Bengali OCR, and signed result bundles as the web workspace.

| Role | Mobile workflows |
| --- | --- |
| Teacher | Create and edit exams, publish signed rubrics, upload or photograph scripts, assign reviewers, open appeals, export results, and inspect the audit log |
| Marker | Open assigned scripts, view pages and regions, run automatic or region OCR, confirm Bangla transcription, save scores and linked evidence, and submit for moderation |
| Moderator | Inspect submitted marks, return a revision, approve final marks, decide appeals, and export or verify signed results |

## Run on a Windows PC and Android phone

1. Start the existing local Docker stack in the repository root. Confirm its sign-in page opens at [http://localhost:8085/login](http://localhost:8085/login).
2. Run `powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\update-local.ps1 -EnableDemo` from the repository root. The updater saves the shared demo settings and checks that all three role buttons are available.
3. Enable USB debugging on the phone, connect it to the PC, and accept the phone's USB debugging prompt.
4. Run these commands from PowerShell. They use Android SDK Platform-Tools and an APK in Downloads.

```powershell
adb devices
adb reverse tcp:8085 tcp:8085
adb install -r "$HOME\Downloads\Bangla-Assessment-Android.apk"
```

5. Open **Bangla Assessment** and choose a demo role. The local address is `http://127.0.0.1:8085`. Keep the PC server running and the USB connection active. Each role uses the same records in the local backend.

For a deployed school server, expand **Server connection**, enter its HTTPS origin, and use your school credentials. Open **Use authenticator code** when your account requires it. The capture and file paths use the device camera and Android file picker. Exports are saved to the location you choose.

## Use an iPhone with your Windows server

Use Safari on the iPhone over private HTTPS. This route uses your current application and school accounts.

1. Install [Tailscale on Windows](https://tailscale.com/docs/install/windows) and [Tailscale on iPhone](https://tailscale.com/docs/install/ios). Connect both to the same Tailscale network.
2. Start your existing Docker stack and open PowerShell in the project folder. For the default port 8085, run:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\update-local.ps1 -EnableDemo
if ($LASTEXITCODE -ne 0) { throw 'The assessment server could not restart.' }
tailscale serve --bg http://127.0.0.1:8085
```

   Run the last command with `& "$env:ProgramFiles\Tailscale\tailscale.exe"` in place of `tailscale` if PowerShell cannot find it. Approve HTTPS for your Tailscale network if Serve prompts you. Serve prints the private HTTPS address.

3. On your iPhone, open that address in Safari. Choose a demo role below **Sign In** to use the shared test workspace, or enter your school email and configured server password to open the school workspace. For the default local accounts, use `teacher@school.local`, `marker@school.local`, or `moderator@school.local` and the corresponding password in your Windows `.env`.
4. In Safari, use **Share → Add to Home Screen → Open as Web App → Add**. Keep Docker and Tailscale running on Windows. Sign in from the Home Screen shortcut when prompted.

The updater saves demo settings and rebuilds the application using the existing Docker volumes. Demo sign-in works on both localhost HTTP and private HTTPS. Demo sign-ins use a separate workspace for sample data. HTTPS school sign-ins still use the existing passwords. To return to the usual local setup, stop the HTTPS route with `tailscale serve --https=443 off`, open a new PowerShell window, and start the existing stack with its normal settings.

## Build and sign the native iPhone app

The same Flutter client includes an iOS runner with Files import, camera capture, and Save to Files. Open `ios/Runner.xcworkspace` in Xcode on a Mac and select your signing team and connected iPhone. A free Apple account can install a development build on your device. TestFlight requires an Apple Developer Program team.

The GitHub iPhone workflow builds for iPhone hardware without signing and launches a simulator build on an iPhone 16 Pro Max. Set your server's HTTPS address in **Server connection** when running on your phone.

## Build and verify on Android

Use [Flutter 3.50.1](https://github.com/flutter/flutter/tree/3.50.1) with Android SDK 36 and Java 21. Run from this directory.

```sh
flutter pub get
flutter analyze
flutter test
flutter build apk --release --target-platform android-arm64
```

The APK is generated at `build/app/outputs/flutter-apk/app-release.apk`. This repository's APK is signed with a development key and targets 64-bit ARM Android phones. An institutional or store release needs its own signing key.

Run `dart run tool/verify_backend.dart` against a **fresh local demo stack** to exercise exam and rubric updates, exam-specific upload, three-page OCR, draft scores, moderator return and approval, exports, appeal resolution, and audit events. The test creates synthetic records. Add a localhost URL argument when using a different port.

The client shares the purple assessment theme and role illustrations with the web workspace. Sign-in and assessment pages adapt to phone and tablet widths, support larger system text, and respect the device Reduce Motion setting.
