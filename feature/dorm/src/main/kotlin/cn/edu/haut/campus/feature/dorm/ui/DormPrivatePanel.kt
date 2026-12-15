package cn.edu.haut.campus.feature.dorm.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.dorm.DormCollaborationRuntime
import cn.edu.haut.campus.feature.dorm.DormPrivateStore
import cn.edu.haut.campus.feature.dorm.DormPurchase
import cn.edu.haut.campus.feature.dorm.DormLedgerRosterChanged
import cn.edu.haut.campus.feature.dorm.ROSTER_REVIEW_NOTICE
import cn.edu.haut.campus.feature.dorm.activeLedgerIds
import cn.edu.haut.campus.feature.dorm.PurchaseStage
import cn.edu.haut.campus.feature.dorm.calculateDormShares
import cn.edu.haut.campus.feature.dorm.formatFenAsYuan
import cn.edu.haut.campus.feature.dorm.parseYuanToFen
import cn.edu.haut.campus.feature.dorm.state.DormTab
import cn.edu.haut.campus.feature.dorm.state.DormUiState
import java.io.ByteArrayOutputStream
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun DormPrivatePanel(
    session: ActiveSession,
    runtime: DormCollaborationRuntime,
    state: DormUiState,
    refresh: (String) -> Unit,
) {
    val snapshot = state.snapshot ?: return
    val group = snapshot.selectedGroupId ?: return
    val user = state.currentCloudUserId ?: return
    val member = snapshot.members.singleOrNull { it.isActive && it.cloudUserId == user } ?: return
    val context = LocalContext.current.applicationContext
    val store = remember(session, runtime, group, member.memberId) {
        DormPrivateStore(context, session, runtime, user, group, member.memberId)
    }
    key(store, state.selectedTab) {
        if (state.selectedTab == DormTab.LEDGER) {
            PurchasePanel(state, store, member.memberId, runtime, refresh)
        }
        val repairs = state.selectedTab == DormTab.REPAIRS
        val records = if (repairs) snapshot.repairs.map { "repair:" + it.repairId to "${it.title} · ${it.createdAt}" }
        else snapshot.ledgerEntries.map { "entry:" + it.entryId to "${it.title} · ${formatFenAsYuan(it.amountFen)} · ${it.occurredAt}" }
        if (records.isNotEmpty()) {
            var show by remember { mutableStateOf(false) }
            CampusTextButton(if (repairs) "本机故障照片" else "本机账单和收据", { show = !show })
            if (show) {
                Text("每条可保存一张本人选择的图片，最多 4 兆字节。不发给群成员，可能随资料库备份。请先遮盖隐私信息。")
                var selected by remember { mutableStateOf<String?>(null) }
                records.forEach { (id, title) ->
                    CampusTextButton(title, { selected = if (id == selected) null else id })
                    if (selected == id) key(id) { DormPhoto(store, id) }
                }
            }
        }
    }
}

