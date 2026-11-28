package cn.edu.haut.campus.core.inbox.android

import android.content.Context
import cn.edu.haut.campus.core.database.AccountBackgroundScope
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.EntityWriter
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.database.inboxDatabase
import cn.edu.haut.campus.core.database.inboxEntityWritePort
import cn.edu.haut.campus.core.database.inboxScope
import cn.edu.haut.campus.core.inbox.InboxOrigin
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.vault.RoomPersonalEventStore
import cn.edu.haut.campus.core.vault.RoomSearchIndex
import cn.edu.haut.campus.core.vault.VaultBlobStore
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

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

    val occurrenceResolver = InboxOccurrenceResolver(repository)

    val ingest: InboxIngestService = InboxIngestService(
        database = database,
        repository = repository,
        store = store,
        blobStore = blobStore,
        extractionAdapter = extractionAdapter,
        scope = scope,
        clock = clockFn
    )

    private val personalEventStore: RoomPersonalEventStore? =
        (repository.inboxEntityWritePort as? EntityWriter)?.let { writer ->
            RoomPersonalEventStore(
                database = database,
                scope = scope,
                writer = writer,
                searchIndex = RoomSearchIndex(database)
            )
        }

    val applier: InboxProposalApplier = InboxProposalApplier(
        repository = repository,
        store = store,
        occurrenceResolver = occurrenceResolver,
        personalEventStore = personalEventStore,
        scope = scope,
        clock = clockFn
    )

    /** 抽取适配始终可构造；OCR 模型缺失/校验失败在首次抽取时以 extraction-failed 体现，不连网降级。 */
    val extractionAvailable: Boolean get() = true

    suspend fun ingestText(text: String, origin: InboxOrigin, referenceDate: LocalDate? = null) =
        ingest.ingestText(text, origin, referenceDate)

    companion object {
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
