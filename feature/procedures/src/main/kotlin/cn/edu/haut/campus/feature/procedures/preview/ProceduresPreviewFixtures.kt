package cn.edu.haut.campus.feature.procedures.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.guide.GuideRunStatus
import cn.edu.haut.campus.core.guide.GuideStepStatus
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DataPackContactKind
import cn.edu.haut.campus.core.packages.datapack.DataPackFreshness
import cn.edu.haut.campus.core.packages.datapack.DataPackSource
import cn.edu.haut.campus.feature.procedures.state.ProcedureContactUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureFeedbackDraft
import cn.edu.haut.campus.feature.procedures.state.ProcedureFeedbackKind
import cn.edu.haut.campus.feature.procedures.state.ProcedureItemUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureLinkOpenFailure
import cn.edu.haut.campus.feature.procedures.state.ProcedureMapTargetUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureMaterialUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureQuestionOptionUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureQuestionUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureScheduleDraft
import cn.edu.haut.campus.feature.procedures.state.ProcedureStepUi
import cn.edu.haut.campus.feature.procedures.state.ProceduresStatus
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiState
import cn.edu.haut.campus.feature.procedures.ui.ProceduresScreen
import java.time.Instant

/** 办事导航完整骨架状态矩阵；全部为合成数据，不冒充真实学校事实。 */
object ProceduresPreviewFixtures {
    private val source = DataPackSource(
        url = "https://example.com/haut/procedure-notice",
        title = "校医院报销公开通知（示例）",
        retrievedAt = "2026-11-20"
    )
    private val mapTarget = ProcedureMapTargetUi(
        placeRef = "haut/lianhuajie/building/b_hospital",
        label = "校医院与后勤楼",
        destinationRef = "haut/lianhuajie/building/b_hospital"
    )

    private fun step(
        id: String,
        title: String,
        status: GuideStepStatus,
        scheduled: Boolean = false
    ) = ProcedureStepUi(
        id = id,
        title = title,
        instruction = title + "；以下来源通知为准。",
        placeRef = mapTarget.placeRef,
        mapTarget = mapTarget,
        estimatedMinutes = 20,
        status = status,
        current = status == GuideStepStatus.CURRENT,
        scheduledStartAt = if (scheduled) Instant.parse("2026-12-01T06:30:00Z") else null,
        scheduledDurationMinutes = if (scheduled) 30 else null
    )

    private fun material(completed: Boolean = false, userNote: String? = null) = ProcedureMaterialUi(
        index = 0,
        name = "门诊收费票据（示例）",
        required = true,
        validDays = null,
        sourceNote = "电子发票打印在 A4 纸上",
        completedAt = if (completed) Instant.parse("2026-11-20T02:00:00Z") else null,
        userNote = userNote
    )

    private fun question(actionable: Boolean = true, answered: String? = null) = ProcedureQuestionUi(
        id = "reimbursement-kind",
        question = "要报销的是普通转外门诊还是急诊？",
        options = listOf(
            ProcedureQuestionOptionUi("regular-referral", "普通转外门诊"),
            ProcedureQuestionOptionUi("emergency", "急诊")
        ),
        answeredValue = answered,
        actionable = actionable
    )

