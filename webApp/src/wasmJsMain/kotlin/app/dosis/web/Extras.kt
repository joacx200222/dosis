package app.dosis.web

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.dosis.core.demo.DemoData
import app.dosis.core.export.JournalReport
import kotlinx.datetime.LocalDate
import app.dosis.core.time.parseNumericDate
import app.dosis.core.time.numericDate
import app.dosis.core.interactions.InteractionEngine
import app.dosis.core.journal.Journal
import app.dosis.core.journal.JournalState
import app.dosis.core.model.InkColor
import app.dosis.core.model.Medicine
import app.dosis.core.model.PillAppearance
import app.dosis.core.model.PillShape
import app.dosis.core.time.nowLocal
import app.dosis.core.ui.DosisPalette
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.minus

private val Blue = Color(DosisPalette.Blue)
private val Pink = Color(DosisPalette.Pink)
private val Yellow = Color(DosisPalette.Yellow)
private val Muted = Color(DosisPalette.InkMuted)
private val Subtle = Color(DosisPalette.PaperSubtle)

/** Same pill drawing as the phone. */
@Composable
fun WebPill(appearance: PillAppearance, height: Dp = 24.dp, modifier: Modifier = Modifier) {
    val primary = Color(DosisPalette.ink(appearance.primary))
    val secondary = Color(DosisPalette.ink(appearance.secondary ?: appearance.primary))
    val width = when (appearance.shape) {
        PillShape.CAPSULE -> height * 2
        PillShape.OVAL -> height * 1.8f
        else -> height
    }
    Canvas(modifier.size(width, height)) { drawPill(
        appearance.shape, primary, secondary,
        DosisPalette.outlined(appearance.primary), DosisPalette.outlined(appearance.secondary ?: appearance.primary),
    ) }
}

private fun DrawScope.drawPill(shape: PillShape, primary: Color, secondary: Color, primaryOutlined: Boolean, secondaryOutlined: Boolean) {
    val r = size.height / 2
    val line = Color(DosisPalette.Blue)
    val sw = 2f * density
    val half = sw / 2
    val score = if (primaryOutlined) line else Color.White.copy(alpha = 0.9f)

    // A white pill gets a blue outline drawn just inside its edge.
    fun body(color: Color, topLeft: Offset, sz: Size, radius: Float, outlined: Boolean) {
        drawRoundRect(color, topLeft, sz, CornerRadius(radius))
        if (outlined) {
            drawRoundRect(
                line, topLeft + Offset(half, half), Size(sz.width - sw, sz.height - sw),
                CornerRadius((radius - half).coerceAtLeast(0f)), style = Stroke(sw),
            )
        }
    }

    when (shape) {
        PillShape.CAPSULE -> {
            clipRect(right = size.width / 2) { body(primary, Offset.Zero, size, r, primaryOutlined) }
            clipRect(left = size.width / 2) { body(secondary, Offset.Zero, size, r, secondaryOutlined) }
        }
        PillShape.OVAL -> {
            body(primary, Offset.Zero, size, r, primaryOutlined)
            drawLine(score, Offset(size.width * 0.3f, r), Offset(size.width * 0.7f, r), strokeWidth = 1.5f * density)
        }
        PillShape.LIQUID, PillShape.DROPS ->
            body(primary, Offset(size.width * 0.2f, 0f), Size(size.width * 0.6f, size.height), r * 0.5f, primaryOutlined)
        PillShape.INJECTION ->
            body(primary, Offset(size.width * 0.35f, 0f), Size(size.width * 0.3f, size.height), r * 0.3f, primaryOutlined)
        PillShape.ROUND -> {
            drawCircle(primary)
            if (primaryOutlined) drawCircle(line, radius = r - half, style = Stroke(sw))
            drawLine(score, Offset(size.width * 0.3f, size.height * 0.7f), Offset(size.width * 0.7f, size.height * 0.3f), strokeWidth = 1.5f * density)
        }
    }
}

