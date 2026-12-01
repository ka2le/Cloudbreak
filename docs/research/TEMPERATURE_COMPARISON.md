# Uppsala temperature comparison research — 26 October 2026

Source: [SMHI hourly air-temperature observations, Uppsala Aut (97510)](https://opendata-download-metobs.smhi.se/api/version/latest/parameter/1/station/97510/period/latest-months/data.json), downloaded 26 October 2026. Station owned by Uppsala universitet, listed in SMHI's station network. Attribution: SMHI/Uppsala universitet. See [SMHI observations and quality descriptions](https://www.smhi.se/data/hitta-data-for-en-plats/ladda-ner-vaderobservationer).

The captured JSON contains 3,108 hourly observations spanning 18 June–26 October 2026. Analysis uses only G (approved) observations, converts UTC instants to Stockholm calendar dates, and requires complete 24-hour dates and consecutive complete dates. The partial latest date and incomplete/DST dates are excluded from these statistics. This yields 108 day-to-day pairs; 45 pairs have their later date on/after 1 September. This is a recent seasonal sample, not an annual climatology or a forecast accuracy assessment.

Compare full-day hourly mean changes with time-weighted 08:00–16:00 mean changes. For hourly data the latter is the trapezoidal integral over the eight hours divided by eight (half weight at 08 and 16, full weight at 09–15). Actual app callout minutes can differ and use the same linear interpolation/integration between adjacent hourly values.

| Statistic | All 108 pairs | Sep–Oct, 45 pairs |
| --- | ---: | ---: |
| Median absolute day-to-day change, 24-hour mean | 1.27°C | 1.33°C |
| Median absolute day-to-day change, 08–16 mean | 1.53°C | 1.01°C |
| 08–16 change differs from 24-hour change by ≥1°C | 47 | 16 |
| 08–16 changes by ≥2°C while 24-hour mean changes by <1°C | 8 | 2 |

Examples (later date; compared with previous date):

- 13 July: 24-hour change +0.31°C, 08–16 change +3.43°C.
- 29 August: 24-hour change −0.27°C, 08–16 change −2.96°C.
- 18 July: 24-hour change −6.85°C, 08–16 change −11.48°C.

Interpretation: restricting the time window does not universally make day-to-day changes larger. It makes the comparison describe the hours the user cares about, avoiding cancellation by overnight changes. Following the earliest/latest configured notification callouts is sensible for that purpose. Adding the full-day sampled min–max separately retains some information about colder mornings/evenings/overnights. Neither quantity is a feels-like temperature or a comparison with a climatic normal.

Reproduce with `./tools/analyze-uppsala-temperature.ps1`. Raw response and per-pair results are retained beside this note. No station observations were added as an app dependency: the app still uses same-point Open-Meteo forecast/past-day model data, with provenance in delivery details.
