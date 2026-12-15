package cn.edu.haut.campus.feature.settings.root.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.testTag
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.vault.BackupCategory
import cn.edu.haut.campus.core.vault.BackupCategory.ACADEMIC
import cn.edu.haut.campus.core.vault.BackupCategory.BLOBS
import cn.edu.haut.campus.core.vault.BackupCategory.CAMPUS_REFERENCE
import cn.edu.haut.campus.core.vault.BackupCategory.LIBRARY_AUTOMATION
import cn.edu.haut.campus.core.vault.BackupCategory.PARCELS
import cn.edu.haut.campus.core.vault.BackupCategory.PERSONAL_EVENTS
import cn.edu.haut.campus.core.vault.BackupCategory.REMINDER_PREFERENCES
import cn.edu.haut.campus.core.vault.BackupCategory.UTILITY_FOCUS
import cn.edu.haut.campus.core.vault.sync.E2eeSyncProtocol

/** 对照当前备份白名单、同步排除项和个人擦除实现。只用于展示，不参与授权或表写入。 */
internal data class BackupScopeRow(
    val table: String,
    val label: String,
    val category: BackupCategory?,
    val erase: String = "清除",
    val sync: Boolean = category != null
)

internal val backupScopeRows = listOf(
    BackupScopeRow("student_profile", "个人资料", ACADEMIC),
    BackupScopeRow("terms", "学期", ACADEMIC, "没有单独清除学期的步骤"),
    BackupScopeRow("period_time_schemes", "作息方案", ACADEMIC),
    BackupScopeRow("period_times", "作息节次", ACADEMIC, "重置公共模板"),
    BackupScopeRow("calendar_overrides", "校历调整", ACADEMIC, "请核对是否已重置为公开模板"),
    BackupScopeRow("courses", "课程", ACADEMIC),
    BackupScopeRow("course_schedule_rules", "排课规则", ACADEMIC),
    BackupScopeRow("occurrence_overrides", "单次调课", ACADEMIC),
    BackupScopeRow("grade_attempts", "成绩", ACADEMIC),
    BackupScopeRow("gpa_policies", "绩点规则", ACADEMIC, "没有单独清除规则的步骤"),
    BackupScopeRow("import_audits", "导入记录", ACADEMIC),
    BackupScopeRow("exam_schedules", "考试", ACADEMIC),
    BackupScopeRow("exam_term_repair_audits", "考试学期修复记录", ACADEMIC),
    BackupScopeRow("unscheduled_academic_courses", "待排课程", ACADEMIC),
    BackupScopeRow("buildings", "楼宇", CAMPUS_REFERENCE, "保留公共资料"),
    BackupScopeRow("building_aliases", "楼宇别名", CAMPUS_REFERENCE, "请核对是否已重置为公开模板"),
    BackupScopeRow("reminder_event_prefs", "提醒偏好", REMINDER_PREFERENCES),
    BackupScopeRow("utility_daily_samples", "水电日采样", UTILITY_FOCUS),
    BackupScopeRow("utility_online_rooms", "水电房间", UTILITY_FOCUS),
    BackupScopeRow("utility_meters", "水电表", UTILITY_FOCUS),
    BackupScopeRow("utility_readings", "水电读数", UTILITY_FOCUS),
    BackupScopeRow("focus_sessions", "专注会话（含运行记录）", UTILITY_FOCUS, sync = false),
    BackupScopeRow("library_booking_plans", "预约计划（含执行记录）", LIBRARY_AUTOMATION, sync = false),
    BackupScopeRow("parcel_items", "包裹", PARCELS),
    BackupScopeRow("personal_events", "个人日程", PERSONAL_EVENTS),
    BackupScopeRow("blob_store", "附件与本地文档", BLOBS),
    BackupScopeRow("widget_instance_configs", "桌面组件配置", null),
    BackupScopeRow("reminder_tasks", "提醒调度任务", null),
    BackupScopeRow("cloud_identity_binding", "云账号绑定", null),
    BackupScopeRow("parcel_source_connections", "包裹来源授权", null, "请核对连接是否已清除"),
    BackupScopeRow("installed_extension_plugins", "扩展登记", null, "由扩展管理，清除结果待核实"),
    BackupScopeRow("entity_journal", "实体变更历史", null),
    BackupScopeRow("domain_outbox", "待投递事件", null),
    BackupScopeRow("search_docs", "检索文档", null),
    BackupScopeRow("search_fts", "全文索引", null),
    BackupScopeRow("automation_rules", "自动化规则", null),
    BackupScopeRow("automation_runs", "自动化执行历史", null),
    BackupScopeRow("automation_dedupe", "自动化去重记录", null),
    BackupScopeRow("automation_action_checkpoints", "自动化执行进度", null),
    BackupScopeRow("inbox_items", "收件箱事项", null),
    BackupScopeRow("inbox_proposals", "收件箱待确认项", null),
    BackupScopeRow("installed_content_packs", "已安装资料包", null, "清除当前档案"),
    BackupScopeRow("account_profiles", "档案登记", null, "保留全局登记"),
    BackupScopeRow("active_profile", "当前档案选择", null, "保留全局登记"),
    BackupScopeRow("profile_adoption_journal", "旧档案迁移记录", null, "保留全局登记")
)

