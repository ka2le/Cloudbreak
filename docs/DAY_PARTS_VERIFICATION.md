# Daily forecast designer 0.1.4 — 25 October 2026

Implemented in Cloud Breaker (`CloudBreaker`, `dev.kalle.discgolfdrizzle`), preserving the existing CloudBreak launcher label, package, saved places and development certificate.

## Delivered

- A blue-grey live notification preview and separate Title row / Text row editors. Add fields, move them between rows, change their order or hide them. At least one data item remains selected.
- Three actual left/center/right columns in the notification. Defaults: morning 08:00 lowest within ±2 h, midday 12:00 average within ±2 h, afternoon 16:00 at time. Each slot has editable time, temperature mode/window, temperature/icon visibility and position. At-time, lowest, average and min–max modes are available. No slot names or times are printed in the notification.
- The existing mm and % options remain enabled in the text row by default. Daily min–max, standalone midday symbol, wind/gust, location and date remain optional fields. Location/date default off.
- Catch-rain coverage defaults to **06:00–20:00**, confirmed by the user; all-day and custom ranges are available. Wet evidence between selected times is assigned to the nearest enabled weather slot. Clock/name tie-breaking is independent of physical column order, so rearrangement does not change the underlying evidence. Snow, unknown phase and missing coverage remain distinct; chance alone never creates rain. Temperature keeps its own chosen sampling method.
- Schema 3 stores layout and sampling choices; migration preserves existing opt-in/time and custom selections. The normal old default migrates to three slots plus mm/%. Permission, scheduling, reboot handling, job cancellation and duplicate-day protection remain in place.
- Native `Notification.DecoratedCustomViewStyle` / RemoteViews, with Android's header and theme colours. Compact content uses two rows; expanded content accommodates longer arrangements. No new dependency, backend or background location fix.

## Executed checks

Using the existing JDK 21, SDK 36 and Gradle wrapper:

```powershell
./gradlew.bat testDebugUnitTest --tests 'dev.kalle.discgolfdrizzle.DailyForecastTest' --tests 'dev.kalle.discgolfdrizzle.DayPartsTest' assembleDebug assembleDebugAndroidTest assembleShare lintDebug --console=plain
./build.ps1 -SkipChecks
```

- **26 focused JVM tests passed:** 13 daily notification/time tests and 13 day-part tests. They cover default low/average/point values, between-slot rain, probability-only conditions, hidden weather slots, snow/unknown phase, missing data/partial markers, interpolation without crossing missing hours, custom coverage minutes, row order, serialization/migration, reordering invariance and DST gap/overlap behavior.
- **25 native Android checks passed on the final compressed share APK**, including inflating the actual three-cell RemoteViews, compact body values, source metadata, notification tap/icon, permission gating, persisted/network-constrained jobs, configuration generations, cancellation, duplicate suppression and receiver paths. Test preferences are restored afterward.
- `assembleDebug`, `assembleDebugAndroidTest`, `assembleShare`, and `build.ps1 -SkipChecks` succeeded.
- Lint: **zero errors, 19 warnings** (existing toolchain/dependency/orientation/resource-style suggestions). Android test compilation also reports deprecation warnings for inspecting platform notification views and the network-type getter.

```powershell
adb -s emulator-5584 shell am instrument -w -e suite notifications dev.kalle.discgolfdrizzle.test/dev.kalle.discgolfdrizzle.PrototypeChecks
# INSTRUMENTATION_RESULT: result=25 notification checks passed
# INSTRUMENTATION_CODE: 0
```

## Visual/runtime evidence

Dedicated API 37, 420 dpi read-only emulator, using **1.3× fonts**:

- Inspected the [designer](screenshots/day-parts-designer.png) and [slot dialog](screenshots/day-parts-slot-dialog.png). Longer slot options scroll while Save/Cancel remain available.
- Changed Morning from 08:00 lowest to 09:00 average and moved it to the right. Force-stop/reopening retained the exact time, method, window and position in the persisted schema-3 settings. Updating from debug to the compressed share APK preserved those choices.
- Send now posted actual Open-Meteo values, not a fixture. The custom test arrangement displayed `10°C`, `9°C`, `10°C`, each with rain, and `7.2 mm · 100%` underneath. The % remains maximum hourly chance, explained in details; no aggregate daily probability was invented.
- Actual notification columns were observed at separate equal-width bounds; no spacing-character workaround. [Light](screenshots/day-parts-notification.png) and [dark](screenshots/day-parts-notification-dark.png) notification modes remained readable without reposting. Source/fetch, slot calculation windows and wet-evidence times were retained in Last delivery details.
- A transient ADB disconnect recovered without resetting/restarting the shared ADB server. No phone authorization was changed. The shared emulator and connected phone were not operated on for these checks.

## Download/build evidence

- Version **0.1.4 (code 5)**, minimum Android 9/API 28, unchanged application ID.
- Compressed share APK: `dist/CloudBreaker-0.1.4.apk`, also copied identically to `dist/CloudBreaker.apk` and `dist/DiscgolfDrizzle.apk`. **11,171,868 bytes (11.17 MB)**; all four DEX entries are compressed. Directly installable, no outer ZIP.
- Android Studio/debug APK: **26,878,161 bytes**; all four DEX entries remain uncompressed. The standard debug Run path is retained.
- APK signature verification passed with the existing certificate SHA-256:

```text
276b2608bf449d8673691a1d646357115c6984ac902625aed5b3a51116ea78fd
```

- All three dist APK copies have SHA-256:

```text
998E259CDB3CD8B8D0615C413B5F3325D0A70D58C6C77616121149F3E2A95E48
```

## Changed files and limits

New `DayParts.kt`, `NotificationViews.kt`, four native notification layout XML files, and `DayPartsTest.kt`. Updated `DailyForecast.kt`, `NotificationSettings.kt`, `ForecastNotifications.kt`, strings, version metadata and focused JVM/native checks. README/PLAN/UI/DATA/ARCHITECTURE and this evidence note document the behavior. Existing build/install helpers, signing key, main forecast controls, saved places and radar code were preserved.

No physical-phone install, uninstall, data wipe, push or external deployment occurred. Samsung-specific layout, actual overnight delivery, Doze/OEM battery restrictions and Android Studio button-click testing remain pending. Receiver paths and source/job constraints are automated evidence, not an overnight-delivery claim. Very long custom arrangements may be shortened in the compact system view; expanded views retain the configured data. The broader existing test suite was not repeated for this feature. The dedicated read-only emulator is discarded after checks.

Platform reference: [Android custom notification layouts](https://developer.android.com/develop/ui/views/notifications/custom-notification).
