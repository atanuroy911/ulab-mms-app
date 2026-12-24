package bd.edu.ulab.mms.ui.teacher

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import bd.edu.ulab.mms.ui.MePage
import bd.edu.ulab.mms.ui.Page
import bd.edu.ulab.mms.ui.Tab
import bd.edu.ulab.mms.ui.TabbedApp

@Composable
fun TeacherApp() {
    val nav = rememberNavController()
    var todo by rememberSaveable { mutableIntStateOf(0) }
    TabbedApp(
        listOf(
            Tab("courses", "Courses", Icons.Outlined.School),
            Tab("todo", "To do", Icons.Outlined.TaskAlt, todo),
            Tab("capstone", "Capstone", Icons.Outlined.Groups),
            Tab("me", "Me", Icons.Outlined.AccountCircle),
        ),
        nav,
    ) {
        composable("courses") { CoursesPage(onTodo = { todo = it }, open = nav::navigate) }
        composable("todo") { TodoPage(onTodo = { todo = it }, open = nav::navigate) }
        composable("capstone") { CapstoneGroupsPage() }
        composable("me") { Page("Me", null) { MePage(it) } }
        composable("course/{id}") { e ->
            CoursePage(e.arguments?.getString("id").orEmpty(), nav::popBackStack, nav::navigate)
        }
        composable("course/{id}/code") { CodePage(it.arguments?.getString("id").orEmpty(), nav::popBackStack) }
        composable("course/{id}/class/{classId}") { ClassPage(it.arguments?.getString("id").orEmpty(), it.arguments?.getString("classId").orEmpty(), nav::popBackStack) }
        composable("course/{id}/exam/{examId}") { MarksPage(it.arguments?.getString("id").orEmpty(), it.arguments?.getString("examId").orEmpty(), nav::popBackStack) }
    }
}
