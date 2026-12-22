package com.mbk.hayplan.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mbk.hayplan.R
import com.mbk.hayplan.data.LocationForecast
import com.mbk.hayplan.data.PlaceArea
import com.mbk.hayplan.domain.ActivityType
import com.mbk.hayplan.domain.DayUnavailableReason
import com.mbk.hayplan.domain.MarineCoverage
import com.mbk.hayplan.domain.Rating
import com.mbk.hayplan.domain.primaryWarning
import com.mbk.hayplan.domain.primaryWarningPeriod
import java.time.Instant
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * Every location across the week at a glance: one headline answer, then a row of day cells per place.
 * A cell opens that place on that day; the rows keep the day overview's order rules.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun WeekOverview(
    state: HayPlanUiState,
    activity: ActivityType,
    selectedPlace: LocationForecast?,
    ranked: List<LocationForecast>,
    scroll: LazyListState,
    onDayOpened: (String, LocalDate) -> Unit,
    horizontal: ScrollState,
    showAll: Boolean,
    onToggleAll: () -> Unit,
    onActivitySelected: (ActivityType) -> Unit,
    footer: LazyListScope.() -> Unit,
) {
    val today = state.now.toLocalDate()
    val week = state.week?.takeIf { it.activity == activity }
    val outlooks = week?.outlooks.orEmpty()
    val dates = week?.dates.orEmpty().filterNot { date ->
        ranked.isNotEmpty() && ranked.all { place ->
            outlooks[place.location.id]?.find { it.date == date }?.outlook?.dayUnavailableReason ==
                DayUnavailableReason.NoHoursRemaining
        }
    }
    val pinned = selectedPlace?.takeIf { it.location.id == state.selectedLocationId }
    val other = state.otherWeek?.takeIf { it.activity != activity }
    val otherPlaces = other?.let { plan ->
        state.copy(week = plan, activity = plan.activity).rankedPlaces(state.area)
    }.orEmpty()
    val alternative = if (pinned == null) otherPlaces.firstOrNull()
        else otherPlaces.find { it.location.id == pinned.location.id }
    val visible = if (showAll) ranked else ranked.take(VISIBLE_LOCATION_LIMIT)
    LazyColumn(state = scroll, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (ranked.isEmpty() || dates.isEmpty() || selectedPlace == null) {
            if (state.message == null) item {
                Text(localizedString(if (state.isLoading || state.needsPlanning) R.string.loading_forecasts
                    else R.string.no_forecasts))
            }
        } else {
            item(key = "highlight") {
                val best = bestDay(outlooks[selectedPlace.location.id].orEmpty(), today)
                WeekSuggestion(selectedPlace, best, activity, today, pinned != null, false, state.nowInstant) {
                    if (best != null) onDayOpened(selectedPlace.location.id, best.date)
                }
                if (alternative != null && other != null) {
                    val next = bestDay(other.outlooks[alternative.location.id].orEmpty(), today)
                    Spacer(Modifier.height(6.dp))
                    WeekSuggestion(alternative, next, other.activity, today, pinned != null, true, state.nowInstant) {
                        onActivitySelected(other.activity)
                    }
                }
            }
            dates.firstOrNull { scorePrecision(it, today) == ScorePrecision.BAND }?.let { first ->
                item {
                    Text(localizedString(R.string.week_outlook, compactDate(first, LocalUiStrings.current.language)),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            stickyHeader(key = "days") { WeekHeader(dates, today, horizontal) }
            if (pinned != null) item(key = "chosen") {
                WeekRow(pinned, outlooks[pinned.location.id].orEmpty(), dates, today, horizontal, onDayOpened)
            }
            items(visible.filterNot { it == pinned }, key = { it.location.id }) { forecast ->
                val location = forecast.location
                val beach = location.coast?.name.takeIf { activity == ActivityType.BEACH && it != location.name }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(listOfNotNull(location.name, beach, canaryLabel(location)).joinToString(" · "),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    WeekRow(forecast, outlooks[location.id].orEmpty(), dates, today, horizontal, onDayOpened)
                    if (forecast != selectedPlace) DataNotice(forecast.forActivity(activity), state.nowInstant)
                }
            }
            if (ranked.size > VISIBLE_LOCATION_LIMIT) item {
                TextButton(onClick = onToggleAll, modifier = Modifier.fillMaxWidth()) {
                    Text(localizedString(if (showAll) R.string.show_top_ten else R.string.show_all_places))
                }
            }
            if (dates.first() == today) item {
                Text(localizedString(R.string.today_uses_remaining_daylight), style = MaterialTheme.typography.bodySmall)
            }
        }
        footer()
    }
}

@Composable
private fun WeekSuggestion(
    forecast: LocationForecast, best: DatedOutlook?, activity: ActivityType, today: LocalDate,
    pinned: Boolean, compact: Boolean, now: Instant, onClick: () -> Unit,
) {
    val strings = LocalUiStrings.current
    val day = best?.outlook?.day
    val good = day != null && day.rating >= Rating.GOOD
    val place = forecast.location
    val data = forecast.forActivity(activity)
    val color = if (good && !compact) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surface
    Surface(onClick = onClick, enabled = compact || best != null, shape = RoundedCornerShape(18.dp),
        color = color, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(painterResource(activity.icon), null, Modifier.size(18.dp))
                Text(listOfNotNull(strings.activity(activity),
                    if (day == null) localizedString(R.string.week_unrated)
                    else if (!good) localizedString(R.string.week_nothing_good)
                    else formatDate(best.date, today, strings.language),
                    canaryLabel(place)).joinToString(" · "), Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge)
                if (compact || best != null) Text("›", Modifier.clearAndSetSemantics { })
            }
            if (best != null && day != null) {
                val title = listOfNotNull(place.name.takeUnless { pinned },
                    place.coast?.name?.takeIf { activity == ActivityType.BEACH && it != place.name },
                    formatDate(best.date, today, strings.language).takeUnless { good }).joinToString(" · ")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (title.isNotEmpty()) Text(title, Modifier.weight(1f),
                        style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold)
                    RatingValue(day.rating, day.score, scorePrecision(best.date, today) == ScorePrecision.EXACT, true)
                }
                best.outlook.bestWindow?.takeIf { it.rating >= Rating.GOOD }?.let {
                    Text("${localizedString(R.string.best_three_hours)} · ${timeRange(it.start, it.end)} · ${strings.rating(it.rating)}",
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                }
                if (best.date == today) ShortDay(best.outlook, ScorePrecision.EXACT)
                val period = primaryWarningPeriod(best.outlook.warningPeriods)
                (period?.warning ?: primaryWarning(day.warnings))?.let {
                    WarningLine(period?.let(strings::warningPeriod) ?: strings(it), it)
                }
                if (!compact) remember(best, data) {
                    dayWeatherSummary(best.outlook, data.hours, place.coast != null)
                }?.let { DaylightConditions(it, activity) }
                if (activity == ActivityType.BEACH && day.marineCoverage != MarineCoverage.FULL)
                    Text(strings.coverage(day.marineCoverage), style = MaterialTheme.typography.bodySmall)
            }
            DataNotice(data, now)
        }
    }
}

@Composable
private fun GridLine(size: Int, scroll: ScrollState, content: @Composable RowScope.() -> Unit) {
    val minWidth = (48 * LocalDensity.current.fontScale.coerceAtLeast(1f)).dp
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = maxOf(maxWidth, minWidth * size + CELL_GAP * (size - 1))
        Row(Modifier.horizontalScroll(scroll).width(width), horizontalArrangement = Arrangement.spacedBy(CELL_GAP),
            content = content)
    }
}

