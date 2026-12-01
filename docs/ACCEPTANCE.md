# Acceptance and verification

Current prototype results are recorded in [VERIFICATION.md](VERIFICATION.md). The matrix below remains the full-release target; it is not a claim that every item passed for this narrower API/UI prototype.

This is the behavioral matrix; executed results are in VERIFICATION.md. The UI expectations were revised after the user removed round planning. The build agent must record actual results and separate automated, device-tested, and pending items. Use explicit fixture weather in tests only, never disguised as live UI data.

## Product scenarios

| Scenario | Expected behavior |
| --- | --- |
| First launch, network available | Uppsala loads directly at the current hour; real hourly symbols, temperature, chance line/precipitation bars and wind/gusts; no account, GPS prompt or round planner |
| Drizzle in one hour, dry surrounding hours | Small mm bars and hourly probabilities stay visible; user can inspect the context; no heavy-rain wording from percent alone |
| Sustained rain around the round | Hourly patterns stay visible while browsing; no session total or activity shading |
| Browse an evening round | Swipe to evening or choose the day; no planned start/duration input or round summary |
| Tomorrow and midnight browsing | All hourly sections scroll together; correct local times with compact day context at midnight |
| Radar band west of point, coherent eastward motion | Observation map and cautious approaching estimate; arrival range only with usable evidence |
| Previously forecast rain later than expected in observed motion | Timing comparison only if there is a comparable stored forecast; no delayed claim merely because the point is dry |
| Rain passes south of point | User sees it elsewhere; direction label only if track and corridor support it; no invented wind-shift explanation |
| Rain area weakens across usable frames | Weakening label supported by comparable masks/intensity ranks; not caused by cropped-out pixels or coverage loss |
| Stationary, splitting, growing, conflicting or poorly matched rain | Uncertain; no precise ETA or apparently calibrated percentage |
| Dry target, unknown surrounding coverage | No assurance that rain has vanished; coverage problem visible |
| One usable radar frame | Observation display works; no fabricated motion from a single frame |
| No radar frames / stale frames | Forecast stays usable; radar unavailable/age indication; no current-track claim |
| MET not configured or no coverage | Main forecast/radar usable; concise source-details state; missing nowcast is not zero rain |
| Clean-install forecast history | Honest history-empty state; comparisons appear only after distinct content exists |
| Repeated identical response or HTTP 304 | No new forecast-change event or artificial confidence increase |
| Offline with cache | Last good data opens promptly; a brief saved-forecast notice when stale/failed, exact ages in details; saved point persists |
| Offline without cache | Clear compact unavailable state and retry; no fake forecast, infinite spinner, or crash |
| Change point during refresh | No old-point result displayed under new-point name; cache/history correctly partitioned |
| Search and save several places | Tap header; name results include region/country; selecting saves and opens the result without coordinate entry |
| Rename/favourite/reopen | Custom names and one favourite persist; Current location then favourite lead the dropdown; last selection opens directly, independently of favourite |
| Current location permission denied or fix unavailable | Keep last usable weather/selection, show brief retry/settings state; saved places work without permission |
| Current location selected and app reopened | Open the last actual fix immediately and refresh it in foreground; cancel fixes on background/another selection; no background tracking |

Legacy interval-summary tests may remain, but no longer define a visible round-planning requirement.

## Meaningful automated tests

Test the failure-prone logic rather than merely mirroring constants or UI implementation:

- Normalize preceding-hour sums/probabilities into correct intervals; leave instantaneous variables at their own instants.
- Verify 14:30–16:30 overlap with 1/2/1 mm hourly amounts returns approximately 3 mm. Test exact boundaries, midnight, out-of-horizon, zero duration, and missing interior intervals.
- Demonstrate that two 70% hours do not produce a 140% or fabricated combined session chance. Maximum hourly probability remains 70% with the correct label/semantic field.
- Distinguish mm/h and mm; rate integration uses actual time and rejects long missing gaps. Check unit conversion and missing/zero handling.
- Check Europe/Stockholm spring/fall clock changes, including the duplicated autumn hour. Use UTC identity, not local-hour strings, for sorting and snapshot comparisons.
- Test provider parsers with real-schema fixtures: optional fields, nulls, mismatched arrays, unknown symbols/coverage, HTTP failure, expired/stale data, conditional cache response, malformed JSON, and bounded retry.
- Test distinct snapshot comparison at identical valid times, point isolation, deduplication, initial history, pruning, and interrupted/malformed cache recovery.
- Verify projection using independent reference coordinates or authoritative transform outputs, plus known pixel/axis checks. A round-trip alone is insufficient to detect a consistently wrong projection.
- Synthetic radar fixtures: translated eastward band, south-passing band, shrinking comparable wet area, stationary field, missing mask, irregular frame spacing, crop exit, conflicting local motion, and insufficient frames. Each should emit appropriate evidence/uncertainty, not just a string chosen from its fixture name.
- Verify polling stops when backgrounded, requests deduplicate, point changes cancel/discard obsolete work, and source failures preserve the other last-good data.

## Build evidence

The implementing agent should record commands and outcomes for:

1. `testDebugUnitTest`, `lintDebug`, and `assembleDebug` with a compatible Gradle JDK.
2. Wrapper and dependency resolution, standard Gradle Run task requirements, and reproducible output at `dist\CloudBreaker.apk`.
3. APK signature verification and stable project key; namespace/application ID distinct from BedtimePlayer.
4. Merged manifest upright portrait, exported launcher, Internet permission, and absence of copied media service/permissions.
5. Production launch uses real provider responses; fixtures/demo output cannot silently replace network failures.
6. No secret/contact placeholders, duplicated transcript, reference-project app identity, signing key, or generated caches accidentally copied into the project.

An unavailable MET contact is a documented optional-source limitation. Radar decode/projection not yet verified is a real missing capability, and must not be described as finished motion analysis.

## Connected Samsung checks

- Open this folder in Android Studio; sync with JDK 21; select the already authorized Samsung; Run without executing `build.ps1` first.
- Cold launch with real data; inspect hourly icons, temperature, chance line/precipitation bars, wind/gust values, and source details behind settings.
- Browse evening and a later day, swipe every hourly section to verify shared alignment, open settings/details, switch Forecast/Radar, play/scrub radar, and return to now with reachable bottom controls.
- Inspect radar target placement, orientation, scale, and observation timestamps. Future paths must be visibly inferred.
- Enable auto-rotate and turn the phone: app stays upright portrait. Check large font/display size, cutout/system bars, gesture area, and outdoor legibility.
- Background/reopen and force-stop/reopen: the saved point persists, the forecast opens at the current hour without restoring a planned round, caches remain valid, and polling does not continue unnecessarily.
- Turn network off then on; validate cached and no-cache states, retry behavior, and independent provider failures.
- Install an update using the same app/key: preferences/history survive. Blund/BedtimePlayer remains installed and unaffected.

If there is no authorized device available at delivery, finish all build and fixture checks, provide the APK and exact remaining phone checks, and report the connection limitation. Never claim these phone observations were verified by a unit test or manifest inspection.

