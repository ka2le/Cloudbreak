# Weather data and interpretation contract

## Rain/snow comparison — 23 November 2026

Weather type now has a separate app interpretation; provider WMO codes, raw forecast history, quantities and probabilities are retained. Open-Meteo rain/drizzle/freezing-rain codes mean liquid precipitation; snow codes mean snow. Positive liquid and snow components in the same accumulation interval also provide mixed evidence. There is no temperature cutoff. A dry code or chance alone does not become a wet type.

Parse MET `next_1_hours.summary.symbol_code` as a symbol valid from its timeseries instant through one hour later, exclusive of the end. Do not synthesize symbols for later rate-only samples. Recognize documented rain, snow and sleet families, their intensity/shower/thunder variants and day/night suffixes; unknown strings do not establish a phase. Require `radar_coverage=ok` and provider update/fetch ages both within 0–15 minutes. MET failure is optional, not a forecast failure.

For a covered valid time: agreeing rain/rain stays rain, snow/snow stays snow, rain/snow becomes mixed in either order, and either source reporting mixed/sleet stays mixed. A single usable wet type is retained. Mixed means forecast sleet, mixed precipitation or source disagreement; it is not an observation or calibrated probability. The current hourly column compares at the current instant because MET can begin partway through that hour; other hourly columns compare at their starts. Daily icons compare at local noon only, preserving their representative midday meaning. Each tap's details retains contributing types and MET period/update/fetch times. Water-equivalent bars and precipitation chances remain exclusively Open-Meteo.

