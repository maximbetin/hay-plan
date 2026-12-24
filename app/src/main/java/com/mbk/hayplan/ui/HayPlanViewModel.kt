package com.mbk.hayplan.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mbk.hayplan.data.*
import com.mbk.hayplan.domain.ActivityOutlook
import com.mbk.hayplan.domain.ActivityType
import com.mbk.hayplan.domain.DayPlanner
import com.mbk.hayplan.domain.isUsableAt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Instant
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

internal fun initialArea(saved: String?, deviceZone: ZoneId): PlaceArea =
    PlaceArea.entries.find { it.name == saved }
        ?: if (deviceZone == PlaceArea.GRAN_CANARIA.zone) PlaceArea.GRAN_CANARIA else PlaceArea.ASTURIAS

/** The scored days shown in the strip, for every place of the area. The list and details share these objects. */
data class WeekPlan(
    val activity: ActivityType,
    val now: LocalDateTime,
    val dates: List<LocalDate>,
    val outlooks: Map<String, List<DatedOutlook>>,
) {
    fun on(date: LocalDate): Map<String, ActivityOutlook> = dates.indexOf(date).let { index ->
        if (index < 0) emptyMap() else outlooks.mapValues { (_, days) -> days[index].outlook }
    }
}

data class HayPlanUiState(
    val forecasts: List<LocationForecast> = emptyList(),
    /** Today, while it has usable light, through day six. */
    val dates: List<LocalDate> = emptyList(),
    val selectedDate: LocalDate? = null,
    val activity: ActivityType = ActivityType.BEACH,
    val openedLocationId: String? = null,
    /** The user's own place: it leads the list and the Now card whenever its area is shown. */
    val myPlaceId: String? = null,
    val area: PlaceArea = PlaceArea.ASTURIAS,
    val now: LocalDateTime = LocalDateTime.now(area.zone),
    val nowInstant: Instant = now.atZone(area.zone).toInstant(),
    val isLoading: Boolean = true,
    val message: String? = null,
    val week: WeekPlan? = null,
    /** The other activity's week, so switching needs no rescoring. */
    val otherWeek: WeekPlan? = null,
) {
    val opened: LocationForecast? get() = forecasts.find { it.location.id == openedLocationId }
    val myPlace: LocationForecast? get() = forecasts.find {
        it.location.id == myPlaceId && it.location.area == area && pickable(it.location, activity)
    }
    val planDate: LocalDate get() = selectedDate ?: now.toLocalDate()

    fun outlooksOn(date: LocalDate): Map<String, ActivityOutlook> =
        week?.takeIf { it.activity == activity }?.on(date).orEmpty()

    fun openLocation(id: String): HayPlanUiState =
        if (forecasts.any { it.location.id == id }) copy(openedLocationId = id) else this

    fun selectActivity(selected: ActivityType): HayPlanUiState = if (selected == activity) this else
        copy(activity = selected, openedLocationId = opened?.location?.takeIf { pickable(it, selected) }?.id)

    fun useArea(group: PlaceArea): HayPlanUiState = if (group == area) copy(openedLocationId = null) else
        // A date the user moved to survives; the default follows the new area's own daylight.
        copy(area = group, openedLocationId = null, selectedDate = selectedDate.takeUnless { it == dates.firstOrNull() },
            week = null, otherWeek = null).atTime(nowInstant)

    fun markMyPlace(id: String?): HayPlanUiState =
        if (id == null || forecasts.any { it.location.id == id }) copy(myPlaceId = id) else this

    fun selectDate(date: LocalDate): HayPlanUiState = if (date in dates) copy(selectedDate = date) else this

    fun atTime(instant: Instant): HayPlanUiState {
        val localNow = LocalDateTime.ofInstant(instant, area.zone)
        val today = localNow.toLocalDate()
        val localPlaces = forecasts.filter { it.location.area == area }
        val hours = localPlaces.flatMap {
            if (it.weather === it.beach) it.weather.hours else it.weather.hours + it.beach.hours
        }
        val upcoming = sevenDayDates(hours.map { it.time.toLocalDate() }.distinct().sorted(), localNow)
        val daylightLeftToday = localPlaces.any { place ->
            val localTime = LocalDateTime.ofInstant(instant, place.location.zone)
            fun hasHour(data: ActivityForecastData) = data.hours.any {
                it.time.toLocalDate() == today && it.isUsableAt(localTime)
            }
            hasHour(place.weather) || hasHour(place.beach)
        }
        val available = upcoming.filter { daylightLeftToday || it != today }.ifEmpty { upcoming }
        return copy(now = localNow, nowInstant = instant, dates = available,
            selectedDate = selectedDate?.takeIf { it in available } ?: available.firstOrNull())
    }

    /** True when [week] no longer describes the current selection. */
    val needsPlanning: Boolean get() = forecasts.isNotEmpty() &&
        (!current(week, activity) || !current(otherWeek, otherActivity))

    private val otherActivity: ActivityType get() = ActivityType.entries.first { it != activity }

    private fun current(plan: WeekPlan?, activity: ActivityType) =
        plan != null && plan.activity == activity && plan.now == now && plan.dates == dates

    private fun weekFor(activity: ActivityType): WeekPlan = listOfNotNull(week, otherWeek)
        .firstOrNull { current(it, activity) }
        ?: WeekPlan(activity, now, dates, forecasts.filter { it.location.area == area }.associate { forecast ->
            val localNow = LocalDateTime.ofInstant(nowInstant, forecast.location.zone)
            forecast.location.id to dates.map { date ->
                DatedOutlook(date, DayPlanner.forDate(forecast.forActivity(activity).hours, date, localNow, activity))
            }
        })

    /** Runs the scoring for the current selection. Pure and synchronous: call it off the main thread. */
    fun planned(): HayPlanUiState =
        if (!needsPlanning) this else copy(week = weekFor(activity), otherWeek = weekFor(otherActivity))
}

