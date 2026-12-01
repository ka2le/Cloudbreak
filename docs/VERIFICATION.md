# Prototype verification — 23 October 2026

This records executed checks for the API/UI prototype requested in this chat. It does not mark every scenario in the original full-release acceptance matrix complete.

## Simplified UI revision — 23 October 2026

The user's Weather24 reference and follow-up supersede the round-planning parts of the original brief. The main view now contains aligned hourly weather symbols, temperature, combined chance/amount bars, and wind arrows/speed/gusts. No round planner, start/duration controls, activity shading, session summary, app-name header, routine source-age row, or permanent motion-uncertain card remains. Source timestamps/history remain reachable through settings. MET's separate nowcast remains on the radar view.

Current revision evidence:

- `build.ps1` completed unit tests, lint, and APK assembly successfully. **32 JVM tests passed**, zero failures/errors (23 WeatherTest, nine MotionTest). Two added provider-contract tests cover weather code/day-night values and older responses without those optional fields.
- Lint: **zero errors, 14 warnings**, with no baseline introduced. Existing pinned-tooling/style/resource warnings remain.
- `dist/DiscgolfDrizzle.apk`: **26,778,583 bytes**; SHA-256 `0c3fdc3515c0a8778051294bd2d7cb54c9caa87cf96a1bfe3ef3e20e27f9ccaf`.
- `apksigner verify --print-certs` succeeded. Development certificate SHA-256 is unchanged: `276b2608bf449d8673691a1d646357115c6984ac902625aed5b3a51116ea78fd`.
- Installed with `adb install -r` and launched on existing emulator `emulator-5554`; no uninstall, app-data wipe, physical-phone change, or ADB pairing reset.
- Inspected real-data forecast rendering and verified that temperature-chart and wind-row horizontal swipes move every hourly section together. Evening hours are directly browsable. Tomorrow opens at midnight with a single useful day marker; return-to-now restores current hours.
- Inspected the regional radar after the UI change. Its observation time, target/place markers, playback/scrubber, and distinct MET nowcast remain present. Live motion remains disabled; hiding the permanent uncertainty card did not enable an unsupported interpretation.
- Opened Settings, scrolled to Data sources, and verified provider status and exact timestamps are still available there. Routine cache hits are absent from the main forecast.
- Inspected the main forecast at **1.3× system font size**, then restored the emulator's original font setting. Hourly values, legends, wind/gust values, and bottom controls remained readable in the capture.
- No AndroidRuntime fatal exception appeared in the inspected emulator logs. The new UI has not been reviewed on the physical Samsung or through Android Studio UI clicks.

Screenshots: [Main forecast](screenshots/forecast-simplified.png), [Evening browsing](screenshots/forecast-evening.png), [Tomorrow](screenshots/forecast-tomorrow.png), [Shared scrolling](screenshots/forecast-scrolled.png), [Larger font](screenshots/forecast-large-font.png), [Radar](screenshots/radar-simplified.png). These are emulator captures of real fetched weather, not bundled app fixtures.

## Original prototype evidence

The sections below describe the earlier prototype, including its superseded round UI, original test count, and original APK hash. Use the revision evidence above for the current APK and interface.

## Build and identity

`build.ps1` completed `testDebugUnitTest`, `lintDebug`, and `assembleDebug` successfully using JDK 21.0.12.1+1, Gradle 8.13, AGP 8.13.2, Kotlin 2.2.21, installed Android SDK Platform 36 and Build Tools 36.0.0. The final application build reported **BUILD SUCCESSFUL**. `assembleDebugAndroidTest` also succeeded.

- JVM results: **30 tests, zero failures/errors**. `WeatherTest`: 21; `MotionTest`: nine. Reports: `app/build/reports/tests/testDebugUnitTest/`.
- Lint: **zero errors, 15 warnings**. Warnings concern deliberate pinned tooling/dependency versions, portrait orientation, backup/resource conventions, a Compose modifier convention and SharedPreferences KTX suggestions. No lint baseline or error suppression was used. Report: `app/build/reports/lint-results-debug.html`.
- Output: `dist/DiscgolfDrizzle.apk`, **26,795,683 bytes**.
- APK SHA-256: `3aaeabe0ad398d48328b48e51632247285361a63c3e222ca53c4100e83a3dda9`.
- `apksigner verify --print-certs` succeeded. Certificate: `CN=DiscgolfDrizzle Development`; certificate SHA-256: `276b2608bf449d8673691a1d646357115c6984ac902625aed5b3a51116ea78fd`.
- `aapt dump badging` confirmed application ID `dev.kalle.discgolfdrizzle`, app label `DiscgolfDrizzle`, version `0.1.0`, SDK 36.
- Packaged manifest inspection confirmed exported launcher `MainActivity`, `screenOrientation=portrait` (1), Internet permission, no media/location/notification permissions. AndroidX also adds its app-specific signature-level receiver permission.

