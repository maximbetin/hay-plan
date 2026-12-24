package com.mbk.hayplan.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mbk.hayplan.R
import com.mbk.hayplan.domain.*
import kotlin.math.roundToInt
import java.time.LocalDateTime
import java.time.LocalTime

internal sealed interface DetailTarget {
    data object Day : DetailTarget
    data class Hour(val time: LocalDateTime) : DetailTarget
}

/** The answer first: when to go, how the day is overall, the weather in words, and any warning. */
@Composable
internal fun DayHeadline(outlook: ActivityOutlook, glance: WeatherGlance?, isToday: Boolean, context: String) {
    val strings = LocalUiStrings.current
    val day = outlook.day
    val window = outlook.bestWindow?.takeIf { it.rating >= Rating.GOOD }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(context, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val score = window?.score ?: day?.score
        Text(when {
            window != null -> localizedString(R.string.window_headline, strings.rating(window.rating),
                window.start.format(CLOCK), window.end.format(CLOCK))
            day != null && isToday -> localizedString(R.string.until_headline, strings.rating(day.rating),
                outlook.hourly.last().end.format(CLOCK))
            day != null -> strings.rating(day.rating)
            else -> strings.dayUnavailable(outlook.dayUnavailableReason)
        }, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
            color = score?.let { currentRatingColor(it) } ?: MaterialTheme.colorScheme.onSurface)
        if (window != null && day != null && day.rating != window.rating)
            Text(localizedString(R.string.day_overall, strings.rating(day.rating)), style = MaterialTheme.typography.bodyMedium)
        val words = glance?.let { listOf(localizedString(R.string.up_to_degrees, it.feels)) + conditionWords(it, outlook.activity) }
        val dark = outlook.sunset?.let { localizedString(R.string.dark_at, it.format(CLOCK)) }
        (words.orEmpty() + listOfNotNull(dark)).takeIf { it.isNotEmpty() }?.let {
            Text(it.joinToString(" · ").replaceFirstChar(Char::uppercase), style = MaterialTheme.typography.bodyMedium)
        }
        detailWarnings(outlook).forEach { WarningLine(strings.warningPeriod(it), it.warning) }
    }
}

/**
 * Detail content as lazy items, so opening a location composes only the rows on screen.
 * [target] is shared with [DetailSheet], which the caller places outside the list.
 */
