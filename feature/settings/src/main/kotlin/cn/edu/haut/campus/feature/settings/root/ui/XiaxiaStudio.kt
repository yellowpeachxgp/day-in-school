package cn.edu.haut.campus.feature.settings.root.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.edu.haut.campus.core.database.XiaxiaEditExpiredException
import cn.edu.haut.campus.core.designsystem.*
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens as Space
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.designsystem.xiaxia.*
import cn.edu.haut.campus.core.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal class XiaxiaStudioEdit(val saved: XiaxiaMix, val apply: suspend (XiaxiaMix) -> Unit)

@Composable
internal fun XiaxiaStudioEntry(
    saved: XiaxiaMix,
    enabled: Boolean = true,
    retryPreferences: (() -> Unit)? = null,
    openEdit: suspend () -> XiaxiaStudioEdit
) {
    // 页面偏好只画摘要。弹窗和草稿只能使用屏障内一起取得的初值与写入动作。
    var editor by remember { mutableStateOf<XiaxiaStudioEdit?>(null) }
    var reading by remember { mutableStateOf(false) }
    var entryError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val openStudio: () -> Unit = onOpen@{
        if (!enabled || reading || editor != null) return@onOpen
        reading = true
        entryError = null
        scope.launch {
            try {
                val edit = openEdit()
                currentCoroutineContext().ensureActive()
                editor = edit
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                entryError = "档案暂不可用，请稍后重试。"
            } finally {
                reading = false
            }
        }
    }
    XPeachWell(modifier = Modifier.fillMaxWidth()) {
        Text("夏夏 · 界面与动效", style = MaterialTheme.typography.titleSmall)
        Text(
            listOfNotNull(
                saved.skin.title, saved.kit.title,
                saved.overrides.size.takeIf { it > 0 }?.let { "单独搭配 $it 项" },
                "减少动态效果".takeIf { saved.reduced }
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(Space.Md))
        CampusPrimaryButton(
            if (reading) "正在读取搭配…" else "自由搭配",
            openStudio,
            Modifier.fillMaxWidth().testTag("xiaxia_open"),
            enabled = enabled && !reading && editor == null
        )
        if (retryPreferences != null) {
            TextButton(onClick = retryPreferences) { Text("档案偏好读取失败，点此重试") }
        } else entryError?.let { message ->
            Text(
                message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }
    val edit = editor ?: return
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val close = { if (!saving && editor === edit) editor = null }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        XiaxiaStudio(edit.saved, saving, error, close) { draft ->
            if (!saving && editor === edit) {
                saving = true
                error = false
                scope.launch {
                    try {
                        edit.apply(draft)
                        currentCoroutineContext().ensureActive()
                        editor = null
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: XiaxiaEditExpiredException) {
                        editor = null
                        entryError = "档案已变更，原草稿已失效，请重新打开自由搭配。"
                    } catch (_: Exception) {
                        error = true
                    } finally {
                        saving = false
                    }
                }
            }
        }
    }
}

@Composable
internal fun XiaxiaStudio(
    saved: XiaxiaMix, saving: Boolean, error: Boolean, onClose: () -> Unit, onApply: (XiaxiaMix) -> Unit
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.safeDrawingPadding().imePadding().padding(horizontal = Space.Xl)) {
            StudioContent(saved, saving, error, onClose, onApply, maxHeight.value)
        }
    }
}

