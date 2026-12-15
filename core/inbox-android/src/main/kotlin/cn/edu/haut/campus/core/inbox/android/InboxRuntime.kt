package cn.edu.haut.campus.core.inbox.android

import android.content.Context
import cn.edu.haut.campus.core.ai.android.AiAndroidServiceRegistry
import cn.edu.haut.campus.core.inbox.ai.AiNoticeParserFactory
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.database.InboxItemEntity
import cn.edu.haut.campus.core.database.inboxDatabase
import cn.edu.haut.campus.core.database.inboxEntityWritePort
import cn.edu.haut.campus.core.database.inboxScope
import cn.edu.haut.campus.core.inbox.ChineseRelativeDateResolver
import cn.edu.haut.campus.core.inbox.ExtractedText
import cn.edu.haut.campus.core.inbox.InboxOrigin
import cn.edu.haut.campus.core.inbox.ParseIssueKind
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.StoredBlobRef
import cn.edu.haut.campus.core.vault.StoredBlob
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import cn.edu.haut.campus.core.vault.EntityWriter
import cn.edu.haut.campus.core.vault.RoomPersonalEventStore
import cn.edu.haut.campus.core.vault.RoomSearchIndex
import cn.edu.haut.campus.core.vault.VaultBlobStore
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * 当前账号的收件箱运行时组合根：Room store、blob 存取、OCR/PDF 抽取适配、
 * 摄取管线与预览应用执行器。与 AutomationRuntime 同型：bind/current 按账号世代隔离。
 */
