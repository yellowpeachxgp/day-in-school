/*
 * Adapted in part from HAUTPocket (https://github.com/rainthink-vanilla/HAUTPocket)
 * Commit: aa83d6f7200ebde4a816e91191f19d9990563362
 * Copyright (c) 2026 HAUTPocket contributors
 * Licensed under the MIT License (see licenses/HAUTPocket-MIT.txt).
 */
package cn.edu.haut.campus.feature.settings.library.catalog.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.campusservices.CatalogBook
import cn.edu.haut.campus.core.campusservices.CatalogBookDetail
import cn.edu.haut.campus.core.campusservices.SafeCatalogCoverLoader
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.library.seat.ui.CampusServicesInlineProgress

@Composable
internal fun CatalogBookItemCard(
    book: CatalogBook,
    onClick: () -> Unit
) {
    val hasAvailableCopies = book.availableCount > 0
    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTargetTokens.MinInteractive),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Lg),
            verticalAlignment = Alignment.Top
        ) {
            SafeCatalogCoverBox(
                coverUrl = book.coverUrl,
                bookTitle = book.title
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (book.bibliography.isNotBlank()) {
                    Text(
                        text = book.bibliography,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (book.summary.isNotBlank()) {
                    Text(
                        text = book.summary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (book.resources.isNotBlank()) {
                    XPeachStatusBadge(
                        text = book.resources,
                        containerColor = if (hasAvailableCopies) {
                            XPeachTheme.successContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        contentColor = if (hasAvailableCopies) {
                            XPeachTheme.onSuccessContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CatalogBookDetailView(
    detail: CatalogBookDetail,
    callNo: String,
    fallbackAvailableCount: Int,
    fallbackTotalCount: Int,
    isRefreshing: Boolean,
    onCopyCallNo: (String) -> Unit,
    onBackToResults: () -> Unit
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_libtools_catalog_detail_header),
                        style = MaterialTheme.typography.labelLarge,
                        color = XPeachTheme.readablePrimary,
                        modifier = Modifier.semantics { heading() }
                    )
                    ProvenanceBadge(
                        kind = ProvenanceBadgeKind.OFFICIAL,
                        compact = true,
                        detailHint = stringResource(R.string.settings_libtools_catalog_source_hint)
                    )
                    if (isRefreshing) {
                        CampusServicesInlineProgress(size = SizeTokens.Size14)
                    }
                }
                CampusOutlinedButton(
                    label = stringResource(R.string.settings_libtools_catalog_back_to_list),
                    onClick = onBackToResults
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Lg),
                verticalAlignment = Alignment.Top
            ) {
                SafeCatalogCoverBox(
                    coverUrl = detail.coverUrl,
                    bookTitle = detail.title
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    Text(
                        text = detail.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (detail.bibliography.isNotBlank()) {
                        Text(
                            text = detail.bibliography,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        val total = if (detail.totalHoldingsCount > 0) detail.totalHoldingsCount else fallbackTotalCount
                        val avail = if (detail.totalHoldingsCount > 0) detail.availableHoldingsCount else fallbackAvailableCount
                        val badgeText = if (total == 0 && isRefreshing) {
                            "正在查询实时馆藏…"
                        } else {
                            "可借 $avail / 馆藏 $total 册"
                        }
                        XPeachStatusBadge(
                            text = badgeText,
                            containerColor = if (avail > 0) {
                                XPeachTheme.successContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = if (avail > 0) {
                                XPeachTheme.onSuccessContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        if (callNo.isNotBlank()) {
                            CampusTonalButton(
                                label = stringResource(R.string.settings_libtools_catalog_copy_callno),
                                leadingIcon = Icons.Default.ContentCopy,
                                onClick = { onCopyCallNo(callNo) }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Xs))
            Text(
                text = stringResource(R.string.settings_libtools_catalog_holdings_title, detail.holdings.size),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )

            if (detail.holdings.isEmpty()) {
                XPeachWell(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (isRefreshing) {
                            stringResource(R.string.settings_libtools_catalog_holdings_loading)
                        } else {
                            stringResource(R.string.settings_libtools_catalog_holdings_empty)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    detail.holdings.forEachIndexed { idx, h ->
                        val isAvail = h.isAvailable
                        if (idx > 0) {
                            XPeachInsetDivider(verticalPadding = SpacingTokens.Md)
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = h.location,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            XPeachStatusDotText(
                                text = h.status,
                                dotColor = if (isAvail) {
                                    XPeachTheme.onSuccessContainer
                                } else {
                                    MaterialTheme.colorScheme.outline
                                }
                            )
                        }
                        if (h.lines.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                            Text(
                                text = h.lines.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (h.shelf.isNotBlank()) {
                            Spacer(modifier = Modifier.height(SpacingTokens.Xxs))
                            Text(
                                text = h.shelf,
                                style = MaterialTheme.typography.labelSmall,
                                color = XPeachTheme.readablePrimary
                            )
                        }
                    }
                }
            }

            if (detail.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                Text(
                    text = stringResource(R.string.settings_libtools_catalog_description_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = detail.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun SafeCatalogCoverBox(
    coverUrl: String,
    bookTitle: String
) {
    var bitmap by remember(coverUrl) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(coverUrl) {
        bitmap = SafeCatalogCoverLoader.loadCoverBitmap(coverUrl)
    }
    val coverShape = RoundedCornerShape(RadiusTokens.Sm)
    val safeTitle = bookTitle.ifBlank { "馆藏图书" }

    Box(
        modifier = Modifier
            .width(SizeTokens.Size64)
            .height(SizeTokens.Size96)
            .clip(coverShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(BorderTokens.Strong, MaterialTheme.colorScheme.outlineVariant, coverShape),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = stringResource(R.string.settings_libtools_catalog_cover_a11y, safeTitle),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                contentDescription = stringResource(R.string.settings_libtools_catalog_cover_placeholder_a11y, safeTitle),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(SizeTokens.IconDefault)
            )
        }
    }
}
