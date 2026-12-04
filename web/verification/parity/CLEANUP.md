# Bounded Android-first cleanup — 4 December 2026

This was a new independent cleanup pass after alignment, followed by a bounded actual-image cleanup after the owner completed Android inspection. Current Android `Ui.kt` callers, original native captures and the owner's observed runtime interactions are the authority. The cleanup agent did not operate an emulator or personal browser; the owner retains final native/web comparison and publication responsibility.

## Applied changes

- Location picker opens for browsing without focusing the text field or requesting a keyboard. Keyboard Tab reaches search; rename still focuses and selects the existing name. The permanent Close button became Android's query-only Clear search action within the search field. Header toggle, outside dismissal and Escape remain available. Native Open-Meteo / GeoNames attribution sits at the bottom of the picker.
- Selected forecast columns show two inline paragraphs rather than an extra detail card with its own Close button and repeated temperature/wind values. The first retains time/day, amount, chance, maximum-hourly notation and measured daily amount coverage; the second retains the available Open-Meteo weather/code source detail. It does not invent the native MET precipitation-type comparison, which is outside the existing web implementation.
- Solar clocks/icons use the native chance-aware placement and separate sunrise/sunset/dusk colours. Faint guides stay at the actual event times. Day scale no longer leaves the empty sticky-hourly-day overlay above its first weekday. The native `* Partial day` note is shown when a day contains incomplete values.
- The owner's final journey now dismisses the picker through its existing header toggle instead of the removed web-only Close button.

Static direct-provider logic, saved-data schema, backups, native app files and the existing single Settings fullscreen action were preserved. No staging, commit, push or deployment was performed by this pass.

## Executed changed-flow checks

Used a fresh isolated Playwright Chromium context through `browser-session.mjs` at the owner's `http://127.0.0.1:4347/Cloudbreak/`. No personal browser, phone or emulator was operated. Generic fixture places were disposable browser-local data only.

- Picker opening, keyboard Tab entry, query-only Clear, focus retention, provider footer, consecutive renames, editor dismissal and full picker dismissal passed.
- A blank rename draft survived the portrait-to-compact viewport transition. These checks cover browser focus/state, not an actual Android soft keyboard.
- Real public Open-Meteo forecast loaded in the narrowly authorized provider-network run. Hourly/daily selection rendered two inline detail paragraphs, measured daily coverage and `max/h` notation. Solar guide elements rendered. The first sandboxed provider run timed out; the authorized run passed with no browser page errors.
- A focused final real-data check confirmed the first Day weekday remains visible, the partial-day note appears in Day, and Hour restores the sticky weekday while hiding the note.
- `node --check web/app.js` passed. No broad suite or repeated whole-product journey was run by this pass; final native/web comparison, fullscreen verification and publication remain with the owner.

Initial interim screenshots and scripts: `E:/Codex/DiscgolfDrizzle/.tools/cloudbreak-web-parity/cleanup/` (`picker-before.png`, `picker-after.png`, `compact-draft.png`, `hourly-detail.png`, `daily-detail.png`, `results.json`), plus `cleanup-check.mjs` and `cleanup-daily-check.mjs` in the parent verification directory. These are web evidence only. Weather images show public Uppsala data captured 4 December 2026, from Open-Meteo (CC BY 4.0); they must not be presented as a current forecast.

## Actual Android evidence follow-up

Inspected the full-resolution original PNGs in [the durable reference inventory](E:/Codex/App%20UI%20Reference/cloudbreak/README.md): `01-hourly`, `03-daily-confirmed`, `04-settings-confirmed`, `04-settings-expanded`, `05-sources`, `06-radar-confirmed`, `07-places`, `07-place-search`, `08-place-edit-keyboard`, `08-place-edit-after-ime-back`, and `09-place-done-confirmed`. Originals are under `E:/Codex/App UI Reference/cloudbreak/2026-12-04-v0.1.17-parity/android/`; boot/transition/splash images were excluded from comparison.

Provenance is recorded in that inventory: Android APK 0.1.17 (18), UI/locations source matching `9a30996`; API 36 at 1080 × 2400 pixels, density 440, font scale 1, dark portrait, Stockholm timezone. A 393 × 800 CSS-pixel browser viewport approximated its content area after OS bars. The owner observed actual keyboard/search/favourite/rename/Back/Done behavior; this pass used those observations and the original rendered states. Android capture had stopped and the common lease was released before this review.

Applied only the remaining assigned differences:

