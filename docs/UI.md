# UI and interaction brief

26 November 2026 notification editing (0.1.15): Valid notification configuration changes persist immediately, including nested time pickers and cue rules. Done/Back/outside closes; there is no Save/Cancel pair for these reversible edits. Invalid coverage edits retain a local draft with the previous valid range active. Empty positions are populated only by a real edit/type choice or explicit Add. The object's editor provides Move and Copy. Move to an occupied destination explicitly says Swap and preserves both configurations; moving to an empty position clears the source. Copy targets empty fixed positions or appends to Expanded row, preserving options and independent edits. Earlier/later controls remain for expanded order. All six fixed slots keep their positions. These operations do not opt in or send notifications, and opening an unchanged editor does not invalidate scheduled work.

25 November 2026 sticky day label (0.1.14): in Hour view, keep the first visible hour's day name pinned at the top left in the existing 20 dp day-label row, centered over one hour column. As the next midnight enters that column, its normal day label pushes the pinned label left and takes over at the edge. Hide the duplicate current-day midnight label; retain upcoming midnight labels and normal daily-view headings. Use actual Europe/Stockholm local dates and retain synchronized horizontal browsing, chart heights, tooltips and controls.

25 November 2026 tooltip correction (0.1.13): weather icon meanings use a tiny anchored tooltip, replacing the earlier dialog. Show on click and keep it until a tap elsewhere; no dimming, buttons or automatic timeout. Place just above the icon with a small gap, flip below if needed, and fit within the screen edges. Outside touches also reach the chart/control beneath. Keep accessible icon labels and announce the tooltip text politely.

25 November 2026 fog revision: use the two native designs in `screenshots/fog-icons-preview.png`. WMO 45 uses a cloud with crisp mist bars; WMO 48 uses split mist bars around a six-armed snowflake. Select freezing fog only from its reported weather code, never from temperature. Both hourly and daily chart weather icons have a 48 dp tap target around the unchanged 30 dp drawing; tap to open a short dismissible meaning label. Timestamp/plot taps retain column inspection and shared scrolling. Labels follow the displayed rain/snow comparison and preserve freezing precipitation and thunderstorms. Notifications distinguish fog (`🌫️`) and freezing fog (`🌫️❄️`).

23 November 2026 rain/snow revision: a mixed weather icon combines blue rain strokes with a pale six-armed snowflake under the existing cloud. Show it for sleet, rain/snow components together, or disagreement between Open-Meteo and fresh MET weather types for the relevant covered time. Agreement keeps that type. Accessible text says Mixed rain and snow, and tapping the column identifies the source evidence; disagreement is not presented as observed sleet. Notifications use a combined rain/snow glyph pair in their existing text slots. Source comparison is near-term only; there is no temperature threshold and no blending of quantities/probabilities. Existing layout and controls are retained.

## Current direction — user correction, 23 October 2026

The user wants weather data to browse, with much less interface text. Disc golf is the purpose; the app does not need to plan or visualize a round. The latest supplied reference guides the blue-grey palette and rounded precipitation panel: pale chance line with labeled dots, blue amount bars, and weather icons inside. This supersedes the previous preference for probability bars. App label: **Cloud Breaker**.

This supersedes the original round/window UI specification.

## Main forecast screen

Tap the location name/chevron for a dark anchored dropdown. Include a small name-search field, then Current location and the favourite saved place in that order, followed by other saved matches and remote results with region/country. Picking a remote result saves and selects it. Saved rows have star/pencil actions; editing supports renaming and deletion while retaining a saved fallback. Preserve the existing Week/Hour/Day/settings controls. Reopen directly to the last chosen weather location, never a compulsory picker; the favourite affects ordering rather than startup. Request phone permission only after Current location is chosen. A failed fix/denial retains usable weather and offers retry or app permissions, with no background tracking.

