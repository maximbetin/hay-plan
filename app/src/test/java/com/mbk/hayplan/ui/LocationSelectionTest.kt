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

    @Test fun `island list only ranks eligible island places and keeps area across activities`() {
        val island = LocationCatalog.locations.filter { it.area == PlaceArea.GRAN_CANARIA }
        assertEquals(22, island.size)
        assertEquals(12, island.count { it.coast != null })
        assertEquals("Las Canteras", lasPalmas.coast!!.name)
        island.flatMap { listOfNotNull(it.coordinates, it.coast?.coordinates) }.forEach {
            assertTrue(it.latitude in 27.70..28.20 && it.longitude in -15.85..-15.35)
        }
        val forecasts = (island + gijon + LocationCatalog.locations.single { it.id == "tenerife" }).map { forecast(it) }
        val state = HayPlanUiState(forecasts = forecasts).atTime(Instant.parse("2026-09-03T08:00:00Z"))
            .useArea(PlaceArea.GRAN_CANARIA).planned()
        assertEquals(island.filter { it.coast != null }.toSet(), state.rankedPlaces().map { it.location }.toSet())
        val walk = state.selectActivity(ActivityType.HIKING).planned()
        assertEquals(PlaceArea.GRAN_CANARIA, walk.area)
        assertSame(state.otherWeek, walk.week)
        assertEquals(island.toSet(), walk.rankedPlaces().map { it.location }.toSet())
        // An inland walk has no beach to show, so switching returns to the list.
        val backToBeach = walk.openLocation(tejeda.id).selectActivity(ActivityType.BEACH).planned()
        assertNull(backToBeach.opened)
        assertEquals(PlaceArea.GRAN_CANARIA, backToBeach.area)
        assertSame(state.week, backToBeach.week)
    }

    @Test fun `switching areas across midnight follows the island clock and dates`() {
        val instant = Instant.parse("2026-09-03T22:30:00Z")
        val tomorrow = date.plusDays(1)
        val forecasts = listOf(gijon, lasPalmas).map { location ->
            val data = forecast(location).weather
            LocationForecast(location, data.copy(hours = data.hours + forecast(location, tomorrow).weather.hours))
        }
        val mainland = HayPlanUiState(forecasts = forecasts).atTime(instant).planned()
        assertEquals(listOf(tomorrow), mainland.dates)
        val island = mainland.useArea(PlaceArea.GRAN_CANARIA).planned()
        assertEquals(date.atTime(23, 30), island.now)
        // Still the third on the island, but with no light left it only offers the fourth.
        assertEquals(listOf(tomorrow), island.week!!.dates)
        assertEquals(tomorrow, island.selectedDate)
        assertEquals("Actualizado: 03/09 23:30", updatedLabel(instant, UiStrings(AppLanguage.SPANISH), island.area.zone))
        assertEquals(mainland.now, island.useArea(PlaceArea.ASTURIAS).now)
    }

    @Test fun `remaining island daylight uses the local clock even if only beach weather loaded`() {
        val beach = forecast(lasPalmas).weather
        val place = LocationForecast(lasPalmas, ActivityForecastData(), beach)
        val state = HayPlanUiState(forecasts = listOf(place), area = PlaceArea.GRAN_CANARIA)
            .atTime(Instant.parse("2026-09-03T10:45:00Z")).planned()
        assertEquals(date, state.selectedDate)
        val outlook = state.outlooksOn(date).getValue(lasPalmas.id)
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

    @Test fun `my place leads its own area only, and only for an activity it offers`() {
        val state = HayPlanUiState(forecasts = listOf(forecast(gijon), forecast(oviedo), forecast(lasPalmas)))
        assertNull(state.myPlace)
        assertSame(state, state.markMyPlace("missing"))
        val mine = state.markMyPlace("oviedo")
        assertNull(mine.myPlace)
        assertEquals(oviedo, mine.selectActivity(ActivityType.HIKING).myPlace!!.location)
        val island = mine.selectActivity(ActivityType.HIKING).useArea(PlaceArea.GRAN_CANARIA)
        assertNull(island.myPlace)
        // Moving away for a few days does not forget it.
        assertEquals("oviedo", island.useArea(PlaceArea.ASTURIAS).myPlace!!.location.id)
        assertNull(mine.markMyPlace(null).myPlaceId)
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

    @Test fun `back retains filters and already loaded data`() {
        val state = HayPlanUiState(forecasts = listOf(forecast(gijon), forecast(oviedo)),
            selectedDate = date, activity = ActivityType.HIKING).openLocation("gijon")
        val closed = state.copy(openedLocationId = null)
        assertSame(state.forecasts, closed.forecasts)
        assertEquals(state.activity, closed.activity)
        assertEquals(state.selectedDate, closed.selectedDate)
    }

    @Test fun `changing area closes the detail, keeps a chosen date and drops the default one`() {
        val tomorrow = date.plusDays(1)
        val places = listOf(gijon, lasPalmas).map { place ->
            forecast(place).let { it.copy(weather = it.weather.copy(hours = it.weather.hours + forecast(place, tomorrow).weather.hours)) }
        }
        val state = HayPlanUiState(forecasts = places).atTime(Instant.parse("2026-09-03T08:00:00Z"))
        assertEquals(date, state.selectedDate)
        val moved = state.selectDate(tomorrow).openLocation("gijon").useArea(PlaceArea.GRAN_CANARIA)
        assertNull(moved.openedLocationId)
        assertEquals(tomorrow, moved.selectedDate)
        assertNull(moved.week)
        assertEquals(date, state.useArea(PlaceArea.GRAN_CANARIA).selectedDate)
        assertEquals(state.selectDate(tomorrow), state.selectDate(tomorrow).selectDate(date.plusDays(9)))
    }

    @Test fun `inland walk to beach leaves the detail in Asturias too`() {
        val walk = HayPlanUiState(forecasts = listOf(forecast(oviedo)), activity = ActivityType.HIKING).openLocation("oviedo")
        assertNull(walk.selectActivity(ActivityType.BEACH).opened)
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
        assertEquals("gijon", state.rankedPlaces().first().location.id)
        val next = state.selectDate(tomorrow).planned()
        assertEquals("llanes", next.rankedPlaces().first().location.id)
        // The strip shows the best place of each day, or the opened place when there is one.
        assertEquals(next.outlooksOn(tomorrow)["llanes"], next.stripDays().last().outlook)
        assertEquals(next.outlooksOn(tomorrow)["gijon"], next.openLocation("gijon").stripDays().last().outlook)
    }

    @Test fun `Tenerife uses island time while mainland comparisons use Madrid`() {
        val island = LocationCatalog.locations.single { it.id == "tenerife" }
        val instant = Instant.parse("2026-09-03T10:45:00Z")
        assertEquals(PlaceArea.GRAN_CANARIA.zone, island.zone)
        val state = HayPlanUiState(forecasts = listOf(forecast(island)), area = PlaceArea.SPAIN)
            .atTime(instant).planned()
        assertEquals(date.atTime(12, 0), state.outlooksOn(date).getValue(island.id).hourly.single().time)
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
        // A day with no usable light left is not offered any more.
        assertEquals(listOf(date.plusDays(1)), afterSunset.dates)
        val morning = date.atTime(9, 0).atZone(LocationCatalog.zone).toInstant()
        assertEquals(date, HayPlanUiState(forecasts = forecasts).atTime(morning).selectedDate)
        // The last hour is still today's plan while it is in progress.
        val lastHour = date.atTime(12, 30).atZone(LocationCatalog.zone).toInstant()
        assertEquals(date, HayPlanUiState(forecasts = forecasts).atTime(lastHour).selectedDate)
        assertEquals(date.plusDays(1), HayPlanUiState(forecasts = forecasts, selectedDate = date).atTime(evening).selectedDate)
    }

    @Test fun `planning scores every location once per selection and reuses matching plans`() {
        val state = HayPlanUiState(forecasts = listOf(forecast(gijon), forecast(oviedo)),
            dates = listOf(date), selectedDate = date, now = date.atStartOfDay())
        assertTrue(state.needsPlanning)
        val planned = state.planned()
        assertFalse(planned.needsPlanning)
        assertEquals(setOf("gijon", "oviedo"), planned.week!!.outlooks.keys)
        // The list, the strip and the detail share the same scored objects.
        assertSame(planned.week.outlooks.getValue("gijon").single().outlook, planned.outlooksOn(date)["gijon"])
        assertSame(planned, planned.planned())
        // Opening or switching places needs no new scoring.
        val opened = planned.openLocation("gijon")
        assertFalse(opened.needsPlanning)
        val switched = opened.selectActivity(ActivityType.HIKING).planned()
        assertEquals(ActivityType.HIKING, switched.week!!.activity)
        // Both activities' weeks are scored once, so switching only swaps them.
        assertSame(planned.otherWeek, switched.week)
        assertSame(planned.week, switched.otherWeek)
    }
}
