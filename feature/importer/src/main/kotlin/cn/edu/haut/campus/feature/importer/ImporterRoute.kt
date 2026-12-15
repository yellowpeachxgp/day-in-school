package cn.edu.haut.campus.feature.importer

import android.webkit.WebView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import cn.edu.haut.campus.core.academic.HautAcademicEndpoints
import cn.edu.haut.campus.core.academic.HautLiveAcademicClient
import cn.edu.haut.campus.core.academic.HautSessionManager
import cn.edu.haut.campus.core.academic.HautZfsoftParser
import cn.edu.haut.campus.core.academic.TimetableInterchangeAdapter
import cn.edu.haut.campus.core.academic.syncSummaryText
import cn.edu.haut.campus.core.campusservices.SchoolWebSessionManager
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.CourseImportConflictException
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.model.AcademicTermResolver
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.CourseSource
import cn.edu.haut.campus.core.model.ImportDiffPreview
import cn.edu.haut.campus.feature.importer.ui.ImporterBannerTone
import cn.edu.haut.campus.feature.importer.ui.ImporterScreenContent
import cn.edu.haut.campus.feature.importer.ui.ImporterTab
import cn.edu.haut.campus.feature.importer.ui.ImporterUiActions
import cn.edu.haut.campus.feature.importer.ui.ImporterUiSnapshot
import cn.edu.haut.campus.widget.common.WidgetRefreshCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val DefaultCsvTemplate: String = """
    # 课程名,教师,星期(1-7),开始节,结束节,周次,教室,学分
    编译原理,王志远,3,1,2,1-16周,莲1号教学楼1306,3.5
    数字图像处理,陈静,4,5,6,2-16周(双),莲4号教学楼4402,2.5
""".trimIndent()

