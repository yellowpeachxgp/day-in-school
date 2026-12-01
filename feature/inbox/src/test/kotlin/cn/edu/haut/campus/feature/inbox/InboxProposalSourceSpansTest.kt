package cn.edu.haut.campus.feature.inbox

import android.os.Looper
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.GlobalProfileRegistry
import cn.edu.haut.campus.core.database.InboxProposalEntity
import cn.edu.haut.campus.core.database.inboxDatabase
import cn.edu.haut.campus.core.inbox.ApplyPreviewField
import cn.edu.haut.campus.core.inbox.Confidence
import cn.edu.haut.campus.core.inbox.InboxOrigin
import cn.edu.haut.campus.core.inbox.InboxProposalStatus
import cn.edu.haut.campus.core.inbox.ProposedAction
import cn.edu.haut.campus.core.inbox.TextSpan
import cn.edu.haut.campus.core.inbox.android.InboxIngestOutcome
import cn.edu.haut.campus.core.inbox.android.InboxProposalView
import cn.edu.haut.campus.core.inbox.android.InboxRuntime
import cn.edu.haut.campus.core.vault.VaultRuntimeInstaller
import cn.edu.haut.campus.feature.inbox.preview.InboxPreviewFixtures
import cn.edu.haut.campus.feature.inbox.state.InboxProposalUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxUiAction
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class InboxProposalSourceSpansTest {

    @Before
    fun resetRuntimeState() {
        ReflectionHelpers.setStaticField(AccountSessionCoordinator::class.java, "instance", null)
        InboxRuntime.deactivateCurrent()
    }

    @After
    fun tearDownRuntimeState() {
        val coordinator = ReflectionHelpers.getStaticField<AccountSessionCoordinator?>(
            AccountSessionCoordinator::class.java,
            "instance"
        )
        try {
            InboxRuntime.deactivateCurrent()
            if (coordinator != null) {
                runBlocking { closeSessionStorageOnIo(coordinator) }
            }
        } finally {
            ReflectionHelpers.setStaticField(AccountSessionCoordinator::class.java, "instance", null)
        }
    }

    @Test
    fun defaultProposalUiModelKeepsEmptySourceSpansForBackwardCompatibility() {
        val model = InboxProposalUiModel(
            proposalId = "p-default",
            kindLabel = "新建待办",
            title = "提交实验报告",
            statusName = InboxProposalStatus.PENDING.name,
            fields = emptyList(),
            warnings = emptyList(),
            blockingIssues = emptyList(),
            duplicateNotice = false,
            editValues = emptyMap()
        )

        assertTrue(model.sourceSpans.isEmpty())
        assertTrue(InboxPreviewFixtures.detailState.detail!!.proposals.all { it.sourceSpans.isEmpty() })
    }

    @Test
    fun toInboxProposalUiModelForwardsMultipleSourceSpans() = runBlocking {
        val spans = listOf(
            TextSpan(startOffset = 0, endOffset = 4, lineIndex = 0, pageIndex = 0),
            TextSpan(startOffset = 10, endOffset = 22, lineIndex = 1, pageIndex = 0)
        )
        val view = syntheticProposalView(
            status = InboxProposalStatus.PENDING,
            spans = spans
        )

        val model = toInboxProposalUiModel(
            view = view,
            editValues = emptyMap(),
            previewForProposal = { _, _ -> null }
        )

        assertEquals(spans, model.sourceSpans)
        assertEquals(0, model.sourceSpans[0].startOffset)
        assertEquals(4, model.sourceSpans[0].endOffset)
        assertEquals(0, model.sourceSpans[0].lineIndex)
        assertEquals(0, model.sourceSpans[0].pageIndex)
        assertEquals(10, model.sourceSpans[1].startOffset)
        assertEquals(22, model.sourceSpans[1].endOffset)
    }

    @Test
    fun toInboxProposalUiModelHandlesEmptySourceSpans() = runBlocking {
        val view = syntheticProposalView(
            status = InboxProposalStatus.PENDING,
            spans = emptyList()
        )

        val model = toInboxProposalUiModel(
            view = view,
            editValues = emptyMap(),
            previewForProposal = { _, _ -> null }
        )

        assertTrue(model.sourceSpans.isEmpty())
    }

    @Test
    fun toInboxProposalUiModelPreservesSourceSpansWhenPreviewFailsOrProposalFinal() = runBlocking {
        val spans = listOf(TextSpan(startOffset = 2, endOffset = 14, lineIndex = 0, pageIndex = null))
        val pendingView = syntheticProposalView(status = InboxProposalStatus.PENDING, spans = spans)
        val previousFields = listOf(
            ApplyPreviewField(key = "title", label = "标题", before = null, after = "实验报告", editable = true)
        )

        val invalidEditModel = toInboxProposalUiModel(
            view = pendingView,
            editValues = mapOf("due" to "bad-date"),
            previousFields = previousFields,
            previewForProposal = { _, _ -> throw IllegalArgumentException("时间格式错误") }
        )
        assertEquals(spans, invalidEditModel.sourceSpans)
        assertEquals(listOf("时间格式错误"), invalidEditModel.blockingIssues)
        assertEquals("（待修正）", invalidEditModel.fields.single().after)

        val stalePreviewModel = toInboxProposalUiModel(
            view = pendingView,
            editValues = emptyMap(),
            previewForProposal = { _, _ -> throw IllegalStateException("stale") }
        )
        assertEquals(spans, stalePreviewModel.sourceSpans)
        assertEquals(listOf("预览已变化，请重新打开候选"), stalePreviewModel.blockingIssues)

        val appliedModel = toInboxProposalUiModel(
            view = syntheticProposalView(status = InboxProposalStatus.APPLIED, spans = spans),
            editValues = emptyMap(),
            previewForProposal = { _, _ -> error("终态候选不应调用 preview") }
        )
        assertEquals(spans, appliedModel.sourceSpans)
        assertFalse(appliedModel.pending)

        val ignoredModel = toInboxProposalUiModel(
            view = syntheticProposalView(status = InboxProposalStatus.IGNORED, spans = spans),
            editValues = emptyMap(),
            previewForProposal = { _, _ -> error("终态候选不应调用 preview") }
        )
        assertEquals(spans, ignoredModel.sourceSpans)
        assertFalse(ignoredModel.pending)
    }

    @Test
    fun inboxViewModelExposesPersistedSourceSpansEndToEndAndAcrossEdits() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        VaultRuntimeInstaller.install()
        val sessions = AccountSessionCoordinator.getInstance(context)
        val initial = sessions.initialize()
        val profile = sessions.createOfflineProfile(initial.school, "收件箱原文Span测试")
        val active = switchProfile(sessions, profile.id)
        val runtime = InboxRuntime.bind(context, active)

        val notice = "学术讲座 2026-12-03 14:00 在 A101 举行"
        val ingested = runtime.ingestText(notice, InboxOrigin.SHARE_SHEET)
        assertTrue(ingested is InboxIngestOutcome.Created)
        val itemId = (ingested as InboxIngestOutcome.Created).itemId
        val persistedSpans = runtime.store.getProposals(itemId).single().sourceSpans
        assertTrue("持久化候选必须包含原文 sourceSpans", persistedSpans.isNotEmpty())

        val owner = object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
        val viewModel = ViewModelProvider(owner, InboxViewModel.factory(runtime))[InboxViewModel::class.java]
        try {
            waitUntil("列表加载完成") {
                viewModel.uiState.value.items.any { it.id == itemId }
            }
            viewModel.dispatch(InboxUiAction.OpenItem(itemId))
            waitUntil("详情候选加载完成") {
                val detail = viewModel.uiState.value.detail
                detail != null && !detail.loading && detail.proposals.isNotEmpty()
            }

            val detail = checkNotNull(viewModel.uiState.value.detail)
            val proposal = detail.proposals.single()
            assertEquals(persistedSpans, proposal.sourceSpans)
            assertNotNull(proposal.confirmation)
            proposal.sourceSpans.forEach { span ->
                assertTrue(span.startOffset >= 0)
                assertTrue(span.endOffset <= detail.extractedText.length)
                assertTrue(detail.extractedText.substring(span.startOffset, span.endOffset).isNotBlank())
            }

            // 逐字段修正重新生成预览后，sourceSpans 依然完整透传不丢失。
            viewModel.dispatch(InboxUiAction.UpdateEdit(proposal.proposalId, "place", "B202"))
            waitUntil("修正后预览重建完成") {
                val updated = viewModel.uiState.value.detail?.proposals?.singleOrNull()
                updated != null && !updated.previewUpdating && updated.editValues["place"] == "B202"
            }

            val editedProposal = viewModel.uiState.value.detail!!.proposals.single()
            assertEquals(persistedSpans, editedProposal.sourceSpans)
        } finally {
            owner.viewModelStore.clear()
        }
    }

    private suspend fun switchProfile(sessions: AccountSessionCoordinator, profileId: String): ActiveSession =
        coroutineScope {
            val switch = async(Dispatchers.IO) { sessions.switchProfile(profileId) }
            withTimeout(20_000) {
                while (!switch.isCompleted) {
                    Shadows.shadowOf(Looper.getMainLooper()).idle()
                    delay(10)
                }
                switch.await()
            }
        }

    private suspend fun waitUntil(label: String, predicate: () -> Boolean) {
        withTimeout(15_000) {
            while (!predicate()) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                delay(15)
            }
        }
        assertTrue(label, predicate())
    }

    private suspend fun closeSessionStorageOnIo(coordinator: AccountSessionCoordinator) = coroutineScope {
        val close = async(Dispatchers.IO) { closeSessionStorage(coordinator) }
        withTimeout(15_000) {
            while (!close.isCompleted) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                delay(10)
            }
            close.await()
        }
    }

    private suspend fun closeSessionStorage(coordinator: AccountSessionCoordinator) {
        val registry = ReflectionHelpers.getField<GlobalProfileRegistry>(coordinator, "registry")
        val factory = ReflectionHelpers.getField<Any>(coordinator, "factory")
        val repositories = ReflectionHelpers.getField<Map<String, CampusRepository>>(factory, "repositories")
        try {
            for (repository in repositories.values) {
                try {
                    closeScope(repository, "repoScope")
                    var store = ReflectionHelpers.getField<Any>(repository, "preferences")
                    while (store.javaClass.name == "androidx.datastore.preferences.core.PreferenceDataStore") {
                        store = ReflectionHelpers.getField<Any>(store, "delegate")
                    }
                    closeScope(store, "scope")
                } finally {
                    repository.inboxDatabase.close()
                }
            }
        } finally {
            registry.close()
        }
    }

    private suspend fun closeScope(owner: Any, field: String) {
        ReflectionHelpers.getField<CoroutineScope>(owner, field).coroutineContext.job.cancelAndJoin()
    }

    private fun syntheticProposalView(
        status: InboxProposalStatus,
        spans: List<TextSpan>
    ): InboxProposalView {
        val actionSpans = if (spans.isEmpty()) listOf(TextSpan(0, 4)) else spans
        val action = ProposedAction.CreateTask(
            title = "提交实验报告",
            due = Instant.parse("2026-12-03T10:00:00Z"),
            checklist = emptyList(),
            confidence = mapOf("title" to Confidence.HIGH),
            sourceSpans = actionSpans
        )
        val entity = InboxProposalEntity(
            id = "proposal-test-1",
            inboxItemId = "item-test-1",
            scopeSchoolId = "haut",
            scopeAccountId = "acct-test",
            scopeProfileId = "prof-test",
            scopeCampusId = null,
            parserId = "rule-parser",
            actionType = "CREATE_TASK",
            actionJson = "{}",
            fingerprint = "fp-test-1",
            confidenceJson = """{"title":"HIGH"}""",
            sourceSpansJson = "[]",
            status = status.name,
            appliedRefsJson = null,
            createdAtEpochMs = 1_764_547_200_000L,
            updatedAtEpochMs = 1_764_547_200_000L,
            appliedAtEpochMs = null
        )
        return InboxProposalView(
            entity = entity,
            action = action,
            confidence = action.confidence,
            sourceSpans = spans
        )
    }
}
