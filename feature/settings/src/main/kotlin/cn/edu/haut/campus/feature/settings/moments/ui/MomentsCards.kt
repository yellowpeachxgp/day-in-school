package cn.edu.haut.campus.feature.settings.moments.ui

import cn.edu.haut.campus.core.designsystem.xiaxia.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ThumbUpOffAlt
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaFilledTonalButton as FilledTonalButton
import androidx.compose.material3.Icon
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaOutlinedButton as OutlinedButton
import androidx.compose.material3.Text
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.AntiLostTagItem
import cn.edu.haut.campus.core.model.MomentsPostItem
import cn.edu.haut.campus.core.model.MomentsPostType
import cn.edu.haut.campus.core.model.MomentsTextbookListing
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.moments.state.requestLabel

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MomentsPostCard(
    post: MomentsPostItem,
    matchedCluesCount: Int,
    isFavorited: Boolean,
    isMine: Boolean,
    onOpenDetail: () -> Unit,
    onLike: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCopyContact: () -> Unit
) {
    val likeSource = remember(post.id) { MutableInteractionSource() }
    val favoriteSource = remember(post.id) { MutableInteractionSource() }
    val likeA11y = stringResource(R.string.settings_hub_moments_like_a11y, post.likesCount)
    val favoriteA11y = stringResource(
        if (isFavorited) R.string.settings_hub_moments_unfavorite_a11y else R.string.settings_hub_moments_favorite_a11y
    )
    val favoriteState = stringResource(
        if (isFavorited) R.string.settings_hub_moments_favorited_state else R.string.settings_hub_moments_unfavorited_state
    )

    XPeachCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpenDetail
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            XPeachStatusBadge(
                text = if (post.isResolved) "已完结" else post.type.badgeLabel,
                containerColor = when {
                    post.isResolved -> MaterialTheme.colorScheme.surfaceVariant
                    post.type == MomentsPostType.FOUND -> XPeachTheme.successContainer
                    else -> MaterialTheme.colorScheme.primaryContainer
                },
                contentColor = when {
                    post.isResolved -> MaterialTheme.colorScheme.onSurfaceVariant
                    post.type == MomentsPostType.FOUND -> XPeachTheme.onSuccessContainer
                    else -> XPeachTheme.readablePrimary
                }
            )
            XPeachStatusBadge(
                text = post.category,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
            if (matchedCluesCount > 0 && !post.isResolved) {
                XPeachStatusBadge(
                    text = "匹配 $matchedCluesCount",
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
            if (isMine && !post.isResolved && post.pendingContactRequestsCount > 0) {
                XPeachStatusBadge(
                    text = "待处理线索 ${post.pendingContactRequestsCount}",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = XPeachTheme.readablePrimary
                )
            } else if (!isMine && post.hasMyContactRequest) {
                XPeachStatusBadge(
                    text = post.requestLabel,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = XPeachTheme.readablePrimary
                )
            }
            if (post.createdAt.isNotBlank()) {
                Text(
                    text = post.createdAt,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Sm))

        Text(
            text = post.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textDecoration = if (post.isResolved) TextDecoration.LineThrough else null,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() }
        )

        Spacer(modifier = Modifier.height(SpacingTokens.Xs))

        Text(
            text = "${post.campus} · ${post.location}",
            style = MaterialTheme.typography.labelMedium,
            color = XPeachTheme.readablePrimary,
            fontWeight = FontWeight.Medium
        )

        if (post.description.isNotBlank()) {
            Spacer(modifier = Modifier.height(SpacingTokens.Xs))
            Text(
                text = post.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }

        XPeachInsetDivider(verticalPadding = SpacingTokens.Md)

        val metaSummary = buildString {
            if (post.authorName.isNotBlank()) append(post.authorName)
            if (isMine) append(" (我)")
            if (post.comments.isNotEmpty()) append(" · ${post.comments.size} 留言")
        }
        if (metaSummary.isNotBlank()) {
            Text(
                text = metaSummary,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(SpacingTokens.Xs))
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            TextButton(
                onClick = onLike,
                interactionSource = likeSource,
                contentPadding = PaddingValues(horizontal = SpacingTokens.Md, vertical = SpacingTokens.Sm),
                modifier = Modifier
                    .defaultMinSize(
                        minWidth = TouchTargetTokens.MinTouchTarget,
                        minHeight = TouchTargetTokens.MinTouchTarget
                    )
                    .testTag("moments_post_like_${post.id}")
                    .semantics(mergeDescendants = true) {
                        contentDescription = likeA11y
                    }
            ) {
                Icon(
                    imageVector = Icons.Rounded.ThumbUpOffAlt,
                    contentDescription = null,
                    modifier = Modifier.size(SizeTokens.IconXs).xiaxiaReaction(likeSource, post.likesCount)
                )
                Spacer(modifier = Modifier.width(SpacingTokens.Compact))
                XiaxiaNumber(post.likesCount, style = MaterialTheme.typography.labelSmall)
            }

            IconButton(
                onClick = onToggleFavorite,
                interactionSource = favoriteSource,
                modifier = Modifier
                    .defaultMinSize(
                        minWidth = TouchTargetTokens.MinTouchTarget,
                        minHeight = TouchTargetTokens.MinTouchTarget
                    )
                    .testTag("moments_post_favorite_${post.id}")
                    .semantics {
                        stateDescription = favoriteState
                    }
            ) {
                Icon(
                    imageVector = if (isFavorited) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = favoriteA11y,
                    tint = if (isFavorited) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(SizeTokens.IconMd).xiaxiaReaction(favoriteSource, isFavorited)
                )
            }

            FilledTonalButton(
                onClick = onOpenDetail,
                shape = RoundedCornerShape(RadiusTokens.Sm),
                contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Sm),
                modifier = Modifier
                    .defaultMinSize(
                        minWidth = TouchTargetTokens.MinTouchTarget,
                        minHeight = TouchTargetTokens.MinTouchTarget
                    )
                    .testTag("moments_post_contact_${post.id}")
            ) {
                val actionLabel = when {
                    post.isResolved -> "查看完结记录"
                    isMine && post.pendingContactRequestsCount > 0 -> "处理线索(${post.pendingContactRequestsCount})"
                    isMine -> "管理帖子"
                    post.hasMyContactRequest -> "查看认领申请"
                    else -> "查看与提供线索"
                }
                Text(actionLabel, style = MaterialTheme.typography.labelSmall)
            }

            if (post.contactVisibility == "PUBLIC" && post.canViewerReadRealContact) {
                OutlinedButton(
                    onClick = onCopyContact,
                    shape = RoundedCornerShape(RadiusTokens.Sm),
                    contentPadding = PaddingValues(horizontal = SpacingTokens.Md, vertical = SpacingTokens.Sm),
                    modifier = Modifier.defaultMinSize(
                        minWidth = TouchTargetTokens.MinTouchTarget,
                        minHeight = TouchTargetTokens.MinTouchTarget
                    )
                ) {
                    Text("复制联系", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MomentsTextbookCard(
    book: MomentsTextbookListing,
    isFavorited: Boolean,
    isMine: Boolean,
    onToggleFavorite: () -> Unit,
    onToggleSold: () -> Unit,
    onDelete: () -> Unit,
    onCopyContact: () -> Unit
) {
    val isLargeFont = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val favoriteSource = remember(book.id) { MutableInteractionSource() }
    val favoriteState = stringResource(
        if (isFavorited) R.string.settings_hub_moments_favorited_state else R.string.settings_hub_moments_unfavorited_state
    )

    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        val headerMeta: @Composable (Modifier) -> Unit = { metaModifier ->
            Column(modifier = metaModifier) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    XPeachStatusBadge(
                        text = if (book.isSold) "已出" else book.conditionLabel,
                        containerColor = if (book.isSold) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        contentColor = if (book.isSold) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            XPeachTheme.readablePrimary
                        }
                    )
                    if (book.courseName.isNotBlank()) {
                        XPeachStatusBadge(
                            text = book.courseName,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
                Spacer(modifier = Modifier.height(SpacingTokens.Sm))
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = if (book.isSold) TextDecoration.LineThrough else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() }
                )
            }
        }

        val priceBlock: @Composable () -> Unit = {
            Column(horizontalAlignment = if (isLargeFont) Alignment.Start else Alignment.End) {
                Text(
                    text = "¥${book.priceYuan}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (book.isSold) MaterialTheme.colorScheme.outline else XPeachTheme.readablePrimary
                )
                if (book.originalPriceYuan > book.priceYuan) {
                    Text(
                        text = "¥${book.originalPriceYuan}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textDecoration = TextDecoration.LineThrough
                    )
                }
            }
        }

        if (isLargeFont) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                headerMeta(Modifier.fillMaxWidth())
                priceBlock()
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                headerMeta(
                    Modifier
                        .weight(1f)
                        .padding(end = SpacingTokens.Md)
                )
                priceBlock()
            }
        }

        if (book.authorPublisher.isNotBlank() || book.isbn.isNotBlank()) {
            Spacer(modifier = Modifier.height(SpacingTokens.Xs))
            Text(
                text = listOfNotNull(
                    book.authorPublisher.takeIf { it.isNotBlank() },
                    book.isbn.takeIf { it.isNotBlank() }?.let { "ISBN $it" }
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Xxs))

        Text(
            text = "${book.campus} · ${book.deliveryMode}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        XPeachInsetDivider(verticalPadding = SpacingTokens.Md)

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            TextButton(
                onClick = onToggleFavorite,
                interactionSource = favoriteSource,
                contentPadding = PaddingValues(horizontal = SpacingTokens.Md, vertical = SpacingTokens.Sm),
                modifier = Modifier
                    .defaultMinSize(
                        minWidth = TouchTargetTokens.MinTouchTarget,
                        minHeight = TouchTargetTokens.MinTouchTarget
                    )
                    .testTag("moments_book_favorite_${book.id}")
                    .semantics { stateDescription = favoriteState }
            ) {
                Icon(
                    imageVector = if (isFavorited) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = null,
                    tint = if (isFavorited) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(TouchTargetTokens.IconSm).xiaxiaReaction(favoriteSource, isFavorited)
                )
                Spacer(modifier = Modifier.width(SpacingTokens.Compact))
                Text(if (isFavorited) "已收藏" else "收藏", style = MaterialTheme.typography.labelSmall)
            }
            if (isMine) {
                TextButton(
                    onClick = onToggleSold,
                    contentPadding = PaddingValues(horizontal = SpacingTokens.Md, vertical = SpacingTokens.Sm),
                    modifier = Modifier.defaultMinSize(
                        minWidth = TouchTargetTokens.MinTouchTarget,
                        minHeight = TouchTargetTokens.MinTouchTarget
                    )
                ) {
                    Text(if (book.isSold) "上架" else "已出", style = MaterialTheme.typography.labelSmall)
                }
                TextButton(
                    onClick = onDelete,
                    contentPadding = PaddingValues(horizontal = SpacingTokens.Md, vertical = SpacingTokens.Sm),
                    modifier = Modifier.defaultMinSize(
                        minWidth = TouchTargetTokens.MinTouchTarget,
                        minHeight = TouchTargetTokens.MinTouchTarget
                    )
                ) {
                    Text("删除", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            }
            if (book.contact.isNotBlank() && !book.isSold) {
                FilledTonalButton(
                    onClick = onCopyContact,
                    shape = RoundedCornerShape(RadiusTokens.Sm),
                    contentPadding = PaddingValues(horizontal = SpacingTokens.Regular, vertical = SpacingTokens.Sm),
                    modifier = Modifier.defaultMinSize(
                        minWidth = TouchTargetTokens.MinTouchTarget,
                        minHeight = TouchTargetTokens.MinTouchTarget
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(SizeTokens.IconXs)
                    )
                    Spacer(modifier = Modifier.width(SpacingTokens.Xs))
                    Text("联系", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AntiLostTagCard(
    tag: AntiLostTagItem,
    claimUrl: String,
    onCopyLink: () -> Unit,
    onOpenWebPage: () -> Unit,
    onToggleLostStatus: () -> Unit,
    onReportFound: () -> Unit
) {
    val isLargeFont = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val matrix = remember(tag.tagCode, tag.itemName) { tag.generateVisualMatrix(21) }
    val primaryColor = XPeachTheme.readablePrimary
    val qrA11y = stringResource(R.string.settings_hub_moments_qr_a11y, tag.itemName, tag.tagCode)

    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        val qrBox: @Composable () -> Unit = {
            Box(
                modifier = Modifier
                    .size(SizeTokens.Size80)
                    .clip(RoundedCornerShape(RadiusTokens.Control))
                    .background(ColorTokens.CardLight)
                    .border(BorderTokens.Strong, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(RadiusTokens.Control))
                    .padding(SpacingTokens.Sm)
                    .semantics { contentDescription = qrA11y },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gridCount = matrix.size
                    val cellW = size.width / gridCount
                    val cellH = size.height / gridCount
                    for (r in 0 until gridCount) {
                        for (c in 0 until gridCount) {
                            if (matrix[r][c]) {
                                drawRect(
                                    color = ColorTokens.TextLight,
                                    topLeft = Offset(c * cellW, r * cellH),
                                    size = Size(cellW + 0.4f, cellH + 0.4f)
                                )
                            }
                        }
                    }
                }
            }
        }

        val infoColumn: @Composable (Modifier) -> Unit = { infoModifier ->
            Column(
                modifier = infoModifier,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    XPeachStatusBadge(
                        text = when (tag.status) {
                            "FOUND_REPORTED" -> "已上报 (${tag.reports.size})"
                            "LOST" -> "挂失中"
                            else -> "正常"
                        },
                        containerColor = when (tag.status) {
                            "FOUND_REPORTED" -> XPeachTheme.successContainer
                            "LOST" -> XPeachTheme.dangerContainer
                            else -> MaterialTheme.colorScheme.secondaryContainer
                        },
                        contentColor = when (tag.status) {
                            "FOUND_REPORTED" -> XPeachTheme.onSuccessContainer
                            "LOST" -> XPeachTheme.onDangerContainer
                            else -> MaterialTheme.colorScheme.onSecondaryContainer
                        }
                    )
                    Text(
                        text = tag.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = tag.itemName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )

                Text(
                    text = tag.tagCode,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = primaryColor
                )
            }
        }

        if (isLargeFont) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                qrBox()
                infoColumn(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.LgPlus),
                verticalAlignment = Alignment.CenterVertically
            ) {
                qrBox()
                infoColumn(Modifier.weight(1f))
            }
        }

        if (tag.returnNote.isNotBlank()) {
            Spacer(modifier = Modifier.height(SpacingTokens.Md))
            Text(
                text = tag.returnNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (tag.reports.isNotEmpty()) {
            Spacer(modifier = Modifier.height(SpacingTokens.Sm))
            for (rep in tag.reports.take(2)) {
                XPeachWell(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "位置：${rep.foundLocation}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryColor
                    )
                    if (rep.message.isNotBlank()) {
                        Text(
                            text = rep.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        XPeachInsetDivider(verticalPadding = SpacingTokens.Md)

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            FilledTonalButton(
                onClick = onCopyLink,
                shape = RoundedCornerShape(RadiusTokens.Md),
                contentPadding = PaddingValues(horizontal = SpacingTokens.Regular, vertical = SpacingTokens.Sm),
                modifier = Modifier.defaultMinSize(
                    minWidth = TouchTargetTokens.MinTouchTarget,
                    minHeight = TouchTargetTokens.MinTouchTarget
                )
            ) {
                Text("复制链接", style = MaterialTheme.typography.labelSmall)
            }
            OutlinedButton(
                onClick = onOpenWebPage,
                shape = RoundedCornerShape(RadiusTokens.Md),
                contentPadding = PaddingValues(horizontal = SpacingTokens.Regular, vertical = SpacingTokens.Sm),
                modifier = Modifier.defaultMinSize(
                    minWidth = TouchTargetTokens.MinTouchTarget,
                    minHeight = TouchTargetTokens.MinTouchTarget
                )
            ) {
                Text("认领页", style = MaterialTheme.typography.labelSmall)
            }
            OutlinedButton(
                onClick = onToggleLostStatus,
                shape = RoundedCornerShape(RadiusTokens.Md),
                contentPadding = PaddingValues(horizontal = SpacingTokens.Regular, vertical = SpacingTokens.Sm),
                modifier = Modifier.defaultMinSize(
                    minWidth = TouchTargetTokens.MinTouchTarget,
                    minHeight = TouchTargetTokens.MinTouchTarget
                )
            ) {
                Text(
                    if (tag.status == "LOST") "取消挂失" else "挂失",
                    style = MaterialTheme.typography.labelSmall
                )
            }
            TextButton(
                onClick = onReportFound,
                contentPadding = PaddingValues(horizontal = SpacingTokens.Md, vertical = SpacingTokens.Sm),
                modifier = Modifier.defaultMinSize(
                    minWidth = TouchTargetTokens.MinTouchTarget,
                    minHeight = TouchTargetTokens.MinTouchTarget
                )
            ) {
                Text("上报拾得", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
