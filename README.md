# עד מתי?

Standalone offline deadline tracker. Native Kotlin, Material 3 Views, Hebrew RTL, Android 8.0+ (API 26). No backend, accounts, analytics, internet permission or automatic cloud backup.

## Build and install

Use JDK 17, Android SDK platform 35, build tools 35.0.0 and platform tools. Set ANDROID_HOME to the SDK path. First build downloads pinned dependencies and Robolectric images. Gradle 8.10.2 wrapper, AGP 8.8.2 and Kotlin 2.0.21 are included or pinned.

```sh
./gradlew testDebugUnitTest assembleDebug
adb install -r build/outputs/apk/debug/AdMatai-debug.apk
adb shell am start -n il.admatai/.Main
adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'tomorrow' -n il.admatai/.Main
```

Debug signing is local to the build environment. Keep the same signing key for upgrades. Uninstalling loses local data. Do not distribute a debug build as a production release.

## Behavior

- Share text via Android or enter it manually. Press זיהוי תאריכים מההודעה to rerun extraction. The parser proposes up to 12 candidates. Short dates use the next valid occurrence from the base date. Check the preview and title, then save. No OCR. The database contains user-entered text in plaintext inside the app sandbox.
- Engine.kt excludes the base date, accepts 0–3650 (UI 1–3650) and limits the search to 40,000 civil days. Explicit working dates win over exclusions. Countdown uses calendar days. Existing dates and rules are saved in versioned SQLite rows. Edit and explicitly recalculate to adopt new defaults.
- Holidays.kt uses Android ICU at UTC noon. Israeli daytime dates are Tishrei 1, 2, 10, 15, 22, Nisan 15, 21 and Sivan 6. Optional eves are Elul 29, Tishrei 9, 14, 21, Nisan 14, 20 and Sivan 5. Optional intermediate days are Tishrei 16–21 and Nisan 16–20. Verified against [Hebcal Israel 2025](https://www.hebcal.com/holidays/2025?i=on). Independence Day is opt-in. Add any other exceptions manually. Estimates do not establish contractual or legal rights.
- WorkManager jobs are unique per UUID and validate the saved revision before posting. Local clock and zone changes and startup trigger reconciliation. Jobs six hours late or past the due date are suppressed. Notification permission, power limits, shutdown or force-stop can prevent delivery. Sent state is recorded before posting to avoid repeated alerts. A crash at this point can lose an alert.
- Tests use JUnit and Robolectric on API 33 with synthetic data. For physical testing check the launcher and share sheet, large fonts, notification grant and denial, a reminder a few minutes ahead, rotation and reboot. The included build does not require a calendar provider.

## 1.1 (2)

Preserves the original schema. The new Independence Day option defaults to false for both old and new rules. The separate holiday-eve option covers religious holidays only. For 2004 onward use 5 Iyar, moved to 3 Iyar for Saturday, 4 for Friday or 6 for Monday. No retroactive assumption for earlier years. Sources for the rules and regression fixtures:

- [Independence Day Act, section 1(b), consolidated transcription](https://he.wikisource.org/wiki/חוק_יום_העצמאות)
- [Ministry of Education, 14 May 2024](https://hadshon.education.gov.il/articles/the-76th-independence-day-of-israel/)
- [Civil Service Commission 2025, pp. 2–3, all eight festival dates and 1 May](https://www.gov.il/BlobFolder/policy/calendar_2025/he/calendar_2025.pdf)
- [Civil Service Commission 2026, 22 April](https://www.gov.il/BlobFolder/policy/calendar_2026/he/calendar_2026.pdf)

Activity state retains unsaved forms up to 100,000 serialized UTF-16 units to limit Android saved-state size. Edits check the original record revision to prevent stale updates or resurrection after deletion. The worker dispatch function accepts an explicit timestamp and notification sink for deterministic checks. RenderTest writes Android view captures without system chrome under build/screens on API 33 using Robolectric native graphics, 320 × 660 dp and 2× density. The dark variant uses 135% font scale. No device or notification-delivery guarantee.

## 1.2 (3) — private backup

Open הגדרות → גיבוי ושחזור. Export warns before Android's Create Document picker opens. Choose a private local folder and new filename. A document provider can sync files to cloud storage independently. Backups are unencrypted UTF-8 JSON, including original messages. Keep a known-good copy until a new export has been checked. The app never scans storage or retains provider grants.

Version 1 requires format AdMatai, integer schema 1, settings and records. Limits are 2 MiB, 500 records, 300 title and 50,000 source UTF-16 units, 500 dates per exception list and years 1900–2250. The app validates exports too. Only application record UUIDs are included. No device, WorkManager or account identifiers. Dates and calculation snapshots are retained without applying new defaults.

Restore uses Open Document. The full file is parsed and checked before confirmation. Merging skips matching UUIDs and identical title/date/source triples. Conflicting rows for one UUID invalidate the file. A single SQLite transaction adds missing items and optionally replaces local defaults if explicitly chosen. Existing entries and their jobs stay unchanged. Imported reminders start disabled, even if an offset is present in the backup. Re-enable individually by editing. Cancellation before confirmation leaves local data untouched. BackupTest covers file bounds, rollback, malformed input, Unicode, settings, duplicate handling and opening the restore picker.

## Release signing

The public repository contains source only; the production PKCS12 signing key and password are kept separately. GitHub Actions uses the manually triggered **Signed Android release** workflow on main. Repository secrets `ADMATAI_KEYSTORE_B64` (base64 of PKCS12) and `ADMATAI_SIGNING_PASSWORD` supply the key; alias `admatai-release`. The workflow verifies the signed APK and creates an artifact without publishing a release. For local signing set `ADMATAI_KEYSTORE_PATH` and `ADMATAI_SIGNING_PASSWORD` in the environment, then run `./gradlew assembleRelease`. Without these variables, the release build is unsigned. Never check a keystore or password into Git. A production APK signed with the new release key cannot update the earlier debug-signed APK in place; export and verify a backup before uninstalling a debug copy.

## License

GNU General Public License v3.0 (GPL-3.0-only); see LICENSE. Third-party libraries retain their respective licenses.
