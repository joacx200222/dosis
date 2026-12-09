@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package app.dosis.web

import androidx.compose.foundation.background
import kotlinx.datetime.LocalDateTime
import app.dosis.core.time.parseHhmm
import app.dosis.core.model.DoseNote
import kotlinx.coroutines.delay
import app.dosis.core.model.Dose
import androidx.compose.runtime.LaunchedEffect
import app.dosis.core.time.longSpanishDate
import app.dosis.core.model.PillShape
import app.dosis.core.model.PillAppearance
import app.dosis.core.model.InkColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.ComposeViewport
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.dosis.core.data.InteractionDataParser
import app.dosis.core.data.InteractionDataStore
import app.dosis.core.interactions.InteractionEngine
import app.dosis.core.interactions.InteractionReport
import app.dosis.core.interactions.Severity
import app.dosis.core.journal.Journal
import app.dosis.core.journal.JournalCodec
import app.dosis.core.journal.JournalState
import app.dosis.core.model.DoseStatus
import app.dosis.core.model.Medicine
import app.dosis.core.time.hhmm
import app.dosis.core.time.monthName
import app.dosis.core.time.nowLocal
import app.dosis.core.ui.DosisPalette
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.await
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.w3c.fetch.Response
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

private val Blue = Color(DosisPalette.Blue)
private val Pink = Color(DosisPalette.Pink)
private val Muted = Color(DosisPalette.InkMuted)
private val Subtle = Color(DosisPalette.PaperSubtle)
private val Ink = Color(DosisPalette.Ink)

@OptIn(ExperimentalComposeUiApi::class, FlowPreview::class)
fun main() {
    val interactionData = InteractionDataStore()
    val engine = InteractionEngine(interactionData)
    val journal = Journal(engine) { JournalCodec.newId() }
    val loaded = mutableStateOf(false)
    val inter = mutableStateOf<FontFamily?>(null)
    val locked = mutableStateOf(WebLock.isSet())
    MainScope().launch {
        // Bundled DDInter + FDA + TripSit + dosis tables, served next to index.html.
        val response = window.fetch("interactions.tsv").await<Response>()
        val text = response.text().await<JsString>().toString()
        interactionData.set(InteractionDataParser.parse(text))
    }
    MainScope().launch {
        // Inter first, so the page doesn't flash in the fallback font.
        inter.value = loadInter()
        // The journal is saved in this browser (IndexedDB) after every change.
        WebStorage.load()?.let { runCatching { JournalCodec.decode(it) }.getOrNull() }?.let { journal.reset(it) }
        loaded.value = true
        journal.state.drop(1).debounce(400).collect { WebStorage.save(JournalCodec.encode(it)) }
    }
    ComposeViewport(document.body!!) {
        val family = inter.value
        MaterialTheme(
            colorScheme = lightColorScheme(primary = Blue, secondary = Pink, background = Color.White, surface = Color.White),
            typography = family?.let { interTypography(it) } ?: MaterialTheme.typography,
        ) {
            if (!loaded.value) {
                Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.Center) { Text("Cargando…", color = Muted) }
            } else if (locked.value) {
                WebLockScreen(onUnlocked = { locked.value = false })
            } else {
                WebApp(journal, engine)
            }
        }
    }
}

private enum class WebTab(val label: String) { HOY("Hoy"), HISTORIAL("Historial"), BOTIQUIN("Botiquín"), AJUSTES("Ajustes") }

/** The pills of the top bar; Ajustes is the gear at its end. */
private val NavTabs = listOf(WebTab.HOY, WebTab.HISTORIAL, WebTab.BOTIQUIN)

