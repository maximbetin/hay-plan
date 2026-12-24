package com.mbk.hayplan.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

class DayPlannerTest {
    private val date = LocalDate.of(2026, 9, 2)
    private val morning = date.atStartOfDay()

    @Test fun `excellent window does not make an otherwise poor day excellent`() {
        val hours = (8..19).map { if (it in 11..13) hour(it) else hour(it).copy(
            airTemperatureC = 2.0, seaTemperatureC = 10.0, waveHeightM = 2.0,
            cloudCoverPercent = 100, windSpeedKmh = 50.0, precipitationProbabilityPercent = 100,
        ) }
        val outlook = DayPlanner.forDate(hours, date, morning, ActivityType.BEACH)
        assertEquals(Rating.FAIR, outlook.day!!.rating)
        assertEquals(Rating.EXCELLENT, outlook.bestWindow!!.rating)
        assertEquals(LocalTime.of(11, 0), outlook.bestWindow.start)
        assertEquals(12, outlook.day.assessedHours)
        assertEquals(3, outlook.day.goodHours)
    }

    @Test fun `missing marine hours use available inputs and expose mixed coverage`() {
        val hours = (8..19).map { hour(it).copy(waveHeightM = if (it >= 14) null else 0.3) }
        val beach = DayPlanner.forDate(hours, date, morning, ActivityType.BEACH)
        val hiking = DayPlanner.forDate(hours, date, morning, ActivityType.HIKING)
        assertNotNull(beach.day)
        assertEquals(MarineCoverage.MIXED, beach.day!!.marineCoverage)
        assertEquals(beach.hourly.map { it.evaluation!!.score }.average().roundToInt(), beach.day.score)
        assertNotNull(beach.bestWindow)
        assertNotNull(hiking.day)
    }

    @Test fun `today ignores elapsed hours and tomorrow remains independent`() {
        val today = (8..19).map(::hour)
        val tomorrow = today.map { it.copy(time = it.time.plusDays(1)) }
        val now = date.atTime(11, 45)
        val current = DayPlanner.forDate(today + tomorrow, date, now, ActivityType.HIKING)
        val future = DayPlanner.forDate(today + tomorrow, date.plusDays(1), now, ActivityType.HIKING)
        assertEquals(8, current.day!!.assessedHours)
        assertEquals(LocalTime.NOON, current.bestWindow!!.start)
        assertEquals(12, future.day!!.assessedHours)
        assertEquals(LocalTime.of(8, 0), future.bestWindow!!.start)
    }

    @Test fun `day assessment is still meaningful with only two hours remaining`() {
        val result = DayPlanner.forDate((8..19).map(::hour), date, date.atTime(17, 45), ActivityType.HIKING)
        assertEquals(2, result.day!!.assessedHours)
        assertNull(result.bestWindow)
    }

    @Test fun `the hour in progress counts while twenty minutes of it remain`() {
        val hours = (8..19).map(::hour)
        fun firstHour(minute: Int) = DayPlanner.forDate(hours, date, date.atTime(11, minute), ActivityType.HIKING)
            .hourly.first().time.hour
        assertEquals(11, firstHour(40))
        assertEquals(12, firstHour(41))
    }

    @Test fun `late afternoon light is offered until shortly before sunset`() {
        val hours = (0..23).map { hour(it).copy(sunrise = date.atTime(8, 50), sunset = date.atTime(17, 50),
            isDaylight = it in 9..17) }
        fun at(hour: Int, minute: Int) =
            DayPlanner.forDate(hours, date, date.atTime(hour, minute), ActivityType.HIKING)
        val threeLeft = at(15, 5)
        assertEquals(LocalTime.of(15, 0), threeLeft.bestWindow!!.start)
        assertEquals(LocalTime.of(17, 50), threeLeft.bestWindow.end)
        val twoLeft = at(16, 5)
        assertEquals(listOf(16, 17), twoLeft.hourly.map { it.time.hour })
        assertEquals(date.atTime(17, 50), twoLeft.hourly.last().end)
        assertNotNull(twoLeft.day)
        assertNotNull(at(17, 30).day)
        assertEquals(DayUnavailableReason.NoHoursRemaining, at(17, 31).dayUnavailableReason)
    }

    @Test fun `a few minutes of light after the hour do not add another hour`() {
        val hours = (0..23).map { hour(it).copy(sunrise = date.atTime(8, 0), sunset = date.atTime(18, 13),
            isDaylight = it in 8..17) }
        val outlook = DayPlanner.forDate(hours, date, morning, ActivityType.HIKING)
        assertEquals((8..17).toList(), outlook.hourly.map { it.time.hour })
        assertEquals(date.atTime(18, 0), outlook.hourly.last().end)
        assertNotNull(outlook.day)
    }

