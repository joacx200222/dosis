package app.dosis.android.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.dosis.android.ui.components.Pill
import app.dosis.android.ui.theme.Ink
import app.dosis.core.journal.Journal
import app.dosis.core.model.InkColor
import app.dosis.core.model.PillAppearance
import app.dosis.core.model.PillShape

/** First launch: what dosis does, what it is NOT, and an optional name. */
@Composable
fun BienvenidaScreen(journal: Journal) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf(journal.state.value.settings.name.orEmpty()) }
    BackHandler(enabled = step > 0) { step-- }

    Box(Modifier.fillMaxSize().background(Ink.Paper).safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 24.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill(PillAppearance(PillShape.CAPSULE, InkColor.PINK, InkColor.YELLOW), height = 22.dp)
                Pill(PillAppearance(PillShape.ROUND, InkColor.BLUE), height = 22.dp)
                Pill(PillAppearance(PillShape.OVAL, InkColor.YELLOW), height = 22.dp)
            }
            Spacer(Modifier.height(32.dp))
            when (step) {
                0 -> {
                    Text("dosis", style = MaterialTheme.typography.displayLarge, color = Ink.Blue)
                    Text("Tu diario de medicinas.", style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(24.dp))
                    Point("Registra lo que tomas", "Escribe el nombre o la marca, como Apronax o paracetamol 500. No tienes que registrar nada antes.")
                    Point("Avisos antes de registrar", "Revisa tu botiquín y, siempre, el alcohol, el tabaco, las drogas, algunas comidas y los suplementos.")
                    Point("Recordatorios", "Suaves o fuertes, con alarma a pantalla completa. Lo que registras se ve también en tu reloj.")
                }
                1 -> {
                    Text("Antes de empezar.", style = MaterialTheme.typography.displayLarge)
                    Spacer(Modifier.height(24.dp))
                    Point("No reemplaza a tu médico", "dosis es un diario personal. Ante cualquier duda, pregúntale a tu médico o a tu farmacéutico.")
                    Point("Los avisos son una referencia", "Vienen de bases públicas (DDInter, la FDA, TripSit) y pueden estar incompletos.")
                    Point("Sin datos no significa seguro", "Si no hay información sobre una combinación, la verás como \"moderada\" por precaución.")
                    Point("Tus datos se quedan contigo", "Todo se guarda en tu teléfono y tu reloj. No hay cuentas ni servidores.")
                }
                else -> {
                    Text("¿Cómo te llamamos?", style = MaterialTheme.typography.displayLarge)
                    Text("Es opcional: solo sirve para saludarte.", color = Ink.Muted, modifier = Modifier.padding(top = 8.dp))
                    Spacer(Modifier.height(24.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        placeholder = { Text("Tu nombre") },
                        singleLine = true,
                        shape = RoundedCornerShape(50),
                        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Ink.Blue, focusedBorderColor = Ink.Blue),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(Modifier.height(32.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                repeat(3) { i ->
                    Box(Modifier.size(8.dp).background(if (i == step) Ink.Pink else Ink.PaperSubtle, CircleShape))
                    Spacer(Modifier.width(6.dp))
                }
                Spacer(Modifier.weight(1f))
                if (step > 0) TextButton(onClick = { step-- }) { Text("Atrás") }
                Button(
                    onClick = {
                        if (step < 2) step++
                        else journal.updateSettings { it.copy(name = name.trim().ifEmpty { null }, onboarded = true) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Ink.Pink),
                ) { Text(if (step < 2) "Siguiente" else "Empezar") }
            }
        }
    }
}

@Composable
private fun Point(title: String, body: String) {
    Column(Modifier.padding(bottom = 18.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)
    }
}
