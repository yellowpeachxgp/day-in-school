package cn.edu.haut.campus.feature.map.simulation

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaSlider as Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.TypographyTokens
import cn.edu.haut.campus.core.location.GisCampusVectorDataset
import cn.edu.haut.campus.core.model.Building
import java.time.Instant
import java.time.ZoneId

private fun Projected.offset() = Offset(x, y)

private fun DrawScope.paintSolid(faces: List<List<Projected>>, tint: Color) {
    faces.forEachIndexed { index, face ->
        val polygon = Path().apply {
            moveTo(face.first().x, face.first().y)
            for (v in face.drop(1)) lineTo(v.x, v.y)
            close()
        }
        drawPath(polygon, tint)
        if (index == faces.lastIndex) drawPath(polygon, ColorTokens.PureWhite.copy(alpha = 0.36f))
        else drawPath(polygon, ColorTokens.ElevationShadowInk.copy(alpha = (index % 3) * 0.13f))
    }
}

@Composable
internal fun DistrictScene(
    day: SimulatedDay,
    cursor: Float,
    scenario: WalkScenario,
    directory: DistrictDirectory,
    buildings: List<Building>,
    guide: Rehearsal?,
    guiding: Boolean,
    dataset: GisCampusVectorDataset?,
) {
    var yaw by remember { mutableStateOf(-12f) }
    var tilt by remember { mutableStateOf(44f) }
    var zoom by remember { mutableStateOf(1f) }
    var focus by remember { mutableStateOf<String?>(null) }
    val points = TeachingDistrict.points
    val selected = focus?.let(points::get)
    val focusId = TeachingDistrict.entrances.entries.singleOrNull { it.value == focus }?.key
    val shells = remember(dataset) { districtShells(dataset) }
    val selectedShell = shells.singleOrNull { it.building != null && it.building == focusId }
    var cut by remember(selectedShell) { mutableStateOf<Int?>(null) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val camera = remember(viewport, yaw, tilt, zoom, selected) {
        DistrictCamera(viewport.width.toFloat(), viewport.height.toFloat(), yaw, tilt, zoom, selected)
    }
    // 游标前进仅移动行人标记，不在每次播放更新时重新构造楼体。
    val solids = remember(camera, shells, selectedShell, cut) {
        shells.map { shell ->
            shell to camera.shellFaces(shell, if (shell === selectedShell) cut else null)
        }.sortedByDescending { (_, faces) -> faces.last().map { it.depth }.average() }
    }
    val highlight = MaterialTheme.colorScheme.primary
    val building = MaterialTheme.colorScheme.secondary
    val surface = MaterialTheme.colorScheme.surfaceVariant
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val detour = MaterialTheme.colorScheme.error
    val accent = MaterialTheme.colorScheme.tertiary
    val label = remember(ink) { Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink.toArgb(); textAlign = Paint.Align.CENTER } }
    val active = if (guiding) null else day.stops.firstOrNull {
        cursor >= it.startMinute && cursor < it.endOrFallback
    }
    val paths = if (guiding) guide?.legs.orEmpty() else day.transfers.mapNotNull { it.path }
    val traveller = if (guiding) null else day.traveller(cursor)
    val current = when {
        guiding -> if (guide == null) "请先核对引导路线的起点和终点" else "引导路线 · 共 ${guide.metres} 米"
        active != null -> active.title + " · " + (active.building?.districtEntry()?.let { points.getValue(it).name } ?: "没有片区定位")
        traveller != null -> "按情景步速沿路网转场"
        else -> "随主课表时间轴查看课程和转场"
    }
    Column {
        Text("莲花街南部 · 三维示意", style = MaterialTheme.typography.titleMedium)
        Text("立柱代表入口，不表示建筑大小或层数。彩线为模拟路线，红线为手选封路。")
        if (shells.isEmpty()) {
            Text("当前没有可用楼宇外环，仅展示路网与入口标记。")
        } else {
            val loaded = dataset?.fetchedAtMillis?.takeIf { it > 0 }?.let {
                Instant.ofEpochMilli(it).atZone(ZoneId.of("Asia/Shanghai")).toLocalDate().toString()
            } ?: "未知"
            Text("地图已有外环共 ${shells.size} 处，加载日期 $loaded。楼体高度仅作示意，资料更新及楼层开放情况未知。")
        }
        Text(current)
        Canvas(
            Modifier.fillMaxWidth().height(SizeTokens.DistrictSceneHeight).clipToBounds().testTag("district_scene")
                .semantics { contentDescription = "三维片区，$current。入口和路线也可在图下方查看。" }
                .onSizeChanged { viewport = it }
                .pointerInput(camera) {
                    detectTapGestures { tap ->
                        val nearest = guideOrigins.map { key ->
                            val projected = camera.project(camera.ground(points.getValue(key)).copy(z = 34.0))
                            key to (projected.offset() - tap).getDistance()
                        }.minByOrNull { it.second }
                        if (nearest != null && nearest.second < SizeTokens.DistrictHitRadius.toPx()) focus = nearest.first
                    }
                }
        ) {
            fun xy(point: Junction) = camera.project(camera.ground(point)).offset()
            drawRect(surface)
            for ((shell, faces) in solids) {
                paintSolid(faces, if (shell === selectedShell) accent else building.copy(alpha = 0.44f))
            }
            for (street in TeachingDistrict.streets) {
                val a = xy(points.getValue(street.a))
                val b = xy(points.getValue(street.b))
                drawLine(if (street.name == scenario.closedRoad) detour else ink.copy(alpha = 0.22f),
                    a, b, SizeTokens.MapTrailWidth.toPx(), StrokeCap.Round)
            }
            for (path in paths) path.points.zipWithNext { a, b ->
                drawLine(highlight, xy(a), xy(b), SizeTokens.MapRouteWidth.toPx(), StrokeCap.Round)
            }
            val activeDoor = active?.building?.districtEntry()
            val visible = guideOrigins.sortedByDescending { camera.project(camera.ground(points.getValue(it))).depth }
            for (id in visible) {
                val tint = when (id) {
                    scenario.closedEntry -> detour
                    activeDoor, focus -> accent
                    else -> building
                }
                paintSolid(camera.marker(points.getValue(id), id == focus || id == activeDoor), tint)
            }
            label.textSize = TypographyTokens.LabelMediumSize.toPx()
            guideOrigins.forEachIndexed { i, key ->
                val p = camera.project(camera.ground(points.getValue(key)).copy(z = if (key == focus || key == activeDoor) 106.0 else 68.0))
                drawContext.canvas.nativeCanvas.drawText((i + 1).toString(), p.x, p.y, label)
            }
            traveller?.let {
                drawCircle(surface, SizeTokens.MapMarkerOuterRadius.toPx(), xy(it))
                drawCircle(highlight, SizeTokens.MapMarkerInnerRadius.toPx(), xy(it))
            }
        }
        Text("转向 ${yaw.toInt()}°")
        Slider(value = yaw, onValueChange = { yaw = it }, valueRange = -180f..180f,
            modifier = Modifier.semantics { contentDescription = "旋转片区" })
        Text("俯角 ${tilt.toInt()}°")
        Slider(value = tilt, onValueChange = { tilt = it }, valueRange = 20f..78f,
            modifier = Modifier.semantics { contentDescription = "调整俯角" })
        Text("缩放 ${(zoom * 100).toInt()}%")
        Slider(value = zoom, onValueChange = { zoom = it }, valueRange = 1f..3f,
            modifier = Modifier.semantics { contentDescription = "缩放片区" })
        SimulationChoices {
            Option("全景", focus == null) { focus = null; zoom = 1f }
            guideOrigins.forEachIndexed { index, id ->
                Option("${index + 1} · ${points.getValue(id).name}", focus == id) { focus = id }
            }
        }
        selected?.let { point ->
            val id = focusId
            val record = buildings.singleOrNull { it.id == id && it.districtEntry() == point.id }
            Text(point.name + if (scenario.closedEntry == point.id) " · 模拟关闭" else " · 开放情况未知")
            selectedShell?.levels?.let { levels ->
                Text("按地图楼层索引查看楼体切面，室内通行请另查楼层图。")
                SimulationChoices {
                    Option("完整轮廓", cut == null) { cut = null }
                    levels.forEach { level -> Option("${level + 1} 层", cut == level) { cut = level } }
                }
            }
            if (record != null) {
                Text("${record.name} · 目录记录日期 ${record.verifiedAt}")
                val levels = remember(record) { directory.levels(record.id) }
                val facilities = remember(record) { directory.facilities(record.id) }
                Text("楼层线索（部分由房间号推断） " + levels.joinToString("、").ifBlank { "暂无" })
                Text("收录设施 " + facilities.joinToString("、").ifBlank { "暂无" })
            }
            Text("相邻道路 " + TeachingDistrict.streets.filter { it.a == point.id || it.b == point.id }
                .map { it.name }.distinct().joinToString("、"))
        }
    }
}
