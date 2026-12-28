package bd.edu.ulab.mms.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.Api
import bd.edu.ulab.mms.data.ApiException
import bd.edu.ulab.mms.data.OldIsFine
import bd.edu.ulab.mms.data.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

/** What a page shows, kept while the page is in the back stack; loads again when it may be out of date. */
class Loaded<T : Any>(private val api: Api, private val keptFirst: Boolean = true, private val load: suspend (Api) -> T) : ViewModel() {
    var data by mutableStateOf<T?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    /** Null: this is new. Otherwise it is what was here then: the newest is still on its way, or there is no connection ([offline]). */
    var old by mutableStateOf<Long?>(null)
        private set
    var offline by mutableStateOf(false)
        private set
    var pulling by mutableStateOf(false)
        private set
    private var job: Job? = null
    private var at = 0L
    private var changes = -1

    // At once, not first when the page is resumed: that is only after it has slid in.
    init { refresh() }

    fun onResume() {
        if (changes != api.changes.get() || System.currentTimeMillis() - at > 60_000) refresh()
    }

    fun refresh(pulled: Boolean = false) {
        if (job?.isActive == true && !pulled) return
        job?.cancel()
        pulling = pulled
        job = viewModelScope.launch {
            val before = api.changes.get()
            // What this page showed last time, at once; whichever is there first, the newest wins.
            val first = if (keptFirst && data == null) launch { showKept() } else null
            try {
                val fine = OldIsFine()
                val got = withContext(fine) { load(api) }
                first?.cancel()
                // Without a connection the page keeps what it shows: that is at least as new.
                if (fine.at == null || data == null) data = got
                if (fine.at == null) { error = null; old = null; at = System.currentTimeMillis(); changes = before }
                else if (old == null) old = fine.at?.coerceAtLeast(at)
                offline = fine.at != null
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                error = e.message
            } finally {
                pulling = false
            }
        }
    }

    private suspend fun showKept() {
        val fine = OldIsFine(only = true)
        val got = try { withContext(fine) { load(api) } } catch (_: ApiException) { return }
        if (data == null) { old = fine.at; data = got }
    }

    /** Waits until the newest is here, or is not coming. */
    suspend fun settle() { job?.join() }

    /** A change's own answer, shown at once. */
    fun set(new: T) {
        data = new
        error = null
        old = null
        offline = false
        at = System.currentTimeMillis()
        changes = api.changes.get()
    }
}

/** [keptFirst]: false for a page whose form starts from what it loads, which must never be an older answer. */
@Composable
fun <T : Any> rememberLoaded(key: String, keptFirst: Boolean = true, load: suspend (Api) -> T): Loaded<T> {
    val api = App.of(LocalContext.current).api
    val loaded = viewModel(key = key) { Loaded(api, keptFirst, load) }
    LifecycleResumeEffect(key) {
        loaded.onResume()
        onPauseOrDispose {}
    }
    return loaded
}

/** A thin line at the top: this is from last time, and the newest is on its way. */
@Composable
private fun Updating() = LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp).semantics { contentDescription = tr("Updating") })

/** The page once there is something to show; pull down to load again. What was loaded stays when that fails. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T : Any> LoadedPage(loaded: Loaded<T>, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    PullToRefreshBox(isRefreshing = loaded.pulling, onRefresh = { loaded.refresh(pulled = true) }, modifier = modifier.fillMaxSize()) {
        val data = loaded.data
        val error = loaded.error
        when {
            data != null -> Column(Modifier.fillMaxSize()) {
                val old = loaded.old
                old?.takeIf { loaded.offline }?.let { Offline("No connection. This is from ${moment(Instant.ofEpochMilli(it).toString())}.") }
                if (error != null) Notice("$error Showing what was here before.", Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                content(data)
            }
            error != null -> Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                IconSpot(Icons.Outlined.CloudOff, size = 72)
                Text(error, textAlign = TextAlign.Center)
                Button(onClick = { loaded.refresh() }) { Text("Try again") }
            }
            else -> Skeleton()
        }
        // Over the page, which doesn't move when it goes.
        if (data != null && loaded.old != null && !loaded.offline && error == null) Updating()
    }
}
