package bd.edu.ulab.mms.ui

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import bd.edu.ulab.mms.data.tr
import androidx.compose.material3.Icon as PlainIcon
import androidx.compose.material3.Text as PlainText

/** The app's own words, in the language chosen on this phone (data/Bangla.kt). What people wrote goes through [Raw]. */
@Composable
fun Text(
    text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, fontSize: TextUnit = TextUnit.Unspecified, fontWeight: FontWeight? = null, fontFamily: FontFamily? = null,
    textAlign: TextAlign? = null, lineHeight: TextUnit = TextUnit.Unspecified, overflow: TextOverflow = TextOverflow.Clip, softWrap: Boolean = true, maxLines: Int = Int.MAX_VALUE, minLines: Int = 1, style: TextStyle = LocalTextStyle.current, autoSize: TextAutoSize? = null,
) {
    val shown = tr(text)
    // Letters pushed together or apart, as in the headings, break up joined Bangla letters and cut the end off.
    val fit = if (shown.any { it in '\u0980'..'\u09FF' }) style.copy(letterSpacing = 0.sp) else style
    Raw(shown, modifier, color, fontSize, fontWeight, fontFamily, textAlign, lineHeight, overflow, softWrap, maxLines, minLines, fit, autoSize)
}

/** Exactly as written: exam questions and answers, code, journals, comments. */
@Composable
fun Raw(
    text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, fontSize: TextUnit = TextUnit.Unspecified, fontWeight: FontWeight? = null, fontFamily: FontFamily? = null,
    textAlign: TextAlign? = null, lineHeight: TextUnit = TextUnit.Unspecified, overflow: TextOverflow = TextOverflow.Clip, softWrap: Boolean = true, maxLines: Int = Int.MAX_VALUE, minLines: Int = 1, style: TextStyle = LocalTextStyle.current, autoSize: TextAutoSize? = null,
) = PlainText(text, modifier, color, fontSize = fontSize, fontWeight = fontWeight, fontFamily = fontFamily, textAlign = textAlign, lineHeight = lineHeight, overflow = overflow, softWrap = softWrap, maxLines = maxLines, minLines = minLines, style = style, autoSize = autoSize)

@Composable
fun Icon(image: ImageVector, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) = PlainIcon(image, contentDescription?.let(::tr), modifier, tint)
