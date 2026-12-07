package app.dosis.android.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dosis.android.AppLock
import app.dosis.android.cloud.CloudKeys
import app.dosis.android.ui.components.LabeledField
import app.dosis.android.ui.components.PrimaryButton
import app.dosis.android.ui.components.SectionLabel
import app.dosis.android.ui.theme.Ink
import kotlinx.coroutines.launch

private enum class KeySheet { CREATE, CHANGE, RECOVER }

/** "Nube" and "Bloqueo" in Ajustes. The cloud upload waits for the Supabase project; the keys work now. */
@Composable
fun CloudSection() {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) } // re-read the keys after a change
    val keyFile = remember(version) { CloudKeys.keyFile(context) }
    var sheet by remember { mutableStateOf<KeySheet?>(null) }
    var recoveryCode by remember { mutableStateOf<String?>(null) }
    var lockOn by remember { mutableStateOf(AppLock.enabled(context)) }

    SectionLabel("Nube")
    if (keyFile == null) {
        Text(
            "Tu clave secreta cifra tus datos antes de que salgan del teléfono: nadie más puede leerlos.",
            color = Ink.Muted, style = MaterialTheme.typography.bodySmall,
        )
        OutlinedButton(onClick = { sheet = KeySheet.CREATE }, modifier = Modifier.padding(top = 8.dp)) { Text("Crear clave secreta") }
    } else {
        Text("Tu clave secreta está lista.", style = MaterialTheme.typography.titleMedium)
        Text(
            "Si la olvidas, puedes recuperarla con tu código de recuperación.",
            color = Ink.Muted, style = MaterialTheme.typography.bodySmall,
        )
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { sheet = KeySheet.CHANGE }, enabled = CloudKeys.hasDataKey(context)) { Text("Cambiar clave") }
            OutlinedButton(onClick = { sheet = KeySheet.RECOVER }) { Text("Usar código") }
        }
    }
    // The encrypted upload is wired once the Supabase project exists (see README, "Nube").
    if (!CloudKeys.cloudConfigured) {
        Text(
            "La copia en la nube llega pronto. Mientras tanto, tus datos se quedan solo en tus equipos.",
            color = Ink.Muted, style = MaterialTheme.typography.bodySmall,
        )
    }

    SectionLabel("Bloqueo")
    val available = remember { AppLock.available(context) }
    ToggleRow("Bloquear con huella o clave", lockOn && available) { on ->
        if (available) {
            AppLock.setEnabled(context, on)
            lockOn = on
        }
    }
    Text(
        if (available) "Opcional. Pide tu huella o la clave del teléfono al abrir dosis."
        else "Configura una huella o un bloqueo de pantalla en el teléfono para usarlo.",
        color = Ink.Muted, style = MaterialTheme.typography.bodySmall,
    )

    sheet?.let { s ->
        KeySheetContent(s, onDone = { code ->
            sheet = null
            version++
            recoveryCode = code
        }, onDismiss = { sheet = null })
    }
    recoveryCode?.let { code -> RecoveryCodeSheet(code) { recoveryCode = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KeySheetContent(kind: KeySheet, onDone: (recoveryCode: String?) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Ink.Paper) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            Text(
                when (kind) {
                    KeySheet.CREATE -> "Tu clave secreta."
                    KeySheet.CHANGE -> "Una clave nueva."
                    KeySheet.RECOVER -> "Recupera tu clave."
                },
                style = MaterialTheme.typography.headlineLarge,
            )
            Text(
                when (kind) {
                    KeySheet.CREATE -> "Al menos 8 caracteres. Luego te daremos un código de recuperación, por si la olvidas."
                    KeySheet.CHANGE -> "Tu código de recuperación sigue sirviendo."
                    KeySheet.RECOVER -> "Escribe tu código de recuperación y elige una clave nueva."
                },
                color = Ink.Muted, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
            )
            if (kind == KeySheet.RECOVER) LabeledField("Código de recuperación", code, { code = it }, placeholder = "XXXX-XXXX-…")
            SecretField(if (kind == KeySheet.CREATE) "Clave secreta" else "Clave nueva", secret) { secret = it }
            SecretField("Repítela", repeat) { repeat = it }
            error?.let { Text(it, color = Ink.Pink, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(20.dp))
            PrimaryButton(
                if (busy) "Un momento…" else "Guardar",
                enabled = !busy && secret.length >= 8 && secret == repeat && (kind != KeySheet.RECOVER || code.isNotBlank()),
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        val vault = CloudKeys.vault
                        when (kind) {
                            KeySheet.CREATE -> {
                                val created = vault.create(secret)
                                CloudKeys.save(context, created.keyFile, created.dataKey)
                                onDone(created.recoveryCode)
                            }
                            KeySheet.CHANGE -> {
                                val kf = CloudKeys.keyFile(context)
                                val key = CloudKeys.dataKey(context)
                                if (kf != null && key != null) {
                                    CloudKeys.save(context, vault.changeSecret(kf, key, secret), key)
                                    onDone(null)
                                } else {
                                    error = "No se encontró la clave en este teléfono. Usa tu código de recuperación."
                                }
                            }
                            KeySheet.RECOVER -> {
                                val kf = CloudKeys.keyFile(context)
                                val result = kf?.let { vault.recover(it, code, secret) }
                                if (result != null) {
                                    CloudKeys.save(context, result.first, result.second)
                                    onDone(null)
                                } else {
                                    error = "Ese código no coincide. Revísalo letra por letra."
                                }
                            }
                        }
                        busy = false
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Shown once, right after creating the key. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecoveryCodeSheet(code: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = {}, containerColor = Ink.Paper) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            Text("Tu código de recuperación.", style = MaterialTheme.typography.headlineLarge)
            Text(
                "Guárdalo fuera del teléfono: en papel o en tu gestor de contraseñas. Si olvidas tu clave, es la única forma de recuperarla. No lo volveremos a mostrar.",
                color = Ink.Muted, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
            )
            Text(code, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Ink.Blue)
            Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = {
                    context.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText("Código de recuperación de dosis", code))
                }) { Text("Copiar") }
                PrimaryButton("Ya lo guardé", onClick = onDismiss, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SecretField(label: String, value: String, onChange: (String) -> Unit) {
    Column(Modifier.padding(top = 12.dp)) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Ink.Blue, modifier = Modifier.padding(bottom = 6.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            shape = RoundedCornerShape(50),
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Ink.Blue, focusedBorderColor = Ink.Blue),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