@Composable
fun WebApp(journal: Journal, engine: InteractionEngine) {
    val state by journal.state.collectAsState()
    if (!state.settings.onboarded && state.medicines.isEmpty()) {
        WelcomeWeb(journal, engine)
        return
    }
    var tab by remember { mutableStateOf(WebTab.HOY) }
    var registering by remember { mutableStateOf(false) }
    var registerPick by remember { mutableStateOf<Medicine?>(null) }
    var correcting by remember { mutableStateOf<Dose?>(null) }
    var undoDose by remember { mutableStateOf<Dose?>(null) }
    var quickLogged by remember { mutableStateOf<Dose?>(null) }

    Column(Modifier.fillMaxSize().background(Color.White)) {
        // Figma "Navegación principal": 104 dp, logo, three pill destinations, Registrar and the gear.
        Row(
            Modifier.fillMaxWidth().height(104.dp).padding(horizontal = 64.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(60.dp),
        ) {
            Text("dosis", color = Blue, fontSize = 42.sp, fontWeight = FontWeight.Black, letterSpacing = (-2).sp)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NavTabs.forEach { t ->
                    Text(
                        t.label,
                        color = if (tab == t) Ink else Blue,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (tab == t) Pink else Color.Transparent)
                            .selectable(selected = tab == t, role = Role.Tab) { tab = t }
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                    )
                }
            }
            Button(
                onClick = { registerPick = null; registering = true },
                modifier = Modifier.width(202.dp).height(54.dp),
            ) { Text("+ Registrar toma", fontSize = 16.sp, fontWeight = FontWeight.Normal) }
            Box(
                Modifier.size(40.dp).clip(CircleShape)
                    .background(if (tab == WebTab.AJUSTES) Pink else Color.Transparent)
                    .selectable(selected = tab == WebTab.AJUSTES, role = Role.Tab) { tab = WebTab.AJUSTES },
                contentAlignment = Alignment.Center,
            ) { Icon(WebIcons.Ajustes, contentDescription = "Ajustes", tint = Blue, modifier = Modifier.size(22.dp)) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Subtle))
        Row(Modifier.fillMaxSize().padding(40.dp).verticalScroll(rememberScrollState())) {
            when (tab) {
                WebTab.HOY -> HoyWeb(journal, state, onEdit = { correcting = it }) { registerPick = it; registering = true }
                WebTab.HISTORIAL -> Historial(state) { correcting = it }
                WebTab.BOTIQUIN -> Botiquin(journal, state)
                WebTab.AJUSTES -> AjustesWeb(journal, engine, state)
            }
        }
    }

    if (registering) RegisterDialog(journal, state, registerPick, onClose = { registering = false }, onQuickLogged = { quickLogged = it })
    quickLogged?.let { d ->
        LaunchedEffect(d) { delay(8_000); quickLogged = null }
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.BottomCenter) {
            val name = state.medicines[d.medicineId]?.name ?: "Toma"
            UndoBanner("$name registrado · ${d.at.hhmm()}", onUndo = { journal.deleteDose(d.id); quickLogged = null })
        }
    }
    correcting?.let { d -> CorrectDoseDialog(journal, state, d, onDeleted = { undoDose = it }, onClose = { correcting = null }) }
    undoDose?.let { d ->
        LaunchedEffect(d) { delay(8_000); undoDose = null }
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.BottomCenter) {
            UndoBanner("Toma borrada", onUndo = { journal.restoreDose(d); undoDose = null })
        }
    }
}