class InboxRuntime private constructor(
    appContext: Context,
    private val session: ActiveSession,
    clock: Clock = Clock.systemUTC()
) {
    private val repository: CampusRepository = session.repository
    private val database: HautDatabase = repository.inboxDatabase
    val scope: SchoolAccountScope = repository.inboxScope
    private val clockFn: () -> Instant = { clock.instant() }

    val store: RoomInboxStore = RoomInboxStore(database, scope)
    private val blobStore = VaultBlobStore(database)
    private val extractionAdapter: InboxTextExtractionAdapter = InboxTextExtractionAdapter(
        blobStore = blobStore,
        scope = scope,
        engineProvider = { InboxTextExtractionAdapter.sharedEngine(appContext) }
    )

    private val occurrenceResolver = InboxOccurrenceResolver(repository)
    private val sessions = AccountSessionCoordinator.getInstance(appContext)
    private val sessionGuard = InboxSessionGuard(sessions, session)
    val wipeState = sessionGuard.wipeState

    private val studyReminders = AndroidStudyReminders(appContext, AccountBackgroundScope.from(session))
    val study = StudySubscription(this, database, studyReminders, clockFn)

    init {
        repository.profileDataWiper.registerBeforeWipeHook("inbox_study") { studyReminders.clear() }
        sessions.registerLifecycleHook(
            key = "inbox_study",
            beforeSwitch = { old ->
                if (old != null) AndroidStudyReminders(appContext, AccountBackgroundScope.from(old)).clear()
            },
            afterSwitch = {}
        )
    }

    fun isCurrent(generation: Long): Boolean = sessionGuard.isCurrent(generation)

    suspend fun isConfiguredForShare(generation: Long): Boolean? =
        sessionGuard.isConfiguredForShare(generation)

    /** 订阅只用于打开或关闭页面。一次授权须由当前会话与持久配置共同确认。 */
    fun observeConfiguredAccess() =
        combine(sessions.states, wipeState, sessionGuard.configuredAccessChanges) { _, wipe, configured ->
            wipe.generation.takeIf { configured && isCurrent(it) && isConfiguredForShare(it) == true }
        }.distinctUntilChanged()

    /** 每次查询都持有同一 Profile 的短读取许可，订阅本身不持锁。 */
    fun observeItems(generation: Long) = store.observeItemChanges().map {
        readSnapshot(generation) { store.getItemsSnapshot() }
    }

    fun observeProposals(itemId: String, generation: Long) = store.observeProposalChanges().map {
        readProposals(itemId, generation)
    }

    suspend fun readProposals(itemId: String, generation: Long): List<InboxProposalView>? =
        readSnapshot(generation) { store.getProposals(itemId) }

    suspend fun readItem(itemId: String, generation: Long): InboxItemEntity? =
        readSnapshot(generation) { store.getItem(itemId) }

    private suspend fun <T> readSnapshot(generation: Long, query: suspend () -> T): T? =
        withCurrentSession(generation) {
            currentCoroutineContext().ensureActive()
            // Room 会独立调度挂起查询；已获准的单次读取返回前不能因调用方取消而释放屏障。
            val snapshot = withContext(NonCancellable) { query() }
            currentCoroutineContext().ensureActive()
            snapshot
        }

    suspend fun awaitRevocation(generation: Long) {
        combine(sessions.states, wipeState) { _, _ -> !isCurrent(generation) }.first { it }
    }

    private val personalEventStore: RoomPersonalEventStore? =
        (repository.inboxEntityWritePort as? EntityWriter)?.let { writer ->
            RoomPersonalEventStore(
                database = database,
                scope = scope,
                writer = writer,
                searchIndex = RoomSearchIndex(database)
            )
        }

    val ingest: InboxIngestService = InboxIngestService(
        repository = repository,
        store = store,
        blobStore = blobStore,
        extractionAdapter = extractionAdapter,
        scope = scope,
        sessionGuard = sessionGuard,
        updates = InboxNoticeUpdateResolver(store, personalEventStore, occurrenceResolver) { item ->
            loadExtractedText(item, blobStore, scope)
        },
        clock = clockFn
    )

    /** 只有用户打开可选预览时才创建。与设置和课程问答共用账号服务及撤权边界。 */
    val noticeAi: InboxAiCoordinator by lazy {
        val service = AiAndroidServiceRegistry.forProfile(appContext.applicationContext, scope, database)
        InboxAiCoordinator(
            ingest,
            AiNoticeParserFactory(service.providerPortForSession(sessions, session), service.settingsAccess()),
            service::issueConsent
        )
    }

    val applier: InboxProposalApplier = InboxProposalApplier(
        repository = repository,
        store = store,
        occurrenceResolver = occurrenceResolver,
        personalEventStore = personalEventStore,
        scope = scope,
        withCurrentSession = { generation, block ->
            withCurrentSession(generation ?: wipeState.value.generation, block)
        },
        missingDateBasis = { item ->
            item.referenceDateIso == null && (
                item.parserError?.contains(ParseIssueKind.MISSING_REFERENCE_DATE.name) == true ||
                    loadExtractedText(item, blobStore, scope)?.let(ChineseRelativeDateResolver::requiresReferenceDate) != false
                )
        },
        clock = clockFn
    )

    suspend fun <T> withCurrentSession(
        generation: Long = wipeState.value.generation,
        block: suspend () -> T
    ): T? = sessionGuard.run(generation, requireConfiguration = true, block = block)

    /** 抽取适配始终可构造；OCR 模型缺失/校验失败在首次抽取时以 extraction-failed 体现，不连网降级。 */
    val extractionAvailable: Boolean get() = true

    /** 当前账号时区；逐字段修正的本地时间解析统一使用，不用系统默认时区。 */
    fun zone(): java.time.ZoneId = repository.timeZone

    suspend fun ingestText(
        text: String,
        origin: InboxOrigin,
        referenceDate: LocalDate? = null,
        isAuthorized: () -> Boolean = { true }
    ) = ingest.ingestText(text, origin, referenceDate, isAuthorized)

    /** 详情页原文对照用的完整抽取文本；只读 extraction blob，不含原件二进制。 */
    suspend fun extractedTextForItem(
        itemId: String,
        generation: Long = wipeState.value.generation
    ): String? = readSnapshot(generation) {
        val item = store.getItem(itemId) ?: return@readSnapshot null
        loadExtractedText(item, blobStore, scope)
    }

    suspend fun extractionForItem(itemId: String, generation: Long): ExtractedText? =
        readSnapshot(generation) {
            val item = store.getItem(itemId) ?: return@readSnapshot null
            loadExtraction(item, blobStore, scope)
        }

    /** 原件须同时属于当前 Profile 及正在查看的收件箱条目。 */
    suspend fun originalsForItem(
        itemId: String,
        generation: Long = wipeState.value.generation
    ): List<StoredBlobRef> = readSnapshot(generation) { originalRefs(itemId) }.orEmpty()

    private suspend fun originalRefs(itemId: String): List<StoredBlobRef> {
        val item = store.getItem(itemId) ?: return emptyList()
        val owner = EntityRef(EntityType.INBOX_ITEM, item.id, scope)
        return InboxIngestService.decodeStringList(item.originalBlobIdsJson).mapNotNull { blobId ->
            blobStore.getRef(blobId, scope)?.takeIf { it.owner == owner }
        }
    }

    suspend fun openOriginal(
        itemId: String,
        blobId: String,
        generation: Long = wipeState.value.generation
    ): StoredBlob? = readSnapshot(generation) {
        store.transaction {
            if (originalRefs(itemId).none { it.blobId == blobId }) return@transaction null
            blobStore.get(blobId, scope)
        }
    }

    companion object {
        const val INITIAL_WIPE_GENERATION = 0L

        @Volatile private var instance: InboxRuntime? = null

        fun bind(context: Context, session: ActiveSession): InboxRuntime = synchronized(this) {
            val expected = AccountBackgroundScope.from(session)
            instance?.takeIf { AccountBackgroundScope.from(it.session) == expected }?.let { return@synchronized it }
            InboxRuntime(context.applicationContext, session).also { instance = it }
        }

        fun current(session: ActiveSession): InboxRuntime? = synchronized(this) {
            instance?.takeIf { AccountBackgroundScope.from(it.session) == AccountBackgroundScope.from(session) }
        }

        fun deactivateCurrent() {
            synchronized(this) { instance = null }
        }
    }
}


internal class InboxSessionGuard(
    private val sessions: AccountSessionCoordinator,
    private val expected: ActiveSession
) {
    private val wiper = expected.repository.profileDataWiper
    val wipeState = wiper.wipeState
    val configuredAccessChanges = wiper.configuredAccessChanges

    fun isCurrent(generation: Long): Boolean {
        val wipe = wipeState.value
        return wipe.allowsAccess && wipe.generation == generation && sessions.currentSnapshot() == expected
    }

    suspend fun isConfiguredForShare(generation: Long): Boolean? =
        sessions.withActiveSession(expected.profileId, expected.generation) { active ->
            if (active == expected) wiper.isConfiguredForShare(generation) else null
        }

    suspend fun <T> run(
        generation: Long,
        requireConfiguration: Boolean = false,
        block: suspend () -> T
    ): T? {
        if (!isCurrent(generation)) return null
        return sessions.withActiveSession(expected.profileId, expected.generation) { active ->
            if (active == expected) wiper.withProfileDataAccess(generation, requireConfiguration, block) else null
        }
    }
}
