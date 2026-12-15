package cn.edu.haut.campus.feature.selectionsandbox

import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.degree.DegreeRuntimeFactory
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.Course
import cn.edu.haut.campus.core.plan.AttemptAggregator
import cn.edu.haut.campus.core.model.RetakeInclusionStrategy
import cn.edu.haut.campus.core.selection.CourseOffering
import cn.edu.haut.campus.core.selection.SelectionDraft
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxInput
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxScenario
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxScenarioStore
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxStatus
import cn.edu.haut.campus.feature.selectionsandbox.state.LocalCandidatesUi
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first

data class CourseSandboxCatalog(
    val scope: SchoolAccountScope,
    val termId: String,
    val offerings: List<CourseOffering>,
    val updatedAt: Instant? = null
)

/** 读取已获取的本地候选目录。null 表示无目录证据，空列表表示该快照没有候选。 */
fun interface CourseSandboxCatalogSource {
    suspend fun read(scope: SchoolAccountScope, termId: String): CourseSandboxCatalog?

    companion object {
        val Unavailable = CourseSandboxCatalogSource { _, _ -> null }
    }
}

internal data class CourseSandboxPageData(
    val input: CourseSandboxInput,
    val localCandidates: LocalCandidatesUi? = null,
    val updatedAt: Instant? = null,
    val completed: Set<String> = emptySet(),
    val enrolled: List<Course> = emptyList()
)