@Composable
internal fun ImporterRoute(
    repository: CampusRepository,
    onNavigateToTimetable: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val currentTerm by repository.termRepository.currentTermFlow.collectAsState(initial = null)
    val courses by repository.timetableRepository.coursesFlow.collectAsState(initial = emptyList())
    val rules by repository.timetableRepository.rulesFlow.collectAsState(initial = emptyList())
    val periodTimes by repository.termRepository.periodTimesFlow.collectAsState(initial = emptyList())
    val unscheduledCourses by repository.timetableRepository.unscheduledCoursesFlow.collectAsState(initial = emptyList())
    val audits by repository.timetableRepository.importAuditsFlow.collectAsState(initial = emptyList())
    val prefs by repository.campusServicesRepository.preferencesFlow.collectAsState(initial = AppPreferencesState())

    var selectedTab by remember { mutableStateOf(ImporterTab.ACCOUNT_LOGIN) }
    var diffPreview by remember { mutableStateOf<ImportDiffPreview?>(null) }
    var pendingInterchangeMeta by remember {
        mutableStateOf<TimetableInterchangeAdapter.InterchangeParseResult?>(null)
    }
    var applyInterchangeCalendar by remember { mutableStateOf(true) }
    var overwriteUserEdits by remember { mutableStateOf(false) }
    var rememberForAutoSync by remember { mutableStateOf(true) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var statusBannerTone by remember { mutableStateOf(ImporterBannerTone.INFO) }
    var isSyncing by remember { mutableStateOf(false) }

    var studentIdInput by remember(prefs.savedStudentId) { mutableStateOf(prefs.savedStudentId ?: "") }
    var passwordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    // 历史查看学期只影响上方查看提示，默认请求仍跟随后台目标。
    var selectedXnm by remember(prefs.syncXnm, prefs.syncXqm) { mutableStateOf(prefs.syncXnm) }
    var selectedXqm by remember(prefs.syncXnm, prefs.syncXqm) { mutableStateOf(prefs.syncXqm) }
    val selectedTermId = remember(selectedXnm, selectedXqm) {
        HautAcademicEndpoints.toTermId(selectedXnm, selectedXqm)
    }
    val academicYears = remember { AcademicTermResolver.recentAcademicYears() }
    var csvInputText by remember { mutableStateOf(DefaultCsvTemplate) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val openTimetableFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val rawText = context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.bufferedReader(Charsets.UTF_8).readText()
                }.orEmpty()
                val parsed = TimetableInterchangeAdapter.parse(rawText)
                val termId = currentTerm?.id ?: AcademicTermResolver.defaultTermId()
                pendingInterchangeMeta = parsed
                diffPreview = repository.timetableRepository.previewCourseImportDiff(
                    termId = termId,
                    source = CourseSource.CSV_ICS,
                    candidates = parsed.candidates
                )
                statusBannerTone = if (parsed.warnings.isNotEmpty()) {
                    ImporterBannerTone.WARNING
                } else {
                    ImporterBannerTone.INFO
                }
                statusBanner = if (parsed.warnings.isNotEmpty()) {
                    context.getString(
                        R.string.importer_msg_parsed_preview_with_warnings,
                        parsed.candidates.size,
                        parsed.warnings.joinToString("；")
                    )
                } else {
                    context.getString(R.string.importer_msg_parsed_preview, parsed.candidates.size)
                }
            }.onFailure { err ->
                statusBannerTone = ImporterBannerTone.ERROR
                statusBanner = context.getString(
                    R.string.importer_msg_file_import_failed,
                    err.message ?: context.getString(R.string.importer_msg_file_format_fallback)
                )
            }
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val jsonText = TimetableInterchangeAdapter.exportJson(
                    term = currentTerm,
                    courses = courses,
                    rules = rules,
                    periodTimes = periodTimes
                )
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(jsonText.toByteArray(Charsets.UTF_8))
                }
                statusBannerTone = ImporterBannerTone.SUCCESS
                statusBanner = context.getString(R.string.importer_msg_export_json_done)
            }.onFailure { err ->
                statusBannerTone = ImporterBannerTone.ERROR
                statusBanner = context.getString(
                    R.string.importer_msg_export_failed,
                    err.message ?: context.getString(R.string.importer_msg_export_write_fallback)
                )
            }
        }
    }

    val exportMarkdownLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val mdText = TimetableInterchangeAdapter.exportMarkdown(
                    term = currentTerm,
                    courses = courses,
                    rules = rules,
                    periodTimes = periodTimes
                )
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(mdText.toByteArray(Charsets.UTF_8))
                }
                statusBannerTone = ImporterBannerTone.SUCCESS
                statusBanner = context.getString(R.string.importer_msg_export_md_done)
            }.onFailure { err ->
                statusBannerTone = ImporterBannerTone.ERROR
                statusBanner = context.getString(
                    R.string.importer_msg_export_failed,
                    err.message ?: context.getString(R.string.importer_msg_export_write_fallback)
                )
            }
        }
    }

    val triggerDirectSync: () -> Unit = {
        if (!isSyncing && passwordInput.isBlank() && prefs.hasSavedCredentials) {
            scope.launch {
                isSyncing = true
                statusBannerTone = ImporterBannerTone.INFO
                statusBanner = context.getString(R.string.importer_msg_syncing_term, selectedTermId)
                val res = repository.syncOrchestrator.performDynamicAcademicSync(
                    force = true, requestedTermId = selectedTermId
                )
                isSyncing = false
                res?.onSuccess { syncData ->
                    WidgetRefreshCoordinator.requestImmediateRefreshAll(context)
                    statusBannerTone = ImporterBannerTone.SUCCESS
                    statusBanner = syncData.syncSummaryText()
                }?.onFailure { err ->
                    statusBannerTone = ImporterBannerTone.ERROR
                    statusBanner = context.getString(
                        R.string.importer_msg_sync_failed,
                        err.message ?: context.getString(R.string.importer_msg_sync_saved_cred_fallback)
                    )
                }
            }
        } else if (!isSyncing && studentIdInput.isNotBlank() && passwordInput.isNotBlank()) {
            scope.launch {
                val plainPwd = passwordInput
                val year = selectedXnm
                val semester = selectedXqm
                val rememberTarget = rememberForAutoSync
                isSyncing = true
                statusBannerTone = ImporterBannerTone.INFO
                statusBanner = context.getString(R.string.importer_msg_syncing_term, selectedTermId)
                val result = HautLiveAcademicClient.fetchLiveAcademicData(
                    studentId = studentIdInput,
                    passwordPlain = plainPwd,
                    xnm = year,
                    xqm = semester
                )
                passwordInput = ""

                result.onSuccess { syncData ->
                    val applied = runCatching {
                        repository.syncOrchestrator.applyLiveSyncData(
                            syncData,
                            overwriteUserConflicts = overwriteUserEdits,
                            rememberTarget = rememberTarget
                        )
                    }
                    if (applied.isFailure) {
                        statusBannerTone = ImporterBannerTone.ERROR
                        statusBanner = context.getString(R.string.importer_msg_save_failed)
                        return@onSuccess
                    }
                    val credentialFailure = if (rememberTarget) {
                        val saved = runCatching {
                            repository.syncOrchestrator.saveAuthorizedSyncCredentials(
                                studentIdInput,
                                plainPwd,
                                year,
                                semester
                            )
                        }
                        repository.syncOrchestrator.setAutoSyncEnabled(saved.isSuccess)
                        saved.isFailure
                    } else {
                        false
                    }
                    WidgetRefreshCoordinator.requestImmediateRefreshAll(context)
                    diffPreview = null
                    statusBannerTone = if (credentialFailure) {
                        ImporterBannerTone.WARNING
                    } else {
                        ImporterBannerTone.SUCCESS
                    }
                    statusBanner = applied.getOrThrow().syncSummaryText() + if (credentialFailure) {
                        context.getString(R.string.importer_msg_cred_save_failed_suffix)
                    } else {
                        ""
                    }
                }.onFailure { err ->
                    statusBannerTone = ImporterBannerTone.ERROR
                    statusBanner = context.getString(
                        R.string.importer_msg_sync_failed,
                        err.message ?: context.getString(R.string.importer_msg_sync_direct_fallback)
                    )
                }
                isSyncing = false
            }
        }
    }

    val syncFromWebView: () -> Unit = sync@{
        if (isSyncing) return@sync
        val webView = webViewRef ?: return@sync
        val year = selectedXnm
        val semester = selectedXqm
        isSyncing = true
        statusBannerTone = ImporterBannerTone.INFO
        statusBanner = context.getString(R.string.importer_msg_syncing_term, selectedTermId)
        scope.launch {
            try {
                val snapshot = webView.readAcademicSnapshot(year, semester)
                if (snapshot == null || webView !== webViewRef || selectedTab != ImporterTab.WEB_LOGIN) {
                    statusBannerTone = ImporterBannerTone.WARNING
                    statusBanner = context.getString(R.string.importer_msg_web_not_logged_in)
                    return@launch
                }
                val applied = repository.syncOrchestrator.applyWebAcademicSync(snapshot)
                if (applied.hasUpdates) {
                    WidgetRefreshCoordinator.requestImmediateRefreshAll(context)
                    diffPreview = null
                }
                statusBannerTone = if (applied.complete) ImporterBannerTone.SUCCESS else ImporterBannerTone.WARNING
                statusBanner = applied.summaryText()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                statusBannerTone = ImporterBannerTone.ERROR
                statusBanner = context.getString(R.string.importer_msg_save_failed)
            } finally {
                isSyncing = false
            }
        }
    }

    val activeTermId = currentTerm?.id ?: selectedTermId
    val pendingPracticeCount = unscheduledCourses.count { it.termId == activeTermId }

    val snapshot = ImporterUiSnapshot(
        termSubtitle = currentTerm?.displayName ?: selectedTermId,
        selectedTab = selectedTab,
        studentIdInput = studentIdInput,
        passwordInput = passwordInput,
        showPassword = showPassword,
        hasSavedCredentials = prefs.hasSavedCredentials,
        savedStudentId = prefs.savedStudentId,
        academicReauthenticationRequired = prefs.academicReauthenticationRequired,
        selectedXnm = selectedXnm,
        selectedXqm = selectedXqm,
        academicYears = academicYears,
        rememberForAutoSync = rememberForAutoSync,
        isSyncing = isSyncing,
        timetableInterchangeEnabled = prefs.timetableInterchangeEnabled,
        csvInputText = csvInputText,
        statusBanner = statusBanner,
        statusBannerTone = statusBannerTone,
        pendingPracticeCourseCount = pendingPracticeCount,
        diffPreview = diffPreview,
        hasCalendarMetadata = pendingInterchangeMeta?.hasCalendarMetadata == true,
        applyInterchangeCalendar = applyInterchangeCalendar,
        overwriteUserEdits = overwriteUserEdits,
        audits = audits
    )

    val actions = ImporterUiActions(
        onBack = onBack,
        onSelectTab = { selectedTab = it },
        onNavigateToTimetable = onNavigateToTimetable,
        onStudentIdChange = { studentIdInput = it },
        onPasswordChange = { passwordInput = it },
        onToggleShowPassword = { showPassword = !showPassword },
        onSelectAcademicYear = { if (!isSyncing) selectedXnm = it },
        onSelectSemester = { if (!isSyncing) selectedXqm = it },
        onRememberForAutoSyncChange = { rememberForAutoSync = it },
        onTriggerDirectSync = triggerDirectSync,
        onRefreshWebView = { webViewRef?.loadUrl(HautAcademicEndpoints.CAS_SSO_ENTRY_URL) },
        onSyncFromWebView = syncFromWebView,
        onClearWebSession = {
            scope.launch {
                HautSessionManager.clearAuthorizedSessionCookies()
                SchoolWebSessionManager.clearAllSchoolWebSessions(webViewRef)
                statusBannerTone = ImporterBannerTone.INFO
                statusBanner = context.getString(R.string.importer_msg_web_cleared)
            }
        },
        onPickTimetableFile = {
            openTimetableFileLauncher.launch(
                arrayOf("application/json", "text/markdown", "text/plain", "*/*")
            )
        },
        onExportMarkdown = { exportMarkdownLauncher.launch("haut-timetable-v1.md") },
        onExportJson = { exportJsonLauncher.launch("haut-timetable-v1.json") },
        onCsvInputChange = { csvInputText = it },
        onParseText = {
            scope.launch {
                val termId = currentTerm?.id ?: AcademicTermResolver.defaultTermId()
                val trimmed = csvInputText.trim()
                val isInterchangeFormat = trimmed.startsWith("{") ||
                    trimmed.startsWith("[") ||
                    trimmed.contains("| 课程") ||
                    trimmed.contains("```json")
                if (isInterchangeFormat) {
                    runCatching {
                        val parsed = TimetableInterchangeAdapter.parse(trimmed)
                        pendingInterchangeMeta = parsed
                        diffPreview = repository.timetableRepository.previewCourseImportDiff(
                            termId = termId,
                            source = CourseSource.CSV_ICS,
                            candidates = parsed.candidates
                        )
                        statusBannerTone = ImporterBannerTone.INFO
                        statusBanner = context.getString(
                            R.string.importer_msg_parsed_preview,
                            parsed.candidates.size
                        )
                    }.onFailure { err ->
                        statusBannerTone = ImporterBannerTone.ERROR
                        statusBanner = context.getString(
                            R.string.importer_msg_parse_text_failed,
                            err.message ?: context.getString(R.string.importer_msg_parse_text_fallback)
                        )
                    }
                } else {
                    pendingInterchangeMeta = null
                    val candidates = HautZfsoftParser.parseCsvSchedule(csvInputText)
                    diffPreview = repository.timetableRepository.previewCourseImportDiff(
                        termId = termId,
                        source = CourseSource.CSV_ICS,
                        candidates = candidates
                    )
                    statusBannerTone = ImporterBannerTone.INFO
                    statusBanner = context.getString(
                        R.string.importer_msg_parsed_preview,
                        candidates.size
                    )
                }
            }
        },
        onApplyInterchangeCalendarChange = { applyInterchangeCalendar = it },
        onKeepLocalEditsChange = { keepLocal -> overwriteUserEdits = !keepLocal },
        onCommitDiffImport = {
            val preview = diffPreview ?: return@ImporterUiActions
            scope.launch {
                try {
                    repository.timetableRepository.commitCourseImportDiffWithActor(
                        preview = preview,
                        overwriteUserConflicts = overwriteUserEdits,
                        actor = Actor.USER
                    )
                } catch (conflict: CourseImportConflictException) {
                    diffPreview = null
                    pendingInterchangeMeta = null
                    statusBannerTone = ImporterBannerTone.WARNING
                    statusBanner = conflict.message
                    return@launch
                }
                val calMeta = pendingInterchangeMeta
                if (calMeta != null && calMeta.hasCalendarMetadata && applyInterchangeCalendar) {
                    repository.termRepository.applyInterchangeCalendarMetadata(
                        termId = preview.termId,
                        semesterStart = calMeta.semesterStart,
                        totalWeeks = calMeta.totalWeeks,
                        sectionTimes = calMeta.sectionTimes.map { it.toPeriodTime() }
                    )
                }
                WidgetRefreshCoordinator.requestImmediateRefreshAll(context)
                diffPreview = null
                pendingInterchangeMeta = null
                statusBannerTone = ImporterBannerTone.SUCCESS
                statusBanner = context.getString(R.string.importer_msg_saved_timetable)
            }
        },
        onCancelDiffPreview = {
            diffPreview = null
            pendingInterchangeMeta = null
        }
    )

    ImporterScreenContent(
        snapshot = snapshot,
        viewState = CampusViewState.Content,
        actions = actions,
        webViewSlot = { webModifier ->
            ImporterHardenedSchoolWebView(
                modifier = webModifier,
                onWebViewReady = { webViewRef = it }
            )
        }
    )
}