    @Test fun `no daylight yields no rating or window`() {
        val hours = (20..23).map { hour(it).copy(isDaylight = false,
            sunrise = date.atTime(8, 0), sunset = date.atTime(20, 0)) }
        val result = DayPlanner.forDate(hours, date, morning, ActivityType.BEACH)
        assertNull(result.day)
        assertNull(result.bestWindow)
    }

    @Test fun `missing daylight bounds are not described as hours having ended`() {
        val hours = (8..19).map { hour(it).copy(isDaylight = false, sunrise = null, sunset = null) }
        val result = DayPlanner.forDate(hours, date, morning, ActivityType.HIKING)
        assertNull(result.day)
        assertEquals(DayUnavailableReason.MissingDaylightBounds, result.dayUnavailableReason)
    }

    @Test fun `a missing hourly timestamp invalidates the full day`() {
        val result = DayPlanner.forDate(listOf(hour(10), hour(12), hour(13)), date, morning, ActivityType.HIKING)
        assertNull(result.day)
        assertNull(result.bestWindow)
    }

    @Test fun `solar bounds reveal a truncated forecast even if returned hours are complete`() {
        val hours = (11..13).map { hour(it).copy(sunrise = date.atTime(8, 15), sunset = date.atTime(20, 35)) }
        val result = DayPlanner.forDate(hours, date, morning, ActivityType.HIKING)
        assertNull(result.day)
        assertNotNull(result.bestWindow)
    }

    @Test fun `ties choose earliest window`() {
        val result = DayPlanner.forDate((8..19).map(::hour), date, morning, ActivityType.BEACH)
        assertEquals(LocalTime.of(8, 0), result.bestWindow!!.start)
    }

    @Test fun `all sixteen dates remain separately selectable for calculation`() {
        val hours = (0..15).flatMap { day -> (8..19).map { hour(it).copy(time = date.plusDays(day.toLong()).atTime(it, 0)) } }
        (0..15).forEach { day ->
            assertNotNull(DayPlanner.forDate(hours, date.plusDays(day.toLong()), morning, ActivityType.HIKING).day)
        }
    }

    @Test fun `hiking ignores sea but scores cloud conditions`() {
        val data = hour(10).copy(waveHeightM = null, seaTemperatureC = null)
        assertEquals(100, ActivityScorer.score(ActivityType.HIKING, listOf(data))!!.score)
        val overcast = ActivityScorer.score(ActivityType.HIKING,
            listOf(data.copy(cloudCoverPercent = 100, weatherCode = 3)))!!
        assertEquals(85, overcast.score)
        assertEquals(Rating.VERY_GOOD, ratingFor(overcast.score))
        assertEquals(0, overcast.factors.first { it.label == "Cloud cover" }.points)
        assertTrue(overcast.warnings.any { it.contains("Overcast") })
        assertNull(ActivityScorer.score(ActivityType.HIKING, listOf(data.copy(cloudCoverPercent = null))))
    }

    @Test fun `documented activity weights retain their complete 100 point profiles`() {
        val hiking = ActivityScorer.score(ActivityType.HIKING, listOf(hour(10)))!!
        val beach = ActivityScorer.score(ActivityType.BEACH, listOf(hour(10)))!!
        assertEquals(mapOf(
            "Feels like" to 25, "Rain chance" to 15, "Rainfall" to 15,
            "Wind" to 10, "Wind gusts" to 10, "Cloud cover" to 15,
            "Humidity" to 5, "Visibility" to 5,
        ), hiking.factors.filter { it.maximumPoints > 0 }.associate { it.label to it.maximumPoints })
        assertEquals(mapOf(
            "Feels like" to 15, "Water" to 12, "Waves" to 18,
            "Rain chance" to 10, "Rainfall" to 10, "Wind" to 8,
            "Wind gusts" to 7, "Cloud cover" to 10, "Humidity" to 5,
            "Visibility" to 5,
        ), beach.factors.filter { it.maximumPoints > 0 }.associate { it.label to it.maximumPoints })
        assertEquals(100, hiking.availablePoints)
        assertEquals(100, beach.availablePoints)
    }

