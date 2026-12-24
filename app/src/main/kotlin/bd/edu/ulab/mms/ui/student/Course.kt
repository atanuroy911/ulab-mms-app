package bd.edu.ulab.mms.ui.student

import bd.edu.ulab.mms.ui.Link
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import bd.edu.ulab.mms.graphql.MyCourseQuery
import bd.edu.ulab.mms.graphql.type.AttendanceStatus
import bd.edu.ulab.mms.graphql.type.GradeKind
import bd.edu.ulab.mms.ui.AttendanceBar
import bd.edu.ulab.mms.ui.Block
import bd.edu.ulab.mms.ui.CardList
import bd.edu.ulab.mms.ui.Heading
import bd.edu.ulab.mms.ui.Line
import bd.edu.ulab.mms.ui.LoadedPage
import bd.edu.ulab.mms.ui.LocalAppInfo
import bd.edu.ulab.mms.ui.Page
import bd.edu.ulab.mms.ui.Quiet
import bd.edu.ulab.mms.ui.Tag
import bd.edu.ulab.mms.ui.day
import bd.edu.ulab.mms.ui.good
import bd.edu.ulab.mms.ui.number
import bd.edu.ulab.mms.ui.rememberLoaded
import bd.edu.ulab.mms.ui.warn
import bd.edu.ulab.mms.ui.weight

private const val SHOWN_DAYS = 6

@Composable
fun MyCoursePage(id: String, back: () -> Unit) {
    val course = rememberLoaded("course-$id") { it.query(MyCourseQuery(id)) }
    var allDays by rememberSaveable { mutableStateOf(false) }
    Page(course.data?.myCourse?.code ?: "Course", back) { m ->
        LoadedPage(course, m) { d ->
            val c = d.myCourse
            CardList {
                if (c == null) {
                    item { Quiet("You are not in this course any more.") }
                    return@CardList
                }
                item {
                    Text(c.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    Quiet(listOfNotNull(c.section?.let { "Section $it" }, c.term, c.teacher).joinToString(" · "))
                }
                item { GradeCard(c.grade) }
                item { Heading("Marks") }
                item {
                    Block {
                        if (c.exams.isEmpty()) Quiet("No exams yet.")
                        c.exams.forEachIndexed { i, e ->
                            if (i > 0) HorizontalDivider()
                            ExamLine(e)
                        }
                    }
                }
                item { Heading("Attendance") }
                item {
                    Block {
                        AttendanceBar(c.attendance.classes, c.attendance.attended, c.attendance.percent, LocalAppInfo.current?.attendanceMinPercent ?: 0)
                        val days = if (allDays) c.classDays else c.classDays.take(SHOWN_DAYS)
                        days.forEach { k ->
                            Line(
                                day(k.day),
                                when (k.status) { AttendanceStatus.PRESENT -> "Present"; AttendanceStatus.LATE -> "Late"; AttendanceStatus.ABSENT -> "Absent"; else -> "Not recorded" },
                                rightColor = when (k.status) {
                                    AttendanceStatus.PRESENT -> MaterialTheme.colorScheme.good
                                    AttendanceStatus.LATE -> MaterialTheme.colorScheme.warn
                                    AttendanceStatus.ABSENT -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        if (c.classDays.size > SHOWN_DAYS) Link(if (allDays) "Show fewer" else "Show all ${c.classDays.size}") { allDays = !allDays }
                    }
                }
                c.project?.let { p ->
                    item { Heading("Project group") }
                    item {
                        Block {
                            if (p.groupNumber == null) Quiet(if (p.formingOpen) "You are in no group yet. Groups are being formed on the website." else "You are in no group.")
                            else {
                                Text("Group ${p.groupNumber}${p.title?.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()}", fontWeight = FontWeight.Medium)
                                p.members.forEach { Line(it.name, it.studentId) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GradeCard(g: MyCourseQuery.Grade?) = Block(color = if (g != null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow) {
    if (g == null) return@Block Quiet("Your teacher has not shown grades for this course.")
    val final = g.kind == GradeKind.FINAL
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Tag(if (final) "Final grade" else "Estimate so far", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
        g.letter?.let { Text(it, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer) }
    }
    g.total?.let { Text(if (final || g.letter != null) "${number(it)} of 100" else "${number(it)} of the ${number(g.markedWeight)} marked so far", style = MaterialTheme.typography.titleMedium) }
    if (!final) Quiet("It will change as more is marked.${if (g.letter == null) " The letter shows once every part has marks." else ""}")
    g.parts.forEach { Line(it.name, it.earned?.let { n -> "${number(n)} / ${number(it.weight)}" } ?: "- / ${number(it.weight)}") }
}

@Composable
private fun ExamLine(e: MyCourseQuery.Exam) {
    val figures = listOfNotNull(
        weight(e.weight, e.weightShared),
        e.classAverage?.let { "class average ${number(it)}" },
        e.classHighest?.let { "highest ${number(it)}" },
        e.classLowest?.let { "lowest ${number(it)}" },
    ).joinToString(" · ")
    Line(
        e.name,
        when { e.withheld -> "Not shown yet"; e.mark == null -> "-"; else -> "${number(e.mark)} / ${number(e.outOf)}" },
        detail = figures,
    )
    e.coMarks?.let { cos -> Quiet(cos.mapIndexed { i, m -> "CO${i + 1}: ${number(m)}" }.joinToString("   ")) }
}
