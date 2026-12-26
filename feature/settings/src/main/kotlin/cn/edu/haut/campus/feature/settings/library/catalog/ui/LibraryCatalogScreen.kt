/*
 * Adapted in part from HAUTPocket (https://github.com/rainthink-vanilla/HAUTPocket)
 * Commit: aa83d6f7200ebde4a816e91191f19d9990563362
 * Copyright (c) 2026 HAUTPocket contributors
 * Licensed under the MIT License (see licenses/HAUTPocket-MIT.txt).
 */
package cn.edu.haut.campus.feature.settings.library.catalog.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.http.SslError
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Icon
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import cn.edu.haut.campus.core.campusservices.CatalogBook
import cn.edu.haut.campus.core.campusservices.LibraryCatalogSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySearchField
import cn.edu.haut.campus.core.campusservices.OfficialServiceRoutePolicy
import cn.edu.haut.campus.core.campusservices.OfficialWebScripts
import cn.edu.haut.campus.core.campusservices.SafeWebNavigationPolicy
import cn.edu.haut.campus.core.campusservices.SchoolWebSessionManager
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.components.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.components.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedContent
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.library.catalog.state.LibraryCatalogUiAction
import cn.edu.haut.campus.feature.settings.library.catalog.state.LibraryCatalogUiState
import cn.edu.haut.campus.feature.settings.library.seat.ui.CampusServicesAdaptiveActionPair
import cn.edu.haut.campus.feature.settings.library.seat.ui.CampusServicesInlineProgress
import cn.edu.haut.campus.feature.settings.library.seat.ui.CampusServicesMatrixBody
import cn.edu.haut.campus.feature.settings.library.seat.ui.toCampusServicesViewState

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun LibraryCatalogScreenContent(
    state: LibraryCatalogUiState,
    onBack: () -> Unit,
    onAction: (LibraryCatalogUiAction) -> Unit = {}
) {
    val focusManager = LocalFocusManager.current
    val stackSearchRow = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val keywordInput = state.keywordInput
    val selectedField = state.selectedField
    val showOfficialWebMode = state.showOfficialWebMode
    val hotKeywords = state.hotKeywords
    val hotBooks = state.hotBooks
    val isHomeLoading = state.isHomeLoading
    val hasSearched = state.hasSearched
    val activeQuery = state.activeQuery
    val isSearching = state.isSearching
    val isLoadingMore = state.isLoadingMore
    val searchError = state.searchError
    val currentPage = state.currentPage
    val totalCount = state.totalCount
    val hasMorePages = state.hasMorePages
    val resultBooks = state.resultBooks
    val selectedBook = state.selectedBook
    val activeBookDetail = state.activeBookDetail
    val isDetailLoading = state.isDetailLoading

    fun executeSearch(
        rawQuery: String = keywordInput,
        field: LibrarySearchField = selectedField,
        page: Int = 1
    ) {
        val clean = rawQuery.trim()
        if (clean.isEmpty()) return
        focusManager.clearFocus()

        if (showOfficialWebMode) {
            val syncScript = OfficialWebScripts.buildLibspaceSearchSyncScript(clean, field.fieldCode)
            webViewRef?.evaluateJavascript(syncScript, null)
            val url = LibraryCatalogSnapshot.buildSearchUrl(clean, field.fieldCode)
            webViewRef?.loadUrl(url)
        }
        onAction(LibraryCatalogUiAction.ExecuteSearch(clean, field, page))
    }

    fun openBookDetail(book: CatalogBook) {
        focusManager.clearFocus()
        if (showOfficialWebMode && book.bibId.isNotBlank()) {
            webViewRef?.loadUrl(LibraryCatalogSnapshot.buildDetailUrl(book.bibId))
        }
        onAction(LibraryCatalogUiAction.OpenBookDetail(book))
    }

    fun handleBackNavigation() {
        when {
            showOfficialWebMode && webViewRef?.canGoBack() == true -> webViewRef?.goBack()
            selectedBook != null -> onAction(LibraryCatalogUiAction.CloseBookDetail)
            hasSearched -> onAction(LibraryCatalogUiAction.CloseSearchResults)
            else -> onBack()
        }
    }

    BackHandler(enabled = selectedBook != null || hasSearched || (showOfficialWebMode && webViewRef?.canGoBack() == true)) {
        handleBackNavigation()
    }

    val matrixViewState = state.matrix.toCampusServicesViewState(
        loadingTitle = "正在同步馆藏检索目录…",
        emptyTitle = "暂无馆藏书目记录",
        emptyDescription = "输入书名、作者、主题词或 ISBN 即可查询校区馆藏状态。",
        partialProvenance = ProvenanceBadgeKind.OFFICIAL,
        onRetry = {
            if (keywordInput.isNotBlank()) {
                executeSearch(keywordInput, selectedField, page = 1)
            }
        },
        onRefresh = {
            if (keywordInput.isNotBlank()) {
                executeSearch(keywordInput, selectedField, page = 1)
            }
        },
        onOpenOfficial = { onAction(LibraryCatalogUiAction.SetOfficialWebMode(true)) }
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .imePadding()
    ) {
        XPeachTopBar(
            title = stringResource(R.string.settings_libtools_catalog_title),
            subtitle = stringResource(R.string.settings_libtools_catalog_subtitle),
            navigationIcon = {
                XPeachIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.settings_libtools_nav_back),
                    onClick = ::handleBackNavigation
                )
            },
            actions = {
                XPeachIconButton(
                    icon = if (showOfficialWebMode) Icons.Rounded.ViewAgenda else Icons.Rounded.Language,
                    contentDescription = if (showOfficialWebMode) {
                        stringResource(R.string.settings_libtools_catalog_mode_native)
                    } else {
                        stringResource(R.string.settings_libtools_catalog_mode_web)
                    },
                    onClick = { onAction(LibraryCatalogUiAction.SetOfficialWebMode(!showOfficialWebMode)) }
                )
            }
        )

        CampusServicesMatrixBody(
            viewState = matrixViewState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                CatalogSearchBarCard(
                    keywordInput = keywordInput,
                    selectedField = selectedField,
                    isSearching = isSearching,
                    hasSearched = hasSearched,
                    showOfficialWebMode = showOfficialWebMode,
                    stackSearchRow = stackSearchRow,
                    onUpdateKeyword = { onAction(LibraryCatalogUiAction.UpdateKeyword(it)) },
                    onClearKeyword = { onAction(LibraryCatalogUiAction.ClearKeyword) },
                    onExecuteSearch = { field -> executeSearch(keywordInput, field, page = 1) },
                    onSelectField = { field ->
                        onAction(LibraryCatalogUiAction.SetSelectedField(field))
                        if (keywordInput.isNotBlank() && hasSearched) {
                            executeSearch(keywordInput, field, page = 1)
                        }
                    },
                    onToggleWebMode = { onAction(LibraryCatalogUiAction.SetOfficialWebMode(!showOfficialWebMode)) }
                )

                val catalogViewStage = when {
                    showOfficialWebMode -> 3
                    selectedBook != null && activeBookDetail != null -> 2
                    isSearching || searchError != null || hasSearched -> 1
                    else -> 0
                }

                ReducedAnimatedContent(
                    targetState = catalogViewStage,
                    transitionSpec = {
                        val direction = if (targetState >= initialState) {
                            AnimatedContentTransitionScope.SlideDirection.Start
                        } else {
                            AnimatedContentTransitionScope.SlideDirection.End
                        }
                        (slideIntoContainer(
                            towards = direction,
                            animationSpec = tween(MotionTokens.MediumMs, easing = FastOutSlowInEasing)
                        ) { it / 8 } + fadeIn(tween(MotionTokens.ToggleMs))) togetherWith
                            (slideOutOfContainer(
                                towards = direction,
                                animationSpec = tween(MotionTokens.ToggleMs, easing = FastOutSlowInEasing)
                            ) { it / 10 } + fadeOut(tween(MotionTokens.FastMs)))
                    },
                    label = "libraryCatalogStageTransition",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) { stage ->
                    if (stage == 3) {
                        val initialWebUrl = remember(selectedBook?.bibId, activeQuery, selectedField) {
                            val bookBibId = selectedBook?.bibId.orEmpty()
                            when {
                                bookBibId.isNotBlank() -> LibraryCatalogSnapshot.buildDetailUrl(bookBibId)
                                activeQuery.isNotBlank() -> LibraryCatalogSnapshot.buildSearchUrl(activeQuery, selectedField.fieldCode)
                                keywordInput.isNotBlank() -> LibraryCatalogSnapshot.buildSearchUrl(keywordInput, selectedField.fieldCode)
                                else -> OfficialServiceRoutePolicy.CATALOG_INDEX_URL
                            }
                        }
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    SchoolWebSessionManager.configureHardenedSchoolWebView(this)
                                    webViewClient = object : WebViewClient() {
                                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                            super.onPageStarted(view, url, favicon)
                                            if (url != null && url.startsWith("https://libspace.haut.edu.cn")) {
                                                val kw = activeQuery.ifBlank { keywordInput }
                                                view?.evaluateJavascript(
                                                    OfficialWebScripts.buildLibspaceSearchSyncScript(kw, selectedField.fieldCode),
                                                    null
                                                )
                                            }
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            super.onPageFinished(view, url)
                                            if (url != null && url.startsWith("https://libspace.haut.edu.cn")) {
                                                val kw = activeQuery.ifBlank { keywordInput }
                                                view?.evaluateJavascript(
                                                    OfficialWebScripts.buildLibspaceSearchSyncScript(kw, selectedField.fieldCode),
                                                    null
                                                )
                                            }
                                        }

                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean = SafeWebNavigationPolicy.shouldBlockNavigation(request, view)

                                        override fun shouldInterceptRequest(
                                            view: WebView?,
                                            request: WebResourceRequest?
                                        ): WebResourceResponse? = SafeWebNavigationPolicy.interceptSubresourceIfBlocked(
                                            request = request,
                                            allowCatalogCovers = true
                                        )

                                        override fun onReceivedSslError(
                                            view: WebView?,
                                            handler: SslErrorHandler?,
                                            error: SslError?
                                        ) {
                                            SafeWebNavigationPolicy.cancelOnSslError(handler, error)
                                        }
                                    }
                                    loadUrl(initialWebUrl)
                                    webViewRef = this
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding()
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .navigationBarsPadding()
                                .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Md),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
                        ) {
                            val detailToShow = activeBookDetail
                            when {
                                stage == 2 && selectedBook != null && detailToShow != null -> {
                                    state.detailError?.let { error ->
                                        Text(error, color = MaterialTheme.colorScheme.error)
                                        CampusOutlinedButton(label = "重试馆藏明细", onClick = { openBookDetail(selectedBook) })
                                    }
                                    CatalogBookDetailView(
                                        detail = detailToShow,
                                        callNo = detailToShow.callNo.ifBlank { selectedBook.callNo },
                                        fallbackAvailableCount = selectedBook.availableCount,
                                        fallbackTotalCount = selectedBook.totalCount,
                                        isRefreshing = isDetailLoading,
                                        onCopyCallNo = { callNo -> onAction(LibraryCatalogUiAction.CopyCallNo(callNo)) },
                                        onBackToResults = { onAction(LibraryCatalogUiAction.CloseBookDetail) }
                                    )
                                }
                                isSearching -> {
                                    XPeachCard(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
                                        ) {
                                            CampusServicesInlineProgress(size = SizeTokens.Size20)
                                            Text(
                                                text = stringResource(R.string.settings_libtools_catalog_searching, activeQuery),
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                    }
                                }
                                searchError != null -> {
                                    XPeachCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                                            Text(
                                                text = searchError,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                            CampusServicesAdaptiveActionPair(
                                                primary = { btnMod ->
                                                    CampusPrimaryButton(
                                                        label = stringResource(R.string.settings_libtools_catalog_retry_search),
                                                        onClick = { executeSearch(keywordInput, selectedField, page = 1) },
                                                        modifier = btnMod
                                                    )
                                                },
                                                secondary = { btnMod ->
                                                    CampusTonalButton(
                                                        label = stringResource(R.string.settings_libtools_catalog_open_official_web),
                                                        onClick = { onAction(LibraryCatalogUiAction.SetOfficialWebMode(true)) },
                                                        modifier = btnMod
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                                stage == 1 && hasSearched -> {
                                    if (resultBooks.isEmpty()) {
                                        XPeachCard(modifier = Modifier.fillMaxWidth()) {
                                            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                                                Text(
                                                    text = stringResource(R.string.settings_libtools_catalog_empty_title, activeQuery),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = stringResource(R.string.settings_libtools_catalog_empty_desc),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    } else {
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    R.string.settings_libtools_catalog_result_summary,
                                                    totalCount,
                                                    resultBooks.size
                                                ),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = stringResource(R.string.settings_libtools_catalog_tap_for_callno),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = XPeachTheme.readablePrimary
                                            )
                                        }
                                        for (book in resultBooks) {
                                            CatalogBookItemCard(
                                                book = book,
                                                onClick = { openBookDetail(book) }
                                            )
                                        }
                                        state.pageError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                                        if (hasMorePages) {
                                            CampusOutlinedButton(
                                                label = if (isLoadingMore) {
                                                    stringResource(R.string.settings_libtools_catalog_loading_more)
                                                } else {
                                                    stringResource(
                                                        R.string.settings_libtools_catalog_load_more,
                                                        resultBooks.size,
                                                        totalCount
                                                    )
                                                },
                                                enabled = !isLoadingMore,
                                                onClick = { executeSearch(activeQuery, selectedField, page = currentPage + 1) },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    XPeachCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                                            FlowRow(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                                            ) {
                                                Text(
                                                    text = if (state.suggestedKeywords) "本机建议检索词"
                                                        else stringResource(R.string.settings_libtools_catalog_hot_title),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.semantics { heading() }
                                                )
                                                ProvenanceBadge(
                                                    kind = if (state.suggestedKeywords) ProvenanceBadgeKind.UNVERIFIED else ProvenanceBadgeKind.OFFICIAL,
                                                    compact = true,
                                                    detailHint = if (state.suggestedKeywords) "非实时热搜" else stringResource(R.string.settings_libtools_catalog_source_hint)
                                                )
                                            }
                                            Text(
                                                text = if (state.suggestedKeywords) "热搜暂未取得，可从下列词语开始检索。" else stringResource(R.string.settings_libtools_catalog_hot_desc),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            FlowRow(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                                            ) {
                                                for (rec in hotKeywords) {
                                                    XPeachFilterPill(
                                                        label = rec,
                                                        selected = false,
                                                        onClick = { executeSearch(rec, LibrarySearchField.ALL, page = 1) }
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (state.hotBooksUnavailable) Text("热门借阅暂未更新，可直接检索书名。")
                                    if (isHomeLoading && hotBooks.isEmpty()) {
                                        XPeachCard(modifier = Modifier.fillMaxWidth()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
                                            ) {
                                                CampusServicesInlineProgress()
                                                Text(
                                                    text = stringResource(R.string.settings_libtools_catalog_hot_loading),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    } else if (hotBooks.isNotEmpty()) {
                                        Text(
                                            text = stringResource(R.string.settings_libtools_catalog_hot_books_title),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier
                                                .padding(top = SpacingTokens.Xs)
                                                .semantics { heading() }
                                        )
                                        for (book in hotBooks) {
                                            CatalogBookItemCard(
                                                book = book,
                                                onClick = { openBookDetail(book) }
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(SpacingTokens.Xxxl))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogSearchBarCard(
    keywordInput: String,
    selectedField: LibrarySearchField,
    isSearching: Boolean,
    hasSearched: Boolean,
    showOfficialWebMode: Boolean,
    stackSearchRow: Boolean,
    onUpdateKeyword: (String) -> Unit,
    onClearKeyword: () -> Unit,
    onExecuteSearch: (LibrarySearchField) -> Unit,
    onSelectField: (LibrarySearchField) -> Unit,
    onToggleWebMode: () -> Unit
) {
    val fieldShape = RoundedCornerShape(RadiusTokens.Control)
    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Sm),
        contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Regular)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            val searchField: @Composable (Modifier) -> Unit = { fieldMod ->
                OutlinedTextField(
                    value = keywordInput,
                    onValueChange = onUpdateKeyword,
                    placeholder = {
                        Text(
                            text = selectedField.placeholder,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            if (keywordInput.isNotBlank()) onExecuteSearch(selectedField)
                        }
                    ),
                    trailingIcon = {
                        if (keywordInput.isNotEmpty()) {
                            IconButton(onClick = onClearKeyword) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = stringResource(R.string.settings_libtools_catalog_clear_keyword)
                                )
                            }
                        }
                    },
                    shape = fieldShape,
                    modifier = fieldMod
                )
            }
            val searchBtn: @Composable (Modifier) -> Unit = { btnMod ->
                CampusPrimaryButton(
                    label = stringResource(R.string.settings_libtools_catalog_search),
                    leadingIcon = Icons.Default.Search,
                    enabled = keywordInput.isNotBlank() && !isSearching,
                    onClick = { onExecuteSearch(selectedField) },
                    modifier = btnMod
                )
            }

            if (stackSearchRow) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    searchField(Modifier.fillMaxWidth())
                    searchBtn(Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    searchField(Modifier.weight(1f))
                    searchBtn(Modifier)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (field in LibrarySearchField.entries) {
                    XPeachFilterPill(
                        label = field.label,
                        selected = selectedField == field,
                        compact = true,
                        onClick = { onSelectField(field) }
                    )
                }
                XPeachFilterPill(
                    label = if (showOfficialWebMode) {
                        stringResource(R.string.settings_libtools_catalog_mode_native)
                    } else {
                        stringResource(R.string.settings_libtools_catalog_mode_web)
                    },
                    selected = showOfficialWebMode,
                    compact = true,
                    onClick = onToggleWebMode
                )
            }
        }
    }
}
