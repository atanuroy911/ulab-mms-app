package bd.edu.ulab.mms.data

import android.app.Activity
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import bd.edu.ulab.mms.graphql.type.Role
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * For teachers who turned it on: the app opens with the fingerprint, face or lock of the phone itself. It locks when it
 * is started and after a minute away - not at once, or choosing a photo would lock it. Notifications have no marks in them.
 */
class Lock(private val session: SessionStore, private val keyguard: KeyguardManager, private val clock: () -> Long = SystemClock::elapsedRealtime) {
    private val _locked = MutableStateFlow(wanted)
    val locked: StateFlow<Boolean> = _locked
    private var leftAt: Long? = null

    /** A phone without a lock has nothing to ask for. Nobody can take that lock away without opening it first. */
    val possible get() = keyguard.isDeviceSecure
    private val wanted get() = session.lock && session.person.value?.role == Role.TEACHER && possible

    fun left() { if (leftAt == null) leftAt = clock() }

    fun back() {
        if (due(leftAt, clock()) && wanted) _locked.value = true
        leftAt = null
    }

    fun opened() { _locked.value = false }

    fun set(on: Boolean) { session.lock = on; _locked.value = false }

    companion object {
        private const val AWAY = 60_000L
        fun due(leftAt: Long?, now: Long) = leftAt != null && now - leftAt >= AWAY
    }
}

/** Asks the phone who is holding it. Made with the activity, since older phones answer through one of their own pages. */
class Proof(private val activity: ComponentActivity) {
    private var then: (() -> Unit)? = null
    private val page = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val go = then
        then = null
        if (r.resultCode == Activity.RESULT_OK) go?.invoke()
    }
    private var asking = false

    fun ask(title: String, onYes: () -> Unit) {
        if (asking) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            val intent = activity.getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent(title, null) ?: return onYes()
            then = onYes
            return page.launch(intent)
        }
        val prompt = BiometricPrompt.Builder(activity).setTitle(title).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
            else @Suppress("DEPRECATION") setDeviceCredentialAllowed(true)
        }.setConfirmationRequired(false).build()
        asking = true
        prompt.authenticate(CancellationSignal(), activity.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { asking = false; onYes() }
            // Turned away, or the phone was busy: the page keeps its button.
            override fun onAuthenticationError(code: Int, text: CharSequence) { asking = false }
        })
    }
}

/** What is on the page stays out of the list of open apps. Before Android 13 that takes screenshots with it. */
fun hideFromRecents(activity: Activity, hide: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) activity.setRecentsScreenshotEnabled(!hide)
    else if (hide) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
}
