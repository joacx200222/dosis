package app.dosis.android

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import app.dosis.android.ui.DosisApp
import app.dosis.android.ui.theme.DosisTheme

/** A FragmentActivity so the optional lock can use BiometricPrompt. */
class MainActivity : FragmentActivity() {
    private var locked by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DosisTheme {
                if (locked) LockScreen(onUnlock = ::unlock) else DosisApp(AppGraph.journal)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (AppLock.shouldLock(this)) {
            locked = true
            unlock()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!locked) AppLock.onBackground()
    }

    private fun unlock() = AppLock.prompt(this) { locked = false }
}
