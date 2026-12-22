package com.mbk.hayplan.ui

import com.mbk.hayplan.domain.ActivityOutlook
import com.mbk.hayplan.domain.ActivityType
import com.mbk.hayplan.domain.HourlyConditions
import com.mbk.hayplan.domain.HourlyAssessment
import com.mbk.hayplan.domain.MarineCoverage
import com.mbk.hayplan.domain.DayUnavailableReason
import com.mbk.hayplan.domain.Rating
import com.mbk.hayplan.domain.ratingFor
import com.mbk.hayplan.data.HayPlanLocation
import java.time.ZoneId
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

internal data class WeatherValue(val label: String, val value: String)
internal data class DayWeatherSummary(
    val headline: String,
    val values: List<WeatherValue>,
    val clouds: String,
    val wind: String,
    val visibility: String,
    val sea: SeaSummary?,
)

internal data class SeaSummary(val water: String, val waves: String)

internal fun dayWeatherHeadline(summary: DayWeatherSummary, language: AppLanguage): String {
    if (language == AppLanguage.ENGLISH) return summary.headline
    val strings = UiStrings(language)
    fun value(label: String) = strings(summary.values.first { it.label == label }.value)
    return "Sensación ${value("Feels like")} · Prob. lluvia ${value("Rain chance")}\n" +
        "Rachas ${value("Wind gusts")} · Nubes ${value("Cloud cover")}"
}

internal fun formatDate(
    date: LocalDate,
    today: LocalDate? = null,
    language: AppLanguage = AppLanguage.ENGLISH,
): String {
    val prefix = when (date) {
        today -> if (language == AppLanguage.SPANISH) "Hoy" else "Today"
        today?.plusDays(1) -> if (language == AppLanguage.SPANISH) "Mañana" else "Tomorrow"
        else -> null
    }
    val numeric = date.format(DateTimeFormatter.ofPattern("dd/MM"))
    if (prefix != null) return "$prefix · $numeric"
    val locale = if (language == AppLanguage.SPANISH) Locale.forLanguageTag("es-ES") else Locale.ENGLISH
    return date.format(DateTimeFormatter.ofPattern("EEE dd/MM", locale))
}

internal fun forecastContextLabel(
    location: HayPlanLocation,
    activity: ActivityType,
    date: LocalDate,
    language: AppLanguage = AppLanguage.ENGLISH,
): String {
    val strings = UiStrings(language)
    val place = listOfNotNull(location.name, location.weatherReference, strings.activity(activity),
        if (activity == ActivityType.BEACH) location.coast?.name else null).joinToString(" · ")
    return "$place\n${formatDate(date, language = language)}"
}