internal fun backupTableLabel(table: String) = backupScopeRows.find { it.table == table }?.label ?: "未识别的数据类目"

internal val BackupCategory.displayLabel: String get() = when (this) {
    ACADEMIC -> "课表、成绩与考试"
    CAMPUS_REFERENCE -> "校园楼宇和别名"
    REMINDER_PREFERENCES -> "提醒偏好"
    UTILITY_FOCUS -> "水电及专注会话"
    LIBRARY_AUTOMATION -> "图书馆预约计划"
    PARCELS -> "包裹和取件信息"
    PERSONAL_EVENTS -> "个人日程"
    BLOBS -> "附件与本地文档"
}

internal const val SYNC_SCOPE_NOTE = "静态备份可含预约计划和专注会话。多端同步排除这两类运行记录，避免不同设备重复执行。"

@Composable
internal fun BackupCoverageButton(owner: String) {
    var visible by remember { mutableStateOf(false) }
    CampusTextButton(
        label = "查看备份、恢复、同步与擦除范围",
        modifier = Modifier.testTag("backup-coverage"),
        onClick = { visible = true }
    )
    if (visible) XPeachAlertDialog(
        onDismissRequest = { visible = false },
        title = { Text("数据范围") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = TouchTargetTokens.DialogMaxWidth).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                Text(owner)
                Text(SYNC_SCOPE_NOTE)
                Text("范围按数据表划分。未备份的业务表在附件中仍可能有原始文件。擦除只针对本机当前档案，不会删除已导出的文件或其他设备的副本。")
                Text("本应用支持在加入同一加密空间的安卓设备间同步。桌面端和自托管服务的兼容性尚未验证。")
                Text("重新联网同步时，先重试待上传项，再按每页最多 " + E2eeSyncProtocol.MAX_CHANGE_PAGE_LIMIT +
                    " 条核对变更。进度仅供本机使用，没有固定有效天数。若服务端已压缩旧记录或进度失效，会重新核对全部记录。遇到冲突需自行选择版本。")
                backupScopeRows.forEach { row ->
                    Column {
                        Text(row.label, style = MaterialTheme.typography.titleSmall)
                        val portable = if (row.category != null) "可导出、可恢复" else "不导出、不直接恢复"
                        val sync = if (row.sync) "可同步" else "不同步"
                        Text("$portable · $sync · 本机擦除 · ${row.erase}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = { CampusTextButton(label = "关闭", onClick = { visible = false }) }
    )
}

@Composable
internal fun ExportCategorySelection(
    categories: Set<BackupCategory>,
    enabled: Boolean,
    change: (Set<BackupCategory>) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    CampusTextButton(
        label = "导出范围 · 已选 ${categories.size} / ${BackupCategory.entries.size} 类",
        modifier = Modifier.testTag("backup-export-categories"),
        enabled = enabled, onClick = { expanded = !expanded }
    )
    if (expanded) {
        Text("各分类单独选择。需要同时迁移课程资料和截止日程时，请同时选择附件与个人日程。")
        BackupCategory.entries.forEach { category ->
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = TouchTargetTokens.MinInteractive)
                    .testTag("backup-category-" + category.name)
                    .toggleable(value = category in categories, enabled = enabled, role = Role.Checkbox) { selected ->
                        change(if (selected) categories + category else categories - category)
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = category in categories, enabled = enabled, onCheckedChange = null)
                Text(category.displayLabel)
            }
        }
        if (categories.isEmpty()) Text("请至少选择一类数据。", color = MaterialTheme.colorScheme.error)
    }
}

@Composable
internal fun <T> PagedBackupRows(
    rows: List<T>,
    pageSize: Int,
    tag: String,
    content: @Composable (T) -> Unit
) {
    var offset by remember(rows) { mutableStateOf(0) }
    val end = minOf(offset + pageSize, rows.size)
    if (rows.size > pageSize) {
        Text("第 " + (offset + 1) + " 至 " + end + " 条，共 " + rows.size + " 条")
        Row {
            CampusTextButton(
                label = "上一页", enabled = offset > 0, modifier = Modifier.testTag("$tag-previous"),
                onClick = { offset = (offset - pageSize).coerceAtLeast(0) }
            )
            CampusTextButton(
                label = "下一页", enabled = end < rows.size, modifier = Modifier.testTag("$tag-next"),
                onClick = { if (end < rows.size) offset = end }
            )
        }
    }
    for (index in offset until end) content(rows[index])
}