The separate signing key was generated during the ordinary Gradle configuration path. `build.ps1` does not generate it. Android Studio can therefore use the same path without a preliminary helper run. IDE Sync/Run clicks themselves were not tested. The reference project was only read; no source, caches, media, signing key or identity were copied from it. Standard wrapper scripts/JAR were reused as tooling.

## Provider evidence

Live requests and schema inspection were performed on 23 October 2026, beginning at approximately 08:50 UTC. A second smoke probe around 09:20 UTC also passed all three services. Tests use captured responses under `app/src/test/resources/fixtures/`; these resources are absent from the production app's source set.

| Source | Actual result |
| --- | --- |
| Open-Meteo | HTTP 200; 120 hourly endpoint timestamps; `unixtime`, mm, percent, °C, cm snowfall, m/s winds. Captured response retains provider coordinates, units and timezone. No invented model issuance time. |
| MET Norway | HTTP 200 with the supplied genuine contact in User-Agent; `radar_coverage=ok`; `precipitation_rate` mm/h; 23 samples in the captured response; provider update `2026-10-23T08:48:00Z`. Later probe update was around 09:12 UTC. Contact is in ignored local configuration only. |
| Planned QCOMP source | Directory HTTP 200, but four listed PNG requests (`202610230830`, `0835`, `0840`, `0845`) each returned HTTP 401. A listed HDF5 request also returned 401. No authentication bypass or private endpoint was used. |
| Public SMHI REST `comp` fallback | Product/day JSON and timestamped PNG/GeoTIFF requests returned HTTP 200. Recent observation playback works through the published PNG links. Product identity is separate from QCOMP. The app does not request whole-day ZIP archives. |