- Picker attaches to the actual place-button bottom (52 pixels in the portrait check) and remains 350 pixels wide. Search input is 56 pixels high with 16-pixel entered text and a 14-pixel placeholder; Current location and ordinary saved rows are 48 pixels high. The divider has native 4 + 1 + 4 spacing; footer is 40 pixels high (24-pixel line plus 8 pixels each side). Inline name/region/result text, action glyphs, field and Delete placement follow the native captures.
- New geocoder requests use `language=sv`, confirmed against the working `Data.kt` caller. Search results retain native `+` / `Saved` markers and disambiguating region text in 48-pixel rows. Existing stored English names/regions are untouched. A new browser book now begins with Uppsala as favourite, matching `LocationBook.initial`; existing explicit null or selected favourites are preserved.
- Sources uses the native small uppercase provider/meaning headings above vertical text, replacing the diagnostic two-column table. Existing forecast status/fetched/valid times, place/coordinates/current-fix timestamp, radar observation/fetch/error, MET update/fetch/coverage/error, fullscreen error and raw request links remain available. Provider explanations and credits stay with the relevant groups. No native MET precipitation-type comparison or changed stale-data policy was invented.
- Settings now includes the native CC BY 4.0 licence link and a truthful `Cloudbreak · browser` identity beneath units. It does not claim the Android APK version as its browser runtime version. The alignment agent's measured main chart/sheet geometry, sheet interaction and single Settings Fullscreen action were preserved.

## Actual-image follow-up checks

The focused `cleanup-native-check.mjs` run used a fresh task-owned isolated Chromium context at the owner's existing localhost server with narrowly approved public-provider network access. No personal browser, phone or emulator was operated. Real Swedish Knivsta search and forecast requests were used; Practice park is a synthetic label for public Knivsta coordinates.

- Native picker geometry passed: top 52, width 350, total initial height 229, search 56, Current/saved rows 48, footer 40. Picker opening retained browsing focus; Tab reached search. Fresh default Uppsala favourite was present.
- Real search requested `sv`, returned Swedish region labels and `+` results, and displayed `Saved` after selection. Direct rename immediately updated the header; Escape and Done ended editing while retaining the picker. Clear retained input focus. The blank draft survived portrait-to-compact resizing and remained dismissible.
- Sources retained actual loaded forecast fetch/valid times and raw request URL plus place/coordinate and MET/radar metadata fields; native heading/body sizes were 10/14 pixels. The Sources content remained scrollable within the aligned sheet without horizontal page overflow. The browser identity, four Settings attribution links and exactly one fullscreen action were confirmed.
- Loading an existing fixture book preserved its explicit null favourite, English name/region and blank draft. The five existing focused storage tests passed; `node --check` passed for `app.js` and `storage.js`. No browser page errors were recorded.

Follow-up evidence: `E:/Codex/DiscgolfDrizzle/.tools/cloudbreak-web-parity/cleanup-native-followup/results.json`, before/after picker and Sources PNGs, `search-after.png`, `editor-after.png`, `compact-draft-after.png`, `sources-partial-after.png` and `sources-scrolled-after.png`. These are web comparison images, not Android truth. Captured public weather/place data is historical 4 December 2026 evidence; retain Open-Meteo / GeoNames attribution for reuse. The owner indexes final comparison captures in the durable reference library.

Real mobile-browser IME behavior and phone location permission/fix remain outside this desktop-browser check. No Android edits, staging, commits, pushes, deployments, broad suite or repeated whole-product journey were performed by cleanup; final comparison/publication remain with the owner.

## Fullscreen subview recovery check

The owner separately identified that a Shift+F request can fail while Sources or Browser data hides Settings Home's local error. The same fullscreen action now gives a brief handle-anchored message in the visible subview, retains Home's local notice and the raw source diagnostic, and keeps the selected subview/drafts intact. The unavailable-API path records the exact `document.fullscreenEnabled is false` diagnostic as well. A successful toggle clears prior feedback. No extra fullscreen action or browser-security change was added.

`cleanup-fullscreen-recovery.mjs` exercised Sources with an explicit synthetic `NotAllowedError` fixture and a separate unavailable-API flag fixture in a fresh isolated Chromium context. Visible feedback stayed within the 393 × 800 viewport; Home's notice, raw diagnostic, active Sources subview and one fullscreen action were retained. No page errors were recorded. This verifies recovery presentation only; it is not evidence of actual fullscreen entry or exit. Evidence: `cleanup-native-followup/fullscreen-recovery-results.json` and `fullscreen-subview-denied.png`. The owner's actual entry/exit check remains separate.