/** Figma "Web · Hoy": greeting and quick log on the left, today's doses on the right. */
@Composable
private fun HoyWeb(journal: Journal, state: JournalState, onEdit: (Dose) -> Unit, onPick: (Medicine) -> Unit) {
    val now = remember { nowLocal() }
    var query by remember { mutableStateOf("") }
    val doses = state.dosesOn(now.date)
    Row(horizontalArrangement = Arrangement.spacedBy(64.dp)) {
        Column(Modifier.widthIn(max = 530.dp)) {
            Label("Tu diario personal")
            val name = state.settings.name?.takeIf { it.isNotBlank() }
            Text(
                if (name != null) "Hola, $name.\n¿Cómo vas?" else "Hola,\n¿cómo vas?",
                fontSize = 56.sp, lineHeight = 58.sp, fontWeight = FontWeight.Black, letterSpacing = (-2.5).sp,
            )
            Text(now.longSpanishDate(), color = Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
            Text("¿Qué tomaste?", fontSize = 32.sp, fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp, modifier = Modifier.padding(top = 32.dp, bottom = 12.dp))
            OutlinedTextField(
                query, { query = it },
                placeholder = { Text("Busca una medicina") },
                singleLine = true,
                shape = RoundedCornerShape(50),
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Blue, focusedBorderColor = Blue),
                modifier = Modifier.fillMaxWidth(),
            )
            if (query.isNotBlank()) {
                journal.suggest(query).forEach { m ->
                    Text(m.displayName, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clickable { onPick(m); query = "" }.padding(vertical = 10.dp))
                }
                Text(
                    "+ Registrar \"${query.trim()}\" como nueva medicina", color = Blue,
                    modifier = Modifier.clickable { onPick(journal.resolve(query)); query = "" }.padding(vertical = 10.dp),
                )
            } else if (state.recent(3).isNotEmpty()) {
                Label("Tus recientes · toca para registrar")
                Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                    state.recent(3).forEach { m ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onPick(m) }.padding(8.dp)) {
                            WebPill(m.appearance, height = 40.dp)
                            Text(m.name, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
            }
            journal.nextDose(now)?.let { next ->
                Label("Próxima toma · programada")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WebPill(next.medicine.appearance, height = 22.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("${next.medicine.displayName} · ${next.at.hhmm()}", fontSize = 17.sp)
                }
            }
        }
        Column(Modifier.widthIn(max = 660.dp)) {
            if (doses.isEmpty() && state.medicines.isEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(36.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 120.dp)) {
                    WebPill(PillAppearance(PillShape.ROUND, InkColor.PINK), height = 84.dp)
                    WebPill(PillAppearance(PillShape.CAPSULE, InkColor.BLUE, InkColor.YELLOW), height = 58.dp)
                    WebPill(PillAppearance(PillShape.OVAL, InkColor.YELLOW), height = 44.dp)
                }
                Text("Tu diario empieza con tu primera toma. Busca una medicina para empezar.", color = Muted, modifier = Modifier.padding(top = 32.dp))
            } else {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("Hoy", fontSize = 32.sp, fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp, modifier = Modifier.weight(1f))
                    Text("${now.date.day} ${monthName(now.date.month.ordinal).take(3).uppercase()}", color = Blue, fontSize = 13.sp)
                }
                if (doses.isEmpty()) Text("Aún no registras nada hoy.", color = Muted, modifier = Modifier.padding(top = 16.dp))
                doses.forEach { d ->
                    val m = state.medicines[d.medicineId] ?: return@forEach
                    Row(Modifier.fillMaxWidth().clickable { onEdit(d) }.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(d.at.hhmm(), color = Muted, modifier = Modifier.width(64.dp))
                        Dot(m)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(m.displayName, fontSize = 20.sp)
                            Text(
                                if (d.status == DoseStatus.TAKEN) "✓ Tomada" else "— Omitida",
                                color = if (d.status == DoseStatus.TAKEN) Blue else Muted, fontSize = 13.sp,
                            )
                            (d.note?.text ?: d.note?.chips?.firstOrNull())?.let { Text(it, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
                        }
                        Icon(WebIcons.Editar, contentDescription = "Corregir toma", tint = Blue, modifier = Modifier.size(22.dp))
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Subtle))
                }
                state.lowStock.forEach { (m, level) ->
                    Text(
                        "${m.name} · quedan ${level.remaining}",
                        fontSize = 28.sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp,
                        modifier = Modifier.padding(top = 28.dp),
                    )
                    Text("Avisarme al quedar ${level.alertAt}", color = Muted, fontSize = 13.sp)
                }
            }
        }
    }
}

