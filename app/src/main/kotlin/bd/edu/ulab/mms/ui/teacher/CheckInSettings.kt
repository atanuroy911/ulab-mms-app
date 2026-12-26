package bd.edu.ulab.mms.ui.teacher

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import bd.edu.ulab.mms.ui.Icon
import bd.edu.ulab.mms.ui.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.*
import bd.edu.ulab.mms.graphql.*
import bd.edu.ulab.mms.graphql.fragment.*
import bd.edu.ulab.mms.graphql.type.*
import bd.edu.ulab.mms.ui.*
import bd.edu.ulab.mms.ui.Button
import bd.edu.ulab.mms.ui.OutlinedButton
import com.apollographql.apollo.api.Optional

/** How students check in: what the code does, whether the phone's place counts, and what late means. */
@Composable
fun CheckInSettingsPage(id: String, back: () -> Unit) {
    val loaded = rememberLoaded("checkin") { it.query(CheckInSettingsQuery(id)) }
    val now = loaded.data?.course?.checkIn?.checkInFields
    if (now == null) Page("Check-in settings", back) { m -> LoadedPage(loaded, m) { Gone() } } else CheckInForm(id, now, back)
}

private class Here(val lat: Double, val lng: Double, val within: Int)

@Composable
private fun CheckInForm(id: String, was: CheckInFields, back: () -> Unit) {
    val context = LocalContext.current
    val api = App.of(context).api
    val say = LocalSay.current
    val act = rememberAct()
    val finding = rememberAct()
    var live by rememberSaveable { mutableStateOf(was.liveCode) }
    var seconds by rememberSaveable { mutableIntStateOf(was.seconds) }
    var location by rememberSaveable { mutableStateOf(was.location) }
    var room by rememberSaveable { mutableStateOf(was.ownPlace) }
    var radius by rememberSaveable { mutableIntStateOf(was.radius) }
    var late by rememberSaveable { mutableIntStateOf(was.lateMinutes) }
    var loses by rememberSaveable { mutableIntStateOf(was.latePenalty) }
    var here by remember { mutableStateOf<Here?>(null) }
    fun find() = finding.run {
        val at = locate(context) ?: throw ApiException("Your phone didn't say where it is. Turn its location on, then try again near a window.")
        val within = at.accuracy.toInt()
        if (within > 150) throw ApiException("Your phone only knows it to about $within m. Try again near a window.")
        here = Here(at.latitude, at.longitude, within)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { find() }
    val changed = live != was.liveCode || seconds != was.seconds || location != was.location || radius != was.radius || late != was.lateMinutes || loses != was.latePenalty || room != was.ownPlace || here != null
    // A classroom needs its place once.
    val complete = !(location && room && !was.ownPlace && here == null)
    Page("Check-in settings", careful(changed, "The check-in settings are not saved.", back), bottom = {
        if (changed) SaveBar(if (complete) "Save" else "Set the classroom's place first", act.busy, complete) {
            act.run {
                api.change(SaveCheckInMutation(id, CheckInSettingsInput(
                    liveCode = Optional.present(live), seconds = Optional.present(seconds), location = Optional.present(location), radius = Optional.present(radius), lateMinutes = Optional.present(late), latePenalty = Optional.present(loses),
                    place = Optional.presentIfNotNull(here?.takeIf { room }?.let { PlaceInput(lat = it.lat, lng = it.lng) }), campus = Optional.presentIfNotNull(true.takeIf { !room && was.ownPlace }),
                )))
                say("Saved"); back()
            }
        }
    }) { m ->
        // Whatever the website has set stays a choice, also when it isn't one of the usual ones.
        fun some(now: Int, usual: List<Int>, name: (Int) -> String) = (usual + now).distinct().sorted().map { it to name(it) }
        CardList(m) {
            if (act.error != null) item { Wrong(act) }
            item { Heading("The code") }
            item {
                Block {
                    Toggle("The code keeps changing", live, "A photo of it sent to a friend stops working") { live = it }
                    if (live) Picker("New code every", some(was.seconds, listOf(15, 30, 60, 90)) { "$it seconds" }, seconds) { seconds = it }
                }
            }
            item { Heading("The place") }
            item {
                Block {
                    Toggle("Check that they are there", location, "The phone says where it is, only at check-in. One that is far away is marked for you to look at.") { location = it }
                    if (location) {
                        Choice(listOf(false to "On campus", true to "In this classroom"), room) { room = it }
                        if (room) {
                            Quiet(here?.let { "Your place is ready to save, exact to about ${it.within} m." } ?: if (was.ownPlace) "The classroom's place is saved." else "Stand in the classroom, then set it here.")
                            if (finding.error != null) Wrong(finding)
                            OutlinedButton({
                                if (has(context, Manifest.permission.ACCESS_FINE_LOCATION)) find() else ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                            }, Modifier.fillMaxWidth(), !finding.busy) { Icon(Icons.Outlined.MyLocation, null); Text(if (finding.busy) "  Finding you…" else if (was.ownPlace || here != null) "  Set it again from here" else "  I am in the classroom now") }
                        }
                        Picker("How far away is fine", some(was.radius, listOf(50, 100, 200, 500)) { "$it metres" }, radius) { radius = it }
                    }
                }
            }
            item { Heading("Coming late") }
            item {
                Block {
                    Picker("After you close the class", some(was.lateMinutes, listOf(0, 15, 30, 60)) { if (it == 0) "No extra time" else "$it more minutes, as late" }, late) { late = it }
                    Quiet("Until the class's set end time, checking in late works in any case.")
                    Picker("In the attendance mark, late counts as", some(was.latePenalty, listOf(0, 20, 50, 100)) { when (it) { 0 -> "A full class"; 100 -> "Absent"; else -> "${100 - it}% of a class" } }, loses) { loses = it }
                }
            }
        }
    }
}
