package cn.edu.haut.campus.core.database

import android.content.Context
import android.os.Looper
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.CourseSource
import cn.edu.haut.campus.core.model.ImportCourseCandidate
import cn.edu.haut.campus.core.model.PeriodTime
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.VerificationLevel
import java.io.File
import java.time.DayOfWeek
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 只使用 Robolectric 隔离目录、合成学校与本地课表，不登录学校。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecondSchoolSessionTest {
    @Test
    fun signedDirectoryFeedsSwitchImportReloadAndRollback() = runBlocking {
        val context: Context = RuntimeEnvironment.getApplication()
        val sessions = AccountSessionCoordinator.getInstance(context)
        val work = async(Dispatchers.IO) {
            val original = sessions.initialize()
            val packages = InstalledSchoolDirectory
            val id = SchoolId("sample-academy")
            fun sample(version: String) = File(
                "../../tools/school-packages/second-school/sample-academy-" + version + ".json"
            ).readBytes()
            val before = original.repository.timetableRepository.coursesFlow.first()
            val review = packages.preview(sample("1.0.0"))
            assertTrue(packages.state.value.directory.search("云杉").isEmpty())
            packages.confirm(sessions, original, review)
            val selected = packages.state.value.directory.search("合成第二校").single().school
            assertEquals(id, selected.id)
            val profile = sessions.createOfflineProfile(selected, "合成离线身份")
            try {
                val second = sessions.switchProfile(profile.id)
                val repository = second.repository
                assertNotEquals(original.profileId, second.profileId)
                assertEquals(selected, second.school)
                assertEquals(VerificationLevel.UNVERIFIED, repository.school.verification?.level)
                assertFalse(repository.supportsHautServices)
                assertTrue(repository.school.academicSystems.all { it.baseUrl.isEmpty() && it.allowOrigins.isEmpty() })
                val schedule = repository.timetableRepository
                assertTrue(schedule.coursesFlow.first().isEmpty())
                assertTrue(schedule.buildingsFlow.first().isEmpty())
                val term = repository.termRepository.currentTermContext().viewingTermId
                val diff = schedule.previewCourseImportDiff(
                    term, CourseSource.CSV_ICS,
                    listOf(ImportCourseCandidate(
                        null, "合成离线课", null, null, DayOfWeek.TUESDAY, 1, 2, setOf(1, 2), "松林模拟教室"
                    ))
                )
                schedule.commitCourseImportDiffWithActor(diff, actor = Actor.USER)
                assertEquals("合成离线课", schedule.coursesFlow.first().single().name)
                val calendar = repository.termRepository
                calendar.ensureTermExistsAndUpdateCalendar("2023-2024-1")
                assertTrue(calendar.termsFlow.first().all { it.timeTableId == "manual_default" })
                val imported = PeriodTime(
                    id = "p_1", timeTableId = HautMockSeedData.DEFAULT_TIMETABLE_ID, periodNo = 1,
                    startLocalTime = LocalTime.of(7, 55), endLocalTime = LocalTime.of(8, 40)
                )
                calendar.applyInterchangeCalendarMetadata(term, null, null, listOf(imported))
                val times = calendar.periodTimesFlow.first()
                assertTrue(times.all { it.timeTableId == "manual_default" })
                assertEquals(imported.startLocalTime, times.single { it.periodNo == 1 }.startLocalTime)
                val update = packages.preview(sample("1.1.0"))
                assertTrue(runCatching { packages.confirm(sessions, original, update) }.isFailure)
                packages.confirm(sessions, second, update)
                assertEquals(update.candidate.school, repository.school)
                val back = sessions.switchProfile(original.profileId)
                assertEquals(before, back.repository.timetableRepository.coursesFlow.first())
                // 从原子文件重建目录，再通过正式账号入口重新绑定，避免复用内存中的学校描述。
                packages.reload(context)
                val restored = sessions.switchProfile(profile.id)
                assertEquals(update.candidate.school, restored.school)
                assertEquals("合成离线课", restored.repository.timetableRepository.coursesFlow.first().single().name)
                val latest = packages.state.value.installed.single { it.id == id }
                packages.rollback(sessions, restored, latest)
                assertEquals(selected, restored.repository.school)
                val prior = packages.state.value.installed.single { it.id == id }
                packages.setEnabled(sessions, restored, prior, false)
                packages.reload(context)
                assertTrue(packages.state.value.directory.find(id) == null)
                assertTrue(restored.repository.school.academicSystems.isEmpty())
                assertTrue(restored.repository.school.officialWebsite == null)
                assertEquals("合成离线课", restored.repository.timetableRepository.coursesFlow.first().single().name)
                packages.setEnabled(sessions, restored, packages.state.value.installed.single { it.id == id }, true)
                assertEquals(selected, restored.repository.school)
            } finally {
                sessions.switchProfile(original.profileId)
            }
        }
        withTimeout(30_000L) {
            while (!work.isCompleted) {
                shadowOf(Looper.getMainLooper()).idle()
                delay(1L)
            }
            work.await()
        }
    }
}
