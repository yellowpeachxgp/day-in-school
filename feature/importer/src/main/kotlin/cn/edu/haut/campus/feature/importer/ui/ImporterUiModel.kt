package cn.edu.haut.campus.feature.importer.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.model.AcademicTermResolver
import cn.edu.haut.campus.core.model.CourseSource
import cn.edu.haut.campus.core.model.ImportAudit
import cn.edu.haut.campus.core.model.ImportDiffPreview
import cn.edu.haut.campus.feature.importer.R

/**
 * 导入器 3 类数据入口标签页。
 */
enum class ImporterTab(val index: Int, @StringRes val labelRes: Int) {
    ACCOUNT_LOGIN(0, R.string.importer_tab_account_login),
    WEB_LOGIN(1, R.string.importer_tab_web_login),
    FILE_IMPORT(2, R.string.importer_tab_file_import);

    companion object {
        fun fromIndex(index: Int): ImporterTab =
            entries.firstOrNull { it.index == index } ?: ACCOUNT_LOGIN
    }
}

/**
 * 顶部状态横幅语义色阶。
 */
enum class ImporterBannerTone {
    INFO,
    SUCCESS,
    WARNING,
    ERROR
}

/**
 * 纯 UI 展示快照，解耦 Repository 与 Android 平台副作用，供生产路由与 PreviewFixtures 共用。
 */
@Immutable
data class ImporterUiSnapshot(
    val termSubtitle: String,
    val selectedTab: ImporterTab = ImporterTab.ACCOUNT_LOGIN,
    val studentIdInput: String = "",
    val passwordInput: String = "",
    val showPassword: Boolean = false,
    val hasSavedCredentials: Boolean = false,
    val savedStudentId: String? = null,
    val academicReauthenticationRequired: Boolean = false,
    val selectedXnm: String = "2025",
    val selectedXqm: String = AcademicTermResolver.SPRING_SEMESTER_CODE,
    val academicYears: List<String> = DEFAULT_PREVIEW_YEARS,
    val rememberForAutoSync: Boolean = true,
    val isSyncing: Boolean = false,
    val timetableInterchangeEnabled: Boolean = true,
    val csvInputText: String = "",
    val statusBanner: String? = null,
    val statusBannerTone: ImporterBannerTone = ImporterBannerTone.INFO,
    val pendingPracticeCourseCount: Int = 0,
    val diffPreview: ImportDiffPreview? = null,
    val hasCalendarMetadata: Boolean = false,
    val applyInterchangeCalendar: Boolean = true,
    val overwriteUserEdits: Boolean = false,
    val audits: List<ImportAudit> = emptyList(),
    val offlineOnly: Boolean = false
) {
    val canStartDirectSync: Boolean
        get() = !offlineOnly && !isSyncing &&
            studentIdInput.isNotBlank() &&
            (passwordInput.isNotBlank() || hasSavedCredentials)

    companion object {
        val DEFAULT_PREVIEW_YEARS: List<String> = listOf("2025", "2024", "2023", "2022")
    }
}

/**
 * 纯 UI 交互回调集合，全部提供默认空实现以便 Preview 与测试按需覆写。
 */
@Immutable
data class ImporterUiActions(
    val onBack: () -> Unit = {},
    val onSelectTab: (ImporterTab) -> Unit = {},
    val onNavigateToTimetable: () -> Unit = {},
    val onStudentIdChange: (String) -> Unit = {},
    val onPasswordChange: (String) -> Unit = {},
    val onToggleShowPassword: () -> Unit = {},
    val onSelectAcademicYear: (String) -> Unit = {},
    val onSelectSemester: (String) -> Unit = {},
    val onRememberForAutoSyncChange: (Boolean) -> Unit = {},
    val onTriggerDirectSync: () -> Unit = {},
    val onRefreshWebView: () -> Unit = {},
    val onSyncFromWebView: () -> Unit = {},
    val onClearWebSession: () -> Unit = {},
    val onPickTimetableFile: () -> Unit = {},
    val onExportMarkdown: () -> Unit = {},
    val onExportJson: () -> Unit = {},
    val onCsvInputChange: (String) -> Unit = {},
    val onParseText: () -> Unit = {},
    val onApplyInterchangeCalendarChange: (Boolean) -> Unit = {},
    val onKeepLocalEditsChange: (Boolean) -> Unit = {},
    val onCommitDiffImport: () -> Unit = {},
    val onCancelDiffPreview: () -> Unit = {}
)

/**
 * 将 `:core:model` 的 [CourseSource] 诚实映射为设计系统 [ProvenanceBadgeKind]，
 * 区分教务直连同步、用户文件/手动导入与图片识别估算，杜绝伪装官方来源。
 */
internal fun CourseSource.toProvenanceBadgeKind(): ProvenanceBadgeKind = when (this) {
    CourseSource.OFFICIAL_JW -> ProvenanceBadgeKind.OFFICIAL
    CourseSource.CSV_ICS -> ProvenanceBadgeKind.USER_REPORTED
    CourseSource.OCR -> ProvenanceBadgeKind.ESTIMATED
    CourseSource.MANUAL -> ProvenanceBadgeKind.USER_REPORTED
}

@StringRes
internal fun CourseSource.toProvenanceShortLabelRes(): Int = when (this) {
    CourseSource.OFFICIAL_JW -> R.string.importer_provenance_official_sync
    CourseSource.CSV_ICS -> R.string.importer_provenance_user_import
    CourseSource.OCR -> R.string.importer_provenance_ocr_import
    CourseSource.MANUAL -> R.string.importer_provenance_manual_import
}

@StringRes
internal fun CourseSource.toProvenanceDetailRes(): Int = when (this) {
    CourseSource.OFFICIAL_JW -> R.string.importer_provenance_official_detail
    CourseSource.CSV_ICS -> R.string.importer_provenance_user_detail
    CourseSource.OCR -> R.string.importer_provenance_ocr_detail
    CourseSource.MANUAL -> R.string.importer_provenance_manual_detail
}

@StringRes
internal fun CourseSource.toAuditSourceLabelRes(): Int = when (this) {
    CourseSource.OFFICIAL_JW -> R.string.importer_audit_source_official
    CourseSource.CSV_ICS -> R.string.importer_audit_source_file
    CourseSource.OCR -> R.string.importer_audit_source_ocr
    CourseSource.MANUAL -> R.string.importer_audit_source_manual
}
