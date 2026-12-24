package com.mbk.hayplan.domain

import java.time.LocalDateTime
import java.time.LocalTime

data class HourlyConditions(
    val time: LocalDateTime,
    val isDaylight: Boolean,
    val airTemperatureC: Double?,
    val precipitationProbabilityPercent: Int?,
    val cloudCoverPercent: Int?,
    val windSpeedKmh: Double?,
    val seaTemperatureC: Double?,
    val waveHeightM: Double?,
    val precipitationMm: Double? = null,
    val sunrise: LocalDateTime? = null,
    val sunset: LocalDateTime? = null,
    val apparentTemperatureC: Double? = null,
    val relativeHumidityPercent: Int? = null,
    val visibilityM: Double? = null,
    val weatherCode: Int? = null,
    val windGustsKmh: Double? = null,
    val uvIndex: Double? = null,
)

enum class Rating(val label: String) {
    POOR("Poor"),
    FAIR("Fair"),
    GOOD("Good"),
    VERY_GOOD("Very Good"),
    EXCELLENT("Excellent"),
}

enum class FactorOutcome {
    POSITIVE,
    MIXED,
    NEGATIVE,
}

data class FactorResult(
    val label: String,
    val value: String,
    val detail: String,
    val outcome: FactorOutcome,
    val points: Int,
    val maximumPoints: Int = 0,
)

enum class ActivityType(val label: String) {
    BEACH("Beach"),
    HIKING("Walk"),
}

enum class MarineCoverage(val label: String) {
    NONE("Weather only"),
    WATER("Weather + water temperature"),
    WAVES("Weather + waves"),
    FULL("Weather + sea"),
    MIXED("Sea data varies by hour");

    companion object {
        fun combine(values: Iterable<MarineCoverage>): MarineCoverage =
            values.toSet().let { if (it.isEmpty()) NONE else it.singleOrNull() ?: MIXED }
    }
}

data class DayRating(
    val rating: Rating,
    val score: Int,
    val assessedHours: Int,
    val goodHours: Int,
    val warnings: List<ForecastWarning>,
    val marineCoverage: MarineCoverage = MarineCoverage.NONE,
    /** Mean normalized known-input score before limits; used only to order displayed-score ties. */
    val knownConditionsScore: Int = score,
    /** Contiguous periods retain when each warning applies instead of reducing the day to bare labels. */
    val warningPeriods: List<ForecastWarningPeriod> = emptyList(),
)

/** [end] is the end of the hour, or sunset when that comes first. */
data class HourlyAssessment(
    val time: LocalDateTime,
    val evaluation: ConditionsScore?,
    val end: LocalDateTime = time.plusHours(1),
)

/** An hour counts while at least this much of its daylight is still ahead. */
internal const val MINIMUM_LIGHT_MINUTES = 20L

/** When the hour starting at [start] stops being useful: its own end or sunset. */
internal fun lightEnd(start: LocalDateTime, sunset: LocalDateTime?): LocalDateTime =
    start.plusHours(1).let { if (sunset != null && sunset.isBefore(it)) sunset else it }

/** True when enough daylight remains in the hour starting at [start], seen from [now]. */
internal fun hasUsableLight(start: LocalDateTime, now: LocalDateTime, sunset: LocalDateTime?): Boolean =
    !maxOf(start, now).plusMinutes(MINIMUM_LIGHT_MINUTES).isAfter(lightEnd(start, sunset))

internal fun HourlyConditions.isUsableAt(now: LocalDateTime): Boolean =
    isDaylight && hasUsableLight(time, now, sunset)

sealed interface DayUnavailableReason {
    data object NoForecast : DayUnavailableReason
    data object MissingDaylightBounds : DayUnavailableReason
    data object NoHoursRemaining : DayUnavailableReason
    data class Incomplete(val ratedHours: Int, val expectedHours: Int) : DayUnavailableReason
}

enum class WindowUnavailableReason { NO_COMPLETE_WINDOW, SEVERE_CONDITIONS }

