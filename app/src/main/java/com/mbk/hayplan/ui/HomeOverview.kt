package com.mbk.hayplan.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mbk.hayplan.R
import com.mbk.hayplan.data.LocationForecast
import com.mbk.hayplan.domain.*
import java.time.Duration
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** One day of the strip: the opened place, or the best place of the area that day. */
internal data class StripDay(val date: LocalDate, val outlook: ActivityOutlook?, val glance: WeatherGlance?)

internal fun HayPlanUiState.stripDays(): List<StripDay> = dates.map { date ->
    val place = opened ?: rankedPlaces(date).firstOrNull()
    val outlook = place?.let { outlooksOn(date)[it.location.id] }
    StripDay(date, outlook, outlook?.let { weatherGlance(it.hourly, place.forActivity(activity).hours) })
}

/** The only day control: a picture, how warm it feels and the rating, for every day worth planning. */
@Composable
internal fun DayStrip(days: List<StripDay>, selectedDate: LocalDate, today: LocalDate, onSelected: (LocalDate) -> Unit) {
    if (days.isEmpty()) return
    val minimum = (46 * LocalDensity.current.fontScale.coerceAtLeast(1f)).dp
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        val gap = 2.dp
        val width = maxOf(maxWidth, minimum * days.size + gap * (days.size - 1))
        Row(Modifier.horizontalScroll(rememberScrollState()).width(width), horizontalArrangement = Arrangement.spacedBy(gap)) {
            days.forEach { day ->
                DayCell(day, today, day.date == selectedDate, Modifier.weight(1f)) { onSelected(day.date) }
            }
        }
    }
}

@Composable
private fun DayCell(day: StripDay, today: LocalDate, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val strings = LocalUiStrings.current
    val colors = MaterialTheme.colorScheme
    val rating = day.outlook?.day?.rating
    val warning = day.outlook?.severeGraphWarning()
    val description = listOfNotNull(formatDate(day.date, today, strings.language),
        rating?.let(strings::rating) ?: localizedString(R.string.unavailable),
        day.glance?.let { localizedString(R.string.up_to_degrees, it.feels) },
        warning?.let { localizedString(R.string.warning_description, strings(it)) }).joinToString(", ")
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp),
        color = if (isSelected) colors.surface else Color.Transparent,
        border = if (isSelected) BorderStroke(1.5.dp, colors.primary) else null,
        modifier = modifier.semantics { contentDescription = description; selected = isSelected }) {
        Column(Modifier.padding(vertical = 8.dp).clearAndSetSemantics { },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(shortDay(day.date, today, strings.language), style = MaterialTheme.typography.labelMedium, maxLines = 1,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) colors.onSurface else colors.onSurfaceVariant)
            Box {
                SkyIcon(day.glance?.sky, 24.dp)
                if (warning != null) Text("!", Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-4).dp)
                    .background(colors.error, CircleShape).padding(horizontal = 5.dp),
                    style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = colors.onError)
            }
            Text(day.glance?.let { "${it.feels}°" } ?: "—", style = MaterialTheme.typography.labelLarge, maxLines = 1)
            RatingSteps(day.outlook?.day?.score)
        }
    }
}

/** Five steps, one filled per rating level, so the rating reads without its colour. */
@Composable
private fun RatingSteps(score: Int?) {
    val filled = score?.let { ratingFor(it).ordinal + 1 } ?: 0
    val color = score?.let { currentRatingColor(it) } ?: Color.Transparent
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(Rating.entries.size) { step ->
            Box(Modifier.size(width = 5.dp, height = 5.dp).background(
                if (step < filled) color else MaterialTheme.colorScheme.outlineVariant, CircleShape))
        }
    }
}

@Composable
internal fun SkyIcon(sky: Sky?, size: Dp) {
    if (sky == null) Spacer(Modifier.size(size))
    else Image(painterResource(sky.icon), contentDescription = null, Modifier.size(size))
}

