package cn.edu.haut.campus.feature.knowledge

import android.content.ContentResolver
import android.net.Uri
import cn.edu.haut.campus.core.knowledge.ArchiveCommitPermit
import cn.edu.haut.campus.core.knowledge.ArchiveMaterialRequest
import cn.edu.haut.campus.core.knowledge.CourseMaterialKind
import cn.edu.haut.campus.core.knowledge.CoursePackageExport
import cn.edu.haut.campus.core.knowledge.CoursePackageImport
import cn.edu.haut.campus.core.knowledge.KnowledgeRepository
import cn.edu.haut.campus.core.knowledge.ReviewScheduleResultStatus
import cn.edu.haut.campus.core.textextract.ExtractionConfirmationState
import cn.edu.haut.campus.core.textextract.TextExtractHashes
import cn.edu.haut.campus.feature.knowledge.ui.StudyAction
import cn.edu.haut.campus.feature.knowledge.ui.StudyForm
import java.time.LocalTime
import kotlinx.coroutines.CancellationException

internal class CourseStudyOperations(
    private val runtime: CourseStudyRuntime,
    private val store: KnowledgeRepository,
    private val course: StudyCourse,
    private val resolver: ContentResolver
) {
    private val association = course.association
    private val scope = runtime.scope

    suspend fun submit(form: StudyForm, permit: CourseMaterialImportPermit, uri: Uri? = null): String {
        permit.admit()
        require(form.valid && (uri == null || uri.scheme == ContentResolver.SCHEME_CONTENT))
        val zone = runtime.zone
        val due = form.dateTime(form.due)?.atZone(zone)?.toInstant()
        return when (form.action) {
            StudyAction.FILE -> {
                val request = readCourseMaterialDocument(resolver, requireNotNull(uri), scope,
                    association.copy(teachingWeek = form.week.toInt()), runtime.maxPhotoPixels, permit)
                val document = if (!form.slides) request else try {
                    ArchiveMaterialRequest(scope, request.course, CourseMaterialKind.SLIDES, request.title,
                        request.note, request.fileName, request.mimeType, request.contentBytes)
                } finally {
                    request.contentBytes.fill(0)
                }
                save(document, permit)
            }
            StudyAction.NOTE, StudyAction.ASSIGNMENT -> {
                val assignment = form.action == StudyAction.ASSIGNMENT
                val title = form.title.trim()
                val bytes = listOf(title, form.text.trim()).filter { it.isNotEmpty() }.joinToString("\n").toByteArray()
                val request = try {
                    ArchiveMaterialRequest(scope, association.copy(teachingWeek = form.week.toInt()),
                        if (assignment) CourseMaterialKind.ASSIGNMENT else CourseMaterialKind.NOTE,
                        title, null, "$title.txt", "text/plain", bytes, due, zone)
                } finally {
                    bytes.fill(0)
                }
                save(request, permit)
            }
            StudyAction.REVIEW -> {
                runtime.plan(store, association).add(form.title, form.week.toInt(), form.minutes.toInt(), due,
                    form.dateTime(form.start)?.atZone(zone)?.toInstant(), form.materialId)
                if (form.start.isBlank()) "复习任务已保存。可点「安排一周」加入日程。" else "已将手动复习加入日程。"
            }
            StudyAction.COMPLETE -> {
                runtime.plan(store, association).complete(requireNotNull(form.taskId), form.blockId, form.mastery.toInt())
                "复习记录已保存。"
            }
            StudyAction.PLAN -> {
                val result = runtime.plan(store, association, form.exam).scheduleWeek(
                    LocalTime.parse(form.from), LocalTime.parse(form.until), form.exam?.id, form.taskId
                )
                if (result.status == ReviewScheduleResultStatus.EMPTY) return "没有待做任务，请先新建复习。"
                buildList {
                    add("本次安排 ${result.placements.size} 个复习时段。")
                    addAll(result.warnings)
                    result.unscheduledTasks.forEach { add(it.task.title + " · " + it.reason) }
                }.joinToString("\n")
            }
            StudyAction.EXPORT -> export(prepareExport(form.exportIds, permit), requireNotNull(uri), permit)
            StudyAction.RESTORE -> error("迁入前请核对资料包")
        }
    }

    suspend fun prepareExport(ids: Set<String>?, permit: CourseMaterialImportPermit): CoursePackageExport {
        permit.admit()
        return store.prepareTermPackage(scope, association, ids)
    }

    suspend fun export(plan: CoursePackageExport, uri: Uri, permit: CourseMaterialImportPermit): String {
        require(uri.scheme == ContentResolver.SCHEME_CONTENT)
        permit.admit()
        val summary = plan.writeTo {
            permit.admit()
            requireNotNull(resolver.openOutputStream(uri, "w"))
        }
        return "已导出 ${summary.materialCount} 份资料。"
    }

    private suspend fun save(request: ArchiveMaterialRequest, permit: CourseMaterialImportPermit): String {
        try {
            permit.admit()
            val material = store.archiveMaterial(request, commitPermit = ArchiveCommitPermit { mark -> permit.authorizeArchiveCommit(mark) })
            return when {
                material.assignment != null -> "作业已归档，截止时间已加入日程。"
                material.extraction?.confirmationState == ExtractionConfirmationState.UNCONFIRMED ->
                    "资料已归档。打开资料并逐页核对原件后即可搜索。"
                else -> "已保存到第 ${material.course.teachingWeek} 周。"
            }
        } finally {
            request.contentBytes.fill(0)
        }
    }

    suspend fun readPackage(uri: Uri, permit: CourseMaterialImportPermit): CoursePackageImport {
        require(uri.scheme == ContentResolver.SCHEME_CONTENT)
        permit.admit()
        return requireNotNull(resolver.openInputStream(uri)).use { CoursePackageImport.read(it, scope, association) }
    }

    suspend fun restore(bundle: CoursePackageImport, permit: CourseMaterialImportPermit): String {
        val existing = store.listMaterials(scope, association.courseId).filter { it.course.termId == association.termId }
            .map { Triple(it.course.teachingWeek, it.kind, it.contentSha256) }.toMutableSet()
        var saved = 0
        var failed = 0
        for (request in bundle.documents) {
            permit.admit()
            val identity = Triple(request.course.teachingWeek, request.kind, TextExtractHashes.sha256Hex(request.contentBytes))
            if (identity in existing) continue
            try {
                validatePackageDocument(request, runtime.maxPhotoPixels)
                save(request, permit)
                existing.add(identity)
                saved++
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed++
            }
        }
        return "已迁入 $saved 份，跳过重复 ${bundle.documents.size - saved - failed} 份，失败 $failed 份。请重新核对识别文字。"
    }
}
