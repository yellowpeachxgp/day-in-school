package cn.edu.haut.campus.core.inbox

import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.VerificationLevel
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyTasksTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = Instant.parse("2026-12-16T01:00:00Z")
    private val homework = "课程：代数一班 | 作业：矩阵 | 提交状态：未提交 | 截止时间：2026-12-16 10:30"
    private fun read(text: String) = StudyTextSource.preview(text, zone).single()

    @Test
    fun 作业与课程分开且不从作业推断进度() {
        val task = read(homework)
        assertNull(task.progress)
        assertEquals(StudyBucket.TODO, task.bucket(now))
        assertEquals(now.plusSeconds(5400), task.deadline)
        assertEquals(now.plusSeconds(1800), task.trigger(now, 60))
        assertEquals(now.plusSeconds(4800), task.trigger(now, 10))
        assertNull(task.trigger(now.plusSeconds(1800), 60))
        assertNull(task.trigger(now, 0))
        assertEquals(StudyBucket.EXPIRED, task.bucket(now.plusSeconds(5400)))
        assertNull(task.trigger(now.plusSeconds(5400), 10))
        val scope = SchoolAccountScope(SchoolId("s"), AccountId("a"), ProfileId("p"))
        assertEquals(VerificationLevel.UNVERIFIED, task.source(scope, now).trust)
        assertNotEquals(task.key, read("课程：代数一班\n进度：0%").key)
        assertNotEquals(task.key, read(homework.replace("一班", "二班")).key)
    }

    @Test
    fun 未知状态与缺失时间都不排提醒() {
        for (text in listOf("课程：写作", "课程：写作\n作业：习题\n截止：2026-12-17 00:00")) {
            val task = read(text)
            assertEquals(StudyBucket.UNKNOWN, task.bucket(now))
            assertNull(task.progress)
            assertNull(task.trigger(now, 10))
        }
        val course = read("课程名: 写作\n课程状态: 未完成")
        assertNull(course.progress)
        assertNull(course.deadline)
        assertNull(course.trigger(now, 60))
        assertEquals(StudyBucket.TODO, course.bucket(now))
    }

    @Test
    fun 仅显式未完成或未交可提醒() {
        for (value in listOf("已交", "已批阅", "待批阅")) {
            val task = read(homework.replace("未提交", value))
            assertEquals(read(homework).key, task.key)
            assertEquals(StudyBucket.FINISHED, task.bucket(now))
            assertNull(task.trigger(now, 10))
        }
        val course = read("课程名称：写作\n课程进度：99.99％\n截止：2026-12-17 00:00:00")
        assertEquals("99.99", course.progress)
        assertEquals(StudyStatus.INCOMPLETE, course.effectiveStatus)
        assertEquals(Instant.parse("2026-12-16T15:00:00Z"), course.trigger(now, 60))
        assertEquals(StudyBucket.FINISHED, read("课程：写作｜进度：100.00%").bucket(now))
    }

    @Test
    fun 重复去重而歧义日期与冲突整批拒绝() {
        assertEquals(read(homework), read("$homework\n\n$homework"))
        val invalid = listOf(
            "课程：写作|进度：101%", "课程：写作|进度：20%|状态：已完成",
            "课程：写作|状态：未提交", "课程：写作|作业：|进度：20%",
            "课程：写作|截止：明天", "课程：写作|截止：2026-02-29 09:00",
            "课程：写作|截止：2026-01-01", "课程：写作|截止：2026-01-01 24:00",
            "课程：写作|课程名：写作", "课程：写作|进度：-1%", "课程：写作|作业：作文|进度：30%",
            "课程：写作|状态：未知状态", "课程：写作|密码：不要提供", "课程：https://example.invalid",
            homework.replace("未提交", "已提交")
        )
        invalid.forEach { assertTrue(runCatching { StudyTextSource.preview("$homework\n\n$it", zone) }.isFailure) }
        for (local in listOf("2026-03-08 02:30", "2026-11-01 01:30")) {
            assertTrue(runCatching {
                StudyTextSource.preview("课程：写作|截止：$local", ZoneId.of("America/New_York"))
            }.isFailure)
        }
    }
}