    @Test fun `rough seas cannot be offset by pleasant weather`() {
        val score = ActivityScorer.score(ActivityType.BEACH, listOf(hour(10).copy(waveHeightM = 2.6)))!!
        assertEquals(Rating.POOR, ratingFor(score.score))
        assertEquals(3, primaryWarning(score.warnings)!!.priority)
        assertTrue(ForecastWarning.VERY_ROUGH_SEA in score.warnings)
    }

    @Test fun `rough waves limit a sunny beach to good and keep their warning`() {
        listOf(1.3, 2.5).forEach { waves ->
            val score = ActivityScorer.score(ActivityType.BEACH, listOf(hour(10).copy(waveHeightM = waves)))!!
            assertEquals(59, score.score)
            assertEquals(ForecastWarning.ROUGH_WAVES, primaryWarning(score.warnings))
        }
    }

    @Test fun `wave boundary is inclusive and explicit`() {
        val score = ActivityScorer.score(ActivityType.BEACH, listOf(hour(10).copy(waveHeightM = 1.2)))!!
        assertEquals(Rating.GOOD, ratingFor(score.score))
    }

    @Test fun `one cold or hot hour cannot hide inside a comfortable window average`() {
        val data = (10..12).map(::hour).toMutableList()
        data[1] = data[1].copy(airTemperatureC = 36.0, seaTemperatureC = 12.0)
        val score = ActivityScorer.score(ActivityType.BEACH, data)!!
        assertTrue(score.score <= 39)
        assertTrue(score.warnings.size >= 2)
    }

    @Test fun `one apparent temperature extreme cannot hide inside a comfortable window average`() {
        val cold = (10..12).map(::hour).toMutableList()
        cold[1] = cold[1].copy(apparentTemperatureC = -1.0)
        val coldScore = ActivityScorer.score(ActivityType.HIKING, cold)!!
        assertTrue(coldScore.score <= 39)
        assertTrue(ForecastWarning.FREEZING_TEMPERATURES in coldScore.warnings)

        val hot = (10..12).map(::hour).toMutableList()
        hot[1] = hot[1].copy(apparentTemperatureC = 35.0)
        val hotScore = ActivityScorer.score(ActivityType.HIKING, hot)!!
        assertTrue(hotScore.score <= 39)
        assertTrue(ForecastWarning.EXTREME_HEAT in hotScore.warnings)
    }

    @Test fun `rainfall matters even with a low rain probability`() {
        val score = ActivityScorer.score(ActivityType.HIKING, listOf(hour(10).copy(precipitationMm = 3.0)))!!
        assertEquals(Rating.POOR, ratingFor(score.score))
    }

    @Test fun `light rain reduces points before it becomes a hard limit`() {
        val dry = ActivityScorer.score(ActivityType.HIKING, listOf(hour(10)))!!
        val damp = ActivityScorer.score(ActivityType.HIKING,
            listOf(hour(10).copy(precipitationMm = 0.2)))!!
        assertTrue(damp.score < dry.score)
        assertEquals(10, damp.factors.first { it.label == "Rainfall" }.points)
        assertEquals(100, damp.maximumScore)
    }

    @Test fun `gusts severe weather visibility and UV cannot average into excellent`() {
        val gusty = ActivityScorer.score(ActivityType.HIKING,
            listOf(hour(10).copy(windGustsKmh = 55.0)))!!
        assertTrue(gusty.score <= 39)
        val storm = ActivityScorer.score(ActivityType.HIKING,
            listOf(hour(10).copy(weatherCode = 95)))!!
        assertEquals(Rating.POOR, ratingFor(storm.score))
        val fog = ActivityScorer.score(ActivityType.HIKING,
            listOf(hour(10).copy(weatherCode = 45, visibilityM = 700.0)))!!
        assertTrue(fog.score <= 39)
        val uv = ActivityScorer.score(ActivityType.HIKING,
            listOf(hour(10).copy(uvIndex = 9.0)))!!
        assertEquals(89, uv.score)
        assertEquals(Rating.VERY_GOOD, ratingFor(uv.score))
    }

    @Test fun `non finite and missing weather are unavailable for both activities`() {
        ActivityType.entries.forEach { activity ->
            assertNull(ActivityScorer.score(activity, listOf(hour(10).copy(airTemperatureC = Double.NaN))))
            assertNull(ActivityScorer.score(activity, listOf(hour(10).copy(precipitationMm = null))))
            assertNull(ActivityScorer.score(activity, listOf(hour(10).copy(windGustsKmh = null))))
            assertNull(ActivityScorer.score(activity, listOf(hour(10).copy(visibilityM = null))))
        }
    }