/** Describe exactly the daylight slots being assessed, never just their known subset. */
internal fun dayWeatherSummary(outlook: ActivityOutlook, hours: List<HourlyConditions>, coastal: Boolean = true): DayWeatherSummary? {
    if (outlook.hourly.isEmpty()) return null
    val byTime = hours.associateBy { it.time }
    val slots = outlook.hourly.map { byTime[it.time] }
    fun values(read: (HourlyConditions) -> Double?): List<Double>? {
        val known = slots.mapNotNull { it?.let(read)?.takeIf(Double::isFinite) }
        return known.takeIf { it.size == slots.size }
    }
    fun range(values: List<Double>?): String {
        if (values == null) return "Unknown"
        val low = number(values.min())
        val high = number(values.max())
        return if (low == high) "$low°C" else "$low–$high°C"
    }
    val air = range(values { it.airTemperatureC })
    val feels = range(values { it.apparentTemperatureC })
    val wind = values { it.windSpeedKmh?.takeIf { v -> v >= 0 } }
        ?.let { "${number(it.max())} km/h max" } ?: "Unknown"
    val gusts = values { it.windGustsKmh?.takeIf { v -> v >= 0 } }
        ?.let { "${number(it.max())} km/h max" } ?: "Unknown"
    val chance = values { it.precipitationProbabilityPercent?.takeIf { v -> v in 0..100 }?.toDouble() }
        ?.let { "${it.max().toInt()}% max" } ?: "Unknown"
    val rain = values { it.precipitationMm?.takeIf { v -> v >= 0 } }
        ?.let { "${number(it.sum())} mm total" } ?: "Unknown"
    val clouds = values { it.cloudCoverPercent?.takeIf { v -> v in 0..100 }?.toDouble() }
        ?.let { "${it.average().roundToInt()}% avg" } ?: "Unknown"
    val humidity = values { it.relativeHumidityPercent?.takeIf { v -> v in 0..100 }?.toDouble() }
        ?.let { "${it.average().roundToInt()}% avg" } ?: "Unknown"
    val visibility = values { it.visibilityM?.takeIf { v -> v >= 0 } }
        ?.let { "${number(it.min() / 1_000)} km min" } ?: "Unknown"
    val uv = values { it.uvIndex?.takeIf { v -> v >= 0 } }
        ?.let { "${number(it.max())} max" } ?: "Unknown"
    val sea = if (outlook.activity == ActivityType.BEACH && coastal) SeaSummary(
        range(values { it.seaTemperatureC }),
        values { it.waveHeightM?.takeIf { v -> v >= 0 } }?.let { "${number(it.max())} m max" } ?: "Unknown",
    ) else null
    val details = buildList {
        add(WeatherValue("Air temperature", air))
        add(WeatherValue("Feels like", feels))
        add(WeatherValue("Wind", wind))
        add(WeatherValue("Wind gusts", gusts))
        add(WeatherValue("Rain chance", chance))
        add(WeatherValue("Rainfall", rain))
        add(WeatherValue("Cloud cover", clouds))
        add(WeatherValue("Humidity", humidity))
        add(WeatherValue("Visibility", visibility))
        add(WeatherValue("UV index", uv))
        if (sea != null) {
            add(WeatherValue("Water temperature", sea.water))
            add(WeatherValue("Waves", sea.waves))
        }
    }
    return DayWeatherSummary("Feels $feels · Rain chance $chance\nGusts $gusts · Clouds $clouds",
        details, clouds, wind, visibility, sea)
}

internal fun cardConditions(summary: DayWeatherSummary?, activity: ActivityType, coastal: Boolean,
                            language: AppLanguage = AppLanguage.ENGLISH): String? {
    if (summary == null) return null
    val strings = UiStrings(language)
    fun value(label: String) = strings(compactValue(summary.values.first { it.label == label }.value
        .removeSuffix(" max").removeSuffix(" avg")))
    return if (language == AppLanguage.SPANISH && activity == ActivityType.BEACH && coastal) {
        "Sensación ${value("Feels like")} · Agua ${value("Water temperature")} · Olas ${value("Waves")}\n" +
            "Lluvia ${value("Rain chance")} · Rachas ${value("Wind gusts")} · Nubes ${value("Cloud cover")}"
    } else if (language == AppLanguage.SPANISH) {
        "Sensación ${value("Feels like")} · Lluvia ${value("Rain chance")} · Rachas ${value("Wind gusts")}\n" +
            "Nubes ${value("Cloud cover")} · UV ${value("UV index")}"
    } else if (activity == ActivityType.BEACH && coastal) {
        "Feels ${value("Feels like")} · Water ${value("Water temperature")} · Waves ${value("Waves")}\n" +
            "Rain ${value("Rain chance")} · Gusts ${value("Wind gusts")} · Clouds ${value("Cloud cover")}"
    } else {
        "Feels ${value("Feels like")} · Rain ${value("Rain chance")} · Gusts ${value("Wind gusts")}\n" +
            "Clouds ${value("Cloud cover")} · UV ${value("UV index")}"
    }
}

/** Cards round temperatures and wind to whole units; the inspection sheet keeps the decimals. */
internal fun compactValue(value: String): String {
    val rounded = WHOLE_UNIT_VALUE.replace(value) { match -> match.groupValues[1].toDouble().roundToInt().toString() }
    return SAME_ENDS_RANGE.replace(rounded, "$1")
}

private val WHOLE_UNIT_VALUE = Regex("(\\d+\\.\\d+)(?=(–\\d+\\.\\d+)?(°C| km/h))")
private val SAME_ENDS_RANGE = Regex("(\\d+)–\\1(?=°C)")

internal fun forecastConfidenceLabel(date: LocalDate, today: LocalDate): String? = when {
    isLongRangeOutlook(date, today) -> "Long-range outlook · lower confidence"
    date.isAfter(today.plusDays(2)) -> "Later outlook · forecast may change"
    else -> null
}

