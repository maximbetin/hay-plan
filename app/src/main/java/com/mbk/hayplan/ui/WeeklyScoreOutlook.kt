package com.mbk.hayplan.ui

import com.mbk.hayplan.domain.ActivityOutlook
import com.mbk.hayplan.domain.ActivityType
import com.mbk.hayplan.domain.DayPlanner
import com.mbk.hayplan.domain.HourlyConditions
import com.mbk.hayplan.domain.primaryWarning
import com.mbk.hayplan.domain.primaryWarningPeriod
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

data class DatedOutlook(val date: LocalDate, val outlook: ActivityOutlook)

/** Today through day 6: the long-range days after them are too uncertain to compare at a glance. */
internal fun sevenDayDates(dates: List<LocalDate>, now: LocalDateTime): List<LocalDate> = dates.asSequence()
    .filterNot { it.isBefore(now.toLocalDate()) }
    .takeWhile { !isLongRangeOutlook(it, now.toLocalDate()) }
    .take(7)
    .toList()

internal fun sevenDayOutlook(
    hours: List<HourlyConditions>,
    dates: List<LocalDate>,
    now: LocalDateTime,
    activity: ActivityType,
): List<DatedOutlook> = sevenDayDates(dates, now).map { DatedOutlook(it, DayPlanner.forDate(hours, it, now, activity)) }

internal fun compactDate(date: LocalDate, language: AppLanguage): String {
    val locale = if (language == AppLanguage.SPANISH) Locale.forLanguageTag("es-ES") else Locale.ENGLISH
    val weekday = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).removeSuffix(".")
    return "$weekday ${date.dayOfMonth}"
}

/** Only warnings that would change the plan get a marker; lesser ones already lower the bar. */
internal fun ActivityOutlook.severeGraphWarning() =
    (primaryWarningPeriod(warningPeriods)?.warning ?: day?.warnings?.let(::primaryWarning))
        ?.takeIf { it.priority >= 3 }
