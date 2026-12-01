# Daily forecast notification verification — 24 October 2026

Project identity was checked before editing: this folder's AGENTS/README/brief describe Cloud Breaker, Gradle names the project `CloudBreaker`, and the native app uses `dev.kalle.discgolfdrizzle`. The pre-existing launcher label is `CloudBreak`; it and the existing signing key were preserved. This is separate from BedtimePlayer. No additional `.agents` instructions or local memory entries were present.

## Delivered behavior

- Settings → Daily forecast: default off, 07:00 Stockholm default, editable 24-hour time, and selectable temperature min/max, precipitation amount, maximum hourly precipitation chance, and wind/maximum gust, plus an actual midday weather-icon toggle. Location/date are optional and off by default. At least one stays selected. Real-data preview and Send now; main forecast/radar controls are unchanged.
- Default notification title is temperature minimum–maximum plus the actual midday weather icon; the body is only precipitation mm and chance %. No mandatory location/date, explanations, max/h label or posted timestamp. Temperature ranges use an en dash. The symbol uses the same actual local-noon sample as the daily chart; it does not assert dry/wet conditions for the entire day. Last delivery details in settings identifies the day, place, Open-Meteo fetch timestamp, partial-day markers and last phone fix where applicable. The percentage remains the highest hourly chance, explained in settings/details, never an invented daily probability. Missing values stay unknown. Snow-inclusive precipitation is identified in details. Clothing advice remains future scope.
- The delivery follows the selected place. Current location uses the last actual stored fix; this job never requests location or tracks the phone.
- Inexact idle-capable Android alarm plus network-constrained persisted job. Stockholm DST is respected. Reboot/update/resume recovery, clock-change rescheduling, app/channel permission-block handling and restoration, configuration generations, cancellation and duplicate-day protection are implemented.
- Fetch failures retry with Android backoff within six hours of the intended time, ending at local midnight. A separate HTTP cache keeps the existing 30-minute provider floor and 50 MB / seven-day pruning policy. Cached forecasts over three hours are marked Saved; over 24 hours are rejected. Send now is separate from the daily delivery ledger.

## Passed

Toolchain: existing neighboring JDK 21.0.12.1+1, installed Android SDK platform/build tools 36, existing wrapper/dependency cache. Initial shell attempts exposed incorrect default user-directory resolution; setting the existing Gradle cache and using the normal Windows execution profile resolved this. No signing key or SDK changes were needed.

Final Gradle invocation:

```powershell
./gradlew.bat testDebugUnitTest --tests 'dev.kalle.discgolfdrizzle.DailyForecastTest' assembleDebug assembleDebugAndroidTest lintDebug --console=plain
```

- **13 focused JVM tests, zero failures/errors:** settings round-trip/corrupt input, nonempty value selection, exact/midnight time boundaries, 23/25-hour days, DST gap/overlap handling, delivery expiration, precipitation/chance semantics, missing/partial values, optional fields and source/fix timestamps.
- **APK and instrumentation APK assembly passed.**
- **Lint passed: zero errors, 19 warnings.** Warnings are dependency/toolchain age, existing orientation/resource/API style and SharedPreferences KTX suggestions; there are no notification permission or service errors. The test's use of the deprecated `JobInfo.networkType` getter also produces a compile warning.
- **24 deterministic Android checks passed** on the final APK in the dedicated API 37, 420 dpi read-only emulator `emulator-5584`. The checks run without live providers and restore notification preferences. They exercise persisted scheduling, network constraint, intended-date extras, independent preview jobs, future/expired/stale-generation rejection, cancellation, simulated boot/clock receiver paths, real Android notification posting, metadata, tap intent/icon, duplicate-date protection and disabled reboot behavior.

```powershell
adb -s emulator-5584 shell am instrument -w -e suite notifications dev.kalle.discgolfdrizzle.test/dev.kalle.discgolfdrizzle.PrototypeChecks
# INSTRUMENTATION_RESULT: result=24 notification checks passed
# INSTRUMENTATION_CODE: 0
```

Early checks used the already running emulator-5554. When another project began using its UI, interaction there stopped and final checks moved to a separate headless read-only instance, without stopping/resetting the shared emulator.

Manual UI/runtime checks on the dedicated instance also passed: Android permission prompt on enabling; denial leaves notifications off with an Android settings link; allowing persists the opt-in and an actual next-day 07:00 alarm (25 October, including Stockholm's DST change). Send now posted the real Open-Meteo forecast. After the user's follow-up, the notification uses a temperature/weather-icon title and mm/percent body, with location/date unchecked and no max/h label or added explanation/posted time. Screenshots show the [final settings](screenshots/notification-settings.png) and [final notification](screenshots/forecast-notification.png). Source/fix/date metadata remains available through Last delivery details in settings. The dedicated read-only emulator was shut down after verification; the shared emulator was left running.

Both output APKs have SHA-256:

```text
BDF04F8C5FD45D6B66B54F46F1242474A51244F38A7B7AE7542D2F47D812E94F
```

`apksigner verify --print-certs` passed; signer SHA-256 matches this project's existing `.signing/debug.keystore`:

```text
276b2608bf449d8673691a1d646357115c6984ac902625aed5b3a51116ea78fd
```

Outputs: `dist/CloudBreaker.apk` and identical compatibility copy `dist/DiscgolfDrizzle.apk`.

## Changed files

- Runtime and UI: new `DailyForecast.kt`, `ForecastNotifications.kt`, `NotificationSettings.kt`; small integration changes in `Data.kt`, `MainActivity.kt`, and `Ui.kt`; manifest, strings, and new `ic_forecast_notification.xml` status vector.
- Tests: new `DailyForecastTest.kt` and `ForecastNotificationChecks.kt`, with a focused suite argument added to `PrototypeChecks.kt`.
- Documentation: README, PLAN, PRODUCT, UI, ARCHITECTURE, this verification note, and [settings](screenshots/notification-settings.png) / [notification](screenshots/forecast-notification.png) screenshots.
- Built outputs: both dist APK copies. No dependency, app identity, signing-key, reference-project, or helper-script changes.

## Pending / limitations

- Android uses an inexact alarm and constrained background job: delivery at the precise minute is not guaranteed. No exact-alarm access is requested. Android force-stop suppresses work until the app is opened again.
- Physical Samsung installation, overnight scheduling, actual reboot delivery, Doze/battery-saver and Samsung background-restriction timing remain user/device checks. Receiver paths and job constraints above are deterministic checks, not a claim of overnight delivery testing.
- Full pre-existing JVM suite and broad regression/device sweeps were not repeated; focused tests, full lint and APK assembly were used for this feature.
- No physical device install, uninstall, data wipe, push, publish or deployment occurred.

Implementation references: [Android alarms](https://developer.android.com/develop/background-work/services/alarms), [notification permission](https://developer.android.com/develop/ui/compose/notifications/notification-permission), [JobService](https://developer.android.com/reference/android/app/job/JobService), and [notification block-state broadcasts](https://developer.android.com/reference/android/app/NotificationManager).
