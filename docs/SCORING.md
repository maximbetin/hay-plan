# Scoring rules

These are initial personal-preference heuristics, not scientifically validated
safety thresholds. Adjust them in `ActivityScorer`; protect changes with tests.
The number shown out of 100 is a comfort score, not forecast confidence or a
probability that an activity will be safe or enjoyable.

## Whole day versus best window

1. Select the calendar date in the comparison area. Evaluate the hours in each place's
   local time (Canary Islands time for Gran Canaria and Tenerife). Keep hours that
   start after sunrise and have at least 20 minutes of light before sunset. Today keeps the hour
   in progress while 20 minutes of its light remain. Ranges that reach sunset end at sunset.
2. Score every eligible hour independently. Walk normalizes its required factors to
   100. Beach keeps optional sea points unsupported when missing and therefore uses
   earned points against the full 100-point profile. Then apply any condition limits.
3. The **day score** is the arithmetic mean of those capped hourly scores,
   rounded to the nearest integer. It is NOT the maximum window score.
4. Every expected daylight hour must have that activity's required weather inputs.
   Sunrise/sunset bounds also detect truncated forecast edges. Missing values or
   gaps mean no full-day rating; the app must not average only the known good hours.
5. Independently evaluate contiguous three-hour windows. Skip any window with an hour limited
   to Poor (19), then choose the highest score. Tied windows, common when a limit holds every
   hour at 59, prefer the higher score before limits and then the earliest. When only
   such Poor windows exist there is no best window. Partial days may still have a complete window.

Sea temperature and wave height are optional, independently: absent, invalid or
inapplicable values earn no points. Beach's supported score always uses the full
100-point profile, so missing sea evidence cannot produce a perfect Beach rating.
The UI distinguishes Weather only, Weather + sea, partial sea data, and coverage
that varies by hour. These labels describe inputs, not forecast confidence.

Window ratings use the same mean of capped hourly scores as day ratings and nothing else, so
the visible hourly rows reproduce both and the best hours normally rate at least as well as the day.
For the window's displayed factors, temperatures/clouds are averages, wind/waves/
rain chance are maxima, and rainfall is summed. A sea summary value is shown only
when present throughout the window; known limiting sea conditions still apply to their
own hours even if other hours lack sea data. Aggregates can add a window warning, such as
rain that adds up, but never lower its score.
Cold-water/freezing/high-heat limits inspect individual air and apparent temperatures so
an uncomfortable extreme cannot disappear into the average. Factor values are
window summaries; points are assigned per hour, not to those displayed averages.

A 12-hour day with three excellent hours and nine poor hours is a poor/fair day
with a potentially excellent window, not an excellent day. Day warnings indicate
limiting conditions during some hours; they are not claims that every hour is unsafe.
The highest-priority warning and its affected time remain visible even when the
arithmetic day average is Very Good or Excellent. A priority-3 warning also adds a
short `severe period` qualifier to the average rating. Equally broad priorities use an
explicit urgency order rather than depending on discovery order. Known warning periods
also remain visible when missing required data prevents a full-day rating.

The rating scale is Poor 0–19, Fair 20–39, Good 40–59, Very Good 60–89,
Excellent 90–100. Detail views also count hours rated Good or better (score >= 40).

## Inspecting the score

The app opens on the week. The place picker groups Asturias, Gran Canaria and Spain.
Choose a place to keep it above the comparison or select the area to return to automatic
suggestions. The picker compares best days in Week and the selected date in day and detail
views. Only Walk offers inland locations. Both Open-Meteo endpoints return UTC. Join by
UTC timestamp, then convert hours and daylight bounds to local time. Update times follow
the location. Daily notifications stay on Asturias time.

The first date chip returns to Week. A date opens the corresponding daily ranking.
Inside a detail the same control changes date in place. A weekly cell opens a single
place and date without pinning it. Back restores the originating list. The hourly table
shows conditions at the assessed timestamp and opens the full breakdown.

The week scores today through day six for every location. Each location's best day is
chosen by rating band, then sea-data coverage, then the exact score where one is shown (days
zero to two), then the earliest date, so a hidden later-day score never beats a visible one.
The app remembers the chosen area, explicit place and activity. A Canary device defaults to
Gran Canaria and others to Asturias. Switching activity keeps compatible places. Week shows
both activities where applicable and distinguishes poor conditions from a lack of ratings.
The updated time refers to the chosen or leading location. Daily rankings use the day score,
never the three-hour window. Rankings group identical beach coordinates. Both towns remain
available from the picker. Each comparison initially includes the top ten destinations.
The weekly grid omits today once daylight has ended. Cells show exact scores through day
two and rating ranges for days three through six. An exclamation mark flags a severe
warning, including when a day cannot be rated. Weather summaries cover all assessed
daylight hours, not just the highlighted window.

