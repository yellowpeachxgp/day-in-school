package cn.edu.haut.campus.core.knowledge

import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.SchoolAccountScope
import java.io.OutputStream

/**
 * 受宿主管理的单次归档在最外层事务写完后申请成功返回。
 * 许可实现与撤权串行，获准时同步执行 mark，拒绝时抛出取消。执行 mark 后不再挂起。
 */
fun interface ArchiveCommitPermit {
    suspend fun authorize(mark: () -> Unit)
}

/** 课程知识空间端口。实现必须本地优先、按 scope 隔离，不得联网或代理 AI。 */
interface KnowledgeRepository : AutoCloseable {
    /** 关闭工厂创建的 outbox 门面；调用后本 repository 不得再写入。 */
    suspend fun archiveMaterial(
        request: ArchiveMaterialRequest,
        actor: Actor = Actor.USER,
        commitPermit: ArchiveCommitPermit? = null
    ): CourseMaterial

    suspend fun getMaterial(scope: SchoolAccountScope, materialId: String): CourseMaterial?

    /** 读取当前身份归档的原件，供本机核对抽取结果。 */
    suspend fun readMaterialContent(scope: SchoolAccountScope, materialId: String): ByteArray?

    suspend fun listMaterials(
        scope: SchoolAccountScope,
        courseId: String? = null,
        teachingWeek: Int? = null
    ): List<CourseMaterial>

    suspend fun searchMaterials(
        scope: SchoolAccountScope,
        text: String,
        courseId: String? = null,
        teachingWeek: Int? = null,
        limit: Int = 20
    ): List<KnowledgeSearchHit>

    /** 限定学期后再截取命中，避免另一学期的同名课把当前学期资料挤出首屏。 */
    suspend fun searchWithinCourse(
        scope: SchoolAccountScope,
        text: String,
        courseId: String,
        termId: String?,
        teachingWeek: Int? = null,
        limit: Int = 20
    ): List<KnowledgeSearchHit> = searchMaterials(scope, text, courseId, teachingWeek, limit)
        .filter { it.course.courseId == courseId && it.course.termId == termId }

    /**
     * 读取某份资料已归档抽取文本的行级 payload，供问答证据扩展与原文回溯使用。
     * 返回行保持零基 pageIndex/lineIndex；pageIndex 非空时只返回该页。没有抽取结果或资料不存在时返回空列表。
     */
    suspend fun readExtractionLines(
        scope: SchoolAccountScope,
        materialId: String,
        pageIndex: Int? = null
    ): List<KnowledgeTextLine>

    suspend fun setExtractionConfirmed(
        scope: SchoolAccountScope,
        materialId: String,
        confirmed: Boolean,
        actor: Actor = Actor.USER,
        expectedMaterial: CourseMaterial? = null
    ): CourseMaterial

    suspend fun upsertReviewTask(task: ReviewTask, actor: Actor = Actor.USER): ReviewTask

    suspend fun listReviewTasks(
        scope: SchoolAccountScope,
        courseId: String? = null,
        state: ReviewTaskState? = null
    ): List<ReviewTask>

    /** 在选择保存位置之前冻结清单和原件引用。未指定资料时选择本课本学期全部资料。 */
    suspend fun prepareTermPackage(
        scope: SchoolAccountScope,
        course: CourseAssociation,
        materialIds: Set<String>? = null
    ): CoursePackageExport = throw UnsupportedOperationException("当前资料库无法预检课程资料包")

    /** 仅导出所选教学班和学期，包括明确未指定学期的本地课程。 */
    suspend fun exportTermPackage(
        scope: SchoolAccountScope,
        course: CourseAssociation,
        output: OutputStream
    ): KnowledgeExportSummary {
        require(listMaterials(scope, course.courseId).all { it.course.termId == course.termId })
        return exportCoursePackage(scope, course.courseId, output)
    }

    /** 导出为 zip；实现不得把未请求的其它课程或其它 scope 混入。 */
    suspend fun exportCoursePackage(
        scope: SchoolAccountScope,
        courseId: String,
        output: OutputStream,
        teachingWeeks: Set<Int> = emptySet()
    ): KnowledgeExportSummary
}
