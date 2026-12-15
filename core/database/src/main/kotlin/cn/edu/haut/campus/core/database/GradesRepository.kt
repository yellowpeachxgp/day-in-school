package cn.edu.haut.campus.core.database

import androidx.datastore.preferences.core.edit
import androidx.room.withTransaction
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.CourseSource
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.GradeAttempt
import cn.edu.haut.campus.core.model.StudentProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.math.BigDecimal
import java.util.UUID

/**
 * 成绩记录、官方绩点、隐私偏好和学籍档案。
 */
class GradesRepository internal constructor(
    private val environment: CampusRepositoryEnvironment
) {
    private val database = environment.database
    private val dao = environment.dao
    private val preferences = environment.preferences

    val studentProfileFlow: Flow<StudentProfile?> =
        dao.observeStudentProfile().map { it?.toDomain() }

    val gradeAttemptsFlow: Flow<List<GradeAttempt>> =
        dao.observeGradeAttempts().map { list -> list.map { it.toDomain() } }

    /** 网页和直连只能提交教务成绩快照。 */
    internal suspend fun replaceOfficialGrades(attempts: List<GradeAttempt>, actorDetail: String): Boolean =
        writeGrades(attempts, actorDetail, replaceExisting = true)

    suspend fun saveImportedGrades(
        attempts: List<GradeAttempt>,
        officialGpa: BigDecimal? = null,
        officialNote: String? = null,
        replaceExisting: Boolean = false
    ) {
        check(writeGrades(attempts, "grades-import", replaceExisting, officialGpa, officialNote)) {
            "成绩与本机记录冲突，已保留原数据"
        }
    }

    /** 合并和替换都不能跨来源或学期覆盖同键行。仅完整教务快照可删除缺席的教务成绩。 */
    private suspend fun writeGrades(
        attempts: List<GradeAttempt>,
        actorDetail: String,
        replaceExisting: Boolean,
        officialGpa: BigDecimal? = null,
        officialNote: String? = null
    ): Boolean {
        val rows = attempts.map { it.toEntity() }
        val incoming = rows.associateBy { it.id }
        if (incoming.size != rows.size) return false
        if (replaceExisting && rows.any { it.source != CourseSource.OFFICIAL_JW.name }) return false
        val applied = database.withTransaction {
            val existing = dao.getGradeAttemptsSnapshot()
            for (row in existing) {
                val next = incoming[row.id] ?: continue
                if (row.source != next.source || row.termId != next.termId) return@withTransaction false
            }
            val removed = existing.filter {
                replaceExisting && it.source == CourseSource.OFFICIAL_JW.name && it.id !in incoming
            }
            environment.academicEntityWritePort.writeMany(
                refsProvider = {
                    (removed.map { it.id } + incoming.keys).map { environment.academicRef(EntityType.GRADE_ATTEMPT, it) }
                },
                actor = Actor.SYNC,
                actorDetail = actorDetail,
                writeGroupId = "$actorDetail:" + UUID.randomUUID().toString()
            ) {
                removed.forEach { dao.deleteGradeAttemptById(it.id) }
                dao.upsertGradeAttempts(rows)
            }
            true
        }
        if (!applied) return false
        preferences.edit { prefs ->
            prefs[CampusRepositoryPrefKeys.ONBOARDING_COMPLETED] = true
            prefs[CampusRepositoryPrefKeys.CLEAN_BASE_V2] = true
            if (officialGpa != null) {
                prefs[CampusRepositoryPrefKeys.OFFICIAL_GPA] = officialGpa.toPlainString()
                prefs[CampusRepositoryPrefKeys.OFFICIAL_GPA_NOTE] = officialNote ?: "正方教务系统返回平均学分绩点"
            } else {
                prefs.remove(CampusRepositoryPrefKeys.OFFICIAL_GPA)
                prefs.remove(CampusRepositoryPrefKeys.OFFICIAL_GPA_NOTE)
            }
        }
        return true
    }

    suspend fun saveStudentProfile(profile: StudentProfile) {
        dao.upsertStudentProfile(profile.toEntity())
    }

    suspend fun setGpaPrivacyShield(enabled: Boolean) {
        preferences.edit { it[CampusRepositoryPrefKeys.GPA_PRIVACY] = enabled }
    }
}
