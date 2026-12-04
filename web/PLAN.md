# Website status

Own scope: `web/**` and `.github/workflows/cloudbreak-web-pages.yml`; native Android edits remain owned by their existing tasks.

- [x] Inspect Android reference, current docs and dirty workspace; preserve its native interactions/data semantics.
- [x] Implement static forecast, places, solar, radar/nowcast and browser-local recovery/backup flows.
- [x] Run focused weather/cache/backup tests and static artifact assembly (15 checks passed before independent UI passes).
- [x] Validate actual browser calls for Open-Meteo forecast/geocoding, SMHI dated listing/PNG images and MET nowcast.
- [ ] Complete independent host alignment and separate cleanup passes.
- [ ] Final focused browser journey, persistence/import, compact/window transition and fullscreen checks.
- [ ] Publish web-only source/workflow to the existing public repository and verify live GitHub Pages URL.

No Android build, emulator, APK or physical-phone operation belongs to this website-only task.
