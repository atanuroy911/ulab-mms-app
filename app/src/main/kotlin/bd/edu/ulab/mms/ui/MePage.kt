package bd.edu.ulab.mms.ui

import android.Manifest
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.outlined.MarkEmailRead
import bd.edu.ulab.mms.graphql.type.JournalEmails
import bd.edu.ulab.mms.graphql.SaveJournalEmailsMutation
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.BuildConfig
import bd.edu.ulab.mms.TodayWidget
import bd.edu.ulab.mms.data.ApiException
import bd.edu.ulab.mms.data.Look
import bd.edu.ulab.mms.data.NotificationWorker
import bd.edu.ulab.mms.data.Reminders
import bd.edu.ulab.mms.data.hideFromRecents
import bd.edu.ulab.mms.data.tr
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import bd.edu.ulab.mms.graphql.MeQuery
import bd.edu.ulab.mms.graphql.SignOutMutation
import bd.edu.ulab.mms.graphql.SignOutPhoneMutation
import bd.edu.ulab.mms.graphql.UpdateMeMutation
import bd.edu.ulab.mms.graphql.type.Role
import com.apollographql.apollo.api.Optional

private val DESIGNATIONS = listOf("Lecturer", "Senior Lecturer", "Assistant Professor", "Associate Professor", "Professor", "Adjunct Faculty", "Teaching Assistant")

