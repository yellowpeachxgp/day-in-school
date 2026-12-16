package cn.edu.haut.campus.feature.dorm

import android.content.Context
import androidx.room.withTransaction
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.vault.VaultBlobStore
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class PurchaseStage(val label: String) {
    OPEN("待认领"), CLAIMED("我已认领"), BOUGHT("已购买"), SUBMITTING("群账本结果待核对"), POSTED("已记入群账本")
}

internal data class DormPurchase(
    val name: String,
    val id: UUID = UUID.randomUUID(),
    val stage: PurchaseStage = PurchaseStage.OPEN,
    val amountFen: Long? = null,
    val boughtAt: Instant? = null,
    val participantDigest: String? = null,
) {
    init {
        require(name.isNotBlank() && name.length <= 120)
        require((amountFen != null) == (stage >= PurchaseStage.BOUGHT))
        require((boughtAt != null) == (amountFen != null))
        require(amountFen == null || amountFen > 0)
        require((participantDigest != null) == (stage >= PurchaseStage.SUBMITTING))
    }

    fun prepare(participants: List<String>): DormPurchase {
        require(stage == PurchaseStage.BOUGHT || stage == PurchaseStage.SUBMITTING)
        require(participants.size in 1..100 && participants.distinct().size == participants.size)
        val digest = Digests.sha256Hex(*participants.sorted().toTypedArray())
        require(participantDigest == null || digest == participantDigest)
        return copy(stage = PurchaseStage.SUBMITTING, participantDigest = digest)
    }

    fun input(payer: String, participants: List<String>): DormLedgerEntryInput {
        require(prepare(participants) == this && payer in participants)
        return DormLedgerEntryInput(
            name, checkNotNull(amountFen), payer, checkNotNull(boughtAt).toString(),
            DormSplitRule(DormSplitRuleType.SELECTED, participantMemberIds = participants.sorted()),
            requireFullRoster = true,
        )
    }
}

internal object DormPurchaseCodec {
    fun encode(list: List<DormPurchase>): ByteArray {
        require(list.size <= 100 && list.distinctBy { it.id }.size == list.size)
        return Json.canonical(JsonValue.Arr(list.map { row ->
            JsonValue.Obj(buildMap {
                put("name", JsonValue.Str(row.name))
                put("id", JsonValue.Str(row.id.toString()))
                put("stage", JsonValue.Str(row.stage.name))
                row.boughtAt?.let { put("bought", JsonValue.Str(it.toString())) }
                row.amountFen?.let { put("fen", JsonValue.Str(it.toString())) }
                row.participantDigest?.let { put("participants", JsonValue.Str(it)) }
            })
        })).encodeToByteArray()
    }

    fun decode(bytes: ByteArray): List<DormPurchase> {
        val rows = requireNotNull(Json.parse(bytes.decodeToString()).asArrOrNull).items.map {
            DormPurchase(
                requireNotNull(it.str("name")), UUID.fromString(requireNotNull(it.str("id"))),
                PurchaseStage.valueOf(requireNotNull(it.str("stage"))),
                it.str("fen")?.toLong(), it.str("bought")?.let(Instant::parse), it.str("participants"),
            )
        }
        require(encode(rows).contentEquals(bytes))
        return rows
    }
}

/** 仅保存本人手建清单和主动选择的图片，不缓存云端的群成员、账目、值日和报修明细。 */
internal class DormPrivateStore(
    context: Context,
    private val session: ActiveSession,
    private val runtime: DormCollaborationRuntime,
    private val user: String,
    group: String,
    member: String?,
) {
    private val sessions = AccountSessionCoordinator.getInstance(context)
    private val repo = session.repository
    private val wipe = repo.profileDataWiper.wipeState.value.generation
    private val scope = repo.currentAccountScope
    private val database = repo.currentAccountDatabase
    private val vault = VaultBlobStore(database)
    private val ownerId = if (member == null) {
        Digests.sha256Hex("dorm-ledger-v1", runtime.servicePartition, user, group)
    } else Digests.sha256Hex("dorm-local-v1", runtime.servicePartition, user, group, member)
    private val mime = "application/vnd.dayinschool.dorm-private-v1"

    private suspend fun <T> access(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        val result = sessions.withActiveSession(session.profileId, session.generation) { active ->
            check(session === active)
            repo.profileDataWiper.withProfileDataAccess(wipe, requireConfiguration = true) {
                check(runtime.currentCloudUserId() == user)
                val value = database.withTransaction { block() }
                check(runtime.currentCloudUserId() == user)
                Result.success(value)
            }
        }
        checkNotNull(result).getOrThrow()
    }

    private fun owner(key: String) = EntityRef(EntityType.GROUP, Digests.sha256Hex(ownerId, key), scope)

    private suspend fun read(key: String): Pair<String?, ByteArray?> {
        val ref = owner(key)
        val rows = database.vaultDao().getBlobMetadataForOwner(
            scope.schoolId.value, scope.accountId.value, scope.profileId.value, ref.type.name, ref.id, mime,
        ).filter { it.scopeCampusId == scope.campusId?.value }
        if (rows.isEmpty()) return null to null
        val row = rows.single()
        require(row.byteCount in 65L..(MAX_PHOTO + 64L))
        val data = checkNotNull(vault.get(row.blobId, scope)).content()
        require(Digests.sha256Hex(data) == row.sha256 && data.copyOfRange(0, 64).decodeToString() == ref.id)
        return row.blobId to data.copyOfRange(64, data.size)
    }

    private suspend fun write(key: String, previous: String?, bytes: ByteArray?) {
        if (bytes != null) {
            require(bytes.size in 1..MAX_PHOTO)
            val ref = owner(key)
            val stored = vault.put(ref.id.encodeToByteArray() + bytes, mime, scope, ref)
            if (stored.blobId == previous) return
        }
        if (previous != null) check(vault.delete(previous, scope))
    }

    /** 只保存随机请求编号。比对和替换在同一事务中，旧页面不能覆盖或撤销另一笔请求。 */
    fun ledgerJournal() = DormLedgerJournal { expected, next ->
        access {
            val (previous, bytes) = read("ledger-review")
            val current = bytes?.let { UUID.fromString(it.decodeToString()) }
            if (expected != next) {
                check(current == expected) { "待核对账目已变化，请刷新群账本" }
                write("ledger-review", previous, next?.toString()?.encodeToByteArray())
            }
            current
        }
    }

    suspend fun list(): List<DormPurchase> = access {
        read("purchases").second?.let(DormPurchaseCodec::decode).orEmpty()
    }

    suspend fun replace(expected: List<DormPurchase>, next: List<DormPurchase>) = access {
        val (previous, bytes) = read("purchases")
        check(bytes?.let(DormPurchaseCodec::decode).orEmpty() == expected)
        write("purchases", previous, next.takeIf { it.isNotEmpty() }?.let(DormPurchaseCodec::encode))
    }

    suspend fun photo(key: String): ByteArray? = access { read("photo:$key").second }

    suspend fun replacePhoto(key: String, expected: ByteArray?, next: ByteArray?) = access {
        val (previous, bytes) = read("photo:$key")
        check(bytes.contentEquals(expected))
        write("photo:$key", previous, next)
    }

    companion object {
        const val MAX_PHOTO = 4 * 1024 * 1024
    }
}
