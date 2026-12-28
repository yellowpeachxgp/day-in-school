package cn.edu.haut.campus.feature.settings.contentpack

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaButton as Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaOutlinedButton as OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaTextButton as TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.database.ContentPackCatalogSnapshot
import cn.edu.haut.campus.core.database.InstalledContentPack
import cn.edu.haut.campus.core.database.InstalledContentPackContent
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateBanner
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.catalog.CatalogFailure
import cn.edu.haut.campus.core.packages.datapack.catalog.DataPackCatalogSummary
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.root.data.ui.isSecondaryLargeFontScale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ContentPackCatalogScreen(
    model: ContentPackCatalogSnapshot?,
    content: InstalledContentPackContent?,
    busy: Boolean,
    notice: CatalogFailure?,
    installsEnabled: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onNext: () -> Unit,
    onInstall: (DataPackCatalogSummary) -> Unit,
    onOpen: (InstalledContentPack) -> Unit,
    stateOverride: CampusViewState? = null
) {
    val largeFont = isSecondaryLargeFontScale()
    val error = notice ?: model?.failure
    val refreshLabel = stringResource(R.string.settings_sec_action_refresh)
    val retryLabel = stringResource(R.string.settings_sec_action_retry)

    Scaffold(
        containerColor = XPeachTheme.pageContainerBackground,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = XPeachTheme.pageContainerBackground
                ),
                title = {
                    Text(
                        text = if (content == null) {
                            stringResource(R.string.settings_sec_contentpack_title)
                        } else {
                            stringResource(R.string.settings_sec_contentpack_signed_title)
                        },
                        modifier = Modifier.semantics { heading() }
                    )
                },
                navigationIcon = {
                    TextButton(
                        onClick = onBack,
                        modifier = Modifier.defaultMinSize(
                            minWidth = TouchTargetTokens.MinTouchTarget,
                            minHeight = TouchTargetTokens.MinTouchTarget
                        )
                    ) {
                        Text(stringResource(R.string.settings_sec_nav_back))
                    }
                },
                actions = {
                    if (content == null) {
                        TextButton(
                            onClick = onRefresh,
                            enabled = !busy,
                            modifier = Modifier.defaultMinSize(
                                minWidth = TouchTargetTokens.MinTouchTarget,
                                minHeight = TouchTargetTokens.MinTouchTarget
                            )
                        ) {
                            Text(refreshLabel)
                        }
                    }
                }
            )
        }
    ) { insets ->
        val bodyModifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .padding(insets)
            .navigationBarsPadding()
            .imePadding()

        if (stateOverride != null) {
            CampusStateContainer(
                state = stateOverride,
                modifier = bodyModifier.padding(
                    horizontal = SpacingTokens.CardPadding,
                    vertical = SpacingTokens.SectionGap
                ),
                overlayContentOnPartialAndStale = true,
                overlayContentOnOffline = true
            ) {
                ContentPackCatalogBodyList(
                    model = model,
                    content = content,
                    busy = false,
                    errorBanner = null,
                    installsEnabled = installsEnabled,
                    largeFont = largeFont,
                    onNext = onNext,
                    onInstall = onInstall,
                    onOpen = onOpen,
                    modifier = Modifier.fillMaxSize()
                )
            }
            return@Scaffold
        }

        val fullPageState: CampusViewState? = resolveFullPageCatalogState(
            model = model,
            content = content,
            busy = busy,
            error = error,
            refreshLabel = refreshLabel,
            retryLabel = retryLabel,
            onRefresh = onRefresh
        )

        if (fullPageState != null) {
            Column(
                modifier = bodyModifier.padding(SpacingTokens.CardPadding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CampusStateView(state = fullPageState)
            }
            return@Scaffold
        }

        val bannerState: CampusViewState? = error?.toCatalogBannerViewState(
            retryLabel = retryLabel,
            onRefresh = onRefresh
        )

        ContentPackCatalogBodyList(
            model = model,
            content = content,
            busy = busy,
            errorBanner = bannerState,
            installsEnabled = installsEnabled,
            largeFont = largeFont,
            onNext = onNext,
            onInstall = onInstall,
            onOpen = onOpen,
            modifier = bodyModifier
        )
    }
}

