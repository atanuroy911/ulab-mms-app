package bd.edu.ulab.mms.ui

import bd.edu.ulab.mms.data.tr
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.*
import bd.edu.ulab.mms.graphql.*
import bd.edu.ulab.mms.graphql.fragment.*
import bd.edu.ulab.mms.graphql.type.*
import com.apollographql.apollo.api.Optional

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import java.io.ByteArrayOutputStream

private fun List<Offset>.path() = Path().also { p ->
    forEachIndexed { i, o -> if (i == 0) p.moveTo(o.x, o.y) else { val b = this[i - 1]; p.quadTo(b.x, b.y, (b.x + o.x) / 2, (b.y + o.y) / 2) } }
    lastOrNull()?.let { p.lineTo(it.x + 0.1f, it.y) }
}

/** For course files and reports. It is asked about each time something is printed, and only its owner can get it. */
@Composable
fun SignatureSheet(now: String?, close: () -> Unit, saved: () -> Unit) = Sheet("Your signature", close) {
    val context = LocalContext.current
    val api = App.of(context).api
    val say = LocalSay.current
    val act = rememberAct()
    var drawing by remember { mutableStateOf(now == null) }
    val lines = remember { mutableStateListOf<List<Offset>>() }
    var size by remember { mutableStateOf(0 to 0) }
    fun send(bytes: ByteArray, type: String) = act.run { api.change(SaveSignatureMutation(Optional.present("data:$type;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}"))); saved(); say("Signature saved"); close() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) act.run { val (bytes, type) = readPhoto(context, uri, 1200, png = true); api.change(SaveSignatureMutation(Optional.present("data:$type;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}"))); saved(); say("Signature saved"); close() }
    }
    Wrong(act)
    val paper = Modifier.fillMaxWidth().height(200.dp).clip(corner(14.dp)).background(Color.White).border(1.dp, MaterialTheme.colorScheme.outlineVariant, corner(14.dp))
    if (!drawing && now != null) {
        val image = remember(now) { Base64.decode(now.substringAfter(','), Base64.DEFAULT).let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
        Box(paper, Alignment.Center) { image?.let { Image(it, tr("Your signature"), Modifier.padding(16.dp).fillMaxSize(), contentScale = ContentScale.Fit) } }
        Quiet("You are asked each time whether to put it on what you print.")
        Button({ drawing = true }, Modifier.fillMaxWidth(), !act.busy) { Text("Change it") }
        TextButton({ act.run { api.change(SaveSignatureMutation(Optional.absent())); saved(); say("Signature removed"); close() } }, Modifier.fillMaxWidth(), !act.busy) { Text("Remove it", color = MaterialTheme.colorScheme.error) }
    } else {
        Quiet("Sign in the box with your finger.")
        androidx.compose.foundation.Canvas(paper.onSizeChanged { size = it.width to it.height }.semantics { contentDescription = tr("Box to sign in") }.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                lines += listOf(down.position)
                while (true) {
                    val e = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    e.consume()
                    if (!e.pressed) break
                    lines[lines.lastIndex] = lines.last() + e.historical.map { it.position } + e.position
                }
            }
        }) {
            // A line to sign on; it is not part of the picture.
            drawLine(Color(0xFFD0D5DB), Offset(24.dp.toPx(), this.size.height * 0.75f), Offset(this.size.width - 24.dp.toPx(), this.size.height * 0.75f), 1.dp.toPx())
            lines.forEach { drawPath(it.path().asComposePath(), Color.Black, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        }
        val pen = with(androidx.compose.ui.platform.LocalDensity.current) { 3.dp.toPx() }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton({ lines.clear() }, Modifier.weight(1f), lines.isNotEmpty() && !act.busy) { Text("Clear") }
            Button({
                val bitmap = Bitmap.createBitmap(size.first.coerceAtLeast(1), size.second.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap).apply { drawColor(android.graphics.Color.WHITE) }
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; style = Paint.Style.STROKE; strokeWidth = pen; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
                lines.forEach { canvas.drawPath(it.path(), paint) }
                send(ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray(), "image/png")
            }, Modifier.weight(1f), lines.isNotEmpty() && !act.busy) { Text(if (act.busy) "Saving…" else "Save") }
        }
        Link("Choose a picture of it instead") { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }
}