    @Test fun `rating boundaries match documented scale`() {
        listOf(0 to Rating.POOR, 19 to Rating.POOR, 20 to Rating.FAIR, 39 to Rating.FAIR,
            40 to Rating.GOOD, 59 to Rating.GOOD, 60 to Rating.VERY_GOOD, 89 to Rating.VERY_GOOD,
            90 to Rating.EXCELLENT, 100 to Rating.EXCELLENT).forEach { (score, expected) ->
            assertEquals(expected, ratingFor(score))
        }
    }

    @Test fun `rain adding up over three hours does not rate the best window below its hours`() {
        val outlook = DayPlanner.forDate((8..19).map { hour(it).copy(precipitationMm = 0.4) },
            date, morning, ActivityType.HIKING)
        assertEquals(59, outlook.day!!.score)
        assertEquals(59, outlook.bestWindow!!.score)
    }

    @Test fun `equal limits do not hide the better hours`() {
        val hours = (8..13).map { hour(it).copy(windGustsKmh = if (it == 10 || it == 11) 45.0 else 18.0,
            cloudCoverPercent = if (it < 11) 100 else 15) }
        val outlook = DayPlanner.forDate(hours, date, morning, ActivityType.HIKING)
        assertEquals(LocalTime.of(11, 0), outlook.bestWindow!!.start)
        assertTrue(outlook.bestWindow.score >= outlook.day!!.score)
    }

    @Test fun `windows held at the same limit prefer the nicer hours`() {
        val hours = (8..16).map { hour(it).copy(waveHeightM = 1.5,
            apparentTemperatureC = if (it in 12..14) 23.0 else 17.0) }
        val outlook = DayPlanner.forDate(hours, date, morning, ActivityType.BEACH)
        assertEquals(59, outlook.bestWindow!!.score)
        assertEquals(59, outlook.day!!.score)
        assertEquals(LocalTime.NOON, outlook.bestWindow.start)
    }

    @Test fun `the best window never includes an hour limited to poor`() {
        val hours = (8..13).map { if (it == 9) hour(it).copy(weatherCode = 95) else hour(it) }
        assertEquals(LocalTime.of(10, 0),
            DayPlanner.forDate(hours, date, morning, ActivityType.HIKING).bestWindow!!.start)
        val stormy = DayPlanner.forDate(hours.take(3), date, morning, ActivityType.HIKING)
        assertNull(stormy.bestWindow)
        assertEquals(WindowUnavailableReason.SEVERE_CONDITIONS, stormy.windowUnavailableReason)
        assertNotNull(stormy.day)
        assertEquals(RecommendedActivity.NONE,
            DailyRecommendationPlanner.forPlace(null, stormy, false).activity)
    }

    @Test fun `day and window use the same hourly basis without interval limits`() {
        val hours = listOf(
            hour(10).copy(airTemperatureC = 25.0, windSpeedKmh = 10.0),
            hour(11).copy(airTemperatureC = 25.0, windSpeedKmh = 20.0),
            hour(12).copy(airTemperatureC = 23.0, windSpeedKmh = 10.0),
        )
        val outlook = DayPlanner.forDate(hours, date, morning, ActivityType.HIKING)
        assertEquals(outlook.day!!.score, outlook.bestWindow!!.score)
        assertEquals(Rating.EXCELLENT, outlook.bestWindow.rating)
    }

    @Test fun `visible hourly scores reproduce the displayed day score`() {
        val hours = (8..19).map { hour(it).copy(windSpeedKmh = if (it < 12) 10.0 else 23.0) }
        val outlook = DayPlanner.forDate(hours, date, morning, ActivityType.HIKING)
        val average = outlook.hourly.map { it.evaluation!!.score }.average().roundToInt()
        assertEquals(outlook.day!!.score, average)
        assertEquals(12, outlook.hourly.size)
    }

    @Test fun `missing hours remain visible and unrated instead of disappearing`() {
        val outlook = DayPlanner.forDate(listOf(hour(10), hour(12), hour(13)), date, morning, ActivityType.BEACH)
        assertEquals(listOf(10, 11, 12, 13), outlook.hourly.map { it.time.hour })
        assertNull(outlook.hourly[1].evaluation)
        assertNull(outlook.day)
    }

    @Test fun `hourly list excludes night and elapsed hours`() {
        val hours = (6..22).map { hour(it).copy(isDaylight = it in 8..19) }
        val outlook = DayPlanner.forDate(hours, date, date.atTime(11, 45), ActivityType.HIKING)
        assertEquals((12..19).toList(), outlook.hourly.map { it.time.hour })
    }

