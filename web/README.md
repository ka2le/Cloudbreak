# Cloudbreak web

Static browser version of Cloudbreak, published from this directory to **https://ka2le.github.io/Cloudbreak/**. The native Android project and signing identity are independent of this website.

## Run and publish

Node 24 (no npm dependencies or API keys):

```powershell
npm start --prefix web
# Open http://127.0.0.1:4347/Cloudbreak/
npm test --prefix web
npm run build --prefix web
```

The server is development-only. Production consists only of the allowlisted files in `web/dist`. The `Cloudbreak website` Actions workflow tests, builds and deploys that directory to GitHub Pages when web files change on `main`. The repository Pages source is GitHub Actions. No Android files, APKs, credentials, local caches, test output, or personal backups enter the Pages artifact.

All URLs are relative to the project path. The manifest and service worker use `./` scope. The service worker caches only this project's shell; it never handles another app's paths or background weather jobs. Shell updates are network-first, with an offline fallback after a successful visit. No SPA routing or rewrite server is needed.

## Settings and forecast updates · 12 December 2026

Open **Settings → App settings → App language** to switch between English (default) and Svenska. The choice is local to this browser. Stockholm time, saved names, provider queries, coordinates and place backups stay independent of the display language. Settings opens to its natural height and shows the selected place. The back arrow, browser Back and Escape return to the caller. Selecting a place returns directly to its weather. Source credits are under Data sources.

On touch screens, pull down at the top to refresh. Mouse and keyboard users retain the Refresh button. Drag any chart horizontally with a mouse or use the arrow keys. Select a timestamp for provider evidence. The forecast now compares Open-Meteo precipitation types with fresh, covered next-hour MET Norway symbols in their stated intervals. Different wet types can produce a mixed symbol. Only Open-Meteo supplies forecast quantities and hourly chances. Day symbols use noon, and daily amount coverage respects the actual length of each Stockholm day.

Forecast changes compares up to 72 shared, unexpired hours in the last two distinct saved forecasts. Amounts and probabilities apply to the displayed interval. A changed temperature shows its own sample time. Missing values remain dashes.

## Working scope

- Real Open-Meteo forecasts and GeoNames place lookup; saved places, one favourite, inline rename/delete/undo, last-choice reopening. Uppsala opens without location permission.
- Foreground Current location only after selection; a bounded browser fix retains the last usable forecast and point on failure. Browser permission/service recovery is explained at the point of failure.
- Shared hourly/daily precipitation, temperature, wind and gust charts, tap inspection, keyboard navigation, return to now, day browsing. Opening shows the previous hour and current hour. Amounts/chances/gusts use preceding-hour intervals while temperature/weather/mean wind use instantaneous samples. Daily chance is `max/h`, partial fields use `*`, missing values stay unknown. Stockholm 23/25-hour days retain distinct UTC identities.
- Open-Meteo sunrise/sunset and locally calculated NOAA/Meeus civil dusk; no event is invented for polar/no-crossing conditions.
- Real SMHI `comp` PNG observations: approximately 300 km context, projected place/city markers, grid north, 50 km scale, observation timestamps, playback/scrubbing/latest. Known opaque echo colours are recoloured off the main thread; original PNGs are retained in a bounded project-specific browser cache. Canvas enlargement is smooth. Browser radar processing needs workers, OffscreenCanvas and createImageBitmap; failures leave forecast usable.
- Separate fresh/covered MET Norway point rate strip (mm/h), with Origin identification and expiry-aware simple requests. No custom User-Agent or preflight headers.
- Per-provider response cache, last-good offline forecasts, exact source/fetch/valid timestamps behind settings, bounded actual distinct forecast history and same-time comparisons. Foreground-only refresh and request deduplication; failed responses never replace good cached bodies. The manual refresh respects provider cache floors and rate-limit cooldowns.
- Browser-local places and incomplete name/search drafts use `cloudbreak.web.v1.*` storage. Portable JSON export/import merges saved places without overwriting existing names or selection; backups include any saved actual location fix and should be kept private. No automatic phone or cross-device synchronization.
- Discoverable fullscreen under Settings, Shift+F, state updates and exit handling, plus unsupported/refused-browser feedback. Responsive portrait, landscape and desktop layouts retain drafts and browsing position.

## Intentional limits

Scheduled Android daily notifications/background jobs have no static-web equivalent here and are omitted. No server, worker service, CORS proxy, account, analytics, ads, paid API, simulated live data or model training is used. SMHI legacy clear/no-data encoding remains ambiguous, so local rain motion/arrival/intensity analysis stays disabled, as in the Android prototype. The regional radar is Swedish coverage; forecasts and saved-place search are broader, while all displayed times remain Europe/Stockholm.

Data credit and license links are available in Settings → Data sources. This is a low-volume personal, non-commercial site using Open-Meteo/GeoNames, SMHI and MET Norway; provider availability and CORS can change independently. Direct provider requests transmit the browser IP and selected coordinates to those providers. Public contact: cloudbreak.contact@gmail.com.

See [verification/RESULTS.md](verification/RESULTS.md) for executed checks and remaining browser/device limitations.

## Android parity references — historical

The 4 December 2026 follow-up used the running Cloudbreak 0.1.17 Android UI as its authority. Header Hour/Day controls remain beside the location; the bottom row follows Android's Refresh, Forecast/Radar, Now arrangement. Settings starts as a partial bottom sheet, expands from its handle, and collapses before closing on Back/Escape. Fullscreen is one action in Settings, with Shift+F and browser-exit state handling. Browser data backup remains available under Settings → Browser data.

Durable full-resolution Android truth and web before/after captures, reproduction steps and provenance are indexed at [the local Cloudbreak UI references](<E:/Codex/App UI Reference/cloudbreak/README.md>). Future portfolio work should use that inventory and retain its capture date, place and provider attribution; captured weather is historical, not a current forecast. Runtime commit `659ae1b` and its successful Pages deployment were checked at the live origin in a fresh isolated browser; see [the current verification report](verification/parity/RESULTS.md).

The website's narrow verification harness is in `verification/parity/`. `journey.mjs` uses a fresh isolated Chromium context with real APIs; it never attaches to a personal browser. The Android helper targets only `emulator-5610` and requires the shared exclusive capture lease. These local developer harnesses are excluded from the static Pages artifact.

## Pull to refresh — 8 December 2026

A downward touch drag at the top of Forecast or Radar now refreshes through the existing action. Half-distance resistance and an 80 CSS-pixel threshold match Android’s gesture; it latches until finger release even when a cached refresh finishes immediately. Short/reversed pulls cancel. Horizontal chart navigation, normal vertical scrolling, buttons, open Places/Settings and the existing keyboard-accessible Refresh retain their own behavior. Provider cache floors, deduplication and recovery stay unchanged.

21 Node tests and static build pass. Fresh isolated Chromium with an explicit historical provider fixture and real CDP touch events verifies one refresh per pull, horizontal pan, short/reversed cancellation, overlay exclusion, chart keyboard use and compact rendering. Fixture weather is verification-only and never enters deployed runtime data. Live provider availability is checked independently.

## Inspecting a forecast

Select a column in precipitation, temperature or wind to see the interval and forecast evidence. In Day view, select Hours to open that date at the corresponding Stockholm hour. The amount is the water equivalent for the interval. Its rain or snow label uses the interval totals, independently of the noon icon. The selected interval stays visible across width changes when it was visible before the resize.