Today through day two display exact scores on cards and hourly rows. Days three through
six show rating bands there; opening a calculation still reveals the exact heuristic score.
Day seven onward hides exact scores throughout.
The hourly rows are the exact inputs to the day average; missing expected hours
remain visible as Unavailable. The best three-hour span is highlighted in the list.
When rounding a displayed factor would make it appear to sit on the wrong side of a
scoring boundary, the value uses `<` or `>` to preserve that distinction without
implying extra forecast precision.
Cards and details use the same calculated outlook and best window. Each Beach hourly detail
shows supported points against the full profile and, when sea inputs are missing, the normalized
known-input score as secondary context. It also shows any reductions from condition limits.
Day summaries use the same expected daylight slots; a missing
value in any slot leaves that field Unknown instead of summarizing a partial set.

## Scoring philosophy

The score describes how inviting the weather is for the selected activity, not merely
whether going outside is possible. A perfect score therefore requires every weighted
factor to be in its best band. Ordinary compromises lose points, while a condition that
should rule out an Excellent label applies a rating limit after the weighted calculation.

All non-marine inputs are required: air and apparent temperature, humidity, cloud cover,
sustained wind, gusts, rain probability, rainfall amount, visibility, UV index and WMO
weather code. Missing or invalid values make that hour unavailable rather than silently
assuming favorable weather.

The weighted factors are preference signals, not independent scientific predictors.
Apparent temperature already reflects temperature, humidity, wind and radiation; sustained
wind and gusts are related; rain probability and amount are also related but answer different
questions about likelihood and intensity. Their separate weights deliberately compound
discomfort when several related aspects are poor. The review retained the current weights
because replacing them without recorded user outcomes would create different, equally
unsupported precision. Both activity profiles still total 100 points, and tests protect those
totals and their documented factor maxima from accidental drift.

## Beach (weather maximum 70; optional marine maximum 30)

One combined swimming/sunbathing profile, also usable inland as an explicitly labelled
weather-only outdoor-leisure estimate. It does not assess flags, currents, water quality,
pool temperature or river conditions.

| Factor | Maximum | Best band and reductions |
| --- | ---: | --- |
| Apparent temperature | 15 | 22–27°C: 15; 19–<22 or >27–30: 12; 16–<19 or >30–33: 7; 12–<16 or >33–<35: 3; otherwise 0 |
| Water temperature, when known | 12 | >=21°C: 12; 19–<21: 9; 17–<19: 5; otherwise 0 |
| Wave height, when known | 18 | <=0.4 m: 18; >0.4–0.7: 13; >0.7–1.0: 7; >1.0–1.2: 3; otherwise 0 |
| Cloud cover | 10 | <=20%: 10; >20–45: 7; >45–70: 4; >70–90: 2; >90: 0 |
| Sustained wind | 8 | Shared wind bands below |
| Wind gusts | 7 | Shared gust bands below |
| Rain probability | 10 | Shared probability bands below |
| Rainfall amount | 10 | Shared rainfall bands below |
| Relative humidity | 5 | Shared humidity bands below |
| Visibility | 5 | Shared visibility bands below |

The weather-only maximum is 70. Known water and waves independently add 12 and 18 points.
The displayed score is earned points out of the full 100-point Beach profile: weather-only
coverage can therefore score at most 70, weather plus water at most 82, weather plus waves
at most 88, and complete weather-and-sea coverage at most 100. Missing marine data is not invented as calm
or warm; it contributes no supported points, while the coverage label and known-input detail
explain what was available.

## Walk (100 points; `HIKING` in code)

General outdoor walking weather for the town and nearby area. This intentionally
covers a stroll, an informal local route or an ordinary nearby hike without pretending to
model every path. It is not an exact trail, altitude or mountain forecast.

| Factor | Maximum | Best band and reductions |
| --- | ---: | --- |
| Apparent temperature | 25 | 16–22°C: 25; 13–<16 or >22–25: 22; 10–<13 or >25–28: 17; 5–<10 or >28–31: 10; 0–<5 or >31–<35: 4; otherwise 0 |
| Rain probability | 15 | Shared probability bands below |
| Rainfall amount | 15 | Shared rainfall bands below |
| Sustained wind | 10 | Shared wind bands below |
| Wind gusts | 10 | Shared gust bands below |
| Cloud cover | 15 | <=20%: 15; >20–45: 12; >45–70: 8; >70–90: 4; >90: 0 |
| Relative humidity | 5 | Shared humidity bands below |
| Visibility | 5 | Shared visibility bands below |

Marine conditions do not affect Walk. Cloudiness now affects the comfort score, and an
overcast WMO condition cannot be labelled Excellent even if every other input is ideal.