1. Small saved-location name, Hour/Day icon controls with tiny text labels, and settings icon. Keep scale controls in this existing header to free vertical space for wind. No app-name branding, subtitle, source-age row, or repeated calendar date.
2. A rounded dark precipitation panel holds readable hourly timestamps (or day/date columns), weather symbols, pale grey chance line/points and blue amount bars. Use actual weather codes and day/night data; leave missing weather unknown. Daily weather symbols remain actual midday samples.
3. Keep percent and millimetres on separate scales, never stacked or combined. Label each chance point and each amount bar, using one compact line/bar legend. Missing chance breaks the line; missing amount is a dash, while true dry remains zero. Daily percent is explicitly `max/h`.
4. A distinct rounded temperature panel below contains aligned connected lines and values. Daily highs connect as one line and lows as a second line, with a quiet band between; keep gaps where values are missing. Hourly temperature keeps its single line. Do not place temperature values inside the precipitation panel.
5. A separate wind panel below contains aligned arrows, speeds and gusts in m/s. Arrows indicate travel direction; the provider's angle describes where it comes from.
6. Header clock/calendar icon buttons labeled Hour/Day switch graph scales. Keep Forecast/Radar switching, refresh, and return-to-current-hour icons at the bottom in their existing positions. Each scale keeps its own browsing offset.

Include sunrise/sunset icons and their clock times above them between the precipitation bars, inside the plot itself; do not reserve a separate solar row. Map faint guides to actual provider instants, including local 23/25-hour days, while placing compact time/icon pairs beside bars and above low chance lines. Share the horizontal scroll and existing panel height. Missing events stay absent rather than becoming midnight markers.

Also show a moon outline with the calculated civil-dusk clock time (Sun 6° below the horizon), using the selected point and date. Keep its exact-time guide and avoid overlapping sunset labels. This is a daylight guide, independent of moonrise/phase; explain cloud/tree/terrain effects and the calculation/source distinction in Data sources. Omit the marker when the Sun does not cross that altitude. Current and selected columns have rounded corners inside every panel, with a continuous highlight through the precipitation header/chart. Use `Snow, mm` when visible intervals indicate snow through snowfall or a snow weather code; otherwise use `Rain, mm`, including unknown type. Follow horizontal browsing in both scales. Never display a combined Rain/snow label or abbreviated precipitation. Values remain total water equivalent; wrap the legend when space is limited.

Give the current hour a subtle blue column highlight across the aligned hourly sections and an accented timestamp, with no explanatory label. Keep this independent of tap selection and update it as the clock advances. Immediately left of Hour/Day, show only the current ISO week in the form `V43`, quiet and small. Do not change the scale controls to accommodate it.

All hourly sections share the same horizontal offset and whole-pixel cell widths, including Canvas charts. Swiping any section moves every row together, so evening forecasts are immediately browsable. On launch or reopening after the hour changes, put the current hour second from the left with the previous hour first, including at midnight. Return-to-now uses the same position. Do not interrupt browsing as the clock advances while the app stays open. A brief day label at midnight is sufficient context while crossing days; avoid repeated “Fri 23” labels. Tapping an hour can highlight that single column and reveal its exact precipitation interval; this is inspection, not activity planning.

No planned start time, duration sheet, “Your round”, session totals, or activity shading. Do not restore those controls later. There is no need for a permanent “Motion uncertain” card or a miniature technical-status dashboard.

Use the latest reference's charcoal background, blue-grey surfaces, pale slate chance line and blue precipitation/accent colours, readable numerals and consistent outline weather icons. Section boundaries use rounded panels and spacing. Frequent controls stay low and centered, settings at the top. Preserve 48 dp touch targets, accessible descriptions, system-bar/gesture insets, and upright portrait lock. The reference's round cards, round selection/highlight, course tab and date-shortcut row are not restored.

## Hourly data semantics

Precipitation amount, probability and maximum gust belong to their actual preceding-hour interval. A preceding-hour amount/gust stamped 15:00 appears in the 14:00–15:00 column. Temperature, weather symbol and mean wind/direction are instantaneous and use the sample at the column's start, rather than moving that sample back one hour to match the amount array.

Display missing values as dashes/gaps. No fabricated clear-weather icons or zero rain. Keep mixed/frozen precipitation labeled as precipitation rather than promising liquid rain. Unknown symbols are not a crash.

## Daily scale

The calendar icon shows local calendar-day columns: actual midday weather symbols, temperature minimum/maximum ranges, daily precipitation totals, maximum hourly chance labeled `% max/h`, mean hourly wind and maximum gust. Do not describe the maximum hourly chance as a daily probability. Stockholm daylight-saving days contain 23 or 25 actual hours. Missing fields or the end of the 72-hour horizon produce explicitly partial values marked `*`; an unknown day is not dry. All daily rows share one scroll position, as in hourly mode. Return-to-now returns to today in daily mode.

Daily temperature minima and maxima are connected separately across adjacent days rather than drawn as isolated vertical pills. Labels and partial-day markers remain attached to their actual values.

