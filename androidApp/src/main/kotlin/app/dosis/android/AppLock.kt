package app.dosis.android

import android.content.Context
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import app.dosis.android.ui.components.PrimaryButton
import app.dosis.android.ui.theme.Ink

/**
 * "Bloquear con huella o clave": optional, off by default, kept per device (not synced).
 * Asks again when the app comes back after [GRACE_MS] in the background.
 */
object AppLock {
    private const val GRACE_MS = 60_000L
    private const val AUTH = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
    private var lastActive = 0L
    private var unlockedOnce = false
    private var prompting = false

    fun enabled(context: Context) = context.getSharedPreferences("lock", Context.MODE_PRIVATE).getBoolean("on", false)

    fun setEnabled(context: Context, on: Boolean) {
        context.getSharedPreferences("lock", Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
        // Turned on from Ajustes: the person is already in, don't ask right away.
        unlockedOnce = true
        lastActive = SystemClock.elapsedRealtime()
    }

    /** False when the phone has no fingerprint, face or screen lock to ask for. */
    fun available(context: Context) = BiometricManager.from(context).canAuthenticate(AUTH) == BiometricManager.BIOMETRIC_SUCCESS

    fun onBackground() {
        if (!prompting) lastActive = SystemClock.elapsedRealtime()
    }

    /** True on a cold start or after the grace period; never while the prompt itself is showing. */
    fun shouldLock(context: Context): Boolean =
        enabled(context) && !prompting && (!unlockedOnce || SystemClock.elapsedRealtime() - lastActive > GRACE_MS)

    fun prompt(activity: FragmentActivity, onUnlocked: () -> Unit) {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    prompting = false
                    unlockedOnce = true
                    lastActive = SystemClock.elapsedRealtime()
                    onUnlocked()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    prompting = false
                }
            },
        )
        prompting = true
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Desbloquear dosis")
                .setSubtitle("Usa tu huella, tu rostro o la clave del teléfono")
                .setAllowedAuthenticators(AUTH)
                .build(),
        )
    }
}

@Composable
fun LockScreen(onUnlock: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Ink.Paper).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        Text("dosis", style = MaterialTheme.typography.labelSmall, color = Ink.Blue)
        Text("Tu diario está bloqueado.", style = MaterialTheme.typography.displayLarge)
        Text("Desbloquéalo con tu huella o la clave del teléfono.", color = Ink.Muted, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(32.dp))
        PrimaryButton("Desbloquear", onClick = onUnlock)
    }
}