Official references: [Open-Meteo forecast semantics](https://open-meteo.com/en/docs), [Open-Meteo personal use](https://open-meteo.com/en/terms), [MET identification/cache rules](https://api.met.no/doc/TermsOfService), [MET nowcast rate semantics](https://api.met.no/doc/nowcast/datamodel), [SMHI file/projection notes](https://data-download.smhi.se/data/example_files/meteorology/radar/Filecontent_README), [SMHI public radar API product metadata](https://opendata-download-radar.smhi.se/api/version/latest/area/sweden/product/comp.json).

The probe helper saves current responses under `.tools/probes/`. It reads the ignored contact file and does not print the contact value.

## Radar geometry and limits

The companion public GeoTIFF reported dimensions **471 × 887**, upper-left projected coordinate **E 126648.404, N 7771252.876**, and pixel scales **2014.958165605 / 2014.958165727 metres**. These agree with the official SWEREF 99 TM extent to rounding. Pixel rows increase southward, columns eastward. The app decodes the PNG on Android and crops a 150 × 150 pixel region (about 302 km wide), retaining the original observation colours.

The GRS80 transverse-Mercator implementation was checked independently with pyproj 3.8.0 / PROJ on this machine, using EPSG:4326 → EPSG:3006 with explicit longitude/latitude input order:

| Point | Easting (m) | Northing (m) |
| --- | ---: | ---: |
| Uppsala 59.8586, 17.6389 | 647793.486127 | 6638608.056369 |
| Stockholm central 59.330231, 18.059196 | 674032.357326 | 6580821.991120 |

Automated comparisons pass at 2 cm tolerance. The map uses projected grid north and a 50 km scale.

Timestamp-matched PNG and GeoTIFF inspection found transparent pixels, low-alpha black pixels, coloured echoes, grayscale values and image annotations. Clear versus missing coverage is not fully established from authoritative metadata, and raw colour is not assumed to be mm/h. The UI explicitly labels transparent/grey areas as clear-or-missing. **No live motion classification, weakening diagnosis, intensity number or arrival ETA is enabled.** This is the material radar-analysis limitation of the prototype.

Synthetic tests exercise coherent eastward approach, south-passing motion, shrinking wet areas, stationary fields, coverage loss, irregular gaps, crop exits, conflicting movement and insufficient/stale frames. These validate conservative mechanics, not real-world predictive skill or calibrated confidence. The estimator remains disconnected from the live observation adapter.

## Android cache/HTTP integration

An isolated headless **API 37 x86_64 emulator** was created inside this project's ignored `.tools/avd` directory, using the installed system image. It used no physical-phone data or pairing changes.

After installing the current application and Android test APK:

```text
adb -s emulator-5556 shell am instrument -w dev.kalle.discgolfdrizzle.test/dev.kalle.discgolfdrizzle.PrototypeChecks

15 Android cache/HTTP checks passed.
```

These executed Android `AtomicFile` and Base64 storage with deterministic fake connections: initial body/fetch time, concurrent request deduplication, 304 reuse, conditional headers, HTTP 429 last-good preservation, Retry-After, malformed response rejection, recovery, provider expiry, repository reconstruction from disk, interrupted-write backup restoration, point/request isolation, uncached HTTP failure, uncached failure backoff and malformed disk metadata recovery. The suite removes only its own newly generated temporary directory.

## Executed emulator interactions

- Installed with `adb install -r`, launched the actual app, then installed subsequent builds using the same signature. No uninstall or data wipe.
- Inspected real forecast amount/probability axes, highlighted round, hourly wind/gust details, source-age status, and separate live MET rate strip.
- Switched to radar; inspected coloured observations around projected Uppsala, Stockholm, Gävle and Västerås, original timestamps, grid north, scale, and recent frames. A captured run had 16 distinct observations over 75 minutes.
- Started playback: accessibility hierarchy changed to **Pause radar**, and observation time advanced through the stored frames (including 09:50). Latest-frame and slider controls were present.
- Opened the round sheet, selected the next day and three hours: **Sat 24 Oct, 11:30–14:30**.
- Disabled Wi-Fi and cellular data on the isolated emulator, force-stopped and reopened the app: real cached forecast remained visible, explicitly **cached**, and **Sat 24 Oct / three-hour round** persisted. Networking was then restored. This checked reopening with a populated cache; it did not simulate every provider failure combination.
- Returned the chart/window to now through its bottom control.
- Captured screenshots and checked AndroidRuntime error logs; no fatal application exception appeared during these interactions.

Forecast and radar preview captures are in `docs/screenshots/`. They show actual test-run weather at their displayed times and are not bundled as application data.

## Pending / not claimed

Physical Samsung installation, Samsung-specific fonts/insets/outdoor legibility, physical rotation behavior, screen-reader review, Android Studio UI Sync/Run, extended foreground/background cancellation stress, uncached offline first launch interaction, multiple-provider live outages, and history across later real forecast updates have not all been manually exercised. The manifest, parsers, arithmetic, storage and synthetic analysis checks do not substitute for those observations.

The user will connect/install the app later. No phone setup is needed to review the project or use the delivered APK.

## Hour/day scale and radar palette revision — 23 October 2026

The Today/Tomorrow/day shortcut row was replaced with accessible 48 dp clock/calendar icon toggles. Hourly columns retain their existing weather, temperature, precipitation and wind alignment; daily columns show actual local-noon weather symbols, temperature min/max, daily accumulated precipitation, **maximum hourly** chance (`% max/h`), mean wind and maximum gust. Daily data is grouped by Stockholm calendar-day instants, including the 25-hour day on 25 October. Missing fields and the final partially covered day use `*` and coverage details. Hourly and daily scrolling have separate retained positions. Switching scale does not request new weather.

The radar's known opaque chromatic palette entries are recoloured on the I/O dispatcher from slightly green to light blue, blue and dark blue as echo strength increases. Entry ordering was checked against the already captured, timestamp-matched `202610230850` PNG/GeoTIFF pair. Only those known entries are changed; transparent/low-alpha pixels, greys and unknown colours remain unchanged. Original downloaded bytes and source/observation metadata remain intact. A qualitative Light–Heavy ramp and modified-source attribution identify the new display. No numerical mm/h radar intensity or live motion inference was introduced. Place names and scale text have a dark outline for readability over the new colours.

Executed validation:

- `build.ps1` completed `testDebugUnitTest`, `lintDebug`, `assembleDebug`: **BUILD SUCCESSFUL**.
- **39 JVM tests passed**, zero failures/errors: 23 weather/parser tests, nine motion tests, five scale/aggregation tests, two palette tests. The new tests cover 23/25-hour days, missing/clipped coverage, preceding-interval vs instantaneous sample alignment, maximum-hourly probability semantics, actual noon symbols, circular wind direction and preserving coverage/unknown pixels.
- Lint: **zero errors, 14 warnings** (existing tooling/style warnings).
- Updated APK installed with update semantics on the isolated API 37 `emulator-5556`. Hourly/daily selected states and live values were inspected; the final partial daily column was marked with `*` and 46% amount coverage in accessibility details. Switching back restored the previous hourly position around 12:00.
- Recoloured regional observations and the Light–Heavy legend were visually inspected. Playback advanced from 11:45 to earlier observations including 10:40, with `Pause radar` present in the hierarchy. No fatal AndroidRuntime exceptions appeared during the check.
- APK signature verified successfully using the unchanged development certificate. APK SHA-256: `9488db3790cc02f5249d5e19f3e1e67f47c76d1adbf2a2fb085996a38300231e`.
- Captures: `docs/screenshots/forecast-hour-scale.png`, `forecast-day-scale.png`, `radar-blue.png`. These are actual emulator weather, not production fixtures. Physical-phone installation was left to the user; other connected devices/emulators were untouched.

The original palette/no-data limitations still apply; recolouring is solely a display change. Existing cache/HTTP tests were not rerun for this UI/aggregation revision; their earlier execution evidence remains above.

## Radar smoothing, supplied launcher icon and chart order — 23 October 2026

Radar enlargement now uses Compose `FilterQuality.Low` rather than nearest-neighbour sampling. Android's renderer maps this to bilinear bitmap filtering: adjacent source pixels blend visually when enlarged, softening the block grid without changing the cached 150×150 image, source resolution (~2.015 km), bounds, timestamps or analysis inputs. Map labels, place markers and scale are drawn afterward and remain sharp. The source-details sheet identifies this as display smoothing, not additional measured weather detail. Grey/transparent coverage ambiguity remains visible; resampled display boundaries are not new coverage evidence. No heavy blur, new image/model dependency, new network request or speculative detail generation was added. See [AndroidX filtering implementation](https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/ui/ui-graphics/src/androidMain/kotlin/androidx/compose/ui/graphics/AndroidPaint.android.kt).

The user-supplied `discgolf-drizzle-icon.svg` was copied unchanged into `artwork/` (SHA-256 `5e9234e1ab9a10ba8e5ecb97fe718c2eea93da4f59eac50a0865773420c62341`) and converted to a native Android VectorDrawable. The white split cloud, orange/yellow disc and three drops retain their paths and colours. Its blue tile is the adaptive background, with Android applying the outer mask; foreground positioning accounts for the adaptive safe area. The same foreground supplies the monochrome layer. The icon is used by Android's launcher/app identity surfaces, with no in-app menu logo added. Colour rendering was checked in Android app info; themed tint rendering was not separately exercised. [Adaptive-icon design reference](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive).

The user's follow-up was included before delivery: both forecast scales now put precipitation immediately beneath the time/date row, then the weather symbols and temperature, then wind. Daily temperature highs connect across adjacent days as one line, lows as another, with a faint band between them. Numeric labels and partial-day markers remain. Missing ranges reset both connections so missing values do not become a continuous forecast. All sections retain their shared scrolling and UTC interval semantics.

Executed checks for the final combined change:

- `build.ps1` ran `testDebugUnitTest`, `lintDebug`, `assembleDebug`: **BUILD SUCCESSFUL**. **39 unit tests passed**, zero failures/errors; no new tests were added for these reversible rendering/resource changes.
- Lint: **zero errors, 14 existing warnings**.
- Updated APK installed with `-r` on isolated API 37 `emulator-5556`; final hourly and daily layouts were inspected. Precipitation's heading was above temperature in the accessibility hierarchy, the date/time row was immediately above precipitation, and daily high/low curves and partial-value stars were visible.
- Smoothed live radar was captured at observation 11:55 local time. Labels and point markers remained sharp while the observation pixels were visibly softened.
- Android app info displayed the supplied cloud/disc/drops icon correctly on its circular blue tile. The original SVG and the native conversion preview were visually compared.
- No fatal AndroidRuntime exception appeared during the interactions. The phone and other connected emulator were untouched; the isolated test emulator was closed afterward.
- Final APK signature verification passed using the existing separate development identity. APK SHA-256: `2cb17335294612bc5312c808cc630d3440c964258e2480d052e6b1c5d8884a7b`.
- Captures: `docs/screenshots/radar-smoothed.png`, `launcher-app-info.png`, `launcher-icon.png`, `forecast-precipitation-first-hour.png`, `forecast-precipitation-first-day.png`.

The earlier Android HTTP/cache integration suite was not rerun for this display-only change. Physical Samsung review and the previously documented live radar-analysis limitations remain pending.

## Cloud Breaker rename and reference-inspired panels — 23 October 2026

The latest user-supplied reference supersedes the earlier probability-bar preference. The forecast now uses a charcoal/blue-grey palette and three distinct rounded panels. The precipitation panel contains timestamps, outline cloud/sun symbols, a pale chance line with dots and per-point percentages, plus blue amount bars and exact millimetre labels. Temperature and wind appear in their own aligned panels below. Daily highs/lows remain separate connected temperature lines; daily chance remains explicitly maximum hourly (`Max/h, %`). Missing probability breaks the chance line; unknown amounts remain dashes, with zero reserved for a true reported zero. Existing UTC intervals, calendar-day aggregation and source data are unchanged.

No round planner, round summary, round highlighting or course tab was added. The previously requested clock/calendar scale controls, forecast/radar switch, refresh/now controls, smoothed radar and supplied adaptive icon remain. All three panels share a horizontal scroll offset and cell width; the selected-hour inspection is not an activity window.

The app label is now **Cloud Breaker**, Gradle project `CloudBreaker`, primary output `dist/CloudBreaker.apk`. The namespace/application ID remains `dev.kalle.discgolfdrizzle`, and the original project development key, preferences and caches are retained for update compatibility. Android and the app's settings display the new name; HTTP identification and the optional probe use `CloudBreaker/0.1` with the same genuine MET contact. `install.ps1` selects the new APK; the build also refreshes `dist/DiscgolfDrizzle.apk` to preserve older local download links. The workspace folder and historical verification entries keep their original names.

Executed verification:

- Final `build.ps1`: `testDebugUnitTest`, `lintDebug`, `assembleDebug` all completed **BUILD SUCCESSFUL**. **39 JVM tests passed**, zero failures/errors (23 weather, nine motion, five aggregation/scale, two palette). No UI implementation-mirroring tests were added for this reversible restyle.
- Lint: **zero errors, 14 existing warnings**.
- Updated the isolated API 37 `emulator-5556` using `adb install -r`; Uppsala and actual previously cached data remained available. Inspected hourly and daily panels, their separate chance/mm legend, symbols inside precipitation, connected daily high/low lines below and separate wind section.
- A settled swipe starting inside the temperature panel changed the shared forecast timeline from about 12:00 to 15:00/16:00. Temperatures, weather symbols, chance/amount and wind remained aligned. Large font scaling at **1.3×** was inspected and then restored to 1.0; the screen remains vertically scrollable when content exceeds the viewport.
- Android app info displayed **Cloud Breaker** with the supplied launcher icon. `aapt dump badging` confirmed label `Cloud Breaker` and unchanged package `dev.kalle.discgolfdrizzle`, version `0.1.0`.
- `apksigner verify --print-certs` succeeded with unchanged certificate SHA-256 `276b2608bf449d8673691a1d646357115c6984ac902625aed5b3a51116ea78fd`. Its historical certificate CN is intentionally unchanged.
- APK: **26,878,311 bytes**; SHA-256 `3bee455a2b18ff866f2691aa1f4368ca3134e933000bed1103c77d4b33d192b2`. The CloudBreaker and DiscgolfDrizzle output copies have identical hashes.
- No fatal AndroidRuntime exceptions appeared. The final installed APK was reopened after the Android package-update transition. Only the isolated test emulator was operated; physical phone installation and other connected devices were left untouched.
- Captures: `docs/screenshots/cloud-breaker-hour.png`, `cloud-breaker-day.png`, `cloud-breaker-scrolled.png`, `cloud-breaker-large-font.png`, `cloud-breaker-app-info.png`. These show actual emulator weather, not mock production data.

The source/cache HTTP integration suite was not rerun for the visual/name revision. Physical Samsung review and the previously documented radar coverage/motion limitations remain pending.

## Header scale controls and sunrise/sunset — 23 October 2026

Moved the 48 dp Hour/Day controls to the location header and added small text labels. Forecast/Radar, refresh and now retain their bottom positions. Removed the separate bottom scale row to reclaim 48 dp for weather content. Solar annotations use a reserved lane inside the existing 184 dp precipitation canvas, with actual event time above a rising/setting sun icon and a subtle time-position guide. No extra panel height was added.

Open-Meteo's current official Forecast API documentation was checked and a live Uppsala request with `daily=sunrise,sunset`, `timeformat=unixtime` and Stockholm timezone succeeded. `daily_units` returned `unixtime` for both fields. Its five-day solar subset is preserved in `fixtures/open-meteo-solar.json`. Solar data shares forecast fetch metadata and is retained in HTTP/history caches; older saved forecasts without it remain supported.

Executed only focused checks, following the user's request to prioritize delivering features:

- `gradlew.bat testDebugUnitTest --tests dev.kalle.discgolfdrizzle.SolarEventTest assembleDebug --console=plain`: **BUILD SUCCESSFUL**. Three tests passed: provider UTC/local-time preservation and ordering; absent/null/zero solar events; fractional hourly/calendar-day positions across the 25-hour autumn DST day.
- Both `dist/CloudBreaker.apk` and the compatibility copy were refreshed. Main APK: **26,436,132 bytes**, SHA-256 `05c645d4dffb6909a76afd75598be49a78c6c09a1a41bbdd448b4dd2e96d54c8`.

The complete test suite, lint, emulator visual review and device installation were not repeated for this revision. Wind visibility on the user's phone remains for their review; larger fonts and smaller displays can still use the existing vertical scrolling. Previous screenshot entries show the earlier control layout.

## Inline solar markers, current hour and week — 23 October 2026

Removed the reserved solar annotation lane and restored the plot baseline to 30 dp above the canvas bottom. Solar clock/icon pairs now fit in the gaps beside bars within the plot and move higher when chance is low. Faint guides retain the exact event-time positions. Current-hour columns use a subtle blue background across hourly weather, precipitation, temperature and wind; the timestamp is accented with no added visible label. This is independent of tap selection. The header shows the current Stockholm ISO week (`V43`) immediately left of the unchanged Hour/Day controls, with no explanatory text.

Final `build.ps1 -SkipChecks`: **BUILD SUCCESSFUL**, both dist APK copies refreshed. These changes affect drawing/layout only; no provider/time aggregation changes were made. No additional test suite, lint, emulator sweep or phone installation was performed, following the user's delivery preference. The precise marker placement and highlight are ready for their device review.

## Saved locations, name search and phone location — 23 October 2026

The location header now opens an anchored dropdown with name search, Current location first, the saved favourite next and other saved matches below. Remote search results include region/country and save/select on tap. Star/pencil actions choose a favourite and rename/delete saved places. At least one saved fallback remains. One versioned private preference document retains the collection, selection, favourite and last actual phone fix; the earlier name/coordinate preferences migrate without a compulsory location screen. The last pick controls startup independently of favourite ordering.

Search uses the official Open-Meteo/GeoNames geocoding endpoint, UTF-8 query encoding, two-character minimum, 400 ms debounce, cancellable requests, ten results and a separate one-day cache. Current location requests Android coarse/fine foreground permissions together only after user selection; approximate access is accepted. A native one-shot fix is bounded to 25 seconds and cancelled on backgrounding or selecting another place. Reopening and manual refresh update the selected current fix. Permission/service/fix failure preserves usable weather; old saved current fixes are identified after 15 minutes. No background location permission, tracking service, backend or additional API key was added. Stockholm display time and Swedish radar coverage remain unchanged.

Executed focused verification:

- Live Uppsala geocoding request succeeded with Swedish names and disambiguating counties/country. Its actual three-result response is preserved as `fixtures/geocoding-uppsala.json`.
- Final `gradlew.bat testDebugUnitTest --tests dev.kalle.discgolfdrizzle.LocationsTest assembleDebug --console=plain`: **BUILD SUCCESSFUL**. Eight location tests passed, zero failures/errors: legacy migration and malformed-state fallback; last-selection/favourite independence and serialization; renamed-place deduplication; deleting a selected favourite and protecting the fallback; current-fix/selection persistence; deleted/invalid-selection recovery; real provider parsing; missing/malformed/error search responses.
- Isolated API 37 `emulator-5556`: opened the header dropdown; searched Sundsvall; selected and saved its real result; observed its weather; chose it as favourite and verified it immediately followed Current location. Renamed it to North; force-stop/reopen restored North directly and retained the favourite/list.
- Chose Current location with no prior permission; Android showed its runtime precise/approximate permission dialog. Denied access and confirmed North weather remained usable with an actionable message. Retried, granted foreground access, supplied an explicit emulator Uppsala GPS fix, and observed Current location in the header. Its actual fix coordinates/timestamp and selected ID were persisted while the saved places/favourite remained intact. This is an emulator location test, not a physical phone fix.
- Captures: `docs/screenshots/location-picker.png` and `locations-saved.png`; the latter shows Current location, favourite North and Uppsala in order. Existing forecast panels, header week/scales and wind remain in place. No app AndroidRuntime fatal exception was observed during this flow.
- Final APK: `dist/CloudBreaker.apk`, **27,137,091 bytes**, SHA-256 `1c338a326222f54c42256dcb2f000d3c5dfded848b14616835546af0921375c0`. The compatibility APK was refreshed from the same assembled output.

The full weather suite, lint sweep and HTTP integration runner were not repeated for this feature, following the user's faster-delivery preference. The final resume/manual-location-refresh refinement was compiled and the focused tests rerun after the UI smoke check. Approximate-only permission, disabled services/timeouts and legacy Android location callbacks remain for broader device review; no physical-phone checks are claimed. The isolated emulator was closed afterward. The connected phone and other emulator were untouched.

## Highlight alignment and reopening position — 23 October 2026

The timestamp/weather and wind rows previously rounded every 60 dp cell separately, while Canvas charts used fractional pixel widths. At 420 dpi that meant 158 pixels per row cell versus 157.5 pixels per chart cell, accumulating a visible horizontal offset by evening. All sections, hit testing and scroll targets now share the same whole-pixel column width. Daily cells use the same measurement rule.

On launch or resuming after the hour changes, hourly navigation places the current hour second from the left. One previous-hour column is retained before local midnight so 00:00 can also appear second. Resume updates the displayed clock immediately; foreground clock ticks do not reset browsing. Same-hour reopening retains the browsed offset. Return-to-now uses the same previous/current positioning. Daily browsing remains independent.

Executed checks with the existing JDK 21 / SDK 36 toolchain:

- `testDebugUnitTest --tests dev.kalle.discgolfdrizzle.HourlyNavigationTest --tests dev.kalle.discgolfdrizzle.ForecastScaleTest`: nine tests passed, zero failures. Navigation fixtures cover hour changes, midnight context, the duplicated autumn hour and clamped missing context; existing scale tests cover weather interval/sample alignment and calendar-day aggregation. The focused tests were rerun after the resume-clock refinement.
- Final `build.ps1 -SkipChecks`: **BUILD SUCCESSFUL**. Both dist APKs refreshed: **27,143,167 bytes**, matching SHA-256 `899be10b4e443d11cc4c7ecd131eee7fcfdb4393c77dfc823c1712421de8da6a`.
- Isolated API 37 `DrizzleTest` emulator on port 5556, 1080×2400 / 420 dpi: update installed successfully; visually inspected aligned current-hour shading across timestamp/weather, precipitation, temperature and wind. At a simulated 23:32, the first two columns were 22:00 and highlighted 23:00. After backgrounding and advancing the emulator across midnight, the first two columns were 23:00 and highlighted 00:00. UI bounds confirmed identical 158 px columns with current hour in `[221,379]` in each case.
- Swiped forward from a lower panel, backgrounded/reopened within the same simulated hour and compared timestamp bounds: browsing stayed unchanged. Return-to-now restored 23:00 / 00:00 as the first/second columns. No crash-buffer entries were observed.
- Captures: `docs/screenshots/hour-alignment-resumed.png` and `hour-alignment-midnight.png`. These demonstrate simulated emulator clock transitions using provider forecast/cache data, not observations of future weather. Emulator clock/automatic-time settings were restored and the isolated emulator closed.

No full-suite/lint sweep or physical Samsung installation was performed. The user's other running emulator was left unchanged.

## Civil dusk, rounded highlights and tester APK — 24 October 2026

Version **0.1.1 / code 2** includes a calculated civil-dusk marker (moon outline and clock time), a compact **Rain/snow, mm** legend, and rounded current/selected-hour highlights across all three forecast panels. The precipitation highlight is continuous behind its timestamp/weather and plot rather than separate square rectangles. Daily columns expand with font scale; sunset and dusk use separate vertical positions beside the bars, retaining their actual-time guides.

Civil dusk is the descending geometric solar-altitude crossing at -6 degrees, calculated with NOAA/Meeus Julian-century equations for the selected coordinates and the actual Stockholm calendar day. It is regenerated off the main thread for new responses and old history; cached solar fields accept both old two-field and new three-field events. Provider sunrise/sunset remain separate. Source details explain that this is a daylight guide, not moonrise/phase or a cloud/tree-adjusted visibility prediction. No new network provider, permission or background work was added.

Executed evidence:

- Official USNO reference response fetched for Uppsala, 24 October 2026, explicit UTC+2, and retained as `app/src/test/resources/fixtures/usno-uppsala-2026-10-24.json`. USNO civil dusk is 17:59; the local calculation agrees within two minutes. This is a reference ephemeris, not invented live weather. Reference request: https://aa.usno.navy.mil/api/rstt/oneday?date=2026-10-24&coords=59.8586,17.6389&tz=2
- `gradlew.bat testDebugUnitTest --tests dev.kalle.discgolfdrizzle.SolarEventTest --tests dev.kalle.discgolfdrizzle.ForecastScaleTest assembleDebug --console=plain`: **BUILD SUCCESSFUL**, eleven tests, zero failures/errors (six solar, five forecast-scale). Covers independent dusk reference, seasonal/latitude differences, Uppsala midsummer crossing, Sundsvall/polar no-crossing cases, DST days, old-cache event regeneration without duplicates, and existing precipitation interval/daily aggregation. An initial test incorrectly assumed Uppsala had no midsummer civil dusk; the fixture was corrected to Sundsvall and the focused checks passed.
- Final UI spacing refinement: `build.ps1 -SkipChecks` **BUILD SUCCESSFUL** using the existing JDK 21 / SDK 36. The two normal dist paths and the versioned tester copy contain identical bytes.
- Isolated API 37 emulator `DrizzleTest`, serial `emulator-5556`, 1080x2400 / 420 dpi: update installation succeeded, then inspected rounded current-hour columns, hourly sunset/dusk together, daily solar markers and 1.3x-font layout with actual forecast/cache data. The final larger-font daily layout retains distinct sunset/dusk labels beside the bars. Font scale restored to 1.0 before closing this isolated emulator. No crash-buffer entries were observed. Existing `emulator-5554` was untouched; no physical phone was operated.
- Final `apksigner verify --print-certs` passed, retaining certificate SHA-256 `276b2608bf449d8673691a1d646357115c6984ac902625aed5b3a51116ea78fd`. `aapt dump badging` confirmed package `dev.kalle.discgolfdrizzle`, version code 2 / name 0.1.1, minimum SDK 28.
- Shareable file: `dist/CloudBreaker-0.1.1.apk`, **27,405,546 bytes**, SHA-256 `5047079f6f41d3e02a3164551c1b1f60d7b7aa9b9fc5cfb4eea0fa6364e5c031`. `dist/CloudBreaker.apk` and `dist/DiscgolfDrizzle.apk` have the same hash.
- Screenshots: `docs/screenshots/rounded-highlight.png`, `civil-dusk-hour.png`, `civil-dusk-day.png`, `civil-dusk-large-font.png`.

Full-suite/lint and physical Samsung/tester installation checks were not repeated for this small change. The tester can install the signed APK directly on Android 9+, allowing installation from the app used to open it. Android Studio/account setup is unnecessary. Existing radar coverage/motion limitations remain as previously recorded.

## Data-driven Rain/Snow label correction — 24 October 2026

The literal combined label was a misunderstanding. Version **0.1.2 / code 3** now shows **Snow, mm** when visible hourly/daily columns contain positive snowfall or an instantaneous snow weather code; otherwise **Rain, mm**, including unknown type. Horizontal browsing updates the legend from actual visible column bounds. Amounts remain total water equivalent and missing values are preserved. Source details retain the explanation for mixed precipitation. The unrelated daily-notification settings field again uses its full original `Precipitation` wording, without abbreviation.

- `testDebugUnitTest --tests dev.kalle.discgolfdrizzle.PrecipitationLabelTest --tests dev.kalle.discgolfdrizzle.ForecastScaleTest assembleDebug`: **BUILD SUCCESSFUL**, nine tests, zero failures/errors. Four new label cases cover rain/dry/unknown fallback without invented amounts, snow/mixed precipitation, off-screen/boundary behavior, and instantaneous snow-code alignment; five existing scale checks remain green.
- APK assembly, `apksigner verify --print-certs` and package/version checks passed. Unchanged package and signing certificate; code 3 / version 0.1.2, Android 9+.
- `dist/CloudBreaker-0.1.2.apk`, main and compatibility APKs have identical SHA-256 `d49237af80dff3d08f881d052d6b8b11d92ba8b8e2b2f1f21f286f8a8fe05119`.
- No new emulator/full-suite/lint or physical-device sweep was run for this small wording/selection correction. Earlier screenshots show the superseded combined label.

## Separate Studio and compressed-download APKs — 24 October 2026

Version **0.1.3 / code 4** implements the requested permanent split. Android Studio uses `debug`, explicitly retaining uncompressed DEX. A separate `share` build type inherits debug/signing and enables `variant.packaging.dex.useLegacyPackaging` only for share. No R8, resource stripping, ABI filtering or app feature changes were introduced. Both variants keep the existing application ID, version and persistent project signing key.

`build.ps1` now assembles share for downloads (retaining debug unit-test/lint tasks when checks are enabled), then publishes main, compatibility and versioned APK copies. No outer ZIP is produced or required. AGENTS.md, README and architecture notes retain this user preference for future work.

Executed evidence:

- `gradlew.bat assembleDebug assembleShare --console=plain`: **BUILD SUCCESSFUL** using the existing JDK 21 / SDK 36. Updated `build.ps1 -SkipChecks`: **BUILD SUCCESSFUL**, all share tasks up to date and download copies refreshed.
- ZIP-entry checks inspected every classes*.dex: debug has **26,076,100 bytes stored as 26,076,100 bytes** (all DEX uncompressed); share has **26,076,076 bytes stored as 9,994,570 bytes** (all DEX compressed). APK sizes: debug **26,694,943 bytes**; share **10,622,239 bytes**. The small code-size difference is the generated build-variant metadata.
- `apksigner verify --print-certs` passed. Same certificate SHA-256 `276b2608bf449d8673691a1d646357115c6984ac902625aed5b3a51116ea78fd`; aapt verified package `dev.kalle.discgolfdrizzle`, code 4 / name 0.1.3, SDK 28 minimum / 36 target.
- Download `dist/CloudBreaker-0.1.3.apk`, primary `dist/CloudBreaker.apk` and compatibility `dist/DiscgolfDrizzle.apk` have identical SHA-256 `f72fa6103741c1ae55ef4d8ff826128d5b4e70b58ffbab5044dedb0fd9e92a18`.
- Isolated API 37 `DrizzleTest` emulator, `emulator-5556`: updated the existing app to compressed share using install -r; launch succeeded and saved `settings.xml` remained identical. Switched back to uncompressed debug via install -r, launched successfully, and settings remained identical again. Reinstalled final share and cold-launched successfully. The final settled UI displayed Uppsala, Rain mm, forecast values, temperature and wind with no crash-buffer entries. Initial UI dumps raced installation/loading and were retried after the screen settled. Final screenshot: `docs/screenshots/compressed-share.png`.
- Existing emulator-5554 and the connected Samsung were not operated. The isolated emulator started for this check was closed afterward.

No new weather/calculation tests were needed for a packaging-only change, and the full test/lint suite was not repeated. Physical-phone installation and performance remain for user/tester review. This establishes successful assembly, DEX compression separation, update compatibility and launch; no measured startup-speed claim is made.