/** 会话内的真实本地输入及写入端口。网络提交能力不进入此对象。 */
internal class ScopedCourseSandboxRuntime(
    private val coordinator: AccountSessionCoordinator,
    private val session: ActiveSession,
    private val catalogs: CourseSandboxCatalogSource,
    private val clock: () -> Instant
) : CourseSandboxScenarioStore, AutoCloseable {
    private val repository = session.repository
    private val accountScope = repository.currentAccountScope
    private val persistence =
        SelectionSandboxRuntimeFactory.createPersistence(repository.currentAccountDatabase, accountScope, clock)
    private val degree = DegreeRuntimeFactory.create(repository.currentAccountDatabase, accountScope, clock)
    private val closed = AtomicBoolean(false)

    suspend fun loadPage(): CourseSandboxPageData {
        val page = readLocalContext()
        val local = page.input
        val catalog = catalogs.read(accountScope, local.termId)
        return inActiveSession { active ->
            if (currentTerm(active) != local.termId) {
                throw CourseSandboxContextException(CourseSandboxStatus.STALE, "查看学期已切换，请刷新沙盘")
            }
            if (catalog != null && (catalog.scope != accountScope || catalog.termId != local.termId ||
                    catalog.offerings.any { it.termId != local.termId })) {
                throw CourseSandboxContextException(CourseSandboxStatus.ERROR_TERMINAL, "候选目录与当前身份或学期不匹配")
            }
            if (catalog != null) {
                return@inActiveSession page.copy(
                    local.copy(offerings = catalog.offerings.toList(), catalogAvailable = true), updatedAt = catalog.updatedAt
                )
            }
            val text = persistence.candidates.read(local.termId)
            try {
                val offerings = LocalSandboxCandidates.parse(text, local.termId, local.timeGrid)
                page.copy(
                    local.copy(offerings = offerings, catalogAvailable = offerings.isNotEmpty()),
                    LocalCandidatesUi(text = text, appliedText = text, teachingClassCount = offerings.sumOf { it.classes.size }),
                    persistence.candidates.updatedAt(local.termId)
                )
            } catch (error: LocalCandidateInputException) {
                page.copy(local, LocalCandidatesUi(text = text, appliedText = text, error = error.message))
            }
        }
    }

    suspend fun saveCandidates(termId: String, text: String) = inActiveSession { active ->
        if (currentTerm(active) != termId) {
            throw CourseSandboxContextException(CourseSandboxStatus.STALE, "查看学期已切换，请重新打开沙盘")
        }
        val grid = readCourseSandboxSchedule(active, accountScope, termId)?.grid
            ?: throw CourseSandboxContextException(CourseSandboxStatus.STALE, "当前学期作息已变化，请重新打开沙盘")
        LocalSandboxCandidates.parse(text, termId, grid)
        persistence.candidates.save(termId, text)
    }

    private suspend fun readLocalContext(): CourseSandboxPageData = inActiveSession { active ->
        val today = clock().atZone(active.timeZone).toLocalDate()
        val termId = active.termRepository.currentTermContext(today).viewingTermId
        val draft = persistence.drafts.load(termId)
        val schedule = readCourseSandboxSchedule(active, accountScope, termId)
            ?: throw CourseSandboxContextException(
                CourseSandboxStatus.EMPTY,
                "当前学期的教学周、作息或已排课程时间证据不完整",
                termId = termId,
                draftEntryCount = draft.entries.size
            )
        val grades = active.gradesRepository.gradeAttemptsFlow.first()
        val audit = degree.auditActivePlan(grades, today)
        val travel = CampusTravel(
            accountScope.schoolId, active.timetableRepository.buildingsFlow.first(),
            active.timetableRepository.buildingAliasesFlow.first()
        )
        val input = CourseSandboxInput(
            scope = accountScope,
            termId = termId,
            offerings = emptyList(),
            draft = draft,
            auditReport = audit,
            timeGrid = schedule.grid,
            travel = travel,
            locationResolver = travel,
            fixedEvents = schedule.events,
            catalogAvailable = false
        )
        val completed = AttemptAggregator.aggregate(grades, RetakeInclusionStrategy.HIGHEST_ATTEMPT).decisions
            .filter { it.creditedCredits.signum() > 0 }
            .flatMap { listOf(it.courseKey, it.courseName) }.map { it.trim().lowercase() }.toSet()
        val scheduled = active.timetableRepository.rulesFlow.first().filter { it.termId == termId }.map { it.courseId }.toSet()
        CourseSandboxPageData(input, completed = completed,
            enrolled = active.timetableRepository.coursesFlow.first().filter { it.id in scheduled })
    }

    suspend fun export(scenario: CourseSandboxScenario): SelectionDraft = inActiveSession { active ->
        checkCurrentTerm(active, scenario)
        persistence.drafts.export(scenario)
    }

    override suspend fun list(): List<CourseSandboxScenario> = inActiveSession { active ->
        val termId = currentTerm(active)
        persistence.scenarios.list().filter { it.termId == termId }
    }

    override suspend fun load(id: String): CourseSandboxScenario? = inActiveSession { active ->
        val termId = currentTerm(active)
        persistence.scenarios.load(id)?.takeIf { it.termId == termId }
    }

    override suspend fun save(scenario: CourseSandboxScenario) = inActiveSession { active ->
        checkCurrentTerm(active, scenario)
        persistence.scenarios.save(scenario)
    }

    override suspend fun delete(id: String): Boolean = inActiveSession { active ->
        val scenario = persistence.scenarios.load(id) ?: return@inActiveSession false
        checkCurrentTerm(active, scenario)
        persistence.scenarios.delete(id)
    }

    private suspend fun checkCurrentTerm(active: CampusRepository, scenario: CourseSandboxScenario) {
        require(scenario.scope == accountScope && scenario.termId == currentTerm(active)) { "方案属于其他账号或学期" }
        currentCoroutineContext().ensureActive()
    }

    private suspend fun currentTerm(active: CampusRepository): String =
        active.termRepository.currentTermContext(clock().atZone(active.timeZone).toLocalDate()).viewingTermId

    private suspend fun <T> inActiveSession(block: suspend (CampusRepository) -> T): T {
        currentCoroutineContext().ensureActive()
        val result = coordinator.withActiveSession(session.profileId, session.generation) { current ->
            if (closed.get() || current.repository !== repository || current.repository.currentAccountScope != accountScope) {
                throw inactive()
            }
            Result.success(block(current.repository))
        } ?: throw inactive()
        return result.getOrThrow()
    }

    private fun inactive() = CourseSandboxContextException(
        CourseSandboxStatus.NEEDS_LOGIN,
        "账号会话已切换，请在当前账号重新打开沙盘"
    )

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            try {
                persistence.scenarios.close()
            } finally {
                degree.close()
            }
        }
    }
}
