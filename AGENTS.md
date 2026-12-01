# Cloudbreak agent instructions

Latest identity decision (1 December 2026): the public app/repository name is **Cloudbreak**, exactly this capitalization and no space. This supersedes older Cloud Breaker/CloudBreaker wording in historical notes. Public contact: `cloudbreak.contact@gmail.com`. The source is public under MIT; private signing keys and local configuration must stay untracked.

## Purpose and handoff

Build a personal native Android weather app for deciding when to play disc golf around Uppsala. Read [README.md](README.md), then [PRODUCT.md](docs/PRODUCT.md), [UI.md](docs/UI.md), [DATA.md](docs/DATA.md), [ARCHITECTURE.md](docs/ARCHITECTURE.md), [PLAN.md](PLAN.md), and [ACCEPTANCE.md](docs/ACCEPTANCE.md).

These documents are the implementation brief. The user intends to open this folder in Android Studio, select the already connected phone, and press Run. Deliver that complete project when asked to build. Do not stop after scaffolding, a static preview, or the first implementation milestone. Resolve ordinary implementation choices yourself using these defaults.

## Product and UI preferences

- One user, initially Uppsala. Optimize for this use case; no account, subscription, ads, analytics, backend, or general city-search platform.
- The user now wants several personal saved places: name search, rename/delete, one favourite, last-choice reopening, and a header dropdown with Current location first and favourite next. No coordinate-entry flow. Use bounded foreground phone fixes only; request permission on choosing Current location and keep last usable weather on failure. This supersedes the original single-point/no-geocoder default.
- Dark, minimal, data-led UI. Use fitting vector icons and very little visible prose. Keep units, axes, timestamps, source distinctions, and uncertainty understandable.
- Put frequent controls toward the bottom and center, within easy thumb reach: day/timeline navigation, radar playback, refresh, and returning to now.
- User-requested exception: Hour/Day scale icons with small text labels belong beside the location in the header, freeing space for wind. Sunrise/sunset icons with real clock times belong within the chart.
- Show browsable hourly data directly. Do not add a round planner, planned start/duration, round summary, or highlighted activity window. The user fits their activities around the data themselves.
- Keep the main view free of app-name branding, "Your round", repeated calendar/date labels, routine cache ages, and persistent technical-status cards. Source/freshness details belong behind settings; show a brief notice only for materially stale or unavailable data.
- Follow the latest supplied reference: blue-grey palette, rounded precipitation panel with timestamps/weather icons, a pale chance line with dots and blue amount bars. Put connected temperature lines and wind in their own panels below. Keep all rows synchronized while browsing. This latest reference supersedes the earlier no-probability-line preference; never restore round planning or round highlighting.
- Settings and other infrequent controls may stay at the top. Do not rearrange unrelated existing controls without a request.
- Keep notification/settings editors minimal: short labels and controls; put explanations in popups opened by tapping their titles, not persistent paragraphs.
- Notifications have six independent positions (left/center/right title and text rows), plus an expanded-only ordered list. Any data object can occupy any position. Defaults: three timed temperature/weather title objects; rain mm/% left, full-day min–max center, callout-span change versus yesterday right; expanded list empty. Optional Emoji-vibe and short personal advice remain unplaced by default, with editable cue thresholds and no fabricated weather/history.
- Lock phone UI to upright portrait, even when auto-rotate is on.
- Personal shortcuts and unconventional controls are acceptable when useful. Provide accessibility descriptions and adequate touch targets even for icon-only controls.
- Use Kotlin, Jetpack Compose, Material 3, Gradle Kotlin DSL, coroutines, and simple local persistence, following the neighboring BedtimePlayer project's approach.
- Use the native Android project directly. No web wrapper, Flutter, React Native, or separate service to run.

## Weather integrity

- Rain probability, precipitation amount, radar observation, provider nowcast, and local motion estimate are different data types. Preserve those distinctions.
- Never add hourly probabilities or present their maximum as a session probability. Never silently turn missing data into zero rain.
- A dry point does not establish that rain has disappeared. Regional radar is central to distinguishing approaching, passing elsewhere, weakening, and uncertain situations.
- A rain-track change does not prove a wind shift caused it. Surface wind is not a substitute for observed rain motion.
- No invented live weather, fabricated historical snapshots, unsupported precise arrival times, or uncalibrated percentages labeled as confidence.
- Always retain source and time metadata in details. Indicate a materially old or failed source briefly when relevant; routine cached responses need no main-screen label. Keep working forecast views usable when another provider fails.
- No on-phone weather model or ML training is required. Prefer a small, testable local analysis over speculative intelligence.

## Build and workspace boundaries

- App label and Gradle project name: `Cloudbreak`. Keep application ID `dev.kalle.discgolfdrizzle` and the existing project signing identity so updates preserve data. It remains separate from Blund/BedtimePlayer. The workspace folder still has its original DiscgolfDrizzle name.
- BedtimePlayer is a reference project at `E:\Codex\BedtimePlayer`. Read it when helpful. Do not modify it, copy its media features, reuse its app identity/signing key, or copy its generated caches.
- The original pre-project conversation is context only. Do not copy the attachment, transcript, or excerpts into this workspace or app.
- Deliver a standard Gradle wrapper, runnable `app` module, launcher icons, persistent development signing, `build.ps1`, `install.ps1`, and `dist\Cloudbreak.apk`. Keep the prior `dist\CloudBreaker.apk` and `dist\DiscgolfDrizzle.apk` download paths updated as compatibility copies.
- Keep Android Studio Run on the normal `debug` variant with uncompressed DEX. Build downloads using the `share` variant, which compresses DEX inside a directly installable APK with the same app ID/key. After changes, provide the compressed APK link; no outer ZIP is needed. `build.ps1` produces this share APK, the versioned copy and both established dist paths.
- Android Studio Run must work on the first build, without first having to execute a helper script to create the signing key or configuration.
- Use the existing SDK/JDK where suitable; see architecture notes for inspected paths. Preserve the existing phone's ADB authorization. Do not uninstall either app or wipe device data.
- Do not use the network during a Compose recomposition. Keep I/O and radar analysis off the main thread; pause polling when the app is not in use.
- Favor fast feature delivery as requested by the user. Keep meaningful fixtures for weather calculations/providers; run focused checks for the changed behavior and APK assembly. Reserve broader test/lint/device sweeps for material risk or a requested release check. Report actual execution evidence separately from pending device checks.
- Update the status and run instructions in README/PLAN to match what was actually built and verified. Never claim a project builds before running the build.