/** Home on web. No interaction warnings here — by design. */
@Composable
private fun Historial(state: JournalState, onEdit: (Dose) -> Unit) {
    val today = remember { nowLocal().date }
    var selected by remember { mutableStateOf(today) }
    var weekView by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(64.dp)) {
        Column(Modifier.widthIn(max = 520.dp)) {
            Text("Tu historial.", fontSize = 44.sp, fontWeight = FontWeight.Black)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Mes", !weekView) { weekView = false }
                Chip("Semana", weekView) { weekView = true }
            }
            val step = if (weekView) DatePeriod(days = 7) else DatePeriod(months = 1)
            val monday = selected.minus(DatePeriod(days = selected.dayOfWeek.ordinal))
            val sunday = monday.plus(DatePeriod(days = 6))
            val short = { d: LocalDate -> "${d.day} ${monthName(d.month.ordinal).take(3).lowercase()}" }
            Row(Modifier.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (weekView) "${short(monday)} – ${short(sunday)}" else "${monthName(selected.month.ordinal)} ${selected.year}",
                    fontSize = 22.sp, modifier = Modifier.width(360.dp),
                )
                TextButton(onClick = { selected = selected.minus(step) }) { Text("‹", fontSize = 26.sp) }
                TextButton(onClick = { selected = selected.plus(step) }) { Text("›", fontSize = 26.sp) }
            }
            MonthGrid(state, selected, today, weekView) { selected = it }
        }
        Column(Modifier.widthIn(max = 520.dp)) {
            Label("${selected.day} de ${monthName(selected.month.ordinal).lowercase()}")
            val doses = state.dosesOn(selected)
            if (doses.isEmpty()) Text("Nada registrado este día.", color = Muted)
            doses.forEach { d ->
                val m = state.medicines[d.medicineId] ?: return@forEach
                Row(Modifier.fillMaxWidth().clickable { onEdit(d) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(d.at.hhmm(), color = Muted, modifier = Modifier.width(56.dp))
                    Dot(m)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(m.displayName, fontSize = 18.sp)
                        (d.note?.text ?: d.note?.chips?.firstOrNull())?.let { Text(it, color = Muted, fontSize = 13.sp) }
                    }
                    Text(if (d.status == DoseStatus.TAKEN) "✓ Tomada" else "— Omitida", color = if (d.status == DoseStatus.TAKEN) Blue else Muted)
                    Icon(WebIcons.Editar, contentDescription = "Corregir toma", tint = Blue, modifier = Modifier.padding(start = 16.dp).size(22.dp))
                }
            }
        }
    }
}

