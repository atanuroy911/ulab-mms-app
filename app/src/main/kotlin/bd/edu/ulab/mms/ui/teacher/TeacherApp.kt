package bd.edu.ulab.mms.ui.teacher

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.ui.AccountButton
import bd.edu.ulab.mms.ui.CardList
import bd.edu.ulab.mms.ui.Heading
import bd.edu.ulab.mms.ui.Item
import bd.edu.ulab.mms.ui.Items
import bd.edu.ulab.mms.ui.MePage
import bd.edu.ulab.mms.ui.Page
import bd.edu.ulab.mms.ui.Tab
import bd.edu.ulab.mms.ui.TabbedApp
import bd.edu.ulab.mms.ui.rememberWeb
import bd.edu.ulab.mms.ui.tab
import bd.edu.ulab.mms.ui.toTab

@Composable
fun TeacherApp() {
    val nav = rememberNavController()
    val person by App.of(LocalContext.current).session.person.collectAsStateWithLifecycle()
    var todo by rememberSaveable { mutableIntStateOf(0) }
    TabbedApp(
        listOf(
            Tab("courses", "Courses", Icons.AutoMirrored.Outlined.MenuBook, Icons.AutoMirrored.Filled.MenuBook),
            Tab("todo", "To do", Icons.Outlined.TaskAlt, Icons.Filled.TaskAlt, todo),
            Tab("capstone", "Capstone", Icons.Outlined.School, Icons.Filled.School),
            Tab("more", "More", Icons.Outlined.GridView, Icons.Filled.GridView),
        ),
        nav,
        actions = { AccountButton(person?.name.orEmpty()) { nav.navigate("me") { launchSingleTop = true } } },
    ) {
        tab("courses") { CoursesPage(onTodo = { todo = it }, toTodo = { nav.toTab("todo") }, open = nav::navigate) }
        tab("todo") { TodoPage(onTodo = { todo = it }, open = nav::navigate) }
        tab("capstone") { CapstoneGroupsPage() }
        tab("more") { MorePage { nav.navigate("me") } }
        composable("me") { Page("Account", nav::popBackStack) { MePage(it) } }
        composable("course/{id}") { e ->
            CoursePage(e.arguments?.getString("id").orEmpty(), nav::popBackStack, nav::navigate)
        }
        composable("course/{id}/code") { CodePage(it.arguments?.getString("id").orEmpty(), nav::popBackStack) }
        composable("course/{id}/class/{classId}") { ClassPage(it.arguments?.getString("id").orEmpty(), it.arguments?.getString("classId").orEmpty(), nav::popBackStack) }
        composable("course/{id}/exam/{examId}") { MarksPage(it.arguments?.getString("id").orEmpty(), it.arguments?.getString("examId").orEmpty(), nav::popBackStack) }
    }
}

/** The rest of the website, one tap away and already signed in. */
@Composable
fun MorePage(openMe: () -> Unit) = Page("More", null) { m ->
    val web = rememberWeb()
    CardList(m) {
        item { Heading("Class") }
        item {
            Items(
                Item(Icons.Outlined.Add, "Add a course", "Or import one", web = true) { web("/dashboard") },
                Item(Icons.Outlined.Archive, "Archived courses", web = true) { web("/dashboard/archived") },
                Item(Icons.Outlined.Folder, "Resources", "Templates and shared files", web = true) { web("/resources") },
                Item(Icons.Outlined.Mail, "Sent mail", web = true) { web("/dashboard/sent-mail") },
            )
        }
        item { Heading("Capstone") }
        item {
            Items(
                Item(Icons.Outlined.BarChart, "Overview", web = true) { web("/capstone/overview") },
                Item(Icons.Outlined.Groups, "My groups", "Marks and weekly journals", web = true) { web("/capstone") },
                Item(Icons.Outlined.Checklist, "Quick grade", web = true) { web("/capstone/quick-grade") },
            )
        }
        item { Heading("You") }
        item {
            Items(
                Item(Icons.Outlined.Person, "Account and appearance", "This app: look, phones, sign out", onClick = openMe),
                Item(Icons.Outlined.Draw, "Signature and designation", "For course files and forms", web = true) { web("/settings#signature") },
                Item(Icons.Outlined.Settings, "All settings", "Teaching, notifications, security, AI assistants", web = true) { web("/settings") },
            )
        }
    }
}
