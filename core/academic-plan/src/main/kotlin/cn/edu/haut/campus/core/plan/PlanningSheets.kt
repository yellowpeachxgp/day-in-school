package cn.edu.haut.campus.core.plan

import cn.edu.haut.campus.core.model.json.Digests

/** 录入和文件经过同一列映射。预览时只生成待确认的方案，不写入当前档案。 */
object PlanningSheets {
    val headings = listOf("要求组", "类别", "组要求学分", "课程号", "课程名", "开课季", "先修课", "替代课程", "原课程")
    private val aliases = listOf(
        listOf("group_path", "分组", "课程组"), listOf("kind", "性质", "课程性质"),
        listOf("required_credits", "要求学分", "最低学分"), listOf("course_code", "课程代码", "课程编号"),
        listOf("course_name", "课程名称"), listOf("offering", "开课学期"),
        listOf("prerequisites", "先修课程"), listOf("substitution"), listOf("rename")
    )

    fun rows(text: String): List<List<String>> {
        val body = text.removePrefix("\uFEFF")
        require(body.length <= TrainingPlanImporter.CSV_MAX_INPUT_CHARS) { "文件过大，请拆分导入" }
        val rows = if ('\t' in body.lineSequence().firstOrNull().orEmpty()) {
            body.lineSequence().filter(String::isNotBlank).map { it.split('\t') }.toList()
        } else TrainingPlanImporter.parseCsvRows(body)
        require(rows.isNotEmpty() && rows.size <= TrainingPlanImporter.CSV_MAX_ROWS) { "请检查表格行数" }
        require(rows.all { it.size <= 32 }) { "请精简表格列数" }
        return rows.map { row -> row.map { it.trim() } }
    }

    fun mapping(header: List<String>): List<Int> = headings.mapIndexed { i, name ->
        header.indexOfFirst { it == name || it.lowercase() in aliases[i] }
    }

    fun preview(
        table: List<List<String>>, columns: List<Int>, major: String, cohort: String, version: String
    ): TrainingPlan {
        require(major.isNotBlank() && version.isNotBlank()) { "请填写专业和方案版本" }
        require(major.length <= 80 && version.length <= 60) { "专业或方案版本过长" }
        require(cohort.length == 4 && (cohort.toIntOrNull() ?: 0) in 1900..2200) { "请填写四位入学年份" }
        require(columns.size == headings.size && table.size >= 2) { "需要表头和至少一行课程" }
        val assigned = columns.filter { it >= 0 }
        require(assigned.size == assigned.distinct().size) { "同一列不能映射到多个字段" }
        for (i in listOf(0, 1, 2, 4)) require(columns[i] in table.first().indices) { "请指定「" + headings[i] + "」列" }
        val rules = mutableMapOf<String, Pair<String, String>>()
        val substitutions = mutableListOf<SubstitutionRule>()
        val renames = mutableListOf<CourseRename>()
        val normalized = mutableListOf("group_path,kind,required_credits,course_code,course_name,offering,prerequisites")
        table.drop(1).forEachIndexed { index, row ->
            fun value(i: Int) = row.getOrNull(columns[i]).orEmpty().trim()
            fun invalid(why: String): Nothing = throw IllegalArgumentException("第 " + (index + 2) + " 行，" + why)
            val group = value(0)
            if (group.split('/').any { it.isBlank() }) invalid("要求组不能为空")
            val kind = when (value(1).lowercase()) {
                "必修", "required" -> "required"
                "选修", "专业选修", "elective" -> "elective"
                "实践", "practice" -> "practice"
                "通识", "公共选修", "general" -> "general"
                else -> invalid("类别应为必修、选修、实践或通识")
            }
            if (!value(2).matches(Regex("""\d{1,4}(\.\d{1,3})?"""))) invalid("组要求学分无效")
            val credits = value(2).toBigDecimal().stripTrailingZeros().toPlainString()
            if (rules.getOrPut(group) { kind to credits } != (kind to credits)) invalid("同一组的类别或要求学分不一致")
            if (value(4).isBlank()) invalid("课程名不能为空")
            val season = when (value(5).lowercase()) {
                "", "未知", "unknown" -> "unknown"
                "春", "春季", "spring" -> "spring"
                "秋", "秋季", "autumn" -> "autumn"
                "全年", "春秋", "both" -> "both"
                else -> invalid("开课季应为春季、秋季、春秋或未知")
            }
            val course = PlanCourseRef(value(3).ifBlank { null }, value(4))
            fun reference(raw: String): PlanCourseRef {
                val parts = raw.replace('：', ':').split(':', limit = 2)
                if (parts.any(String::isBlank)) invalid("替代或原课程请填写课程名或「课程号:课程名」")
                return PlanCourseRef(parts.first().takeIf { parts.size == 2 }, parts.last())
            }
            if (value(7).isNotEmpty()) substitutions += SubstitutionRule(reference(value(7)), course)
            if (value(8).isNotEmpty()) renames += CourseRename(reference(value(8)), course)
            normalized += listOf(group, kind, credits, value(3), value(4), season, value(6).replace('；', ';'))
                .joinToString(",") { quoted(it) }
        }
        val imported = TrainingPlanImporter.import(ImportInput.CsvDocument(normalized.joinToString("\n")))
        require(imported.skippedRowCount == 0) { "表中有未识别的行，请检查要求组与课程信息" }
        val title = cohort + " 级 · " + major.trim()
        return imported.plan.copy(
            id = "table-" + Digests.sha256Hex(title + "\n" + version.trim()).take(24),
            title = title, version = version.trim(), majors = setOf(major.trim()),
            substitutions = substitutions, renames = renames
        )
    }

    fun quoted(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""

    fun exportRow(vararg values: String): String = values.joinToString(",") {
        val safe = if (it.trimStart().firstOrNull()?.let { ch -> ch in "=+-@" } == true) "'" + it else it
        quoted(safe)
    }
}

fun AuditReport.toPlanningCsv(): String = buildString {
    fun row(vararg values: String) = appendLine(PlanningSheets.exportRow(*values))
    row("培养方案", planId, planVersion, generatedAt.toString(), personalPlanningDisclaimer)
    row("要求组", "性质", "要求学分", "已认定", "差额", "可补课程")
    row("合计", "全方案", totalRequiredCredits.toPlainString(), totalEarnedCredits.toPlainString(), totalRemainingCredits.toPlainString())
    groups.forEach { group ->
        row(group.title, group.kind.label, group.requiredCredits.toPlainString(), group.earnedCredits.toPlainString(),
            group.remainingCredits.toPlainString(), group.pendingCourses.joinToString("、") { it.name })
    }
    row("核算依据", "课程", "学分", "结论", "说明")
    trace.forEach { row(it.rule, it.courseName.orEmpty(), it.credits?.toPlainString().orEmpty(), it.decision, it.basis) }
    risks.forEach { row("风险", it.title, it.detail) }
}
