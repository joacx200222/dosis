package app.dosis.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.dosis.android.ui.theme.Ink
import app.dosis.core.interactions.Severity
import app.dosis.core.model.PillAppearance
import app.dosis.core.model.PillShape
import app.dosis.core.ui.DosisPalette

/** The signature pill drawing. [height] drives the size; width depends on the shape. */
@Composable
fun Pill(appearance: PillAppearance, height: Dp = 28.dp, modifier: Modifier = Modifier) {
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

@Composable
fun SeverityTag(severity: Severity, modifier: Modifier = Modifier) {
    val bg = Color(DosisPalette.severity(severity))
    val fg = if (severity == Severity.MAJOR) Color.White else Ink.Text
    Text(
        text = listOf(severity.symbol, severity.label).filter { it.isNotEmpty() }.joinToString(" "),
        color = fg,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .background(bg, RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = Ink.Blue,
        modifier = modifier.padding(top = 20.dp, bottom = 8.dp),
    )
}

@Composable
fun HairlineDivider() {
    Spacer(Modifier.fillMaxWidth().height(1.dp).background(Ink.PaperSubtle))
}

@Composable
fun MedicineRow(
    appearance: PillAppearance,
    title: String,
    subtitle: String?,
    leading: String? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) {
            Text(leading, style = MaterialTheme.typography.bodySmall, color = Ink.Muted, modifier = Modifier.width(48.dp))
        }
        Pill(appearance, height = 22.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Ink.Muted)
        }
        trailing?.invoke()
    }
}

/** Figma field: blue label above a pill with a 2 dp blue border. */
@Composable
fun LabeledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    numeric: Boolean = false,
) {
    Column(modifier) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Ink.Blue, modifier = Modifier.padding(bottom = 6.dp))
        OutlinedTextField(
            value = value,
            onValueChange = { v -> onValueChange(if (numeric) v.filter { it.isDigit() }.take(5) else v) },
            placeholder = placeholder?.let { { Text(it, color = Ink.Muted) } },
            singleLine = true,
            shape = RoundedCornerShape(50),
            keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Ink.Blue, focusedBorderColor = Ink.Blue),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Bottom sheet that asks before removing something ("¿Quitar…?", "¿Borrar…?"). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmSheet(
    title: String,
    body: String,
    confirm: String,
    destructive: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Ink.Paper) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            Text(title, style = MaterialTheme.typography.headlineLarge)
            Text(body, color = Ink.Muted, modifier = Modifier.padding(top = 12.dp, bottom = 24.dp))
            Button(
                onClick = onConfirm,
                colors = if (destructive) ButtonDefaults.buttonColors(containerColor = Ink.Pink, contentColor = Ink.Text)
                else ButtonDefaults.buttonColors(),
                modifier = Modifier.fillMaxWidth().height(54.dp),
            ) { Text(confirm, fontWeight = if (destructive) FontWeight.Bold else FontWeight.Normal) }
            if (!destructive) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(54.dp).padding(top = 12.dp)) { Text("Cancelar") }
            }
        }
    }
}

/** Primary action at the bottom of a screen: full-width blue pill. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().height(54.dp)) { Text(text, fontSize = 16.sp) }
}

/** The design's 2 dp blue pill outline (fields, secondary buttons). */
fun pillOutline(): Modifier = Modifier.border(2.dp, Ink.Blue, RoundedCornerShape(50))

/** Choice chip: pink and bold when selected, blue outline otherwise. */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        color = if (selected) Ink.Text else Ink.Blue,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Ink.Pink else Ink.Paper)
            .then(if (selected) Modifier else Modifier.border(1.5.dp, Ink.Blue, RoundedCornerShape(50)))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
    )
}