## Shared point bands and rating limits

- Sustained wind: <=10 km/h earns 100% of its points; >10–15 earns 80%; >15–22
  earns 50%; >22–30 earns 20%; >30–35 earns 10%; above 35 earns 0.
- Gusts: <=20 km/h earns 100%; >20–30 earns 80%; >30–40 earns 50%; >40–50
  earns 20%; >50–60 earns 10%; above 60 earns 0.
- Rain probability: <=5% earns 100%; >5–15 earns 80%; >15–30 earns 55%;
  >30–50 earns 25%; above 50 earns 0.
- Rainfall: exactly 0 mm earns 100%; >0–0.1 earns 90%; >0.1–0.3 earns 65%;
  >0.3–<1 earns 30%; 1–<3 earns 10%; >=3 earns 0.
- Humidity: 35–70% earns 100%; 25–<35 or >70–80 earns 80%; 20–<25 or
  >80–90 earns 40%; more extreme values earn 20%.
- Visibility: >=10 km earns 100%; 5–<10 earns 80%; 3–<5 earns 50%; 1–<3
  earns 20%; below 1 km earns 0.

Limits prevent a hazardous or clearly compromised hour from earning
an implausibly high label. Among them: thunderstorms, freezing or severe precipitation,
wind above 35 km/h or gusts above 60 km/h cap at Poor; fog, moderate precipitation,
rain >=1 mm, very low visibility or gusts above 50 km/h cap at Fair; lighter rain,
reduced visibility, cold/hot apparent temperature or gusts above 40 km/h cap at Good.
Overcast conditions and very high UV cap at 89 (Very Good). Extreme UV caps at Good.
Waves above 0.8 m cap Beach at Good: they spoil a swim, not a sunny beach. Above 1.2 m they also
earn no points and add a rough-waves warning (priority 2). Above 2.5 m, a very rough sea, they
cap at Poor with a severe warning. Water below 16°C caps at Fair. Limits cannot improve a score; the lowest
applicable cap wins.

## API alignment and limitations

Weather and marine series are joined by timestamp, never by array position.
Coastal Beach forecasts use the named coast reference for both weather and marine
conditions. Walk uses the town or documented regional weather reference. If coastal
weather fails but town weather remains available, Beach mode labels that fallback.
Open-Meteo precipitation and gusts describe the preceding hour: values timestamped
12:00 belong to the app's 11:00–12:00 interval. Instantaneous values such as apparent
temperature, cloud cover, humidity, visibility and UV remain on their stated timestamp.
Missing/non-finite values stay unknown. Never extrapolate marine variables into later dates.
Missing sunrise or sunset metadata is reported as unavailable daylight timing, not as though
the day's daylight had already ended.

Dates three through six are labelled as later outlooks that may change. Their cards, hourly
rows, weekly chart and location ordering use rating bands rather than one-point differences;
exact scores remain available only inside calculation details. Day seven onward is labelled
as a lower-confidence long-range outlook and also hides best-window timing. Forecast
conditions and warnings remain visible at every horizon. A forecast is fresh for one hour.
After a failed refresh, saved data may be used with a warning for at most 12 hours.

Ratings estimate comfort, not safety. UV contributes a rating limit and warning,
but the app does not replace official UV or lightning warnings. Beach flags, local
shelter, tides, rip currents, elevation differences, trail surfaces and route hazards
are outside this version. Long-range windows are tentative and labelled as an outlook
in the UI.

## Daily plan notification

The optional notification evaluates today's remaining daylight with the same `DayPlanner`
results shown in the app. Oviedo always considers Walk. Gijón recommends Beach only when
its best complete window scores at least 60, uses the coastal weather forecast, has water and
wave data throughout, and has no priority 2 or 3 warning in any of its hours. Otherwise Gijón
considers Walk. Walk is recommended only for a complete window scoring at least 40 with
no priority 2 or 3 warning in any of its hours. UV remains visible and limits the comfort score,
but does not by itself block an Asturias notification. A lower-quality
known window is labelled as having no strong recommendation; an absent complete window is
labelled unavailable.

Delivery is scheduled for approximately the selected Europe/Madrid time, not as an exact
alarm. The notification uses the normal one-hour cache and the same labelled, maximum
12-hour saved-forecast fallback. Work waits for a network connection. If essential Gijón
coastal, Gijón town or Oviedo weather is still unavailable, it retries three times with a
15-minute linear-backoff base before falling back to Walk or showing the honest unavailable
result. It never turns a missing or severe forecast into a positive recommendation.

An optional single destination replaces the default pair. Coastal places use the Gijón
policy, inland places the Oviedo policy. Tapping the alert opens today's detail for the
first recommended activity and place. If neither has a suitable window, the first place
opens in Walk.