internal fun LazyListScope.outlookDetails(
    outlook: ActivityOutlook,
    glance: WeatherGlance?,
    isToday: Boolean,
    context: String,
    byTime: Map<LocalDateTime, HourlyConditions>,
    notices: @Composable () -> Unit,
    target: MutableState<DetailTarget?>,
) {
    item(key = "overview") {
        Surface(Modifier.fillMaxWidth().padding(bottom = 14.dp), shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface) {
            Box(Modifier.padding(16.dp)) { DayHeadline(outlook, glance, isToday, context) }
        }
    }
    item(key = "notices") { Column(Modifier.padding(bottom = 6.dp)) { notices() } }
    if (outlook.hourly.isNotEmpty()) {
        item(key = "columns") { HourColumns() }
        hourRows(outlook, outlook.bestWindow?.takeIf { it.rating >= Rating.GOOD }, byTime) { target.value = DetailTarget.Hour(it) }
        item(key = "more") {
            TextButton(onClick = { target.value = DetailTarget.Day }, Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(localizedString(R.string.more_data))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DetailSheet(
    target: MutableState<DetailTarget?>,
    outlook: ActivityOutlook,
    summary: List<WeatherValue>?,
    @StringRes label: Int,
    contextLabel: String,
    coastal: Boolean,
) {
    val selected = target.value ?: return
    ModalBottomSheet(
        onDismissRequest = { target.value = null },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        // Keep place/activity/date visible even while scrolling a long explanation.
        Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(contextLabel, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { target.value = null }) { Text(localizedString(R.string.close)) }
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (selected) {
                DetailTarget.Day -> DayInspection(outlook, label, summary, coastal)
                is DetailTarget.Hour -> HourInspection(outlook.hourly.find { it.time == selected.time },
                    selected.time, outlook.activity, coastal)
            }
            SuitabilityNote(outlook.activity, coastal)
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Hourly conditions use the weather record for that exact local timestamp. */
private fun LazyListScope.hourRows(outlook: ActivityOutlook, best: BestWindow?, byTime: Map<LocalDateTime, HourlyConditions>,
                                   onClick: (LocalDateTime) -> Unit) {
    val last = outlook.hourly.lastIndex
    itemsIndexed(outlook.hourly, key = { _, hour -> hour.time.toString() }) { index, hour ->
        val top = if (index == 0) 20.dp else 0.dp
        val bottom = if (index == last) 20.dp else 0.dp
        Surface(shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
            color = MaterialTheme.colorScheme.surface) {
            Column {
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                HourRow(hour, best, outlook.marineCoverage == MarineCoverage.MIXED, byTime[hour.time]) { onClick(hour.time) }
            }
        }
    }
}

@Composable
private fun useTable(): Boolean {
    val width = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width
    return with(androidx.compose.ui.platform.LocalDensity.current) { width.toDp() >= 360.dp && fontScale <= 1.15f }
}

@Composable
private fun HourColumns() {
    val wide = useTable()
    if (wide) Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
        listOf(R.string.hour_head, R.string.hour_feels, R.string.hour_rain, R.string.hour_wind, R.string.hour_rating)
            .forEachIndexed { index, id ->
                Text(localizedString(id), Modifier.weight(HOUR_COLUMNS[index]),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
    }
}

private val HOUR_COLUMNS = listOf(1f, 0.9f, 0.9f, 1.2f, 1.5f)

@Composable
private fun HourRow(hour: HourlyAssessment, best: BestWindow?, showCoverage: Boolean,
                    weather: HourlyConditions?, onClick: () -> Unit) {
    val strings = LocalUiStrings.current
    val time = hour.time.toLocalTime()
    val isBest = best != null && !time.isBefore(best.start) && time.isBefore(best.end)
    val score = hour.evaluation?.score
    val rating = score?.let { strings.rating(ratingFor(it)) } ?: localizedString(R.string.unavailable)
    val feels = weather?.apparentTemperatureC?.takeIf { it.isFinite() }?.let { "${it.roundToInt()}°" } ?: "—"
    val rain = weather?.precipitationProbabilityPercent?.let { "$it%" } ?: "—"
    val wind = weather?.windSpeedKmh?.takeIf { it.isFinite() }?.let { "${it.roundToInt()} km/h" } ?: "—"
    val warning = hour.evaluation?.warnings?.let(::primaryWarning)?.takeIf { it.priority >= 2 }
    val description = listOfNotNull(localizedString(R.string.hour_description, time.format(CLOCK), feels, rain, wind, rating),
        warning?.let { localizedString(R.string.warning_description, strings(it)) },
        localizedString(R.string.best_hours).takeIf { isBest }).joinToString(". ")
    Column(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .background(if (isBest) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 7.dp), verticalArrangement = Arrangement.Center) {
        if (showCoverage) hour.evaluation?.let {
            Text(strings.coverage(it.marineCoverage), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!useTable()) Text(description, style = MaterialTheme.typography.bodyMedium)
        else Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically) {
            listOf(time.format(CLOCK), feels, rain, wind).forEachIndexed { i, label ->
                Text(label, Modifier.weight(HOUR_COLUMNS[i]), style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal)
            }
            Row(Modifier.weight(HOUR_COLUMNS.last()), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(rating, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    color = score?.let { currentRatingColor(it) } ?: MaterialTheme.colorScheme.onSurfaceVariant)
                if (warning != null) Icon(painterResource(R.drawable.ic_warning), contentDescription = null, Modifier.size(14.dp),
                    tint = if (warning.priority >= 3) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DayInspection(outlook: ActivityOutlook, @StringRes label: Int, summary: List<WeatherValue>?,
                          coastal: Boolean) {
    val strings = LocalUiStrings.current
    var showAllConditions by rememberSaveable { mutableStateOf(false) }
    Text(localizedString(label), Modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
    val day = outlook.day
    RatingValue(day?.rating, day?.score)
    if (outlook.activity == ActivityType.BEACH) coverageNote(coastal, outlook.marineCoverage, strings.language)?.let {
        Text(it, style = MaterialTheme.typography.bodySmall)
    }
    summary?.let {
        Text(localizedString(R.string.daylight_conditions), Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium)
        val primary = buildSet {
            addAll(listOf("Feels like", "Rain chance", "Wind gusts", "Cloud cover"))
            if (outlook.activity == ActivityType.BEACH && coastal) addAll(listOf("Water temperature", "Waves"))
        }
        val shown = if (showAllConditions) it else it.filter { value -> value.label in primary }
        shown.forEach { value ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(strings(value.label), Modifier.weight(1f))
                Text(strings(value.value), fontWeight = FontWeight.Medium)
            }
        }
        if (it.size > shown.size || showAllConditions) TextButton(onClick = { showAllConditions = !showAllConditions }) {
            Text(localizedString(if (showAllConditions) R.string.fewer_conditions else R.string.more_conditions))
        }
    }
    if (day == null) {
        Text(strings.dayUnavailable(outlook.dayUnavailableReason))
        outlook.warningPeriods.forEach {
            WarningLine(strings.warningPeriod(it), it.warning)
        }
        return
    }
    Text(localizedPlural(R.plurals.good_daylight_hours, day.assessedHours,
        day.goodHours, day.assessedHours))
    if (day.warningPeriods.isNotEmpty()) day.warningPeriods.forEach {
        WarningLine(strings.warningPeriod(it), it.warning)
    } else day.warnings.forEach {
        WarningLine(strings(it), it)
    }
    HorizontalDivider()
    var showCalculation by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { showCalculation = !showCalculation }) {
        Text(localizedString(if (showCalculation) R.string.hide_score_calculation
            else R.string.show_score_calculation))
    }
    if (!showCalculation) return
    Text(localizedString(R.string.personal_score_note),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(localizedString(if (outlook.activity == ActivityType.BEACH) R.string.score_calculation_beach
        else R.string.score_calculation_hiking),
        style = MaterialTheme.typography.bodySmall)
    Text(Rating.entries.joinToString(" · ") { "${strings.rating(it)} ${ratingRange(it)}" },
        style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun HourInspection(hour: HourlyAssessment?, time: LocalDateTime, activity: ActivityType,
                           coastal: Boolean) {
    val strings = LocalUiStrings.current
    Text(timeRange(time.toLocalTime(), time.plusHours(1).toLocalTime()),
        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
    val evaluation = hour?.evaluation
    RatingValue(evaluation?.let { ratingFor(it.score) }, evaluation?.score)
    if (evaluation == null) { Text(localizedString(R.string.incomplete_hour)); return }
    if (activity == ActivityType.BEACH) coverageNote(coastal, evaluation.marineCoverage, strings.language)?.let {
        Text(it, style = MaterialTheme.typography.bodySmall)
    }
    var calculation by rememberSaveable { mutableStateOf(false) }
    evaluation.warnings.forEach { WarningLine(strings(it), it) }
    TextButton(onClick = { calculation = !calculation }) {
        Text(localizedString(if (calculation) R.string.hide_score_calculation else R.string.show_score_calculation))
    }
    evaluation.factors.forEach { FactorRow(it, showPoints = calculation) }
    if (calculation) {
        if (activity == ActivityType.BEACH && evaluation.availablePoints < 100) {
            Text(localizedString(R.string.supported_score_total, evaluation.supportedScoreBeforeLimits),
                style = MaterialTheme.typography.bodySmall)
            Text(localizedString(R.string.known_inputs_score, evaluation.supportedScoreBeforeLimits,
                evaluation.availablePoints, evaluation.knownConditionsScore),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(strings("Weighted total: ${evaluation.knownConditionsScore}/100"),
                style = MaterialTheme.typography.bodySmall)
        }
        val scoreBeforeLimits = if (activity == ActivityType.BEACH)
            evaluation.supportedScoreBeforeLimits else evaluation.knownConditionsScore
        val deduction = scoreBeforeLimits - evaluation.score
        if (deduction > 0) Text(localizedPlural(R.plurals.score_reduced_points, deduction, deduction),
            color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun SuitabilityNote(activity: ActivityType, coastal: Boolean) {
    Text(localizedString(when {
        activity == ActivityType.HIKING -> R.string.suitability_hiking
        coastal -> R.string.suitability_coastal
        else -> R.string.suitability_inland
    }),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun FactorRow(factor: FactorResult, showPoints: Boolean) {
    val strings = LocalUiStrings.current
    val color = currentFactorColor(factor.outcome)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(color, CircleShape).clearAndSetSemantics { })
        Column(Modifier.weight(1f)) {
            Text(strings(factor.label))
            if (!showPoints) Text(strings(factor.detail), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(strings(factor.value), fontWeight = FontWeight.SemiBold, color = color)
            if (showPoints && factor.maximumPoints > 0) Text(strings("${factor.points}/${factor.maximumPoints} points"),
                style = MaterialTheme.typography.labelMedium, color = color)
        }
    }
}

/** The rating word with its exact score. Only explanations show the number. */
@Composable
internal fun RatingValue(rating: Rating?, score: Int?) {
    val strings = LocalUiStrings.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(rating?.let { strings.rating(it) } ?: localizedString(R.string.unavailable), Modifier.weight(1f),
            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            color = score?.let { currentRatingColor(it) } ?: MaterialTheme.colorScheme.onSurface)
        if (score != null) Surface(shape = RoundedCornerShape(999.dp), color = currentRatingContainerColor(score)) {
            Text("$score/100", Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                color = currentRatingOnContainerColor(score))
        }
    }
}

internal fun timeRange(start: LocalTime, end: LocalTime) = "${start.format(CLOCK)}–${end.format(CLOCK)}"
/** Severe warnings read in the error colour; the icon marks the rest without borrowing a rating colour. */
@Composable
internal fun WarningLine(text: String, warning: ForecastWarning) {
    val severe = warning.priority >= 3
    val description = localizedString(R.string.warning_description, text)
    Row(Modifier.semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(painterResource(R.drawable.ic_warning), contentDescription = null, Modifier.size(16.dp),
            tint = if (severe) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium,
            color = if (severe) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
    }
}
// A clearly ordered ramp, red to deep green, so neighbouring ratings never read as the same colour.
internal fun ratingColor(score: Int, darkTheme: Boolean = false) = when {
    score >= 90 -> if (darkTheme) Color(0xFF8EE6AE) else Color(0xFF17693A)
    score >= 60 -> if (darkTheme) Color(0xFFC4E68A) else Color(0xFF365F10)
    score >= 40 -> if (darkTheme) Color(0xFFFFD86B) else Color(0xFF6E5200)
    score >= 20 -> if (darkTheme) Color(0xFFFFBE8A) else Color(0xFF8F4608)
    else -> if (darkTheme) Color(0xFFFFB4A9) else Color(0xFF8E2A1E)
}

internal fun ratingContainerColor(score: Int, darkTheme: Boolean = false) = when {
    score >= 90 -> if (darkTheme) Color(0xFF1E7A45) else Color(0xFF1F7A43)
    score >= 60 -> if (darkTheme) Color(0xFF355420) else Color(0xFFCDEBB5)
    score >= 40 -> if (darkTheme) Color(0xFF5A4700) else Color(0xFFFFE9A3)
    score >= 20 -> if (darkTheme) Color(0xFF66380F) else Color(0xFFFFCFA3)
    else -> if (darkTheme) Color(0xFF6E2A24) else Color(0xFFF7C1B9)
}

/** Text drawn on a [ratingContainerColor] fill: Excellent's fill is dark enough to need light text. */
internal fun ratingOnContainerColor(score: Int, darkTheme: Boolean = false) =
    if (score >= 90) (if (darkTheme) Color(0xFFE6FFEC) else Color.White) else ratingColor(score, darkTheme)

internal fun factorColor(outcome: FactorOutcome, darkTheme: Boolean = false) = when (outcome) {
    FactorOutcome.POSITIVE -> if (darkTheme) Color(0xFF75D8C8) else Color(0xFF087A63)
    FactorOutcome.MIXED -> if (darkTheme) Color(0xFFFFCC65) else Color(0xFF8A6500)
    FactorOutcome.NEGATIVE -> if (darkTheme) Color(0xFFFFB4A9) else Color(0xFFA34235)
}

@Composable
internal fun currentRatingColor(score: Int) = ratingColor(score, isSystemInDarkTheme())

@Composable
internal fun currentRatingOnContainerColor(score: Int) = ratingOnContainerColor(score, isSystemInDarkTheme())

@Composable
internal fun currentRatingContainerColor(score: Int) = ratingContainerColor(score, isSystemInDarkTheme())

@Composable
internal fun currentFactorColor(outcome: FactorOutcome) = factorColor(outcome, isSystemInDarkTheme())
