package cn.edu.haut.campus.feature.settings.schoolcenter.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.model.AcademicProtocolFamily
import cn.edu.haut.campus.core.model.AcademicSystemProfile
import cn.edu.haut.campus.core.model.CapabilityEvidence
import cn.edu.haut.campus.core.model.CapabilityKind
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.core.model.CapabilityStatus
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.SchoolProfile
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.feature.settings.schoolcenter.state.SchoolCenterUiAction
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

internal val SCHOOL_ACADEMIC_CAPABILITIES = listOf(
    CapabilityKind.TIMETABLE_READ,
    CapabilityKind.GRADES_READ,
    CapabilityKind.EXAMS_READ,
    CapabilityKind.ACADEMIC_CALENDAR_READ,
    CapabilityKind.ACADEMIC_TERMS_READ,
    CapabilityKind.GRADE_DETAIL_READ,
    CapabilityKind.TRAINING_PLAN_READ,
    CapabilityKind.SELECTION_QUERY,
    CapabilityKind.SELECTION_WRITE
)

private const val SCHOOL_CONTRIBUTION_TEMPLATE = """学校名称：
所在省市：
校区名称：
学校公开官网：
公开教务入口：
希望支持的能力：
公开来源与许可说明：
验证日期与设备（若已取得授权）：

请勿填写学号、姓名、密码、Cookie、票据、成绩、考场座号或带个人参数的链接。
响应样本必须先脱敏；提交前请再次检查附件与截图。
"""

/**
 * 严格遵循 D1 诚实原则的保守来源徽章映射：
 * 仅真实学校级已验证（`SCHOOL_VERIFIED` / `DISTRIBUTION_READY`）可标 `OFFICIAL`；
 * 源码确认、尚无依据或未核验一律标 `UNVERIFIED`，模拟协议测试标 `SIMULATED`，设备验证标 `ESTIMATED`。
 */
internal fun schoolVerificationBadgeKind(evidence: CapabilityEvidence?): ProvenanceBadgeKind =
    when (evidence?.level) {
        VerificationLevel.SCHOOL_VERIFIED,
        VerificationLevel.DISTRIBUTION_READY -> ProvenanceBadgeKind.OFFICIAL
        VerificationLevel.DEVICE_TESTED -> ProvenanceBadgeKind.ESTIMATED
        VerificationLevel.MOCK_TESTED -> ProvenanceBadgeKind.SIMULATED
        VerificationLevel.SOURCE_CONFIRMED,
        VerificationLevel.UNVERIFIED,
        null -> ProvenanceBadgeKind.UNVERIFIED
    }

