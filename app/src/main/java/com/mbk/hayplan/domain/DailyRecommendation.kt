package com.mbk.hayplan.domain

enum class RecommendedActivity { BEACH, WALK, NONE, UNAVAILABLE }

data class PlaceRecommendation(
    val activity: RecommendedActivity,
    val window: BestWindow? = null,
)

data class DailyRecommendations(
    val gijon: PlaceRecommendation,
    val oviedo: PlaceRecommendation,
)

/** Same thresholds for the default pair and a user-selected destination. */
object DailyRecommendationPlanner {
    fun create(
        gijonBeach: ActivityOutlook,
        gijonHiking: ActivityOutlook,
        oviedoHiking: ActivityOutlook,
        gijonCoastalWeatherAvailable: Boolean,
    ): DailyRecommendations = DailyRecommendations(
        gijon = forPlace(gijonBeach, gijonHiking, gijonCoastalWeatherAvailable),
        oviedo = forPlace(null, oviedoHiking, false),
    )

    fun forPlace(beach: ActivityOutlook?, walk: ActivityOutlook, coastalWeatherAvailable: Boolean): PlaceRecommendation =
        when {
            coastalWeatherAvailable && beach?.bestWindow.isRecommendedBeach() ->
                PlaceRecommendation(RecommendedActivity.BEACH, beach?.bestWindow)
            walk.bestWindow.isRecommendedWalk() -> PlaceRecommendation(RecommendedActivity.WALK, walk.bestWindow)
            beach.hasNoForecast() && walk.hasNoForecast() -> PlaceRecommendation(RecommendedActivity.UNAVAILABLE)
            else -> PlaceRecommendation(RecommendedActivity.NONE)
        }

    /** A known but severe forecast is a clear "no", not missing data. */
    private fun ActivityOutlook?.hasNoForecast(): Boolean = this?.bestWindow == null &&
        this?.windowUnavailableReason != WindowUnavailableReason.SEVERE_CONDITIONS

    private fun BestWindow?.isRecommendedBeach(): Boolean = this != null &&
        score >= 60 && marineCoverage == MarineCoverage.FULL && !hasBlockingWarning()

    private fun BestWindow?.isRecommendedWalk(): Boolean = this != null &&
        score >= 40 && !hasBlockingWarning()

    private fun BestWindow.hasBlockingWarning(): Boolean =
        (warnings.asSequence() + warningPeriods.asSequence().map { it.warning })
            .any { it.priority >= 2 }
}
