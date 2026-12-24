package bd.edu.ulab.mms.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import bd.edu.ulab.mms.data.ApiException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** One thing at a time that changes something: buttons wait for it, and what went wrong is shown. */
class Act(private val scope: CoroutineScope) {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<ApiException?>(null)

    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                block()
            } catch (e: ApiException) {
                error = e
            } finally {
                busy = false
            }
        }
    }
}

@Composable
fun rememberAct(): Act {
    val scope = rememberCoroutineScope()
    return remember { Act(scope) }
}
