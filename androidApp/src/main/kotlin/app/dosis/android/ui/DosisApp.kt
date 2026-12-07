package app.dosis.android.ui

import androidx.activity.compose.BackHandler
import kotlinx.coroutines.launch
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarDuration
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dosis.android.ui.screens.AjustesScreen
import app.dosis.android.ui.screens.BienvenidaScreen
import app.dosis.android.ui.screens.BotiquinScreen
import app.dosis.android.ui.screens.HistorialScreen
import app.dosis.android.ui.screens.HoyScreen
import app.dosis.android.ui.theme.Ink
import app.dosis.android.ui.theme.Inter
import app.dosis.android.ui.theme.NavIcons
import app.dosis.core.journal.Journal

enum class Tab(val label: String, val icon: ImageVector) {
    HOY("Hoy", NavIcons.Hoy),
    HISTORIAL("Historial", NavIcons.Historial),
    BOTIQUIN("Botiquín", NavIcons.Botiquin),
    AJUSTES("Ajustes", NavIcons.Ajustes),
}

/**
 * Shows "<message> · Deshacer" at the bottom for a few seconds; tapping Deshacer runs the lambda.
 * Provided by [DosisApp], used after deleting a dose or skipping one from Hoy.
 */
val LocalUndo = staticCompositionLocalOf<(String, () -> Unit) -> Unit> { { _, _ -> } }

/** The three destinations of the bottom bar and the rail; Ajustes lives apart (header icon / rail foot). */
private val Destinations = listOf(Tab.HOY, Tab.HISTORIAL, Tab.BOTIQUIN)

/**
 * Phone: bottom bar with three destinations, Ajustes opened from the gear on Hoy. Tablet (≥ 600 dp,
 * e.g. Tab S11): 212 dp side rail with Ajustes at its foot, and two panes. Same app, adaptive layout.
 */
@Composable
fun DosisApp(journal: Journal) {
    val state by journal.state.collectAsState()
    var tab by rememberSaveable { mutableStateOf(Tab.HOY) }

    // First launch, or "Ver la bienvenida otra vez" in Ajustes (that sets updatedAt). Someone updating
    // from a version without settings already has medicines and never touched settings: no welcome.
    val s = state.settings
    if (!s.onboarded && (state.medicines.isEmpty() || s.updatedAt > 0)) {
        BienvenidaScreen(journal)
        return
    }

    BackHandler(enabled = tab != Tab.HOY) { tab = Tab.HOY }

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val undo: (String, () -> Unit) -> Unit = { message, action ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar(message, actionLabel = "Deshacer", duration = SnackbarDuration.Long)
            if (r == SnackbarResult.ActionPerformed) action()
        }
    }

    CompositionLocalProvider(LocalUndo provides undo) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Ink.Paper)) {
            val expanded = maxWidth >= 600.dp
            val openSettings = { tab = Tab.AJUSTES }
            val content: @Composable (Modifier) -> Unit = { m ->
                when (tab) {
                    Tab.HOY -> HoyScreen(journal, state, twoPane = expanded, onOpenSettings = openSettings, modifier = m)
                    Tab.HISTORIAL -> HistorialScreen(journal, state, twoPane = expanded, modifier = m)
                    Tab.BOTIQUIN -> BotiquinScreen(journal, state, twoPane = expanded, modifier = m)
                    Tab.AJUSTES -> AjustesScreen(journal, state, modifier = m)
                }
            }

            if (expanded) {
                Row(Modifier.fillMaxSize().safeDrawingPadding()) {
                    SideRail(tab, onSelect = { tab = it })
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Ink.PaperSubtle))
                    Box(Modifier.weight(1f)) {
                        content(Modifier.fillMaxSize())
                        UndoBar(snackbar, Modifier.align(Alignment.BottomCenter).padding(24.dp))
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                    if (tab == Tab.AJUSTES) {
                        // A secondary screen on the phone: back arrow, small title, no bottom bar.
                        BackHeader("Ajustes") { tab = Tab.HOY }
                        content(Modifier.weight(1f))
                    } else {
                        Box(Modifier.weight(1f)) {
                            content(Modifier.fillMaxSize())
                            UndoBar(snackbar, Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 12.dp))
                        }
                        BottomBar(tab, onSelect = { tab = it })
                    }
                }
            }
        }
    }
}

