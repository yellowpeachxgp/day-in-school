package cn.edu.haut.campus.feature.settings.schoolcenter

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.InstalledSchoolDirectory
import cn.edu.haut.campus.core.database.SchoolDirectorySnapshot
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.packages.catalog.ReviewedSchool
import cn.edu.haut.campus.core.packages.catalog.SchoolProfileArchive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private object LocalSchoolDocument : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}

/** 文件选择器与预览属于当前会话，不随目录列表行的滚动销毁。 */
@Composable
internal fun rememberSchoolPackageControls(
    sessions: AccountSessionCoordinator,
    active: ActiveSession,
    snapshot: SchoolDirectorySnapshot
): @Composable () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var review by remember { mutableStateOf<ReviewedSchool?>(null) }
    var feedback by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var requestedBy by remember { mutableStateOf<ActiveSession?>(null) }
    fun submit(action: suspend () -> String) {
        if (busy || sessions.currentSnapshot() !== active) return
        busy = true
        feedback = ""
        scope.launch {
            try {
                feedback = action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                review = null
                feedback = "未能应用学校包，请核对文件、发布者、版本及当前身份。已有课表不会被覆盖。"
            } finally {
                busy = false
            }
        }
    }
    val choose = rememberLauncherForActivityResult(LocalSchoolDocument) { uri ->
        val owner = requestedBy
        requestedBy = null
        if (uri != null && owner === active) submit {
            val bytes = withContext(Dispatchers.IO) {
                checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                    val buffer = ByteArray(SchoolProfileArchive.MAX_BYTES + 1)
                    var size = 0
                    while (size < buffer.size) {
                        val count = input.read(buffer, size, buffer.size - size)
                        if (count < 0) break
                        check(count > 0)
                        size += count
                    }
                    require(size in 1..SchoolProfileArchive.MAX_BYTES)
                    buffer.copyOf(size)
                }
            }
            review = InstalledSchoolDirectory.preview(bytes)
            "签名与文件摘要已核对。学校资料尚未核验。"
        }
    }
    return {
        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                CampusTextButton(
                    label = if (expanded) "收起学校包" else "管理离线学校包",
                    onClick = { expanded = !expanded }
                )
                if (expanded) {
                    Text("学校目录供本机各身份使用。只导入学校资料，不登录、不开放在线服务，也不修改个人课表。")
                    snapshot.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (snapshot.available) {
                        CampusTextButton(
                            label = "选择签名学校包",
                            enabled = !busy,
                            onClick = {
                                requestedBy = active
                                review = null
                                feedback = ""
                                choose.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                            }
                        )
                    } else if (snapshot.error == null) {
                        Text("当前版本没有已配置的学校包发布者。仍可创建自定义离线身份。")
                    }
                    if (busy) Text("正在核对学校包…")
                    if (feedback.isNotBlank()) Text(feedback)
                    review?.let { checked ->
                        val candidate = checked.candidate
                        Text(candidate.school.displayName + " · " + candidate.version.value)
                        Text("发布者 " + candidate.publisher + " · 学校编号 " + candidate.school.id.value)
                        Text(candidate.school.campuses.joinToString("、") { it.name } + " · 未核验 · 不请求网络权限")
                        CampusPrimaryButton(
                            label = "确认安装学校包", enabled = !busy,
                            onClick = {
                                submit {
                                    InstalledSchoolDirectory.confirm(sessions, active, checked)
                                    review = null
                                    "学校包已保存。已启用的学校可在下方搜索，暂停的学校需手动启用。"
                                }
                            }
                        )
                        CampusTextButton("取消安装", onClick = { review = null; feedback = "" }, enabled = !busy)
                    }
                    snapshot.installed.forEach { item ->
                        Text(item.current.school.displayName + " · " + item.current.version.value +
                            if (item.enabled) " · 已启用 · 未核验" else " · 已停用")
                        CampusTextButton(
                            if (item.enabled) "停用学校包" else "启用学校包",
                            enabled = !busy && review == null,
                            onClick = {
                                submit {
                                    InstalledSchoolDirectory.setEnabled(sessions, active, item, !item.enabled)
                                    if (item.enabled) "已停用，已有离线身份仍可使用。" else "已恢复学校目录资料。"
                                }
                            }
                        )
                        item.previous?.let { previous ->
                            CampusTextButton(
                                "回退到 " + previous.version.value,
                                enabled = !busy && review == null,
                                onClick = {
                                    submit {
                                        InstalledSchoolDirectory.rollback(sessions, active, item)
                                        "学校说明和示意图已回退，个人数据未更改。"
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
