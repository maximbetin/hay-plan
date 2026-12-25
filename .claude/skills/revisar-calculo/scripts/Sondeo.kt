package com.mbk.hayplan

import com.mbk.hayplan.data.*
import com.mbk.hayplan.domain.*
import com.mbk.hayplan.ui.*
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.File
import java.time.Duration
import java.time.LocalDate

/** Not part of the project: compiled only by the revisar-calculo skill. */
class Sondeo {
    private val out = File(requireNotNull(System.getenv("HAYPLAN_OUT")))
    private val strings = UiStrings(AppLanguage.SPANISH)
    private val failures = linkedMapOf<String, LinkedHashSet<String>>()
    private val doubts = linkedMapOf<String, LinkedHashSet<String>>()
    private val summary = StringBuilder()
    private var days = 0
    private var moments = 0

    private fun check(into: MutableMap<String, LinkedHashSet<String>>, name: String, found: Boolean, detail: () -> String) {
        val examples = into.getOrPut(name) { linkedSetOf() }
        if (found) examples += detail()
    }

    @Test fun probe() {
        val data = runBlocking { ForecastRepository(OpenMeteoClient(ForecastCache(File(out, "cache")))).load() }
        for (area in PlaceArea.entries) for (activity in ActivityType.entries) {
            val today = LocalDate.now(area.zone)
            val base = HayPlanUiState(data, area = area, activity = activity, isLoading = false)
            wholeDays(base.atTime(today.atStartOfDay(area.zone).toInstant()).planned())
            // Every half hour of today, as if the app were opened then.
            for (half in 12..44) nowAndList(base.atTime(today.atTime(half / 2, half % 2 * 30).atZone(area.zone).toInstant()).planned())
        }
        val report = buildString {
            append("Revisados $days días de lugar y $moments momentos de hoy con \"Ahora\"\n\n== FALLOS (deberían ser 0)\n"); list(failures)
            append("\n== A REVISAR (pueden ser correctos)\n"); list(doubts)
            append("\n== RESUMEN (nota, mejores horas, aviso)\n").append(summary)
        }
        File(out, "informe.txt").writeText(report)
    }

    private fun StringBuilder.list(checks: Map<String, Set<String>>) = checks.forEach { (name, examples) ->
        append("${examples.size.toString().padStart(4)}  $name\n")
        examples.take(4).forEach { append("        · $it\n") }
    }

    private fun wholeDays(state: HayPlanUiState) = state.dates.forEach { date ->
        val outlooks = state.outlooksOn(date)
        val ranked = state.rankedPlaces(date)
        ranked.forEach { place ->
            days++
            val outlook = outlooks.getValue(place.location.id)
            val forecast = place.forActivity(state.activity)
            val where = "${place.location.name}, ${strings.activity(state.activity)}, $date"
            val day = outlook.day
            val window = outlook.bestWindow
            val warning = glanceWarning(outlook)?.warning
            check(failures, "Mejores horas peores que el día", day != null && window != null && window.score < day.score) {
                "$where: día ${day!!.score}, ${hourRange(window!!.start, window.end)} ${window.score}" }
            check(failures, "Día bueno sin mejores horas",
                day != null && day.rating >= Rating.GOOD && outlook.hourly.size >= 3 && bestHours(outlook) == null) {
                "$where: día ${day!!.score}, franja ${window?.score}" }
            check(failures, "Horas fuera de la luz del día", outlook.sunset != null &&
                outlook.hourly.any { it.end.isAfter(outlook.sunset) }) { where }
            check(doubts, "Sin nota del día", day == null) { "$where: ${strings.dayUnavailable(outlook.dayUnavailableReason)}" }
            check(doubts, "Datos con incidencias", forecast.errors.isNotEmpty()) { "$where: ${forecast.errors.joinToString()}" }
            check(doubts, "Aviso grave en un día muy bueno", day != null && day.rating >= Rating.VERY_GOOD &&
                warning != null && warning.priority >= 3) { "$where: ${day!!.score}, ${strings(warning!!)}" }
            val sky = weatherGlance(outlook.hourly, forecast.hours)?.sky
            check(doubts, "Sol en el icono con aviso de lluvia, niebla o poca visibilidad", sky == Sky.SUN && warning in WET_OR_HAZY) {
                "$where: ${strings(warning!!)}, visibilidad mínima ${lowestVisibility(outlook, forecast)}" }
        }
        val tied = ranked.mapNotNull { outlooks.getValue(it.location.id).day?.score }.groupingBy { it }.eachCount().maxByOrNull { it.value }
        check(doubts, "Más de la mitad de los lugares con la misma nota", ranked.size >= 5 && tied != null && tied.value * 2 > ranked.size) {
            "${state.area}, ${strings.activity(state.activity)}, $date: ${tied!!.value} de ${ranked.size} con ${tied.key}" }
        summary.append("${state.area} ${strings.activity(state.activity)} $date: ")
        summary.append(ranked.take(3).joinToString(" | ") { place ->
            val outlook = outlooks.getValue(place.location.id)
            listOfNotNull(place.location.name, outlook.day?.score, bestHours(outlook), glanceWarning(outlook)?.let { strings(it.warning) })
                .joinToString(" ")
        }).append("\n")
    }

    private fun nowAndList(state: HayPlanUiState) {
        val today = state.now.toLocalDate()
        if (today !in state.dates) return
        val outlooks = state.outlooksOn(today)
        state.rankedPlaces(today).forEach { place ->
            val outlook = outlooks.getValue(place.location.id)
            // Tenerife follows its own clock inside the Spain area.
            val now = java.time.LocalDateTime.ofInstant(state.nowInstant, place.location.zone)
            val time = now.toLocalTime()
            val where = "${place.location.name}, ${strings.activity(state.activity)}, hoy a las $time"
            val advice = nowAdvice(outlook, now)
            if (advice != null) moments++
            val window = outlook.bestWindow?.takeIf { it.rating >= Rating.GOOD }
            check(failures, "Queda más de una hora de luz y no hay horas", outlook.sunset != null && outlook.hourly.isEmpty() &&
                Duration.between(now, outlook.sunset).toMinutes() > 60) { where }
            check(failures, "Horas ya pasadas", outlook.hourly.any { !it.end.isAfter(now) }) { where }
            check(failures, "\"Ahora\" manda esperar más que la lista", advice != null && !advice.worthIt && window != null &&
                window.start.isAfter(time) && (advice.changesAt == null || advice.changesAt!!.toLocalTime().isAfter(window.start))) {
                "$where: ahora ${advice!!.changesAt?.toLocalTime()}, lista ${window!!.start}" }
            check(doubts, "\"Ahora\" dice que sí y la lista no da horas", advice != null && advice.worthIt && bestHours(outlook) == null) {
                "$where: hora ${advice!!.rating}, día ${outlook.day?.score}" }
        }
    }

    private fun lowestVisibility(outlook: ActivityOutlook, data: ActivityForecastData): String {
        val times = outlook.hourly.mapTo(HashSet()) { it.time }
        return data.hours.filter { it.time in times }.minByOrNull { it.visibilityM ?: Double.MAX_VALUE }
            ?.let { "${it.visibilityM?.toInt()} m a las ${it.time.toLocalTime()}" } ?: "?"
    }

    private companion object {
        val WET_OR_HAZY = ForecastWarning.entries.filter { warning ->
            listOf("rain", "snow", "fog", "visibility", "thunder").any { it in warning.message.lowercase() } }.toSet()
    }
}