/** Figma "Toma borrada": white pill with a blue outline, message and a "Deshacer" text button. */
@Composable
private fun UndoBar(host: SnackbarHostState, modifier: Modifier) {
    SnackbarHost(host, modifier) { data ->
        Row(
            Modifier.fillMaxWidth().widthIn(max = 520.dp).clip(RoundedCornerShape(50)).background(Ink.Paper)
                .border(2.dp, Ink.Blue, RoundedCornerShape(50)).padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(data.visuals.message, fontFamily = Inter, fontWeight = FontWeight.Bold, color = Ink.Text, modifier = Modifier.weight(1f).padding(vertical = 16.dp))
            data.visuals.actionLabel?.let { label ->
                Text(
                    label, fontFamily = Inter, fontWeight = FontWeight.Bold, color = Ink.Blue,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button) { data.performAction() }.padding(12.dp),
                )
            }
        }
    }
}

/** Figma "Navegación": three equal pills, the selected one pink; icon 20, label Inter Bold 11. */
@Composable
private fun BottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.PaperSubtle))
        Row(
            Modifier.fillMaxWidth().background(Ink.Paper)
                .padding(start = 18.dp, end = 18.dp, top = 9.dp, bottom = 15.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Destinations.forEach { t ->
                val selected = t == current
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(28.dp))
                        .background(if (selected) Ink.Pink else Ink.Paper)
                        .selectable(selected = selected, role = Role.Tab) { onSelect(t) }
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(t.icon, contentDescription = null, tint = if (selected) Ink.Text else Ink.Blue, modifier = Modifier.size(20.dp))
                    Text(t.label, fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = if (selected) Ink.Text else Ink.Blue)
                }
            }
        }
    }
}

/** Figma "Navegación lateral", 212 dp: logo, + Registrar toma, destinations, Ajustes and a footer. */
@Composable
private fun SideRail(current: Tab, onSelect: (Tab) -> Unit) {
    Column(Modifier.width(212.dp).fillMaxHeight().padding(horizontal = 20.dp, vertical = 36.dp)) {
        Text("dosis", fontFamily = Inter, fontWeight = FontWeight.Black, fontSize = 42.sp, letterSpacing = (-2).sp, color = Ink.Blue)
        Spacer(Modifier.height(40.dp))
        Box(
            Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(50)).background(Ink.Blue)
                .clickable(role = Role.Button) { onSelect(Tab.HOY) },
            contentAlignment = Alignment.Center,
        ) { Text("+ Registrar toma", fontFamily = Inter, fontSize = 14.sp, color = Ink.Paper) }
        Spacer(Modifier.height(40.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Destinations.forEach { t -> RailItem(t, t == current) { onSelect(t) } }
        }
        Spacer(Modifier.weight(1f))
        RailItem(Tab.AJUSTES, current == Tab.AJUSTES) { onSelect(Tab.AJUSTES) }
        Spacer(Modifier.height(24.dp))
        Text("Tu diario, solo tuyo.", fontFamily = Inter, fontSize = 10.sp, color = Ink.Muted)
    }
}

@Composable
private fun RailItem(t: Tab, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(50))
            .background(if (selected) Ink.Pink else Ink.Paper)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(t.icon, contentDescription = null, tint = Ink.Blue, modifier = Modifier.size(22.dp))
        Text(t.label, fontFamily = Inter, fontSize = 14.sp, color = Ink.Text)
    }
}

/** Header of a secondary phone screen: blue back arrow and a small title. */
@Composable
fun BackHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) { Icon(NavIcons.Atras, contentDescription = "Atrás", tint = Ink.Blue, modifier = Modifier.size(24.dp)) }
        Text(title, fontFamily = Inter, fontSize = 16.sp, color = Ink.Text)
    }
}