    fun item(
        id: String = "medical-expense-reimbursement",
        tracked: Boolean = false,
        runStatus: GuideRunStatus? = null,
        freshness: DataPackFreshness = DataPackFreshness.CURRENT,
        definitionChanged: Boolean = false,
        scheduled: Boolean = false,
        materialCompleted: Boolean = false,
        answer: String? = null
    ): ProcedureItemUi {
        val effectiveStatus = if (tracked && !definitionChanged) runStatus ?: GuideRunStatus.AWAITING_QUESTION else null
        val route = buildList {
            add("confirm-scope" to "确认报销范围")
            add("prepare-materials" to "准备报销材料")
            if (answer == "regular-referral") add("regular-referral" to "取得转诊证明")
            if (answer != null) add("submit-review" to "提交审核")
        }
        val completedCount = when {
            effectiveStatus == GuideRunStatus.COMPLETED -> route.size
            tracked && !definitionChanged -> 1
            else -> 0
        }
        return ProcedureItemUi(
            id = id,
            title = "转外门诊或急诊医疗费报销（示例）",
            summary = "参保学生按公开通知准备票据、病历和银行卡材料，在指定时间地点提交审核。",
            officeHours = "每周二 14:30—18:00（寒暑假及节假日除外，示例）",
            contacts = listOf(ProcedureContactUi(DataPackContactKind.PHONE, "00000000000", "校医院医保科（示例）")),
            verificationLevel = VerificationLevel.UNVERIFIED,
            freshness = freshness,
            verifiedAt = "2026-11-20",
            reviewBy = if (freshness == DataPackFreshness.REVIEW_DUE) "2026-11-27" else "2027-05-20",
            sources = listOf(source),
            packVersion = "2026.11.28",
            artifactSha256Short = "0123456789ab",
            tracked = tracked,
            definitionChanged = definitionChanged,
            runStatus = effectiveStatus,
            completedCount = completedCount,
            resolvedStepCount = route.size,
            pathComplete = answer != null,
            hasConditionalBranch = true,
            materials = buildList {
                add(material(materialCompleted, if (materialCompleted) "发票已按页打印（示例备注）" else null))
                if (answer != "emergency") {
                    add(material().copy(
                        index = 1,
                        name = "转诊证明",
                        required = answer == "regular-referral",
                        sourceNote = "普通转外门诊需要，急诊无需提交",
                        awaitingBranch = answer == null
                    ))
                }
            },
            steps = route.mapIndexed { index, (stepId, title) ->
                val status = when {
                    index < completedCount -> GuideStepStatus.COMPLETED
                    index == completedCount -> GuideStepStatus.CURRENT
                    else -> GuideStepStatus.UPCOMING
                }
                step(stepId, title, status, scheduled && stepId == "regular-referral")
            },
            questions = listOf(question(actionable = effectiveStatus == GuideRunStatus.AWAITING_QUESTION, answered = answer)),
            currentStepId = route.getOrNull(completedCount)?.first,
            itemMapTarget = mapTarget
        )
    }

    fun loading() = ProceduresUiState(status = ProceduresStatus.LOADING)

    fun error() = ProceduresUiState(
        status = ProceduresStatus.ERROR,
        errorMessage = "嵌入式流程包验签失败（示例）"
    )

    fun unsupported() = ProceduresUiState(
        status = ProceduresStatus.UNSUPPORTED,
        errorMessage = "当前学校暂无办事流程数据包（示例）"
    )

    fun emptyFilter() = ProceduresUiState(
        status = ProceduresStatus.READY,
        query = "不存在",
        totalCount = 2,
        items = emptyList()
    )

    fun untracked() = ready(item())

    fun awaitingQuestion() = ready(item(tracked = true, runStatus = GuideRunStatus.AWAITING_QUESTION))

    fun inProgress() = ready(item(tracked = true, runStatus = GuideRunStatus.IN_PROGRESS, answer = "regular-referral", materialCompleted = true))

    fun emergencyBranch() = ready(item(tracked = true, runStatus = GuideRunStatus.IN_PROGRESS, answer = "emergency"))

    fun scheduledReminder() = ready(item(tracked = true, runStatus = GuideRunStatus.IN_PROGRESS, answer = "regular-referral", scheduled = true))

    fun completed() = ready(item(tracked = true, runStatus = GuideRunStatus.COMPLETED, answer = "regular-referral", materialCompleted = true))

    fun reviewDue() = ready(item(freshness = DataPackFreshness.REVIEW_DUE))

    fun definitionChanged() = ready(item(tracked = true, definitionChanged = true)).copy(outdatedProgressCount = 1)

    fun busy() = ready(item(tracked = true)).copy(busyItemId = "medical-expense-reimbursement")

    fun scheduleDialog() = inProgress().copy(
        scheduleDraft = ProcedureScheduleDraft(
            itemId = "medical-expense-reimbursement",
            stepId = "regular-referral",
            stepTitle = "取得转诊证明",
            dateTimeInput = "2026-12-01 14:30",
            durationInput = "30"
        )
    )

    fun feedbackDialog() = inProgress().copy(
        feedbackDraft = ProcedureFeedbackDraft(
            itemId = "medical-expense-reimbursement",
            itemTitle = "转外门诊或急诊医疗费报销（示例）",
            kind = ProcedureFeedbackKind.CONTACT_INVALID,
            note = "公开电话无法接通（示例）",
            generatedText = "# 办事流程数据纠错草稿\n\n- 问题类型：联系电话或入口失效（示例）"
        )
    )

