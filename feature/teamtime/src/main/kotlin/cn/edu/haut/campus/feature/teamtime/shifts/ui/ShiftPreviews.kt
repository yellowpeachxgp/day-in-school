package cn.edu.haut.campus.feature.teamtime.shifts.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.teamtime.shifts.ShiftPreviewFixtures
import cn.edu.haut.campus.feature.teamtime.shifts.ShiftState

@Composable
private fun Sample(state: ShiftState, scale: Float = 1f, dark: Boolean = false) {
    CampusPreviewHarness(reduceMotion = true, fontScale = scale, darkTheme = dark) {
        ShiftScreen(
            "示例服务社", state, ShiftPreviewFixtures.during,
            back = {}, login = {}, load = {}, submit = { _, _ -> }, retry = {}, exportError = false, export = {},
        )
    }
}

@Preview(name = "成员报名与冲突")
@Composable
private fun MemberWeek() = Sample(ShiftPreviewFixtures.content)

@Preview(name = "部长手动核对")
@Composable
private fun LeaderWeek() = with(ShiftPreviewFixtures) {
    Sample(ShiftState(monday, board(leader)), dark = true)
}

@Preview(name = "管理员首次发布")
@Composable
private fun ManagerWeek() = with(ShiftPreviewFixtures) {
    Sample(ShiftState(monday, board(manager).copy(week = null)))
}

@Preview(name = "提交结果未确定")
@Composable
private fun UncertainWeek() = Sample(ShiftPreviewFixtures.uncertain, scale = 2f)