@Composable
private fun MonthGrid(state: JournalState, selected: LocalDate, today: LocalDate, weekView: Boolean, onSelect: (LocalDate) -> Unit) {
    val cells: List<LocalDate?> = if (weekView) {
        val monday = selected.minus(DatePeriod(days = selected.dayOfWeek.ordinal))
        List(7) { monday.plus(DatePeriod(days = it)) }
    } else {
        val first = LocalDate(selected.year, selected.month, 1)
        val days = first.plus(DatePeriod(months = 1)).minus(DatePeriod(days = 1)).day
        List(first.dayOfWeek.ordinal) { null } + (1..days).map { LocalDate(selected.year, selected.month, it) }
    }
    Row { listOf("L", "M", "X", "J", "V", "S", "D").forEach { Text(it, color = Blue, modifier = Modifier.width(64.dp)) } }
    cells.chunked(7).forEach { week ->
        Row(Modifier.padding(vertical = 6.dp)) {
            week.forEach { date ->
                Box(Modifier.width(64.dp), contentAlignment = Alignment.CenterStart) {
                    if (date != null) {
                        val sel = date == selected
                        val marks = state.dosesOn(date)
                        Box(
                            Modifier.size(44.dp).background(if (sel) Pink else Color.Transparent, CircleShape).clickable { onSelect(date) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "${date.day}" + if (marks.isNotEmpty()) "\n·" else "",
                                color = if (sel) Color.White else if (date > today) Muted else Color.Black,
                                fontSize = 15.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Botiquin(journal: Journal, state: JournalState) {
    var editing by remember { mutableStateOf<String?>(null) } // medicine id, or "new"
    var added by remember { mutableStateOf<Medicine?>(null) } // just saved: show its warnings
    Column(Modifier.widthIn(max = 900.dp)) {
        Text("Tu botiquín.", fontSize = 56.sp, fontWeight = FontWeight.Black, letterSpacing = (-2.5).sp)
        Text(
            if (state.cabinet.isEmpty()) "Aquí guardas lo que tomas seguido. Al registrar una toma puedes agregarla."
            else "Toca una medicina para editarla.",
            color = Muted, modifier = Modifier.padding(top = 8.dp),
        )
        Spacer(Modifier.height(16.dp))
        state.cabinet.forEach { m ->
            Row(
                Modifier.fillMaxWidth().clickable { editing = m.id }.padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(64.dp), contentAlignment = Alignment.CenterStart) { WebPill(m.appearance, height = 26.dp) }
                Column(Modifier.weight(1f)) {
                    Text(m.displayName, fontSize = 20.sp)
                    app.dosis.core.schedule.ScheduleText.summary(m.treatment)?.let { Text(it, color = Muted, fontSize = 13.sp) }
                    state.stockOf(m)?.let { Text("Quedan ${it.remaining}", color = Blue, fontSize = 13.sp) }
                }
                Text("Editar", color = Blue, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Subtle))
        }
        Button(onClick = { editing = "new" }, modifier = Modifier.padding(top = 24.dp).height(54.dp)) { Text("+ Nueva medicina", fontSize = 16.sp) }
        if (state.oneOffs.isNotEmpty()) {
            Label("Tomadas alguna vez")
            state.oneOffs.forEach { m ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(m.displayName, modifier = Modifier.clickable { editing = m.id })
                    TextButton(onClick = { journal.setInCabinet(m.id, true) }) { Text("+ Agregar") }
                }
            }
        }
    }
    editing?.let { id ->
        EditMedicineDialog(
            journal, state, if (id == "new") null else state.medicines[id],
            onClose = { editing = null },
            onAdded = { editing = null; added = it },
        )
    }
    added?.let { m ->
        WebModal({ added = null }) {
            Text("${m.displayName} está en tu botiquín", color = Blue, fontSize = 13.sp)
            Text("Un momento para ti.", fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp)
            val data by journal.interactionData.collectAsState()
            Warnings(remember(m, data) { journal.preview(journal.state.value.medicines[m.id] ?: m) })
            Button(onClick = { added = null }, modifier = Modifier.padding(top = 20.dp)) { Text("Listo") }
        }
    }
}

/**
 * "Cada toma cuenta." → "Un momento para ti.". A medicine already in the cabinet is just logged;
 * a new one, or one not in the cabinet, shows the warnings and an optional note after logging.
 */
@Composable
private fun RegisterDialog(journal: Journal, state: JournalState, initial: Medicine?, onClose: () -> Unit, onQuickLogged: (Dose) -> Unit) {
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf(initial) }
    var amount by remember { mutableStateOf("") }
    var time by remember { mutableStateOf(nowLocal().hhmm()) }
    var addToCabinet by remember { mutableStateOf(true) }
    var logged by remember { mutableStateOf<Dose?>(null) }
    var noting by remember { mutableStateOf(false) }
    var chips by remember { mutableStateOf(emptySet<String>()) }
    var text by remember { mutableStateOf("") }
    var mood by remember { mutableStateOf<Int?>(null) }

    WebModal(onClose) {
        val med = picked
        val dose = logged
        when {
            med == null -> {
                Text("Cada toma cuenta.", fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp)
                Spacer(Modifier.height(16.dp))
                WebField("¿Qué tomaste?", query, { query = it }, placeholder = "Busca una medicina")
                journal.suggest(query).forEach { m ->
                    Text(m.displayName, modifier = Modifier.fillMaxWidth().clickable { picked = m }.padding(vertical = 10.dp))
                }
                if (query.isNotBlank()) {
                    Text("+ Registrar \"${query.trim()}\" como nueva medicina", color = Blue,
                        modifier = Modifier.clickable { picked = journal.resolve(query) }.padding(vertical = 10.dp))
                }
            }
            dose == null -> {
                Text("Cada toma cuenta.", fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp)
                Row(Modifier.padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    WebPill(med.appearance, height = 30.dp)
                    Text(med.displayName, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    WebField("Cantidad", amount, { amount = it }, Modifier.weight(1f), "1 tableta")
                    WebField("Hora", time, { time = it }, Modifier.weight(1f), "13:30")
                }
                if (!med.inCabinet) {
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Chip("Agregar a mi botiquín", addToCabinet) { addToCabinet = !addToCabinet }
                    }
                }
                val alreadyInCabinet = remember(med.id) { journal.state.value.medicines[med.id]?.inCabinet == true }
                Text(
                    if (alreadyInCabinet) "Sus avisos de interacción están en su ficha del botiquín."
                    else "Después de registrar, verás la información disponible sobre interacciones.",
                    color = Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 16.dp),
                )
                val clock = parseHhmm(time)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = {
                            val now = nowLocal()
                            val d = journal.logDose(
                                med, LocalDateTime(now.date, clock!!),
                                addToCabinet = addToCabinet || med.inCabinet,
                                amount = amount.trim().ifEmpty { null },
                            )
                            if (alreadyInCabinet) { onQuickLogged(d); onClose() } else logged = d
                        },
                        enabled = clock != null,
                    ) { Text("Registrar") }
                    OutlinedButton(onClick = onClose) { Text("Cancelar") }
                }
            }
            !noting -> {
                val saved = state.medicines[dose.medicineId] ?: med
                Text("${saved.displayName} registrado · ${dose.at.hhmm()}", color = Blue, fontSize = 13.sp)
                Text("Un momento para ti.", fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp)
                val data by journal.interactionData.collectAsState()
                Warnings(remember(saved, data) { journal.preview(saved) })
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { noting = true }) { Text("Añadir nota") }
                    Button(onClick = onClose) { Text("Listo") }
                }
            }
            else -> {
                Text("¿Cómo te sentiste?", fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp)
                Label("Una pista, si te sirve")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WebNoteHints.take(4).forEach { h -> Chip(h, h in chips) { chips = if (h in chips) chips - h else chips + h } }
                }
                WebField("Con tus palabras", text, { text = it.take(500) }, Modifier.padding(top = 12.dp))
                Label("¿Cómo estás ahora? (1 muy mal · 5 muy bien)")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..5).forEach { n -> Chip("$n", mood == n) { mood = if (mood == n) null else n } }
                }
                Spacer(Modifier.height(20.dp))
                Button(onClick = {
                    val note = DoseNote(chips, text.trim().ifEmpty { null }, mood)
                    if (note.chips.isNotEmpty() || note.text != null || note.mood != null) journal.addNote(dose.id, note)
                    onClose()
                }) { Text("Guardar nota") }
            }
        }
    }
}

