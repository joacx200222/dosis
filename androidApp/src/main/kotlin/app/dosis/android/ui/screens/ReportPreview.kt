package app.dosis.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.dosis.android.ui.components.PrimaryButton
import app.dosis.android.ui.theme.Ink
import app.dosis.core.export.JournalReport

/** What goes in the PDF, before saving it: every section, the first rows of each table. */
@Composable
fun ReportPreview(report: JournalReport, onSave: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Ink.Paper).padding(20.dp)) {
            Text("Vista previa", style = MaterialTheme.typography.labelSmall, color = Ink.Blue)
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp)
                    .border(1.dp, Ink.PaperSubtle, RoundedCornerShape(12.dp)).padding(16.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(report.title, style = MaterialTheme.typography.headlineMedium, color = Ink.Blue)
                Text(report.subtitle, style = MaterialTheme.typography.bodySmall, color = Ink.Muted)
                report.sections.forEach { s ->
                    Text(
                        s.title.uppercase(), style = MaterialTheme.typography.labelSmall, color = Ink.Blue,
                        modifier = Modifier.padding(top = 18.dp, bottom = 6.dp),
                    )
                    if (s.rows.isEmpty()) {
                        Text(s.empty, style = MaterialTheme.typography.bodySmall, color = Ink.Muted)
                    } else {
                        Column(Modifier.horizontalScroll(rememberScrollState())) {
                            val cell = { w: Float -> Modifier.width((w * 110).dp).padding(end = 8.dp, top = 4.dp, bottom = 4.dp) }
                            Row { s.header.forEachIndexed { i, h -> Text(h, cell(s.widths[i]), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall) } }
                            s.rows.take(PREVIEW_ROWS).forEach { r ->
                                Row { r.forEachIndexed { i, c -> Text(c, cell(s.widths[i]), style = MaterialTheme.typography.bodySmall, maxLines = 2) } }
                            }
                        }
                        if (s.rows.size > PREVIEW_ROWS) {
                            Text("… y ${s.rows.size - PREVIEW_ROWS} filas más", style = MaterialTheme.typography.bodySmall, color = Ink.Muted)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(report.footer, style = MaterialTheme.typography.bodySmall, color = Ink.Muted)
            }
            Row {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(54.dp)) { Text("Cancelar") }
                Spacer(Modifier.width(12.dp))
                PrimaryButton("Guardar PDF", onClick = onSave, modifier = Modifier.weight(2f))
            }
        }
    }
}

private const val PREVIEW_ROWS = 6
