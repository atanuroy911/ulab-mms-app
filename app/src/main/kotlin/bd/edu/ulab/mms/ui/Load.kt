package bd.edu.ulab.mms.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.Api
import bd.edu.ulab.mms.data.ApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What a page shows, kept while the page is in the back stack; loads again when it may be out of date. */
class Loaded<T : Any>(private val api: Api, private val load: suspend (Api) -> T) : ViewModel() {
    var data by mutableStateOf<T?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var pulling by mutableStateOf(false)
        private set
    private var job: Job? = null
    private var at = 0L
    private var changes = -1

    fun onResume() {
        if (changes != api.changes.get() || System.currentTimeMillis() - at > 60_000) refresh()
    }

    fun refresh(pulled: Boolean = false) {
        if (job?.isActive == true && !pulled) return
        job?.cancel()
        pulling = pulled
        job = viewModelScope.launch {
            val before = api.changes.get()
            try {
                data = load(api)
                error = null
                at = System.currentTimeMillis()
                changes = before
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                error = e.message
            } finally {
                pulling = false
            }
        }
    }

    /** A change's own answer, shown at once. */
    fun set(new: T) {
        data = new
        error = null
        at = System.currentTimeMillis()
        changes = api.changes.get()
    }
}

@Composable
fun <T : Any> rememberLoaded(key: String, load: suspend (Api) -> T): Loaded<T> {
    val api = App.of(LocalContext.current).api
    val loaded = viewModel(key = key) { Loaded(api, load) }
    LifecycleResumeEffect(key) {
        loaded.onResume()
        onPauseOrDispose {}
    }
    return loaded
}

/** The page once there is something to show; pull down to load again. What was loaded stays when that fails. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T : Any> LoadedPage(loaded: Loaded<T>, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    PullToRefreshBox(isRefreshing = loaded.pulling, onRefresh = { loaded.refresh(pulled = true) }, modifier = modifier.fillMaxSize()) {
        val data = loaded.data
        val error = loaded.error
        when {
            data != null -> Column(Modifier.fillMaxSize()) {
                if (error != null) Notice("$error Showing what was here before.", Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                content(data)
            }
            error != null -> Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(error, textAlign = TextAlign.Center)
                Button(onClick = { loaded.refresh() }) { Text("Try again") }
            }
            else -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        }
    }
}