@Composable
private fun StudioContent(
    saved: XiaxiaMix, saving: Boolean, error: Boolean, onClose: () -> Unit,
    onApply: (XiaxiaMix) -> Unit, availableHeight: Float
) {
    // 宿主重建后不能让旧草稿经保存状态恢复到新令牌上。
    var encoded by remember { mutableStateOf(saved.encode()) }
    val draft = remember(encoded) { XiaxiaMix.decode(encoded) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var slot by rememberSaveable { mutableStateOf(MotionSlot.BUTTON) }
    var search by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val samples = rememberSaveableStateHolder()
    val sampleSlot = slot.takeIf { page == 2 }
    val active = sampleSlot?.let { draft.effect(it) }
    val large = LocalDensity.current.fontScale > 1.35f
    val tight = availableHeight < if (large) 460f else 320f
    fun scrollSample(target: MotionSlot?, fx: XiaxiaEffect?): Boolean {
        // 试输入时保持同一列表项，避免键盘弹出改变布局后丢失焦点。
        val tall = fx?.upstreamInteractive == false || target == MotionSlot.REFRESH || target == MotionSlot.LIKE ||
            target == MotionSlot.CLOCK || target == MotionSlot.CARD || fx?.id == "25-tool-spline"
        return large || target == MotionSlot.INPUT || availableHeight < if (tall) 700f else 560f
    }
    val compact = scrollSample(sampleSlot, active)
    // 同类分镜也有各自的时间线。刷新次数、玻璃环视角只跟随本次编辑中的对应样式。
    val sampleKey = when (sampleSlot) {
        MotionSlot.COUNT, MotionSlot.LIKE, MotionSlot.SLIDER, MotionSlot.REFRESH, MotionSlot.LOADING ->
            "${sampleSlot.name}/${active?.id}"
        else -> active?.takeUnless { it.upstreamInteractive }?.id ?: sampleSlot?.name ?: "overview"
    }
    val sample: @Composable () -> Unit = {
        samples.SaveableStateProvider(sampleKey) { StudioSample(draft, sampleSlot) }
    }
    val choices = remember(slot, search) {
        val query = search.trim()
        if (query.isBlank()) XiaxiaCatalog.bySlot.getValue(slot)
        else XiaxiaCatalog.all.filter {
            it.title.contains(query, true) || it.id.contains(query, true) ||
                it.slot.title.contains(query) || "第${it.issue}期" == query
        }
    }
    fun top() {
        focus.clearFocus()
        scope.launch { list.scrollToItem(0) }
    }
    // 保存时仅冻结编辑。语义动作也必须先过检查，不能先换分类、清焦点或滚动。
    val editable by rememberUpdatedState(!saving)
    fun change(mix: XiaxiaMix, afterChange: () -> Unit = {}) {
        if (!editable) return
        encoded = mix.encode()
        afterChange()
    }
    fun choose(item: XiaxiaEffect) {
        change(draft.copy(overrides = draft.overrides + (item.slot to item.id))) {
            slot = item.slot
            if (compact || scrollSample(slot, item)) top()
            else focus.clearFocus()
        }
    }
    val header: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("自由搭配", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onClose, enabled = !saving) { Text("取消") }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.Sm)) {
            listOf("界面风格", "动效套系", "单项搭配").forEachIndexed { index, name ->
                XPeachFilterPill(name, page == index, {
                    page = index
                    top()
                }, Modifier.testTag("xiaxia_page_$index"))
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        if (!tight) header()
        if (!compact) sample()
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().testTag("xiaxia_choices"),
            state = list, contentPadding = PaddingValues(vertical = Space.Md),
            verticalArrangement = Arrangement.spacedBy(Space.Md)
        ) {
            if (tight) item(key = "heading") { Column { header() } }
            if (compact) item(key = "sample") { sample() }
            when (page) {
                0 -> {
                    item {
                        StudioToggle("沿用原配色", draft.keepPalette, editable) { change(draft.copy(keepPalette = it)) }
                        Hint("保留原有壁纸。关闭沿用后，夏夏风格会使用自己的配色。")
                    }
                    items(XiaxiaSkin.entries, key = { it.name }) { skin ->
                        Option(skin.title, skin.description, draft.skin == skin, "skin_${skin.name}", editable, {
                            change(draft.copy(skin = skin)) { if (compact) top() }
                        }) {
                            XiaxiaSampleTheme(draft.copy(skin = skin, keepPalette = false)) {
                                Box(Modifier.size(SizeTokens.Size32).background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium))
                            }
                        }
                    }
                }
                1 -> {
                    item {
                        StudioToggle("减少动态效果", draft.reduced, editable) { change(draft.copy(reduced = it)) }
                        Hint("跟随系统的移除动画设置。切换套系会保留单独搭配的控件。")
                        if (draft.overrides.isNotEmpty()) {
                            TextButton({ change(draft.copy(overrides = emptyMap())) }, enabled = editable) {
                                Text("让 ${draft.overrides.size} 项单独搭配重新跟随套系")
                            }
                        }
                    }
                    items(MotionKit.entries, key = { it.name }) { kit ->
                        val detail = if (kit == MotionKit.ORIGINAL) "使用校园原有反馈"
                        else listOf(MotionSlot.BUTTON, MotionSlot.NAV, MotionSlot.LOADING).joinToString(" · ") {
                            draft.copy(kit = kit, overrides = emptyMap()).effect(it)!!.title
                        }
                        Option(kit.title, detail, draft.kit == kit, "kit_${kit.name}", editable, {
                            change(draft.copy(kit = kit)) { if (compact) top() }
                        })
                    }
                }
                else -> {
                    item(key = "search") {
                        OutlinedTextField(
                            value = search, onValueChange = { search = it }, singleLine = true,
                            label = { Text("搜索全部动效、控件或期数") },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                            modifier = Modifier.fillMaxWidth().testTag("xiaxia_search").xiaxiaSearchInput(search),
                            trailingIcon = if (search.isBlank()) null else {
                                { TextButton({ search = "" }) { Text("清空") } }
                            }
                        )
                        Spacer(Modifier.height(Space.Md))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.Sm)) {
                            MotionSlot.entries.forEach { target ->
                                XPeachFilterPill(target.title, slot == target, {
                                    slot = target
                                    search = ""
                                    top()
                                }, Modifier.testTag("slot_${target.name}"))
                            }
                        }
                        Hint(if (search.isBlank()) "${slot.title} · ${choices.size} 个可选动效" else "全部控件 · 找到 ${choices.size} 项")
                    }
                    if (search.isBlank()) {
                        item {
                            Option("跟随套系", draft.kit.title, slot !in draft.overrides, "inherit", editable, {
                                change(draft.copy(overrides = draft.overrides - slot))
                            })
                        }
                        item {
                            Option("使用原有动效", "只对${slot.title}生效", draft.overrides[slot] == XiaxiaMix.ORIGINAL, "original", editable, {
                                change(draft.copy(overrides = draft.overrides + (slot to XiaxiaMix.ORIGINAL)))
                            })
                        }
                    }
                    items(choices, key = { it.id }) { fx ->
                        val kind = if (fx.upstreamInteractive) "交互改编" else "分镜改编"
                        Option(fx.title, "${fx.slot.title} · 第${fx.issue}期 · $kind",
                            draft.overrides[fx.slot] == fx.id, fx.id, editable, { choose(fx) })
                    }
                    if (choices.isEmpty()) item { Hint("没有找到匹配项，可试试“弹跳”或“第37期”。") }
                }
            }
            item { Hint("夏夏的AI灵感 · 38 期公开作品与墨晶界面。按校园控件原生改编，未引入音频和网页。") }
        }
        if (error) Text("保存失败，搭配仍保留在此处，请重试。", color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        Row(Modifier.fillMaxWidth().padding(vertical = Space.Sm), verticalAlignment = Alignment.CenterVertically) {
            TextButton({
                change(XiaxiaMix()) {
                    search = ""
                    top()
                }
            }, enabled = editable, modifier = Modifier.weight(1f)) { Text("恢复原有") }
            CampusPrimaryButton(
                if (saving) "保存中" else "应用搭配", { onApply(draft) },
                Modifier.weight(1.4f).testTag("xiaxia_apply"), enabled = !saving
            )
        }
    }
}

