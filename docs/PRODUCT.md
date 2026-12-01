# Product brief

## User's stated aim

This is a personal weather app, primarily for disc golf around Uppsala. The user values Weather24's hourly likelihood and amount data and wants a much better personal interface. A statement such as "rain at 14:00" is insufficient: duration, amount, surrounding hours, and timing uncertainty determine whether a 14:30–16:30 round looks promising.

The user also wants to understand where previously expected rain went. Is it still approaching, arriving late, passing south of Uppsala, or weakening? Rain already happening elsewhere matters even when the target point is dry. The app should support the user's judgment with evidence rather than reduce everything to a confident go/no-go badge.

The implementation approach and UI preferences come from BedtimePlayer: native Kotlin/Compose, personal APK, directly runnable through Android Studio on the Samsung, dark minimal UI, fitting icons, frequent actions within thumb reach, upright portrait.

## First useful release

All of the following belong in the initial implementation target. The stages in PLAN are a build sequence, not permission to stop at a basic forecast screen.

1. **Hourly rain view:** probability and amount with a common time axis, clear units, surrounding hours, today/tomorrow browsing, and useful wind/gust information. Temperature is secondary.
2. **Direct hourly browsing:** show aligned weather symbols, a pale chance line with blue precipitation bars in a rounded panel, then temperature and wind direction/speed/gusts in distinct panels below. The user judges their own timing, including an evening round. There is no round planner, start/duration input, session summary, or highlighted activity window. App name: Cloud Breaker.
3. **Regional radar:** a real, georeferenced Uppsala-area precipitation view with recent frames, local point marker, time labels, scrub/play controls, and an explicit no-data state. It must help the user see rain approaching or passing elsewhere.
4. **Conservative local interpretation:** use successive usable radar frames to estimate rain motion and offer short states such as Approaching, Passing south, Weakening, or Uncertain. Offer an arrival range only when supported. Keep the radar evidence accessible.
5. **Provider nowcast:** integrate MET Norway's short-term point data if its identification requirement can be met; show coverage and freshness separately. Lack of this optional source must not disable the main app.
6. **Forecast changes:** store actual fetched snapshots locally and compare the same future hours between distinct snapshots. Show previous versus latest rain timing/amount without treating repeated fetches of identical data as model agreement.
7. **Reliable everyday behavior:** remember the saved point; cache data for offline reopening; survive missing fields, provider failures, process recreation, and stale observations. Keep routine source ages in details rather than the main view.
8. **Complete Android delivery:** Gradle project, icons, APK, build/install helpers, tests, and honest verification evidence.

Regional radar is central, not a decorative future tab. Start with a small verifiable motion algorithm. If a real data-format or provider constraint prevents a capability, finish unaffected features and document the exact evidence and impact; a generic "coming soon" is not completion.

## Implementation defaults

These settle details the user did not specify and can be changed later without a redesign.

| Choice | Default |
| --- | --- |
| Geographic scope | Uppsala initially; several personal saved locations and one favourite; Swedish radar coverage remains bounded |
| Initial point | Uppsala center, 59.8586 N, 17.6389 E; not an assumed disc golf course |
| Changing point | Header dropdown with name search, saved-place rename/delete, Current location first and favourite next; restore last selection directly |
| Language | Short English labels, matching the current personal app; strings in resources |
| Units/time | °C, mm, mm/h, m/s, km; 24-hour Europe/Stockholm local time |
| Browsing | Opens at the current hour; shared horizontal scrolling and clock/calendar hourly/daily views; no planned session |
| Forecast horizon | Next 72 hours, with readable aligned hourly columns |
| Radar region | Roughly 150 km radius initially, with local zoom/crop; motion needs context outside the point |
| Radar history | Aim for the latest 60–90 minutes; fetch only available distinct frames |
| Local extrapolation | Up to 60 minutes initially; uncertainty grows with lead time |
| Storage | Settings and bounded caches/snapshot history on device |
| Refresh | Foreground only, provider cache rules first; manual refresh low on screen |

UI correction from the user on 23 October 2026 supersedes the original activity-window brief. Remove app-name branding, "Your round", repeated dates, routine cached-minute labels, and persistent uncertain-status cards. Keep the useful location name and weather information. Use compact day context only when browsing requires it; full source timestamps remain in details.

## What the app should help the user infer

- A large rain band forecast before and after the round is more concerning than one isolated drizzle hour, even if the predicted arrival time is imperfect.
- If rain started earlier and the band is visibly passing, the selected window may look better; the app still needs evidence before calling it clear.
- If the forecast rain has not reached the point yet but observed rain is upstream and approaching, "late" is plausible.
- If regional motion passes south of the target, the observed track may miss it. That is an inference with uncertainty, not proof of a wind shift.
- A smaller/weaker observed area may suggest weakening. Missing radar coverage cannot support that inference.

## Scope boundaries

No accounts, ads, social features, leaderboard, course database, round scoring, worldwide city catalog, Play Store rollout, subscriptions, or backend in the initial app. No background location tracking or continuous background polling. The later user request adds an opt-in scheduled daily forecast notification, with a time and selectable weather values in settings. Optional Emoji-vibe and short personal advice objects are now implemented as configurable local threshold cues, unplaced by default. These complement raw values and do not provide calibrated clothing, comfort or activity guarantees. No ML model, on-phone numerical forecast, or promise of calibrated hyperlocal rain prediction.

The user's later saved-location request adds lightweight place-name lookup via Open-Meteo/GeoNames, not a maintained city/course database. Current location uses an optional foreground Android fix with explicit in-context permission, keeps a last actual fix for reopening, and leaves saved-place weather usable after denial or timeout. The favourite controls ordering; it does not override the last chosen startup location. Stockholm display time remains explicit for all places.

Identifying a specific forecast rain system and proving a geographic forecast displacement requires regional forecast fields and a matching method. The first release can compare point forecast timing with observed regional motion, but must not claim that this proves it found the exact system predicted earlier. Full gridded forecast verification is a later extension.

Do not impose a personal tolerance for drizzle or wind as a universal rule. Keep raw values prominent. Any heuristic labels or thresholds need explanation in details and explicit naming as app estimates.

