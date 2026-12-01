# Architecture and Android delivery

Current identity (1 December 2026): **Cloudbreak**, project `Cloudbreak`, primary APK `dist/Cloudbreak.apk`. Older names below are historical. The public default MET contact is `cloudbreak.contact@gmail.com`, overridable by an ignored local property or Gradle property. The original app ID and signing key are retained; source is MIT licensed and the key is not published.

23 November 2026: `PrecipitationType.kt` holds pure phase comparison and conservative MET symbol freshness/valid-period checks. `Nowcast` retains optional next-hour symbols separately from instantaneous rate samples. `ForecastBucket.weatherType` is a presentation interpretation with source evidence; raw provider hours and history remain unchanged. Forecast and notification renderers use the same comparison. Notification delivery additionally fetches optional MET once under the existing job/cache lock, rethrowing cancellation and preserving Open-Meteo delivery on MET failure. This supersedes the older Open-Meteo-only job description below; it adds no recurring background nowcast polling.

## Reference inspected

BedtimePlayer was reviewed directly on 23 October 2026. It is a small single-module native Android app using Kotlin, Compose Material 3, coroutines/StateFlow, custom vector glyphs, SharedPreferences, and atomic local JSON files. It uses Gradle Kotlin DSL, a persistent project development key, and PowerShell build/install helpers. Carry that simplicity forward; media playback services and permissions do not belong in this app.

The reference README and PLAN contain older status counts. Configuration and actual source files are the reference for tooling choices; this handoff does not assert that its old device checks have now passed.

## Toolchain baseline

Use this inspected compatible baseline, unless an actual build issue requires a documented change. Do not spend the implementation task upgrading everything for its own sake.

| Component | Reference version |
| --- | --- |
| Android Gradle Plugin | 8.13.2 |
| Gradle wrapper | 8.13 |
| Kotlin Android and Compose plugins | 2.2.21 |
| Compose BOM | 2025.10.00 |
| Activity Compose | 1.11.0 |
| Lifecycle Compose | 2.9.4 |
| Coroutines Android | 1.10.2 |
| compileSdk / targetSdk / minSdk | 36 / 36 / 28 |
| Runtime for Gradle | JDK 21 |
| Java/Kotlin bytecode target | 17 |
| Unit testing | JUnit 4.13.2 |

HTTP, decoding, and projection libraries may be added if they materially simplify reliable implementation. Use a small maintained Android-compatible choice and pin its version after checking its official documentation. A single native HTTP client plus Android JSON APIs is also sufficient. No DI framework, multi-module architecture, Room database, map SDK, or native CV runtime is mandatory.

### Existing machine paths

Verified to exist during preparation:

- JDK executable: `C:\Users\kallek\Documents\Codex\BedtimePlayer\.tools\jdk\jdk-21.0.12.1+1\bin\java.exe`.
- Shared installed SDK: `C:\Users\kallek\AppData\Local\Android\Sdk`, including Platform 36, platform-tools, Build-Tools 35.0.0 and 36.0.0.
- Alternative local SDK: `C:\Users\kallek\Documents\Codex\BedtimePlayer\.tools\android-sdk`, with Build-Tools 35.0.0 and platform-tools.

BedtimePlayer's actual `local.properties` currently points to the AppData SDK; its README also discusses the `.tools` SDK. Prefer the installed AppData SDK here and verify resolution. Reusing an installed JDK/SDK does not mean copying those tools or changing the reference project. Use this project's own Gradle caches if needed.

Configure ignored `local.properties` and Android Studio's Gradle JDK for this workspace. The reference records its JDK in `.gradle/config.properties`. Its README notes that the installed Studio bundled JDK 25 was incompatible with this Gradle baseline; do not accidentally switch to that runtime. A future shared JDK path is fine, but document any external dependency.

The user says the phone is already connected. Preparation did not confirm an ADB inventory: the command failed while resolving its Android user directory. Do not interpret this as proof the phone is disconnected, or start by resetting/re-pairing it. Reuse the established ADB authorization and server; query devices with the normal user environment during delivery.

## App structure

Keep one `app` module with clear Kotlin packages, for example:

```text
dev.kalle.discgolfdrizzle
  MainActivity / DrizzleApp
  ui/           theme, glyphs, screen, charts, radar canvas, sheets
  presentation/ screen state, ViewModel, hourly browsing
  data/         provider clients, parsers, repository, disk cache, preferences
  domain/       time intervals, snapshot comparison
  radar/        projection, masks, tracking, motion evidence
```

This is a guide, not a requirement to create empty layers. Prefer small cohesive files and manual dependency construction. Use lifecycle-aware StateFlow collection. A ViewModel coordinates immutable UI state and user actions. Separate pure calculations from Android I/O so tests exercise behavior without a phone.

