package cn.edu.haut.campus.feature.knowledge

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModelProvider
import androidx.room.Room
import cn.edu.haut.campus.core.ai.AiConsentToken
import cn.edu.haut.campus.core.ai.AiProviderPort
import cn.edu.haut.campus.core.ai.AiRequest
import cn.edu.haut.campus.core.ai.AiSettings
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.knowledge.ArchiveCommitPermit
import cn.edu.haut.campus.core.knowledge.ArchiveMaterialRequest
import cn.edu.haut.campus.core.knowledge.CourseAssociation
import cn.edu.haut.campus.core.knowledge.CourseMaterial
import cn.edu.haut.campus.core.knowledge.CourseMaterialKind
import cn.edu.haut.campus.core.knowledge.KnowledgeQaService
import cn.edu.haut.campus.core.knowledge.KnowledgeRepository
import cn.edu.haut.campus.core.knowledge.KnowledgeRuntimeFactory
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.textextract.ImageExtractionRequest
import cn.edu.haut.campus.core.textextract.PdfExtractionRequest
import cn.edu.haut.campus.core.textextract.TextExtractPort
import cn.edu.haut.campus.core.textextract.ocr.PaddleOcrConfig
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaStatus
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CourseMaterialImportTest {
    @Test
    fun selectedDocumentUsesItsActualBytesAndTheCurrentCourseAndProfile() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val bytes = "初等变换不改变矩阵的秩。".toByteArray(Charsets.UTF_8)
        val file = File.createTempFile("cis-knowledge-note", ".txt", context.cacheDir)
        try {
            file.writeBytes(bytes)
            val provider = FixtureDocumentProvider(file)
            provider.attachInfo(context, ProviderInfo().apply { authority = "course.example" })
            ShadowContentResolver.registerProviderInternal("course.example", provider)
            val scope = SchoolAccountScope(
                schoolId = SchoolId("haut"),
                accountId = AccountId("account-test"),
                profileId = ProfileId("profile-test")
            )
            val course = CourseAssociation("course-test", "线性代数", teachingWeek = 7)

            val request = readCourseMaterialDocument(
                context.contentResolver, Uri.parse("content://course.example/selected"), scope, course,
                maxPhotoPixels = PaddleOcrConfig().maxInputPixels,
                permit = fixturePermit()
            )

            assertEquals(scope, request.scope)
            assertEquals(course, request.course)
            assertEquals("课堂笔记.txt", request.fileName)
            assertEquals(CourseMaterialKind.NOTE, request.kind)
            assertArrayEquals(bytes, request.contentBytes)
        } finally {
            file.delete()
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun photoImportAcceptsExactOcrBudgetAndRejectsTheNextWidth() = runBlocking {
        val limit = PaddleOcrConfig().maxInputPixels
        assertEquals(12_000_000L, limit)
        val accepted = readPhoto(width = 4000, maxPhotoPixels = limit)
        assertEquals(CourseMaterialKind.PHOTO, accepted.kind)
        assertTrue(accepted.contentBytes.isNotEmpty())

        val rejected = runCatching { readPhoto(width = 4001, maxPhotoPixels = limit) }.exceptionOrNull()
        assertTrue(rejected is CoursePhotoTooLarge)
        assertEquals(limit, (rejected as CoursePhotoTooLarge).maxPixels)
    }

    @Test
    fun courseLookupResumingAfterRecoveryCannotOpenOrArchiveTheOldDocument() = runBlocking {
        assertImportSessionBoundary(ImportStage.COURSE_LOOKUP)
    }

    @Test
    fun revokedResolverEntryCannotReadMetadataOrOpenTheOldDocument() = runBlocking {
        assertImportSessionBoundary(ImportStage.RESOLVER)
    }

    @Test
    fun revocationBeforeArchiveHandoffWipesTheAlreadyReadRequest() = runBlocking {
        assertImportSessionBoundary(ImportStage.ARCHIVE)
    }

    private enum class ImportStage { COURSE_LOOKUP, RESOLVER, ARCHIVE }

    private suspend fun assertImportSessionBoundary(stage: ImportStage) {
        val context = RuntimeEnvironment.getApplication()
        val coordinator = AccountSessionCoordinator.getInstance(context)
        val before = coordinator.initialize()
        val next = coordinator.createOfflineProfile(before.school, "合成切换目标")
        val scope = before.repository.currentAccountScope
        coordinator.registerLifecycleHook(
            key = "knowledge-import-fixture",
            beforeSwitch = { error("合成切换失败") },
            afterSwitch = {}
        )
        // 每个阶段用例使用自己的 Vault，保留真实档案作用域但隔离测试存储。
        val database = Room.inMemoryDatabaseBuilder(context, HautDatabase::class.java).build()
        val file = File.createTempFile("cis-knowledge-import", ".txt", context.cacheDir)
        val previous = FixtureDocumentProvider(file)
        val current = FixtureDocumentProvider(file)
        val oldOwner = CourseSpaceCompositionViewModelStoreOwner()
        val newOwner = CourseSpaceCompositionViewModelStoreOwner()
        val reachedStage = CompletableDeferred<Unit>()
        val resumeStage = CompletableDeferred<Unit>()
        val previousRequest = CompletableDeferred<ArchiveMaterialRequest>()
        val previousResolverResumed = AtomicBoolean()
        val pauseNextLookup = AtomicBoolean()

        suspend fun pauseAtStep() = withContext(NonCancellable) {
            reachedStage.complete(Unit)
            resumeStage.await()
        }

        try {
            file.writeText("本地测试夹具提供的课程资料。")
            val previousUri = previous.register("previous-course.example")
            val currentUri = current.register("current-course.example")
            val previousRepository = ImportRepository(database, scope) {
                if (pauseNextLookup.getAndSet(false)) pauseAtStep()
            }
            val previousSession = AccountKnowledgeQaSession(coordinator, scope, before)
            // 故意推迟旧 Compose 观察者，只使用协调器的真实许可与撤权。
            val delayedObserver = object : KnowledgeQaSession by previousSession {
                override val validity = flowOf(true)
            }
            val oldViewModel = importViewModel(oldOwner, previousRepository, scope, delayedObserver)
            val initialOld = withTimeout(5_000) { oldViewModel.uiState.first { it.status != KnowledgeQaStatus.LOADING } }
            assertEquals(KnowledgeQaStatus.EMPTY, initialOld.status)
            pauseNextLookup.set(stage == ImportStage.COURSE_LOOKUP)

            val oldImport = checkNotNull(oldViewModel.importMaterial("合成课程", 1) { course, permit ->
                if (stage == ImportStage.RESOLVER) {
                    // 在旧任务已取消时仍恢复到实际 resolver 准入点。
                    withContext(NonCancellable) {
                        pauseAtStep()
                        previousResolverResumed.set(true)
                        readCourseMaterialDocument(context.contentResolver, previousUri, scope, course, 12_000_000, permit)
                    }
                } else {
                    readCourseMaterialDocument(context.contentResolver, previousUri, scope, course, 12_000_000, permit).also {
                        if (stage == ImportStage.ARCHIVE) {
                            previousRequest.complete(it)
                            pauseAtStep()
                        }
                    }
                }
            })
            withTimeout(5_000) { reachedStage.await() }
            val oldUi = oldViewModel.uiState.value

            assertTrue(runCatching { coordinator.switchProfile(next.id) }.isFailure)
            assertTrue(coordinator.states.value is AccountSessionState.Failure)
            val reopened = coordinator.initialize()
            assertEquals(before.profileId, reopened.profileId)
            assertEquals(before.generation, reopened.generation)
            assertNotSame(before, reopened)
            assertTrue(oldImport.isCancelled)
            resumeStage.complete(Unit)
            withTimeout(5_000) { oldImport.join() }

            val admittedReads = if (stage == ImportStage.ARCHIVE) 1 else 0
            assertEquals(admittedReads, previous.types.get())
            assertEquals(admittedReads, previous.queries.get())
            assertEquals(admittedReads, previous.opens.get())
            assertEquals(0, previousRepository.archives.get())
            assertTrue(previousRepository.listMaterials(scope).isEmpty())
            assertEquals(oldUi, oldViewModel.uiState.value)
            if (stage == ImportStage.RESOLVER) assertTrue(previousResolverResumed.get())
            if (stage == ImportStage.ARCHIVE) {
                assertTrue(previousRequest.await().contentBytes.all { it == 0.toByte() })
            }

            val currentRepository = ImportRepository(database, scope)
            val currentSession = AccountKnowledgeQaSession(coordinator, scope, reopened)
            val newViewModel = importViewModel(newOwner, currentRepository, scope, currentSession)
            val initialNew = withTimeout(5_000) { newViewModel.uiState.first { it.status != KnowledgeQaStatus.LOADING } }
            assertEquals(KnowledgeQaStatus.EMPTY, initialNew.status)
            val newImport = checkNotNull(newViewModel.importMaterial("合成课程", 1) { course, permit ->
                readCourseMaterialDocument(context.contentResolver, currentUri, scope, course, 12_000_000, permit)
            })
            withTimeout(5_000) { newImport.join() }

            assertEquals(1, current.types.get())
            assertEquals(1, current.queries.get())
            assertEquals(1, current.opens.get())
            assertEquals(1, currentRepository.archives.get())
            assertEquals("课堂笔记", currentRepository.listMaterials(scope).single().title)
            assertEquals("资料已归档到当前身份。", newViewModel.uiState.value.notice)
        } finally {
            resumeStage.complete(Unit)
            oldOwner.viewModelStore.clear()
            newOwner.viewModelStore.clear()
            database.close()
            file.delete()
        }
    }

    private fun FixtureDocumentProvider.register(authority: String): Uri {
        attachInfo(RuntimeEnvironment.getApplication(), ProviderInfo().apply { this.authority = authority })
        ShadowContentResolver.registerProviderInternal(authority, this)
        return Uri.parse("content://$authority/selected")
    }

    private fun importViewModel(
        owner: CourseSpaceCompositionViewModelStoreOwner,
        repository: KnowledgeRepository,
        scope: SchoolAccountScope,
        session: KnowledgeQaSession
    ): KnowledgeQaViewModel {
        val provider = object : AiProviderPort {
            override suspend fun preview(scope: SchoolAccountScope, req: AiRequest) = error("导入不预览 AI")
            override suspend fun send(scope: SchoolAccountScope, req: AiRequest, consent: AiConsentToken) = error("导入不调用 AI")
        }
        val factory = KnowledgeQaViewModelFactory(
            serviceFactory = { KnowledgeQaService(repository, provider) },
            scope = scope,
            aiSettings = flowOf(AiSettings()),
            issueConsent = { _, _ -> error("导入不签发同意") },
            inspectPdfPageCount = { error("本用例使用合成文本") },
            session = session
        )
        return ViewModelProvider(owner, factory)[KnowledgeQaViewModel::class.java]
    }

    private class ImportRepository(
        private val delegate: KnowledgeRepository,
        private val afterList: suspend () -> Unit
    ) : KnowledgeRepository by delegate {
        constructor(database: HautDatabase, scope: SchoolAccountScope, afterList: suspend () -> Unit = {}) : this(
            KnowledgeRuntimeFactory.create(
                database = database,
                scope = scope,
                textExtractor = object : TextExtractPort {
                    override suspend fun extractImage(request: ImageExtractionRequest) = error("本用例使用合成文本")
                    override suspend fun extractPdf(request: PdfExtractionRequest) = error("本用例使用合成文本")
                    override fun close() = Unit
                }
            ),
            afterList
        )

        val archives = AtomicInteger()

        override suspend fun listMaterials(scope: SchoolAccountScope, courseId: String?, teachingWeek: Int?) =
            delegate.listMaterials(scope, courseId, teachingWeek).also { afterList() }

        override suspend fun archiveMaterial(
            request: ArchiveMaterialRequest,
            actor: Actor,
            commitPermit: ArchiveCommitPermit?
        ): CourseMaterial {
            archives.incrementAndGet()
            return delegate.archiveMaterial(request, actor, commitPermit)
        }
    }

    private suspend fun readPhoto(width: Int, maxPhotoPixels: Long): ArchiveMaterialRequest {
        val context = RuntimeEnvironment.getApplication()
        val file = File.createTempFile("cis-knowledge-photo", ".png", context.cacheDir)
        try {
            val image = Bitmap.createBitmap(width, 3000, Bitmap.Config.RGB_565)
            try {
                file.outputStream().use { output -> assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, output)) }
            } finally {
                image.recycle()
            }
            val authority = "photo-$width.example"
            val provider = FixtureDocumentProvider(file, mimeType = "image/png", displayName = "课堂照片.png")
            provider.attachInfo(context, ProviderInfo().apply { this.authority = authority })
            ShadowContentResolver.registerProviderInternal(authority, provider)
            return readCourseMaterialDocument(
                context.contentResolver,
                Uri.parse("content://$authority/selected"),
                SchoolAccountScope(
                    schoolId = SchoolId("haut"), accountId = AccountId("account-test"), profileId = ProfileId("profile-test")
                ),
                CourseAssociation("course-test", "线性代数", teachingWeek = 7),
                maxPhotoPixels,
                fixturePermit()
            )
        } finally {
            file.delete()
        }
    }

    private suspend fun fixturePermit(): CourseMaterialImportPermit {
        val session = object : KnowledgeQaSession {
            override val validity = flowOf(true)
            override fun isCurrent() = true
            override suspend fun <T> whileCurrent(block: suspend () -> T): T = block()
            override fun submitImportStep(cancel: () -> Unit, admit: () -> Unit): DisposableHandle {
                admit()
                return DisposableHandle {}
            }
        }
        return CourseMaterialImportPermit(session, currentCoroutineContext().job)
    }

    private class FixtureDocumentProvider(
        private val file: File,
        private val mimeType: String = "text/plain",
        private val displayName: String = "课堂笔记.txt"
    ) : ContentProvider() {
        val types = AtomicInteger()
        val queries = AtomicInteger()
        val opens = AtomicInteger()

        override fun onCreate() = true
        override fun getType(uri: Uri): String {
            types.incrementAndGet()
            return mimeType
        }

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor {
            queries.incrementAndGet()
            return MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { addRow(arrayOf(displayName)) }
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            opens.incrementAndGet()
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    }
}
