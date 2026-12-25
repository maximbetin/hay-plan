package com.mbk.hayplan

import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mbk.hayplan.data.*
import com.mbk.hayplan.domain.ActivityType
import com.mbk.hayplan.ui.*
import com.mbk.hayplan.ui.theme.HayPlanTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Not part of the project: compiled only by the revisar-pantallas skill. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class Capturas {
    @get:Rule val compose = createComposeRule()
    private val out = File(requireNotNull(System.getenv("HAYPLAN_OUT")))
    private val area = PlaceArea.valueOf(System.getenv("HAYPLAN_ZONA"))
    private val now: Instant = LocalDate.now(area.zone).atTime(LocalTime.parse(System.getenv("HAYPLAN_HORA")))
        .atZone(area.zone).toInstant()
    private var state by mutableStateOf(HayPlanUiState())

    /** Real data, dated at the simulated time so it does not look stale. */
    private fun forecasts(): List<LocationForecast> {
        val loaded = runBlocking { ForecastRepository(OpenMeteoClient(ForecastCache(File(out, "cache")))).load() }
        fun ActivityForecastData.fresh() = copy(sources = sources.map { it.copy(fetchedAt = now) })
        return loaded.map { it.copy(weather = it.weather.fresh(), beach = it.beach.fresh()) }
    }

    private fun show(activity: ActivityType) {
        state = HayPlanUiState(forecasts(), area = area, activity = activity, isLoading = false)
            .atTime(now).markMyPlace(System.getenv("HAYPLAN_LUGAR").ifEmpty { null }).planned()
        compose.setContent {
            CompositionLocalProvider(LocalUiStrings provides UiStrings(AppLanguage.SPANISH)) {
                HayPlanTheme { HayPlanScreen(state, language = AppLanguage.SPANISH, deviceZone = area.zone) }
            }
        }
    }

    private fun save(name: String, node: SemanticsNodeInteraction = compose.onRoot()) {
        compose.waitForIdle()
        val bitmap = node.captureToImage().asAndroidBitmap()
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun openFirst() { state = state.openLocation(state.rankedPlaces().first().location.id) }

    @Test fun claro() {
        show(ActivityType.HIKING); save("paseo")
        state = state.selectActivity(ActivityType.BEACH).planned(); save("playa")
        openFirst(); save("detalle")
        state = state.copy(openedLocationId = null).selectDate(state.dates.last()); save("ultimo-dia")
    }

    @Test fun ajustes() {
        show(ActivityType.HIKING)
        compose.onNodeWithContentDescription("Ajustes").performClick()
        save("ajustes", compose.onNodeWithText("Aviso diario").onParent())
    }

    @Test @Config(qualifiers = "w360dp-h780dp-night-xhdpi") fun oscuro() {
        show(ActivityType.BEACH); save("oscuro-inicio")
        openFirst(); save("oscuro-detalle")
    }

    @Test @Config(fontScale = 1.5f, qualifiers = "w360dp-h780dp-xhdpi") fun letraGrande() {
        show(ActivityType.BEACH); save("grande-inicio")
        openFirst(); save("grande-detalle")
    }
}