@Composable
internal fun CreateOfflineProfileDialog(
    school: SchoolProfile?,
    busy: Boolean,
    feedback: String?,
    onDismiss: () -> Unit,
    onCreate: (SchoolProfile, String) -> Unit
) {
    var schoolName by rememberSaveable(school?.id?.value) { mutableStateOf(school?.displayName.orEmpty()) }
    var profileLabel by rememberSaveable { mutableStateOf("离线身份") }
    val newSchoolId = rememberSaveable { "local-${UUID.randomUUID()}" }
    val fieldShape = RoundedCornerShape(RadiusTokens.Control)

    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加离线身份") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
            ) {
                Text("课表、成绩和设置会保存到独立的本地空间。此操作不登录学校教务，也不请求学校网络。")
                OutlinedTextField(
                    value = schoolName,
                    onValueChange = { schoolName = it.take(80) },
                    enabled = school == null && !busy,
                    label = { Text("学校名称") },
                    singleLine = true,
                    shape = fieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = profileLabel,
                    onValueChange = { profileLabel = it.take(80) },
                    enabled = !busy,
                    label = { Text("身份名称") },
                    singleLine = true,
                    shape = fieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
                if (school == null) {
                    Text(
                        text = "未收录学校使用中国标准时间，可先通过手工录入或文件导入使用课表。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                feedback?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            CampusTextButton(
                label = if (busy) "正在创建" else "创建离线身份",
                enabled = !busy && schoolName.isNotBlank() && profileLabel.isNotBlank(),
                onClick = {
                    onCreate(
                        school ?: SchoolProfile(SchoolId(newSchoolId), schoolName.trim()),
                        profileLabel.trim()
                    )
                }
            )
        },
        dismissButton = {
            CampusTextButton(
                label = "取消",
                enabled = !busy,
                onClick = onDismiss
            )
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SchoolSummaryCard(school: SchoolProfile) {
    val verificationText = verificationLabel(school.verification)
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = school.displayName,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                ProvenanceBadge(
                    kind = schoolVerificationBadgeKind(school.verification),
                    compact = true,
                    detailHint = verificationText
                )
            }
            Text(
                text = listOfNotNull(school.province, school.city, verificationText)
                    .filter { it.isNotBlank() }
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            school.verification?.note?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            school.officialWebsite?.let {
                SelectionContainer {
                    Text(
                        text = "学校官网：$it",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
internal fun SchoolSystemAndCapabilitiesCard(
    system: AcademicSystemProfile,
    timeZone: ZoneId
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
            Text(
                text = protocolLabel(system.protocolFamily),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
            SelectionContainer {
                Text(
                    text = "教务入口：${system.baseUrl}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "以下能力分别核验。浏览学校目录不会请求教务网络或提交身份信息。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        SCHOOL_ACADEMIC_CAPABILITIES.forEach { kind ->
            XPeachInsetDivider(verticalPadding = SpacingTokens.Md)
            SchoolCapabilityRow(
                status = system.capability(kind),
                timeZone = timeZone
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SchoolCapabilityRow(
    status: CapabilityStatus,
    timeZone: ZoneId
) {
    var showEvidence by rememberSaveable(status.kind.name) { mutableStateOf(false) }
    val verifyDesc = verificationLabel(status.evidence)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = capabilityLabel(status.kind),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            if (status.providerSupports) {
                ProvenanceBadge(
                    kind = schoolVerificationBadgeKind(status.evidence),
                    compact = true,
                    detailHint = verifyDesc
                )
            }
        }
        Text(
            text = "${capabilityStateLabel(status)}${if (status.providerSupports) " · $verifyDesc" else ""}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (status.providerSupports) {
            Text(
                text = "学校账号核验：${if (status.verifiedForAccount) "已核验" else "尚未核验"} · 查询授权：${if (status.userConsent) "已授权" else "尚未授权"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        status.evidence?.let { evidence ->
            CampusTextButton(
                label = if (showEvidence) "收起核验依据" else "查看核验依据",
                onClick = { showEvidence = !showEvidence }
            )
            if (showEvidence) {
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                        evidence.note?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        evidence.sourceReference?.let {
                            Text(
                                text = "来源：$it",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        evidence.evidenceId?.let {
                            Text(
                                text = "证据编号：$it",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = evidence.verifiedAt?.let {
                                "核验日期：${DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(timeZone).format(it)}"
                            } ?: "尚未提供设备或学校核验日期",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SchoolContributionCard(
    copyFeedback: String?,
    onAction: (SchoolCenterUiAction) -> Unit
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            Text(
                text = "先提供公开资料",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "整理学校与校区、官方入口、希望支持的功能及公开来源。贡献资料不代表该学校已经适配，学校级验证仍需要授权账户和设备证据。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "提交前移除身份信息、会话令牌和个人学业数据。请在项目仓库的议题页面检查内容后手工提交。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                    Text(
                        text = "项目仓库：https://github.com/yellowpeachxgp/day-in-school",
                        style = MaterialTheme.typography.bodySmall,
                        color = XPeachTheme.readablePrimary
                    )
                    Text(
                        text = SCHOOL_CONTRIBUTION_TEMPLATE,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            CampusPrimaryButton(
                label = "复制空白资料模板",
                onClick = { onAction(SchoolCenterUiAction.CopyContributionTemplate) }
            )
            copyFeedback?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = XPeachTheme.readablePrimary
                )
            }
        }
    }
}

internal fun verificationLabel(evidence: CapabilityEvidence?): String = when (evidence?.level) {
    VerificationLevel.UNVERIFIED -> "尚未独立核验"
    VerificationLevel.SOURCE_CONFIRMED -> "源码已确认 · 学校待核验"
    VerificationLevel.MOCK_TESTED -> "协议测试通过 · 学校待核验"
    VerificationLevel.DEVICE_TESTED -> "设备已验证 · 学校待核验"
    VerificationLevel.SCHOOL_VERIFIED -> "学校能力已核验"
    VerificationLevel.DISTRIBUTION_READY -> "发行检查通过"
    null -> "尚无核验依据"
}

internal fun capabilityStateLabel(status: CapabilityStatus): String = when (status.state) {
    CapabilityState.ENABLED -> "当前账号可用"
    CapabilityState.NEEDS_USER_CONSENT -> "使用前需要你的查询授权"
    CapabilityState.NEEDS_USER_LOGIN -> "需要登录学校教务"
    CapabilityState.NEEDS_VERIFICATION -> "已有实现，尚未完成当前学校账号核验"
    CapabilityState.NOT_OPEN -> "学校暂未开放"
    CapabilityState.UNSUPPORTED -> "当前适配未提供此能力"
    CapabilityState.REVOKED -> "授权已撤销"
}

internal fun capabilityLabel(kind: CapabilityKind): String = when (kind) {
    CapabilityKind.ACADEMIC_TERMS_READ -> "学期目录"
    CapabilityKind.ACADEMIC_CALENDAR_READ -> "学期校历"
    CapabilityKind.TIMETABLE_READ -> "课表查询"
    CapabilityKind.GRADES_READ -> "成绩查询"
    CapabilityKind.GRADE_DETAIL_READ -> "成绩分项详情"
    CapabilityKind.EXAMS_READ -> "考试安排"
    CapabilityKind.TRAINING_PLAN_READ -> "培养方案"
    CapabilityKind.SELECTION_QUERY -> "选课目录"
    CapabilityKind.SELECTION_WRITE -> "选退课提交"
    CapabilityKind.CAMPUS_MAP -> "校园地图"
    CapabilityKind.CAMPUS_BUILDINGS -> "校区楼宇"
    CapabilityKind.LIBRARY_CATALOG -> "馆藏查询"
    CapabilityKind.LIBRARY_SEATS -> "图书馆选座"
    CapabilityKind.UTILITIES -> "宿舍水电"
    CapabilityKind.ROOM_FINDER -> "空教室参考"
    CapabilityKind.COMMUNITY -> "校园社群"
}

internal fun protocolLabel(protocol: AcademicProtocolFamily): String = when (protocol) {
    AcademicProtocolFamily.ZF_MODERN -> "新正方教务"
    AcademicProtocolFamily.ZF_LEGACY -> "旧正方教务"
    AcademicProtocolFamily.QZ_MODERN -> "新强智教务"
    AcademicProtocolFamily.QZ_LEGACY -> "旧强智教务"
    AcademicProtocolFamily.JINZHI -> "金智教务"
    AcademicProtocolFamily.CHENGFANG -> "乘方教务"
    AcademicProtocolFamily.KINGOSOFT -> "青果教务"
    AcademicProtocolFamily.EAMS -> "树维教务"
    AcademicProtocolFamily.CHAOXING_ACADEMIC -> "超星智慧教务"
}
