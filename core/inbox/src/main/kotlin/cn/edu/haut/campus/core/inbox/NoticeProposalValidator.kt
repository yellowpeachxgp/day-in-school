package cn.edu.haut.campus.core.inbox

/**
 * 规则与 AI 共用的候选验证管道。
 *
 * 这里只做结构化、作用域与原文锚点验证，不把任何候选直接写入 Timeline/Vault；
 * 写入仍必须经过用户确认后的 ProposalApplier。诊断只允许字段/类别名，禁止复制通知原文。
 */
object NoticeProposalValidator {
    fun validate(
        actions: List<ProposedAction>,
        input: ExtractedText,
        ctx: ParseContext
    ): ProposalValidationResult {
        val accepted = ArrayList<ProposedAction>(actions.size)
        val issues = ArrayList<ParseIssue>()
        var rejectedCount = 0
        actions.forEachIndexed { index, action ->
            val problems = validateOne(action, input, ctx)
            if (problems.isEmpty()) {
                accepted += action
            } else {
                rejectedCount += 1
                issues += ParseIssue(
                    kind = ParseIssueKind.INVALID_CANDIDATE,
                    message = rejectionMessage(index, problems)
                )
            }
        }
        return ProposalValidationResult(
            actions = accepted,
            issues = issues.distinct(),
            rejectedCount = rejectedCount
        )
    }

    private fun validateOne(
        action: ProposedAction,
        input: ExtractedText,
        ctx: ParseContext
    ): List<String> {
        val problems = ArrayList<String>()
        action.sourceSpans.forEach { span ->
            if (span.endOffset > input.plainText.length) {
                problems += "sourceSpan 超出通知文本范围"
            }
            val line = span.lineIndex?.let { lineIndex -> input.lines.firstOrNull { it.lineIndex == lineIndex } }
            if (span.lineIndex != null && line == null) {
                problems += "sourceSpan 引用了不存在的行"
            }
            if (line != null) {
                if (span.startOffset < line.startOffset || span.startOffset > line.endOffset) {
                    problems += "sourceSpan 行号与字符区间不一致"
                }
                if (span.pageIndex != line.pageIndex) {
                    problems += "sourceSpan 页号与抽取行不一致"
                }
            }
        }
        when (action) {
            is ProposedAction.CreateEvent -> {
                if (action.draft.scope != ctx.scope) {
                    problems += "CreateEvent 与 ParseContext 不属于同一 Profile"
                }
                if (action.draft.provenance.schoolId != ctx.scope.schoolId || action.draft.provenance.accountId != ctx.scope.accountId) {
                    problems += "CreateEvent provenance 与 ParseContext 不一致"
                }
            }
            is ProposedAction.CreateTask -> Unit
            is ProposedAction.ModifyCourseOccurrence -> {
                if (action.courseRef.scope != ctx.scope) {
                    problems += "ModifyCourseOccurrence 与 ParseContext 不属于同一 Profile"
                }
                if (ctx.courses.none { it.ref == action.courseRef }) {
                    problems += "ModifyCourseOccurrence 未绑定候选课程"
                }
            }
            is ProposedAction.UpdateExisting -> {
                if (action.target.scope != ctx.scope) {
                    problems += "UpdateExisting 与 ParseContext 不属于同一 Profile"
                }
            }
        }
        return problems.distinct()
    }

    private fun rejectionMessage(index: Int, problems: List<String>): String {
        val detail = problems.joinToString("；")
        val suffix = if (problems.size > 1) "等 " + problems.size + " 项" else ""
        return ("第 " + (index + 1) + " 个解析候选未通过验证：" + detail + suffix).take(240)
    }
}

data class ProposalValidationResult(
    val actions: List<ProposedAction>,
    val issues: List<ParseIssue>,
    val rejectedCount: Int
)
