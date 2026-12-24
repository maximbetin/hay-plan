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

/** Scored outlooks for one date and activity; cards and details share these exact objects. */
data class DayPlan(
    val date: LocalDate,
    val activity: ActivityType,
    val now: LocalDateTime,
    val outlooks: Map<String, ActivityOutlook>,
)

/** Up to seven scored days for every location: the week grid and each detail's chart. */
data class WeekPlan(
    val activity: ActivityType,
    val now: LocalDateTime,
    val dates: List<LocalDate>,
    val outlooks: Map<String, List<DatedOutlook>>,
)

data class HayPlanUiState(
    val forecasts: List<LocationForecast> = emptyList(),
    val dates: List<LocalDate> = emptyList(),
    val selectedDate: LocalDate? = null,
    val activity: ActivityType = ActivityType.BEACH,
    val openedLocationId: String? = null,
    val selectedLocationId: String? = null,
    /** The picker group the week recommends from; picking a place moves it to that place's group. */
    val area: PlaceArea = PlaceArea.ASTURIAS,
    val now: LocalDateTime = LocalDateTime.now(area.zone),
    val nowInstant: Instant = now.atZone(area.zone).toInstant(),
    val isLoading: Boolean = true,
    val message: String? = null,
    val plan: DayPlan? = null,
    val week: WeekPlan? = null,
    /** The other activity's week, so the grid can say how it compares and switching needs no rescoring. */
    val otherWeek: WeekPlan? = null,
    /** The overview shows the week grid instead of one date's ranking; kept while a detail opened from it is shown. */
    val weekView: Boolean = true,
) {
    val opened: LocationForecast? get() = forecasts.find { it.location.id == openedLocationId }
    val planDate: LocalDate get() = selectedDate ?: now.toLocalDate()

    fun openLocation(id: String): HayPlanUiState =
        if (forecasts.any { it.location.id == id }) copy(openedLocationId = id) else this

    fun selectActivity(selected: ActivityType): HayPlanUiState {
        if (selected == activity) return this
        fun eligible(id: String?) = id?.takeIf { key ->
            forecasts.any { it.location.id == key && pickable(it.location, selected) }
        }
        return copy(activity = selected, selectedLocationId = eligible(selectedLocationId),
            openedLocationId = eligible(openedLocationId))
    }

    fun useArea(group: PlaceArea): HayPlanUiState {
        val overview = copy(selectedLocationId = null, openedLocationId = null)
        return if (group == area) overview else overview.copy(area = group,
            selectedDate = selectedDate.takeUnless { weekView }, plan = null, week = null, otherWeek = null)
            .atTime(nowInstant)
    }

    /** A picked place leads the week; inside a detail it replaces the opened place so Back lands on it. */
    fun selectLocation(id: String): HayPlanUiState {
        val location = forecasts.find { it.location.id == id }?.location
            ?.takeIf { pickable(it, activity) } ?: return this
        val picked = copy(selectedLocationId = id, area = location.area,
            openedLocationId = if (openedLocationId != null) id else null)
        if (location.area == area) return picked
        // A detail keeps its explicit date. The overview starts with the new area's remaining daylight.
        return picked.copy(selectedDate = selectedDate.takeIf { openedLocationId != null || !weekView },
            plan = null, week = null, otherWeek = null).atTime(nowInstant)
    }

    /** A date chip in the overview leaves the week grid; inside a detail it only changes the day shown. */
    fun selectDate(date: LocalDate): HayPlanUiState =
        if (date in dates) copy(selectedDate = date, weekView = weekView && openedLocationId != null) else this

    fun showWeek(): HayPlanUiState = copy(weekView = true, openedLocationId = null)

    /** A week grid cell: that location on that date, returning to the grid on Back. */
    fun openDay(id: String, date: LocalDate): HayPlanUiState =
        if (date in dates) openLocation(id).copy(selectedDate = date) else this

    fun nowIn(group: PlaceArea): LocalDateTime = LocalDateTime.ofInstant(nowInstant, group.zone)

    fun atTime(instant: Instant): HayPlanUiState {
        val localNow = LocalDateTime.ofInstant(instant, area.zone)
        val today = localNow.toLocalDate()
        val localPlaces = forecasts.filter { it.location.area == area }
        val hours = localPlaces.flatMap {
            if (it.weather === it.beach) it.weather.hours else it.weather.hours + it.beach.hours
        }
        val availableDates = hours.map { it.time.toLocalDate() }
            .distinct().filter { !it.isBefore(today) }.sorted()
        val daylightLeftToday = localPlaces.any { place ->
            val localTime = LocalDateTime.ofInstant(instant, place.location.zone)
            fun hasHour(data: ActivityForecastData) = data.hours.any {
                it.time.toLocalDate() == today && it.isUsableAt(localTime)
            }
            hasHour(place.weather) || hasHour(place.beach)
        }
        val defaultDate = availableDates.firstOrNull { daylightLeftToday || it != today } ?: availableDates.firstOrNull()
        return copy(now = localNow, nowInstant = instant, dates = availableDates,
            selectedDate = selectedDate?.takeIf { it in availableDates } ?: defaultDate)
    }

    /** True when [plan] or [week] no longer describe the current selection. */
    val needsPlanning: Boolean get() = forecasts.isNotEmpty() && (
        plan == null || plan.date != planDate || plan.activity != activity || plan.now != now ||
            !current(week, activity) || !current(otherWeek, otherActivity))

    private val otherActivity: ActivityType get() = ActivityType.entries.first { it != activity }

    private fun current(plan: WeekPlan?, activity: ActivityType) =
        plan != null && plan.activity == activity && plan.now == now && plan.dates == weekDates()

    private fun weekFor(activity: ActivityType): WeekPlan = listOfNotNull(week, otherWeek)
        .firstOrNull { current(it, activity) }
        ?: run {
            // The picker can preview another area's week while it is already tomorrow in Madrid.
            val calendars = PlaceArea.entries.associateWith { group ->
                val localNow = nowIn(group)
                if (group == area) weekDates() else List(7) { localNow.toLocalDate().plusDays(it.toLong()) }
            }
            WeekPlan(activity, now, weekDates(), forecasts.associate { forecast ->
                val days = calendars.getValue(forecast.location.area)
                val localNow = LocalDateTime.ofInstant(nowInstant, forecast.location.zone)
                forecast.location.id to sevenDayOutlook(forecast.forActivity(activity).hours, days, localNow, activity)
            })
        }

    private fun weekDates(): List<LocalDate> = sevenDayDates(dates, now)

    /** Runs the scoring for the current selection. Pure and synchronous: call it off the main thread. */
    fun planned(): HayPlanUiState {
        if (!needsPlanning) return this
        val date = planDate
        val week = weekFor(activity)
        // Days inside the week reuse its outlooks, so cards, grid and details show the exact same objects.
        val plan = plan?.takeIf { it.date == date && it.activity == activity && it.now == now }
            ?: DayPlan(date, activity, now, forecasts.associate { forecast ->
                forecast.location.id to (week.outlooks[forecast.location.id]?.find { it.date == date }?.outlook
                    ?: DayPlanner.forDate(forecast.forActivity(activity).hours, date, LocalDateTime.ofInstant(nowInstant, forecast.location.zone), activity))
            })
        return copy(plan = plan, week = week, otherWeek = weekFor(otherActivity))
    }
}