private val PillShape.label: String
    get() = when (this) {
        PillShape.ROUND -> "Redonda"; PillShape.OVAL -> "Ovalada"; PillShape.CAPSULE -> "Cápsula"
        PillShape.LIQUID -> "Líquido"; PillShape.INJECTION -> "Inyección"; PillShape.DROPS -> "Gotas"
    }

private val InkColor.label: String
    get() = when (this) {
        InkColor.PINK -> "Rosa"; InkColor.BLUE -> "Azul"; InkColor.YELLOW -> "Amarillo"
        InkColor.BLACK -> "Negro"; InkColor.GRAY -> "Gris"; InkColor.WHITE -> "Blanca"
    }

@Composable
internal fun Chip(text: String, selected: Boolean, color: Color = Pink, onClick: () -> Unit) {
    Text(
        text,
        color = if (selected && color != Yellow) Color.White else Color.Black,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        modifier = Modifier
            .background(if (selected) color else Color.Transparent, RoundedCornerShape(50))
            .border(1.dp, if (selected) color else Blue, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(text.uppercase(), color = Blue, fontSize = 11.sp, letterSpacing = 1.5.sp, modifier = Modifier.padding(top = 24.dp, bottom = 8.dp))
}

/** Shape and riso inks for a medicine (two inks for a capsule). */
@Composable
fun AppearanceDialog(medicine: Medicine, onSave: (PillAppearance) -> Unit, onClose: () -> Unit) {
    var shape by remember { mutableStateOf(medicine.appearance.shape) }
    var primary by remember { mutableStateOf(medicine.appearance.primary) }
    var secondary by remember { mutableStateOf(medicine.appearance.secondary ?: InkColor.YELLOW) }
    val preview = PillAppearance(shape, primary, if (shape == PillShape.CAPSULE) secondary else null)

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(0.92f).widthIn(max = 560.dp).background(Color.White, RoundedCornerShape(24.dp)).padding(32.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text("Apariencia", fontSize = 30.sp, fontWeight = FontWeight.Black)
            Text(medicine.displayName, color = Muted)
            Box(
                Modifier.fillMaxWidth().padding(vertical = 20.dp).background(Subtle, RoundedCornerShape(20.dp)).padding(28.dp),
                contentAlignment = Alignment.Center,
            ) { WebPill(preview, height = 56.dp) }
            SectionTitle("Forma")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillShape.entries.forEach { s -> Chip(s.label, shape == s) { shape = s } }
            }
            SectionTitle(if (shape == PillShape.CAPSULE) "Color · primera mitad" else "Color")
            Swatches(primary) { primary = it }
            if (shape == PillShape.CAPSULE) {
                SectionTitle("Color · segunda mitad")
                Swatches(secondary) { secondary = it }
            }
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onClose) { Text("Cancelar") }
                Button(onClick = { onSave(preview) }, colors = ButtonDefaults.buttonColors(containerColor = Pink)) { Text("Guardar") }
            }
        }
    }
}

@Composable
private fun Swatches(selected: InkColor, onPick: (InkColor) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        InkColor.choices.forEach { ink ->
            val on = ink == selected
            Box(
                Modifier.size(40.dp)
                    .border(if (on) 3.dp else 0.dp, if (on) Color.Black else Color.Transparent, CircleShape)
                    .padding(5.dp)
                    .background(Color(DosisPalette.ink(ink)), CircleShape)
                    .then(if (DosisPalette.outlined(ink)) Modifier.border(2.dp, Blue, CircleShape) else Modifier)
                    .clickable { onPick(ink) }
                    .semantics { contentDescription = ink.label + if (on) " (elegido)" else "" },
            )
        }
    }
}

