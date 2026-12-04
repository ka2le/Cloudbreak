# Android-to-web parity verification — 4 December 2026

This corrects the existing static website against Cloudbreak 0.1.17, using comparison point `9a30996ba2d1f6ea2c29446793a2d6e9d965dbc3`. Android source, signing, APKs and unrelated checkout changes were not modified.

## Running Android evidence

The owner operated a dedicated, exclusively leased `CloudbreakWebParity` / `emulator-5610`: Android 16/API 36, 1080 × 2400 px, 440 dpi, font 1.0, dark portrait, Europe/Stockholm. Existing APK 0.1.17 (18), SHA-256 `2FD1F1E88420BCC0CF9B1D05585CCBC36FC706F022394FFC0D213213019007F3`; current Ui.kt, Locations.kt and Gradle version metadata match the published comparison tree. No rebuild was needed.

Actual interactions: wind-row swipe synchronized all panels; Hour/Day; Settings initially partial, handle drag expanded it, Back collapsed it and scrim dismissed it; Sources; real SMHI play/scrub paused at 10:35 and Latest returned to 11:25; public Knivsta search/select, favourite, immediate inline rename to synthetic Practice park, Back ending edit/keyboard while retaining picker, re-entry and Done. Restart restored Practice park, confirmed by its live UI hierarchy; the restart PNG caught the launch splash and is labelled as such.

Nineteen byte-identical original native PNGs and full provenance/reproduction inventory are saved at [the local Cloudbreak reference README](<E:/Codex/App UI Reference/cloudbreak/README.md>). Core images are separated in the index from the cold-boot System UI warning, transitional frames and launch splash. Weather is historical public data captured 4 December 2026, approximately 11:32–11:41 Stockholm time, not a current forecast. Provider attribution and keyboard/system-UI reuse caveats are retained. The owned emulator stopped and the common lease was released before review work resumed. No personal phone/account/browser was used.

## Independent passes and resulting UI

A NEW alignment agent and a DIFFERENT NEW cleanup agent implemented bounded changes sequentially. Both subsequently inspected the actual native originals and corrected the remaining source-only assumptions. See [ALIGNMENT.md](ALIGNMENT.md) and [CLEANUP.md](CLEANUP.md). Their checks were in their own fresh isolated Chromium contexts; neither operated another task's emulator or launched another pipeline.

The final UI follows native header placement, 60/100 px Hour/Day columns, continuous precipitation highlight, pale chance line/blue amounts, temperature bands and numeric wind panel. Bottom controls are Refresh, Forecast/Radar, Now. Picker dimensions, focus, Clear, region details, result markers, favourite ordering, direct name edits and dismissal follow native. Sources use vertical provider/meaning groups while retaining all actual metadata/request links. Settings starts partial, expands naturally, scrolls below its handle, and collapses before closing on Back/Escape. There is one Fullscreen/Exit fullscreen action in Settings; no new toolbar or menu was added.

## Final browser workflow and fullscreen

Fresh task-owned Playwright Chromium against `http://127.0.0.1:4347/Cloudbreak/`, real public APIs, 393 × 873 CSS px/DPR 1, plus 873 × 393 and 1280 × 900 draft transitions. Final comparison captures also use 393 × 800 as the approximate Android app-content area excluding its OS bars.

- Actual Open-Meteo Uppsala forecast; Hour/Day and all three synchronized offsets retained across scale changes.
- Real Knivsta search → saved selection → inline rename/Done → favourite → reload last selection.
- Actual Settings fullscreen entry/exit, and real browser API exit updating the visible action. The check waits for asynchronous `fullscreenchange`, rather than treating an early label read as a product failure.
- Real Shift+F entry/exit retained selected column, every horizontal offset and vertical page scroll at a compact 393 × 600 viewport.
- Actual backup download and file import/merge round-trip; no personal downloads/profile or extension configuration was used.
- Real SMHI images/worker, play/scrub/latest, and separate fresh MET Norway rate strip.
- Blank rename draft survived portrait → landscape → desktop.
- Actual network-disabled reopening retained the shell and last-good forecast.
- Browser Back closes Settings, exits an active rename before closing Places, and retains drafts/context through transitions.
- The independent native-evidence check exercised partial/expanded sheet behavior with mouse, standard Chromium touch events, keyboard and Back/history; compact bounds and chart offsets passed.
- No JavaScript page errors on the completed journeys.

Clearly labelled negative fixtures rejected fullscreen requests or reported unsupported capability. Home and Sources subview feedback remained visible and raw diagnostics persisted. These are recovery checks, not successful fullscreen evidence. Successful entry/exit came from actual granted browser requests; no security settings were weakened.

## Focused automated checks

`npm test --prefix web`: **20 passed, 0 failed**. Existing weather/cache/offline/backup coverage remains; the backup fixture now retains optional place detail. Existing saved names, details, drafts, custom/null favourites and old backups remain valid. Changed JavaScript syntax checks and `npm run build --prefix web` passed. The allowlisted Pages artifact excludes local verification scripts/captures, native files, APKs, keys and caches.

## Remaining platform differences

Scheduled Android notifications/jobs and unverified rain-motion estimates remain excluded, as previously agreed. Browser geolocation permission/hardware and Safari were not tested on a personal device. Existing weather interpretation was preserved: web column detail identifies available Open-Meteo evidence, without inventing the native MET precipitation-type comparison. Web suppresses old/uncovered MET rates where Android can dim them. These are existing data-policy differences, not fabricated native parity.

## Publication

**Published and verified:** [Cloudbreak](https://ka2le.github.io/Cloudbreak/). Runtime commit `659ae1bf76aafac966d3f4aa46ce7dc13a4a189b`, recovery branch `codex/cloudbreak-web-parity`. The GitHub-created tree exactly matched the reviewed local Git tree `8928070e7697916c864d70bfcfee666757864d62`; its diff changes only 20 `web/**` paths. Normal checkout HEAD/index and unrelated native work were preserved.

[Pages run 47321774643](https://github.com/ka2le/Cloudbreak/actions/runs/47321774643) completed both build and deploy successfully, including weather contracts, static assembly and Pages artifact/deployment steps. Existing repository visibility and hosting/workflow conventions were retained.

At **11:06 UTC / 12:06 Stockholm, 4 December 2026**, a fresh owned Chromium context at the actual production URL passed: real forecast and Hour/Day; native partial Settings and actual granted fullscreen entry/exit/state; real SMHI images/worker under the repository subpath; real Swedish Knivsta search; favourite/direct rename to generic Practice park and last-selection reload; service-worker scope exactly `/Cloudbreak/`. No page errors were recorded. Nine original production comparison PNGs are indexed in the local reference library. Runtime files remain at the verified commit; handoff documentation is maintained separately.
