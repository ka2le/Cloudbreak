# Fog icons and tap labels — 0.1.12, 25 November 2026

## Tooltip correction — 0.1.13

Supersedes the dialog interaction described below. A small native Compose popup now anchors the meaning label to the icon. It has no dimming or buttons and remains until an outside tap. The non-focusable popup watches outside touches without blocking the underlying chart/control. Positioning fits the tooltip within the window and flips it below the icon when necessary. Existing icon targets/drawings and weather descriptions are retained; the label is a polite accessibility live region.

Executed `assembleDebug --console=plain --max-workers=2` and `build.ps1 -SkipChecks`: both final builds passed. A missing semantics import was corrected before the passing builds. No new tests or broader suite/lint sweep for this presentation-only change. Native rendering, outside-tap/scroll behavior and Samsung review remain pending after the earlier emulator startup failure; no new device check is claimed. Version 0.1.13/code 14; standard debug and compressed share packaging remain as before.

## Original fog-icon revision — 0.1.12

Changes were made in `E:\Codex\DiscgolfDrizzle`. The supplied `screenshots/fog-icons-preview.png` is the reference, retained unchanged. The chart uses native drawing rather than embedding a screenshot. Regular fog (45) has mist bars; freezing fog (48) adds a six-armed snowflake between split bars. Fog bars are omitted when a valid precipitation-type override renders a rain/snow symbol. Freezing fog is never inferred from air temperature.

All hourly/daily chart weather symbols have a 48 dp clickable area around their existing 30 dp drawing. Tapping opens a short meaning dialog with Close and standard outside/Back dismissal. Its description follows the rendered precipitation interpretation while preserving freezing drizzle/rain and thunderstorm details. Timestamp and plot taps retain column inspection. Notifications distinguish fog and freezing fog with `🌫️` and `🌫️❄️`.

Executed with the existing neighboring JDK 21 and SDK 36:

```powershell
./gradlew.bat testDebugUnitTest --tests '*WeatherSymbolDescriptionTest' --tests '*PrecipitationTypeTest' --tests '*DailyForecastTest' assembleDebug assembleDebugAndroidTest --console=plain --max-workers=2
./build.ps1 -SkipChecks
```

- 29 tests passed: 4 description checks, 12 precipitation-type checks, 13 daily-forecast checks. The checks cover distinct fog codes/glyphs, comparison overrides, unavailable codes and retained freezing/thunderstorm labels.
- Debug, Android-test and share builds passed. An earlier test invocation ran while final label/glyph edits were being made and failed two comparisons against the earlier compiled code; the final command above rebuilt those sources and passed.
- `apksigner verify --print-certs` passed; SHA-256 certificate remains `276b2608bf449d8673691a1d646357115c6984ac902625aed5b3a51116ea78fd`.
- All four share DEX entries are ZIP-compressed; all four debug DEX entries remain uncompressed. Main, versioned and compatibility share APKs match SHA-256 `8ed8854afc2285ca25b83f7e6473c5f5772c474e0d8b66c01969ab8039f37fc7`.

The isolated API 37 emulator briefly booted and then exited; a second startup exited with code 1. No final native rendering or tap interaction result is claimed. The icon instrumentation preview now renders rain/fog/freezing fog when a working emulator is available. Pending: inspect at chart size; tap and dismiss icons in both scales; check that swiping icons still scrolls all panels and timestamp/plot taps retain details; check TalkBack access and the physical Samsung. No physical-phone installation, data reset, full test suite or lint sweep was performed.
