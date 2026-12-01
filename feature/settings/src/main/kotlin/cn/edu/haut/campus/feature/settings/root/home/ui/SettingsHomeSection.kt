package cn.edu.haut.campus.feature.settings.root.home.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import cn.edu.haut.campus.core.database.decodeOnlineDevicesJson
import cn.edu.haut.campus.core.database.isPendingPickup
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.domain.GpaCalculator
import cn.edu.haut.campus.core.domain.ScheduleEngine
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.domain.TeachingWeekCalculator
import cn.edu.haut.campus.core.model.AcademicTermResolver
import cn.edu.haut.campus.core.model.CourseCategory
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.OfficialGpaSnapshot
import cn.edu.haut.campus.core.model.SchoolProfile
import cn.edu.haut.campus.core.model.todayFocusMinutes
import cn.edu.haut.campus.core.model.totalFocusMinutes
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.root.home.state.SettingsHomeUiAction
import cn.edu.haut.campus.feature.settings.root.home.state.SettingsHomeUiState
import cn.edu.haut.campus.feature.settings.root.ui.ProfileDisclaimerSection
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val AUDIT_TIME_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.of("Asia/Shanghai"))

private val TERMINAL_BOOKING_STATUSES = setOf(
    "CANCELLED",
    "CONFIRMED",
    "FAILED",
    "EXPIRED",
    "SCHOOL_CANCELLED"
)

@Composable
internal fun SettingsHomeSectionContent(
    state: SettingsHomeUiState,
    activeSchool: SchoolProfile,
    onAction: (SettingsHomeUiAction) -> Unit,
    onNavigateToImporter: () -> Unit,
    onNavigateToElectricity: () -> Unit,
    onNavigateToLibraryCatalog: () -> Unit,
    onNavigateToLibrarySeats: () -> Unit,
    onNavigateToCloudSeatBooking: () -> Unit,
    onNavigateToFocus: () -> Unit,
    onNavigateToEmptyClassrooms: () -> Unit,
    onNavigateToCommunity: () -> Unit,
    onNavigateToCompetitions: () -> Unit,
    onNavigateToFeedbackChannels: () -> Unit,
    onNavigateToMoments: () -> Unit,
    onNavigateToSchoolCenter: () -> Unit,
    onNavigateToParcelHub: () -> Unit,
    onNavigateToXpeachCloud: () -> Unit,
    onNavigateToAutomation: () -> Unit,
    onNavigateToAiService: () -> Unit,
    onNavigateToKnowledgeQa: () -> Unit,
    onNavigateToInbox: () -> Unit,
    onNavigateToGlobalSearch: () -> Unit,
    onNavigateToDorm: () -> Unit,
    onNavigateToTeamTime: () -> Unit,
    onNavigateToOpportunities: () -> Unit,
    onNavigateToProcedures: () -> Unit,
    onNavigateToFacilityRadar: () -> Unit,
    onShowImportHistory: () -> Unit,
    settingsEntriesContent: @Composable () -> Unit = {},
    referenceDate: LocalDate? = null
) {
    val isHautCampus = activeSchool.id == SchoolDirectory.HAUT_SCHOOL_ID
    val today = remember(referenceDate) { referenceDate ?: ZonedDateTime.now(HAUT_ZONE_ID).toLocalDate() }
    val latestAudit = state.importAudits.firstOrNull()
    val latestAuditFormatted = remember(latestAudit) {
        latestAudit?.let { AUDIT_TIME_FMT.format(it.importedAt) }
    }
    val hasCachedContent = state.studentProfile != null ||
        state.currentTerm != null ||
        state.courses.isNotEmpty() ||
        state.importAudits.isNotEmpty()

    val triggerAcademicSync: () -> Unit = {
        if (!isHautCampus) {
            onNavigateToImporter()
        } else if (state.prefs.hasSavedCredentials && !state.isDynamicSyncing) {
            onAction(SettingsHomeUiAction.PerformDynamicSync)
        } else {
            onNavigateToImporter()
        }
    }

    val viewState = state.matrix.toSettingsHomeViewState(
        hasCachedContent = hasCachedContent,
        lastUpdatedText = latestAuditFormatted,
        onSyncNow = triggerAcademicSync,
        onGoLogin = onNavigateToImporter,
        onOpenSchoolCenter = onNavigateToSchoolCenter
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_home_state_container")
    ) {
        CampusStateContainer(
            state = viewState,
            modifier = Modifier.fillMaxWidth(),
            overlayContentOnPartialAndStale = true
        ) {
            SettingsHomeReadyBody(
                state = state,
                activeSchool = activeSchool,
                isHautCampus = isHautCampus,
                today = today,
                latestAuditFormatted = latestAuditFormatted,
                onAction = onAction,
                onSyncNow = triggerAcademicSync,
                onNavigateToElectricity = onNavigateToElectricity,
                onNavigateToCloudSeatBooking = onNavigateToCloudSeatBooking,
                onNavigateToFocus = onNavigateToFocus,
                onNavigateToCommunity = onNavigateToCommunity,
                onNavigateToCompetitions = onNavigateToCompetitions,
                onNavigateToFeedbackChannels = onNavigateToFeedbackChannels,
                onNavigateToMoments = onNavigateToMoments,
                onNavigateToSchoolCenter = onNavigateToSchoolCenter,
                onNavigateToParcelHub = onNavigateToParcelHub,
                onNavigateToXpeachCloud = onNavigateToXpeachCloud,
                onNavigateToAutomation = onNavigateToAutomation,
                onNavigateToAiService = onNavigateToAiService,
                onNavigateToKnowledgeQa = onNavigateToKnowledgeQa,
                onNavigateToInbox = onNavigateToInbox,
                onNavigateToGlobalSearch = onNavigateToGlobalSearch,
                onNavigateToDorm = onNavigateToDorm,
                onNavigateToTeamTime = onNavigateToTeamTime,
                onNavigateToOpportunities = onNavigateToOpportunities,
                onNavigateToProcedures = onNavigateToProcedures,
                onNavigateToFacilityRadar = onNavigateToFacilityRadar,
                onShowImportHistory = onShowImportHistory,
                settingsEntriesContent = settingsEntriesContent
            )
        }
    }

    if (state.showEditProfileDialog) {
        SettingsHomeEditProfileDialog(
            studentProfile = state.studentProfile,
            onSave = { onAction(SettingsHomeUiAction.SaveStudentProfile(it)) },
            onDismiss = { onAction(SettingsHomeUiAction.HideEditProfileDialog) }
        )
    }
}

