# Cloudbreak

## Android release — 8 December 2026

Pull-to-refresh on Forecast and Radar with a shared threshold/latch policy, plus an accessibility refresh action. See [verified 0.1.18 source and APK notes](RELEASE-2026-12-08.md).

A small native Android weather app for finding time to play disc golf around Uppsala. Browse the weather, watch the rain, and decide for yourself.

**[Download the latest APK](https://github.com/ka2le/Cloudbreak/releases/latest/download/Cloudbreak.apk)** · [All releases](https://github.com/ka2le/Cloudbreak/releases) · [Changelog](CHANGELOG.md) · [MIT license](LICENSE)

Android 9 or newer · APK about **11.3 MB**. No account, ads, analytics, subscription, or app backend.

<p>
  <img src="docs/screenshots/civil-dusk-hour.png" alt="Hourly precipitation, temperature and wind for Uppsala" width="270">
  <img src="docs/screenshots/radar-smoothed.png" alt="Regional SMHI radar observations and separate MET Norway point nowcast" width="270">
</p>

*Earlier development captures; weather and some controls differ from the latest build.*

## What it does

- **Browse together:** synchronized hourly and daily precipitation, temperature, wind and gusts. Amounts and hourly chances remain distinct.
- **Watch regional rain:** play and scrub recent SMHI radar observations, with a separate MET Norway point nowcast when available.
- **Keep your places:** search by name, rename saved places, choose a favourite, or request a foreground phone-location fix. Reopens your last choice.
- **Make your own daily notification:** six independent positions plus an expanded list, configurable times and weather values, and an actual-data preview.
- **See the light:** sunrise, sunset and calculated civil dusk along the timeline.
- **Reopen offline:** local settings, forecast cache and real fetched forecast history; source details and timestamps are in settings.

Dark portrait UI, metric units and 24-hour Stockholm time. Forecast browsing works beyond Uppsala; radar coverage remains Swedish and all displayed times currently use Europe/Stockholm.

## Install

1. Download **[Cloudbreak.apk](https://github.com/ka2le/Cloudbreak/releases/latest/download/Cloudbreak.apk)** on your phone.
2. Open it and allow installation from your browser or file manager when Android asks.
3. Open **Cloudbreak**. Uppsala loads directly; tap the location name to change it.

The APK installs directly; no ZIP extraction or Android Studio is needed. Official downloads keep the original signing key and package `dev.kalle.discgolfdrizzle`, so they update earlier DiscgolfDrizzle/Cloud Breaker installs while retaining local data. The older package name is intentional.

Location permission is requested only when you choose **Current location**. Notifications are opt-in under **Settings → Daily forecast**. Android battery restrictions or network loss can delay delivery; the editor links to the relevant Android settings.

## Build your own

Uses Kotlin, Jetpack Compose, Material 3, coroutines and simple local persistence. One native `app` module; no separate service to run.

**Requirements:** JDK 21, Android SDK Platform 36 and Build Tools 36.0.0. The included Gradle 8.13 wrapper resolves project dependencies.

### Android Studio

1. Clone this repository and open its folder in Android Studio.
2. Choose **JDK 21** for Gradle and configure your Android SDK location.
3. Select the **app** configuration, leave the build variant on **debug**, select your device and press **Run**.

Gradle creates a persistent project development key in `.signing/debug.keystore` on the first sync/build. No helper script is required first. A fresh checkout creates its own key: your own builds cannot update official APKs unless they use the original private signing key, which is not published.

### Command line

On Windows, set `JAVA_HOME` to JDK 21 and configure `ANDROID_HOME` or `local.properties` for your SDK:

```powershell
.\build.ps1                  # unit tests, lint, compressed share APK
.\build.ps1 -SkipChecks      # build/copy the share APK only
.\install.ps1                # update and launch on one authorized ADB device
.\install.ps1 -Device SERIAL # select a device explicitly
```

The helper reuses the neighboring BedtimePlayer JDK when present, otherwise `JAVA_HOME`. It writes `dist/Cloudbreak.apk`, a versioned copy and the compatibility copies `dist/CloudBreaker.apk` and `dist/DiscgolfDrizzle.apk`. All are the same directly installable APK. Generated APKs are distributed through GitHub Releases rather than committed to source.

On any supported desktop platform with JDK/SDK configured:

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug assembleShare
```

`debug` keeps DEX uncompressed for normal Android Studio Run. `share` compresses DEX inside the APK for a smaller download, retaining the same package and signing configuration. Its output is `app/build/outputs/apk/share/app-share.apk`.

## Data sources and contact

| Source | Used for |
| --- | --- |
| [Open-Meteo](https://open-meteo.com/) | Forecasts and place-name search, with GeoNames attribution |
| [SMHI](https://www.smhi.se/) | Regional radar observations from the public `comp` product; echo colours are modified for display |
| [MET Norway](https://api.met.no/) | Optional short-term point nowcast and near-term precipitation-type comparison |

Provider attribution, coverage and update/fetch timestamps remain available under **Settings → Data sources**. The app caches requests, pauses foreground polling when backgrounded, and retains usable data when another source fails. Opt-in daily notifications perform bounded background weather fetches; there is no background location tracking.

The public project contact is **[cloudbreak.contact@gmail.com](mailto:cloudbreak.contact@gmail.com)**. It is also the default contact in MET's identifying User-Agent. For your own fork, override it in an ignored `met.local.properties` file:

```properties
metContact=your-real-contact@example.com
```

Alternatively pass `-PmetContact=...` to Gradle. An explicitly empty value disables MET while leaving forecast and radar available. Weather services receive the requested coordinates; saved places and settings remain on the device. Source licensing and API-use terms are separate from this project's MIT license; see [data notes](docs/DATA.md) and the providers' terms before adapting their services.

## Status and limits

Current version: **0.1.17** (code **18**). This is a working personal prototype with documented gaps, not a claim that every acceptance scenario has passed.

Location recovery now offers the action for its cause, saved names edit within the picker, and notification content has local Undo with Move/Swap/Copy targets on the existing arrangement. [Configuration verification](docs/CONFIGURATION_RECOVERY_VERIFICATION.md) records the focused checks and phone-review limits. The public [0.1.17 release](https://github.com/ka2le/Cloudbreak/releases/tag/v0.1.17) was verified current on 4 December 2026: the downloaded APK matches the local share build and current Android source, retaining the original signing certificate. Build and Run instructions above are unchanged.

- **No live rain-arrival prediction:** radar playback works, but clear/no-data interpretation is not sufficiently verified to enable automatic movement or arrival claims. The synthetic-tested estimator remains disconnected from live radar.
- A daily precipitation percentage is the **highest hourly chance**, not a combined day or disc-golf-session probability. Missing data is never silently treated as dry weather.
- Physical Samsung review, overnight notification reliability and extended lifecycle checks remain pending. Earlier emulator checks are recorded separately from release build checks.

See [release verification](docs/PUBLIC_RELEASE_VERIFICATION.md), [implementation status](PLAN.md), and the detailed [product](docs/PRODUCT.md), [UI](docs/UI.md), [data](docs/DATA.md), [architecture](docs/ARCHITECTURE.md) and [acceptance](docs/ACCEPTANCE.md) notes.

## Contributing and license

Issues and focused pull requests are welcome. Preserve the distinctions between forecast, probability, observed radar and inferred motion, and include relevant checks with behavior changes. Signing keys, local configuration and generated caches do not belong in commits.

Code and project artwork are available under the **[MIT license](LICENSE)**. Third-party dependencies and weather data retain their own licenses. Contact: **[cloudbreak.contact@gmail.com](mailto:cloudbreak.contact@gmail.com)**.

## Latest update — 3 December 2026

Cause-specific location recovery, notification Undo, arrangement Move/Swap/Copy and inline saved-place renaming.

[Download the latest APK](https://github.com/ka2le/Cloudbreak/releases/latest/download/Cloudbreak.apk) · [Changes and verification](docs/RELEASE-2026-12-03.md)
