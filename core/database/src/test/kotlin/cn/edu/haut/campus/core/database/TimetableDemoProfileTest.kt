package cn.edu.haut.campus.core.database

import androidx.datastore.preferences.core.edit
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.CourseSource
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.ImportCourseCandidate
import cn.edu.haut.campus.core.model.SourceRef
import java.time.DayOfWeek
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A07 在真实的内存 Room 与临时 DataStore 上检查预览前后的正式档案。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TimetableDemoProfileTest {
    private fun withProfile(isLegacy: Boolean = false, block: suspend RepairTestFixture.() -> Unit) = runBlocking {
        val fixture = RepairTestFixture.create(
            RuntimeEnvironment.getApplication(),
            profileSeed = "prof_demo_" + System.nanoTime(),
            isLegacy = isLegacy
        )
        try {
            fixture.block()
        } finally {
            fixture.close()
        }
    }

    private suspend fun RepairTestFixture.snapshot() = mapOf(
        "学生" to dao.observeStudentProfile().first(),
        "学期" to dao.observeTerms().first(),
        "作息" to dao.getPeriodTimesSnapshot(),
        "课程" to dao.getCoursesSnapshot(),
        "规则" to dao.getRulesSnapshot(),
        "调整" to dao.getOccurrenceOverridesSnapshot(),
        "成绩" to dao.getGradeAttemptsSnapshot(),
        "导入记录" to dao.observeImportAudits().first(),
        "偏好" to dataStore.data.first().asMap()
    )

    private suspend fun RepairTestFixture.previewTwiceWithoutWrites() {
        val before = snapshot()
        val effects = mutableListOf<String>()
        repository.onScheduleOrPolicyChangedListener = { effects.add(it) }
        repository.cloudHttpTransportForTest = { _, _, _, _, _ ->
            effects.add("云请求")
            error("演示不应访问云服务")
        }

        val first = repository.timetableRepository.openDemoProfile()
        val second = repository.timetableRepository.openDemoProfile()

        assertNotSame(first, second)
        assertNotSame(first.classesByDate, second.classesByDate)
        assertEquals(first.classesByDate, second.classesByDate)
        val lessons = first.classesByDate.values.flatten()
        assertTrue(lessons.any { it.courseName == "数据结构与算法" && it.startPeriod == 1 })
        assertTrue(lessons.all { it.courseName != "个人课程" && it.rawRoom != "个人教室" })
        assertEquals(before, snapshot())
        assertTrue("预览触发了外部操作 $effects", effects.isEmpty())
    }

    @Test
    fun freshInstallNeverSeedsOrCompletesOnboarding() = withProfile(isLegacy = true) {
        assertTrue(dao.getCoursesSnapshot().isEmpty())
        previewTwiceWithoutWrites()
        assertFalse(dataStore.data.first()[CampusRepositoryPrefKeys.ONBOARDING_COMPLETED] == true)
    }

    @Test
    fun reenteringGuideWithExistingDataPreservesEvenCollidingSeedIds() = withProfile {
        // 故意复用示例主键，覆盖先清库、直接覆盖同名行和读取个人课程来演示三种错误。
        dao.upsertStudentProfile(HautMockSeedData.defaultStudent.copy(displayName = "个人资料").toEntity())
        dao.upsertCourse(HautMockSeedData.defaultCourses.first().copy(name = "个人课程", userModified = true).toEntity())
        dao.upsertRule(HautMockSeedData.defaultRules.first().copy(rawRoom = "个人教室", userModified = true).toEntity())
        dao.upsertOccurrenceOverride(
            HautMockSeedData.defaultOccurrenceOverrides.single().copy(room = "个人调整", mutationToken = "original").toEntity()
        )
        dao.upsertGradeAttempts(listOf(HautMockSeedData.defaultGradeAttempts.first().toEntity().copy(name = "个人成绩")))
        dataStore.edit {
            it[CampusRepositoryPrefKeys.OFFICIAL_GPA] = "3.25"
            it[CampusRepositoryPrefKeys.OFFICIAL_GPA_NOTE] = "保留原有绩点说明"
            it[CampusRepositoryPrefKeys.AUTO_SYNC_ENABLED] = true
        }

        val services = repository.campusServicesRepository
        services.completeOnboarding()
        assertTrue(services.preferencesFlow.first().hasCompletedOnboarding)
        services.resetOnboardingForGuide()
        assertFalse(services.preferencesFlow.first().hasCompletedOnboarding)
        assertEquals("个人课程", dao.getCoursesSnapshot().single().name)
        previewTwiceWithoutWrites()
    }

    @Test
    fun interruptedImportLeavesCommittedRowsButDemoCannotFinishIt() = withProfile {
        val timetable = repository.timetableRepository
        val candidate = ImportCourseCandidate(
            externalId = null, courseName = "个人课程", teacher = null, credit = null,
            weekday = DayOfWeek.MONDAY, startPeriod = 1, endPeriod = 2, weeks = setOf(8), rawRoom = "个人教室"
        )
        val preview = timetable.previewCourseImportDiff(
            HautMockSeedData.CURRENT_TERM_ID, CourseSource.CSV_ICS, listOf(candidate)
        )
        // 模拟课程事务已提交、引导完成标记尚未写入时导入中断。
        repository.repositoryEnvironment.academicEntityWritePort = object : AcademicEntityWritePort by DirectAcademicEntityWritePort {
            override suspend fun <T> writeMany(
                refsProvider: suspend () -> List<EntityRef>,
                actor: Actor,
                actorDetail: String?,
                source: SourceRef?,
                writeGroupId: String?,
                block: suspend () -> T
            ): T {
                block()
                throw CancellationException("导入中断")
            }
        }
        val failure = runCatching { timetable.commitCourseImportDiff(preview) }.exceptionOrNull()
        assertTrue(failure is CancellationException)
        assertEquals("个人课程", dao.getCoursesSnapshot().single().name)
        assertEquals(1, dao.observeImportAudits().first().size)
        assertFalse(dataStore.data.first()[CampusRepositoryPrefKeys.ONBOARDING_COMPLETED] == true)
        previewTwiceWithoutWrites()
    }

    @Test
    fun otherSchoolRepositoryRejectsDemoAndPreservesItsProfile() = withProfile {
        val effects = mutableListOf<String>()
        val environment = CampusRepositoryEnvironment(
            database = database,
            preferences = dataStore,
            accountProfile = profile.copy(schoolId = "other_univ", schoolName = "示例大学"),
            academicEntityWritePort = DirectAcademicEntityWritePort,
            scheduleOrPolicyChangedNotifier = { effects.add(it) }
        )
        val other = TimetableRepository(environment, TermRepository(environment, ExamRepository(environment)))
        dao.upsertCourse(HautMockSeedData.defaultCourses.first().copy(name = "个人课程").toEntity())
        val before = snapshot()

        val failure = runCatching { other.openDemoProfile() }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        assertEquals(before, snapshot())
        assertTrue(effects.isEmpty())
    }
}