@Composable
private fun resolveFullPageCatalogState(
    model: ContentPackCatalogSnapshot?,
    content: InstalledContentPackContent?,
    busy: Boolean,
    error: CatalogFailure?,
    refreshLabel: String,
    retryLabel: String,
    onRefresh: () -> Unit
): CampusViewState? {
    if (content != null) return null
    if (busy && model == null && error == null) {
        return CampusViewState.Loading(
            title = stringResource(R.string.settings_sec_contentpack_loading_title),
            description = stringResource(R.string.settings_sec_contentpack_loading_desc),
            progress = MotionTokens.ReducedMotionStaticLoadingProgress
        )
    }
    if (error == CatalogFailure.UNSUPPORTED && model?.installed.isNullOrEmpty()) {
        return CampusViewState.Unsupported(
            title = CatalogFailure.UNSUPPORTED.messageZh,
            description = stringResource(R.string.settings_sec_contentpack_unsupported_desc),
            capabilityState = CapabilityState.UNSUPPORTED,
            primaryAction = CampusStateAction(label = refreshLabel, onClick = onRefresh)
        )
    }
    if (error == CatalogFailure.AUTH_REQUIRED && model == null) {
        return CampusViewState.NeedsLogin(
            title = CatalogFailure.AUTH_REQUIRED.messageZh,
            description = stringResource(R.string.settings_sec_contentpack_auth_required_desc),
            primaryAction = CampusStateAction(label = refreshLabel, onClick = onRefresh)
        )
    }
    if (error == CatalogFailure.UNAVAILABLE && model == null) {
        return CampusViewState.Offline(
            title = CatalogFailure.UNAVAILABLE.messageZh,
            description = stringResource(R.string.settings_sec_contentpack_offline_desc),
            primaryAction = CampusStateAction(label = retryLabel, onClick = onRefresh)
        )
    }
    if (error != null && model == null) {
        val retryable = error != CatalogFailure.ACCESS_DENIED && error != CatalogFailure.UNTRUSTED_PUBLISHER
        return CampusViewState.Error(
            title = error.messageZh,
            retryable = retryable,
            primaryAction = if (retryable) CampusStateAction(label = retryLabel, onClick = onRefresh) else null
        )
    }
    return null
}