Notification weather callouts use this same comparison inside their actual sampling/coverage times; multiple rain/snow events in one callout's coverage also retain a mixed symbol. Compact notification text uses rain + snow glyphs, while the chart draws a native combined rain/snowflake icon. A one-shot optional MET request accompanies each notification delivery/Send now; a failed request preserves Open-Meteo delivery. No new background polling or location work is added. See [MET's nowcast documentation](https://api.met.no/weatherapi/nowcast/2.0/documentation) and [data model](https://api.met.no/doc/nowcast/datamodel).

Implementation update: the prototype verified live Open-Meteo and MET Norway responses. Listed QCOMP image downloads returned HTTP 401; regional playback uses the separately identified public SMHI REST `comp` PNG product instead. Its georeferencing is verified, but clear/no-data encoding remains uncertain, so live motion claims are disabled. See [VERIFICATION.md](VERIFICATION.md) for actual requests, geometry, fixtures and limits.

## Evidence status

Provider documentation and official product listings were checked on **23 October 2026**. This is a design brief, not evidence that Android networking, live payload parsing, radar decoding, or course-level accuracy has been tested. Recheck the actual response schema and headers while implementing; record fixtures and results. Do not treat statements from the pre-project conversation as a verified API contract.

## Selected sources

### Open-Meteo / GeoNames: place-name lookup

Personal lookup uses `https://geocoding-api.open-meteo.com/v1/search?name=ENCODED_NAME&count=10&language=sv&format=json`, with no new API key. Search begins at two characters after 400 ms of idle typing, cancels obsolete results and caches responses separately for a day. Parse WGS84 coordinates with range validation and use region/country to distinguish same-name matches. Selecting a result saves its coordinates privately; labels can be renamed independently of the weather-cache key. Official [geocoding documentation](https://open-meteo.com/en/docs/geocoding-api) was checked and an actual Uppsala response retained as `fixtures/geocoding-uppsala.json`. Search errors never manufacture a point or replace saved locations.

Current location uses the phone's actual foreground fix, with its timestamp retained independently of weather fetch time. A denied permission, disabled service or timeout keeps the previous usable point. Reopening a previously selected Current location starts from its saved actual fix and attempts a new one; show a brief error/last-fix notice when it cannot be updated or is older than 15 minutes. No background fixes are taken. All weather/history remains partitioned by coordinate key, and all display times currently remain Europe/Stockholm.

### Open-Meteo: main hourly forecast

Use the public Forecast API for hourly probability, amount, wind/gusts, and temperature. `precipitation` includes rain, showers, and snow. Its hourly amount and probability describe the preceding hour, not an interval beginning at the timestamp. Probability concerns precipitation above 0.1 mm and comes from ensemble data; it is not a course-specific certainty. Wind defaults to km/h unless explicitly overridden. Source: [Forecast API documentation](https://open-meteo.com/en/docs).

The free endpoint permits personal non-commercial use without an API key. Published limits are fewer than 10,000 calls/day, 5,000/hour, and 600/minute. Attribution is required under CC BY 4.0. Cache well below those limits. Source: [Open-Meteo terms](https://open-meteo.com/en/terms).

Starting request, to validate during implementation:

```text
https://api.open-meteo.com/v1/forecast?latitude=59.8586&longitude=17.6389&hourly=temperature_2m,apparent_temperature,is_day,precipitation_probability,precipitation,rain,showers,snowfall,weather_code,wind_speed_10m,wind_gusts_10m,wind_direction_10m&daily=sunrise,sunset&forecast_days=4&past_days=1&wind_speed_unit=ms&timeformat=unixtime&timezone=Europe%2FStockholm
```

Application decisions:

- Use automatic/best-match model selection initially. Record request/model metadata where actually available; do not invent a model run timestamp.
- Retain the returned units and validate them. Convert at the provider boundary into canonical domain units.
- Request daily `sunrise,sunset` alongside hourly values. Preserve their Unix instants and format in Stockholm time once; do not shift them like preceding-hour precipitation. Cache events with the forecast/history. Null/zero events (including polar conditions) are omitted; older saved forecasts remain usable without solar annotations.
- Calculate civil dusk independently for the requested coordinates at the evening descending crossing of geometric solar elevation -6°, using NOAA/Meeus Julian-century solar-position equations and a bounded crossing search over the actual Stockholm calendar day. Run off the main thread, including when restoring old history. No crossing means no dusk marker. This is not moonrise or a guarantee of usable light; clouds, terrain and trees are not modelled. Keep calculated events distinguishable from Open-Meteo sunrise/sunset in accessible descriptions and source details. References: [NOAA solar calculation details](https://gml.noaa.gov/grad/solcalc/calcdetails.html), [USNO definitions](https://aa.usno.navy.mil/faq/RST_defs). An actual [USNO Uppsala response](https://aa.usno.navy.mil/api/rstt/oneday?date=2026-10-24&coords=59.8586,17.6389&tz=2) is retained as a test fixture.
- Request enough earlier data to show the preceding context and safely cover normalized interval boundaries. Four forecast calendar days allow a rolling 72-hour view even when opened late today; trim in the UI and check the actual last covered interval.
- Treat `rain` and `showers` as components, not amounts to add on top of total `precipitation`. Label mixed/frozen conditions appropriately.
- Fine temporal resolution does not guarantee finer independent model skill. Do not manufacture 15-minute forecasts by drawing an hourly series more smoothly.

### MET Norway: optional point nowcast

Nowcast 2.0 provides short-range Nordic forecasts, including Sweden, over two hours, updated about every five minutes. Radar coverage can be usable, temporarily unavailable, or absent; precipitation may be missing even when other fields exist. Source: [Nowcast documentation](https://api.met.no/weatherapi/nowcast/2.0/documentation).

`precipitation_rate` is an instantaneous mm/h rate; `precipitation_amount` is mm over its stated period. The provider uses radar motion extrapolation and other weather inputs. These point responses do not provide the surrounding radar field. Source: [Nowcast data model](https://api.met.no/doc/nowcast/datamodel).

```text
https://api.met.no/weatherapi/nowcast/2.0/complete?lat=59.8586&lon=17.6389
```

Identify the application through a custom User-Agent and a genuine contact route. Respect `Expires`, conditional requests, coordinate precision of at most four decimals, and foreground-only mobile fetching. Keep attribution and license links. Source: [MET API terms](https://api.met.no/doc/TermsOfService).

Implementation requirement: obtain an existing user-provided genuine contact value if available; never invent an email or project URL. As of 1 December 2026, the user confirmed `cloudbreak.contact@gmail.com` as the public Cloudbreak contact, used by default. Support an ignored local configuration/Gradle property such as `metContact` for forks. An explicitly empty value keeps this adapter inactive with a clear status in source details while forecast plus SMHI radar remain available. Do not repeatedly call with a generic or known-blocked User-Agent.

Inspect actual `properties.meta.radar_coverage`, units, updated time, timeseries structure, and optional period blocks from a real payload/schema before finalizing a parser. Unknown coverage values mean unknown, not usable radar. Do not equate HTTP 200 with usable precipitation coverage.

### SMHI: regional radar observations

Use the quality-composited QCOMP product. SMHI publishes PNG and HDF5 composites, nominally every five minutes, with six hours of availability. PNG uses SWEREF 99 TM / EPSG:3006. The official format note names the products and gives projected bounds; it lists corners in northing/easting order, so axis order needs explicit validation. Source: [SMHI radar file description](https://data-download.smhi.se/data/example_files/meteorology/radar/Filecontent_README).

The official download listing exposes timestamped QCOMP files. Discover available observations rather than assuming an exact latest filename exists. Source: [Current radar files](https://data-download.smhi.se/data/meteorology/radar/).

SMHI open-data terms require credit, disclosure of modifications, documented data access, caching, and avoiding unnecessary load. Source: [SMHI open-data conditions](https://www.smhi.se/data/om-smhis-data/villkor-for-anvandning).

Implementation choices and verification work:

1. Start by inspecting one published PNG and its metadata: dimensions, palette, transparency, missing/undetect values, timestamp meaning, bounds, and orientation. The user subsequently requested a green-to-blue display ramp: recolour only known chromatic echo entries, retaining transparent/grey/unknown pixels and original cached bytes. Identify the display modification; do not infer quantitative mm/h from it.
2. Transform the saved WGS84 point into EPSG:3006 using a tested transform. Check its plotted location independently against recognizable geography or an authoritative transform. Do not interpolate longitude/latitude directly into projected pixels.
3. Crop around Uppsala only after decoding/georeferencing correctly. Avoid cropping away upstream motion evidence. Bound full-frame downloads, in-memory bitmaps, and derived crops.
4. A PNG can support observation display and motion tracking when precipitation masks and intensity ordering are verified. Pixel color/alpha is not automatically mm/h. Do not claim numeric radar intensity or weakening from an unknown palette.
5. If numeric fields are required, evaluate HDF5/ODIM metadata, scaling, projection, gain/offset, and nodata/undetect semantics using an Android-compatible decoder. A desktop-only parser does not meet delivery requirements.
6. Use distinct known timestamps. Gaps, missing coverage, and invalid pixels remain explicit. A 404 for a frame is not a dry image. Do not switch to a scraped private website endpoint.

A small schematic backdrop avoids dependence on map tiles, keys, and tile-service policies. It still needs correct georeferencing, target, north, scale, and context. A paid basemap is not required.

### SMHI forecast: later option

The current forecast family is SNOW1gv1 (`category/snow1g/version/1`), replacing older PMP3gv2 tutorials. SMHI announced retirement of PMP3gv2 on 31 March 2026. Sources: [SMHI API migration notice](https://www.smhi.se/data/om-smhis-data/uppdateringar-oppna-data/uppdateringar-i-smhis-oppna-data/2025-09-12-nya-apier-for-meteorologiska-prognoser-och-analyser), [SNOW examples](https://opendata.smhi.se/metfcst/snow1gv1/examples).

Do not add this as another mandatory initial provider. Regional forecast fields could later support observed-versus-predicted spatial matching. A point forecast cannot do that by itself.

## Canonical time and missing-data rules

- Store time as UTC instants. Render weather times in `Europe/Stockholm`, including daylight-saving transitions and day changes. Do not add a fixed UTC offset to Unix timestamps twice.
- Normalize accumulation fields into explicit `[start, end)` intervals. For an hourly sum stamped 15:00, the documented preceding-hour interval becomes 14:00–15:00. Keep the provider timestamp as provenance.
- Instantaneous temperature/wind values retain their instant semantics. If a summary treats them as representative of an hour, record that sampling approximation; do not change their raw timestamps to match amount bars.
- Rate is mm/h, amount is mm. Integrate rate only across valid supported intervals, with a documented interpolation rule and gap cutoff. Never sum rate values as millimeters.
- Null, absent, out-of-coverage, stale, and numeric zero are different states. Do not bridge gaps with zero or silently interpolate through a missing time span.
- Track `fetchedAt`, provider update/run time when available, and observation/valid intervals separately. Open-Meteo `generationtime_ms` is request processing duration, not forecast issuance time.

## Direct hourly display

The user removed activity planning. Do not require a start/duration, summarize a round, or highlight one on a chart. Show each precipitation interval's amount and probability directly. Never sum hourly probabilities or multiply the amount by probability.

Each column labels its start time. Match precipitation and the preceding-hour maximum gust via their normalized interval; match instantaneous temperature, weather code, day/night flag, wind speed and direction at that column's start instant. Request `weather_code` and `is_day` for truthful day/night weather symbols. Unknown or absent fields remain unknown. These fields are documented in the [Open-Meteo Forecast API](https://open-meteo.com/en/docs).

Legacy pure interval-summary helpers/tests may remain internally, but are not a product requirement and must not reintroduce round-planning UI.

## Refresh, storage, and source health

Application defaults, subject to stricter provider headers:

| Source | Foreground refresh target | Stale treatment |
| --- | --- | --- |
| Hourly forecast | About every 30 minutes | After 3 hours since successful fetch, show a brief saved-forecast notice; also check valid horizon |
| Provider nowcast | No earlier than expiry; roughly 5-minute cadence | Over 15 minutes since provider update, no fresh timing claim |
| Radar listing/new frames | About every 5 minutes while viewed/needed | Latest observation over 15 minutes old disables current-motion claims |

These are conservative app policies, not guarantees of provider accuracy. Retain observed/updated age and fetch age in source details where supplied; routine age text is not part of the main screen. A just-downloaded old image is still old. Manual refresh respects expiry and deduplicates requests. Stop polling in the background; foreground resumption checks freshness. Retry with bounded backoff and jitter, honor Retry-After, and preserve the last good cache on errors.

Keep distinct forecast content for about seven days and radar frames for a bounded recent history, initially 90 minutes with a disk byte cap (for example 50 MB) and a small decoded-frame memory cache. Evict by age and size. Never download whole-day archives merely to populate the app. A clean install has no forecast-change history; show that truthfully until distinct data arrives.

## Daily notification day parts

The notification's three configured wall-clock times use Stockholm/DST. Temperature can use the value at that instant (linear interpolation only between adjacent valid hourly samples), the lowest or average of hourly samples within a selected ±30 min to ±4 h window, or the sampled minimum–maximum range. Windows clip to the forecast calendar day; missing interior samples produce partial markers, never zero filling. An at-time gap cannot be bridged across missing hours. Details identify the actual time/window and interpolation.

Rain coverage defaults to 06:00–20:00, independently configurable from the temperature windows. Positive rain/components or wet weather symbols inside it are assigned to the nearest enabled weather slot; rank wet evidence and then amount so between-slot rain cannot disappear behind sunny point samples. Positive snowfall retains a snow icon. Positive total precipitation with unknown phase uses an umbrella; chance alone does not create a wet icon. Incomplete amount coverage marks the affected icon partial. Turning the catch-between-times option off uses actual symbols nearest the chosen times instead. These are representative forecast icons, not observations, calibrated probabilities or arrival estimates.

The separate mm and % fields retain whole-calendar-day semantics: precipitation total and maximum hourly precipitation chance, not an aggregate day/session probability. Their row and order can change without changing their data type. Notification details retain provider/fetch/fix metadata and the representative icon evidence time.

## Interpretation contract

Local motion estimates are heuristics. Test them on synthetic projected fields and real frames before using them in the UI. The intended method and evidence fields are in ARCHITECTURE.

- **Approaching / possibly later:** usable observed rain motion intersects the target area; a later estimated arrival than a comparable stored point-forecast event can support a cautious timing comparison. No original forecast event means no claim it was delayed.
- **Passing north/south/etc.:** coherent motion passes to that side and the uncertainty corridor does not convincingly intersect the target. A broad or conflicting corridor yields Uncertain.
- **Weakening:** comparable valid masks/intensity ranks for a tracked area shrink across several frames. Radar loss or movement outside the crop cannot count as weakening.
- **Uncertain:** stale or too few frames, poor coverage, inconsistent motion, stationary/near-stationary features, splitting/developing showers, edge entry/exit, or weak matching evidence.

Do not force a single explanation when several coexist. Keep statuses distinct from the hourly probability. A fraction of perturbed trajectories reaching the point is model sensitivity, not a calibrated rain probability. Do not infer clouds from precipitation radar, infer causation from surface wind, or promise that extrapolation captures newly forming showers.

Temperature comparison history requests two past days, covering the missing local-midnight sample at the provider fixed-offset/DST boundary. The 26 October live temperature-only responses are retained as regression fixtures. Full local-day means still require every temperature sample.

The notification comparison now integrates hourly temperatures between the earliest/latest configured day-part clock times on each local date (default 08–16). Endpoint interpolation only uses adjacent valid hourly values; interior gaps hide the delta. The centre min–max remains a distinct full-calendar-day sampled range. Uppsala observations research is recorded in research/TEMPERATURE_COMPARISON.md; the app comparison itself still uses Open-Meteo model values.

Notification objects (0.1.8): Emoji-vibe/advice are local personal heuristics, not provider warnings. Default cues: gloves if complete callout-span hourly low <10°C; outer layer instead if <5°C; umbrella for ≥1 mm full-day precipitation (water equivalent); snow for positive snowfall or a snow forecast code; gusts ≥10 m/s during the callout span. Wet-day advice starts at 5 mm; much warmer/colder advice requires a callout-span mean change ≥3°C in magnitude versus yesterday. Thresholds are editable. Positive wet/wind evidence can trigger a cue with partial coverage; missing values never create dry/calm/warm advice. No historical-normal or recent-average claim is made. Narratives are unplaced by default, with selected maxima of 1–4 icons and 1–3 advice items. Raw source/time/coverage distinctions and explanations remain in details/help. Callout-span comparison follows all placed timed objects regardless of row/position; without any, saved callout times provide the fallback span.
