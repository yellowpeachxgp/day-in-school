package cn.edu.haut.campus.feature.settings.root.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaButton as Button
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaOutlinedButton as OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.academic.GitHubReleaseUpdater
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachSwitch
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedVisibility
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.NetworkProxyConfig
import cn.edu.haut.campus.core.model.PresetLocalProxyClient
import cn.edu.haut.campus.core.model.PresetMirrorNode
import cn.edu.haut.campus.core.model.ProxyMode
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.root.data.ui.isSecondaryLargeFontScale
import cn.edu.haut.campus.feature.settings.root.data.ui.toSecondaryCampusViewState
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NetworkProxyAndCloudConfigSection(
    proxyConfig: NetworkProxyConfig,
    onSaveProxyConfig: (NetworkProxyConfig) -> Unit,
    onResetProxyConfig: () -> Unit,
    matrix: SettingsUiMatrix = SettingsUiMatrix.Content
) {
    val scope = rememberCoroutineScope()
    val largeFont = isSecondaryLargeFontScale()
    var customPrefixInput by remember(proxyConfig.customReverseProxyPrefix) {
        mutableStateOf(proxyConfig.customReverseProxyPrefix)
    }
    var hostInput by remember(proxyConfig.proxyHost) {
        mutableStateOf(proxyConfig.proxyHost)
    }
    var portInput by remember(proxyConfig.proxyPort) {
        mutableStateOf(proxyConfig.proxyPort.toString())
    }
    var cloudEndpointInput by remember(proxyConfig.customCloudApiBaseUrl) {
        mutableStateOf(proxyConfig.customCloudApiBaseUrl)
    }
    var expandCloudEndpoint by remember { mutableStateOf(false) }
    var isTestingConnectivity by remember { mutableStateOf(false) }
    var connectivityMessage by remember { mutableStateOf<String?>(null) }
    var connectivityOk by remember { mutableStateOf<Boolean?>(null) }

    val testingTemplate = stringResource(R.string.settings_sec_network_testing_detail, proxyConfig.statusSummaryLabel())
    val viewState = matrix.toSecondaryCampusViewState(
        loadingTitle = stringResource(R.string.settings_sec_network_loading_title),
        offlineDescription = stringResource(R.string.settings_sec_network_offline_desc),
        offlineHasCachedContent = true
    )

    CampusStateContainer(
        state = viewState,
        compact = true,
        overlayContentOnPartialAndStale = true,
        overlayContentOnOffline = true
    ) {
        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            if (largeFont) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Text(
                        text = stringResource(R.string.settings_sec_network_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = stringResource(R.string.settings_sec_network_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    XPeachStatusDotText(
                        text = proxyConfig.statusSummaryLabel(),
                        dotColor = XPeachTheme.readablePrimary
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = SpacingTokens.Md),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_sec_network_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = stringResource(R.string.settings_sec_network_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    XPeachStatusDotText(
                        text = proxyConfig.statusSummaryLabel(),
                        dotColor = XPeachTheme.readablePrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Regular))

            Text(
                text = stringResource(R.string.settings_sec_network_proxy_type),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(SpacingTokens.Sm))
            if (largeFont) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    for (mode in ProxyMode.entries) {
                        XPeachFilterPill(
                            label = mode.label,
                            selected = proxyConfig.mode == mode,
                            compact = false,
                            onClick = {
                                connectivityMessage = null
                                onSaveProxyConfig(proxyConfig.copy(mode = mode))
                            },
                            modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    for (mode in ProxyMode.entries) {
                        XPeachFilterPill(
                            label = mode.label,
                            selected = proxyConfig.mode == mode,
                            compact = false,
                            onClick = {
                                connectivityMessage = null
                                onSaveProxyConfig(proxyConfig.copy(mode = mode))
                            },
                            modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(SpacingTokens.Xs))
            Text(
                text = proxyConfig.mode.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            XPeachInsetDivider(verticalPadding = SpacingTokens.Regular)

            when (proxyConfig.mode) {
                ProxyMode.PRESET_MIRROR -> {
                    Text(
                        text = stringResource(R.string.settings_sec_network_preset_mirrors),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(SpacingTokens.Sm))
                    val columns = if (largeFont) 1 else 2
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                        for (rowNodes in PresetMirrorNode.entries.chunked(columns)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                            ) {
                                for (node in rowNodes) {
                                    val isSelected = proxyConfig.presetMirrorKey == node.key
                                    val nodeShape = RoundedCornerShape(RadiusTokens.Control)
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                                            .clip(nodeShape)
                                            .background(
                                                if (isSelected) XPeachTheme.readablePrimary.copy(alpha = 0.14f)
                                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                            )
                                            .border(
                                                width = if (isSelected) BorderTokens.AccentRing else BorderTokens.Default,
                                                color = if (isSelected) XPeachTheme.readablePrimary else Color.Transparent,
                                                shape = nodeShape
                                            )
                                            .semantics(mergeDescendants = true) {
                                                selected = isSelected
                                            }
                                            .clickable(role = Role.RadioButton) {
                                                connectivityMessage = null
                                                onSaveProxyConfig(proxyConfig.copy(presetMirrorKey = node.key))
                                            }
                                            .padding(
                                                horizontal = SpacingTokens.Regular,
                                                vertical = SpacingTokens.Md
                                            ),
                                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                    ) {
                                        Text(
                                            text = node.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isSelected) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = node.prefixUrl.removePrefix("https://").trimEnd('/'),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                ProxyMode.CUSTOM_REVERSE_PROXY -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_sec_network_custom_prefix_title),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val prefixField: @Composable (Modifier) -> Unit = { fieldMod ->
                            OutlinedTextField(
                                value = customPrefixInput,
                                onValueChange = { customPrefixInput = it },
                                placeholder = { Text(stringResource(R.string.settings_sec_network_custom_prefix_label)) },
                                singleLine = true,
                                shape = RoundedCornerShape(RadiusTokens.Control),
                                modifier = fieldMod
                            )
                        }
                        val savePrefixBtn: @Composable (Modifier) -> Unit = { btnMod ->
                            Button(
                                onClick = {
                                    val normalized = NetworkProxyConfig.normalizePrefixUrl(customPrefixInput)
                                    customPrefixInput = normalized
                                    connectivityMessage = null
                                    onSaveProxyConfig(proxyConfig.copy(customReverseProxyPrefix = normalized))
                                },
                                shape = RoundedCornerShape(RadiusTokens.Control),
                                modifier = btnMod.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                            ) {
                                Text(stringResource(R.string.settings_sec_action_save), maxLines = 2)
                            }
                        }
                        if (largeFont) {
                            prefixField(Modifier.fillMaxWidth())
                            savePrefixBtn(Modifier.fillMaxWidth())
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                prefixField(Modifier.weight(1f))
                                savePrefixBtn(Modifier)
                            }
                        }
                    }
                }

                ProxyMode.HTTP_PROXY, ProxyMode.SOCKS_PROXY -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_sec_network_local_clients),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            for (preset in PresetLocalProxyClient.entries) {
                                val isCurrent = proxyConfig.mode == preset.mode &&
                                    proxyConfig.proxyHost == preset.host &&
                                    proxyConfig.proxyPort == preset.port
                                XPeachFilterPill(
                                    label = preset.label,
                                    selected = isCurrent,
                                    compact = false,
                                    onClick = {
                                        hostInput = preset.host
                                        portInput = preset.port.toString()
                                        connectivityMessage = null
                                        onSaveProxyConfig(
                                            proxyConfig.copy(
                                                mode = preset.mode,
                                                proxyHost = preset.host,
                                                proxyPort = preset.port
                                            )
                                        )
                                    },
                                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                                )
                            }
                        }

                        val hostField: @Composable (Modifier) -> Unit = { mod ->
                            OutlinedTextField(
                                value = hostInput,
                                onValueChange = { hostInput = it },
                                label = { Text(stringResource(R.string.settings_sec_network_host_label)) },
                                singleLine = true,
                                shape = RoundedCornerShape(RadiusTokens.Control),
                                modifier = mod
                            )
                        }
                        val portField: @Composable (Modifier) -> Unit = { mod ->
                            OutlinedTextField(
                                value = portInput,
                                onValueChange = { portInput = it.filter { ch -> ch.isDigit() } },
                                label = { Text(stringResource(R.string.settings_sec_network_port_label)) },
                                singleLine = true,
                                shape = RoundedCornerShape(RadiusTokens.Control),
                                modifier = mod
                            )
                        }
                        if (largeFont) {
                            hostField(Modifier.fillMaxWidth())
                            portField(Modifier.fillMaxWidth())
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                hostField(Modifier.weight(1.4f))
                                portField(Modifier.weight(0.9f))
                            }
                        }

                        Button(
                            onClick = {
                                val validPort = (portInput.toIntOrNull() ?: 7890).coerceIn(1, 65535)
                                val cleanHost = hostInput.trim().ifBlank { "127.0.0.1" }
                                hostInput = cleanHost
                                portInput = validPort.toString()
                                connectivityMessage = null
                                onSaveProxyConfig(
                                    proxyConfig.copy(
                                        proxyHost = cleanHost,
                                        proxyPort = validPort
                                    )
                                )
                            },
                            shape = RoundedCornerShape(RadiusTokens.Control),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                        ) {
                            Text(stringResource(R.string.settings_sec_network_apply_proxy), maxLines = 2)
                        }
                    }
                }

                ProxyMode.DIRECT -> {
                    Text(
                        text = stringResource(R.string.settings_sec_network_direct_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            XPeachInsetDivider(verticalPadding = SpacingTokens.Md)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = SpacingTokens.Md)
                ) {
                    Text(
                        text = stringResource(R.string.settings_sec_network_auto_fallback_title),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = stringResource(R.string.settings_sec_network_auto_fallback_desc),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                XPeachSwitch(
                    checked = proxyConfig.autoFallbackMirror,
                    onCheckedChange = { enabled ->
                        onSaveProxyConfig(proxyConfig.copy(autoFallbackMirror = enabled))
                    }
                )
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Sm))

            val cloudHeaderText: @Composable (Modifier) -> Unit = { mod ->
                Column(modifier = mod) {
                    Text(
                        text = stringResource(R.string.settings_sec_network_cloud_url_title),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = proxyConfig.customCloudApiBaseUrl,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            val cloudToggleBtn: @Composable () -> Unit = {
                XPeachFilterPill(
                    label = if (expandCloudEndpoint) {
                        stringResource(R.string.settings_sec_action_collapse)
                    } else {
                        stringResource(R.string.settings_sec_network_edit)
                    },
                    selected = expandCloudEndpoint,
                    compact = false,
                    onClick = { expandCloudEndpoint = !expandCloudEndpoint },
                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                )
            }
            if (largeFont) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    cloudHeaderText(Modifier.fillMaxWidth())
                    cloudToggleBtn()
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    cloudHeaderText(
                        Modifier
                            .weight(1f)
                            .padding(end = SpacingTokens.Md)
                    )
                    cloudToggleBtn()
                }
            }

            ReducedAnimatedVisibility(visible = expandCloudEndpoint) {
                val endpointField: @Composable (Modifier) -> Unit = { mod ->
                    OutlinedTextField(
                        value = cloudEndpointInput,
                        onValueChange = { cloudEndpointInput = it },
                        label = { Text(stringResource(R.string.settings_sec_network_host_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(RadiusTokens.Control),
                        modifier = mod
                    )
                }
                val saveEndpointBtn: @Composable (Modifier) -> Unit = { mod ->
                    Button(
                        onClick = {
                            val cleaned = cloudEndpointInput.trim().ifBlank {
                                NetworkProxyConfig.DEFAULT_CLOUD_API_BASE_URL
                            }
                            cloudEndpointInput = cleaned
                            onSaveProxyConfig(proxyConfig.copy(customCloudApiBaseUrl = cleaned))
                        },
                        shape = RoundedCornerShape(RadiusTokens.Control),
                        modifier = mod.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                    ) {
                        Text(stringResource(R.string.settings_sec_action_save), maxLines = 2)
                    }
                }
                if (largeFont) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = SpacingTokens.Md),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        endpointField(Modifier.fillMaxWidth())
                        saveEndpointBtn(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = SpacingTokens.Md),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        endpointField(Modifier.weight(1f))
                        saveEndpointBtn(Modifier)
                    }
                }
            }

            if (connectivityMessage != null) {
                XPeachInsetDivider(verticalPadding = SpacingTokens.Md)
                Text(
                    text = connectivityMessage.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (connectivityOk == true) {
                        XPeachTheme.readablePrimary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Regular))

            val testBtn: @Composable (Modifier) -> Unit = { mod ->
                OutlinedButton(
                    enabled = !isTestingConnectivity,
                    onClick = {
                        scope.launch {
                            isTestingConnectivity = true
                            connectivityMessage = testingTemplate
                            connectivityOk = true
                            val report = GitHubReleaseUpdater.testProxyConnectivity(proxyConfig)
                            isTestingConnectivity = false
                            connectivityOk = report.reachable
                            connectivityMessage = report.detailMessage
                        }
                    },
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    contentPadding = PaddingValues(
                        horizontal = SpacingTokens.Lg,
                        vertical = SpacingTokens.Md
                    ),
                    modifier = mod.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                ) {
                    Text(
                        text = if (isTestingConnectivity) {
                            stringResource(R.string.settings_sec_network_testing)
                        } else {
                            stringResource(R.string.settings_sec_network_test_connect)
                        }
                    )
                }
            }
            val resetBtn: @Composable (Modifier) -> Unit = { mod ->
                OutlinedButton(
                    onClick = {
                        connectivityMessage = null
                        onResetProxyConfig()
                    },
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    contentPadding = PaddingValues(
                        horizontal = SpacingTokens.Lg,
                        vertical = SpacingTokens.Md
                    ),
                    modifier = mod.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                ) {
                    Text(stringResource(R.string.settings_sec_action_reset_default))
                }
            }

            if (largeFont) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    testBtn(Modifier.fillMaxWidth())
                    resetBtn(Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    testBtn(Modifier.weight(1f))
                    resetBtn(Modifier)
                }
            }
        }
    }
}
