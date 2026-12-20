# Noctra

Understand your nights.

Native Android development build for Android 10 and later. Release package `dev.noctra`. Debug builds install separately as `dev.noctra.sandbox` and display as Noctra Lab. This project is in development. Do not use the estimates for medical decisions or rely on this as your only copy of a journal.

## Build and install

Open the folder containing settings.gradle.kts in Android Studio. Use a Gradle JDK of 21. Install Android API 36, Build Tools 35.0.0 and Platform Tools in SDK Manager. Let Android Studio set local.properties or set ANDROID_HOME. Dependency downloads require network access on first build.

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
adb devices -l
adb -s SERIAL install -r app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat assembleDebugAndroidTest
.\scripts\Test-Device.ps1 -Serial SERIAL -Model MODEL
```

Use Android Studio's Generate Signed Bundle or APK for release. Generate a private upload key outside this repository, securely back it up, and use Play App Signing. Register the Play app signing certificate separately for Google identity. Verify release upgrades with the same signing identity. Review the Health Connect declaration, data safety disclosures, privacy policy and foreground media service declaration before distribution.

## Optional Google setup

1. Create or select a Google Cloud project and enable Google Drive API. Configure Google Auth Platform branding, support email, audience and test users. Configure identity scopes and https://www.googleapis.com/auth/drive.appdata only for Drive.
2. Run `gradlew signingReport`. In that project register an Android OAuth client for dev.noctra and the debug SHA-1. Register a separate dev.noctra.sandbox Android client for the debug certificate. Register each release signing SHA-1 for the same package.
3. Create a Web application OAuth client in that project. Put its public client ID in the developer's user-level .gradle/gradle.properties as `NOCTRA_WEB_CLIENT_ID=...apps.googleusercontent.com`. Never include a client secret. Rebuild. Without the property the connection control is unavailable.
4. Use a device with Google Play services. Open Settings and connect a test account. Supply a passphrase of at least 12 characters. Choose journal and activity inclusion explicitly. Upload, disconnect, reconnect on a second device and preview the backup before merging. Check counts and repeat to verify idempotence. Disconnect drops the in-memory authorization. Revoke the grant in Google Account permissions if desired.
5. The private appDataFolder is hidden from normal Drive browsing. Delete individual files from the connected backup list. The listing currently covers up to 100 files. Daily uploads require a separate opt-in. A device-local Android Keystore AES key wraps the passphrase and account configuration. DailyWorker uses WorkManager with exponential backoff. Unmetered mode can include Ethernet or other unmetered connections. Reauthorization requires reopening the app. Retention applies only to scheduled copies from the same configuration and only within the returned file listing. Disconnect cancels future scheduled work. It cannot recall an upload already in flight.

## Storage and permissions

Room stores session windows, observations and journal entries in private app storage. Android automatic backup is disabled. Options use private SharedPreferences. Calendar grouping uses the recorded wake date in the session zone. Clock labels generally use the current device zone. Events store epoch milliseconds and a zone identifier. For retrospective usage events Android only supplies the timestamp, so the recorded zone reflects collection time.

Usage access allows the app to read screen transitions and package usage. Notification listener access is separate. The listener records package and post time and ignores ongoing notifications. It does not read message bodies. Posting permission enables chronometer and session controls. The media foreground service plays synthesized sound with the display off. Health Connect permissions are requested independently on import and confirmed export. Internet access is used for voluntary Google operations. File operations use the Android picker.

Raw event retention defaults to 30 days. Clearing app storage in Android settings deletes local data including the pre-restore snapshot. This does not delete files saved through the picker, Health Connect copies or Google Drive data. Exports to CSV and JSON are plaintext. Encrypted archives use a random 16-byte salt, PBKDF2-HMAC-SHA256 with 600000 iterations, a 12-byte nonce and AES-256-GCM over gzip JSON v2. Legacy v1 imports default notes and vividness to empty and unset. Lost passphrases cannot be recovered. Merge keeps local IDs, creates an encrypted snapshot in private storage and writes in a transaction. Use trusted files only. Processing currently buffers whole archives in memory. Both compressed and decoded files are limited to 24 MiB. Automatic backups do not include preferences, the Keystore key or OAuth tokens.

App lock uses Android's biometric prompt with a device credential fallback. It protects the app interface and disables screenshots. A separate encrypted database is not provided. Launcher controls and notifications can still be visible outside the app. Dictation invokes the installed speech provider only after confirmation. The provider may process audio online.

## Architecture and evidence

Engine.kt contains a deterministic Kotlin replay engine. Store.kt combines Room, application lifecycle receivers, UsageStats and a 30-minute periodic WorkManager review. Tracking.kt handles manual sessions, notifications and the Quick Settings tile. Widget.kt provides launcher controls. Main.kt and Screens.kt render the five tabs. Stats.kt contains the schedule and score. Sounds.kt generates audio and breathing guidance. Health.kt, Backup.kt and Drive.kt handle interchange.

The active row has a unique occupied slot. Ended sessions use SQL NULL in that column. Manual start and end times survive process loss. Estimates, confirmation times and corrections are separate. An off boundary followed by sufficient inactivity in the configured window can open a candidate. An unlock or interaction begins a possible check. With version 2 enabled, foreground activity following an unlock also counts as interaction. Three or more confirmed weekday or weekend nights can extend the default detection window near a typical bedtime. Optional afternoon nap estimation additionally requires a recent interaction, a lock and a quiet ringer. Another interaction at least the wake threshold later without an intervening off event completes the candidate at the first interaction. A gap clears the candidate. This conservative rule misses some real mornings. Screen activation alone cannot end a session. Quiet time can also indicate an unattended phone. Evidence points are heuristic. The model is unvalidated. The habit score is independent of notification counts.

Android can delay review and stop processes. Usage history may be unavailable, and the listener cannot recover notifications missed while disconnected. Reopen after force-stop. Background tracking does not run a permanent foreground service. No guarantee of continuous observation is possible.

## Verification

Run `gradlew testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug`. The PowerShell helper above checks the model and package before installation. The session lifecycle test requires an empty sandbox and creates a brief recorded window. Settings navigation tests require completed onboarding. Run tests in a dedicated debug installation. The migration test uses a disposable database created from the exported v1 schema. The device key test uses a temporary alias and fictitious local configuration without a network call.

## Release gates

Run the JVM tests, then exercise permission denial and revocation, reboot, process death, force-stop, long sessions, overnight battery use, duplicate events, screen readers and font scaling on multiple manufacturers. Verify restore with corrupted files, a wrong passphrase and two accounts. Compare estimated boundaries against a consented diary before making accuracy claims. This version has no validated detection results, production migration history or device compatibility certification.