private val Sky.icon: Int @DrawableRes get() = when (this) {
    Sky.SUN -> R.drawable.ic_sky_sun
    Sky.PARTLY -> R.drawable.ic_sky_partly
    Sky.CLOUDY -> R.drawable.ic_sky_cloud
    Sky.FOG -> R.drawable.ic_sky_fog
    Sky.RAIN -> R.drawable.ic_sky_rain
    Sky.SNOW -> R.drawable.ic_sky_snow
    Sky.STORM -> R.drawable.ic_sky_storm
}

/** What to do now, where to go that day, and at what time. */
@Composable
internal fun HomeOverview(
    state: HayPlanUiState,
    scroll: LazyListState,
    showAll: Boolean,
    onToggleAll: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val strings = LocalUiStrings.current
    val date = state.planDate
    val today = state.now.toLocalDate()
    val outlooks = remember(state.week, date, state.activity) { state.outlooksOn(date) }
    val ranked = remember(state.week, date, state.activity, state.myPlaceId, state.forecasts) { state.rankedPlaces(date) }
    val mine = state.myPlace?.takeIf { it in ranked }
    LazyColumn(state = scroll, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (ranked.isEmpty()) {
            if (state.message == null) item {
                Text(localizedString(if (state.isLoading || state.needsPlanning) R.string.loading_forecasts
                    else R.string.no_forecasts))
            }
        } else {
            val reference = mine ?: ranked.first()
            val outlook = outlooks.getValue(reference.location.id)
            val advice = if (date == today) nowAdvice(outlook, state.now) else null
            if (advice != null) item(key = "now") {
                NowCard(reference, outlook, advice, isMine = mine != null) { onOpen(reference.location.id) }
            }
            item(key = "heading") {
                Column {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(when (date) {
                            today -> localizedString(R.string.where_today)
                            today.plusDays(1) -> localizedString(R.string.where_tomorrow)
                            else -> localizedString(R.string.where_on, compactDate(date, strings.language))
                        }, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold)
                        Text(localizedString(R.string.best_hours), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (isLaterOutlook(date, today)) Text(localizedString(R.string.later_outlook),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (ranked.any { place -> place.forActivity(state.activity).sources.any { it.refreshFailed } })
                        Text(localizedString(R.string.refresh_failed), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary)
                }
            }
            val others = ranked - setOfNotNull(mine)
            val rows = listOfNotNull(mine) + if (showAll) others else others.take(VISIBLE_LOCATION_LIMIT)
            item(key = "places") {
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
                    Column {
                        rows.forEachIndexed { index, place ->
                            if (index > 0) HorizontalDivider(Modifier.padding(start = 54.dp),
                                color = MaterialTheme.colorScheme.outlineVariant)
                            PlaceRow(place, outlooks.getValue(place.location.id), state.activity, place == mine) {
                                onOpen(place.location.id)
                            }
                        }
                    }
                }
            }
            if (others.size > VISIBLE_LOCATION_LIMIT) item(key = "all") {
                TextButton(onClick = onToggleAll, modifier = Modifier.fillMaxWidth()) {
                    Text(if (showAll) localizedString(R.string.show_fewer)
                        else localizedString(R.string.show_all_places, ranked.size))
                }
            }
        }
        item(key = "footer") { OverviewFooter(state, mine ?: ranked.firstOrNull()) }
    }
}

@Composable
private fun NowCard(place: LocationForecast, outlook: ActivityOutlook, advice: NowAdvice, isMine: Boolean, onOpen: () -> Unit) {
    val strings = LocalUiStrings.current
    val score = requireNotNull(advice.hour.evaluation).score
    val glance = remember(advice.hour, place) {
        weatherGlance(listOf(advice.hour), place.forActivity(outlook.activity).hours)
    }
    val change = advice.changesAt?.format(CLOCK)
    val dark = advice.sunset?.format(CLOCK)
    Surface(onClick = onOpen, shape = RoundedCornerShape(20.dp), color = currentRatingContainerColor(score),
        contentColor = currentRatingOnContainerColor(score), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(localizedString(R.string.now_in, place.location.name), style = MaterialTheme.typography.labelLarge)
            Text(when {
                advice.worthIt -> localizedString(R.string.now_go)
                change != null -> localizedString(R.string.now_wait, change)
                advice.rating == Rating.FAIR -> localizedString(R.string.now_fair)
                else -> localizedString(R.string.now_poor)
            }, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            glance?.let {
                Text((listOf("${it.feels}°") + conditionWords(it, outlook.activity)).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium)
            }
            if (dark != null) Text(when {
                advice.worthIt && change != null -> localizedString(R.string.now_worsens, change, dark)
                else -> localizedString(R.string.now_light, dark, durationText(advice.lightLeft ?: Duration.ZERO))
            }, style = MaterialTheme.typography.bodyMedium)
            glanceWarning(outlook)?.let {
                Text(localizedString(R.string.warning_description, strings.warningPeriod(it)),
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
            if (!isMine) Text(localizedString(R.string.my_place_hint), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** One line to decide with: the place, its rating, the warmest it feels, any warning, and when to go. */
@Composable
private fun PlaceRow(place: LocationForecast, outlook: ActivityOutlook, activity: ActivityType, isMine: Boolean, onOpen: () -> Unit) {
    val strings = LocalUiStrings.current
    val colors = MaterialTheme.colorScheme
    val glance = remember(outlook, place) { weatherGlance(outlook.hourly, place.forActivity(activity).hours) }
    val location = place.location
    val beach = location.coast?.name?.takeIf { activity == ActivityType.BEACH && it != location.name }
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).semantics(mergeDescendants = true) { }
        .heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SkyIcon(glance?.sky, 28.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isMine) Icon(painterResource(R.drawable.ic_star), contentDescription = localizedString(R.string.my_place),
                    Modifier.size(16.dp), tint = colors.primary)
                Text(location.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            listOfNotNull(beach, canaryLabel(location)).joinToString(" · ").takeIf(String::isNotEmpty)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                val day = outlook.day
                if (day == null) Text(strings.dayUnavailable(outlook.dayUnavailableReason),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                else Text(strings.rating(day.rating), style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold, color = currentRatingColor(day.score))
                glance?.let { Text("${it.feels}°", style = MaterialTheme.typography.bodyMedium) }
                glanceWarning(outlook)?.warning?.let {
                    WarningLine(strings(it).removeSuffix("."), it)
                }
                if (activity == ActivityType.BEACH && location.coast != null && outlook.marineCoverage != MarineCoverage.FULL)
                    Text(strings.coverage(outlook.marineCoverage), style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant)
            }
        }
        bestHours(outlook)?.let {
            Text(it, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

/** Rain and wind in words, plus the sea when there is any to consider. */
@Composable
internal fun conditionWords(glance: WeatherGlance, activity: ActivityType): List<String> {
    val strings = LocalUiStrings.current
    return listOfNotNull(
        if (glance.dry) localizedString(R.string.dry) else localizedString(R.string.rain_chance, glance.rainChance),
        localizedString(when {
            glance.windKmh <= 15 -> R.string.wind_light
            glance.windKmh <= 30 -> R.string.wind_some
            else -> R.string.wind_strong
        }),
        glance.waterC?.takeIf { activity == ActivityType.BEACH }
            ?.let { localizedString(R.string.water_degrees, Math.round(it).toInt()) },
        glance.wavesM?.takeIf { activity == ActivityType.BEACH }
            ?.let { localizedString(R.string.waves_height, strings(String.format(Locale.US, "%.1f", it))) },
    )
}

@Composable
private fun durationText(left: Duration): String {
    val hours = left.toHours().toInt()
    val minutes = (left.toMinutes() % 60).toInt()
    return when {
        hours == 0 -> localizedString(R.string.duration_minutes, minutes)
        minutes == 0 -> localizedString(R.string.duration_hours, hours)
        else -> localizedString(R.string.duration_both, hours, minutes)
    }
}

/** "Hoy" or a capitalised short weekday, as the head of its strip column. */
internal fun shortDay(date: LocalDate, today: LocalDate, language: AppLanguage): String {
    if (date == today) return if (language == AppLanguage.SPANISH) "Hoy" else "Today"
    val locale = if (language == AppLanguage.SPANISH) Locale.forLanguageTag("es-ES") else Locale.ENGLISH
    return date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).removeSuffix(".").replaceFirstChar { it.titlecase(locale) }
}

internal val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
