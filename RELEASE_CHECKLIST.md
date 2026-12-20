# Noctra release checks

This branch is under development. The A001 uses API 36. The debug app and test runner have independent package identities from the release app. No Google authorization, Health Connect records, personal notifications or usage history were requested from the phone for these tests.

## Reproducible checks

Run from the project root with a configured Android SDK and JDK.

```powershell
.\gradlew.bat assembleDebug assembleDebugAndroidTest testDebugUnitTest lintDebug
adb devices -l
.\scripts\Test-Device.ps1 -Serial SERIAL -Model A001
```

The script verifies the model before installing the two test packages. The phone must be unlocked for foreground UI testing. Do not grant personal permissions to automated tests. Inspect the test report for skipped tests before treating the result as coverage. Device tests exercise UI navigation and database operations. They cannot validate physiological sleep or prove background reliability.

## Remaining engineering

- Expand onboarding into individual goal, schedule, tracking, appearance and optional service steps. Make long settings sections easier to navigate. Check typography at 200% scaling, TalkBack labels, foldables, landscape, themes and reduced motion.
- Improve coverage accounting for missing or revoked signals, notification reconnects and duplicate usage observations. Add confidence calibration, estimates for unfinished windows, local correction statistics, optional low-power movement evidence and further tests of gaps and interruptions.
- Finish explicit interval and summary persistence, app labels, device-specific tracking diagnostics, notification exclusion controls, history metrics, additional analytics, and migration coverage. The current Room schema uses sessions, observations and journal entries. Several derived metrics are computed when displayed.
- Separate presentation state from storage and services. This build uses a single Gradle app module, application-scoped dependencies and preferences. The specified full MVVM, Hilt and DataStore migration remains open.
- Test and harden cancellation, restore recovery, Drive pagination and larger files. Add precise export date bounds, a visible local recovery flow, more granular privacy controls and additional archive validation.
- Check audio transitions, notification controls and timers with Bluetooth changes, other players, incoming calls and interruptions. The sound generator uses native AudioTrack with synthesized textures.

## Device and external acceptance

- Test first install, upgrade, process loss, shutdown, restart, time changes, revoked permissions and battery restrictions on multiple manufacturers. Test active notifications, tile and widget states while locked. Check at least one older supported Android version.
- Compare paired, consented diary and estimate records across normal nights, outliers, shift work, travel and naps. Report median absolute boundary errors, false sessions, missed sessions and observed coverage. Track overnight battery consumption. Publish no accuracy claim beforehand.
- Verify device credential fallback and biometric cancellation. Confirm journal content is hidden after app switching, screen locking, rotation and process recreation.
- Validate Health Connect import, export, duplicate prevention and revocation with test data. Complete the Play Health apps declaration.
- Verify Google authorization, expiration and switching with test accounts, Wi-Fi restrictions, interrupted uploads, protected recovery on a second device, and retention with existing manual copies. Never use a personal backup for destructive testing.
- Review the privacy policy, permissions, Data safety form and release signing certificate. Build the signed release bundle with a private upload key outside the repository. Exercise an internal track upgrade before production.