@Composable
private fun StudioToggle(title: String, checked: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    XPeachSwitchRow(title = title, checked = checked, enabled = enabled, onCheckedChange = change)
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = Space.Xs))
}

@Composable
private fun Option(
    name: String, detail: String, selected: Boolean, tag: String, enabled: Boolean, choose: () -> Unit,
    swatch: @Composable (() -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(RadiusTokens.Control))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
            .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
            .testTag("xiaxia_$tag").selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = choose)
            .padding(horizontal = Space.Lg, vertical = Space.Md),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Lg)
    ) {
        swatch?.invoke()
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Hint(detail)
        }
        RadioButton(selected, null, enabled = enabled)
    }
}

@Composable
internal fun StudioSample(mix: XiaxiaMix, slot: MotionSlot?) {
    var count by rememberSaveable { mutableIntStateOf(0) }
    var position by rememberSaveable { mutableFloatStateOf(.58f) }
    var query by rememberSaveable { mutableStateOf("") }
    var card by rememberSaveable { mutableStateOf<String?>(null) }
    val checked = count % 2 == 1
    val current = slot?.let { mix.effect(it) }
    XiaxiaSampleTheme(mix) {
        Column(Modifier.fillMaxWidth().padding(vertical = Space.Md)
            .background(MaterialTheme.colorScheme.background, MaterialTheme.shapes.medium).padding(Space.Md)) {
            val summary = if (slot == null) "${mix.skin.title} · ${mix.kit.title}" else "${slot.title} · ${current?.title ?: "原有动效"}"
            Text(if (XPeachTheme.reducedMotion) "$summary · 已减少动态效果" else summary,
                style = MaterialTheme.typography.labelMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Spacer(Modifier.height(Space.Md))
            if (current != null && !current.upstreamInteractive) {
                StoryboardSample(current)
            }
            val showDeck = slot == MotionSlot.CARD && (
                current?.issue == 23 || mix.skin == XiaxiaSkin.INK ||
                    (mix.kit == MotionKit.INK && slot !in mix.overrides)
                )
            val tapCard = (slot == MotionSlot.CARD && !showDeck) ||
                slot == MotionSlot.BANNER || slot == null || slot == MotionSlot.BUTTON
            XPeachCard(modifier = Modifier.fillMaxWidth(), onClick = if (tapCard) ({ count++ }) else null) {
                when (slot) {
                    MotionSlot.CARD -> if (showDeck) {
                        XiaxiaDeck(listOf("课表", "待办", "天气", "快递"), { it }, card) { card = it }
                    } else {
                        Text(if (checked) "下午 · 图书馆复习" else "上午 · 高等数学", style = MaterialTheme.typography.titleMedium)
                        Hint("点按卡片切换示例")
                    }
                    MotionSlot.INPUT -> {
                        val focus = LocalFocusManager.current
                        XPeachSearchField(query, { query = it }, "试着输入课程名",
                            Modifier.testTag("xiaxia_input"), onSearch = { focus.clearFocus() })
                    }
                    MotionSlot.NAV -> XPeachSegmentedTabs(listOf("今日", "课表", "学业"), count % 3, { count = it })
                    MotionSlot.SLIDER, MotionSlot.PROGRESS -> {
                        if (current != null && current.id in listOf("33-slider-range", "18-mono-slider")) {
                            XiaxiaRangeSample(current)
                        } else {
                            SliderSample(current, position) { position = it }
                        }
                    }
                    MotionSlot.LOADING -> if (current?.id == "25-tool-spline") {
                        GlassRingSample()
                        Hint("拖动旋转，双指缩放，点按切换材质")
                    } else {
                        val icon = Modifier.size(SizeTokens.Size32).align(Alignment.CenterHorizontally)
                        XiaxiaLoader(icon, MaterialTheme.colorScheme.primary) {
                            if (XPeachTheme.reducedMotion) CircularProgressIndicator({ .72f }, icon)
                            else CircularProgressIndicator(icon)
                        }
                    }
                    MotionSlot.BANNER -> XPeachFeedbackBanner(if (checked) "已加入日程" else "点按试用通知")
                    MotionSlot.REFRESH -> RefreshSample(current)
                    MotionSlot.COUNT -> CounterSample(current)
                    MotionSlot.CLOCK -> ClockSample()
                    MotionSlot.LIKE -> XiaxiaReactionSample(current)
                    else -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (checked) "已加入复习计划" else "今天的复习计划",
                                Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            XPeachSwitch(
                                checked = checked,
                                onCheckedChange = { joined -> count = if (joined) 1 else 0 },
                                modifier = Modifier.semantics {
                                    contentDescription = "试用复习计划"
                                    stateDescription = if (checked) "已加入" else "未加入"
                                }
                            )
                        }
                        CampusPrimaryButton(if (checked) "移除计划" else "加入计划", { count++ },
                            Modifier.fillMaxWidth().testTag("xiaxia_try"))
                    }
                }
            }
        }
    }
}


@Composable
private fun RefreshSample(effect: XiaxiaEffect?) {
    var refreshes by rememberSaveable(effect?.id) { mutableIntStateOf(0) }
    var busy by remember(effect) { mutableStateOf(false) }
    var result by remember(effect) { mutableStateOf<XiaxiaRefreshResult?>(null) }
    val refresh = { busy = true }
    LaunchedEffect(effect, busy) {
        if (busy) {
            kotlinx.coroutines.delay(1050)
            refreshes++
            result = XiaxiaRefreshResult(true)
            busy = false
        }
    }
    Box(Modifier.fillMaxWidth().height(SizeTokens.RefreshPreviewHeight).testTag("xiaxia_pull")) {
        XiaxiaRefreshColumn(busy, refresh, Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            Arrangement.Center, result) {
            Text(if (effect == null) "点按试用刷新" else "下拉后松手试用刷新",
                style = MaterialTheme.typography.bodyMedium)
            TextButton(refresh, enabled = !busy, modifier = Modifier.testTag("xiaxia_refresh")) {
                Text(if (busy) "正在刷新示例" else "试用刷新 · $refreshes")
            }
        }
    }
}
