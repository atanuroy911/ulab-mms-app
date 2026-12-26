package bd.edu.ulab.mms.ui.teacher

import bd.edu.ulab.mms.data.tr
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.CircularProgressIndicator
import bd.edu.ulab.mms.ui.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import bd.edu.ulab.mms.ui.corner
import bd.edu.ulab.mms.ui.OutlinedButton
import bd.edu.ulab.mms.ui.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.ApiException
import bd.edu.ulab.mms.graphql.CheckInCodeQuery
import bd.edu.ulab.mms.graphql.ClassDayRecordsQuery
import bd.edu.ulab.mms.graphql.DeleteClassMutation
import bd.edu.ulab.mms.graphql.SetAttendanceForAllMutation
import bd.edu.ulab.mms.graphql.SetAttendanceMutation
import bd.edu.ulab.mms.graphql.type.AttendanceStatus
import bd.edu.ulab.mms.ui.Ask
import bd.edu.ulab.mms.ui.Block
import bd.edu.ulab.mms.ui.CardList
import bd.edu.ulab.mms.ui.Figures
import bd.edu.ulab.mms.ui.Initials
import bd.edu.ulab.mms.ui.LoadedPage
import bd.edu.ulab.mms.ui.LocalSay
import bd.edu.ulab.mms.ui.Notice
import bd.edu.ulab.mms.ui.Page
import bd.edu.ulab.mms.ui.Quiet
import bd.edu.ulab.mms.ui.day
import bd.edu.ulab.mms.ui.good
import bd.edu.ulab.mms.ui.rememberAct
import bd.edu.ulab.mms.ui.rememberLoaded
import bd.edu.ulab.mms.ui.time
import bd.edu.ulab.mms.ui.warn
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.delay

/** One pixel per module; the screen scales it up sharply. The lowest correction gives the biggest dots: easier from the back row. */
private fun qr(text: String): Bitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 2, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L))
    val pixels = IntArray(m.width * m.height) { if (m[it % m.width, it / m.width]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    return Bitmap.createBitmap(pixels, m.width, m.height, Bitmap.Config.ARGB_8888)
}

/** The code students scan, full size and bright, with a live one renewed as it changes. */
@Composable
fun CodePage(courseId: String, back: () -> Unit) {
    val api = App.of(LocalContext.current).api
    val owner = LocalLifecycleOwner.current
    var course by remember { mutableStateOf<CheckInCodeQuery.Course?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                // Every few seconds for the count, and right as a live code changes.
                val wait = try {
                    val c = api.query(CheckInCodeQuery(courseId)).course
                    // The pages under this one show the count too, so they look again when it has moved.
                    if (course != null && c?.openClass != course?.openClass) api.changes.incrementAndGet()
                    course = c
                    error = if (c == null) "This course was not found." else null
                    minOf(5_000, (c?.checkInCode?.msLeft ?: 5_000) + 150)
                } catch (e: ApiException) {
                    error = e.message
                    3_000
                }
                delay(wait.toLong())
            }
        }
    }
    val window = LocalActivity.current?.window
    DisposableEffect(window) {
        val before = window?.attributes?.screenBrightness
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window?.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window?.attributes = window.attributes.apply { screenBrightness = before ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
        }
    }
    Page(course?.code ?: "Attendance code", back) { m ->
        Column(m.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
            val c = course
            val url = c?.checkInCode?.url
            error?.let { Notice(it) }
            when {
                c == null -> if (error == null) CircularProgressIndicator()
                c.openClass == null || url == null -> Text("No class is open.", style = MaterialTheme.typography.titleLarge)
                else -> {
                    val image = remember(url) { qr(url).asImageBitmap() }
                    Box(Modifier.widthIn(max = 480.dp).fillMaxWidth().aspectRatio(1f).clip(corner(16.dp)).background(Color.White)) {
                        Image(image, tr("Attendance code"), Modifier.fillMaxSize(), filterQuality = FilterQuality.None)
                    }
                    Text("${c.openClass.present + c.openClass.late} of ${c.studentCount} checked in", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    if (c.openClass.late > 0) Quiet("${c.openClass.late} late")
                    Quiet(if (c.checkInCode.live) "The code keeps changing, so a photo of it won't work for long." else "Scan with the app or the phone's camera.")
                }
            }
        }
    }
}

