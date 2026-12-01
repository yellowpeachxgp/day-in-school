package cn.edu.haut.campus.feature.knowledge

import androidx.lifecycle.ViewModelProvider
import androidx.room.Room
import androidx.room.RoomDatabase
import cn.edu.haut.campus.core.ai.AiConsentToken
import cn.edu.haut.campus.core.ai.AiProviderPort
import cn.edu.haut.campus.core.ai.AiRequest
import cn.edu.haut.campus.core.ai.AiSettings
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.knowledge.ArchiveCommitPermit
import cn.edu.haut.campus.core.knowledge.ArchiveMaterialRequest
import cn.edu.haut.campus.core.knowledge.CourseAssociation
import cn.edu.haut.campus.core.knowledge.CourseMaterial
import cn.edu.haut.campus.core.knowledge.CourseMaterialKind
import cn.edu.haut.campus.core.knowledge.KnowledgeQaService
import cn.edu.haut.campus.core.knowledge.KnowledgeRepository
import cn.edu.haut.campus.core.knowledge.KnowledgeRuntimeFactory
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.textextract.ImageExtractionRequest
import cn.edu.haut.campus.core.textextract.PdfExtractionRequest
import cn.edu.haut.campus.core.textextract.TextExtractPort
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaStatus
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CourseArchiveCommitTest {
    @Test
    fun revocationFirstRollsBackAllTentativeRowsAndReopenedHostCanArchiveOnce() = runBlocking {
        assertCommitOrder(permitFirst = false)
    }

    @Test
    fun permitFirstSettlesBeforeReopenedHostsCatalogCanPublish() = runBlocking {
        assertCommitOrder(permitFirst = true)
    }

    private suspend fun assertCommitOrder(permitFirst: Boolean) = coroutineScope {
        val context = RuntimeEnvironment.getApplication()
        val coordinator = AccountSessionCoordinator.getInstance(context)
        val before = coordinator.initialize()
        val next = coordinator.createOfflineProfile(before.school, "合成切换目标")
        val scope = before.repository.currentAccountScope
        coordinator.registerLifecycleHook(
            key = "knowledge-archive-commit-fixture",
            beforeSwitch = { error("合成切换失败") },
            afterSwitch = {}
        )

        val databaseName = "cis-course-archive-" + UUID.randomUUID() + ".db"
        // Room InvalidationTracker.refreshRunnable 受 pendingRefresh CAS 限制最多占 1 线程，
        // 双线程读池可避免其在写事务期间阻塞唯一读线程导致与 archiveRows 形成 AB-BA 死锁。
        val reads = Executors.newFixedThreadPool(2)
        val writes = Executors.newSingleThreadExecutor()
        val database = Room.databaseBuilder(context, HautDatabase::class.java, databaseName)
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .setQueryExecutor(reads)
            .setTransactionExecutor(writes)
            .build()
        val oldOwner = CourseSpaceCompositionViewModelStoreOwner()
        val newOwner = CourseSpaceCompositionViewModelStoreOwner()
        val reachedCommit = CompletableDeferred<ArchiveRows>()
        val settle = CompletableDeferred<Unit>()
        val requestOwnedByImport = CompletableDeferred<ArchiveMaterialRequest>()
        val oldGrants = AtomicInteger()
        val oldRepository = createRepository(database, scope)
        val newRepository = createRepository(database, scope)
        val observedOldRepository = object : KnowledgeRepository by oldRepository {
            override suspend fun archiveMaterial(
                request: ArchiveMaterialRequest,
                actor: Actor,
                commitPermit: ArchiveCommitPermit?
            ): CourseMaterial {
                val realPermit = checkNotNull(commitPermit)
                return oldRepository.archiveMaterial(request, actor, ArchiveCommitPermit { mark ->
                    assertTrue(database.inTransaction())
                    val rows = archiveRows(database, scope)
                    if (permitFirst) {
                        realPermit.authorize {
                            oldGrants.incrementAndGet()
                            mark()
                        }
                    }
                    // 这时 journal、Blob、索引和 Outbox 已处在实际事务里，最外层尚未结束。
                    reachedCommit.complete(rows)
                    settle.await()
                    if (!permitFirst) {
                        realPermit.authorize {
                            oldGrants.incrementAndGet()
                            mark()
                        }
                    }
                })
            }
        }
        val previousSession = AccountKnowledgeQaSession(coordinator, scope, before)
        val delayedCancellation = object : KnowledgeQaSession by previousSession {
            override val validity = MutableStateFlow(true)

            // 测试只延后取消回调。每次准入和最终许可仍查同一个真实宿主实例。
            override fun submitImportStep(cancel: () -> Unit, admit: () -> Unit) =
                previousSession.submitImportStep(cancel = {}, admit = admit)
        }
        var trackedOldJob: Job? = null
        var trackedNewCatalog: Job? = null
        var trackedFreshJob: Job? = null

        try {
            val oldViewModel = viewModel(oldOwner, observedOldRepository, scope, delayedCancellation)
            awaitCatalog(oldViewModel, KnowledgeQaStatus.EMPTY)
            val oldJob = checkNotNull(oldViewModel.importMaterial("合成课程", 1) { course, _ ->
                fixtureRequest(scope, course).also { requestOwnedByImport.complete(it) }
            }).also { trackedOldJob = it }
            val tentative = withTimeout(5_000) { reachedCommit.await() }
            assertEquals(1, tentative.materials)
            assertTrue(tentative.blobs >= 3)
            assertTrue(tentative.searchDocs > 0)
            assertTrue(tentative.ftsRows > 0)
            assertEquals(1, tentative.journal)
            assertEquals(1, tentative.outbox)
            assertEquals(if (permitFirst) 1 else 0, oldGrants.get())
            val oldState = oldViewModel.uiState.value

            val reopened = withTimeout(5_000) {
                assertTrue(runCatching { coordinator.switchProfile(next.id) }.isFailure)
                assertTrue(coordinator.states.value is AccountSessionState.Failure)
                coordinator.initialize()
            }
            assertEquals(before.profileId, reopened.profileId)
            assertEquals(before.generation, reopened.generation)
            assertNotSame(before, reopened)
            assertSame(before.repository.currentAccountDatabase, reopened.repository.currentAccountDatabase)
            assertTrue(oldJob.isActive)

            val newSession = AccountKnowledgeQaSession(coordinator, scope, reopened)
            val currentViewModel = viewModel(newOwner, newRepository, scope, newSession)
            // 先使真实目录开始读取，再通过独立只读池检查未提交的 WAL。
            val newCatalog = async(start = CoroutineStart.UNDISPATCHED) { service(newRepository).catalog(scope) }
                .also { trackedNewCatalog = it }
            try {
                assertEquals(ArchiveRows.EMPTY, withTimeout(5_000) { archiveRows(database, scope) })
                assertFalse(newCatalog.isCompleted)
                assertEquals(KnowledgeQaStatus.LOADING, currentViewModel.uiState.value.status)
                assertTrue(currentViewModel.uiState.value.courses.isEmpty())
            } finally {
                settle.complete(Unit)
            }

            withTimeout(5_000) { oldJob.join() }
            val observed = withTimeout(5_000) { newCatalog.await() }
            assertEquals(oldState, oldViewModel.uiState.value)
            assertTrue(requestOwnedByImport.await().contentBytes.all { it == 0.toByte() })
            assertEquals(if (permitFirst) 1 else 0, oldGrants.get())
            if (permitFirst) {
                assertEquals("合成课程", observed.courses.single().courseName)
                awaitCatalog(currentViewModel, KnowledgeQaStatus.CONTENT)
                assertEquals(tentative, archiveRows(database, scope))
                assertEquals("合成归档", newRepository.listMaterials(scope).single().title)
            } else {
                assertTrue(observed.courses.isEmpty())
                awaitCatalog(currentViewModel, KnowledgeQaStatus.EMPTY)
                assertEquals(ArchiveRows.EMPTY, archiveRows(database, scope))
                assertTrue(newRepository.listMaterials(scope).isEmpty())

                val freshRequest = CompletableDeferred<ArchiveMaterialRequest>()
                val freshJob = checkNotNull(currentViewModel.importMaterial("合成课程", 1) { course, _ ->
                    fixtureRequest(scope, course).also { freshRequest.complete(it) }
                }).also { trackedFreshJob = it }
                withTimeout(5_000) { freshJob.join() }
                awaitCatalog(currentViewModel, KnowledgeQaStatus.CONTENT)
                assertEquals(tentative, archiveRows(database, scope))
                assertEquals("合成归档", newRepository.listMaterials(scope).single().title)
                assertTrue(freshRequest.await().contentBytes.all { it == 0.toByte() })
            }
        } finally {
            settle.complete(Unit)
            withContext(NonCancellable) {
                trackedNewCatalog?.cancel()
                oldOwner.viewModelStore.clear()
                newOwner.viewModelStore.clear()
                trackedOldJob?.let { job ->
                    job.cancel()
                    runCatching { withTimeout(5_000) { job.join() } }
                }
                trackedNewCatalog?.let { catalog ->
                    runCatching { withTimeout(5_000) { catalog.join() } }
                }
                trackedFreshJob?.let { job ->
                    job.cancel()
                    runCatching { withTimeout(5_000) { job.join() } }
                }
            }
            writes.shutdown()
            writes.awaitTermination(5, TimeUnit.SECONDS)
            database.close()
            reads.shutdown()
            reads.awaitTermination(5, TimeUnit.SECONDS)
            context.deleteDatabase(databaseName)
        }
    }

    private suspend fun awaitCatalog(viewModel: KnowledgeQaViewModel, expected: KnowledgeQaStatus) {
        val state = withTimeout(5_000) {
            viewModel.uiState.first { it.status != KnowledgeQaStatus.LOADING && !it.importing }
        }
        assertEquals(expected, state.status)
    }

    private suspend fun archiveRows(database: HautDatabase, scope: SchoolAccountScope): ArchiveRows {
        val dao = database.vaultDao()
        return ArchiveRows(
            materials = dao.getBlobsByOwnerType(
                scope.schoolId.value, scope.accountId.value, scope.profileId.value, EntityType.COURSE_MATERIAL.name
            ).size,
            blobs = dao.countBlobStore(),
            searchDocs = dao.countSearchDocs(),
            ftsRows = dao.countSearchFtsRows(),
            journal = dao.countEntityJournal(),
            outbox = dao.countDomainOutbox()
        )
    }

    private data class ArchiveRows(
        val materials: Int, val blobs: Int, val searchDocs: Int, val ftsRows: Int, val journal: Int, val outbox: Int
    ) {
        companion object {
            val EMPTY = ArchiveRows(0, 0, 0, 0, 0, 0)
        }
    }

    private fun fixtureRequest(scope: SchoolAccountScope, course: CourseAssociation): ArchiveMaterialRequest {
        val bytes = "这是一段用于检索回归的合成文本。".toByteArray()
        return try {
            ArchiveMaterialRequest(scope, course, CourseMaterialKind.NOTE, "合成归档", null, "fixture.txt", "text/plain", bytes)
        } finally {
            bytes.fill(0)
        }
    }

    private fun createRepository(database: HautDatabase, scope: SchoolAccountScope) =
        KnowledgeRuntimeFactory.create(database, scope, object : TextExtractPort {
            override suspend fun extractImage(request: ImageExtractionRequest) = error("本用例使用合成文本")
            override suspend fun extractPdf(request: PdfExtractionRequest) = error("本用例使用合成文本")
            override fun close() = Unit
        })

    private fun service(repository: KnowledgeRepository) =
        KnowledgeQaService(repository, object : AiProviderPort {
            override suspend fun preview(scope: SchoolAccountScope, req: AiRequest) = error("本用例不调用 AI")
            override suspend fun send(scope: SchoolAccountScope, req: AiRequest, consent: AiConsentToken) = error("本用例不调用 AI")
        })

    private fun viewModel(
        owner: CourseSpaceCompositionViewModelStoreOwner,
        repository: KnowledgeRepository,
        scope: SchoolAccountScope,
        session: KnowledgeQaSession
    ): KnowledgeQaViewModel = ViewModelProvider(owner, KnowledgeQaViewModelFactory(
        serviceFactory = { service(repository) },
        scope = scope,
        aiSettings = flowOf(AiSettings()),
        issueConsent = { _, _ -> error("归档不签发同意") },
        inspectPdfPageCount = { error("本用例使用合成文本") },
        session = session
    ))[KnowledgeQaViewModel::class.java]
}