## Radar and details

Retain real regional observations, target marker, sparse place context, north and scale, observation time, and low-centered play/scrub/latest controls. Distinguish observation time from a forecast. Keep coverage ambiguity visible in the radar view and full evidence behind its info control. The separate MET next-two-hour strip belongs here rather than adding density to the main hourly screen.

Recolour known radar echo colours from slightly green at the weakest end through light blue and blue to dark blue at the strongest end, with a compact Light–Heavy ramp. Preserve transparent, low-alpha, grey, and unknown pixels; recolouring must not turn missing coverage into rain. Preserve original downloaded bytes and label the display modification in attribution. Recolour off the main thread, not during drawing or recomposition. This is a qualitative display scale, not a new mm/h measurement or rain-motion analysis.

Use bilinear enlargement when drawing the radar layer to soften source-pixel blocks. Do not blur the separately drawn labels, marker or scale. This display filtering adds no measured detail and does not modify cached/source pixels or georeferencing; source details identify the approximately 2 km resolution and smoothing.

The supplied `artwork/discgolf-drizzle-icon.svg` is the launcher identity. Use a native adaptive vector conversion, including the system themed-icon layer, without adding app-logo branding to menus or the forecast.

Settings holds the saved point, Data sources, Forecast changes, app version, and attribution links. Source ages, fetched/update timestamps, and parser/provider explanations stay in details. Routine cache hits do not need a notice. Show a compact saved-forecast/unavailable state for materially old or failed data, without repeating minutes-old labels across the main screen.

Settings → Daily forecast now uses a compact switch/time/Send now header, blue-grey live preview, and Title row / Text row cards. Add data, move it between rows, reorder it or hide it; retain at least one item. Day parts default to the title row as actual left/center/right columns, with mm and % in the text row. Daily min–max, a standalone midday icon, wind/gust, location and date remain optional data types. Date/location are hidden by default.

The three day-part cards show their names, configured times and temperature methods in settings. Tap one (or its preview value) to edit time, position, temperature/icon visibility, at-time/lowest/average/min–max mode and the window around that time. Defaults: morning 08:00 lowest ±2 h; midday 12:00 average ±2 h; afternoon 16:00 at time. Notification columns contain only values/icons, with no labels or times. Android keeps its own decorated header; expanded views retain longer custom arrangements.

“Catch rain between times” defaults on for 06:00–20:00, with all-day/custom coverage available. Wet forecast evidence goes to the nearest enabled weather slot, including between selected times; temperature keeps its own sampling method. Probability alone cannot create a rain icon, snow is distinct, and missing coverage gets a partial marker. mm/% still describe 00–24; % is the maximum hourly precipitation chance, explained in settings rather than a max/h notification label. Last delivery details retains actual sampling windows, wet evidence time, source/fetch/fix metadata and uncertainty. Permission is requested only on explicit opt-in/Send now. Optional personal Emoji-vibe/advice objects are available in the notification editor; main-screen controls stay unchanged.

Forecast history remains inspectable after distinct actual snapshots exist. No invented history. Local radar motion remains disabled until coverage semantics can be verified; moving the uncertain card into details does not enable new claims.

## Visual verification

Check readable hourly values, shared scrolling, direct evening/tomorrow browsing, unknown-data states, day/night icons, wind direction and gusts, and large fonts. Inspect the actual emulator screen after changes and keep the Samsung-specific review explicitly pending until performed.

Notification first text row (0.1.7): rain/chance left, full-day min–max at the centre, signed callout-span mean change right, with ±0°C for no rounded change. No visible explanation row. The centred min–max and delta remain separate from the three title callouts.


Latest notification editor (0.1.8) supersedes the older row/field arrangement above: six independent title/text positions accept any object, including independently configured timed forecasts, combined or separate precipitation/chance, full-day range, yesterday change, wind/gust, weather, date/location, Emoji-vibe and short advice. Defaults retain the agreed six values. Expanded row is an optional ordered list, empty by default and absent from compact notifications. Empty slots preserve position. Per-object controls include time/method/window, temperature/icon visibility, rain amount/chance or wind/gust visibility, units, and narrative item limits. Compact advice shows a short priority cue; expanded shows full selected advice. Keep the UI to short labels and controls, with explanations in popups opened by tapping the relevant section/dialog title. The notification settings sheet opens expanded, without changing the other sheets.
