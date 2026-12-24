package bd.edu.ulab.mms.ui.student

import bd.edu.ulab.mms.ui.LocalTabsHeight
import androidx.compose.foundation.background
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.provider.Settings
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import bd.edu.ulab.mms.ui.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.ApiException
import bd.edu.ulab.mms.data.CheckInLink
import bd.edu.ulab.mms.graphql.CheckInInfoQuery
import bd.edu.ulab.mms.graphql.CheckInMutation
import bd.edu.ulab.mms.graphql.type.LocationInput
import bd.edu.ulab.mms.ui.Page
import bd.edu.ulab.mms.ui.Quiet
import bd.edu.ulab.mms.ui.good
import bd.edu.ulab.mms.ui.time
import com.apollographql.apollo.api.Optional
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

private sealed interface Scan {
    data object Looking : Scan
    data class Working(val what: String) : Scan
    data class Done(val course: String, val message: String, val late: Boolean) : Scan
    data class Failed(val message: String) : Scan
}

private fun has(context: Context, permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

/** Point the phone at the code on the screen; the rest happens on its own. */
@Composable
fun CheckInPage(onDone: () -> Unit) = Page("Check in", null) { m ->
    val context = LocalContext.current
    val app = App.of(context)
    val scope = rememberCoroutineScope()
    var scan by remember { mutableStateOf<Scan>(Scan.Looking) }
    var camera by remember { mutableStateOf(has(context, Manifest.permission.CAMERA)) }
    var refused by remember { mutableStateOf(false) }
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { camera = it; refused = !it }
    LifecycleResumeEffect(Unit) {
        camera = has(context, Manifest.permission.CAMERA) // It may have been allowed in Settings.
        onPauseOrDispose {}
    }
    var locationAnswer by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { locationAnswer?.complete(Unit) }

    fun found(text: String) {
        if (scan != Scan.Looking) return
        val link = CheckInLink.parse(text)
        if (link == null) {
            scan = Scan.Failed("That isn't an attendance code. Scan the one your teacher is showing.")
            return
        }
        scan = Scan.Working("Checking in…")
        scope.launch {
            scan = try {
                val info = app.api.query(CheckInInfoQuery(link.courseId)).checkInInfo
                var where: Location? = null
                if (info.open && info.needsLocation) {
                    scan = Scan.Working("This class checks that you are there. Finding your location…")
                    if (!has(context, Manifest.permission.ACCESS_FINE_LOCATION)) {
                        val answer = CompletableDeferred<Unit>().also { locationAnswer = it }
                        askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        answer.await()
                    }
                    // Without one the check-in still counts, and the teacher sees that there was none.
                    where = locate(context)
                }
                val r = app.api.change(
                    CheckInMutation(link.courseId, Optional.presentIfNotNull(link.token), Optional.presentIfNotNull(where?.let { LocationInput(lat = it.latitude, lng = it.longitude, accuracy = it.accuracy.toDouble()) })),
                ).checkIn
                Scan.Done("${info.code} ${info.name}", if (r.already) "You were already checked in${r.at?.let { " at ${time(it)}" }.orEmpty()}." else if (r.late) "You are checked in, as late." else "You are checked in.", r.late)
            } catch (e: ApiException) {
                Scan.Failed(e.message.orEmpty())
            }
        }
    }

    when (val s = scan) {
        Scan.Looking -> if (camera) {
            Box(m.fillMaxSize()) {
                Scanner(::found)
                Column(Modifier.fillMaxSize().padding(bottom = LocalTabsHeight.current), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                    Box(Modifier.size(260.dp).border(3.dp, Color.White, RoundedCornerShape(24.dp)))
                    Text(
                        "Point at the attendance code on the screen", Modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 14.dp, vertical = 8.dp),
                        color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                    )
                }
            }
        } else Middle(m) {
            Text("Scan the code to check in", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text("The camera is used only to read the attendance code your teacher shows.", textAlign = TextAlign.Center)
            Button(onClick = { askCamera.launch(Manifest.permission.CAMERA) }) { Text("Allow the camera") }
            if (refused) TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }) { Text("Open Settings") }
        }
        is Scan.Working -> Middle(m) { CircularProgressIndicator(); Text(s.what, textAlign = TextAlign.Center) }
        is Scan.Done -> Middle(m) {
            Icon(Icons.Outlined.CheckCircle, null, Modifier.size(96.dp), tint = MaterialTheme.colorScheme.good)
            Text(s.message, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Quiet(s.course)
            Button(onClick = onDone) { Text("Done") }
        }
        is Scan.Failed -> Middle(m) {
            Text("Not checked in", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text(s.message, textAlign = TextAlign.Center)
            Button(onClick = { scan = Scan.Looking }) { Text("Scan again") }
        }
    }
}

@Composable
private fun Middle(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxSize().padding(bottom = LocalTabsHeight.current).padding(32.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally, content)

/** The camera, reading QR codes on the phone itself. */
@Composable
private fun Scanner(onText: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val found by rememberUpdatedState(onText)
    val view = remember { PreviewView(context) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    var failed by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }
    LaunchedEffect(owner) {
        val provider = ProcessCameraProvider.awaitInstance(context)
        val preview = Preview.Builder().build().apply { surfaceProvider = view.surfaceProvider }
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setResolutionSelector(ResolutionSelector.Builder().setResolutionStrategy(ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build())
            .build()
        val reader = MultiFormatReader().apply { setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.TRY_HARDER to true)) }
        analysis.setAnalyzer(executor) { image -> image.use { frame -> read(reader, frame)?.let { text -> ContextCompat.getMainExecutor(context).execute { found(text) } } } }
        try {
            provider.unbindAll()
            val selector = if (provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
            provider.bindToLifecycle(owner, selector, preview, analysis)
            kotlinx.coroutines.awaitCancellation()
        } catch (_: IllegalArgumentException) {
            failed = true
        } finally {
            provider.unbind(preview, analysis)
        }
    }
    AndroidView({ view }, Modifier.fillMaxSize())
    if (failed) Middle(Modifier) { Text("The camera could not be opened. You can also scan the code with the phone's own camera app.", textAlign = TextAlign.Center) }
}

/** The text of a QR code in this frame. Only brightness is needed: the first plane. */
private fun read(reader: MultiFormatReader, image: ImageProxy): String? {
    val plane = image.planes[0]
    val bytes = ByteArray(plane.buffer.remaining()).also(plane.buffer::get)
    // The last row may be shorter than the row stride.
    val full = if (bytes.size < plane.rowStride * image.height) bytes.copyOf(plane.rowStride * image.height) else bytes
    val source = PlanarYUVLuminanceSource(full, plane.rowStride, image.height, 0, 0, image.width, image.height, false)
    return try {
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
    } catch (_: NotFoundException) {
        null
    } finally {
        reader.reset()
    }
}

/** Where the phone is, or null when it won't say in time (the live code would run out). */
@SuppressLint("MissingPermission")
private suspend fun locate(context: Context): Location? {
    if (!has(context, Manifest.permission.ACCESS_FINE_LOCATION) && !has(context, Manifest.permission.ACCESS_COARSE_LOCATION)) return null
    val manager = context.getSystemService(LocationManager::class.java)
    val on = manager.getProviders(true)
    val provider = listOfNotNull(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LocationManager.FUSED_PROVIDER else null, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).firstOrNull { it in on } ?: return null
    return withTimeoutOrNull(8_000) {
        suspendCancellableCoroutine { next ->
            val cancel = CancellationSignal()
            next.invokeOnCancellation { cancel.cancel() }
            try {
                LocationManagerCompat.getCurrentLocation(manager, provider, cancel, ContextCompat.getMainExecutor(context)) { if (next.isActive) next.resume(it) }
            } catch (_: SecurityException) {
                next.resume(null)
            }
        }
    }
}
