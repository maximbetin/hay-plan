# HayPlan maintenance guide

## Scope and architecture

- Native Android app using Kotlin and Jetpack Compose; no accounts or backend.
- Keep the current small three-layer structure: `data` for Open-Meteo/cache/catalog,
  `domain` for pure scoring/planning models, and `ui` for state/presentation.
- Prefer focused changes over a framework-heavy architecture rewrite.

## Behavioral contracts

- `docs/SCORING.md` is the scoring contract. Update it with any calculation change.
- An hour counts with at least 20 minutes of usable light: before sunset and, today, still ahead.
- Day scores average every expected daylight-hour score. Missing required
  weather data invalidates the full-day rating; do not average only known hours.
- The best three-hour window is independent of the day rating. Its score is the plain mean of its hourly
  scores and it never includes an hour limited to Poor; ties prefer the better score before limits, then the earliest.
- Rough waves (over 1.2 m) limit Beach to Good with a warning; only a very rough sea (over 2.5 m) is severe.
- Open-Meteo precipitation probability, precipitation, and gusts describe the preceding
  hour and are deliberately shifted in `OpenMeteoParser`.
- Join weather and marine data by timestamp, never array position or extrapolation.
- Marine inputs are optional for the visible normalized Beach score. Beach ranking uses
  `evidenceScore` so absent optional inputs cannot improve a location's ordering.
- Always surface `primaryWarning`; a high day average must not hide severe conditions.
- Coastal Beach mode uses the named coast reference for weather and marine data. Walk
  (`ActivityType.HIKING`) uses the town/reference weather point. Town weather is an explicit Beach fallback only.
- Cached data is fresh for one hour and may be used after a failed refresh for no more
  than 12 hours. Failed sources retry after 15 minutes.
- Open-Meteo requests batch at most five coordinates while preserving individual cache
  entries, validation, stale fallback, and single-coordinate recovery.
- Dates 3-6 are labelled as later outlooks; day 7 onward is labelled long-range.
- Scoring for the selected date runs off the main thread in `HayPlanViewModel` (`HayPlanUiState.planned()`);
  the screen renders `state.plan` and never calls `DayPlanner` itself. Tests that build a state
  directly call `.planned()`.
- When no daylight remains today, the initial date selection is tomorrow; an explicit choice of today is kept.
- Every activity overview shows the ten highest-ranked locations first, with Show all for the rest.
  No town has a fixed position. The day list ranks by day score (the best window is a card
  highlight, never a sort key); the Week grid ranks by
  each location's best day (band, sea coverage, visible exact score, earliest) and headlines the best
  of them. Inland Beach estimates follow coastal places and never headline Beach. See `docs/SCORING.md`.
- `HayPlanUiState.planned()` scores the week (today to day 6) for every location in one pass, and
  day plans inside it reuse those outlooks, so the grid, cards and detail chart share objects. It also
  keeps the other activity's week (`otherWeek`), so switching activity swaps the two without rescoring.
- Cards show "Best 3 hours" only when that window is rated Good or better.
- Daily notifications are opt-in, default to approximately 09:00 Europe/Madrid, and request
  notification permission only when enabled. Oviedo considers Walk; Gijón prefers a
  complete, fully marine-informed Very Good Beach window and otherwise considers Walk.
- Preserve the explicit limitations: the score estimates comfort, not safety, and does
  not assess beach flags, currents, tides, water quality, exact trails, or elevation.

## UI and localization

- Preserve the compact phone-first flow: the app opens on the Week grid (Week is the first date chip),
  activity, ranked cards or the week grid, then details. The grid's headline shows both activities. The place switcher (Week header and detail title) is an outlined teal pill with a pin, the region and a chevron, never plain text; in details it switches location in place. Its picker has Asturias / Spain tabs (`PlaceArea`); inland towns appear for Walk only (`pickable`), and the week recommends within the last picked place's area.
- Activity names: English "Beach" and "Walk"; Spanish "Playita" and "Paseíto" (deliberately playful).
- A score is stated once per place: `RatingValue` (compact pill on cards, headline in details). Warnings use
  `WarningLine`, never a rating colour. The date strip (its first chip is Week) and week grid cells choose the date; the detail
  7-day chart is read-only.
- Maintain English and Spanish behavior, system-language default, decimal localization,
  light/dark contrast, 48dp touch targets, and non-color status labels (week cells: numbers, rating dots, "!" for hidden hazards).
- Warnings, source issues, and unavailable reasons are typed. Do not introduce behavior
  that compares translated or English display sentences.
- Text rendered only by composables lives in `strings.xml` (`localizedString`). The remaining
  `UiStrings` map translates domain-emitted English (warnings, factor labels, unit suffixes) and
  the pure presentation helpers that JVM tests cover; migrate it incrementally rather than mixing
  new business logic into strings.

## Verification

On Windows, keep Gradle state inside the workspace to avoid the invalid `C:\.gradle` path:

```powershell
$env:GRADLE_USER_HOME='C:\Users\MBK\hay-plan\.gradle'
.\gradlew.bat --no-daemon --console=plain testDebugUnitTest compileDebugAndroidTestKotlin lintDebug assembleDebug assembleRelease
```

- Current baseline: 145 JVM tests and 5 instrumented Compose tests, zero failures; Android lint reports no issues.
- `compileDebugAndroidTestKotlin` only compiles the Compose tests. Run `connectedDebugAndroidTest`
  when an emulator or phone is available (the `Pixel_10` AVD on Android 16 works; Espresso is pinned
  to 3.7 because the transitive 3.5 crashes its idle check there).
- Use `git diff --check` and keep the working tree free of generated artifacts.
- A push to `main` triggers `.github/workflows/android.yml` and publishes a latest APK.
  Never push when the user asks not to trigger a release.

## Previous released state

- Released commit: `65b8d0b` (`HayPlan 0.9.4.35`, tag `auto-35`).
- The release workflow completed successfully on 2026-09-28.
- Manual phone checks still useful: narrow width, large font, TalkBack, Spanish, and dark mode.