@Composable
private fun PurchasePanel(
    state: DormUiState,
    store: DormPrivateStore,
    member: String,
    runtime: DormCollaborationRuntime,
    refresh: (String) -> Unit,
) {
    val snapshot = state.snapshot ?: return
    val group = snapshot.selectedGroupId ?: return
    var show by remember { mutableStateOf(false) }
    CampusOutlinedButton(if (show) "收起采购清单" else "我的采购清单", { show = !show })
    if (!show) return
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<DormPurchase>?>(null) }
    var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<Pair<DormPurchase, List<String>>?>(null) }
    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                block()
                rows = store.list()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                rows = null
                message = "结果未能核实。请重新读取清单，记账前先核对群账本。"
            } finally {
                busy = false
            }
        }
    }
    LaunchedEffect(store) { run {} }
    val items = rows.orEmpty()
    val participants = snapshot.members.activeLedgerIds()
    val enabled = !busy && !state.actionInFlight && !state.loading
    fun changed(original: DormPurchase, replacement: DormPurchase) =
        items.map { if (it == original) replacement else it }
    XPeachCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            Text("清单仅本人可见，可随资料库备份。认领结果不共享，确认记账后费用才进入群账本。")
            message?.let { Text(it) }
            if (rows == null) {
                if (!busy) CampusTextButton("重新读取清单", { run {} })
                return@Column
            }
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(120) },
                label = { Text("要买的公共用品") }, enabled = enabled, modifier = Modifier.fillMaxWidth(),
            )
            CampusOutlinedButton("加入清单", {
                run {
                    store.replace(items, items + DormPurchase(name.trim()))
                    name = ""
                }
            }, enabled = enabled && name.isNotBlank() && items.size < 100)
            items.forEach { item ->
                key(item.id) {
                    Text("${item.name} · ${item.stage.label} " + (item.amountFen?.let(::formatFenAsYuan) ?: ""))
                    when (item.stage) {
                        PurchaseStage.OPEN -> CampusTextButton("我来买", {
                            run { store.replace(items, changed(item, item.copy(stage = PurchaseStage.CLAIMED))) }
                        }, enabled = enabled)
                        PurchaseStage.CLAIMED -> {
                            var amount by remember { mutableStateOf("") }
                            val fen = runCatching { parseYuanToFen(amount, true) }.getOrNull()
                            OutlinedTextField(
                                value = amount, onValueChange = { amount = it.take(20) }, enabled = enabled,
                                label = { Text("实际垫付金额（元）") }, modifier = Modifier.fillMaxWidth(),
                            )
                            CampusOutlinedButton("已购买", {
                                run {
                                    val bought = item.copy(stage = PurchaseStage.BOUGHT, amountFen = fen, boughtAt = Instant.now())
                                    store.replace(items, changed(item, bought))
                                }
                            }, enabled = enabled && fen != null)
                        }
                        PurchaseStage.BOUGHT, PurchaseStage.SUBMITTING -> {
                            val ready = runCatching {
                                val ready = item.prepare(participants)
                                ready.input(member, participants)
                                ready
                            }.getOrNull()
                            if (ready == null) Text("成员有变化，请先核对原账，不能按新名单重试。")
                            else CampusOutlinedButton(
                                if (item.stage == PurchaseStage.BOUGHT) "核对费用" else "核对并重试原记账",
                                { confirm = item to participants }, enabled = enabled,
                            )
                        }
                        PurchaseStage.POSTED -> Unit
                    }
                    if (item.stage != PurchaseStage.SUBMITTING) {
                        CampusTextButton("只移除本机清单项", {
                            run { store.replace(items, items - item) }
                        }, enabled = enabled)
                    }
                }
            }
        }
    }
    confirm?.let { (item, frozen) ->
        if (frozen != participants) {
            LaunchedEffect(frozen, participants) {
                confirm = null
                message = ROSTER_REVIEW_NOTICE
            }
            return@let
        }
        val prepared = item.prepare(frozen)
        val input = prepared.input(member, frozen)
        val shares = calculateDormShares(input.amountFen, input.splitRule, frozen)
        XPeachAlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("确认将「${item.name}」记入群账本") },
            text = {
                Text("本人垫付 " + formatFenAsYuan(input.amountFen) + "，按当前名单均摊。只记账，不付款。\n" +
                    shares.joinToString("\n") { memberLabel(snapshot.members, it.participantMemberId) + "　" + formatFenAsYuan(it.amountFen) })
            },
            dismissButton = { CampusTextButton("取消", { confirm = null }) },
            confirmButton = {
                CampusPrimaryButton("确认记账", {
                    confirm = null
                    run {
                        val pending = changed(item, prepared)
                        store.replace(items, pending)
                        val result = try {
                            runtime.collaborationPort.createLedgerEntry(group, input, "dorm-purchase-${item.id}")
                        } catch (_: DormLedgerRosterChanged) {
                            // 只有首次请求确定未发出时才恢复可编辑状态。历史结果未知的记录仍按原名单核对。
                            if (item.stage == PurchaseStage.BOUGHT) store.replace(pending, items)
                            message = ROSTER_REVIEW_NOTICE
                            refresh(ROSTER_REVIEW_NOTICE)
                            return@run
                        }
                        check(result.groupId == group && result.schoolId == snapshot.groups.single { it.groupId == group }.schoolId &&
                            result.paidByMemberId == member && result.amountFen == input.amountFen && result.shares == shares)
                        store.replace(pending, changed(item, prepared.copy(stage = PurchaseStage.POSTED)))
                        refresh("采购费用已记入群账本。")
                    }
                }, enabled = enabled)
            },
        )
    }
}

@Composable
private fun DormPhoto(store: DormPrivateStore, id: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bytes by remember { mutableStateOf<ByteArray?>(null) }
    var image by remember { mutableStateOf<Bitmap?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    fun update(load: suspend () -> ByteArray?) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                val content = withContext(Dispatchers.IO) { load() }
                image = withContext(Dispatchers.Default) { content?.let(::photoPreview) }
                bytes = content
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                message = "图片读取或保存失败，请核对格式和大小后重新打开。"
            } finally {
                busy = false
            }
        }
    }
    LaunchedEffect(store, id) { update { store.photo(id) } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val valid = picking
        picking = false
        if (valid && uri != null) update {
            require(uri.scheme == "content")
            val data = checkNotNull(context.contentResolver.openInputStream(uri)).use { stream ->
                val out = ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                while (true) {
                    val count = stream.read(chunk)
                    if (count < 0) break
                    require(count > 0 && out.size() + count <= DormPrivateStore.MAX_PHOTO)
                    out.write(chunk, 0, count)
                }
                out.toByteArray()
            }
            photoPreview(data).recycle()
            store.replacePhoto(id, bytes, data)
            data
        }
    }
    message?.let { Text(it) }
    image?.let { Image(it.asImageBitmap(), contentDescription = "本人保存的凭证或故障照片", modifier = Modifier.fillMaxWidth()) }
    CampusOutlinedButton(if (bytes == null) "添加图片" else "替换图片", {
        picking = true
        runCatching { picker.launch(arrayOf("image/jpeg", "image/png")) }.onFailure {
            picking = false
            message = "无法打开图片选择器。"
        }
    }, enabled = !busy && !picking)
    if (bytes != null) CampusTextButton("删除本机图片", {
        update {
            store.replacePhoto(id, bytes, null)
            null
        }
    }, enabled = !busy && !picking)
}

private fun photoPreview(bytes: ByteArray): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    require(bounds.outMimeType in setOf("image/jpeg", "image/png"))
    require(bounds.outWidth in 1..20000 && bounds.outHeight in 1..20000)
    val size = BitmapFactory.Options().apply { inSampleSize = 1 }
    while (maxOf(bounds.outWidth, bounds.outHeight) / size.inSampleSize > 1600) size.inSampleSize *= 2
    return checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size))
}