/** First visit in this browser: start empty or look around with the example journal. */
@Composable
fun WelcomeWeb(journal: Journal, engine: InteractionEngine) {
    var name by remember { mutableStateOf("") }
    Box(Modifier.fillMaxSize().background(Color.White).verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 620.dp).padding(horizontal = 24.dp, vertical = 56.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                WebPill(PillAppearance(PillShape.CAPSULE, InkColor.PINK, InkColor.YELLOW), 22.dp)
                WebPill(PillAppearance(PillShape.ROUND, InkColor.BLUE), 22.dp)
                WebPill(PillAppearance(PillShape.OVAL, InkColor.YELLOW), 22.dp)
            }
            Spacer(Modifier.height(28.dp))
            Text("dosis", color = Blue, fontSize = 56.sp, fontWeight = FontWeight.Black)
            Text("Tu diario de medicinas.", fontSize = 26.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(20.dp))
            Text(
                "Registra lo que tomas y, al registrarlo, mira cómo se combina con tu botiquín y, siempre, " +
                    "con el alcohol, el tabaco, las drogas, algunas comidas y los suplementos.",
                fontSize = 16.sp,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "dosis no reemplaza a un médico ni a un farmacéutico. Los avisos son una referencia general y pueden estar " +
                    "incompletos; sin datos no significa seguro. Lo que registres aquí se guarda solo en este navegador.",
                color = Muted,
                fontSize = 13.sp,
            )
            SectionTitle("¿Cómo te llamamos? (opcional)")
            OutlinedTextField(name, { name = it }, placeholder = { Text("Tu nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { journal.updateSettings { it.copy(name = name.trim().ifEmpty { null }, onboarded = true) } },
                    colors = ButtonDefaults.buttonColors(containerColor = Pink),
                ) { Text("Empezar") }
                OutlinedButton(onClick = {
                    journal.reset(DemoData.journal(engine).state.value)
                    journal.updateSettings { it.copy(name = name.trim().ifEmpty { null }, onboarded = true) }
                }) { Text("Ver con datos de ejemplo") }
            }
        }
    }
}

private enum class Period(val label: String, val days: Int?) { MONTH("30 días", 30), QUARTER("3 meses", 90), ALL("Todo", null), RANGE("Elegir fechas", null) }

