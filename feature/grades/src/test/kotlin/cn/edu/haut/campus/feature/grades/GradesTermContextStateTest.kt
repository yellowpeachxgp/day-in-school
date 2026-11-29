package cn.edu.haut.campus.feature.grades

import cn.edu.haut.campus.core.database.TermContext
import cn.edu.haut.campus.core.model.ExamScheduleItem
import cn.edu.haut.campus.feature.grades.state.examEmptySubtitleForTerm
import cn.edu.haut.campus.feature.grades.state.examEmptyTitleForTerm
import cn.edu.haut.campus.feature.grades.state.projectExamSchedulesForTerm
import cn.edu.haut.campus.feature.grades.state.termMismatchBannerFor
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** W0-03 学业页学期错配提示与考试学期隔离的纯渲染逻辑回归。 */
class GradesTermContextStateTest {

    @Test
    fun mismatchedTermProducesRequiredBannerTextAndFacts() {
        val banner = termMismatchBannerFor(
            TermContext(
                viewingTermId = "2025-2026-2",
                naturalTermId = "2026-2027-1",
                isLockedByUser = true
            )
        )

        requireNotNull(banner)
        assertEquals("正在查看 2025-2026-2 · 切换到本学期", banner.text)
        assertEquals("2025-2026-2", banner.viewingTermId)
        assertEquals("2026-2027-1", banner.naturalTermId)
        assertTrue(banner.isLockedByUser)
    }

    @Test
    fun matchingOrMissingTermContextProducesNoBanner() {
        assertNull(
            termMismatchBannerFor(
                TermContext(
                    viewingTermId = "2026-2027-1",
                    naturalTermId = "2026-2027-1",
                    isLockedByUser = false
                )
            )
        )
        assertNull(termMismatchBannerFor(null))
    }

    @Test
    fun emptyCurrentTermDoesNotProjectHistoricalExamAsCurrentTermExam() {
        val historicalExam = exam(id = "exam-old", termId = "2025-2026-2")

        val projection = projectExamSchedulesForTerm(
            examSchedules = listOf(historicalExam),
            targetTermId = "2026-2027-1",
            includeHistoricalArchive = true
        )

        assertTrue("本学期无考试时 primary 必须为空，旧学期考试不得冒充本学期考试", projection.primaryTermExams.isEmpty())
        assertEquals(listOf(historicalExam), projection.historicalArchivedExams)
    }

    @Test
    fun emptyExamTitleUsesExactCurrentTermTextOnlyForNaturalTerm() {
        assertEquals(
            "当前学期暂无考试安排",
            examEmptyTitleForTerm(
                targetTermId = "2026-2027-1",
                naturalTermId = "2026-2027-1",
                explicitTermFilter = null
            )
        )
        assertEquals(
            "2025-2026-2 暂无考试安排",
            examEmptyTitleForTerm(
                targetTermId = "2025-2026-2",
                naturalTermId = "2026-2027-1",
                explicitTermFilter = null
            )
        )
        assertEquals(
            "2025-2026-2 暂无考试安排",
            examEmptyTitleForTerm(
                targetTermId = "2025-2026-2",
                naturalTermId = "2026-2027-1",
                explicitTermFilter = "2025-2026-2"
            )
        )
    }

    @Test
    fun emptyExamSubtitleDoesNotCallHistoricalTargetNaturalCurrentTerm() {
        assertEquals(
            "该学期暂未发布或尚未同步考试安排，教务公布后可点击同步获取",
            examEmptySubtitleForTerm(
                targetTermId = "2025-2026-2",
                naturalTermId = "2026-2027-1",
                hasHistoricalArchive = false
            )
        )
        assertEquals(
            "本学期暂未发布或尚未同步考试安排；下方保留历史学期考试归档供查阅",
            examEmptySubtitleForTerm(
                targetTermId = "2026-2027-1",
                naturalTermId = "2026-2027-1",
                hasHistoricalArchive = true
            )
        )
    }

    @Test
    fun explicitTermFilterSuppressesUnrelatedHistoricalArchive() {
        val oldExam = exam(id = "exam-old", termId = "2025-2026-2")
        val olderExam = exam(id = "exam-older", termId = "2024-2025-2")

        val projection = projectExamSchedulesForTerm(
            examSchedules = listOf(oldExam, olderExam),
            targetTermId = "2025-2026-2",
            includeHistoricalArchive = false
        )

        assertEquals(listOf(oldExam), projection.primaryTermExams)
        assertTrue(projection.historicalArchivedExams.isEmpty())
    }

    private fun exam(id: String, termId: String): ExamScheduleItem = ExamScheduleItem(
        id = id,
        termId = termId,
        courseCode = "PX-EXAM-01",
        courseName = "示例考试课程",
        examBatchName = "示例批次",
        examStageLabel = "期末",
        examFormat = "闭卷笔试",
        rawTimeText = "时间待定",
        rawRoom = "示例教学楼",
        syncedAt = Instant.parse("2026-01-15T02:00:00Z"),
        originTermId = termId
    )
}