/** Who is signed in, how the app looks, and where else they are signed in. */
@Composable
fun MePage(modifier: Modifier = Modifier, openReport: () -> Unit, openLook: () -> Unit) {
    val context = LocalContext.current
    val app = App.of(context)
    val say = LocalSay.current
    val web = rememberWeb()
    val person by app.session.person.collectAsStateWithLifecycle()
    val me = rememberLoaded("me") { it.query(MeQuery()).me }
    val act = rememberAct()
    val look by app.session.look.collectAsStateWithLifecycle()
    val newer = LocalAppInfo.current.let { app.updater.newer }
    val teacher = person?.role == Role.TEACHER
    var leaving by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var signing by remember { mutableStateOf(false) }
    var mailing by remember { mutableStateOf(false) }
    var notify by remember { mutableStateOf(NotificationWorker.canNotify(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notify = it }
    var remind by remember { mutableStateOf(app.session.remind) }
    val scope = rememberCoroutineScope()
    val proof = LocalProof.current
    val activity = LocalActivity.current
    var locks by remember { mutableStateOf(app.session.lock) }
    var news by remember { mutableStateOf(false) }
    var offer by remember { mutableStateOf(TodayWidget.canOffer(context)) }
    LifecycleResumeEffect(Unit) { notify = NotificationWorker.canNotify(context); offer = TodayWidget.canOffer(context); onPauseOrDispose {} }
    CardList(modifier) {
        item {
            Block {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Initials(person?.name.orEmpty(), 56)
                    Column {
                        Text(person?.name.orEmpty(), style = MaterialTheme.typography.titleLarge)
                        Quiet(person?.studentId?.let { "Student $it" } ?: me.data?.designation ?: "Teacher")
                    }
                }
            }
        }
        if (act.error != null) item { Wrong(act) }
        if (newer != null) item { UpdateBanner() }
        if (teacher) item {
            Items(
                Item(Icons.Outlined.Badge, "Name and designation", "As printed on forms and course files") { editing = true },
                Item(Icons.Outlined.Draw, "Signature", if (me.data?.signature != null) "Asked about each time you print" else "Not added yet") { if (me.data != null) signing = true },
                Item(Icons.Outlined.MarkEmailRead, "Journal emails", when (me.data?.journalEmails) { JournalEmails.EACH -> "For each journal a student sends"; JournalEmails.GROUP -> "When a whole group has written"; JournalEmails.OFF -> "Off"; else -> "About your capstone groups" }) { if (me.data != null) mailing = true },
            )
        }
        item { Heading("Appearance") }
        item { Choice(listOf(Look.DARK to "Dark", Look.LIGHT to "Light", Look.PHONE to "As the phone"), look) { app.session.setLook(it) } }
        item { Heading("Language") }
        item { LanguageChoice() }
        item { Items(Item(Icons.Outlined.Palette, "Colours and design", "${LocalShown.current.skin.name} · accent, background, icons", onClick = openLook)) }
        item { Heading("App") }
        if (offer) item { Items(Item(Icons.Outlined.Widgets, "Today's classes on your home screen", "Add the widget: one tap to a class") { TodayWidget.offer(context) }) }
        item {
            Items(
                Item(Icons.Outlined.Notifications, "Notifications", if (notify) { if (teacher) "On: what starts waiting for you" else "On" } else "Off - tap to turn on") {
                    if (!notify && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && app.session.askedNotify.not()) { app.session.askedNotify = true; ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                },
                Item(Icons.Outlined.Alarm, "Class reminders", if (!remind) "Off" else if (notify) "On: about 15 minutes before a class" else "Needs notifications") {
                    remind = !remind; app.session.remind = remind
                    scope.launch { Reminders.plan(app) }
                },
                *(if (teacher) arrayOf(Item(Icons.Outlined.Fingerprint, "App lock", if (!app.lock.possible) "Needs a screen lock on this phone" else if (locks) "On: your fingerprint or the phone's lock" else "Off") {
                    if (!app.lock.possible) context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                    // Also to turn it off, or whoever holds the open app could.
                    else proof.ask(tr(if (locks) "Turn the app lock off" else "Turn the app lock on")) {
                        locks = !locks; app.lock.set(locks); activity?.let { hideFromRecents(it, locks) }
                    }
                }) else emptyArray()),
                Item(Icons.Outlined.SystemUpdate, "Check for updates", "You have version ${BuildConfig.VERSION_NAME}") {
                    act.run { app.updater.check(now = true); say(app.updater.newer?.let { "Version $it is ready" } ?: "You have the newest version") }
                },
                Item(Icons.Outlined.AutoAwesome, "What's new", "What the last versions brought") { news = true },
                Item(Icons.Outlined.BugReport, "Report a problem", "Or tell us what would help", onClick = openReport),
                Item(Icons.Outlined.Settings, if (teacher) "More settings" else "The website", if (teacher) "Security, passkeys, AI assistants" else "The same account, in the browser", web = true) { web(if (teacher) "/settings" else "/student/dashboard") },
            )
        }
        item { Heading("Signed in on") }
        item {
            Block {
                val list = me.data?.phones?.map { it.phoneFields }
                if (list == null) Quiet(me.error ?: "Loading…")
                list?.forEach { p ->
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        IconSpot(Icons.Outlined.Smartphone, size = 40)
                        Line(p.device, if (p.current) "This phone" else "", Modifier.weight(1f), detail = "Last used ${moment(p.lastUsedAt)}")
                        if (!p.current) TextButton(enabled = !act.busy, onClick = { act.run { app.api.change(SignOutPhoneMutation(p.id)); me.refresh(); say("Signed out there") } }) { Text("Sign out") }
                    }
                }
            }
        }
        item { OutlinedButton(onClick = { leaving = true }, enabled = !act.busy, modifier = Modifier.fillMaxWidth()) { Text("Sign out", color = MaterialTheme.colorScheme.error) } }
        item { Quiet("Version ${BuildConfig.VERSION_NAME}", Modifier.fillMaxWidth(), TextAlign.Center) }
    }
    if (news) NewsAll(teacher) { news = false }
    if (editing) Sheet("Name and designation", { editing = false }) {
        var name by remember { mutableStateOf(person?.name.orEmpty()) }
        var designation by remember { mutableStateOf(me.data?.designation.orEmpty()) }
        val save = rememberAct()
        Wrong(save)
        Field("Name", name, wrong = name.isBlank()) { name = it }
        Picker("Designation", (listOf("") + DESIGNATIONS + designation).distinct().map { it to it.ifEmpty { "None" } }, designation) { designation = it }
        Button({
            save.run {
                val now = app.api.change(UpdateMeMutation(Optional.present(name.trim()), Optional.present(designation))).updateMe
                app.session.rename(now.name); me.refresh(); editing = false; say("Saved")
            }
        }, Modifier.fillMaxWidth(), name.isNotBlank() && !save.busy) { Text("Save") }
    }
    if (signing) SignatureSheet(me.data?.signature, { signing = false }) { me.refresh(pulled = true) }
    if (mailing) Sheet("Emails about journals", { mailing = false }) {
        Wrong(act)
        listOf(Triple(JournalEmails.EACH, "Each journal", "One email whenever a student sends theirs"), Triple(JournalEmails.GROUP, "Whole group", "Once everyone in a group has written"), Triple(JournalEmails.OFF, "Off", "Journals to review still show in the app")).forEach { (v, title, detail) ->
            val on = me.data?.journalEmails == v
            Block(onClick = { act.run { app.api.change(SaveJournalEmailsMutation(v)); me.refresh(pulled = true); mailing = false; say("Saved") } }, color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer) { Text(title, fontWeight = FontWeight.Medium); Quiet(detail) }
        }
    }
    if (leaving) {
        val waiting by app.unsent.all.collectAsStateWithLifecycle()
        Ask("Sign out?", if (waiting.empty) "You will need to sign in again to use the app on this phone." else "Marks or attendance on this phone have not been sent yet. Signing out deletes them.", "Sign out", onNo = { leaving = false }, onYes = {
            leaving = false
            act.run {
                // Without a connection the phone still forgets everything; the server's side runs out on its own.
                try { app.api.change(SignOutMutation()) } catch (e: ApiException) { if (!e.offline && e.code != ApiException.SIGNED_OUT) throw e }
                app.unsent.forget()
                app.session.clear()
            }
        })
    }
}
