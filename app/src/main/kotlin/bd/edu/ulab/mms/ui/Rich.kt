package bd.edu.ulab.mms.ui

import bd.edu.ulab.mms.data.tr
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.ApiException
import bd.edu.ulab.mms.data.sharedFile
import bd.edu.ulab.mms.graphql.fragment.Rich
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun Color.css() = String.format("#%06X", toArgb() and 0xFFFFFF)

/**
 * Words with maths, code, a table or a list in them. Plain words are plain text; the rest is the website's
 * own HTML (its server cleans it), shown without scripts, links or anything from the network.
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun RichText(t: Rich, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current) {
    val html = t.html ?: return Text(t.text, modifier, style = style)
    val text = LocalContentColor.current.css()
    val soft = MaterialTheme.colorScheme.surfaceContainer.css()
    val line = MaterialTheme.colorScheme.outlineVariant.css()
    val size = if (style.fontSize.isSp) style.fontSize.value else 16f
    val page = remember(html, text, soft, size) {
        """<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width"><link rel="stylesheet" href="katex.min.css"><style>
@font-face{font-family:Geist;src:url(file:///android_res/font/geist.ttf);font-weight:100 900}
html,body{margin:0;padding:0;background:transparent}body{padding:5px 0 3px;font:${style.fontWeight?.weight ?: 400} ${size}px/1.5 Geist,sans-serif;color:$text;overflow-wrap:anywhere;-webkit-user-select:none}
p,ul,ol,pre,table{margin:0 0 10px}:last-child{margin-bottom:0}ul,ol{padding-left:22px}pre{background:$soft;border-radius:10px;padding:10px 12px;overflow-x:auto;font-size:.88em}code{font-family:monospace;background:$soft;border-radius:4px;padding:0 3px}pre code{padding:0;background:none}
table{border-collapse:collapse;display:block;overflow-x:auto}td,th{border:1px solid $line;padding:5px 9px;text-align:left}.katex{overflow-wrap:normal}.katex-display{overflow-x:auto;overflow-y:hidden;margin:6px 0}h1,h2,h3,h4{font-size:1.05em;margin:0 0 8px}hr{border:0;border-top:1px solid $line}
</style><body>$html"""
    }
    Box(modifier.fillMaxWidth().semantics { contentDescription = t.text }) {
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    settings.apply { javaScriptEnabled = false; blockNetworkLoads = true; allowContentAccess = false; textZoom = (resources.configuration.fontScale * 100).toInt() }
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    isVerticalScrollBarEnabled = false
                    isLongClickable = false
                    setOnLongClickListener { true }
                    isHapticFeedbackEnabled = false
                }
            },
            modifier = Modifier.fillMaxWidth(),
            update = { v -> if (v.tag != page) { v.tag = page; v.loadDataWithBaseURL("file:///android_asset/exam/", page, "text/html", "utf-8", null) } },
            onRelease = { it.destroy() },
        )
    }
}

// ------------------------------------------------------------------ pictures in answers

/** Fetched once with the person's own sign-in; tap to see it large. */
@Composable
fun ExamPicture(id: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val api = App.of(context).api
    var problem by remember(id) { mutableStateOf<String?>(null) }
    var large by remember(id) { mutableStateOf(false) }
    val image by produceState<ImageBitmap?>(null, id) {
        try {
            val file = sharedFile(context, "exam-$id.webp")
            if (!file.exists()) api.download("/api/app/files?file=exam-picture&id=$id", file)
            value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }
            if (value == null) problem = "The picture could not be shown."
        } catch (e: ApiException) {
            problem = e.message
        }
    }
    val shown = image
    Box(modifier.fillMaxWidth().heightIn(min = 80.dp).clip(corner(12.dp)).background(MaterialTheme.colorScheme.surfaceContainer), Alignment.Center) {
        if (shown != null) Image(shown, tr("Picture in the answer"), Modifier.fillMaxWidth().then(if (large) Modifier else Modifier.height(220.dp)).clickable(onClickLabel = tr(if (large) "Smaller" else "Larger")) { large = !large }, contentScale = if (large) ContentScale.FillWidth else ContentScale.Fit)
        else Quiet(problem ?: "Loading the picture…")
    }
}

/** A photo small enough to send on a phone connection, the right way up. The server makes it smaller still. */
suspend fun readPhoto(context: android.content.Context, uri: Uri, side: Int = 2000, png: Boolean = false): Pair<ByteArray, String> = withContext(Dispatchers.IO) {
    try {
        val format = if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return@withContext context.contentResolver.openInputStream(uri)!!.use { it.readBytes() } to (context.contentResolver.getType(uri) ?: "image/jpeg")
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
            val most = maxOf(info.size.width, info.size.height)
            if (most > side) d.setTargetSize((info.size.width.toLong() * side / most).toInt().coerceAtLeast(1), (info.size.height.toLong() * side / most).toInt().coerceAtLeast(1))
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        ByteArrayOutputStream().also { bitmap.compress(format, 85, it) }.toByteArray() to if (png) "image/png" else "image/jpeg"
    } catch (_: java.io.IOException) {
        throw ApiException("That picture could not be read. Try another.")
    } catch (_: SecurityException) {
        throw ApiException("That picture could not be read. Try another.")
    }
}
