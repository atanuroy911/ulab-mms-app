package bd.edu.ulab.mms.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

// What a form is made of, the same everywhere: a box to type in, a list to choose from, a switch, and
// one button at the bottom that saves.

/**
 * What is being typed, kept by the field itself. The page is told of every change and may set another text, but a page that is a
 * moment behind can't put old text back over new: with a plain value that loses letters whenever the phone is slow.
 */
@Composable
fun typing(value: String, onChange: (String) -> Unit): TextFieldState {
    val state = remember { TextFieldState(value) }
    val tell by rememberUpdatedState(onChange)
    // Told to the page and not come back from it yet, oldest first.
    val told = remember { mutableListOf(value) }
    fun tellNow() { val now = state.text.toString(); if (now != told.last()) { told += now; tell(now) } }
    LaunchedEffect(state) { snapshotFlow { state.text.toString() }.collect { tellNow() } }
    LaunchedEffect(value) {
        val at = told.lastIndexOf(value)
        if (at >= 0) repeat(at) { told.removeAt(0) } else { told.clear(); told += value; state.setTextAndPlaceCursorAtEnd(value) }
    }
    DisposableEffect(state) { onDispose { tellNow() } }
    return state
}

/** Every box to type in. */
@Composable
fun TextBox(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier.fillMaxWidth(), lines: Int = 1, longest: Int? = null, wrong: Boolean = false,
    hint: String? = null, example: String? = null, icon: ImageVector? = null, keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) = OutlinedTextField(
    typing(value, onChange), modifier, label = { Text(label) }, isError = wrong, keyboardOptions = keyboardOptions,
    lineLimits = if (lines == 1) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(lines),
    inputTransformation = longest?.let { InputTransformation.maxLength(it) }, supportingText = hint?.let { { Text(it) } }, placeholder = example?.let { { Text(it) } },
    leadingIcon = icon?.let { { Icon(it, null) } },
)

@Composable
fun Field(label: String, value: String, modifier: Modifier = Modifier, hint: String? = null, wrong: Boolean = false, decimal: Boolean = false, lines: Int = 1, onChange: (String) -> Unit) =
    TextBox(
        value, onChange, label, modifier.fillMaxWidth(), lines, wrong = wrong, hint = hint,
        keyboardOptions = if (decimal) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )

/** A chosen chip is plainly chosen, in light too. */
@Composable
fun chosenColors() = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = MaterialTheme.colorScheme.onPrimary)

@Composable
fun <T> Picker(label: String, options: List<Pair<T, String>>, chosen: T, modifier: Modifier = Modifier, onChoose: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val now = options.find { it.first == chosen }?.second.orEmpty()
    Box(modifier.fillMaxWidth()) {
        OutlinedTextField(value = now, onValueChange = {}, modifier = Modifier.fillMaxWidth(), readOnly = true, singleLine = true, label = { Text(label) }, trailingIcon = { Icon(Icons.Outlined.ExpandMore, null) })
        // The whole box opens the list, not only its arrow.
        Box(Modifier.matchParentSize().clickable(onClickLabel = "Choose", role = Role.DropdownList) { open = true }.semantics { contentDescription = "$label: $now" })
        DropdownMenu(open, { open = false }) { options.forEach { (v, text) -> DropdownMenuItem({ Text(text) }, { open = false; onChoose(v) }) } }
    }
}

@Composable
fun Toggle(title: String, on: Boolean, detail: String? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(value = on, enabled = enabled, role = Role.Switch, onValueChange = onChange).padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title); if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Switch(on, null, enabled = enabled)
    }

/** The one thing a form is for, always in reach above the keyboard. */
@Composable
fun SaveBar(text: String, busy: Boolean, enabled: Boolean = true, onClick: () -> Unit) = Surface(color = pageColor, contentColor = MaterialTheme.colorScheme.onBackground) {
    Button(onClick, Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 10.dp), enabled && !busy) {
        if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

/** A few choices or a short form over the page, without leaving it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(title: String, onClose: () -> Unit, content: @Composable () -> Unit) = ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(true), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp), Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        content()
    }
}

/** What went wrong with the last change, if anything did. */
@Composable
fun Wrong(act: Act) { act.error?.let { Notice(it.message.orEmpty()) } }

/** "12.5" typed on any keyboard; null when it isn't a number. */
fun typed(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
