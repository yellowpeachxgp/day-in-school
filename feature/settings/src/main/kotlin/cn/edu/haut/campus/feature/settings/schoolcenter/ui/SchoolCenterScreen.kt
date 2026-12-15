package cn.edu.haut.campus.feature.settings.schoolcenter.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.campusservices.CampusServiceProviderRegistry
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.components.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.components.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.location.CampusMapProviderRegistry
import cn.edu.haut.campus.core.model.CapabilityKind
import cn.edu.haut.campus.core.model.SchoolProfile
import cn.edu.haut.campus.core.packages.catalog.InstalledSchool
import cn.edu.haut.campus.core.protocol.ProtocolGatewayRegistry
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.library.seat.ui.CampusServicesMatrixBody
import cn.edu.haut.campus.feature.settings.library.seat.ui.toCampusServicesViewState
import cn.edu.haut.campus.feature.settings.schoolcenter.state.SchoolCenterUiAction
import cn.edu.haut.campus.feature.settings.schoolcenter.state.SchoolCenterUiState
import java.time.ZoneId

/**
 * 学校目录、身份管理与逐能力证据浏览。身份操作交给宿主的账号协调器，不直接改写课表。
 * 页面不发送学校网络请求；新建身份默认为离线数据，切换由宿主生命周期完成。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SchoolCenterScreenContent(
    state: SchoolCenterUiState,
    directory: SchoolDirectory,
    onBack: () -> Unit,
    onOpenOfflineImporter: (() -> Unit)? = null,
    onSelectSchool: ((SchoolProfile) -> Unit)? = null,
    activeSession: ActiveSession? = null,
    onSwitchProfile: ((String) -> Unit)? = null,
    onAction: (SchoolCenterUiAction) -> Unit = {},
    packageControls: (@Composable () -> Unit)? = null,
    installedSchools: List<InstalledSchool> = emptyList(),
    extensionSlotContent: @Composable () -> Unit = {}
) {
    val query = state.query
    val selectedSchoolId = state.selectedSchoolId
    val showContribution = state.showContribution
    val showCreateProfile = state.showCreateProfile
    val creatingProfile = state.creatingProfile
    val profileFeedback = state.profileFeedback
    val profiles = state.profiles
    val sessionsAvailable = state.sessionsAvailable
    val selectedSchool = directory.schools.firstOrNull { it.id.value == selectedSchoolId }
    val matches = remember(directory, query) { directory.search(query) }
    val navigateBack = {
        when {
            showContribution -> onAction(SchoolCenterUiAction.SetShowContribution(false))
            selectedSchoolId != null -> onAction(SchoolCenterUiAction.SelectSchool(null))
            else -> onBack()
        }
    }
    BackHandler(enabled = showContribution || selectedSchoolId != null, onBack = navigateBack)

    val matrixViewState = state.matrix.toCampusServicesViewState(
        loadingTitle = "正在加载学校目录与能力证据…",
        emptyTitle = "暂无已收录学校目录",
        emptyDescription = "仍可使用本地课表文件或手工录入创建离线身份。",
        partialProvenance = ProvenanceBadgeKind.UNVERIFIED,
        onOpenOfficial = onOpenOfflineImporter
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .imePadding()
    ) {
        XPeachTopBar(
            title = when {
                showContribution -> stringResource(R.string.settings_libtools_school_title_contribute)
                selectedSchool != null -> stringResource(R.string.settings_libtools_school_title_detail)
                else -> stringResource(R.string.settings_libtools_school_title_directory)
            },
            subtitle = when {
                showContribution -> "从公开入口和脱敏样本开始"
                selectedSchool != null -> selectedSchool.displayName
                else -> "离线目录 · 逐项了解适配进度"
            },
            navigationIcon = {
                XPeachIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.settings_libtools_nav_back),
                    onClick = navigateBack
                )
            }
        )

        CampusServicesMatrixBody(
            viewState = matrixViewState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                modifier = Modifier
                    .testTag("school-directory-list")
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(
                    horizontal = SpacingTokens.PageHorizontal,
                    vertical = SpacingTokens.Lg
                ),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
            ) {
                when {
                    showContribution -> {
                        item(key = "contribution") {
                            SchoolContributionCard(state.copyFeedback, onAction)
                        }
                    }
                    selectedSchool != null -> {
                        item(key = "school") { SchoolSummaryCard(selectedSchool) }
                        val archive = installedSchools.singleOrNull {
                            it.enabled && it.id == selectedSchool.id && it.current.digest == selectedSchool.verification?.evidenceId
                        }?.current
                        if (archive != null) {
                            item(key = "package-" + archive.digest) {
                                val current = activeSession?.repository?.school
                                SchoolPackageDetails(
                                    archive,
                                    onOpenOfflineImporter?.takeIf {
                                        current != null && current.id == selectedSchool.id && current.verification?.evidenceId == archive.digest
                                    }
                                )
                            }
                        }
                        items(selectedSchool.campuses, key = { "campus-${it.id.value}" }) { campus ->
                            XPeachCard(modifier = Modifier.fillMaxWidth()) {
                                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                                    Text(
                                        text = campus.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.semantics { heading() }
                                    )
                                    Text(
                                        text = "课程时区：${campus.timeZone.id}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "校区信息来自本地目录；校园地图与教务能力分别核验。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (selectedSchool.academicSystems.isEmpty()) {
                            item(key = "no-academic") {
                                XPeachWell(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "尚未提供该校教务适配，可使用手工课表或课表文件导入。",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        selectedSchool.academicSystems.forEach { system ->
                            item(key = "system-${system.systemId}") {
                                SchoolSystemAndCapabilitiesCard(
                                    system = system,
                                    timeZone = selectedSchool.primaryCampus?.timeZone ?: ZoneId.of("Asia/Shanghai")
                                )
                            }
                        }
                        val campusServiceStatuses = buildList {
                            val navigation = CampusMapProviderRegistry.Default.capabilityStatus(
                                selectedSchool.id, selectedSchool.primaryCampus?.id
                            )
                            add(if (archive != null && archive.landmarks.isNotEmpty() && !navigation.providerSupports) {
                                navigation.copy(evidence = archive.school.verification?.copy(
                                    note = "包内仅有校区示意图，尚未接入可导航的地图路网"
                                ))
                            } else navigation)
                            listOf(
                                CapabilityKind.LIBRARY_CATALOG,
                                CapabilityKind.LIBRARY_SEATS,
                                CapabilityKind.UTILITIES
                            ).forEach { kind ->
                                add(CampusServiceProviderRegistry.Default.capabilityStatus(selectedSchool.id, kind))
                            }
                        }
                        item(key = "campus-services-card") {
                            XPeachCard(modifier = Modifier.fillMaxWidth()) {
                                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                                    Text(
                                        text = "校园服务独立提供方",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.semantics { heading() }
                                    )
                                    Text(
                                        text = "地图路网、图书馆检索、座位预约和宿舍水电均作为独立 Provider 按学校核验，未提供适配时不会借用其他学校的楼宇或接口。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                campusServiceStatuses.forEach { status ->
                                    XPeachInsetDivider(verticalPadding = SpacingTokens.Md)
                                    SchoolCapabilityRow(
                                        status = status,
                                        timeZone = selectedSchool.primaryCampus?.timeZone ?: ZoneId.of("Asia/Shanghai")
                                    )
                                }
                            }
                        }
                        if (selectedSchool.id == activeSession?.school?.id) {
                            item(key = "extension-campus-services") {
                                extensionSlotContent()
                            }
                        }
                        if (onSelectSchool != null) {
                            item(key = "select") {
                                CampusPrimaryButton(
                                    label = "选择这所学校",
                                    onClick = { onSelectSchool(selectedSchool) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        if (sessionsAvailable) {
                            item(key = "create-profile") {
                                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                                    CampusPrimaryButton(
                                        label = "为这所学校添加离线身份",
                                        onClick = { onAction(SchoolCenterUiAction.SetShowCreateProfile(true)) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(
                                        text = "新身份拥有独立课表与成绩数据，创建后可在身份列表中切换。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        profileFeedback?.let { feedback ->
                            item(key = "profile-feedback") {
                                Text(feedback, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        item(key = "contribute") {
                            CampusTextButton(
                                label = "补充这所学校的适配信息",
                                onClick = { onAction(SchoolCenterUiAction.SetShowContribution(true)) }
                            )
                        }
                    }
                    else -> {
                        if (sessionsAvailable) {
                            item(key = "profiles-title") {
                                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                                    Text(
                                        text = "我的身份",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.semantics { heading() }
                                    )
                                    Text(
                                        text = "每个身份独立保存课表、学业与设置。切换时会结束当前网页会话。",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            items(profiles, key = { "profile-${it.id}" }) { profile ->
                                XPeachCard(modifier = Modifier.fillMaxWidth()) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                                            Text(
                                                text = profile.label,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = profile.school.displayName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (profile.id == activeSession?.profileId) {
                                            XPeachStatusDotText(
                                                text = "当前身份",
                                                dotColor = XPeachTheme.readablePrimary
                                            )
                                        } else {
                                            onSwitchProfile?.let { switch ->
                                                CampusTextButton(
                                                    label = "切换到此身份",
                                                    onClick = { switch(profile.id) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            item(key = "create-custom-profile") {
                                CampusTextButton(
                                    label = "添加其他学校的离线身份",
                                    onClick = { onAction(SchoolCenterUiAction.SetShowCreateProfile(true)) }
                                )
                            }
                            profileFeedback?.let { feedback ->
                                item(key = "profile-feedback") {
                                    Text(feedback, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }

                        if (packageControls != null) {
                            item(key = "signed-school-packages") { packageControls() }
                        }
                        item(key = "directory-intro") {
                            XPeachWell(modifier = Modifier.fillMaxWidth()) {
                                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                                    ) {
                                        Text(
                                            text = "当前目录收录 ${directory.schools.size} 所学校",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        ProvenanceBadge(
                                            kind = ProvenanceBadgeKind.UNVERIFIED,
                                            compact = true,
                                            detailHint = stringResource(R.string.settings_libtools_school_d1_boundary_note)
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.settings_libtools_school_d1_boundary_note),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        item(key = "search") {
                            XPeachCard(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(SpacingTokens.Lg)
                            ) {
                                OutlinedTextField(
                                    value = query,
                                    onValueChange = {
                                        onAction(SchoolCenterUiAction.UpdateQuery(it.take(SchoolDirectory.MAX_QUERY_LENGTH)))
                                    },
                                    label = { Text("搜索学校") },
                                    supportingText = { Text("支持中文、英文、拼音和首字母") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(RadiusTokens.Control),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        if (matches.isEmpty()) {
                            item(key = "empty") {
                                XPeachCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                                        Text(
                                            text = "还没有找到这所学校",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "可尝试学校全名或别名。目录尚在扩充，未收录学校仍可使用本地课表文件和手工录入。",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        onOpenOfflineImporter?.let { openImporter ->
                                            CampusTextButton(
                                                label = "打开导入中心",
                                                onClick = openImporter
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        items(matches, key = { it.school.id.value }) { match ->
                            val verifyDesc = verificationLabel(match.school.verification)
                            XPeachCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = TouchTargetTokens.MinInteractive),
                                onClick = { onAction(SchoolCenterUiAction.SelectSchool(match.school.id.value)) }
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                                    ) {
                                        Text(
                                            text = match.school.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        ProvenanceBadge(
                                            kind = schoolVerificationBadgeKind(match.school.verification),
                                            compact = true,
                                            detailHint = verifyDesc
                                        )
                                    }
                                    Text(
                                        text = listOfNotNull(match.school.province, match.school.city, verifyDesc)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" · "),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (match.approximate) {
                                            "近似匹配，请核对校名与城市"
                                        } else {
                                            "查看校区、教务能力与核验说明"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        item(key = "protocol-note") {
                            val protocolDescriptors = remember { ProtocolGatewayRegistry.descriptors() }
                            XPeachCard(modifier = Modifier.fillMaxWidth()) {
                                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                                    Text(
                                        text = "支持的高校教务系统类型",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.semantics { heading() }
                                    )
                                    Text(
                                        text = "已登记 " + protocolDescriptors.size + " 类协议。下列功能来自适配器声明，需对每所学校单独核验才能启用。",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    protocolDescriptors.values.forEach { descriptor ->
                                        Text(
                                            text = protocolSummary(descriptor),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    CampusTextButton(
                                        label = "如何适配我的学校",
                                        onClick = { onAction(SchoolCenterUiAction.SetShowContribution(true)) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateProfile && sessionsAvailable) {
        CreateOfflineProfileDialog(
            school = selectedSchool,
            busy = creatingProfile,
            feedback = profileFeedback,
            onDismiss = { if (!creatingProfile) onAction(SchoolCenterUiAction.SetShowCreateProfile(false)) },
            onCreate = { school, label ->
                if (!creatingProfile) {
                    onAction(SchoolCenterUiAction.CreateOfflineProfile(school, label))
                }
            }
        )
    }
}
