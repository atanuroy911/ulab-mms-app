package bd.edu.ulab.mms.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.Proof
import bd.edu.ulab.mms.data.tr

val LocalProof = staticCompositionLocalOf<Proof> { error("Only inside MainActivity") }

/**
 * The app, or its lock. The pages are taken away and not just covered, since a sheet or a question would lie over the
 * cover; what was open and typed is kept, as when the phone is turned.
 */
@Composable
fun LockGate(content: @Composable () -> Unit) {
    val lock = App.of(LocalContext.current).lock
    val proof = LocalProof.current
    val locked by lock.locked.collectAsStateWithLifecycle()
    val pages = rememberSaveableStateHolder()
    if (!locked) return pages.SaveableStateProvider("pages") { content() }
    val ask = { proof.ask(tr("Open MMS"), lock::opened) }
    // Once: after turning it away, the button. (Asking at every return would ask again right after "Cancel".)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Unit) { lifecycle.withResumed { ask() } }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Logo(72)
        Text("MMS is locked", style = MaterialTheme.typography.headlineSmall)
        Text("Use your fingerprint or the phone's own lock.", textAlign = TextAlign.Center)
        Button(ask) { Icon(Icons.Outlined.Fingerprint, null); Text("  Unlock") }
    }
}