internal fun isLongRangeOutlook(date: LocalDate, today: LocalDate): Boolean =
    date.isAfter(today.plusDays(6))

internal enum class ScorePrecision { EXACT, BAND, HIDDEN }

internal fun scorePrecision(date: LocalDate, today: LocalDate): ScorePrecision = when {
    isLongRangeOutlook(date, today) -> ScorePrecision.HIDDEN
    date.isAfter(today.plusDays(2)) -> ScorePrecision.BAND
    else -> ScorePrecision.EXACT
}

internal fun scoreBand(score: Int): String = ratingRange(ratingFor(score))

internal fun ratingRange(rating: Rating): String = when (rating) {
    Rating.POOR -> "0–19"
    Rating.FAIR -> "20–39"
    Rating.GOOD -> "40–59"
    Rating.VERY_GOOD -> "60–89"
    Rating.EXCELLENT -> "90–100"
}

// Equal-height bars within a band avoid implying meaningful one-point differences.
internal fun scoreBandMidpoint(score: Int): Int = when (ratingFor(score)) {
    Rating.POOR -> 10
    Rating.FAIR -> 30
    Rating.GOOD -> 50
    Rating.VERY_GOOD -> 75
    Rating.EXCELLENT -> 95
}

/** Only facts a reader could not assume: no beach, a non-town weather reference, or missing sea data. */
internal fun sourceLabel(
    location: HayPlanLocation,
    activity: ActivityType,
    coverage: MarineCoverage,
    strings: UiStrings,
): String? = when {
    activity == ActivityType.BEACH && location.coast == null -> strings("Inland estimate · no beach")
    activity == ActivityType.BEACH && coverage == MarineCoverage.FULL -> strings.seaSource(location.coast!!.name)
    activity == ActivityType.BEACH -> strings.seaSource(location.coast!!.name, coverage)
    location.weatherReference != null -> strings.weatherSource(location.weatherReference)
    else -> null
}

/** Coverage worth a line inside explanations: anything other than the coastal full-data norm. */
internal fun coverageNote(coastal: Boolean, coverage: MarineCoverage, language: AppLanguage): String? =
    if (coastal && coverage == MarineCoverage.FULL) null else beachCoverageLabel(coastal, coverage, language)

internal fun updatedLabel(updatedAt: Instant, strings: UiStrings, zone: ZoneId): String = strings.updated(
    updatedAt.atZone(zone).format(DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.ENGLISH)))

/**
 * True when the best window is the whole assessed period with the same score, which only happens
 * for the last daylight hours of today. Period limits can still lower the window below the day.
 */
internal fun windowCoversAllHours(outlook: ActivityOutlook): Boolean {
    val window = outlook.bestWindow ?: return false
    val first = outlook.hourly.firstOrNull()?.time ?: return false
    val last = outlook.hourly.last().time.plusHours(1)
    return window.start == first.toLocalTime() && window.end == last.toLocalTime() &&
        window.score == outlook.day?.score
}

internal fun beachCoverageLabel(
    coastal: Boolean,
    coverage: MarineCoverage,
    language: AppLanguage = AppLanguage.ENGLISH,
): String = if (coastal) UiStrings(language).coverage(coverage)
    else UiStrings(language)("Inland estimate · no beach")

internal fun daylightHasEnded(
    selectedDate: LocalDate,
    now: LocalDateTime,
    outlooks: Collection<ActivityOutlook>,
): Boolean = selectedDate == now.toLocalDate() && outlooks.isNotEmpty() &&
    outlooks.all { it.hourly.isEmpty() && it.dayUnavailableReason == DayUnavailableReason.NoHoursRemaining }

private fun number(value: Double) = String.format(Locale.US, "%.1f", value)

/** Only describe a drop if every intervening hour has a rating. */
internal fun ActivityOutlook.firstDropAfterWindow(): HourlyAssessment? {
    val window = bestWindow ?: return null
    for (hour in hourly) {
        if (hour.time.toLocalTime() < window.end) continue
        val score = hour.evaluation?.score ?: return null
        if (ratingFor(score) < window.rating) return hour
    }
    return null
}
