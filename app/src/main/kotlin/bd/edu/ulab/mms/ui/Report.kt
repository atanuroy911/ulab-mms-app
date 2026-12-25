package bd.edu.ulab.mms.ui

import android.os.Build
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.BuildConfig
import bd.edu.ulab.mms.graphql.ReportProblemMutation

/** Something is wrong, or could be better: it goes to the people who run the website. */
@Composable
fun ReportPage(back: () -> Unit) {
    val api = App.of(LocalContext.current).api
    val say = LocalSay.current
    val act = rememberAct()
    var idea by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    val about = "${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}"
    Page("Report a problem", careful(text.isNotBlank(), "What you wrote is not sent.", back), bottom = {
        SaveBar("Send", act.busy, text.trim().length >= 5) { act.run { api.change(ReportProblemMutation(idea, text.trim(), about)); say("Sent. Thank you!"); back() } }
    }) { m ->
        CardList(m) {
            if (act.error != null) item { Wrong(act) }
            item { Choice(listOf(false to "Something is wrong", true to "I have an idea"), idea) { idea = it } }
            item { TextBox(text, { text = it }, if (idea) "What would help?" else "What happened, and on which page?", Modifier.fillMaxWidth(), lines = 6, longest = 4000) }
            item { Quiet("It goes to the people who run ULAB MMS, with your name and email so that they can answer, and this: app $about.") }
        }
    }
}