    fun invalidSchedule() = scheduleDialog().let { state ->
        state.copy(scheduleDraft = state.scheduleDraft?.copy(
            dateTimeInput = "2026-02-30 09:00",
            errorMessage = "提醒时间不是真实存在的日期时间"
        ))
    }

    fun linkOpenFailure() = inProgress().copy(
        linkOpenFailure = ProcedureLinkOpenFailure(source.url, "medical-expense-reimbursement")
    )

    fun restartConfirmation() = inProgress().copy(restartConfirmItemId = "medical-expense-reimbursement")

    val matrix: Map<String, ProceduresUiState> = linkedMapOf(
        "loading" to loading(),
        "error" to error(),
        "unsupported" to unsupported(),
        "empty-filter" to emptyFilter(),
        "untracked" to untracked(),
        "awaiting-question" to awaitingQuestion(),
        "in-progress-materials" to inProgress(),
        "emergency-branch" to emergencyBranch(),
        "scheduled-reminder" to scheduledReminder(),
        "completed" to completed(),
        "review-due" to reviewDue(),
        "definition-changed" to definitionChanged(),
        "busy" to busy(),
        "schedule-dialog" to scheduleDialog(),
        "invalid-schedule" to invalidSchedule(),
        "feedback-dialog" to feedbackDialog(),
        "link-open-failure" to linkOpenFailure(),
        "restart-confirmation" to restartConfirmation()
    )

    private fun ready(procedure: ProcedureItemUi) = ProceduresUiState(
        status = ProceduresStatus.READY,
        totalCount = 1,
        items = listOf(procedure),
        selectedItemId = procedure.id
    )
}

@Preview(showBackground = true, name = "loading")
@Composable
private fun ProceduresPreviewLoading() = ProceduresScreen(ProceduresPreviewFixtures.loading(), {}, {})

@Preview(showBackground = true, name = "error")
@Composable
private fun ProceduresPreviewError() = ProceduresScreen(ProceduresPreviewFixtures.error(), {}, {})

@Preview(showBackground = true, name = "unsupported")
@Composable
private fun ProceduresPreviewUnsupported() = ProceduresScreen(ProceduresPreviewFixtures.unsupported(), {}, {})

@Preview(showBackground = true, name = "empty-filter")
@Composable
private fun ProceduresPreviewEmpty() = ProceduresScreen(ProceduresPreviewFixtures.emptyFilter(), {}, {})

@Preview(showBackground = true, name = "untracked")
@Composable
private fun ProceduresPreviewUntracked() = ProceduresScreen(ProceduresPreviewFixtures.untracked(), {}, {})

@Preview(showBackground = true, name = "awaiting-question")
@Composable
private fun ProceduresPreviewAwaitingQuestion() = ProceduresScreen(ProceduresPreviewFixtures.awaitingQuestion(), {}, {})

@Preview(showBackground = true, name = "in-progress-materials")
@Composable
private fun ProceduresPreviewInProgress() = ProceduresScreen(ProceduresPreviewFixtures.inProgress(), {}, {})

@Preview(showBackground = true, name = "scheduled-reminder")
@Composable
private fun ProceduresPreviewScheduled() = ProceduresScreen(ProceduresPreviewFixtures.scheduledReminder(), {}, {})

@Preview(showBackground = true, name = "completed")
@Composable
private fun ProceduresPreviewCompleted() = ProceduresScreen(ProceduresPreviewFixtures.completed(), {}, {})

@Preview(showBackground = true, name = "review-due")
@Composable
private fun ProceduresPreviewReviewDue() = ProceduresScreen(ProceduresPreviewFixtures.reviewDue(), {}, {})

@Preview(showBackground = true, name = "definition-changed")
@Composable
private fun ProceduresPreviewDefinitionChanged() = ProceduresScreen(ProceduresPreviewFixtures.definitionChanged(), {}, {})

@Preview(showBackground = true, name = "schedule-dialog")
@Composable
private fun ProceduresPreviewScheduleDialog() = ProceduresScreen(ProceduresPreviewFixtures.scheduleDialog(), {}, {})

@Preview(showBackground = true, name = "feedback-dialog")
@Composable
private fun ProceduresPreviewFeedbackDialog() = ProceduresScreen(ProceduresPreviewFixtures.feedbackDialog(), {}, {})
