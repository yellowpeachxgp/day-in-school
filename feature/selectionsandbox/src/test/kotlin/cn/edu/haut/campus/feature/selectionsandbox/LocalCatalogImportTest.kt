package cn.edu.haut.campus.feature.selectionsandbox

import cn.edu.haut.campus.core.selection.CapacityVerdict
import cn.edu.haut.campus.core.solver.PeriodTime
import cn.edu.haut.campus.core.solver.TeachingTimeGrid
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalCatalogImportTest {
    private val grid = TeachingTimeGrid(16, 4, LocalDate.of(2026, 3, 2), ZoneId.of("Asia/Shanghai"),
        (1..4).associateWith { PeriodTime(it, LocalTime.of(7 + it, 0), LocalTime.of(7 + it, 45)) })
    private val table = "课程号,课程名称,教学班,学分,星期,起节,止节,周次,教室,容量,已选,先修课\n" +
        "MA,高数,甲,3,1,1,2,1-8,教学楼,30,30,代数\n" +
        "MA,高数,甲,3,3,3,4,1-8,教学楼,,,代数\n" +
        "MA,高数,乙,3,2,1,2,1-8,,,,代数"

    @Test fun sameSectionHasTwoMeetingsAndUnknownCapacityStaysUnknown() {
        val offering = LocalSandboxCandidates.parse(LocalSandboxCandidates.fromSheet(table), "term", grid).single()
        assertEquals("MA", offering.courseCode)
        assertEquals(listOf("代数"), offering.prerequisites)
        assertEquals(2, offering.classes.size)
        assertEquals(2, offering.classes.first().slots.size)
        assertEquals(CapacityVerdict.FULL, offering.classes.first().capacityVerdict)
        assertEquals(CapacityVerdict.UNKNOWN, offering.classes.last().capacityVerdict)
    }

    @Test fun normalizedCodeGroupsAllMeetingsButNotSameNameWithAnotherCode() {
        val rows = listOf(
            "高数|甲|3|1|1|2|1-8|MA101",
            "高数|甲|3|3|3|4|1-8|ma101",
            "高数|乙|3|2|1|2|1-8|Ma101",
            "高数|甲|3|4|1|2|1-8|MA102"
        )
        val courses = LocalSandboxCandidates.parse(rows.joinToString("\n"), "term", grid)
        assertEquals(2, courses.size)
        assertEquals(listOf("MA101", "MA102"), courses.map { it.courseCode })
        assertEquals(listOf("甲", "乙"), courses.first().classes.map { it.id })
        assertEquals(2, courses.first().classes.first().slots.size)
        val reordered = LocalSandboxCandidates.parse(rows.reversed().joinToString("\n"), "term", grid)
        assertEquals(courses.map { it.id }.toSet(), reordered.map { it.id }.toSet())
    }

    @Test fun duplicateColumnsAreRejectedAfterResolvingAliases() {
        for ((label, duplicate) in listOf("学分" to "学分", "课程名" to "课程名", "课程号" to "课程代码", "已选" to "已选人数")) {
            val sheet = table.lines().mapIndexed { index, row -> row + "," + if (index == 0) duplicate else "1" }
            val failure = runCatching { LocalSandboxCandidates.fromSheet(sheet.joinToString("\n")) }.exceptionOrNull()
            assertTrue(failure is IllegalArgumentException && failure.message.orEmpty().contains("「$label」列重复"))
        }
    }

    @Test fun mismatchedCapacityOrOverlappingSlotsCannotReplaceCatalog() {
        for (bad in listOf(table.replace("30,30", "30,"), table.replace("3,3,4", "1,1,2"))) {
            val failure = runCatching {
                LocalSandboxCandidates.parse(LocalSandboxCandidates.fromSheet(bad), "term", grid)
            }.exceptionOrNull()
            assertTrue(failure is LocalCandidateInputException)
        }
    }
}
