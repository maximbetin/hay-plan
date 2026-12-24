package com.mbk.hayplan.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.mbk.hayplan.data.ActivityForecastData
import com.mbk.hayplan.data.CoastalReference
import com.mbk.hayplan.data.Coordinates
import com.mbk.hayplan.data.HayPlanLocation
import com.mbk.hayplan.data.LocationCatalog
import com.mbk.hayplan.data.LocationForecast
import com.mbk.hayplan.domain.ActivityType
import com.mbk.hayplan.domain.HourlyConditions
import com.mbk.hayplan.ui.theme.HayPlanTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class HayPlanScreenTest {
    @get:Rule val compose = createComposeRule()

    private val today = LocalDate.of(2026, 9, 3)

    /** Host the screen with synchronous planning for interaction tests. */
    private fun show(initial: HayPlanUiState, language: AppLanguage = AppLanguage.ENGLISH) {
        compose.setContent {
            var state by remember { mutableStateOf(initial.planned()) }
            CompositionLocalProvider(LocalUiStrings provides UiStrings(language)) {
                HayPlanTheme {
                    HayPlanScreen(state, language = language,
                        onAreaSelected = { state = state.useArea(it).planned() },
                        onDateSelected = { state = state.selectDate(it).planned() },
                        onMyPlaceChanged = { state = state.markMyPlace(it) },
                        onActivitySelected = { state = state.selectActivity(it).planned() },
                        onLocationSelected = { state = state.openLocation(it) },
                        onBack = { state = state.copy(openedLocationId = null) },
                        deviceZone = LocationCatalog.zone)
                }
            }
        }
    }

    private fun clearHour(date: LocalDate, hour: Int) = HourlyConditions(
        time = date.atTime(hour, 0), isDaylight = true,
        sunrise = date.atTime(8, 0), sunset = date.atTime(20, 0),
        airTemperatureC = 20.0, apparentTemperatureC = 20.0,
        precipitationProbabilityPercent = 0, precipitationMm = 0.0,
        cloudCoverPercent = 0, windSpeedKmh = 5.0, windGustsKmh = 10.0,
        relativeHumidityPercent = 60, visibilityM = 20_000.0,
        weatherCode = 0, uvIndex = 3.0, seaTemperatureC = 21.0, waveHeightM = 0.4,
    )

    private fun clearDays(vararg dates: LocalDate) =
        ActivityForecastData(dates.flatMap { date -> (8..19).map { clearHour(date, it) } })

    private fun place(id: String, name: String, data: ActivityForecastData) = LocationForecast(
        HayPlanLocation(id, name, "Asturias", Coordinates(43.5, -5.5),
            coast = CoastalReference("$name beach", Coordinates(43.5, -5.5))), data)

    private fun scrollTo(text: String) =
        compose.onAllNodes(hasScrollAction()).onLast().performScrollToNode(hasText(text))

    @Test fun homeAnswersNowTheWeekAndWhereToGoInSpanish() {
        val tomorrow = today.plusDays(1)
        show(HayPlanUiState(forecasts = listOf(place("a", "Lugar", clearDays(today, tomorrow))),
            dates = listOf(today, tomorrow), selectedDate = today, activity = ActivityType.HIKING,
            now = today.atTime(15, 10), isLoading = false), AppLanguage.SPANISH)

        compose.onNodeWithText("Ahora en Lugar").assertIsDisplayed()
        compose.onNodeWithText("Vale la pena salir ahora").assertIsDisplayed()
        compose.onNodeWithText("Luz hasta las 20:00 · quedan 4 h 50 min").assertIsDisplayed()
        compose.onNodeWithText("Dónde ir hoy").assertIsDisplayed()
        compose.onNodeWithContentDescription("Hoy · 03/09", substring = true).assertIsSelected()
        compose.onNodeWithContentDescription("Mañana · 04/09", substring = true).performClick()
        compose.onNodeWithText("Dónde ir mañana").assertIsDisplayed()
        compose.onNodeWithText("Ahora en Lugar").assertDoesNotExist()
    }

    @Test fun areaAndActivityDecideWhichPlacesAreListed() {
        val forecasts = LocationCatalog.locations.filter { it.id in setOf("gijon", "agaete", "tejeda") }
            .map { LocationForecast(it, clearDays(today)) }
        show(HayPlanUiState(forecasts = forecasts, dates = listOf(today), selectedDate = today,
            now = today.atTime(7, 0), isLoading = false), AppLanguage.SPANISH)

        compose.onNodeWithText("Gijón").assertIsDisplayed()
        compose.onNodeWithText("Asturias").performClick()
        compose.onNodeWithText("Gran Canaria").performClick()
        compose.onNodeWithText("Hora canaria").assertIsDisplayed()
        compose.onNodeWithText("Agaete").assertIsDisplayed()
        compose.onNodeWithText("Tejeda").assertDoesNotExist()
        compose.onNodeWithText("Paseíto").performClick()
        compose.onNodeWithText("Tejeda").performClick()
        compose.onNodeWithContentDescription("Atrás").assertHasClickAction()
        // An inland place is only for walks, so there is no activity to choose.
        compose.onNodeWithText("Playita").assertDoesNotExist()
    }

    @Test fun starringAPlaceKeepsItOnTopOfTheList() {
        val better = place("a", "Better", clearDays(today))
        val mine = place("b", "Mine", ActivityForecastData((8..19).map {
            clearHour(today, it).copy(cloudCoverPercent = 100, windSpeedKmh = 30.0) }))
        show(HayPlanUiState(forecasts = listOf(better, mine), dates = listOf(today), selectedDate = today,
            activity = ActivityType.HIKING, now = today.atTime(11, 0), isLoading = false))

        compose.onNodeWithText("Now in Better").assertIsDisplayed()
        compose.onNodeWithText("Mine").performClick()
        compose.onNodeWithContentDescription("My place").assertIsOff().performClick()
        compose.onNodeWithContentDescription("My place").assertIsOn()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Now in Mine").assertIsDisplayed()
    }

    @Test fun severeWarningRemainsVisibleBesideAnExcellentDay() {
        val stormy = ActivityForecastData((8..19).map {
            clearHour(today, it).let { hour -> if (it == 19) hour.copy(weatherCode = 95) else hour } })
        show(HayPlanUiState(forecasts = listOf(place("test", "Test place", stormy)), dates = listOf(today),
            selectedDate = today, activity = ActivityType.HIKING, now = today.atStartOfDay(), isLoading = false))

        // Both the day strip and the place row carry it.
        compose.onAllNodesWithContentDescription("Warning: Thunderstorm", substring = true).assertCountEquals(2)
        compose.onNodeWithText("Test place").performClick()
        compose.onNodeWithText("Excellent from 08:00 to 11:00").assertIsDisplayed()
        compose.onNodeWithContentDescription("Warning: Thunderstorm · 19:00–20:00").assertIsDisplayed()
    }

    @Test fun exactScoresStayInsideTheExplanation() {
        val later = today.plusDays(3)
        show(HayPlanUiState(forecasts = listOf(place("later", "Later place", clearDays(later))), dates = listOf(later),
            selectedDate = later, activity = ActivityType.HIKING, now = today.atStartOfDay(), isLoading = false)
            .openLocation("later"))

        compose.onNodeWithText("this may change", substring = true).assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("/100", substring = true).fetchSemanticsNodes().isEmpty())
        scrollTo("More data and how it is rated")
        compose.onNodeWithText("More data and how it is rated").performClick()
        compose.onNodeWithText("100/100").assertIsDisplayed()
    }

    @Test fun settingsFollowTheSpanishOverride() {
        show(HayPlanUiState(forecasts = listOf(place("spanish", "Lugar", clearDays(today))), dates = listOf(today),
            selectedDate = today, now = today.atStartOfDay(), isLoading = false), AppLanguage.SPANISH)

        compose.onNodeWithText("Playita").assertIsSelected()
        compose.onNodeWithContentDescription("Ajustes").performClick()
        compose.onNodeWithText("Actualizar").assertHasClickAction()
        compose.onNodeWithText("Aviso diario").assertHasClickAction().assertIsDisplayed()
        compose.onNodeWithText("Hora · 09:00").assertHasClickAction().assertIsDisplayed()
    }
}
