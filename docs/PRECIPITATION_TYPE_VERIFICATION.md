# Rain/snow comparison — 0.1.10, 23 November 2026

The Uppsala investigation found Open-Meteo itself reporting rain/drizzle and zero snowfall during near-freezing hours; the app was not converting precipitation according to temperature. A same-day MET response reported `lightsleet` while the app discarded its weather symbol and retained only precipitation rates. That was a live provider disagreement, not proof of local observed phase. A separate notification bug always preferred rain over snow when choosing representative wet evidence.

## Behavior delivered

- Preserve MET next-hour symbols and their actual valid intervals, separately from the two-hour instantaneous rate series. Rain/snow disagreement in either direction, sleet from MET or mixed components use the new mixed icon; matching types retain rain/snow. No temperature rule is introduced.
- Require usable MET coverage and update/fetch ages at most 15 minutes; unknown/missing symbols and unrepresented times cannot establish agreement. Current-hour comparison uses the current instant; future-hour comparison uses its start, and daily symbols still use noon. The comparison does not extend a one-hour symbol over the whole rate horizon or a whole calendar day.
- Keep raw Open-Meteo codes/history and all amounts, probabilities, temperatures and wind unchanged. Settings and selected-column/accessibility details explain sources, disagreement and MET valid/update/fetch times. A mixed icon is not a claim of observed sleet.
- Notifications and preview compare the same sources, preserve mixed rain/snow within a callout, and retain existing placement/settings. Notifications use a combined rain/snow glyph pair. Delivery makes one optional MET request and falls back on failure; no recurring background polling is added.
- Version 0.1.10/code 11, same package/key. Existing Studio Run instructions remain unchanged.

Download package verification: compressed share APK is 10,756,814 bytes; debug is 27,058,894 bytes. All four share DEX entries are compressed, while all four debug entries are uncompressed. `apksigner verify --print-certs` passed with the established SHA-256 certificate `276b2608bf449d8673691a1d646357115c6984ac902625aed5b3a51116ea78fd`. Main, versioned and compatibility dist files match SHA-256 `92793a0bdb28256b72ce11379cc68e15d3ccf5136847482e43ebe71b5294baee`.

## Executed checks

Existing neighboring JDK 21.0.12.1+1 and installed SDK 36. Commands:

```powershell
./gradlew.bat testDebugUnitTest --tests '*PrecipitationTypeTest' --tests '*WeatherTest' --tests '*ForecastScaleTest' --tests '*DayPartsTest' --tests '*DailyForecastTest' --tests '*NotificationObjectsTest' --no-daemon --max-workers=2 --console=plain
./gradlew.bat assembleDebug assembleDebugAndroidTest --max-workers=2 --console=plain
./build.ps1 -SkipChecks
adb -s emulator-5556 shell am instrument -w -e suite weather-icons dev.kalle.discgolfdrizzle.test/dev.kalle.discgolfdrizzle.PrototypeChecks
adb -s emulator-5556 shell am instrument -w -e suite notification-layout dev.kalle.discgolfdrizzle.test/dev.kalle.discgolfdrizzle.PrototypeChecks
```

- 82 focused JVM tests passed (12 new type tests, 23 Weather, 5 ForecastScale, 13 DayParts, 13 DailyForecast, 16 NotificationObjects); zero failures/errors. Cases cover agreement/disagreement, sleet variants, optional/missing fields, exact valid-period boundaries, minute-offset current-hour coverage, freshness expiry, unavailable coverage, no temperature cutoff, no modified raw quantities, actual-noon daily sampling, mixed components and both notification coverage modes.
- Debug and Android-test APK assembly passed. A test-preview Canvas constructor mismatch was fixed before the passing assembly. Intermittent local Gradle socket noise occurred; the final isolated test command completed successfully and its XML reports confirm all 82 tests passed.
- Updated this app/test package on existing emulator-5556 using `install -r`. The icon preview directly renders the chart's shared native drawing at 30 dp and enlarged size; [image](screenshots/precipitation-icons-0.1.10.png) visually inspected. It is explicitly marked TEST FIXTURE and never used by production weather. The 22 native notification layout checks passed (instrumentation code 0), using mixed symbols at 200/240/300 dp widths, 1.0/1.3/1.5 font scales, compact/expanded and swapped positions. These checks change no weather settings/history and need no foreground app activity.
- A separate read-only emulator could not start because of host disk space; the already running emulator was used for the noninteractive drawing/layout checks. No physical-phone installation or operation was performed.
- A real MET response captured on this date is retained in `app/src/test/resources/fixtures/met-nowcast-2026-11-23.json`; it reports cloudy, and verifies non-wet/unknown-phase handling. Existing captured MET data verifies real rain schema. Synthetic sleet/disagreement cases are explicit JVM fixtures, not live claims.

The final compressed share APK was then installed with update semantics on emulator-5556. Native icon rendering and all 22 mixed-symbol notification layout checks passed again on that final variant (instrumentation code 0). The saved preview orders rain, mixed and snow from left to right.

Full-suite/lint, full-screen visual regression, physical Samsung rendering and a live snow-event comparison were not repeated. MET remains a near-term second source; farther-ahead symbols use Open-Meteo alone.
