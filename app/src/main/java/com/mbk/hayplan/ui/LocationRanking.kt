package com.mbk.hayplan.ui

import com.mbk.hayplan.data.HayPlanLocation
import com.mbk.hayplan.data.LocationForecast
import com.mbk.hayplan.domain.ActivityOutlook
import com.mbk.hayplan.domain.ActivityType
import com.mbk.hayplan.domain.MarineCoverage
import com.mbk.hayplan.domain.ratingFor
import java.time.LocalDate

internal const val VISIBLE_LOCATION_LIMIT = 6

// Locations rank by the day score; the best window is shown on each card but never reorders them.
// Inland Beach estimates follow real beaches, regardless of their numerical score.
internal fun rankLocations(
    forecasts: List<LocationForecast>,
    outlooks: Map<String, ActivityOutlook>,
    activity: ActivityType = ActivityType.HIKING,
    coarseScores: Boolean = false,
): List<LocationForecast> = forecasts.sortedWith(
    compareBy<LocationForecast> { noBeach(it, activity) }
        .thenByDescending { rankingValue(outlooks[it.location.id]?.day?.score, coarseScores) }
        .thenByDescending {
            if (!coarseScores) 0 else coverageValue(outlooks[it.location.id]?.day?.marineCoverage)
        }
        .thenByDescending { rankingValue(outlooks[it.location.id]?.day?.knownConditionsScore, coarseScores) }
        .thenBy { it.location.id },
)

/** Beach at an inland place is only an estimate: such rows sink to the bottom. */
internal fun noBeach(forecast: LocationForecast, activity: ActivityType) =
    activity == ActivityType.BEACH && forecast.location.coast == null

/** Every coastal place, and inland towns too when walking. */
internal fun pickable(location: HayPlanLocation, activity: ActivityType) =
    location.coast != null || activity == ActivityType.HIKING

/** Several towns may refer to exactly the same beach. The user's own place wins over its aliases. */
internal fun List<LocationForecast>.distinctDestinations(activity: ActivityType, preferred: String?): List<LocationForecast> {
    if (activity != ActivityType.BEACH) return this
    val preferredCoast = firstOrNull { it.location.id == preferred }?.location?.coast?.coordinates
    return filter { preferredCoast == null || it.location.coast?.coordinates != preferredCoast ||
        it.location.id == preferred }.distinctBy { it.location.coast?.coordinates ?: it.location.id }
}

/** The area's places for one day, best first. */
internal fun HayPlanUiState.rankedPlaces(date: LocalDate = planDate): List<LocationForecast> {
    val outlooks = outlooksOn(date)
    return rankLocations(forecasts.filter { it.location.id in outlooks && pickable(it.location, activity) },
        outlooks, activity, isLaterOutlook(date, now.toLocalDate())).distinctDestinations(activity, myPlaceId)
}

private fun rankingValue(score: Int?, coarse: Boolean): Int = when {
    score == null -> -1
    coarse -> ratingFor(score).ordinal
    else -> score
}

private fun coverageValue(coverage: MarineCoverage?): Int = when (coverage) {
    MarineCoverage.FULL -> 4
    MarineCoverage.WATER, MarineCoverage.WAVES -> 3
    MarineCoverage.MIXED -> 2
    MarineCoverage.NONE -> 1
    null -> 0
}
