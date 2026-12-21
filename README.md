# Noctra

**A private sleep diary for Android.** Track a night or nap, compare your week and save what you remember about a dream. Your diary starts empty and works without an account.

[Explore the live showcase](https://pranawkhandelwal.github.io/Noctra/) · [Screenshots](docs/screens/README.md) · [Release checks](RELEASE_CHECKLIST.md)

Open docs/index.html in a browser after cloning. The site uses plain HTML, CSS and JavaScript with local images.

Native Android development build for Android 10 and later. Release package `dev.noctra`. Debug builds install separately as `dev.noctra.sandbox` and display as Noctra Lab. This project is in development. Do not use the estimates for medical decisions or rely on this as your only copy of a journal.

[See all A001 screenshots](docs/screens/README.md). Values below come from a temporary test diary.

<p>
  <img src="docs/screens/today.png" width="30%" alt="Home with sleep progress and tonight's plan">
  <img src="docs/screens/insights.png" width="30%" alt="Weekly sleep trends">
  <img src="docs/screens/settings.png" width="30%" alt="Grouped settings">
</p>

## Find your way around

- **Home** shows the latest night, goal progress and tonight’s plan. Tap the sleep card for a morning report, or use Start sleep and Nap to begin tracking.
- **Insights** opens on Trends. Choose a period and tap a bar to inspect the recorded hours. Calendar groups sessions by wake date. History lets you search dates and tracking sources.
- **Sleep** brings together the sleep goal, nap timer, routine and tracking controls. An active session has pause, resume and finish actions.
- **Relax** separates the sound mixer from guided breathing. Open Saved mixes to create or edit a preset.
- **Journal** starts with saved entries or a writing prompt. To link an entry to a specific night, open its report and tap Dream journal.
- **Settings** is the gear in the header. Open Sleep tracking for permissions and detection rules. Open Backup and export for local files.

## Build and install

Fork [Noctra](https://github.com/PranawKhandelwal/Noctra), clone your fork and open the folder containing settings.gradle.kts in Android Studio. Use a Gradle JDK of 21. Install Android API 36, Build Tools 35.0.0 and Platform Tools in SDK Manager. Let Android Studio set local.properties or set ANDROID_HOME. Dependency downloads require network access on first build.

Select the app module and run the debug variant on an Android 10+ emulator or test phone. No server, environment file, cloud credentials or manual SQL setup is needed. Room creates night.db with sessions, observations and journal entries. Store.kt registers the version 1 to 2 migration. Exported schemas are in [app/schemas](app/schemas).

On macOS or Linux run `./gradlew testDebugUnitTest assembleDebug`. On Windows use the commands below. Replace SERIAL and MODEL with the intended test device values from adb. The last two commands are for instrumentation only.

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
adb devices -l
adb -s SERIAL install -r app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat assembleDebugAndroidTest
.\scripts\Test-Device.ps1 -Serial SERIAL -Model MODEL
```

Use Android Studio's Generate Signed Bundle or APK for release. Generate a private upload key outside this repository, securely back it up, and use Play App Signing. Verify release upgrades with the same signing identity. Review the Health Connect declaration, data safety disclosures, privacy policy and foreground media service declaration before distribution.

## Local backup

Open Settings and select Backup and export. Choose optional journal and activity inclusion, enter at least 12 characters and select Encrypted backup. Save to device storage. Keep your passphrase in a safe place. To restore, enter the same passphrase, choose Preview restore and verify the record counts before merging. Existing record IDs win. The app has no account requirement, network permission or online backup service.

## Storage and permissions

Room stores session windows, observations and journal entries in private app storage. Android automatic backup is disabled. Options use private SharedPreferences. Calendar grouping uses the recorded wake date in the session zone. Clock labels generally use the current device zone. Events store epoch milliseconds and a zone identifier. For retrospective usage events Android only supplies the timestamp, so the recorded zone reflects collection time.

Usage access allows the app to read screen transitions and package usage. Notification listener access is separate. The listener records package and post time and ignores ongoing notifications. It does not read message bodies. Posting permission enables chronometer and session controls. The media foreground service plays synthesized sound with the display off. Health Connect permissions are requested independently on import and confirmed export. File operations request local-only storage through the Android picker.

Raw event retention defaults to 30 days. Clearing app storage in Android settings deletes local data including the pre-restore snapshot. This does not delete files saved through the picker, or Health Connect copies. Exports to CSV and JSON are plaintext. Encrypted archives use a random 16-byte salt, PBKDF2-HMAC-SHA256 with 600000 iterations, a 12-byte nonce and AES-256-GCM over gzip JSON v2. Legacy v1 imports default notes and vividness to empty and unset. Lost passphrases cannot be recovered. Merge keeps local IDs, creates an encrypted snapshot in private storage and writes in a transaction. Use trusted files only. Processing currently buffers whole archives in memory. Both compressed and decoded files are limited to 24 MiB. Manual backups exclude app preferences.

App lock uses Android's biometric prompt with a device credential fallback. It protects the app interface and disables screenshots. A separate encrypted database is not provided. Launcher controls and notifications can still be visible outside the app. Dictation invokes the installed speech provider only after confirmation. The provider may process audio online.

## Architecture and evidence

Engine.kt contains a deterministic Kotlin replay engine. Store.kt combines Room, application lifecycle receivers, UsageStats and a 30-minute periodic WorkManager review. Tracking.kt handles manual sessions, notifications and the Quick Settings tile. Widget.kt provides launcher controls. Main.kt and Screens.kt render the five tabs. Stats.kt contains the schedule and score. Sounds.kt generates audio and breathing guidance. Health.kt and Backup.kt handle interchange.

The active row has a unique occupied slot. Ended sessions use SQL NULL in that column. Manual start and end times survive process loss. Estimates, confirmation times and corrections are separate. An off boundary followed by sufficient inactivity in the configured window can open a candidate. An unlock or interaction begins a possible check. With version 2 enabled, foreground activity following an unlock also counts as interaction. Three or more confirmed weekday or weekend nights can extend the default detection window near a typical bedtime. Optional afternoon nap estimation additionally requires a recent interaction, a lock and a quiet ringer. Another interaction at least the wake threshold later without an intervening off event completes the candidate at the first interaction. A gap clears the candidate. This conservative rule misses some real mornings. Screen activation alone cannot end a session. Quiet time can also indicate an unattended phone. Evidence points are heuristic. The model is unvalidated. The habit score is independent of notification counts.

Android can delay review and stop processes. Usage history may be unavailable, and the listener cannot recover notifications missed while disconnected. Reopen after force-stop. Background tracking does not run a permanent foreground service. No guarantee of continuous observation is possible.

## Verification

Run `gradlew testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug`. The PowerShell helper above checks the model and package before installation. The instrumentation runner uses an in-memory Room database and separate test preferences. It runs onboarding before the first UI test. Run tests in a dedicated debug installation. The migration test uses a disposable database created from the exported v1 schema. The file round-trip test uses disposable local data.

## Release gates

Run the JVM tests, then exercise permission denial and revocation, reboot, process death, force-stop, long sessions, overnight battery use, duplicate events, screen readers and font scaling on multiple manufacturers. Verify restore with corrupted files, a wrong passphrase and a second device. Compare estimated boundaries against a consented diary before making accuracy claims. This version has no validated detection results, production migration history or device compatibility certification.

## Contributing

Create a branch in your fork, make a focused change and run the verification tasks above. Include tests for changed behavior and migration tests for schema changes. Open a pull request against main with results and any remaining limitations. Use synthetic diaries in screenshots and keep local settings and keys out of Git.

## License

No license file is included.