data class BestWindow(
    val start: LocalTime,
    val end: LocalTime,
    val rating: Rating,
    val score: Int,
    val factors: List<FactorResult>,
    val warnings: List<ForecastWarning> = emptyList(),
    val marineCoverage: MarineCoverage = MarineCoverage.NONE,
    val warningPeriods: List<ForecastWarningPeriod> = emptyList(),
    /** Mean normalized known-input score before limits, used only to resolve displayed-score ties. */
    val knownConditionsScore: Int = score,
)

data class ForecastWarningPeriod(
    val warning: ForecastWarning,
    val start: LocalDateTime,
    val end: LocalDateTime,
)

fun ratingFor(score: Int): Rating = when {
    score >= 90 -> Rating.EXCELLENT
    score >= 60 -> Rating.VERY_GOOD
    score >= 40 -> Rating.GOOD
    score >= 20 -> Rating.FAIR
    else -> Rating.POOR
}

/** Pick the warning that is most important to show when space permits only one. */
enum class ForecastWarning(val message: String, val priority: Int) {
    VERY_ROUGH_SEA("Very rough sea.", 3),
    ROUGH_WAVES("Rough waves.", 2),
    CHOPPY_WAVES("Choppy waves.", 1),
    COLD_WATER("Cold water.", 2),
    VERY_STRONG_WIND("Very strong wind.", 3),
    VERY_STRONG_GUSTS("Very strong gusts.", 3),
    STRONG_GUSTS("Strong gusts.", 2),
    MODERATE_GUSTS("Moderate gusts.", 1),
    HEAVY_RAIN("Heavy rain.", 2),
    RAIN("Rain.", 1),
    POSSIBLE_RAIN("Possible rain.", 1),
    FREEZING_TEMPERATURES("Freezing temperatures.", 2),
    COLD("Cold.", 1),
    EXTREME_HEAT("Extreme heat.", 2),
    HOT("Hot.", 1),
    OVERCAST("Overcast.", 1),
    VERY_LOW_VISIBILITY("Very low visibility.", 2),
    LOW_VISIBILITY("Low visibility.", 1),
    EXTREME_UV("Extreme UV · Use protection.", 1),
    VERY_HIGH_UV("Very high UV · Use protection.", 1),
    THUNDERSTORM("Thunderstorm.", 3),
    FREEZING_RAIN("Freezing rain.", 3),
    HEAVY_RAIN_OR_SNOW("Heavy rain or snow.", 3),
    FOG("Fog.", 2),
    MODERATE_RAIN_OR_SNOW("Moderate rain or snow.", 2),
    LIGHT_RAIN_OR_SNOW("Light rain or snow.", 1);

    fun contains(text: String): Boolean = message.contains(text)

    /** Resolve equally broad display priorities by the urgency of the condition. */
    val tieBreakPriority: Int get() = when (this) {
        THUNDERSTORM -> 100
        FREEZING_RAIN -> 95
        HEAVY_RAIN_OR_SNOW -> 90
        VERY_STRONG_GUSTS -> 85
        VERY_STRONG_WIND -> 80
        VERY_ROUGH_SEA -> 75
        EXTREME_HEAT, FREEZING_TEMPERATURES -> 60
        VERY_LOW_VISIBILITY, FOG -> 55
        HEAVY_RAIN -> 50
        ROUGH_WAVES -> 48
        STRONG_GUSTS -> 45
        COLD_WATER -> 40
        EXTREME_UV -> 35
        else -> 0
    }
}

fun primaryWarning(warnings: List<ForecastWarning>): ForecastWarning? = warnings.maxWithOrNull(
    compareBy<ForecastWarning> { it.priority }.thenBy { it.tieBreakPriority },
)

fun primaryWarningPeriod(periods: List<ForecastWarningPeriod>): ForecastWarningPeriod? {
    val warning = primaryWarning(periods.map { it.warning }) ?: return null
    return periods.filter { it.warning == warning }.minByOrNull { it.start }
}
