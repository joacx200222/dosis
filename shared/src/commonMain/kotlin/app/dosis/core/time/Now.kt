package app.dosis.core.time

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
fun nowLocal(): LocalDateTime = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())

@OptIn(ExperimentalTime::class)
fun epochMillis(): Long = Clock.System.now().toEpochMilliseconds()

/** "8 nov 2026" */
fun kotlinx.datetime.LocalDate.shortSpanishDate(): String = "$day ${months[month.ordinal].take(3)} $year"

/** "08/11/2026" */
fun kotlinx.datetime.LocalDate.numericDate(): String =
    "${day.toString().padStart(2, '0')}/${month.ordinal.plus(1).toString().padStart(2, '0')}/$year"

private val weekdays = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")
private val months = listOf(
    "enero", "febrero", "marzo", "abril", "mayo", "junio",
    "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
)

/** "Domingo 8 de noviembre de 2026" */
fun LocalDateTime.longSpanishDate(): String =
    "${weekdays[date.dayOfWeek.ordinal]} ${date.day} de ${months[date.month.ordinal]} de ${date.year}"

fun monthName(monthIndex0: Int): String = months[monthIndex0].replaceFirstChar { it.uppercase() }

/** "08:10" */
fun LocalDateTime.hhmm(): String = "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"

/** "Hoy, 8 nov", "Ayer, 7 nov" or "5 nov 2026", for the day field of "Corregir toma". */
fun kotlinx.datetime.LocalDate.dayLabel(today: kotlinx.datetime.LocalDate): String {
    val short = "$day ${months[month.ordinal].take(3)}"
    return when (toEpochDays() - today.toEpochDays()) {
        0L -> "Hoy, $short"
        -1L -> "Ayer, $short"
        else -> "$short $year"
    }
}

/** "13:30" → 13:30; null if it isn't a valid time. */
fun parseHhmm(text: String): kotlinx.datetime.LocalTime? {
    val m = Regex("""^\s*(\d{1,2})[:.h](\d{2})\s*$""").find(text) ?: return null
    val h = m.groupValues[1].toInt()
    val min = m.groupValues[2].toInt()
    return if (h in 0..23 && min in 0..59) kotlinx.datetime.LocalTime(h, min) else null
}

/** "08/11/2026" or "8/11/26" → the date; null if it is not a real day. */
fun parseNumericDate(text: String): kotlinx.datetime.LocalDate? {
    val parts = text.trim().split('/', '-', '.')
    if (parts.size != 3) return null
    val d = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    val y = parts[2].toIntOrNull()?.let { if (it < 100) 2000 + it else it } ?: return null
    return runCatching { kotlinx.datetime.LocalDate(y, m, d) }.getOrNull()
}