/** Day labels pinned above the rows so every column stays readable while scrolling. */
@Composable
private fun WeekHeader(dates: List<LocalDate>, today: LocalDate, scroll: ScrollState) {
    val language = LocalUiStrings.current.language
    val locale = if (language == AppLanguage.SPANISH) Locale.forLanguageTag("es-ES") else Locale.ENGLISH
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(vertical = 4.dp)) {
        GridLine(dates.size, scroll) {
            dates.forEach { date ->
                val isToday = date == today
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).removeSuffix("."),
                        style = MaterialTheme.typography.labelSmall, maxLines = 1,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${date.dayOfMonth}", style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun WeekRow(
    forecast: LocationForecast,
    days: List<DatedOutlook>,
    dates: List<LocalDate>,
    today: LocalDate,
    scroll: ScrollState,
    onDayOpened: (String, LocalDate) -> Unit,
) {
    GridLine(dates.size, scroll) {
        dates.forEach { date ->
            WeekCell(forecast.location.name, date, today, days.find { it.date == date },
                Modifier.weight(1f)) { onDayOpened(forecast.location.id, date) }
        }
    }
}

@Composable
private fun WeekCell(
    place: String,
    date: LocalDate,
    today: LocalDate,
    point: DatedOutlook?,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val strings = LocalUiStrings.current
    val day = point?.outlook?.day
    val exact = scorePrecision(date, today) == ScorePrecision.EXACT
    val warning = point?.outlook?.severeGraphWarning()
    val hiddenHazard = warning != null
    val scoreDescription = day?.let { strings.rating(it.rating) + if (exact) ", ${it.score}/100" else "" }
        ?: localizedString(R.string.unavailable)
    val description = localizedString(R.string.week_cell_description, place,
        formatDate(date, today, strings.language), scoreDescription,
        warning?.let { localizedString(R.string.weekly_outlook_warning_suffix, strings(it)) }.orEmpty())
    Surface(onClick = onClick, modifier = modifier.heightIn(min = 48.dp).semantics { contentDescription = description },
        shape = RoundedCornerShape(10.dp),
        color = day?.let { currentRatingContainerColor(it.score) } ?: MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 4.dp).clearAndSetSemantics { }, verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally) {
            val ink = day?.let { currentRatingOnContainerColor(it.score) } ?: MaterialTheme.colorScheme.onSurfaceVariant
            Text(day?.let { if (exact) it.score.toString() else scoreBand(it.score) } ?: "—",
                style = if (exact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = ink)
            if (hiddenHazard) Text("!", Modifier.background(MaterialTheme.colorScheme.error, CircleShape)
                .padding(horizontal = 6.dp), style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onError)
        }
    }
}

private val CELL_GAP = 4.dp
