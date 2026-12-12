# Website status

Own scope: `web/**` and `.github/workflows/cloudbreak-web-pages.yml`; native Android edits remain owned by their existing tasks.

## Browser verification · 12 December 2026

Compared the 0.1.18 Android project and latest local Settings and language changes against the public website. Use the existing commands in [README](README.md) to run tests, build and serve.

- The 26 Node checks and static build passed. Covered MET symbol boundaries, missing values, noon sampling, DST coverage and display-language independence have focused tests.
- A fresh isolated Chromium context served the built files and loaded actual Uppsala forecasts, MET Norway symbol times, SMHI radar observations and Knivsta search results. The check included Hour/Day, Swedish settings, radar playback, scrubbing and Latest, returning from source views, and reopening offline.
- Separate controlled browser checks covered pull gestures and mouse dragging, tooltip dismissal, forecast disagreement, matching history intervals, both language directions, direct edits, favourite and Undo, browser Back, backup download/import and cancellation, foreground location denial and simulated recovery, fullscreen success and refusal. Checked a compact 320 × 580 viewport with 130% text, 390 × 844 phone layout and 1280 × 850 desktop layout.
- Physical phone GPS, Safari, installed app behavior and assistive technologies were not exercised. Scheduled notifications and Android background work remain outside the static web version.

Earlier [Android parity verification](verification/parity/RESULTS.md) and checklists below are historical.

## Initial implementation — historical

- [x] Inspect Android reference, current docs and dirty workspace; preserve its native interactions/data semantics.
- [x] Implement static forecast, places, solar, radar/nowcast and browser-local recovery/backup flows.
- [x] Run focused weather/cache/backup/offline-worker tests and static artifact assembly (20 checks passed).
- [x] Validate actual browser calls for Open-Meteo forecast/geocoding, SMHI dated listing/PNG images and MET nowcast.
- [x] Complete independent host alignment and separate cleanup. Child browser tools unavailable; the primary agent performed final rendered checks.
- [x] Final browser journey, persistence, compact/window transitions, focused edit/Undo/focus checks. Fullscreen refusal handled; file-chooser test blocked by extension file-access configuration. See verification/RESULTS.md for exact limits.
- [x] Publish web-only source/workflow to the existing public repository. GitHub Actions run 47298836335 build/deploy succeeded; https://ka2le.github.io/Cloudbreak/ verified with real forecast/search/radar/nowcast and reload.

## Android parity follow-up — 4 December 2026

- [x] Preserve comparison point: deployed source `9a30996ba2d1f6ea2c29446793a2d6e9d965dbc3`.
- [x] Match header, chart density/relationships, bottom navigation and settings flow against current Android callers.
- [x] Use isolated Chromium for actual fullscreen entry/exit, real API weather/search/radar, backup download/import and offline reopening.
- [x] Inspect the running 0.1.17 app on the exclusively leased emulator: swipes, Hour/Day, sheet expansion/Back, radar, public place search/favourite/rename/Done and reopening.
- [x] Complete fresh sequential alignment and cleanup, then bounded follow-ups against the actual native captures and callers.
- [x] Save 19 original native PNGs with stable/diagnostic distinctions and indexed provenance in the [local reference inventory](<E:/Codex/App UI Reference/cloudbreak/README.md>).
- [x] Final real-provider owned-browser journey, actual fullscreen/Shift+F/exit state, Back, backup file round-trip, responsive drafts and offline reopening. No page errors; 20 focused tests, syntax checks and static assembly passed.
- [x] Publish web-only runtime commit `659ae1b`; Pages [run 47321774643](https://github.com/ka2le/Cloudbreak/actions/runs/47321774643) build/deploy succeeded. Fresh owned Chromium verified the live forecast, native sheets/fullscreen, radar worker/images, Swedish geocoding, inline edit/favourite/reload and isolated worker scope without page errors.

The user explicitly authorizes this follow-up's task-owned Android emulator and durable captures. No physical phone operation or Android source change is included.
