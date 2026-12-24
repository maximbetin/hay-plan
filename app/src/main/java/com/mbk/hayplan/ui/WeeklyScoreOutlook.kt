package com.mbk.hayplan.ui

import com.mbk.hayplan.domain.ActivityOutlook
import com.mbk.hayplan.domain.primaryWarning
import com.mbk.hayplan.domain.primaryWarningPeriod
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

data class DatedOutlook(val date: LocalDate, val outlook: ActivityOutlook)

/** Today through day 6: later days are too uncertain to plan with. */
internal fun sevenDayDates(dates: List<LocalDate>, now: LocalDateTime): List<LocalDate> = dates.asSequence()
    .filter { it in now.toLocalDate()..now.toLocalDate().plusDays(6) }
    .toList()

internal fun compactDate(date: LocalDate, language: AppLanguage): String {
    val locale = if (language == AppLanguage.SPANISH) Locale.forLanguageTag("es-ES") else Locale.ENGLISH
    val weekday = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).removeSuffix(".")
    return "$weekday ${date.dayOfMonth}"
}

/** Only warnings that would change the plan get a marker; lesser ones already lower the rating. */
internal fun ActivityOutlook.severeGraphWarning() =
    (primaryWarningPeriod(warningPeriods)?.warning ?: day?.warnings?.let(::primaryWarning))
        ?.takeIf { it.priority >= 3 }
