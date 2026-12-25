package bd.edu.ulab.mms.ui.teacher

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.dp
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.*
import bd.edu.ulab.mms.graphql.*
import bd.edu.ulab.mms.graphql.fragment.*
import bd.edu.ulab.mms.graphql.type.*
import bd.edu.ulab.mms.ui.*
import bd.edu.ulab.mms.ui.Button
import com.apollographql.apollo.api.Optional
import androidx.compose.ui.text.font.FontWeight

/** Courses, students and capstone groups by name, code or ID, from anywhere. */
@Composable
fun SearchPage(back: () -> Unit, open: (String) -> Unit) = Page("Search", back) { m ->
    val api = App.of(LocalContext.current).api
    var text by rememberSaveable { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<SearchQuery.Search>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val q = text.trim()
    LaunchedEffect(Unit) { if (q.isEmpty()) focus.requestFocus() }
    LaunchedEffect(q) {
        error = null
        if (q.length < 2) { hits = null; return@LaunchedEffect }
        delay(350) // Until they pause typing.
        try { hits = api.query(SearchQuery(q)).search } catch (e: ApiException) { error = e.message }
    }
    CardList(m) {
        item { TextBox(text, { text = it }, "Course, student or capstone group", Modifier.fillMaxWidth().focusRequester(focus), icon = Icons.Outlined.Search) }
        error?.let { item { Notice(it) } }
        val found = hits
        if (found == null) item { if (error == null) Quiet(if (q.length < 2) "A name, a student ID or a course code." else "Searching…") }
        else if (found.isEmpty()) item { Empty(Icons.Outlined.SearchOff, "Nothing found", "Try part of a name, an ID or a course code.") }
        else listOf(SearchKind.COURSE to "Courses", SearchKind.STUDENT to "Students", SearchKind.CAPSTONE to "Capstone").forEach { (kind, title) ->
            val list = found.filter { it.kind == kind }
            if (list.isEmpty()) return@forEach
            item { Heading(title) }
            item {
                Items(*list.map { h ->
                    Item(when (kind) { SearchKind.COURSE -> Icons.AutoMirrored.Outlined.MenuBook; SearchKind.STUDENT -> Icons.Outlined.Person; else -> Icons.Outlined.School }, h.title, h.detail) {
                        open(when (kind) { SearchKind.COURSE -> "course/${h.courseId}"; SearchKind.STUDENT -> "course/${h.courseId}/student/${h.recordId}"; else -> "group/${h.groupId}" })
                    }
                }.toTypedArray())
            }
        }
    }
}
