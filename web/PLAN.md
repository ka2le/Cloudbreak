# Website status

Own scope: `web/**` and `.github/workflows/cloudbreak-web-pages.yml`; native Android edits remain owned by their existing tasks.

- [x] Inspect Android reference, current docs and dirty workspace; preserve its native interactions/data semantics.
- [x] Implement static forecast, places, solar, radar/nowcast and browser-local recovery/backup flows.
- [x] Run focused weather/cache/backup/offline-worker tests and static artifact assembly (20 checks passed).
- [x] Validate actual browser calls for Open-Meteo forecast/geocoding, SMHI dated listing/PNG images and MET nowcast.
- [x] Complete independent host alignment and separate cleanup. Child browser tools unavailable; the primary agent performed final rendered checks.
- [x] Final browser journey, persistence, compact/window transitions, focused edit/Undo/focus checks. Fullscreen refusal handled; file-chooser test blocked by extension file-access configuration. See verification/RESULTS.md for exact limits.
- [ ] Publish web-only source/workflow to the existing public repository and verify live GitHub Pages URL.

No Android build, emulator, APK or physical-phone operation belongs to this website-only task.
