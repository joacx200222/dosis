package app.dosis.core.export

import app.dosis.core.journal.Journal
import app.dosis.core.model.DoseStatus
import app.dosis.core.model.Medicine
import app.dosis.core.schedule.ReminderPlanner
import app.dosis.core.schedule.ScheduleText
import app.dosis.core.time.hhmm
import app.dosis.core.time.numericDate
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime

/** A table in the report. [widths] are relative column widths for layouts that need them. */
data class ReportSection(
    val title: String,
    val header: List<String>,
    val rows: List<List<String>>,
    val widths: List<Float>,
    /** Shown instead of the table when [rows] is empty. */
    val empty: String,
    val note: String? = null,
)

/**
 * "Exportar PDF": a summary to take to the doctor or pharmacist. Built once in the shared core;
 * Android draws it into a PDF and the web prints the HTML from [toHtml].
 */
data class JournalReport(
    val title: String,
    val subtitle: String,
    val sections: List<ReportSection>,
    val footer: String,
) {
    fun toHtml(): String = buildString {
        append("<!doctype html><html lang=\"es\"><head><meta charset=\"utf-8\"><title>")
        append(esc(title)).append("</title><style>")
        append(
            "body{font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;color:#111;margin:32px;}" +
                "h1{font-size:28px;margin:0 0 4px;font-weight:900;color:#0078BF;}" +
                ".sub{color:#6B6F76;margin-bottom:24px;}h2{font-size:15px;text-transform:uppercase;" +
                "letter-spacing:.08em;color:#0078BF;margin:28px 0 8px;}table{width:100%;border-collapse:collapse;" +
                "font-size:13px;}th{text-align:left;border-bottom:2px solid #111;padding:6px 8px 6px 0;}" +
                "td{border-bottom:1px solid #E3E5E8;padding:6px 8px 6px 0;vertical-align:top;}" +
                ".note,.empty{color:#6B6F76;font-size:12px;margin:6px 0;}footer{margin-top:32px;color:#6B6F76;" +
                "font-size:11px;}@media print{body{margin:12mm;}h2{break-after:avoid;}tr{break-inside:avoid;}}",
        )
        append("</style></head><body><h1>").append(esc(title)).append("</h1>")
        append("<div class=\"sub\">").append(esc(subtitle)).append("</div>")
        for (s in sections) {
            append("<h2>").append(esc(s.title)).append("</h2>")
            if (s.rows.isEmpty()) {
                append("<p class=\"empty\">").append(esc(s.empty)).append("</p>")
            } else {
                append("<table><thead><tr>")
                s.header.forEach { append("<th>").append(esc(it)).append("</th>") }
                append("</tr></thead><tbody>")
                s.rows.forEach { r ->
                    append("<tr>")
                    r.forEach { append("<td>").append(esc(it)).append("</td>") }
                    append("</tr>")
                }
                append("</tbody></table>")
            }
            s.note?.let { append("<p class=\"note\">").append(esc(it)).append("</p>") }
        }
        append("<footer>").append(esc(footer)).append("</footer></body></html>")
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    companion object {
        /**
         * Doses logged from [from] to [to] (inclusive), plus the cabinet as it is now.
         * [includeNotes] = false leaves the notes (mood, how it went) out of the dose log.
         */
        fun build(journal: Journal, from: LocalDate, to: LocalDate, now: LocalDateTime, includeNotes: Boolean = true): JournalReport {
            val state = journal.state.value
            val who = state.settings.name?.takeIf { it.isNotBlank() }
            val start = from.atTime(LocalTime(0, 0))
            val end = minOf(to.atTime(LocalTime(23, 59)), now)

            fun ingredients(m: Medicine) = journal.ingredientNames(m).joinToString(" + ").ifEmpty { "—" }

            val cabinet = ReportSection(
                title = "Botiquín",
                header = listOf("Medicina", "Principio activo", "Horario", "Quedan"),
                rows = state.cabinet.map { m ->
                    listOf(
                        m.displayName,
                        ingredients(m),
                        ScheduleText.summary(m.treatment) ?: "Sin horario",
                        state.stockOf(m)?.remaining?.toString() ?: "—",
                    )
                },
                widths = listOf(1.2f, 1.2f, 1.6f, 0.5f),
                empty = "No hay medicinas guardadas en el botiquín.",
            )

            // Planned vs. logged, for medicines with a fixed schedule.
            val adherenceRows = state.cabinet.filter { it.treatment != null }.mapNotNull { m ->
                val planned = ReminderPlanner.plannedBetween(m, start, end)
                if (planned.isEmpty()) return@mapNotNull null
                val handled = planned.count { ReminderPlanner.isHandled(state, m.id, it) }
                val inRange = state.doses.filter { it.medicineId == m.id && it.at in start..end }
                val taken = inRange.count { it.status == DoseStatus.TAKEN }
                val skipped = inRange.count { it.status == DoseStatus.SKIPPED }
                val pct = (taken.coerceAtMost(planned.size) * 100) / planned.size
                listOf(m.displayName, planned.size.toString(), taken.toString(), skipped.toString(),
                    (planned.size - handled).coerceAtLeast(0).toString(), "$pct %")
            }
            val adherence = ReportSection(
                title = "Cumplimiento",
                header = listOf("Medicina", "Programadas", "Tomadas", "Omitidas", "Sin registrar", "%"),
                rows = adherenceRows,
                widths = listOf(1.6f, 0.8f, 0.7f, 0.7f, 0.8f, 0.5f),
                empty = "Ninguna medicina tiene un horario fijo en este periodo.",
                note = "Programadas: tomas según el horario de cada recordatorio. Sin registrar: no se marcó ni tomada ni omitida.",
            )

            val log = ReportSection(
                title = if (includeNotes) "Registro de tomas" else "Registro de tomas (sin notas)",
                header = listOf("Fecha", "Hora", "Medicina", "Estado") + if (includeNotes) listOf("Nota") else emptyList(),
                rows = state.doses.filter { it.at in start..end }.sortedBy { it.at }.map { d ->
                    val m = state.medicines[d.medicineId]
                    val note = d.note?.let { n ->
                        listOfNotNull(
                            n.mood?.let { "Ánimo $it/5" },
                            n.chips.sorted().joinToString(", ").ifEmpty { null },
                            n.text?.takeIf { it.isNotBlank() },
                        ).joinToString(" · ")
                    }.orEmpty()
                    listOf(
                        d.at.date.numericDate(),
                        d.at.hhmm(),
                        (m?.displayName ?: "?") + (d.amount?.let { " ($it)" } ?: ""),
                        if (d.status == DoseStatus.TAKEN) "Tomada" else "Omitida",
                    ) + if (includeNotes) listOf(note) else emptyList()
                },
                widths = if (includeNotes) listOf(0.8f, 0.5f, 1.4f, 0.6f, 1.7f) else listOf(0.8f, 0.5f, 2.2f, 0.8f),
                empty = "No hay tomas registradas en este periodo.",
            )

            // Each cabinet pair once, worst first.
            val seen = HashSet<Set<String>>()
            val pairRows = state.cabinet.flatMap { m ->
                journal.preview(m).withCabinet.mapNotNull { w ->
                    if (!seen.add(setOf(m.id, w.other.id))) null
                    else Triple(w.interaction.severity, "${m.displayName} + ${w.other.displayName}", w)
                }
            }.sortedByDescending { it.first }.map { (sev, pair, w) ->
                listOf(pair, sev.label, w.interaction.description, w.interaction.source)
            }
            val interactions = ReportSection(
                title = "Interacciones dentro del botiquín",
                header = listOf("Combinación", "Gravedad", "Detalle", "Fuente"),
                rows = pairRows,
                widths = listOf(1.2f, 0.6f, 2.2f, 0.9f),
                empty = if (journal.interactionData.value == null) "Los datos de interacciones aún se estaban cargando."
                else "No se encontraron interacciones entre las medicinas del botiquín.",
                note = "Alcohol, drogas, comidas y suplementos se revisan en la app al registrar cada toma.",
            )

            val period = "${from.numericDate()} – ${to.numericDate()}"
            return JournalReport(
                title = if (who != null) "dosis · $who" else "dosis · Diario de medicinas",
                subtitle = "Periodo: $period · Generado el ${now.date.numericDate()} a las ${now.hhmm()}",
                sections = listOf(cabinet, adherence, log, interactions),
                footer = "dosis es un diario personal: no reemplaza a un médico ni a un farmacéutico. " +
                    "Los avisos de interacción son una referencia general y pueden estar incompletos." +
                    (journal.interactionData.value?.builtOn?.takeIf { it.isNotBlank() }?.let { " Datos del $it." } ?: ""),
            )
        }
    }
}
