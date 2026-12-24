package bd.edu.ulab.mms.data

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient

// Kept until the print window has its pages: a web view nobody holds is thrown away.
private var printing: WebView? = null

/** The phone's own print window (a printer, or Save as PDF) with a page the website made. Its scripts stay off. */
fun print(activity: Context, html: String, name: String) {
    val landscape = Regex("size\\s*:[^;}]*landscape").containsMatchIn(html)
    val view = WebView(activity)
    view.settings.apply { javaScriptEnabled = false; allowFileAccess = false; allowContentAccess = false; blockNetworkLoads = true }
    view.webViewClient = object : WebViewClient() {
        override fun onPageFinished(v: WebView, url: String?) {
            val paper = if (landscape) PrintAttributes.MediaSize.ISO_A4.asLandscape() else PrintAttributes.MediaSize.ISO_A4
            (activity.getSystemService(Context.PRINT_SERVICE) as PrintManager).print(name, v.createPrintDocumentAdapter(name), PrintAttributes.Builder().setMediaSize(paper).setMinMargins(PrintAttributes.Margins.NO_MARGINS).build())
        }
    }
    printing = view
    view.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
}