Use HTTPS and `INTERNET`. The user-requested Current location feature declares coarse/fine location and requests both at runtime only on selection, accepting approximate access. Native LocationManager supplies a single fix (25-second bound), cancelled when backgrounded or another place is chosen; no background location permission or tracking. Saved places, one favourite, last selected ID and the last actual current fix share one private versioned SharedPreferences document, migrated from earlier point fields. No media or storage permissions are needed.

The opt-in daily forecast uses `AlarmManager.setExactAndAllowWhileIdle` with a stable immutable PendingIntent when alarm access is allowed. Android 12+ exposes the user-controlled `SCHEDULE_EXACT_ALARM` access through Settings → Daily forecast → Alarms & reminders; denied/revoked access falls back to `setAndAllowWhileIdle`. A permission-granted broadcast rearms the pending occurrence. Its network-constrained persisted `JobScheduler`/`JobService` work is expedited on Android 12+, so it can fetch and post during Doze rather than waiting for foreground use. If expedited quota is unavailable, schedule a regular persisted job with the same occurrence/generation/network constraint and backoff. On Android 9–11, important-while-foreground work uses the idle alarm's temporary background allowlist. JobScheduler owns wake locks; no continuous service or polling is needed. `POST_NOTIFICATIONS` is requested only on enabling or Send now; app/channel blocks have an Android settings link. Battery settings opens app details for optional Unrestricted/Samsung sleep-list adjustments, explained in title-tap help. `ACCESS_NETWORK_STATE` supports the job's network constraint; `RECEIVE_BOOT_COMPLETED` restores alarms. No foreground service or background location is used. Compute the next Stockholm wall-clock occurrence each day, including DST gaps/overlaps, rather than adding 24 hours. Reboot/update/resume recover a recent missed occurrence; time/timezone changes recompute the next clock occurrence. Android quotas, OEM battery restrictions and unavailable network may still delay delivery. Jobs expire six hours after the intended time or at the end of that local day. A persisted date prevents duplicate daily notifications; configuration generations discard obsolete work. Disabling cancels jobs, alarm and displayed forecasts. Android force-stop suppresses scheduled work until the app is opened again.

The job reads the selected saved place (or last actual phone fix), fetches only Open-Meteo, then rechecks settings, permission and place before posting. A separate bounded HTTP cache and job-local mutex avoid concurrent AtomicFile writes/pruning between preview/daily jobs and foreground providers and keep their 30-minute floor. Failed requests retry with JobScheduler backoff within the delivery window; there is no background radar/nowcast polling. Full-day values reuse `dailyBuckets`; day-part calculations live in pure `DayParts.kt`. Schema 4 adds NotificationLayout (six nullable NotificationObjects plus an ordered expanded list) and editable NotificationCueRules, retaining legacy fields for migration. Default title has three day parts; text has rain/chance, full-day min–max and callout-span change. Existing opt-in/time, edited periods and custom selections survive; legacy overflow moves into the expanded list. Percentage remains maximum hourly precipitation chance; source/time/coverage/interpolation details stay behind Last delivery details. Location/date are optional and off by default. Cached forecasts over three hours say Saved; caches over 24 hours are rejected. Send now has a separate non-persisted job/notification and does not consume the scheduled daily delivery.

`NotificationViews` builds native RemoteViews with `Notification.DecoratedCustomViewStyle`: actual equal-width left/center/right cells, Android's standard header/colours, and no hard-coded notification background. Compact views fit two 24 dp rows of independent slots; expanded views wrap full values and append the optional ordered list. The object renderer in NotificationObjects.kt supplies the same six NotificationValue positions and expanded list to native RemoteViews and the Compose editor. Advice has an explicit short compact form. Legacy ForecastPiece values remain for migration/calculation compatibility. There are no network requests during composition; the preview is pure computation over existing data. Selected temperatures and representative wet-symbol evidence keep separate time/window metadata.

## Domain model essentials

Use explicit types or equally clear fields for:

- `SavedPoint`: stable ID, label, WGS84 coordinates, weather zone.
- Hourly navigation is presentation state, independent of any activity or planned round. Do not persist or restore round start/duration settings.
- `PrecipitationInterval`: start/end, nullable amount and probability, phase/components, source.
- `WeatherSample`: instant, temperature, speed/gust/from-direction, each nullable.
- `ForecastSnapshot`: point/request identity, fetched time, actual provider update/model metadata if present, normalized content hash, valid intervals/samples.
- `NowcastSeries`: source update, coverage state, rate samples/amount intervals with their own semantics.
- `RadarFrame`: observation time, fetch time, projection/bounds, decoded image reference, valid coverage and precipitation mask; quantitative values only if verified.
- `MotionAssessment`: status, evidence times, lead range, path/corridor, target intersection, quality reasons, and optional arrival range. No default numeric confidence.
- `SourceState`: loading, fresh, cached/stale, unavailable, or configuration missing; retain last-good data independently.

Do not build one catch-all nullable weather object that loses source, coverage, or interval semantics. A source failure must not replace another source's state with an error screen.