@Composable
private fun CatalogFailure.toCatalogBannerViewState(
    retryLabel: String,
    onRefresh: () -> Unit
): CampusViewState = when (this) {
    CatalogFailure.UNSUPPORTED -> CampusViewState.Unsupported(
        title = messageZh,
        description = stringResource(R.string.settings_sec_contentpack_unsupported_desc),
        capabilityState = CapabilityState.UNSUPPORTED
    )
    CatalogFailure.AUTH_REQUIRED -> CampusViewState.NeedsLogin(
        title = messageZh,
        description = stringResource(R.string.settings_sec_contentpack_auth_required_desc)
    )
    CatalogFailure.UNAVAILABLE -> CampusViewState.Offline(
        title = messageZh,
        description = stringResource(R.string.settings_sec_contentpack_offline_desc),
        hasCachedContent = true,
        primaryAction = CampusStateAction(label = retryLabel, onClick = onRefresh)
    )
    else -> CampusViewState.Error(
        title = messageZh,
        retryable = this != CatalogFailure.UNTRUSTED_PUBLISHER && this != CatalogFailure.ACCESS_DENIED
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContentPackCatalogBodyList(
    model: ContentPackCatalogSnapshot?,
    content: InstalledContentPackContent?,
    busy: Boolean,
    errorBanner: CampusViewState?,
    installsEnabled: Boolean,
    largeFont: Boolean,
    onNext: () -> Unit,
    onInstall: (DataPackCatalogSummary) -> Unit,
    onOpen: (InstalledContentPack) -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = XPeachTheme.reducedMotion
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(SpacingTokens.CardPadding),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        if (busy) {
            item {
                if (reducedMotion) {
                    LinearProgressIndicator(
                        progress = { MotionTokens.ReducedMotionStaticLoadingProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SizeTokens.ProgressTrackDefault)
                            .clip(CircleShape)
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SizeTokens.ProgressTrackDefault)
                            .clip(CircleShape)
                    )
                }
            }
        }
        if (errorBanner != null) {
            item { CampusStateBanner(state = errorBanner) }
        }

        if (content != null) {
            item {
                XPeachCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                        Text(
                            text = "${content.pack.packId}  ${content.pack.version}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.semantics { heading() }
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            ProvenanceBadge(
                                verificationLevel = content.provenance.trust,
                                staleness = if (content.stale) Staleness.STALE else Staleness.FRESH,
                                compact = true
                            )
                            Text(
                                text = verificationDetailLabel(content.provenance.trust),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                        }
                        Text(
                            text = stringResource(R.string.settings_sec_contentpack_review_by, content.pack.reviewBy),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (content.stale) {
                            Text(
                                text = stringResource(R.string.settings_sec_contentpack_stale_flag),
                                style = MaterialTheme.typography.labelMedium,
                                color = XPeachTheme.onWarnContainer
                            )
                        }
                        if (content.reviewDue) {
                            Text(
                                text = stringResource(R.string.settings_sec_contentpack_review_due_flag),
                                style = MaterialTheme.typography.labelMedium,
                                color = XPeachTheme.onWarnContainer
                            )
                        }
                    }
                }
            }
            items(content.pack.items, key = { it.id }) { entry ->
                XPeachCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                        Text(
                            text = entry.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        entry.summary?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            item {
                XPeachCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                        Text(
                            text = stringResource(R.string.settings_sec_contentpack_sources_section),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.semantics { heading() }
                        )
                        content.pack.sources.forEach {
                            Text(
                                text = "${it.title} · ${it.retrievedAt}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else if (model != null) {
            item {
                Text(
                    text = stringResource(R.string.settings_sec_contentpack_installed_section),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() }
                )
            }
            if (model.installed.isEmpty()) {
                item {
                    XPeachCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.settings_sec_contentpack_installed_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            items(model.installed, key = { "installed:" + it.packId }) { installed ->
                InstalledContentPackCard(
                    installed = installed,
                    busy = busy,
                    largeFont = largeFont,
                    onOpen = onOpen
                )
            }
            val directory = model.directory
            if (directory != null) {
                item {
                    Text(
                        text = stringResource(R.string.settings_sec_contentpack_cloud_section),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() }
                    )
                }
                if (!installsEnabled) {
                    item {
                        Text(
                            text = stringResource(R.string.settings_sec_contentpack_pubkey_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (directory.entries.isEmpty()) {
                    item {
                        XPeachCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = stringResource(R.string.settings_sec_contentpack_cloud_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                items(directory.entries, key = { "catalog:" + it.packId }) { entry ->
                    val installed = model.installed.firstOrNull { it.packId == entry.packId }
                    CatalogEntryCard(
                        entry = entry,
                        installed = installed,
                        busy = busy,
                        installsEnabled = installsEnabled,
                        largeFont = largeFont,
                        onInstall = onInstall
                    )
                }
                if (directory.nextCursor != null) {
                    item {
                        OutlinedButton(
                            onClick = onNext,
                            enabled = !busy,
                            shape = RoundedCornerShape(RadiusTokens.Control),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                        ) {
                            Text(stringResource(R.string.settings_sec_contentpack_load_more))
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(SpacingTokens.Xl)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstalledContentPackCard(
    installed: InstalledContentPack,
    busy: Boolean,
    largeFont: Boolean,
    onOpen: (InstalledContentPack) -> Unit
) {
    val retiredFlag = stringResource(R.string.settings_sec_contentpack_retired_flag)
    val staleFlag = stringResource(R.string.settings_sec_contentpack_stale_flag)
    val reviewDueFlag = stringResource(R.string.settings_sec_contentpack_review_due_flag)
    val untrustedFlag = stringResource(R.string.settings_sec_contentpack_untrusted_flag)
    val labels = buildList {
        if (installed.retired) add(retiredFlag)
        if (installed.stale) add(staleFlag)
        if (installed.reviewDue) add(reviewDueFlag)
        if (!installed.publisherTrusted) add(untrustedFlag)
    }

    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        val infoContent: @Composable (Modifier) -> Unit = { mod ->
            Column(
                modifier = mod,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = installed.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Text(
                        text = installed.version.value,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    ProvenanceBadge(
                        verificationLevel = installed.provenance.trust,
                        staleness = if (installed.stale) Staleness.STALE else Staleness.FRESH,
                        compact = true
                    )
                }
                if (labels.isNotEmpty()) {
                    Text(
                        text = labels.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        val canOpen = !installed.retired && installed.publisherTrusted
        if (largeFont) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                infoContent(Modifier.fillMaxWidth())
                if (canOpen) {
                    OutlinedButton(
                        enabled = !busy,
                        onClick = { onOpen(installed) },
                        shape = RoundedCornerShape(RadiusTokens.Control),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                    ) {
                        Text(stringResource(R.string.settings_sec_contentpack_open_btn))
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                infoContent(
                    Modifier
                        .weight(1f)
                        .padding(end = SpacingTokens.Md)
                )
                if (canOpen) {
                    OutlinedButton(
                        enabled = !busy,
                        onClick = { onOpen(installed) },
                        shape = RoundedCornerShape(RadiusTokens.Control),
                        modifier = Modifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                    ) {
                        Text(stringResource(R.string.settings_sec_contentpack_open_btn))
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogEntryCard(
    entry: DataPackCatalogSummary,
    installed: InstalledContentPack?,
    busy: Boolean,
    installsEnabled: Boolean,
    largeFont: Boolean,
    onInstall: (DataPackCatalogSummary) -> Unit
) {
    val showInstallButton = installed == null || entry.latestVersion > installed.version
    val buttonLabel = if (installed == null) {
        stringResource(R.string.settings_sec_contentpack_install_btn)
    } else {
        stringResource(R.string.settings_sec_contentpack_update_btn)
    }

    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        val infoBlock: @Composable (Modifier) -> Unit = { mod ->
            Column(
                modifier = mod,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${entry.latestVersion.value} · " +
                        stringResource(R.string.settings_sec_contentpack_review_by, entry.reviewBy),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (largeFont) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                infoBlock(Modifier.fillMaxWidth())
                if (showInstallButton) {
                    Button(
                        enabled = !busy && installsEnabled,
                        onClick = { onInstall(entry) },
                        shape = RoundedCornerShape(RadiusTokens.Control),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                            .testTag("content-pack-install:" + entry.packId)
                    ) {
                        Text(buttonLabel)
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                infoBlock(
                    Modifier
                        .weight(1f)
                        .padding(end = SpacingTokens.Md)
                )
                if (showInstallButton) {
                    Button(
                        enabled = !busy && installsEnabled,
                        onClick = { onInstall(entry) },
                        shape = RoundedCornerShape(RadiusTokens.Control),
                        modifier = Modifier
                            .heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                            .testTag("content-pack-install:" + entry.packId)
                    ) {
                        Text(buttonLabel)
                    }
                }
            }
        }
    }
}

@Composable
private fun verificationDetailLabel(level: VerificationLevel): String = when (level) {
    VerificationLevel.UNVERIFIED -> stringResource(R.string.settings_sec_contentpack_unverified_exact)
    VerificationLevel.SOURCE_CONFIRMED -> stringResource(R.string.settings_sec_contentpack_source_confirmed)
    VerificationLevel.MOCK_TESTED -> stringResource(R.string.settings_sec_contentpack_mock_tested)
    VerificationLevel.DEVICE_TESTED -> stringResource(R.string.settings_sec_contentpack_device_tested)
    VerificationLevel.SCHOOL_VERIFIED -> stringResource(R.string.settings_sec_contentpack_school_verified)
    VerificationLevel.DISTRIBUTION_READY -> stringResource(R.string.settings_sec_contentpack_distribution_ready)
}