@Composable
private fun SettingsHomeReadyBody(
    state: SettingsHomeUiState,
    activeSchool: SchoolProfile,
    isHautCampus: Boolean,
    today: LocalDate,
    latestAuditFormatted: String?,
    onAction: (SettingsHomeUiAction) -> Unit,
    onSyncNow: () -> Unit,
    onNavigateToElectricity: () -> Unit,
    onNavigateToCloudSeatBooking: () -> Unit,
    onNavigateToFocus: () -> Unit,
    onNavigateToCommunity: () -> Unit,
    onNavigateToCompetitions: () -> Unit,
    onNavigateToFeedbackChannels: () -> Unit,
    onNavigateToMoments: () -> Unit,
    onNavigateToSchoolCenter: () -> Unit,
    onNavigateToParcelHub: () -> Unit,
    onNavigateToXpeachCloud: () -> Unit,
    onNavigateToAutomation: () -> Unit,
    onNavigateToAiService: () -> Unit,
    onNavigateToKnowledgeQa: () -> Unit,
    onNavigateToInbox: () -> Unit,
    onNavigateToGlobalSearch: () -> Unit,
    onNavigateToDorm: () -> Unit,
    onNavigateToTeamTime: () -> Unit,
    onNavigateToOpportunities: () -> Unit,
    onNavigateToProcedures: () -> Unit,
    onNavigateToFacilityRadar: () -> Unit,
    onShowImportHistory: () -> Unit,
    settingsEntriesContent: @Composable () -> Unit
) {
    val resolvedWeekInfo = remember(today, state.currentTerm, state.calendarOverrides) {
        state.currentTerm?.let { TeachingWeekCalculator.resolveDate(today, it, state.calendarOverrides) }
    }
    val currentTeachingWeek = resolvedWeekInfo?.teachingWeek ?: 1
    val thisWeekClassCount = remember(
        currentTeachingWeek,
        state.currentTerm,
        state.courses,
        state.rules,
        state.periodTimes,
        state.calendarOverrides,
        state.occurrenceOverrides,
        state.buildings
    ) {
        val activeTerm = state.currentTerm ?: return@remember 0
        ScheduleEngine.resolveOccurrencesForTeachingWeek(
            teachingWeek = currentTeachingWeek,
            term = activeTerm,
            courses = state.courses,
            rules = state.rules,
            periodTimes = state.periodTimes,
            calendarOverrides = state.calendarOverrides,
            occurrenceOverrides = state.occurrenceOverrides,
            buildings = state.buildings
        ).values.sumOf { it.size }
    }

    val defaultGpaNote = stringResource(R.string.settings_home_official_gpa_note_default)
    val latestAudit = state.importAudits.firstOrNull()
    val officialSnapshot = remember(state.prefs.officialGpaValuePlain, state.prefs.officialGpaNote, latestAudit, defaultGpaNote) {
        state.prefs.officialGpaValuePlain?.toBigDecimalOrNull()?.let { valueBd ->
            OfficialGpaSnapshot(
                cumulativeGpa = valueBd,
                fetchedAt = latestAudit?.importedAt ?: Instant.EPOCH,
                fieldDefinitionNote = state.prefs.officialGpaNote ?: defaultGpaNote
            )
        }
    }
    val latestTermId = remember(state.attempts) { state.attempts.firstOrNull()?.termId }
    val latestAcademicYear = remember(state.attempts) { state.attempts.firstOrNull()?.academicYear }
    val gpaReport = remember(state.attempts, latestTermId, latestAcademicYear, officialSnapshot) {
        GpaCalculator.calculateReport(
            attempts = state.attempts,
            currentTermId = latestTermId,
            currentAcademicYear = latestAcademicYear,
            officialSnapshot = officialSnapshot
        )
    }

    val activeExamTermId = state.currentTerm?.id?.takeIf { it.isNotBlank() }
        ?: AcademicTermResolver.defaultTermId()
    val activeTermExamCount = remember(state.examSchedules, activeExamTermId) {
        state.examSchedules.count { it.termId == activeExamTermId }
    }
    val privacyMasked = state.prefs.gpaPrivacyShieldEnabled
    val metrics = listOf(
        SettingsHomeMetricSpec(
            id = "week_classes",
            label = stringResource(R.string.settings_home_metric_week_classes),
            value = stringResource(R.string.settings_home_metric_week_classes_val_fmt, thisWeekClassCount)
        ),
        SettingsHomeMetricSpec(
            id = "exams",
            label = stringResource(R.string.settings_home_metric_exams),
            value = stringResource(R.string.settings_home_metric_exams_val_fmt, activeTermExamCount)
        ),
        SettingsHomeMetricSpec(
            id = "credits",
            label = stringResource(R.string.settings_home_metric_credits),
            value = if (privacyMasked) {
                stringResource(R.string.settings_home_metric_masked_credits)
            } else {
                gpaReport.totalEarnedCredits.stripTrailingZeros().toPlainString()
            }
        ),
        SettingsHomeMetricSpec(
            id = "gpa",
            label = stringResource(R.string.settings_home_metric_gpa),
            value = if (privacyMasked) {
                stringResource(R.string.settings_home_metric_masked_gpa)
            } else {
                gpaReport.cumulativeGpa?.toPlainString()
                    ?: stringResource(R.string.settings_home_metric_placeholder)
            },
            highlight = true
        )
    )

    val gpaProvenanceKind = when {
        officialSnapshot != null -> ProvenanceBadgeKind.OFFICIAL
        state.attempts.isNotEmpty() -> ProvenanceBadgeKind.DERIVED
        else -> null
    }
    val gpaProvenanceDetail = when (gpaProvenanceKind) {
        ProvenanceBadgeKind.OFFICIAL -> stringResource(R.string.settings_home_gpa_source_official)
        ProvenanceBadgeKind.DERIVED -> stringResource(R.string.settings_home_gpa_source_derived)
        else -> null
    }

    val maskedShort = stringResource(R.string.settings_home_metric_masked_short)
    val categoryCredits = remember(state.attempts, privacyMasked, maskedShort) {
        if (state.attempts.isEmpty()) {
            emptyList()
        } else {
            val passed = state.attempts.filter { it.passed }.distinctBy { it.courseKey }
            CourseCategory.entries.map { category ->
                val sum = passed
                    .filter { it.category == category }
                    .fold(BigDecimal.ZERO) { acc, item -> acc.add(item.credits) }
                val text = if (privacyMasked) maskedShort else sum.stripTrailingZeros().toPlainString()
                category.label to text
            }
        }
    }
    val rulesCountByTerm = remember(state.terms, state.rules) {
        state.terms.associate { term -> term.id to state.rules.count { it.termId == term.id } }
    }
    val totalWeeks = (state.currentTerm?.weekCount ?: 20).coerceAtLeast(1)
    val daysToExam = state.currentTerm?.startDate?.plusWeeks(18)?.let { ChronoUnit.DAYS.between(today, it) }

    val primaryOnlineRoom = state.onlineRooms.firstOrNull()
    val onlineDevices = remember(primaryOnlineRoom) {
        primaryOnlineRoom?.let { decodeOnlineDevicesJson(it.devicesJson) }.orEmpty()
    }
    val primaryMeter = state.utilityMeters.firstOrNull()
    val latestReading = remember(primaryMeter, state.utilityReadings) {
        primaryMeter?.let { meter ->
            state.utilityReadings
                .filter { it.meterId == meter.id }
                .maxByOrNull { it.recordedAtEpochMs }
        }
    }
    val roomSummaryTitle = when {
        primaryOnlineRoom != null -> primaryOnlineRoom.roomName
        primaryMeter != null -> "${primaryMeter.roomName} · ${primaryMeter.name}"
        else -> stringResource(R.string.settings_home_service_utility_unbound)
    }
    val onlineFallbackText = stringResource(R.string.settings_home_service_utility_online_fallback)
    val roomSummaryValue = when {
        onlineDevices.isNotEmpty() -> {
            onlineDevices.joinToString(" · ") { it.balanceRaw.ifBlank { onlineFallbackText } }
        }
        latestReading != null && primaryMeter != null -> {
            stringResource(R.string.settings_home_service_utility_remaining_fmt, latestReading.value.toString(), primaryMeter.unit)
        }
        else -> stringResource(R.string.settings_home_service_utility_bind_hint)
    }

    val todayFocusMinutes = remember(state.completedFocusSessions, today) {
        state.completedFocusSessions.todayFocusMinutes(today, HAUT_ZONE_ID)
    }
    val totalFocusMinutes = remember(state.completedFocusSessions) {
        state.completedFocusSessions.totalFocusMinutes()
    }
    val waitingParcelCount = state.parcelItems.count { it.isPendingPickup() }
    val activeBookingPlans = state.libraryBookingPlans.count { it.status !in TERMINAL_BOOKING_STATUSES }
    val peachFormatted = state.cloudBinding?.let {
        "%.2f".format(it.peachBalanceMicropeach.toDouble() / 10_000.0)
    }
    val enabledPluginCount = state.extensionPlugins.count { it.status == "ENABLED" }

    val quickTiles = buildSettingsHomeQuickTiles(
        isHautCampus = isHautCampus,
        waitingParcelCount = waitingParcelCount,
        totalParcelCount = state.parcelItems.size,
        roomSummaryTitle = roomSummaryTitle,
        roomSummaryValue = roomSummaryValue,
        activeBookingPlans = activeBookingPlans,
        activeFocusDurationMinutes = state.activeFocusSession?.durationMinutes,
        todayFocusMinutes = todayFocusMinutes,
        totalFocusMinutes = totalFocusMinutes,
        onNavigateToParcelHub = onNavigateToParcelHub,
        onNavigateToElectricity = onNavigateToElectricity,
        onNavigateToDorm = onNavigateToDorm,
        onNavigateToCloudSeatBooking = onNavigateToCloudSeatBooking,
        onNavigateToFocus = onNavigateToFocus
    )

    val campusLifeEntries = buildList {
        if (isHautCampus) {
            add(
                SettingsHomeServiceEntry(
                    id = "dorm",
                    title = stringResource(R.string.settings_home_service_dorm_title),
                    subtitle = stringResource(R.string.settings_home_service_dorm_subtitle),
                    trailingActionLabel = stringResource(R.string.settings_home_service_dorm_action),
                    onClick = onNavigateToDorm
                )
            )
        }
        add(
            SettingsHomeServiceEntry(
                id = "teamtime",
                title = stringResource(R.string.settings_home_service_teamtime_title),
                subtitle = stringResource(R.string.settings_home_service_teamtime_subtitle),
                trailingActionLabel = stringResource(R.string.settings_home_service_teamtime_action),
                onClick = onNavigateToTeamTime
            )
        )
        add(
            SettingsHomeServiceEntry(
                id = "facility_radar",
                title = stringResource(R.string.settings_home_service_radar_title),
                subtitle = stringResource(R.string.settings_home_service_radar_subtitle),
                trailingActionLabel = stringResource(R.string.settings_home_service_radar_action),
                onClick = onNavigateToFacilityRadar
            )
        )
        add(
            SettingsHomeServiceEntry(
                id = "opportunities",
                title = stringResource(R.string.settings_home_service_opportunities_title),
                subtitle = stringResource(R.string.settings_home_service_opportunities_subtitle),
                trailingActionLabel = stringResource(R.string.settings_home_service_opportunities_action),
                onClick = onNavigateToOpportunities
            )
        )
        add(
            SettingsHomeServiceEntry(
                id = "procedures",
                title = stringResource(R.string.settings_home_service_procedures_title),
                subtitle = stringResource(R.string.settings_home_service_procedures_subtitle),
                trailingActionLabel = stringResource(R.string.settings_home_service_procedures_action),
                onClick = onNavigateToProcedures
            )
        )
    }

    val toolsAndAssistantEntries = listOf(
        SettingsHomeServiceEntry(
            id = "automation",
            title = stringResource(R.string.settings_home_service_automation_title),
            subtitle = stringResource(R.string.settings_home_service_automation_subtitle),
            trailingActionLabel = stringResource(R.string.settings_home_service_automation_action),
            onClick = onNavigateToAutomation
        ),
        // AI 服务：BYOK 配置入口（保持路由薄封装）
        SettingsHomeServiceEntry(
            id = "ai_service",
            title = stringResource(R.string.settings_home_service_ai_title),
            subtitle = stringResource(R.string.settings_home_service_ai_subtitle),
            trailingActionLabel = stringResource(R.string.settings_home_service_ai_action),
            onClick = onNavigateToAiService
        ),
        // 课程问答：本地资料与 BYOK 预览单次发送入口（保持路由薄封装）
        SettingsHomeServiceEntry(
            id = "knowledge_qa",
            title = stringResource(R.string.settings_home_service_knowledge_qa_title),
            subtitle = stringResource(R.string.settings_home_service_knowledge_qa_subtitle),
            trailingActionLabel = stringResource(R.string.settings_home_service_knowledge_qa_action),
            onClick = onNavigateToKnowledgeQa
        ),
        SettingsHomeServiceEntry(
            id = "global_search",
            title = stringResource(R.string.settings_home_service_search_title),
            subtitle = stringResource(R.string.settings_home_service_search_subtitle),
            trailingActionLabel = stringResource(R.string.settings_home_service_search_action),
            onClick = onNavigateToGlobalSearch
        ),
        SettingsHomeServiceEntry(
            id = "inbox",
            title = stringResource(R.string.settings_home_service_inbox_title),
            subtitle = stringResource(R.string.settings_home_service_inbox_subtitle),
            trailingActionLabel = stringResource(R.string.settings_home_service_inbox_action),
            onClick = onNavigateToInbox
        )
    )

    val communityGroup = buildSettingsHomeCommunityGroup(
        momentsPostCount = state.prefs.campusMomentsSnapshot.posts.size,
        bookListingCount = state.prefs.campusMomentsSnapshot.bookListings.size,
        clubCount = state.prefs.campusCommunityCatalog.clubs.size,
        competitionCount = state.prefs.campusCommunityCatalog.competitions.size,
        onNavigateToMoments = onNavigateToMoments,
        onNavigateToCommunity = onNavigateToCommunity,
        onNavigateToFeedbackChannels = onNavigateToFeedbackChannels,
        onNavigateToCompetitions = onNavigateToCompetitions
    )

    val accountEntries = listOf(
        SettingsHomeServiceEntry(
            id = "cloud_account",
            title = stringResource(R.string.settings_home_service_cloud_title),
            subtitle = if (state.cloudBinding != null) {
                stringResource(
                    R.string.settings_home_service_cloud_logged_in_fmt,
                    state.cloudBinding.displayName,
                    enabledPluginCount
                )
            } else {
                stringResource(R.string.settings_home_service_cloud_guest)
            },
            badgeText = peachFormatted?.let {
                stringResource(R.string.settings_home_service_cloud_peach_fmt, it)
            },
            trailingActionLabel = if (peachFormatted == null) {
                stringResource(R.string.settings_home_service_cloud_login_action)
            } else {
                null
            },
            onClick = onNavigateToXpeachCloud
        ),
        SettingsHomeServiceEntry(
            id = "sync_history",
            title = stringResource(R.string.settings_home_service_sync_history_title),
            subtitle = if (latestAuditFormatted != null) {
                stringResource(
                    R.string.settings_home_service_sync_history_recent_fmt,
                    latestAuditFormatted,
                    state.courses.size
                )
            } else {
                stringResource(R.string.settings_home_service_sync_history_empty)
            },
            trailingActionLabel = stringResource(R.string.settings_home_service_sync_history_action),
            onClick = onShowImportHistory
        )
    )

    val serviceGroups = listOf(
        SettingsHomeServiceGroup(
            id = "campus_life",
            title = stringResource(R.string.settings_home_group_campus_title),
            subtitle = stringResource(R.string.settings_home_group_campus_subtitle),
            entries = campusLifeEntries
        ),
        SettingsHomeServiceGroup(
            id = "tools_assistant",
            title = stringResource(R.string.settings_home_group_tools_title),
            subtitle = stringResource(R.string.settings_home_group_tools_subtitle),
            entries = toolsAndAssistantEntries
        ),
        communityGroup,
        SettingsHomeServiceGroup(
            id = "account_extensions",
            title = stringResource(R.string.settings_home_group_account_title),
            subtitle = stringResource(R.string.settings_home_group_account_subtitle),
            entries = accountEntries,
            slotBeforeLastEntry = settingsEntriesContent
        )
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        SettingsHomeAccountBanner(
            studentProfile = state.studentProfile,
            activeSchoolName = activeSchool.displayName,
            privacyMasked = privacyMasked,
            latestAudit = latestAudit,
            metrics = metrics,
            gpaProvenanceKind = gpaProvenanceKind,
            gpaProvenanceDetail = gpaProvenanceDetail,
            categoryCredits = categoryCredits,
            currentTerm = state.currentTerm,
            terms = state.terms,
            rulesCountByTerm = rulesCountByTerm,
            currentTeachingWeek = currentTeachingWeek,
            totalWeeks = totalWeeks,
            daysToExam = daysToExam,
            onSwitchSchool = onNavigateToSchoolCenter,
            onEditProfile = { onAction(SettingsHomeUiAction.ShowEditProfileDialog) },
            onSyncNow = onSyncNow,
            onSelectTerm = { onAction(SettingsHomeUiAction.SelectCurrentTerm(it)) }
        )

        SettingsHomeServiceGrid(
            quickTiles = quickTiles,
            serviceGroups = serviceGroups
        )

        ProfileDisclaimerSection()
    }
}