## Repository and persistence

One repository owns deduplicated refresh operations and source-specific caches. Network/download work uses I/O dispatching; image processing and tracking use bounded background computation. No requests from chart draw or recomposition. Cancel obsolete point requests and never display a previous point's response under a new label.

Use SharedPreferences for small settings, matching the reference. Use versioned atomic JSON for normalized snapshots/metadata and separate bounded files for radar payloads/crops. Use a mutex or equivalent serialization around writes. Retain the last good data through interrupted writes or malformed new responses. Prune age/size without touching user media or other apps.

Partition data by normalized point, provider, request/model settings, and valid time. Deduplicate identical normalized content. A new fetch timestamp or HTTP 304 does not create a new weather prediction. Compare snapshots at the same valid times; aging a time series forward by one hour is not a forecast shift. Fetch history exists only while the app has actually collected it.

## Regional motion implementation

Begin with a modest deterministic method rather than a large optical-flow dependency:

1. Validate several comparable radar frames, project/crop consistently, extract precipitation masks and meaningful intensity ranks only when decoding is verified.
2. Estimate motion with coarse-to-fine block matching or normalized cross-correlation over several subregions. Use actual elapsed observation time, not frame index. A single global translation may help a coherent band; reject or broaden estimates when local vectors disagree.
3. Track wet areas or representative patches through at least three usable frames over roughly 10–30 minutes. Bound plausible search distances. Compare match error, consistency, valid-pixel fraction, boundary effects, and tracked area/intensity change.
4. Extrapolate in projected meters. Evaluate intersection with a small target area around the selected point (initial radius about 2 km, a heuristic for local uncertainty, not course accuracy).
5. Perturb speed/direction based on residual disagreement to draw a broad sensitivity corridor, widening with lead time. Do not label this as a calibrated confidence interval or rain probability.
6. Emit only evidence-backed statuses. If the field is stationary, do not divide by near-zero speed to create an ETA. If no coherent match exists, use Uncertain and retain observation playback.

A local path estimate beyond 60 minutes is out of initial scope; the provider point nowcast may extend further but remains its own source. Require fresh frames, no large unexplained time gaps, and sufficient valid coverage. Start with a gap cutoff around 10 minutes and document tuned thresholds as heuristics. Frame-to-frame color change cannot be treated as weakening unless palette and coverage are comparable.

Compare an arrival estimate to a stored point forecast only when their events and times are meaningfully comparable. Separate `forecast peak shifted +30 min` from `radar path may reach later`. Full regional forecast-system matching is a later feature.

## Android Studio and APK contract

- Root files: `settings.gradle.kts`, root `build.gradle.kts`, `gradle.properties`, `gradlew`, `gradlew.bat`, wrapper properties and official wrapper JAR, `.gitignore`; one standard `app` module.
- Gradle project and app label `Cloudbreak`; namespace/application ID stays `dev.kalle.discgolfdrizzle` to preserve installed updates. Exported launcher activity with upright portrait. No Bedtime package/class/label leftovers.
- New persistent `.signing/debug.keystore`, excluded from version control. Never copy Blund's key. Create it during implementation, and ensure a missing key on a fresh checkout is generated or otherwise handled by the ordinary Gradle Run path as well as the helper script. Preserve an existing key on subsequent builds.
- Android Studio Run uses the normal `debug` variant with uncompressed DEX. A separate `share` variant inherits debug code/signing but enables DEX compression through the variant packaging API. This compresses the directly installable APK without minification or removing features; Android extracts its DEX at installation. Both variants retain the same application ID/version/key and update each other without uninstalling.
- `build.ps1` resolves a compatible JDK, runs `testDebugUnitTest`, `lintDebug`, `assembleShare`, stops on failure, and copies the compressed share APK to `dist\Cloudbreak.apk`, the versioned `dist\Cloudbreak-VERSION.apk`, and the previous CloudBreaker/DiscgolfDrizzle compatibility paths. `-SkipChecks` assembles/copies share only; it does not publish to GitHub. Deliver the share APK after changes; no outer ZIP is required.
- `install.ps1` finds the existing platform-tools, accepts `-Device SERIAL`, detects ambiguous targets, uses `adb install -r`, checks each exit code, and launches `dev.kalle.discgolfdrizzle/.MainActivity`. Do not uninstall to resolve an installation problem without explaining the consequence.
- Keep setup/signing inputs consistent between Gradle CLI and Android Studio. Scripts must not be the only place configuring something required for Run.
- Ignore generated build outputs, caches, machine paths, keys, and optional local MET contact configuration. Provide concise runnable instructions without secrets in README.
- Produce and verify the compressed share APK; keep Studio debug uncompressed. State which SDK/JDK was used, successful checks, phone install/launch outcome, and remaining device/manual tests. A screenshot or Compose preview alone does not establish a working app.

