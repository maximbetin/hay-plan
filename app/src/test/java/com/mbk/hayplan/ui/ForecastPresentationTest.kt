package com.mbk.hayplan.ui

import com.mbk.hayplan.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class ForecastPresentationTest {
    private val date = LocalDate.of(2026, 9, 3)
    private fun hour(time: Int) = HourlyConditions(
        date.atTime(time, 0), true, 24.0, 10, 20, 12.0, 20.0, 0.5, 0.2,
        date.atTime(8, 0), date.atTime(11, 0),
        apparentTemperatureC = 23.0, relativeHumidityPercent = 60, visibilityM = 20_000.0,
        weatherCode = 1, windGustsKmh = 18.0, uvIndex = 4.0,
    )
    private fun summary(hours: List<HourlyConditions>, activity: ActivityType = ActivityType.BEACH,
                        nowHour: Int = 0): List<WeatherValue>? =
        dayWeatherSummary(DayPlanner.forDate(hours, date, date.atTime(nowHour, 0), activity), hours)

    @Test fun `summary uses ranges maxima and total rain from assessed hours`() {
        val result = summary(listOf(hour(8), hour(9).copy(airTemperatureC = 26.0,
            windSpeedKmh = 21.0, precipitationProbabilityPercent = 30), hour(10)))!!
        assertEquals("24.0–26.0°C", result.first { it.label == "Air temperature" }.value)
        assertEquals("30% max", result.first { it.label == "Rain chance" }.value)
        assertEquals("0.6 mm total", result.first { it.label == "Rainfall" }.value)
        assertEquals(12, result.size)
    }

    @Test fun `summary rounds percentage averages instead of truncating them`() {
        val result = summary(listOf(
            hour(8).copy(cloudCoverPercent = 45, relativeHumidityPercent = 60),
            hour(9).copy(cloudCoverPercent = 46, relativeHumidityPercent = 61),
            hour(10).copy(cloudCoverPercent = 46, relativeHumidityPercent = 61),
        ))!!
        assertEquals("46% avg", result.first { it.label == "Cloud cover" }.value)
        assertEquals("61% avg", result.first { it.label == "Humidity" }.value)
    }

    @Test fun `missing slots never become a summary of only known hours`() {
        val result = summary(listOf(hour(8), hour(10)))!!
        assertTrue(result.all { it.value == "Unknown" })
    }

    @Test fun `unknown sea leaves available weather visible without inventing sea values`() {
        val result = summary((8..10).map { hour(it).copy(seaTemperatureC = null) })!!
        assertEquals("Unknown", result.first { it.label == "Water temperature" }.value)
        assertEquals("23.0°C", result.first { it.label == "Feels like" }.value)
    }

    @Test fun `elapsed hours and other dates cannot influence the summary`() {
        val hours = listOf(hour(8).copy(airTemperatureC = 40.0), hour(9), hour(10),
            hour(10).copy(time = date.plusDays(1).atTime(10, 0), airTemperatureC = 50.0))
        assertEquals("24.0°C", summary(hours, nowHour = 9)!!.first { it.label == "Air temperature" }.value)
        assertEquals("0.4 mm total", summary(hours, nowHour = 9)!!.first { it.label == "Rainfall" }.value)
    }

    @Test fun `hiking summaries do not show sea conditions`() {
        val result = summary((8..10).map(::hour), ActivityType.HIKING)!!
        assertEquals(10, result.size)
        assertFalse(result.any { it.label == "Waves" || it.label == "Water temperature" })
    }

    @Test fun `inland Beach summary omits marine fields rather than showing fake values`() {
        val hours = (8..10).map { hour(it).copy(seaTemperatureC = null, waveHeightM = null) }
        val outlook = DayPlanner.forDate(hours, date, date.atStartOfDay(), ActivityType.BEACH)
        val result = dayWeatherSummary(outlook, hours, coastal = false)!!
        assertEquals(10, result.size)
        assertFalse(result.any { it.label == "Waves" || it.label == "Water temperature" })
        assertNotNull(outlook.day)
    }

    @Test fun `invalid values remain unknown`() {
        val result = summary((8..10).map { hour(it).copy(airTemperatureC = Double.NaN,
            windSpeedKmh = -1.0, precipitationProbabilityPercent = 101) })!!
        assertEquals("Unknown", result.first { it.label == "Air temperature" }.value)
        assertEquals("Unknown", result.first { it.label == "Wind" }.value)
        assertEquals("Unknown", result.first { it.label == "Rain chance" }.value)
    }

    @Test fun `no daylight hours means no weather summary`() {
        assertNull(summary((8..10).map(::hour), nowHour = 12))
        assertNull(summary(emptyList()))
    }

    @Test fun `inland Beach coverage is explicit`() {
        assertEquals("Inland estimate · no beach", beachCoverageLabel(false, MarineCoverage.NONE))
        assertEquals(MarineCoverage.FULL.label, beachCoverageLabel(true, MarineCoverage.FULL))
    }

    private fun glance(hours: List<HourlyConditions>, activity: ActivityType = ActivityType.BEACH) =
        weatherGlance(DayPlanner.forDate(hours, date, date.atStartOfDay(), activity).hourly, hours)

    @Test fun `glance keeps the warmest feel and the strongest rain chance and wind`() {
        val result = glance(listOf(hour(8), hour(9).copy(apparentTemperatureC = 25.6, windSpeedKmh = 32.0),
            hour(10).copy(precipitationProbabilityPercent = 30)))!!
        assertEquals(26, result.feels)
        assertEquals(30, result.rainChance)
        assertFalse(result.dry)
        assertEquals(32.0, result.windKmh, 0.0)
        assertEquals(20.0, result.waterC!!, 0.0)
        assertEquals(0.5, result.wavesM!!, 0.0)
        assertTrue(glance((8..10).map { hour(it).copy(precipitationMm = 0.0) })!!.dry)
    }

    @Test fun `glance pictures the sky with storms first and rain before clouds`() {
        fun sky(change: (HourlyConditions) -> HourlyConditions) =
            glance((8..10).map { change(hour(it).copy(precipitationMm = 0.0)) })!!.sky
        assertEquals(Sky.SUN, sky { it })
        assertEquals(Sky.PARTLY, sky { it.copy(cloudCoverPercent = 50) })
        assertEquals(Sky.CLOUDY, sky { it.copy(cloudCoverPercent = 90) })
        assertEquals(Sky.RAIN, sky { it.copy(cloudCoverPercent = 90, precipitationMm = 1.0) })
        assertEquals(Sky.FOG, sky { it.copy(weatherCode = 45) })
        assertEquals(Sky.SNOW, sky { it.copy(weatherCode = 73, precipitationMm = 1.0) })
        assertEquals(Sky.STORM, sky { if (it.time.hour == 10) it.copy(weatherCode = 95) else it })
    }

    @Test fun `glance is absent when an hour is missing instead of describing only the known ones`() {
        assertNull(glance(listOf(hour(8), hour(10))))
        assertNull(glance(listOf(hour(8), hour(9).copy(airTemperatureC = null), hour(10))))
        assertNull(glance(emptyList()))
        // Unknown sea only leaves the sea out.
        assertNull(glance((8..10).map { hour(it).copy(seaTemperatureC = null) })!!.waterC)
    }

    @Test fun `best hours are only offered when they are good`() {
        val good = DayPlanner.forDate((8..10).map(::hour), date, date.atStartOfDay(), ActivityType.HIKING)
        assertEquals("8–11 h", bestHours(good))
        val poor = DayPlanner.forDate((8..10).map { hour(it).copy(precipitationMm = 6.0,
            precipitationProbabilityPercent = 100) }, date, date.atStartOfDay(), ActivityType.HIKING)
        assertNull(bestHours(poor))
        // With two hours of light left there is no three-hour window, but there is still a plan.
        val late = DayPlanner.forDate((8..10).map(::hour), date, date.atTime(9, 10), ActivityType.HIKING)
        assertNull(late.bestWindow)
        assertEquals("9–11 h", bestHours(late))
        assertEquals("16:00–18:13", hourRange(LocalTime.of(16, 0), LocalTime.of(18, 13)))
    }

    @Test fun `an overcast sky is left to its picture while real hazards are all listed`() {
        fun outlook(vararg warnings: ForecastWarning) = ActivityOutlook(ActivityType.HIKING, null, null,
            warningPeriods = warnings.map { ForecastWarningPeriod(it, date.atTime(9, 0), date.atTime(10, 0)) })
        assertNull(glanceWarning(outlook(ForecastWarning.OVERCAST)))
        assertEquals(ForecastWarning.THUNDERSTORM,
            glanceWarning(outlook(ForecastWarning.OVERCAST, ForecastWarning.THUNDERSTORM))!!.warning)
        assertEquals(listOf(ForecastWarning.THUNDERSTORM, ForecastWarning.ROUGH_WAVES),
            detailWarnings(outlook(ForecastWarning.THUNDERSTORM, ForecastWarning.OVERCAST, ForecastWarning.ROUGH_WAVES))
                .map { it.warning })
    }

    @Test fun `Spanish presentation covers dates activities ratings coverage and warnings`() {
        val strings = UiStrings(AppLanguage.SPANISH)
        assertEquals("Hoy · 03/09", formatDate(date, date, AppLanguage.SPANISH))
        assertEquals("Mañana · 04/09", formatDate(date.plusDays(1), date, AppLanguage.SPANISH))
        assertEquals("Paseíto", strings.activity(ActivityType.HIKING))
        assertEquals("Playita", strings.activity(ActivityType.BEACH))
        assertEquals("Walk", UiStrings(AppLanguage.ENGLISH).activity(ActivityType.HIKING))
        assertEquals("Excelente", strings.rating(Rating.EXCELLENT))
        assertEquals("Tiempo y mar", strings.coverage(MarineCoverage.FULL))
        assertEquals("Viento muy fuerte.", strings("Very strong wind."))
        assertEquals("28,2 km/h máx.", strings("28.2 km/h max"))
        assertEquals("Tormenta · 18:00–20:00", strings.warningPeriod(ForecastWarningPeriod(
            ForecastWarning.THUNDERSTORM, date.atTime(18, 0), date.atTime(20, 0))))
    }

    @Test fun `Spanish strip days and source timestamps`() {
        assertEquals("Actualizado: 03/09 10:00", UiStrings(AppLanguage.SPANISH).updated("03/09 10:00"))
        assertEquals("Hoy", shortDay(date, date, AppLanguage.SPANISH))
        assertEquals("Vie", shortDay(date.plusDays(1), date, AppLanguage.SPANISH))
        assertEquals("Fri", shortDay(date.plusDays(1), date, AppLanguage.ENGLISH))
    }

    @Test fun `typed unavailable reasons format counts without sentence matching`() {
        val strings = UiStrings(AppLanguage.SPANISH)
        assertEquals("Previsión incompleta · 2/4 horas valoradas",
            strings.dayUnavailable(DayUnavailableReason.Incomplete(2, 4)))
        assertEquals("No hay previsión para esta fecha.",
            strings.dayUnavailable(DayUnavailableReason.NoForecast))
        assertEquals("No están disponibles las horas de luz para esta fecha.",
            strings.dayUnavailable(DayUnavailableReason.MissingDaylightBounds))
    }

    @Test fun `only days three onward are marked as likely to change`() {
        assertFalse(isLaterOutlook(date.plusDays(2), date))
        assertTrue(isLaterOutlook(date.plusDays(3), date))
        assertEquals("60–89", ratingRange(Rating.VERY_GOOD))
    }

    @Test fun `the strip covers today to day six even when an early date is missing`() {
        val dates = (0L..8L).map(date::plusDays)
        assertEquals(dates.take(7), sevenDayDates(dates, date.atTime(9, 0)))
        assertEquals(dates.subList(2, 7), sevenDayDates(dates.drop(2), date.atTime(9, 0)))
        assertEquals(dates.subList(1, 8), sevenDayDates(dates, date.plusDays(1).atTime(9, 0)))
    }

    @Test fun `semantic colors distinguish every rating band and factor outcome`() {
        val ratingColors = listOf(0, 20, 40, 60, 90).map(::ratingColor)
        val containers = listOf(0, 20, 40, 60, 90).map(::ratingContainerColor)
        assertEquals(5, ratingColors.distinct().size)
        assertEquals(5, containers.distinct().size)
        assertEquals(3, FactorOutcome.entries.map(::factorColor).distinct().size)
        assertEquals(5, listOf(0, 20, 40, 60, 90).map { ratingColor(it, darkTheme = true) }.distinct().size)
    }

}