private val STATUSES = listOf(AttendanceStatus.PRESENT to "Present", AttendanceStatus.LATE to "Late", AttendanceStatus.ABSENT to "Absent")

/** One class: everyone, one tap each. */
@Composable
fun ClassPage(courseId: String, classId: String, back: () -> Unit) {
    val say = LocalSay.current
    val api = App.of(LocalContext.current).api
    val loaded = rememberLoaded("class") { a -> listOfNotNull(a.query(ClassDayRecordsQuery(courseId, classId)).course?.`class`?.classRecords) }
    val act = rememberAct()
    var everyone by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val k = loaded.data?.firstOrNull()
    Page(k?.let { day(it.day) } ?: "Class", back, actions = { if (k != null) IconButton({ deleting = true }, enabled = !act.busy) { Icon(Icons.Outlined.Delete, "Delete this class") } }) { m ->
        LoadedPage(loaded, m) { found ->
            val c = found.firstOrNull()
            CardList {
                if (c == null) {
                    item { Quiet("This class was not found.") }
                    return@CardList
                }
                item {
                    Block {
                        Figures(Triple("${c.present}", "Present", MaterialTheme.colorScheme.good), Triple("${c.late}", "Late", MaterialTheme.colorScheme.warn), Triple("${c.absent}", "Absent", MaterialTheme.colorScheme.error))
                        if (c.open) Quiet("This class is open: students can still check in.")
                        OutlinedButton(onClick = { everyone = true }, enabled = !act.busy, modifier = Modifier.fillMaxWidth()) { Text("Everyone present") }
                    }
                }
                act.error?.let { item { Notice(it.message.orEmpty()) } }
                items(c.records.size, { c.records[it].student.studentFields.recordId }) { i ->
                    val r = c.records[i]
                    val s = r.student.studentFields
                    Block {
                        androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Initials(s.name)
                            Column {
                                Text(s.name, fontWeight = FontWeight.Medium)
                                Quiet(listOfNotNull(s.studentId, if (r.selfCheckIn) r.at?.let { "checked in ${time(it)}" } else null, r.note).joinToString(" · "))
                            }
                        }
                        androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            STATUSES.forEach { (status, label) ->
                                val on = when (status) { AttendanceStatus.PRESENT -> MaterialTheme.colorScheme.good; AttendanceStatus.LATE -> MaterialTheme.colorScheme.warn; else -> MaterialTheme.colorScheme.error }
                                FilterChip(selected = r.status == status, modifier = Modifier.weight(1f), enabled = !act.busy, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = on.copy(alpha = 0.18f), selectedLabelColor = on), label = { Text(label, Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }, onClick = {
                                    if (r.status != status) act.run { loaded.set(listOf(api.change(SetAttendanceMutation(courseId, classId, s.recordId, status)).setAttendance.classRecords)) }
                                })
                            }
                        }
                    }
                }
            }
        }
    }
    if (deleting && k != null) Ask("Delete the class of ${day(k.day)}?", if (k.present + k.late + k.absent == 0) "Nobody is recorded in it yet." else "Its attendance goes for good: ${k.present + k.late} came, ${k.absent} didn't. Everyone's attendance is then counted without it.", "Delete", onNo = { deleting = false }, onYes = {
        deleting = false
        act.run { api.change(DeleteClassMutation(courseId, classId)); say("Deleted"); back() }
    })
    if (everyone) Ask("Mark everyone present?", "This replaces what is recorded for this class, also for those who are late or absent.", "Everyone present", onNo = { everyone = false }, onYes = {
        everyone = false
        act.run { loaded.set(listOf(api.change(SetAttendanceForAllMutation(courseId, classId, AttendanceStatus.PRESENT)).setAttendanceForAll.classRecords)) }
    })
}