@Composable
fun AjustesWeb(journal: Journal, engine: InteractionEngine, state: JournalState) {
    var name by remember { mutableStateOf(state.settings.name.orEmpty()) }
    var period by remember { mutableStateOf(Period.MONTH) }
    var confirm by remember { mutableStateOf<String?>(null) }
    var printFailed by remember { mutableStateOf(false) }
    var fromText by remember { mutableStateOf(nowLocal().date.minus(DatePeriod(days = 29)).numericDate()) }
    var toText by remember { mutableStateOf(nowLocal().date.numericDate()) }
    var includeNotes by remember { mutableStateOf(true) }
    var preview by remember { mutableStateOf<JournalReport?>(null) }
    val data by journal.interactionData.collectAsState()

    Column(Modifier.widthIn(max = 640.dp)) {
        Text("Ajustes.", fontSize = 44.sp, fontWeight = FontWeight.Black)

        SectionTitle("Tu nombre")
        OutlinedTextField(
            name,
            {
                name = it
                journal.updateSettings { s -> s.copy(name = it.trim().ifEmpty { null }) }
            },
            placeholder = { Text("Opcional, para saludarte") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        SectionTitle("Exportar PDF")
        Text(
            "Un resumen para tu médico o farmacéutico. Se abre el diálogo de impresión: elige \"Guardar como PDF\".",
            color = Muted, fontSize = 13.sp,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Period.entries.forEach { p -> Chip(p.label, period == p, Yellow) { period = p } }
        }
        if (period == Period.RANGE) {
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                WebField("Desde", fromText, { fromText = it }, Modifier.weight(1f), "01/11/2026")
                WebField("Hasta", toText, { toText = it }, Modifier.weight(1f), "30/11/2026")
            }
        }
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip("Incluir mis notas", includeNotes) { includeNotes = !includeNotes }
        }
        val now = nowLocal()
        val range: Pair<LocalDate, LocalDate>? = if (period == Period.RANGE) {
            val f = parseNumericDate(fromText)
            val t = parseNumericDate(toText)
            if (f != null && t != null && f <= t) f to minOf(t, now.date) else null
        } else {
            (period.days?.let { now.date.minus(DatePeriod(days = it - 1)) } ?: state.doses.minOfOrNull { it.at.date } ?: now.date) to now.date
        }
        if (range == null) Text("Revisa las fechas: día/mes/año, y que Desde sea antes que Hasta.", color = Pink, fontSize = 13.sp)
        Button(
            onClick = { range?.let { (f, t) -> preview = JournalReport.build(journal, f, t, now, includeNotes) } },
            enabled = range != null,
            colors = ButtonDefaults.buttonColors(containerColor = Pink),
            modifier = Modifier.padding(top = 12.dp),
        ) { Text("Ver vista previa") }
        preview?.let { r ->
            WebModal({ preview = null }) {
                Text("VISTA PREVIA", color = Blue, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Text(r.title, fontSize = 26.sp, fontWeight = FontWeight.Black, color = Blue, modifier = Modifier.padding(top = 8.dp))
                Text(r.subtitle, color = Muted, fontSize = 13.sp)
                r.sections.forEach { sec ->
                    Text(sec.title.uppercase(), color = Blue, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                    if (sec.rows.isEmpty()) Text(sec.empty, color = Muted, fontSize = 13.sp)
                    Row { sec.header.forEachIndexed { i, h -> Text(h, Modifier.weight(sec.widths[i]).padding(end = 8.dp), fontWeight = FontWeight.Bold, fontSize = 12.sp) } }
                    sec.rows.take(6).forEach { row ->
                        Row { row.forEachIndexed { i, c -> Text(c, Modifier.weight(sec.widths[i]).padding(end = 8.dp, top = 2.dp), fontSize = 12.sp, maxLines = 2) } }
                    }
                    if (sec.rows.size > 6) Text("… y ${sec.rows.size - 6} filas más", color = Muted, fontSize = 12.sp)
                }
                Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { printFailed = !printHtml(r.toHtml()); preview = null },
                        colors = ButtonDefaults.buttonColors(containerColor = Pink),
                    ) { Text("Guardar PDF") }
                    OutlinedButton(onClick = { preview = null }) { Text("Cancelar") }
                }
            }
        }
        if (printFailed) Text("El navegador no dejó abrir la impresión.", color = Pink, fontSize = 13.sp)

        SectionTitle("Nube")
        Text(
            "La copia cifrada en la nube llega pronto: unirá esta web con tu teléfono. Tu clave secreta cifrará todo antes de salir del equipo, y si la olvidas, podrás recuperarla con tu código de recuperación.",
            color = Muted, fontSize = 13.sp,
        )

        SectionTitle("Bloqueo")
        WebLockSettings()

        SectionTitle("Tus datos")
        Text(
            "Se guardan solo en este navegador (IndexedDB). Si borras los datos del sitio, se pierden.",
            color = Muted, fontSize = 13.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 10.dp)) {
            OutlinedButton(onClick = { confirm = "demo" }) { Text("Cargar datos de ejemplo") }
            TextButton(onClick = { confirm = "erase" }) { Text("Borrar todo", color = Pink) }
        }

        SectionTitle("Datos de interacciones")
        Text(data?.builtOn?.takeIf { it.isNotBlank() }?.let { "Generados el $it." } ?: "Cargando…")
        Text(
            "DDInter 2.0 (CC BY-NC-SA 4.0), fichas técnicas de la FDA (openFDA), TripSit, CIMA (AEMPS), INVIMA, RxNorm y tablas propias.",
            color = Muted, fontSize = 13.sp,
        )
    }

    confirm?.let { what ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (what == "erase") "¿Borrar todo?" else "¿Cargar el ejemplo?") },
            text = {
                Text(
                    if (what == "erase") "Se borran tus medicinas y tomas de este navegador. No se puede deshacer."
                    else "Tus medicinas y tomas de este navegador se reemplazan por el diario de ejemplo.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val keep = state.settings
                        journal.reset(if (what == "erase") JournalState(settings = keep) else DemoData.journal(engine).state.value.copy(settings = keep))
                        confirm = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Pink),
                ) { Text(if (what == "erase") "Borrar" else "Reemplazar") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancelar") } },
            containerColor = Color.White,
        )
    }
}
