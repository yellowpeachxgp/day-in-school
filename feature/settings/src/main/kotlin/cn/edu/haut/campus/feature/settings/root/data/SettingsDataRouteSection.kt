package cn.edu.haut.campus.feature.settings.root.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaOutlinedButton as OutlinedButton
import cn.edu.haut.campus.feature.settings.contentpack.SettingsContentPackDestination
import cn.edu.haut.campus.feature.settings.root.backup.BackupCenterRouteSection
import cn.edu.haut.campus.feature.settings.root.data.state.SettingsDataUiAction
import cn.edu.haut.campus.feature.settings.root.data.ui.SettingsDataSectionContent
import cn.edu.haut.campus.feature.settings.state.showStatus

/** 设置「外观、隐私与数据」分区 Route。 */
@Composable
fun SettingsDataRouteSection(
    repository: CampusRepository,
    onBack: (() -> Unit)?,
    isHautCampus: Boolean,
    onFeedback: (String) -> Unit,
    onRefreshWidgets: () -> Unit,
    viewModelStoreOwner: ViewModelStoreOwner
) {
    val viewModel: SettingsDataViewModel = viewModel(
        viewModelStoreOwner = viewModelStoreOwner,
        key = "settings-data-" + repository.profileId + "-" + repository.sessionGeneration,
        factory = SettingsDataViewModel.factory(repository)
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val source = state.matrix
    if (viewModel.preferences.showStatus(source, "数据")) return
    // 偏好读取可能先于下一帧失效。写入时核对显示开关的那次读取，不能改用重试后的来源。
    val actions = remember(viewModel, source) {
        object : SettingsDataUiAction by viewModel {
            override suspend fun setGpaPrivacyShield(enabled: Boolean) {
                if (viewModel.preferences.accepts(source)) viewModel.setGpaPrivacyShield(enabled)
            }
        }
    }
    var showContentPacks by remember(repository, repository.sessionGeneration) { mutableStateOf(false) }
    if (showContentPacks) SettingsContentPackDestination(repository) { showContentPacks = false }
    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.CardInnerHorizontal)) {
        ContentPackSettingsEntry(onOpen = { showContentPacks = true })
        BackupCenterRouteSection(
            repository = repository,
            viewModelStoreOwner = viewModelStoreOwner
        )
        SettingsDataSectionContent(
            state = state,
            actions = actions,
            onBack = onBack,
            isHautCampus = isHautCampus,
            onFeedback = onFeedback,
            onRefreshWidgets = onRefreshWidgets
        )
    }
}

@Composable
internal fun ContentPackSettingsEntry(onOpen: () -> Unit) {
    OutlinedButton(onClick = onOpen, modifier = Modifier.fillMaxWidth()) { Text("内容包") }
}
