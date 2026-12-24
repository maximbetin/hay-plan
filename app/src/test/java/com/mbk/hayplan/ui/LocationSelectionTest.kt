package com.mbk.hayplan.ui

import com.mbk.hayplan.data.*
import com.mbk.hayplan.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class LocationSelectionTest {
    @Test fun `regional location context identifies the actual weather town for both activities`() {
        val location = HayPlanLocation("region", "Region", "Asturias", Coordinates(43.2, -5.3),
            weatherReference = "Reference town")
        ActivityType.entries.forEach { activity ->
            assertTrue(forecastContextLabel(location, activity, LocalDate.of(2026, 9, 4))
                .contains("Region · Reference town · ${activity.label}"))
        }
    }

    private val gijon = LocationCatalog.locations.first { it.id == "gijon" }
    private val oviedo = LocationCatalog.locations.first { it.id == "oviedo" }
    private val lasPalmas = LocationCatalog.locations.single { it.id == "las-palmas" }
    private val tejeda = LocationCatalog.locations.single { it.id == "tejeda" }
    private val date = LocalDate.of(2026, 9, 3)
    private fun forecast(location: HayPlanLocation, day: LocalDate = date) = LocationForecast(location,
        ActivityForecastData(hours = listOf(HourlyConditions(day.atTime(12, 0), true,
            20.0, 0, 0, 10.0, null, null, 0.0,
            sunrise = day.atTime(8, 0), sunset = day.atTime(13, 0),
            apparentTemperatureC = 20.0, relativeHumidityPercent = 60, visibilityM = 20_000.0,
            weatherCode = 1, windGustsKmh = 18.0, uvIndex = 4.0))))

    @Test fun `saved area takes priority over phone zone and a Canary phone starts on the island`() {
        assertEquals(PlaceArea.GRAN_CANARIA, initialArea(null, PlaceArea.GRAN_CANARIA.zone))
        assertEquals(PlaceArea.ASTURIAS, initialArea(null, LocationCatalog.zone))
        assertEquals(PlaceArea.GRAN_CANARIA, initialArea("GRAN_CANARIA", LocationCatalog.zone))
        assertEquals(PlaceArea.SPAIN, initialArea("SPAIN", PlaceArea.GRAN_CANARIA.zone))
    }

    @Test fun `island grid and picker only rank eligible island places and keep area across activities`() {
        val island = LocationCatalog.locations.filter { it.area == PlaceArea.GRAN_CANARIA }
        assertEquals(20, island.size)
        assertEquals(10, island.count { it.coast != null })
        assertEquals("Las Canteras", lasPalmas.coast!!.name)
        island.flatMap { listOfNotNull(it.coordinates, it.coast?.coordinates) }.forEach {
            assertTrue(it.latitude in 27.70..28.20 && it.longitude in -15.85..-15.35)
        }
        val forecasts = (island + gijon + LocationCatalog.locations.single { it.id == "tenerife" }).map { forecast(it) }
        val state = HayPlanUiState(forecasts = forecasts).atTime(Instant.parse("2026-09-03T08:00:00Z"))
            .selectLocation(lasPalmas.id).planned()
        assertEquals(island.filter { it.coast != null }.toSet(), state.rankedPlaces(state.area).map { it.location }.toSet())
        assertSame(state, state.selectLocation(tejeda.id))
        val walk = state.selectActivity(ActivityType.HIKING).planned()
        assertEquals(PlaceArea.GRAN_CANARIA, walk.area)
        assertSame(state.otherWeek, walk.week)
        assertEquals(island.toSet(), walk.rankedPlaces(walk.area).map { it.location }.toSet())
        assertEquals(tejeda.id, walk.selectLocation(tejeda.id).selectedLocationId)
        val backToBeach = walk.openDay(tejeda.id, date).selectActivity(ActivityType.BEACH).planned()
        assertNull(backToBeach.opened)
        assertEquals(PlaceArea.GRAN_CANARIA, backToBeach.area)
        assertSame(state.week, backToBeach.week)
    }

    @Test fun `picker previews local dates across midnight and switching areas updates the week`() {
        val instant = Instant.parse("2026-09-03T22:30:00Z")
        val tomorrow = date.plusDays(1)
        val forecasts = listOf(gijon, lasPalmas).map { location ->
            val data = forecast(location).weather
            LocationForecast(location, data.copy(hours = data.hours + forecast(location, tomorrow).weather.hours))
        }
        val mainland = HayPlanUiState(forecasts = forecasts).atTime(instant).planned()
        assertEquals(tomorrow, mainland.week!!.dates.first())
        assertEquals(date, mainland.week.outlooks.getValue(lasPalmas.id).first().date)
        val island = mainland.selectLocation(lasPalmas.id).planned()
        assertEquals(date.atTime(23, 30), island.now)
        assertEquals(date, island.week!!.dates.first())
        assertEquals(tomorrow, island.selectedDate)
        assertEquals("Actualizado: 03/09 23:30", updatedLabel(instant, UiStrings(AppLanguage.SPANISH), island.area.zone))
        assertEquals(mainland.now, island.selectLocation(gijon.id).now)
    }

    @Test fun `remaining island daylight uses the local clock even if only beach weather loaded`() {
        val beach = forecast(lasPalmas).weather
        val place = LocationForecast(lasPalmas, ActivityForecastData(), beach)
        val state = HayPlanUiState(forecasts = listOf(place), area = PlaceArea.GRAN_CANARIA)
            .atTime(Instant.parse("2026-09-03T10:45:00Z")).planned()
        assertEquals(date, state.selectedDate)
        val outlook = state.plan!!.outlooks.getValue(lasPalmas.id)
        assertEquals(date.atTime(12, 0), outlook.hourly.single().time)
        assertEquals(1, outlook.day!!.assessedHours)
    }

    @Test fun `initial state is all towns in Beach mode`() {
        val state = HayPlanUiState(forecasts = listOf(forecast(gijon), forecast(oviedo)))
        assertNull(state.opened)
        assertEquals(ActivityType.BEACH, state.activity)
        assertEquals("San Lorenzo", gijon.coast!!.name)
        assertNull(oviedo.coast)
    }

    @Test fun `place picker accepts coastal places and keeps compatible places on activity switch`() {
        val state = HayPlanUiState(forecasts = listOf(forecast(gijon), forecast(oviedo)))
        assertNull(state.selectLocation("oviedo").selectedLocationId)
        val selected = state.selectLocation("gijon")
        assertEquals("gijon", selected.selectedLocationId)
        assertEquals("gijon", selected.selectActivity(ActivityType.HIKING).selectedLocationId)
        // Inland towns are offered for Walk only.
        assertEquals("oviedo", state.selectActivity(ActivityType.HIKING).selectLocation("oviedo").selectedLocationId)
    }

    @Test fun `picking a place elsewhere in Spain moves the recommendation group and keeps it across activities`() {
        val madrid = LocationCatalog.locations.first { it.id == "madrid" }
        val cadiz = LocationCatalog.locations.first { it.id == "cadiz" }
        val state = HayPlanUiState(forecasts = listOf(forecast(gijon), forecast(madrid), forecast(cadiz)))
        assertEquals(PlaceArea.ASTURIAS, state.area)
        val picked = state.selectLocation("cadiz")
        assertEquals(PlaceArea.SPAIN, picked.area)
        assertEquals(PlaceArea.SPAIN, picked.selectActivity(ActivityType.HIKING).area)
        assertEquals(picked, picked.selectLocation("madrid"))
        assertEquals("madrid", picked.selectActivity(ActivityType.HIKING).selectLocation("madrid").selectedLocationId)
    }

    @Test fun `picking a place inside a detail swaps the opened place so Back lands on it`() {
        val state = HayPlanUiState(forecasts = listOf(forecast(gijon), forecast(oviedo)),
            activity = ActivityType.HIKING).openLocation("gijon").selectLocation("oviedo")
        assertEquals("oviedo", state.openedLocationId)
        assertEquals("oviedo", state.copy(openedLocationId = null).selectedLocationId)
        assertNull(HayPlanUiState(forecasts = listOf(forecast(gijon))).selectLocation("gijon").openedLocationId)
    }

    @Test fun `opening inland town does not change the chosen activity or date`() {
        val state = HayPlanUiState(forecasts = listOf(forecast(oviedo)), selectedDate = date).openLocation("oviedo")
        assertEquals(oviedo, state.opened!!.location)
        assertEquals(ActivityType.BEACH, state.activity)
        assertEquals(date, state.selectedDate)
    }

    @Test fun `activity change keeps an opened location and preserves selected date`() {
        val state = HayPlanUiState(forecasts = listOf(forecast(oviedo)), selectedDate = date)
            .openLocation("oviedo").selectActivity(ActivityType.HIKING)
        assertEquals(oviedo, state.opened!!.location)
        assertEquals(ActivityType.HIKING, state.activity)
        assertEquals(date, state.selectedDate)
    }

    @Test fun `after sunset prompt applies only to today with completed forecast data`() {
        val data = forecast(oviedo)
        val finished = DayPlanner.forDate(data.weather.hours, date, date.atTime(13, 0), ActivityType.BEACH)
        assertTrue(daylightHasEnded(date, date.atTime(13, 0), listOf(finished)))
        assertFalse(daylightHasEnded(date.plusDays(1), date.atTime(13, 0), listOf(finished)))
        assertFalse(daylightHasEnded(date, date.atTime(13, 0), emptyList()))
        val missing = DayPlanner.forDate(emptyList(), date, date.atTime(13, 0), ActivityType.BEACH)
        assertFalse(daylightHasEnded(date, date.atTime(13, 0), listOf(missing)))
    }

    @Test fun `back retains filters and already loaded data`() {
        val state = HayPlanUiState(forecasts = listOf(forecast(gijon), forecast(oviedo)),
            selectedDate = date, activity = ActivityType.HIKING).openLocation("gijon")
        val closed = state.copy(openedLocationId = null)
        assertSame(state.forecasts, closed.forecasts)
        assertEquals(state.activity, closed.activity)
        assertEquals(state.selectedDate, closed.selectedDate)
    }

    @Test fun `opening a cell preserves the chosen place and an area resets it`() {
        val places = listOf(gijon, LocationCatalog.locations.first { it.id == "llanes" }).map { forecast(it) }
        val state = HayPlanUiState(forecasts = places, dates = listOf(date)).selectLocation("gijon")
        val visit = state.openDay("llanes", date)
        assertEquals("llanes", visit.openedLocationId)
        assertEquals("gijon", visit.selectedLocationId)
        assertEquals("llanes", visit.selectActivity(ActivityType.HIKING).openedLocationId)
        assertNull(visit.useArea(PlaceArea.ASTURIAS).selectedLocationId)
        assertNull(visit.useArea(PlaceArea.ASTURIAS).openedLocationId)
    }

    @Test fun `inland walk to beach leaves the detail in Asturias too`() {
        val walk = HayPlanUiState(forecasts = listOf(forecast(oviedo)), activity = ActivityType.HIKING)
            .selectLocation("oviedo").openLocation("oviedo")
        val beach = walk.selectActivity(ActivityType.BEACH)
        assertNull(beach.opened)
        assertNull(beach.selectedLocationId)
    }

    @Test fun `same beach appears once in rankings while both towns remain for walks`() {
        val places = LocationCatalog.locations.filter { it.id in setOf("aviles", "salinas") }.map { forecast(it) }
        assertEquals(2, places.distinctDestinations(ActivityType.HIKING, null).size)
        assertEquals("salinas", places.distinctDestinations(ActivityType.BEACH, "salinas").single().location.id)
        assertEquals(1, places.distinctDestinations(ActivityType.BEACH, null).size)
    }

    @Test fun `a date ranking compares this date even when another day is better`() {
        val other = LocationCatalog.locations.first { it.id == "llanes" }
        val tomorrow = date.plusDays(1)
        val data = ActivityForecastData(com.mbk.hayplan.data.SampleForecast.forDate(tomorrow))
        val state = HayPlanUiState(forecasts = listOf(forecast(gijon), LocationForecast(other, data)),
            dates = listOf(date, tomorrow), now = date.atTime(12, 0), selectedDate = date).planned()
        assertEquals("gijon", state.rankedPlaces(state.area, true).first().location.id)
        val next = state.selectDate(tomorrow).planned()
        assertEquals("llanes", next.rankedPlaces(next.area, true).first().location.id)
        assertFalse(next.weekView)
        assertTrue(next.showWeek().weekView)
    }

    @Test fun `Tenerife uses island time while mainland comparisons use Madrid`() {
        val island = LocationCatalog.locations.single { it.id == "tenerife" }
        val instant = Instant.parse("2026-09-03T10:45:00Z")
        assertEquals(PlaceArea.GRAN_CANARIA.zone, island.zone)
        val state = HayPlanUiState(forecasts = listOf(forecast(island)), area = PlaceArea.SPAIN)
            .atTime(instant).planned()
        assertEquals(date.atTime(12, 0), state.plan!!.outlooks.getValue(island.id).hourly.single().time)
    }

    @Test fun `a later drop must not skip missing hours`() {
        val hours = com.mbk.hayplan.data.SampleForecast.forDate(date)
        val day = DayPlanner.forDate(hours, date, date.atStartOfDay(), ActivityType.HIKING)
        val window = requireNotNull(day.bestWindow)
        val drop = requireNotNull(day.firstDropAfterWindow())
        assertFalse(drop.time.toLocalTime().isBefore(window.end))
        val interrupted = day.copy(hourly = day.hourly.map {
            if (it.time.toLocalTime() == window.end) it.copy(evaluation = null) else it
        })
        assertNull(interrupted.firstDropAfterWindow())
    }

    @Test fun `unknown town leaves state unchanged`() {
        val state = HayPlanUiState()
        assertSame(state, state.openLocation("missing"))
    }

    @Test fun `navigation preserves source timestamps and refresh failure flags`() {
        val source = ForecastSourceStatus("Weather", Instant.parse("2026-09-03T08:00:00Z"), true, false)
        val data = forecast(oviedo).let { it.copy(weather = it.weather.copy(sources = listOf(source))) }
        val state = HayPlanUiState(forecasts = listOf(data)).openLocation("oviedo")
        assertSame(data, state.opened)
        assertSame(source, state.opened!!.weather.sources.single())
    }

    @Test fun `dates cover all towns and opening one cannot silently change the date`() {
        val state = HayPlanUiState(forecasts = listOf(forecast(gijon), forecast(oviedo, date.plusDays(1))),
            selectedDate = date).openLocation("oviedo").atTime(Instant.parse("2026-09-03T08:00:00Z"))
        assertEquals(listOf(date, date.plusDays(1)), state.dates)
        assertEquals(date, state.selectedDate)
        assertEquals(date.atTime(10, 0), state.now)
    }

    @Test fun `context uses consistent numeric dates and only a configured coastal reference`() {
        assertEquals("Gijón · Beach · San Lorenzo\nThu 03/09", forecastContextLabel(gijon, ActivityType.BEACH, date))
        assertEquals("Oviedo · Beach\nThu 03/09", forecastContextLabel(oviedo, ActivityType.BEACH, date))
        assertEquals("Gijón · Walk\nThu 03/09", forecastContextLabel(gijon, ActivityType.HIKING, date))
        assertEquals("Fri 04/09", formatDate(date.plusDays(1)))
    }

    @Test fun `catalog identifiers and coordinates are valid without freezing its membership`() {
        val locations = LocationCatalog.locations
        assertEquals(locations.size, locations.map { it.id }.distinct().size)
        assertEquals(locations.size, locations.map { it.name }.distinct().size)
        locations.forEach { location ->
            assertTrue(location.coordinates.latitude in -90.0..90.0)
            assertTrue(location.coordinates.longitude in -180.0..180.0)
            // Mainland Spain and the Balearic and Canary Islands.
            assertTrue(location.coordinates.latitude in 27.5..44.0)
            assertTrue(location.coordinates.longitude in -18.5..4.5)
            assertTrue(location.region.isNotBlank())
            location.coast?.let {
                assertTrue(it.name.isNotBlank())
                assertTrue(it.coordinates.latitude in -90.0..90.0)
                assertTrue(it.coordinates.longitude in -180.0..180.0)
                assertNotEquals(location.coordinates, it.coordinates)
                // A beach belongs to its town; a swapped sign or digit lands far away.
                val kmNorth = (it.coordinates.latitude - location.coordinates.latitude) * 111.0
                val kmEast = (it.coordinates.longitude - location.coordinates.longitude) * 111.0 *
                    kotlin.math.cos(Math.toRadians(location.coordinates.latitude))
                assertTrue("${location.id} beach", kotlin.math.hypot(kmNorth, kmEast) < 12.0)
            }
        }
    }

    @Test fun `first selection skips today once its daylight has passed`() {
        val forecasts = listOf(forecast(oviedo), forecast(oviedo, date.plusDays(1)))
        val evening = date.atTime(14, 0).atZone(LocationCatalog.zone).toInstant()
        val afterSunset = HayPlanUiState(forecasts = forecasts).atTime(evening)
        assertEquals(date.plusDays(1), afterSunset.selectedDate)
        assertEquals(listOf(date, date.plusDays(1)), afterSunset.dates)
        val morning = date.atTime(9, 0).atZone(LocationCatalog.zone).toInstant()
        assertEquals(date, HayPlanUiState(forecasts = forecasts).atTime(morning).selectedDate)
        // The last hour is still today's plan while it is in progress.
        val lastHour = date.atTime(12, 30).atZone(LocationCatalog.zone).toInstant()
        assertEquals(date, HayPlanUiState(forecasts = forecasts).atTime(lastHour).selectedDate)
        // An explicit choice of today is kept even after sunset.
        assertEquals(date, HayPlanUiState(forecasts = forecasts, selectedDate = date).atTime(evening).selectedDate)
    }

    @Test fun `planning scores every location once per selection and reuses matching plans`() {
        val state = HayPlanUiState(forecasts = listOf(forecast(gijon), forecast(oviedo)),
            dates = listOf(date), selectedDate = date, now = date.atStartOfDay())
        assertTrue(state.needsPlanning)
        val planned = state.planned()
        assertFalse(planned.needsPlanning)
        assertEquals(setOf("gijon", "oviedo"), planned.plan!!.outlooks.keys)
        assertEquals(setOf("gijon", "oviedo"), planned.week!!.outlooks.keys)
        // The day's cards and the week grid share the same scored objects.
        assertSame(planned.week.outlooks.getValue("gijon").single().outlook, planned.plan.outlooks["gijon"])
        assertSame(planned, planned.planned())
        // Opening or switching places needs no new scoring.
        val opened = planned.openLocation("gijon")
        assertFalse(opened.needsPlanning)
        val switched = opened.selectActivity(ActivityType.HIKING).planned()
        assertEquals(ActivityType.HIKING, switched.plan!!.activity)
        assertEquals(ActivityType.HIKING, switched.week!!.activity)
        // Both activities' weeks are scored once, so switching only swaps them.
        assertSame(planned.otherWeek, switched.week)
        assertSame(planned.week, switched.otherWeek)
    }

    @Test fun `week view returns to the grid from a cell and a date chip leaves it`() {
        val tomorrow = date.plusDays(1)
        val state = HayPlanUiState(forecasts = listOf(forecast(gijon), forecast(oviedo, tomorrow)),
            dates = listOf(date, tomorrow), selectedDate = date).openLocation("oviedo").showWeek()
        assertTrue(state.weekView)
        assertNull(state.openedLocationId)
        val cell = state.openDay("oviedo", tomorrow)
        assertEquals(tomorrow, cell.selectedDate)
        assertEquals("oviedo", cell.openedLocationId)
        // Changing the day inside a detail keeps the way back to the grid.
        assertTrue(cell.selectDate(date).weekView)
        assertTrue(cell.copy(openedLocationId = null).weekView)
        assertFalse(state.selectDate(tomorrow).weekView)
        assertEquals(state, state.selectDate(date.plusDays(9)))
    }
}