    @Test fun `solar bounds retain unavailable edge slots for inspection`() {
        val hours = (11..13).map { hour(it).copy(sunrise = date.atTime(8, 15), sunset = date.atTime(20, 35)) }
        val outlook = DayPlanner.forDate(hours, date, morning, ActivityType.BEACH)
        assertEquals((9..20).toList(), outlook.hourly.map { it.time.hour })
        assertEquals(3, outlook.hourly.count { it.evaluation != null })
    }

    @Test fun `day averages limited hourly scores rather than normalized known-condition scores`() {
        val hours = (8..19).map { hour(it).copy(waveHeightM = if (it < 14) 0.3 else 1.4) }
        val outlook = DayPlanner.forDate(hours, date, morning, ActivityType.BEACH)
        val scores = outlook.hourly.map { it.evaluation!! }
        assertTrue(scores.any { it.score < it.knownConditionsScore })
        assertEquals(outlook.day!!.score, scores.map { it.score }.average().roundToInt())
        assertEquals(outlook.day.knownConditionsScore,
            scores.map { it.knownConditionsScore }.average().roundToInt())
        assertTrue(outlook.day.knownConditionsScore > outlook.day.score)
    }

    @Test fun `excellent average retains a prominent thunderstorm warning`() {
        val hours = (8..19).map { if (it == 19) hour(it).copy(weatherCode = 95) else hour(it) }
        val outlook = DayPlanner.forDate(hours, date, morning, ActivityType.HIKING)
        assertEquals(Rating.EXCELLENT, outlook.day!!.rating)
        assertEquals(ForecastWarning.THUNDERSTORM, primaryWarning(outlook.day.warnings))
        assertEquals(3, primaryWarning(outlook.day.warnings)!!.priority)
        assertEquals(date.atTime(19, 0), outlook.day.warningPeriods.single().start)
        assertEquals(date.atTime(20, 0), outlook.day.warningPeriods.single().end)
    }

    @Test fun `warning periods merge adjacent hours and preserve later occurrences`() {
        val hours = (8..11).map {
            if (it == 8 || it == 9 || it == 11) hour(it).copy(weatherCode = 95) else hour(it)
        }
        val periods = DayPlanner.forDate(hours, date, morning, ActivityType.HIKING)
            .day!!.warningPeriods.filter { it.warning == ForecastWarning.THUNDERSTORM }
        assertEquals(2, periods.size)
        assertEquals(date.atTime(8, 0), periods[0].start)
        assertEquals(date.atTime(10, 0), periods[0].end)
        assertEquals(date.atTime(11, 0), periods[1].start)
        assertEquals(date.atTime(12, 0), periods[1].end)
    }

    @Test fun `known warning periods survive an incomplete unrated day`() {
        val outlook = DayPlanner.forDate(
            listOf(hour(10).copy(weatherCode = 95), hour(12), hour(13)),
            date, morning, ActivityType.HIKING,
        )
        assertNull(outlook.day)
        assertEquals(ForecastWarning.THUNDERSTORM, outlook.warningPeriods.single().warning)
        assertEquals(date.atTime(10, 0), outlook.warningPeriods.single().start)
        assertEquals(date.atTime(11, 0), outlook.warningPeriods.single().end)
    }

    @Test fun `warning ties use explicit urgency rather than discovery order`() {
        assertEquals(ForecastWarning.THUNDERSTORM,
            primaryWarning(listOf(ForecastWarning.ROUGH_WAVES, ForecastWarning.THUNDERSTORM)))
    }

    @Test fun `displayed aggregate retains enough precision to explain its point band`() {
        val score = ActivityScorer.score(ActivityType.BEACH, listOf(
            hour(10).copy(apparentTemperatureC = 21.9),
            hour(11).copy(apparentTemperatureC = 22.0),
            hour(12).copy(apparentTemperatureC = 22.0),
        ))!!
        val feelsLike = score.factors.first { it.label == "Feels like" }
        assertEquals("<22.0°C", feelsLike.value)
        assertEquals(12, feelsLike.points)
    }

    private fun hour(hour: Int) = HourlyConditions(date.atTime(hour, 0), true,
        airTemperatureC = 24.0, precipitationProbabilityPercent = 5, cloudCoverPercent = 15,
        windSpeedKmh = 10.0, seaTemperatureC = 21.0, waveHeightM = 0.3, precipitationMm = 0.0,
        apparentTemperatureC = 21.0, relativeHumidityPercent = 60, visibilityM = 20_000.0,
        weatherCode = 1, windGustsKmh = 18.0, uvIndex = 4.0)
}
