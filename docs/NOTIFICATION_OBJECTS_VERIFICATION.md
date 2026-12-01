# Notification objects — verified 26 October 2026

Version 0.1.8 (code 9), package `dev.kalle.discgolfdrizzle`.

## Delivered behavior

- Six independent nullable positions: title left/center/right and text left/center/right. Every object is accepted at every position, including repeated objects with independent options. Empty positions retain their alignment.
- Defaults: three configured timed temperature/weather title objects; rain amount + highest hourly chance, full-calendar-day min–max, and callout-span change versus yesterday in the text row. Zero change remains `±0°C`.
- Expanded row is an ordered list, empty by default, never inflated into compact notifications. Add/edit/clear/reorder list items. Android retains its overall notification height limit.
- Objects: timed temperature/weather (time, mode, window, separate temperature/icon visibility), combined/separate precipitation/chance, min–max, yesterday change, mean wind/gust, midday weather icon, place, date, Emoji-vibe and short advice. Units and component visibility can be configured where relevant.
- Emoji-vibe offers 1–4 icons; advice offers 1–3 priority items. Both remain unplaced by default. Compact advice uses the highest-priority short cue; expanded values/list show full selected text. Personal cue thresholds are editable. No new provider, service, background fix, fabricated history or confidence percentage was introduced.
- Short section/card labels and controls only. Explanations live behind tapping section/dialog titles or delivery details. Daily forecast settings open as a full-height sheet; other sheets retain their prior behavior.
- Schema 4 retains existing opt-in/time/edited callouts/custom legacy fields. Legacy overflow goes to the expanded list. Unknown future objects can be skipped without resetting other positions or opt-in. Source/fetch/phone-fix metadata remains in delivery details, which describe placed object times rather than hidden old defaults.

## Executed checks

- **50 focused JVM checks passed:** DailyForecastTest 13, DayPartsTest 13, TemperatureChangeTest 8, NotificationObjectsTest 16. Covers all 12 types at every one of six positions, defaults, migration/options/round-trip, duplicate objects, list ordering, unknown types, configured comparison spans, min–max, probability/amount separation, DST, missing/partial data, snow/rain/wind/clothing cues and compact/full advice.
- **22 native RemoteViews checks passed on the final compressed share APK:** compact/expanded × 200/240/300 dp widths × 1.0/1.3/1.5 font scales, plus rain moved to title centre, an expanded list and empty positions. Nonempty cells retain every character without ellipsis or glyph overflow. Slots stay separate and centred. Expanded-list views are absent while collapsed.
- **25 native notification checks passed:** actual posting, permission/channel, persisted/network-constrained scheduling, generation/cancellation/duplicate guards, source metadata and real view inflation. These tests use deterministic fixture weather and restore the original preferences afterward; they are not overnight-delivery evidence.
- Debug, Android-test and share APK assembly succeeded. `lintDebug` passed with **zero errors, 20 warnings** (toolchain/resource/deprecation/style suggestions); no broad existing JVM suite was requested/repeated.

## Emulator interaction and visual evidence

On the already-running API 37 emulator (`emulator-5554`), with update installs preserving data:

- Inspected the [final minimal editor](screenshots/notification-slots-editor-final.png), including real forecast preview and short labels.
- Tapped the object dialog title: its [explanation appeared as a popup](screenshots/notification-slot-help.png), with no persistent explanatory paragraph in the editor.
- Selected Rain for title centre, saved, checked the [actual preview](screenshots/notification-rain-title-centre.png) and verified the persisted `RAIN` type after stopping/restarting the emulator app.
- Added Emoji-vibe to the expanded list, selected a four-icon maximum, and inspected the [expanded preview](screenshots/notification-expanded-vibe.png). The displayed icon count follows actual triggered conditions, up to the selected maximum.
- Reset the emulator layout afterwards; persisted types were `DAY_PART,DAY_PART,DAY_PART,RAIN,RANGE,CHANGE`, with zero expanded items.
- Inspected a [native compact layout rendered from explicit test fixtures](screenshots/notification-slots-check.png). This is a layout fixture, not live weather.

No physical-phone operation, uninstall, data wipe or ADB authorization reset occurred. Samsung layout/emoji rendering, actual overnight delivery/Doze and Android Studio button-click review remain pending.

## Build/package evidence

- Share APK: **11,222,345 bytes** (about 11.22 MB), all four DEX entries compressed.
- Debug APK: **28,047,061 bytes**, all four DEX entries uncompressed for Android Studio Run.
- `dist/CloudBreaker.apk`, `dist/CloudBreaker-0.1.8.apk` and `dist/DiscgolfDrizzle.apk` match SHA-256 `3BDC9F15742592871918CFAF28B31AEBBACB423D12297EA3AB45701A5F749D07`.
- APK signature verified with the established development certificate SHA-256 `276b2608bf449d8673691a1d646357115c6984ac902625aed5b3a51116ea78fd`.
- Open the compressed APK directly; no outer ZIP or extraction is needed. Existing application ID/key preserve phone data on update.
