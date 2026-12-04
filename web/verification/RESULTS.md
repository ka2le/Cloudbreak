# Cloudbreak web verification

**Latest:** [Android-to-web parity, native references and final owned-browser checks](parity/RESULTS.md). The initial implementation record below is historical; its fullscreen/file-chooser limitations were resolved by the later isolated-browser checks, and actual Android inspection is recorded in the latest report.

## Initial implementation — 4 December 2026

## Focused automated checks

`npm test --prefix web`: **20 passed, 0 failed** with Node 24.14.1. Checks cover normalized preceding-hour precipitation/chance/gust versus instantaneous temperature/symbols, missing/zero values, Stockholm spring/autumn DST day totals, maximum-hourly chance, partial calendar days, circular wind averaging, NOAA/Meeus civil dusk against the existing independent USNO fixture, SWEREF projection against the existing PROJ-derived reference, captured real provider fixtures, strict schema/units, actual-shared-time history comparisons, backup validation/merging/drafts, response expiry/deduplication/cancellation, offline shell fallback, and service-worker isolation from other Pages apps/providers/caches.

`node --check` on the implementation modules and `npm run build --prefix web` passed. The allowlisted static output has no runtime dependencies, environment configuration or build-time secrets. Tests reuse public existing provider fixtures; no fake forecast is shipped in the app.

## Executed local browser checks

Chrome, actual page `http://127.0.0.1:4347/Cloudbreak/`:

- Live Uppsala forecast and source/fetch/horizon metadata; empty history when no distinct older snapshot exists.
- Real Open-Meteo geocoding query for Stockholm; choosing the region/country result saved and opened a real Stockholm forecast.
- Inline rename to a test name; reload reopened that renamed last-selected location.
- Hour and calendar-day views, real sunrise/sunset and calculated civil-dusk times, aligned weather panels.
- Real SMHI dated listing and PNG images loaded, decoded/recoloured in a worker and drawn at the projected Uppsala target, with city context, grid north, scale and observation time.
- Radar playback, scrub to the earliest observed frame, latest control and independent fresh MET Norway rate strip. All provider calls worked as real browser CORS requests; no proxy or fixture fallback.
- Ordinary chart and radar render inspected at desktop and 390 × 844 viewport settings. Temporary viewport override was reset.
- Fullscreen control and keyboard activation handled a browser refusal gracefully. The exact diagnostic was **`TypeError: not granted`** despite fullscreen capability being reported. Successful fullscreen/exit still requires final live verification; the refusal must not be reported as a successful fullscreen run.
- Browser console captured no warnings/errors during the inspected forecast/radar path (handled provider/fullscreen issues are retained in source details).

## Independent UI passes

Host alignment inspected actual Android `Ui.kt` callers and `Locations.kt`: separate scale offsets, per-view browsing, Now returning to Forecast, preserved selection, Current-location recovery, favourite ordering and inline edit focus. It implemented focused fixes in web files. Syntax and static build passed. Its child environment exposed no browser tools, so it made no independent rendered-verification claim.

Separate cleanup implemented action-focus and picker-scroll preservation through favourite reordering, Enter/Done rename focus, local deletion Undo including blank drafts, collapsed source diagnostics, and accessible fullscreen contextual help that can render within the dialog top layer. Its child environment also exposed no browser tools. The primary agent verified the resulting ordinary interactions in Chrome.

Final rendered checks after both passes:

- Enter after renaming returned focus to that place's pencil and left the picker open.
- A blank rename draft survived a 390 × 844 to 844 × 390 window transition.
- Delete selected place moved to a usable saved fallback; Undo restored the deleted place and its blank draft.
- Marking Stockholm favourite reordered it ahead of Uppsala while retaining focus on its star; the favourite remained visible through an unrelated query.
- Fullscreen help appeared on the info control with touch/keyboard/exit instructions, including inside the modal dialog.
- Browsing to the next day produced identical horizontal offsets in all three panels (1376 px at the inspected desktop width). Hour/Day then rendered four local day columns with `% max/h`; Now returned to the current day.
- Export requested a browser download and showed its completion notice, but the automation download event timed out and no receipt could be verified. The downloads page was blocked by browser policy; that restriction was respected.
- A disposable valid backup file was offered through the real file chooser. Automated file selection was blocked because the Chrome ChatGPT extension lacks **Allow access to file URLs**. The setting was not changed. The import model/merge/draft contracts passed automated tests; a real browser file round-trip remains unverified.

No Android emulator, APK build, phone operation or unrelated audit was performed for this website-only work. Temporary responsive viewport overrides were reset and the disposable backup file was removed.

## Remaining verification

Real backup file round-trip with the extension file-access setting enabled or manual file selection; current-location permission/fix behavior on a real phone; successful fullscreen/exit on a browser granting activation; actual browser offline reopening. Offline routing/cache contracts are tested automatically, but that is distinct from a real network-disabled browser test.

## Publication

Source recovery branch: `codex/cloudbreak-web-pages`, implementation/alignment commit `2814358d624d5a8b1bdde879efef0dd0535b1733`. It adds only `web/**` and the website workflow to the existing public repository tree. Native uncommitted changes are untouched and unstaged. Pages source was explicitly observed as disabled before selecting GitHub Actions, and its saved-source success was verified.

**Production verified:** https://ka2le.github.io/Cloudbreak/

Runtime source commit: `f2876ac27557cd01f49e04ed543725ebe6f5f6d0`. GitHub Actions [run 47298836335](https://github.com/ka2le/Cloudbreak/actions/runs/47298836335) completed both **build** and **deploy** successfully. Its Check weather contracts, Build static files, Configure Pages, Upload artifact and Deploy static website steps all succeeded.

The production URL opened as Cloudbreak and displayed actual Open-Meteo Uppsala weather, real solar times and the 72-hour chart. Real SMHI radar observations and the separate MET point nowcast loaded successfully from the published origin, including the relative worker/assets under `/Cloudbreak/`. A real Knivsta search returned region-disambiguated results. Hour/Day showed `% max/h`, reload reopened Uppsala and the browser console captured no warnings/errors on this path. Compact production radar was inspected, viewport override reset and the live tab retained as the deliverable. Public-origin fullscreen requests were also refused and handled gracefully; no successful fullscreen claim is made.

The GitHub comparison against the original remote main showed only the 23 allowlisted website/workflow paths added. Repository visibility stayed public. No Android changes, APKs, keys, credentials, personal backups or diagnostic dumps were staged or published by this task. Browser-local test data was never committed. Local checkout HEAD/native dirty files were preserved; remote commits were made using the connected GitHub account because the local CLI token was invalid.