@Composable
private fun Warnings(report: InteractionReport) {
    if (!report.dataReady) Text("Cargando datos de interacciones…", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
    if (report.withCabinet.isNotEmpty()) {
        Label("Con tu botiquín")
        report.withCabinet.forEach { w ->
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Top) {
                Tag(w.interaction.severity)
                Column(Modifier.padding(start = 10.dp)) {
                    Text("${report.medicine.name} + ${w.other.name}", fontWeight = FontWeight.Bold)
                    Text("${w.interaction.description} ${w.other.name} está en tu botiquín.", color = Muted, fontSize = 13.sp)
                }
            }
        }
    }
    Label("Ten en cuenta siempre")
    if (report.noSubstanceData) {
        Text("Sin datos específicos para esta medicina. Por precaución, considéralo al menos moderado.", color = Muted, fontSize = 13.sp)
    }
    report.alwaysByGroup.forEach { (group, warnings) ->
        Text(group.label, fontWeight = FontWeight.Black, fontSize = 15.sp, modifier = Modifier.padding(top = 14.dp))
        warnings.filter { it.hasData }.forEach { w ->
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Top) {
                Tag(w.severity)
                Column(Modifier.padding(start = 10.dp)) {
                    Text(w.substance.label, fontWeight = FontWeight.Bold)
                    Text(w.description ?: "Consulta a tu farmacéutico.", color = Muted, fontSize = 13.sp)
                }
            }
        }
        val noData = warnings.filterNot { it.hasData }
        if (noData.isNotEmpty()) {
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Top) {
                Tag(Severity.MODERATE)
                Column(Modifier.padding(start = 10.dp)) {
                    Text(noData.joinToString(" · ") { it.substance.label }, fontWeight = FontWeight.Bold)
                    if (!report.noSubstanceData) {
                        Text("Sin datos específicos. Por precaución, considéralas al menos moderadas.", color = Muted, fontSize = 13.sp)
                    }
                }
            }
        }
    }
    if (report.sources.isNotEmpty()) {
        Text("Fuente: ${report.sources.joinToString(" · ")}", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 14.dp))
    }
}

@Composable
private fun Tag(s: Severity) {
    Text(
        "${s.symbol} ${s.label}".trim(),
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = if (s == Severity.MAJOR) Color.White else Color.Black,
        modifier = Modifier.background(Color(DosisPalette.severity(s)), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
private fun Label(text: String) {
    Text(text.uppercase(), color = Blue, fontSize = 11.sp, letterSpacing = 1.5.sp, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
}

@Composable
private fun Dot(m: Medicine) {
    Box(Modifier.width(48.dp), contentAlignment = Alignment.Center) { WebPill(m.appearance, height = 20.dp) }
}
