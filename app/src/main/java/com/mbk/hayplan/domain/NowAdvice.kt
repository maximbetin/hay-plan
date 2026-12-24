package com.mbk.hayplan.domain

import java.time.Duration
import java.time.LocalDateTime

/** Whether going out right now is worth it, and when that changes before dark. */
data class NowAdvice(
    val hour: HourlyAssessment,
    val rating: Rating,
    /** When a good hour turns bad, or when waiting pays off; null when no such change is known today. */
    val changesAt: LocalDateTime?,
    val sunset: LocalDateTime?,
    val lightLeft: Duration?,
) {
    val worthIt: Boolean get() = rating >= Rating.GOOD
}

/** Null before the first usable hour, after the last one, or when the current hour has no rating. */
fun nowAdvice(outlook: ActivityOutlook, now: LocalDateTime): NowAdvice? {
    val hour = outlook.hourly.firstOrNull()
        ?.takeUnless { it.time.isAfter(now.plusMinutes(MINIMUM_LIGHT_MINUTES)) } ?: return null
    val rating = ratingFor((hour.evaluation ?: return null).score)
    val worthIt = rating >= Rating.GOOD
    // An unrated hour ends what can honestly be said about the rest of the day.
    val change = outlook.hourly.asSequence().drop(1)
        .map { later -> later.time to later.evaluation?.score }
        .takeWhile { (_, score) -> score != null }
        .firstOrNull { (_, score) -> (ratingFor(requireNotNull(score)) >= Rating.GOOD) != worthIt }
    // Waiting for the recommended hours counts too, so this never contradicts them.
    val window = outlook.bestWindow?.takeIf { !worthIt && it.rating >= Rating.GOOD }
        ?.let { hour.time.toLocalDate().atTime(it.start) }?.takeIf { it.isAfter(hour.time) }
    return NowAdvice(hour, rating, listOfNotNull(change?.first, window).minOrNull(), outlook.sunset,
        outlook.sunset?.let { Duration.between(now, it) }?.takeUnless { it.isNegative })
}
