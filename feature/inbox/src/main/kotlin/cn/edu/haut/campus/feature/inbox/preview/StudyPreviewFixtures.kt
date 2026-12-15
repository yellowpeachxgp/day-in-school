package cn.edu.haut.campus.feature.inbox.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.inbox.StudyTextSource
import cn.edu.haut.campus.core.inbox.android.StudyBoard
import cn.edu.haut.campus.core.inbox.android.StudyRecord
import cn.edu.haut.campus.feature.inbox.R
import cn.edu.haut.campus.feature.inbox.state.InboxScreenStatus
import cn.edu.haut.campus.feature.inbox.ui.StudyScreen
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/** 只供界面预览与回归。登录和不可用等状态沿用收件箱访问屏障，不模拟平台登录。 */
internal object StudyPreviewFixtures {
    val now: Instant = Instant.parse("2026-12-16T00:00:00Z")
    val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    const val homework = "课程：示例写作|作业：示例提纲|状态：待提交|截止：2026-12-16 10:00"
    val examples = listOf(
        homework,
        "课程：示例音乐|进度：42%|截止：2026-12-17 08:00",
        "课程：示例数学|作业：练习|状态：已提交",
        "课程：示例物理|进度：100%",
        "课程：示例历史|状态：未完成|截止：2026-12-16 07:00",
        "课程：示例阅读|状态：未完成",
        "课程：示例美术"
    ).mapIndexed { index, text ->
        StudyRecord(StudyTextSource.preview(text, zone).single(), now, UUID(0L, index + 1L))
    }
    val empty = StudyBoard(emptyList(), emptyMap(), true, true)
    val content = empty.copy(records = examples, scheduled = mapOf(examples.first().revision to 60))

    data class Fixture(
        val board: StudyBoard?,
        val message: Int? = null,
        val loading: Boolean = false
    )

    val states = mapOf(
        InboxScreenStatus.LOADING to Fixture(null, loading = true),
        InboxScreenStatus.EMPTY to Fixture(empty),
        InboxScreenStatus.CONTENT to Fixture(content),
        InboxScreenStatus.PARTIAL to Fixture(content.copy(schedulerAvailable = false, scheduled = emptyMap())),
        InboxScreenStatus.STALE to Fixture(content.copy(records = listOf(examples[4]), scheduled = emptyMap())),
        InboxScreenStatus.NEEDS_PERMISSION to Fixture(content.copy(notificationsAllowed = false)),
        InboxScreenStatus.NEEDS_LOGIN to Fixture(null, R.string.study_no_access),
        InboxScreenStatus.UNSUPPORTED to Fixture(null, R.string.study_no_access),
        InboxScreenStatus.ERROR_RETRYABLE to Fixture(null, R.string.study_load_failed),
        InboxScreenStatus.ERROR_NON_RETRYABLE to Fixture(null, R.string.study_no_access),
        InboxScreenStatus.OFFLINE to Fixture(content)
    )

    @Composable
    fun Render(status: InboxScreenStatus, draft: String? = null) {
        val fixture = states.getValue(status)
        StudyScreen(
            board = fixture.board, busy = fixture.loading, message = fixture.message, zone = zone, now = now,
            editor = draft, onEdit = {}, preview = { StudyTextSource.preview(it, zone) }, onAction = {}, onBack = {}
        )
    }
}

@Preview(name = "学习通待办")
@Composable
private fun StudyListPreview() = CampusPreviewHarness(reduceMotion = true) {
    StudyPreviewFixtures.Render(InboxScreenStatus.CONTENT)
}

@Preview(name = "学习通原文核对")
@Composable
private fun StudyEditorPreview() = CampusPreviewHarness(reduceMotion = true, darkTheme = true) {
    StudyPreviewFixtures.Render(InboxScreenStatus.EMPTY, StudyPreviewFixtures.homework)
}

@Preview(name = "学习通通知关闭")
@Composable
private fun StudyPermissionPreview() = CampusPreviewHarness(reduceMotion = true, fontScale = 2f) {
    StudyPreviewFixtures.Render(InboxScreenStatus.NEEDS_PERMISSION)
}
