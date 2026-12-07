package app.dosis.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.dosis.android.ui.components.Pill
import app.dosis.android.ui.components.SectionLabel
import app.dosis.android.ui.theme.Ink
import app.dosis.core.model.InkColor
import app.dosis.core.model.Medicine
import app.dosis.core.model.PillAppearance
import app.dosis.core.model.PillShape
import app.dosis.core.ui.DosisPalette

internal val PillShape.label: String
    get() = when (this) {
        PillShape.ROUND -> "Redonda"
        PillShape.OVAL -> "Ovalada"
        PillShape.CAPSULE -> "Cápsula"
        PillShape.LIQUID -> "Líquido"
        PillShape.INJECTION -> "Inyección"
        PillShape.DROPS -> "Gotas"
    }

internal val InkColor.label: String
    get() = when (this) {
        InkColor.PINK -> "Rosa"
        InkColor.BLUE -> "Azul"
        InkColor.YELLOW -> "Amarillo"
        InkColor.BLACK -> "Negro"
        InkColor.GRAY -> "Gris"
        InkColor.WHITE -> "Blanca"
    }

/** How the medicine looks in every list: shape and riso ink (two inks for a capsule). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PillAppearanceSheet(medicine: Medicine, onSave: (PillAppearance) -> Unit, onDismiss: () -> Unit) {
    var shape by remember { mutableStateOf(medicine.appearance.shape) }
    var primary by remember { mutableStateOf(medicine.appearance.primary) }
    var secondary by remember { mutableStateOf(medicine.appearance.secondary ?: InkColor.YELLOW) }
    val preview = PillAppearance(shape, primary, if (shape == PillShape.CAPSULE) secondary else null)

    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Ink.Paper) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            Text("Apariencia", style = MaterialTheme.typography.headlineMedium)
            Text(medicine.displayName, color = Ink.Muted)

            Box(
                Modifier.fillMaxWidth().padding(vertical = 24.dp).background(Ink.PaperSubtle, RoundedCornerShape(24.dp)).padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Pill(preview, height = 64.dp)
            }

            SectionLabel("Forma")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PillShape.entries.forEach { s ->
                    FilterChip(
                        selected = shape == s,
                        onClick = { shape = s },
                        label = { Text(s.label) },
                        leadingIcon = { Pill(PillAppearance(s, primary, secondary), height = 14.dp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Ink.Pink),
                    )
                }
            }

            SectionLabel(if (shape == PillShape.CAPSULE) "Color · primera mitad" else "Color")
            InkSwatches(primary) { primary = it }
            if (shape == PillShape.CAPSULE) {
                SectionLabel("Color · segunda mitad")
                InkSwatches(secondary) { secondary = it }
            }

            Spacer(Modifier.height(28.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Cancelar") }
                Button(
                    onClick = { onSave(preview) },
                    colors = ButtonDefaults.buttonColors(containerColor = Ink.Pink),
                    modifier = Modifier.weight(1f),
                ) { Text("Guardar") }
            }
        }
    }
}

@Composable
private fun InkSwatches(selected: InkColor, onPick: (InkColor) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        InkColor.choices.forEach { ink ->
            val isSelected = ink == selected
            Box(
                Modifier
                    .size(44.dp)
                    .border(if (isSelected) 3.dp else 0.dp, if (isSelected) Ink.Text else Color.Transparent, CircleShape)
                    .padding(5.dp)
                    .background(Color(DosisPalette.ink(ink)), CircleShape)
                    .then(if (DosisPalette.outlined(ink)) Modifier.border(2.dp, Ink.Blue, CircleShape) else Modifier)
                    .clickable(role = Role.RadioButton) { onPick(ink) }
                    .semantics {
                        contentDescription = ink.label
                        this.selected = isSelected
                    },
            )
        }
    }
}
