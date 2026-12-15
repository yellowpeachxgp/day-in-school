package cn.edu.haut.campus.core.knowledge

import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.textextract.ExtractionConfirmationState
import java.time.Instant
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** 错题只保存原文位置和统计，原文、输入内容均不复制到日程或日志。 */
data class QuizProgress(
    val pageIndex: Int,
    val lineIndex: Int,
    val attempts: Int,
    val mistakes: Int,
    val lastCorrect: Boolean
) {
    init {
        require(pageIndex >= 0 && lineIndex >= 0 && attempts > 0 && mistakes in 0..attempts)
    }
}

data class StudyPoint internal constructor(
    val taskId: String,
    val concept: String,
    val prerequisite: String?,
    val source: CourseMaterial,
    val line: KnowledgeTextLine,
    val prompt: String,
    val progress: QuizProgress?,
    val mastery: Int?
)

/** 仅从已经核对的文字出题。先修边必须来自明确语句，不按文件时间或语义相似性推断。 */
class CourseStudyGuide(
    private val repository: KnowledgeRepository,
    private val scope: SchoolAccountScope,
    private val course: CourseAssociation,
    private val clock: () -> Instant = Instant::now
) {
    suspend fun points(week: Int?): List<StudyPoint> {
        val tasks = repository.listReviewTasks(scope, course.courseId)
            .filter { it.course.termId == course.termId && it.quiz != null }.associateBy { it.id }
        val points = mutableListOf<StudyPoint>()
        val materials = repository.listMaterials(scope, course.courseId, week)
        for (material in materials.sortedBy { it.course.teachingWeek }) {
            currentCoroutineContext().ensureActive()
            if (!eligible(material)) continue
            val lines = repository.readExtractionLines(scope, material.id)
            if (repository.getMaterial(scope, material.id) != material) continue
            for (line in lines) {
                val candidate = extractPoint(material, line) ?: continue
                val task = tasks[candidate.taskId]
                points += candidate.copy(progress = task?.quiz, mastery = task?.masteryPercent)
            }
        }
        return points.sortedWith(compareByDescending<StudyPoint> { (it.progress?.mistakes ?: 0) > 0 }
            .thenBy { it.mastery ?: 50 })
    }

    suspend fun record(point: StudyPoint, answer: String): ReviewTask {
        require(answer.isNotBlank() && answer.length <= 128)
        val material = requireNotNull(repository.getMaterial(scope, point.source.id))
        require(material == point.source && eligible(material))
        val line = repository.readExtractionLines(scope, material.id, point.line.pageIndex).first { it == point.line }
        val question = requireNotNull(extractPoint(material, line))
        require(question.taskId == point.taskId)
        val current = repository.listReviewTasks(scope, course.courseId).singleOrNull { it.id == question.taskId }
        require(current == null || (current.materialId == material.id && current.course == material.course))
        require(current?.quiz == point.progress) { "题目已经作答，请更新后重试" }
        val correct = answer.trim().equals(question.concept, ignoreCase = true)
        val previous = current?.quiz
        val progress = QuizProgress(line.pageIndex, line.lineIndex, (previous?.attempts ?: 0) + 1,
            (previous?.mistakes ?: 0) + if (correct) 0 else 1, correct)
        val mastery = ((current?.masteryPercent ?: 50) + if (correct) 35 else -35).coerceIn(0, 100)
        val now = clock()
        val task = ReviewTask(
            id = question.taskId, scope = scope, course = material.course, materialId = material.id,
            title = "自测 · " + question.concept, note = null,
            state = ReviewTaskState.TODO, dueAt = current?.dueAt, estimatedMinutes = if (correct) 30 else 90,
            revision = (current?.revision ?: 0) + 1, createdAt = current?.createdAt ?: now, updatedAt = now,
            masteryPercent = mastery,
            successfulReviewCount = if (correct) (current?.successfulReviewCount ?: 0) + 1 else 0,
            lapseCount = current?.lapseCount ?: 0, lastReviewedAt = now, schedule = current?.schedule, quiz = progress
        )
        require(repository.getMaterial(scope, material.id) == material)
        return repository.upsertReviewTask(task)
    }

    private fun eligible(material: CourseMaterial) = material.scope == scope &&
        material.course.courseId == course.courseId && material.course.termId == course.termId &&
        material.extraction?.confirmationState == ExtractionConfirmationState.USER_CONFIRMED

    private fun extractPoint(material: CourseMaterial, line: KnowledgeTextLine): StudyPoint? {
        val text = line.text.trim().takeIf { it.length in 5..300 && it.none(Char::isISOControl) } ?: return null
        val relation = depends.matchEntire(text)
        val foundation = base.matchEntire(text)
        val explicit = definition.find(text)?.groupValues?.get(1)
        val concept = relation?.groupValues?.get(1) ?: foundation?.groupValues?.get(2) ?: explicit
            ?: KnowledgeQaQueryTerms.derive(text, 8).firstOrNull {
                it.length in 2..16 && text.contains(it) && it.length + 3 <= text.length
            } ?: return null
        val prerequisite = relation?.groupValues?.get(2) ?: foundation?.groupValues?.get(1)
        if (concept == prerequisite || concept.isBlank() || text.replace(concept, "").isBlank()) return null
        val id = stableReviewTaskId("quiz|${material.id}|${line.pageIndex}|${line.lineIndex}|$text|$concept")
        return StudyPoint(id, concept, prerequisite, material, line, text.replace(concept, "____"), null, null)
    }

    private companion object {
        const val TERM = "([\\p{L}\\p{N}·_-]{2,24}?)"
        val depends = Regex("^$TERM(?:依赖于|依赖|需要先掌握|的先修知识是|的先修是)$TERM[。.！]?$")
        val base = Regex("^$TERM(?:是|为)$TERM(?:的基础|的先修知识|的前提)[。.！]?$")
        val definition = Regex("^$TERM(?:是指|指的是|定义为|是|[：:])(?=.{2})")
    }
}
