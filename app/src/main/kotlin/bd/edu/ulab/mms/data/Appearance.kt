package bd.edu.ulab.mms.data

import bd.edu.ulab.mms.graphql.MyAppearanceQuery
import bd.edu.ulab.mms.graphql.SaveAppearanceMutation
import bd.edu.ulab.mms.graphql.fragment.AppearanceFields
import bd.edu.ulab.mms.graphql.type.AppearanceInput
import com.apollographql.apollo.api.Optional
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** How the website and the app look (ids as in the website's lib/appearance.ts). [shown] is what an admin's switches make of [design]. */
data class Appearance(
    val palette: String = "ocean", val hue: Int = 240, val design: String = "classic", val icons: String = "plain", val wallpaper: String = "none", val glass: Boolean = false,
    val shown: String = "classic", val designs: List<String> = emptyList(),
) {
    fun json(): String = JSONObject().put("palette", palette).put("hue", hue).put("design", design).put("icons", icons).put("wallpaper", wallpaper).put("glass", glass).put("shown", shown).put("designs", JSONArray(designs)).toString()

    companion object {
        fun of(text: String?) = try {
            JSONObject(text!!).run { Appearance(getString("palette"), getInt("hue"), getString("design"), getString("icons"), getString("wallpaper"), getBoolean("glass"), getString("shown"), getJSONArray("designs").let { a -> List(a.length()) { a.getString(it) } }) }
        } catch (_: Exception) {
            Appearance()
        }
    }
}

private fun AppearanceFields.here() = Appearance(palette, hue ?: 240, design, icons, wallpaper, glass, shownDesign, designs)

/** The look follows the account: shown at once here, then kept there. A choice made offline is sent the next time. */
class Looks(private val session: SessionStore, private val api: Api) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var sending: Job? = null
    private val _unsaved = MutableStateFlow(false)

    /** The last choice could not be sent. */
    val unsaved: StateFlow<Boolean> = _unsaved

    fun choose(a: Appearance) {
        // An admin's design for everyone stays; otherwise the choice shows.
        val forced = a.designs.size == 1
        session.setAppearance(a.copy(shown = if (forced) a.shown else a.design), sent = false)
        send(wait = 700)
    }

    /** As it is on the account now, e.g. changed on the website. */
    fun refresh() {
        if (session.tokens == null) return
        if (!session.appearanceSent) return send(wait = 0)
        scope.launch {
            try {
                val a = api.query(MyAppearanceQuery()).me.appearance.appearanceFields.here()
                if (session.appearanceSent && session.tokens != null) session.setAppearance(a, sent = true)
            } catch (_: ApiException) {
                // As it was.
            }
        }
    }

    private fun send(wait: Long) {
        sending?.cancel()
        sending = scope.launch {
            delay(wait)
            val a = session.appearance.value
            try {
                val saved = api.change(SaveAppearanceMutation(AppearanceInput(palette = a.palette, hue = Optional.present(a.hue), design = a.design, icons = a.icons, wallpaper = a.wallpaper, glass = a.glass))).saveAppearance.appearanceFields.here()
                if (session.tokens != null) session.setAppearance(saved.copy(hue = a.hue), sent = true)
                _unsaved.value = false
            } catch (_: ApiException) {
                _unsaved.value = true
            }
        }
    }
}
