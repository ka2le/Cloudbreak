# Morning notification wakeup — 0.1.9, 30 October 2026

The reported symptom was delivery only after opening the app. The previous idle-capable alarm scheduled an ordinary network-constrained job. Android can defer ordinary jobs during Doze; opening the app also recovers a missed occurrence and relaxes background restrictions. This is a matching failure mechanism, not a diagnosis collected from the physical Samsung.

## Changes

- Android 12+ delivery and Send now use expedited network-constrained JobScheduler work. The scheduled delivery remains persisted; Send now remains separate and non-persisted. Android holds the execution wake lock. If expedited scheduling fails because quota is unavailable, retry scheduling as an ordinary persisted job with the same day, configuration generation, network requirement and backoff. Earlier Android uses important-while-foreground work with the idle alarm's temporary allowlist.
- Use an exact idle wakeup when allowed. Android 12+ requires optional user-controlled Alarms & reminders access, declared with `SCHEDULE_EXACT_ALARM`. Denied access and a revocation race fall back to the previous inexact idle alarm. Permission-granted broadcasts and activity resume rearm the pending occurrence.
- Enabled notification settings show Alarms & reminders access and a Battery settings shortcut to app details. Tap Background delivery for help with Unrestricted battery and Samsung Sleeping/Deep sleeping/Never sleeping lists. No persistent explanatory paragraphs or changes to forecast controls.
- Existing settings, provider semantics, Stockholm/DST scheduling, reboot/update recovery, expiry, duplicate-day checks, cancellation, source/fix metadata, selected-place rechecks and the signing identity are retained. No continuous service, foreground-service notification, background location or radar polling.

Reference: Android's [expedited JobInfo contract](https://developer.android.com/reference/android/app/job/JobInfo.Builder#setExpedited(boolean)) explicitly permits persistence/network constraints and describes Doze network access and quota failure. The [alarm guide](https://developer.android.com/develop/background-work/services/alarms) describes exact access, permission grants/revocation and idle wakeups. An ordinary fallback is still subject to normal deferral; exact access cannot guarantee connectivity or defeat OEM force-stop/deep sleep behavior.

## Executed build checks

Existing JDK 21.0.12.1+1 and Android SDK/build tools 36; Gradle cache at `C:\Users\kallek\.gradle`. The initial restricted-shell attempt could not lock that external cache; the normal authorized build succeeded.

```powershell
./gradlew.bat testDebugUnitTest --tests dev.kalle.discgolfdrizzle.DailyForecastTest assembleDebug assembleDebugAndroidTest lintDebug --console=plain
./gradlew.bat assembleDebugAndroidTest --console=plain
./build.ps1 -SkipChecks
```

- 13 focused JVM scheduling/settings/weather tests passed, zero failures/errors, including DST and expiry. Debug, Android-test and compressed share APK assembly passed.
- Lint passed: zero errors, 23 warnings (dependency/toolchain age, existing UI/platform/resource warnings and KTX suggestions).
- Package stays `dev.kalle.discgolfdrizzle`; version 0.1.9, code 10. `apksigner verify --print-certs` passed. Existing signer SHA-256: `276b2608bf449d8673691a1d646357115c6984ac902625aed5b3a51116ea78fd`.
- All four debug DEX entries remain uncompressed; all four share DEX entries are compressed. All three final dist copies match SHA-256 `C4F33A84183A8DE8E09C2B08134B03064AD202047EB2D0DCBB4B5443881A9EB2`.

## Android checks

The native notification suite adds exact/inexact selection, permission-grant rearming, expedited job configuration, quota fallback preserving delivery identity/persistence/network, and complete scheduling failure. It retains the existing cancellation, reboot/clock recovery, duplicate prevention and actual RemoteViews posting checks.

The `wakeup-arm` instrumentation scenario is explicitly limited to an emulator. It arms an actual alarm 45 seconds ahead and exits instrumentation, allowing the test process to be killed with `am kill` while retaining scheduled work. It uses actual Open-Meteo data. `wakeup-disarm` disables its reminders afterwards. These scenarios are for a disposable emulator, since they deliberately change its notification settings.

On the final compressed share APK, **31 native notification checks passed with exact-alarm access denied, then the same 31 passed with access allowed**, on a separate disposable API 37 emulator (`emulator-5584`). Both runs returned instrumentation code 0. An initial test-only Kotlin internal-name mismatch across debug/share builds was corrected before these passing runs. The existing shared emulator and physical devices were not modified.

**Actual process-death/Doze delivery passed on the final share APK.** `wakeup-arm` scheduled 30 October 2026 at 15:26:20 Stockholm (`1793370380`). After instrumentation exited, `am kill` left no app PID. The emulator was unplugged, put to sleep and forced into deep `IDLE`. The alarm dump showed `RTC_WAKEUP`, `window=0`, `exactAllowReason=permission`, with the actual due time. Without opening an activity or forcing the job, Android started a new app process, fetched actual Open-Meteo data, posted notification ID 7401, persisted `delivered=2026-10-30` / `Sent · 15:26`, and armed tomorrow at 07:00. Job history showed a successful `jobFinished` after about one second. The subsequent check still reported `IDLE`, `mWakefulness=Asleep`, `mIsPowered=false`, and no active app job. This is a short forced-Doze integration test, not an overnight Samsung test.

UI smoke checks passed afterwards: the [enabled settings view](screenshots/notification-background-delivery.png) fits both short controls above the existing preview; Alarms & reminders opens the app-specific Android alarm permission page, and Battery settings opens this app's Android App info page with App battery usage. The temporary reminder was disarmed and the dedicated emulator shut down after testing.

```powershell
adb -s emulator-5584 shell am instrument -w -e suite notifications dev.kalle.discgolfdrizzle.test/dev.kalle.discgolfdrizzle.PrototypeChecks
# 31 notification checks passed (once denied, once allowed)
adb -s emulator-5584 shell am instrument -w -e suite wakeup-arm dev.kalle.discgolfdrizzle.test/dev.kalle.discgolfdrizzle.PrototypeChecks
adb -s emulator-5584 shell am kill dev.kalle.discgolfdrizzle
adb -s emulator-5584 shell dumpsys battery unplug
adb -s emulator-5584 shell input keyevent 223
adb -s emulator-5584 shell cmd deviceidle force-idle
# After the alarm: notification present, delivered date saved, device still IDLE/Asleep.
```

## Phone setup and remaining checks

Install `dist/CloudBreaker.apk` as an update. Open Settings → Daily forecast, retain the enabled switch and selected time, then allow Alarms & reminders. If required, open Battery settings and choose Battery → Unrestricted; on Samsung also remove the app from Sleeping/Deep sleeping apps and add it to Never sleeping apps.

No physical phone is currently connected. Real overnight Samsung delivery, OEM sleeping-list behavior and Android 9–11 runtime behavior remain pending. Internet loss, exhausted quotas, a restricted app or a user force-stop can still prevent timely delivery; force-stop requires reopening the app. No permanent awake process is introduced.
