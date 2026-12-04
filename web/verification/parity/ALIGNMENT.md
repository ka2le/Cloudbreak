# Bounded Android contract alignment — 4 December 2026

The initial source-based pass was followed by an evidence pass using the owner's actual Android session and original PNG captures. Android source/callers plus observed runtime behavior are the authority. The alignment agent did not operate an emulator or personal browser; the owner retains final comparison/publication responsibility.

## Native evidence inspected

All originals under `E:/Codex/DiscgolfDrizzle/.tools/cloudbreak-web-parity/android/`: `01-hourly.png`, `02-hourly-browsed.png`, `03-daily-confirmed.png`, `04-settings-confirmed.png`, `04-settings-expanded.png`, `05-sources.png`, `06-radar-confirmed.png`, `06-radar-scrubbed.png`, `07-places.png`, `07-place-search.png`, `08-place-edit-keyboard.png`, `08-place-edit-after-ime-back.png`, `09-place-done-confirmed.png`. Transitional/diagnostic images and the launch splash were excluded.

Owner provenance: Cloudbreak APK 0.1.17 (18), UI/locations/app Gradle matching remote `9a30996`; dedicated API 36 AVD, 1080 × 2400 pixels, density 440 (2.75), font scale 1, dark upright portrait, Europe/Stockholm. Real public Uppsala/Knivsta forecasts, SMHI and MET; generic saved Knivsta renamed Practice park. No phone/account content. The owner's native session has ended and the shared capture lease was released. Captured weather is historical, not a current forecast.

Observed native contracts: wind swiping synchronizes all panels; Hour/Day stays in the header; Settings defaults to about half height, expands upward through its handle to natural/viewport height, then collapses on Back before dismissing on another Back. Sources uses the same sheet. Native picker opens without the keyboard; focused search and rename use the IME. First Back during rename hides the IME and exits editing while retaining the picker. Done also exits editing. The owner observed immediate rename/favourite selection, radar scrub/play/latest behavior, and persisted Practice park after restart (the final splash PNG is not evidence of the reopened weather screen).

## Native contracts applied

- `Ui.kt:134` (`DrizzleApp.closeLocations`) clears place search on picker dismissal; choosing Current location closes the picker before requesting/fetching the fix.
- `Ui.kt:711` (`LocationMenu`) exits inline name editing on first dismissal and leaves the picker open. Nonblank edits persist through `Data.kt:267`; blank drafts do not erase the working name. Enter/Done finish editing.
- `Locations.kt` (`LocationBook.remove`) retains a saved fallback and chooses the first remaining favourite/selection when the selected favourite is removed. Existing web-local Undo and portable drafts remain available.
- `Ui.kt:321` (`WeatherForecast`) highlights the current hour only in Hour scale. Selection comes from precipitation timestamps/chart; Temperature and Wind remain synchronized browsing surfaces.
- `Ui.kt:645` (`RadarPanel`) preserves a selected observation timestamp, follows new observations through Latest, and plays at 650 ms. Regional labels, selected green marker, grid divisions and north/scale placements follow its drawing contract. Location, Return to now and Latest use native `Glyph("now")` construction.

## Actual-image follow-up changes

- Main geometry at a 393 × 800 CSS-pixel viewport (approximate Android content after excluding OS bars): header 58, outside rain legend 44, precipitation panel 302, temperature panel 160, wind panel 134. Corrected the inline SVG's extra baseline gap; wind SVG/highlight is 78 high, speed baseline 45 and gust baseline 69. Preserved the owner's continuous precipitation highlight and temperature bands/colors.
- Header/location and Radar heading use the native on-background tone; native action glyphs use 22 pixels (scale remains 19) and radar Play is filled. Radar text-row line heights follow native 24-pixel rows.
- Removed the web-only Settings X. A 48-pixel accessible handle supports mouse/touch dragging, tap/Enter/Space expansion, and ArrowUp/ArrowDown. Settings defaults to a maximum of 50dvh; expansion is constrained by content/viewport, and small sheets retain natural height.
- Sheet content scrolls independently beneath the handle. Upward drag expands; downward drag collapses an expanded sheet and dismisses a partial sheet. Escape and browser Back collapse expanded state before dismissing partial state. Browser Back integrates with the owner's overlay history and restores that entry on collapse. Scrim dismisses. No additional visible toolbar or duplicate fullscreen action was added.
- Fullscreen remains one Settings action. Browser-data backup/import, source-view flow, chart browsing, selected place and name drafts remain intact. Fresh opening resets sheet content to its top after the dialog is visible, avoiding a hidden-dialog stale-scroll issue.
- Updated `journey.mjs` to close Settings through Escape instead of the removed X. The owner runs the final journey after cleanup.

## Focused browser execution

All checks used fresh isolated Playwright Chromium on the owner's `http://127.0.0.1:4347/Cloudbreak/`; no personal browser/profile. Public-provider access used narrowly authorized execution.

Initial pass: seven saved-place checks passed (rename Escape; retained blank draft; outside rename dismissal without underlying action; deletion fallback; Undo; cleared dismissed search; immediate Current location dismissal). The location callback was synthetic and does **not** verify permission/hardware/fix. Two real-SMHI checks passed: selected timestamp stayed stable while new frames loaded, and Latest selected the newest loaded frame. No browser page errors.

Actual-image follow-up: seven grouped checks passed for exact main heights, natural drag expansion/two-step Escape, browser Back/history restoration, downward drag collapse/dismiss, Sources scrolling beneath a stable handle, and compact 873 × 393 limits/scrim dismissal. Three forecast chart offsets remained 900 pixels through sheet operations. Default portrait sheet was 400 pixels high; expanded Settings used its natural ~513-pixel content height, while long Sources expanded to the 800-pixel viewport. Portrait sheet spans the full 393-pixel width. Fresh compact reopening starts at scroll position zero. Standard Chromium touch-input emulation also expanded the sheet through a real browser touch gesture on the handle. No browser page errors. Changed JavaScript and journey syntax checks passed.

Local evidence: `.tools/cloudbreak-web-parity/alignment/results.json`, `radar-results.json`, and `alignment-native-followup/results.json`. Original web comparison PNGs are alongside these results (`hourly`, `settings-partial`, `settings-expanded`, `sources-scrolled`, `compact-settings`). Disposable harnesses/fixtures/captures are excluded from the shipped website.

## Handoff to cleanup and owner

The owner has native runtime evidence and performs the final native/web comparison. The different cleanup agent should use the actual picker/editor/source captures above, preserve all native controls, and finish only the assigned presentation/flow cleanup. Some source-only differences from the initial pass were already corrected by the owner (picker focus/Clear search/attribution, inline detail length and solar placement); do not reintroduce them. Native scheduled notifications remain intentionally excluded; browser backup remains within agreed scope. Native old MET rates are dimmed while web suppresses them; this pass did not alter that weather-integrity policy.

Real mobile browser IME behavior and phone location permission/fix remain outside this desktop-browser check. No Android changes, commits, pushes, full-suite reruns or emulator operations were made by this pass.