class HayPlanViewModel(
    private val repository: ForecastRepository,
    private val clock: Clock = Clock.systemUTC(),
    private val planningDispatcher: CoroutineDispatcher = Dispatchers.Default,
    initialArea: PlaceArea = PlaceArea.ASTURIAS,
    myPlace: String? = null,
    initialActivity: ActivityType = ActivityType.BEACH,
    /** A place to show at once, today, when the app opens from a daily alert. */
    openedPlace: String? = null,
) : ViewModel() {
    var uiState by mutableStateOf(HayPlanUiState(
        area = initialArea, activity = initialActivity, myPlaceId = myPlace, openedLocationId = openedPlace,
    ))
        private set
    private var loadJob: Job? = null
    private var planJob: Job? = null
    private var nextAutomaticLoad = Instant.MIN

    init { load(forceRefresh = false) }

    fun selectDate(date: LocalDate) { update(uiState.selectDate(date)) }
    fun selectActivity(activity: ActivityType) { update(uiState.selectActivity(activity)) }
    fun openLocation(id: String) { update(uiState.openLocation(id)) }
    fun useArea(area: PlaceArea) { update(uiState.useArea(area)) }
    fun markMyPlace(id: String?) { update(uiState.markMyPlace(id)) }
    fun closeLocation() { update(uiState.copy(openedLocationId = null)) }
    fun refresh() { load(forceRefresh = true) }

    fun onVisibleTick() {
        update(uiState.atTime(clock.instant()))
        if (!clock.instant().isBefore(nextAutomaticLoad)) load(forceRefresh = false)
    }

    /** Publishes the state immediately so controls respond, then scores the new selection in the background. */
    private fun update(state: HayPlanUiState) {
        uiState = state
        if (!state.needsPlanning) return
        planJob?.cancel()
        planJob = viewModelScope.launch {
            val planned = withContext(planningDispatcher) { state.planned() }
            // The user may have moved on meanwhile; a stale plan is simply replaced by the next pass.
            if (state.forecasts === uiState.forecasts)
                update(uiState.copy(week = planned.week, otherWeek = planned.otherWeek))
        }
    }

    private fun load(forceRefresh: Boolean) {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            uiState = uiState.copy(isLoading = true, message = null)
            try {
                // On first launch publish the current area without waiting for unrelated sources.
                val forecasts = if (uiState.forecasts.isEmpty() && !forceRefresh) {
                    val area = uiState.area
                    val (first, rest) = repository.locations.partition { it.area == area }
                    val nearby = withContext(planningDispatcher) { repository.load(locations = first) }
                    if (rest.isNotEmpty() && nearby.isNotEmpty()) publish(nearby, null)
                    nearby + withContext(planningDispatcher) { repository.load(locations = rest) }
                } else withContext(planningDispatcher) { repository.load(forceRefresh) }
                val sources = forecasts.flatMap { it.weather.sources + it.beach.sources }.distinct()
                val failed = forecasts.any { it.weather.errors.isNotEmpty() || it.beach.errors.isNotEmpty() } ||
                    sources.any { it.refreshFailed }
                nextAutomaticLoad = if (failed) clock.instant().plus(RETRY_DELAY) else
                    sources.minOfOrNull { it.fetchedAt.plus(ForecastCache.TTL) }
                        ?: clock.instant().plus(ForecastCache.TTL)
                val message = if (forecasts.all { it.weather.hours.isEmpty() && it.beach.hours.isEmpty() })
                    "Couldn't load forecasts. Pull down to retry." else null
                publish(forecasts, message)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                nextAutomaticLoad = clock.instant().plus(RETRY_DELAY)
                update(uiState.copy(message = "Couldn't refresh forecasts. Please try again.").atTime(clock.instant()))
            } finally {
                uiState = uiState.copy(isLoading = false)
            }
        }
    }

    private suspend fun publish(forecasts: List<LocationForecast>, message: String?) {
        val instant = clock.instant()
        val snapshot = uiState.copy(forecasts = forecasts, message = message,
            week = null, otherWeek = null).atTime(instant)
        val planned = withContext(planningDispatcher) { snapshot.planned() }
        planJob?.cancel()
        val live = uiState.copy(forecasts = forecasts, message = message).atTime(instant)
        update(if (live.area == snapshot.area && live.activity == snapshot.activity)
            live.copy(week = planned.week, otherWeek = planned.otherWeek) else live.copy(week = null, otherWeek = null))
    }

    companion object {
        val RETRY_DELAY: Duration = Duration.ofMinutes(15)
    }
}