class HayPlanViewModel(
    private val repository: ForecastRepository,
    private val clock: Clock = Clock.systemUTC(),
    private val planningDispatcher: CoroutineDispatcher = Dispatchers.Default,
    initialArea: PlaceArea = PlaceArea.ASTURIAS,
    initialPlace: String? = null,
    initialActivity: ActivityType = ActivityType.BEACH,
    fromNotification: Boolean = false,
) : ViewModel() {
    var uiState by mutableStateOf(HayPlanUiState(
        weekView = !fromNotification, area = initialArea, activity = initialActivity,
        selectedLocationId = initialPlace, openedLocationId = initialPlace.takeIf { fromNotification },
        selectedDate = if (fromNotification) LocalDate.now(clock.withZone(initialArea.zone)) else null,
    ))
        private set
    private var loadJob: Job? = null
    private var planJob: Job? = null
    private var nextAutomaticLoad = Instant.MIN

    init { load(forceRefresh = false) }

    fun selectDate(date: LocalDate) { update(uiState.selectDate(date)) }
    fun showWeek() { update(uiState.showWeek()) }
    fun openDay(id: String, date: LocalDate) { update(uiState.openDay(id, date)) }
    fun selectActivity(activity: ActivityType) { update(uiState.selectActivity(activity)) }
    fun openLocation(id: String) { update(uiState.openLocation(id)) }
    fun useArea(area: PlaceArea) { update(uiState.useArea(area)) }
    fun selectLocation(id: String) { update(uiState.selectLocation(id)) }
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
                update(uiState.copy(plan = planned.plan, week = planned.week, otherWeek = planned.otherWeek))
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
                    "Couldn't load forecasts. Try Refresh." else null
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
            plan = null, week = null, otherWeek = null).atTime(instant)
        val planned = withContext(planningDispatcher) { snapshot.planned() }
        planJob?.cancel()
        val live = uiState.copy(forecasts = forecasts, message = message).atTime(instant)
        update(if (live.area == snapshot.area && live.activity == snapshot.activity &&
            live.planDate == snapshot.planDate) live.copy(plan = planned.plan, week = planned.week,
            otherWeek = planned.otherWeek) else live.copy(plan = null, week = null, otherWeek = null))
    }

    companion object {
        val RETRY_DELAY: Duration = Duration.ofMinutes(15)
    }
}
