package com.mbk.hayplan.ui

import com.mbk.hayplan.domain.ActivityOutlook
import com.mbk.hayplan.domain.ActivityType
import com.mbk.hayplan.domain.HourlyConditions
import com.mbk.hayplan.domain.HourlyAssessment
import com.mbk.hayplan.domain.MarineCoverage
import com.mbk.hayplan.domain.ForecastWarning
import com.mbk.hayplan.domain.ForecastWarningPeriod
import com.mbk.hayplan.domain.primaryWarningPeriod
import com.mbk.hayplan.domain.Rating
import com.mbk.hayplan.data.HayPlanLocation
import java.time.ZoneId
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

internal data class WeatherValue(val label: String, val value: String)

/** The weather in one picture, worst first where it matters. */
internal enum class Sky { STORM, SNOW, RAIN, FOG, CLOUDY, PARTLY, SUN }

/** What a glance needs: a picture, the warmest it feels, and whether rain or wind get in the way. */
internal data class WeatherGlance(
    val sky: Sky,
    val feels: Int,
    val rainChance: Int,
    val dry: Boolean,
    val windKmh: Double,
    val waterC: Double?,
    val wavesM: Double?,
)

/** Null when any assessed hour lacks data, rather than describing only the known ones. */
internal fun weatherGlance(slots: List<HourlyAssessment>, hours: List<HourlyConditions>): WeatherGlance? {
    if (slots.isEmpty() || slots.any { it.evaluation == null }) return null
    val times = slots.mapTo(HashSet()) { it.time }
    val known = hours.filter { it.time in times }.distinctBy { it.time }
    if (known.size != slots.size) return null
    fun all(read: (HourlyConditions) -> Double?) =
        known.mapNotNull { read(it)?.takeIf(Double::isFinite) }.takeIf { it.size == known.size }
    val rain = all { it.precipitationMm } ?: return null
    val chance = known.maxOf { it.precipitationProbabilityPercent ?: return null }
    val clouds = known.map { it.cloudCoverPercent ?: return null }.average()
    val codes = known.map { it.weatherCode ?: return null }
    val wetHours = known.count { requireNotNull(it.precipitationMm) >= 0.3 || requireNotNull(it.precipitationProbabilityPercent) >= 60 }
    fun mostly(count: Int) = count * 3 >= known.size
    val sky = when {
        codes.any { it >= 95 } -> Sky.STORM
        mostly(codes.count { it in 71..77 || it in 85..86 }) -> Sky.SNOW
        mostly(wetHours) || rain.sum() >= 2 -> Sky.RAIN
        codes.count { it == 45 || it == 48 } * 2 >= known.size -> Sky.FOG
        clouds > 75 -> Sky.CLOUDY
        clouds > 30 -> Sky.PARTLY
        else -> Sky.SUN
    }
    return WeatherGlance(sky, (all { it.apparentTemperatureC } ?: return null).max().roundToInt(), chance,
        chance <= 15 && rain.sum() < 0.1, (all { it.windSpeedKmh } ?: return null).max(),
        all { it.seaTemperatureC }?.average(), all { it.waveHeightM }?.max())
}

/** The day's main warning. An overcast sky is left out because its picture already says so. */
internal fun glanceWarning(outlook: ActivityOutlook): ForecastWarningPeriod? =
    primaryWarningPeriod(outlook.warningPeriods.filter { it.warning != ForecastWarning.OVERCAST })

/** Every warning that could change the plan, or the main one when none is that important. */
internal fun detailWarnings(outlook: ActivityOutlook): List<ForecastWarningPeriod> =
    outlook.warningPeriods.filter { it.warning.priority >= 2 }.ifEmpty { listOfNotNull(glanceWarning(outlook)) }

/** The hours worth going for: the best three when they are Good, or what is left of a good late afternoon. */
internal fun bestHours(outlook: ActivityOutlook): String? {
    outlook.bestWindow?.let { return if (it.rating >= Rating.GOOD) hourRange(it.start, it.end) else null }
    val day = outlook.day ?: return null
    if (day.rating < Rating.GOOD || outlook.hourly.size !in 1..2) return null
    return hourRange(outlook.hourly.first().time.toLocalTime(), outlook.hourly.last().end.toLocalTime())
}

/** "14–17 h", or full times when an end falls between hours, as sunset does. */
internal fun hourRange(start: LocalTime, end: LocalTime): String =
    if (start.minute == 0 && end.minute == 0) "${start.hour}–${end.hour} h" else timeRange(start, end)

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
internal fun dayWeatherSummary(outlook: ActivityOutlook, hours: List<HourlyConditions>, coastal: Boolean = true): List<WeatherValue>? {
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
    return buildList {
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
        if (outlook.activity == ActivityType.BEACH && coastal) {
            add(WeatherValue("Water temperature", range(values { it.seaTemperatureC })))
            add(WeatherValue("Waves",
                values { it.waveHeightM?.takeIf { v -> v >= 0 } }?.let { "${number(it.max())} m max" } ?: "Unknown"))
        }
    }
}

/** Days three to six: the forecast may still change, so places are only compared by rating. */
internal fun isLaterOutlook(date: LocalDate, today: LocalDate): Boolean = date.isAfter(today.plusDays(2))

internal fun ratingRange(rating: Rating): String = when (rating) {
    Rating.POOR -> "0–19"
    Rating.FAIR -> "20–39"
    Rating.GOOD -> "40–59"
    Rating.VERY_GOOD -> "60–89"
    Rating.EXCELLENT -> "90–100"
}

/** Coverage worth a line inside explanations: anything other than the coastal full-data norm. */
internal fun coverageNote(coastal: Boolean, coverage: MarineCoverage, language: AppLanguage): String? =
    if (coastal && coverage == MarineCoverage.FULL) null else beachCoverageLabel(coastal, coverage, language)

internal fun updatedLabel(updatedAt: Instant, strings: UiStrings, zone: ZoneId): String = strings.updated(
    updatedAt.atZone(zone).format(DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.ENGLISH)))

internal fun beachCoverageLabel(
    coastal: Boolean,
    coverage: MarineCoverage,
    language: AppLanguage = AppLanguage.ENGLISH,
): String = if (coastal) UiStrings(language).coverage(coverage)
    else UiStrings(language)("Inland estimate · no beach")

private fun number(value: Double) = String.format(Locale.US, "%.1f", value)
