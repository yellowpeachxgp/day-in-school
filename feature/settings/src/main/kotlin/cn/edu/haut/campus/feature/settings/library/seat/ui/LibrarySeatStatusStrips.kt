package cn.edu.haut.campus.feature.settings.library.seat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.campusservices.LibraryBookingSchoolWindow
import cn.edu.haut.campus.core.campusservices.LibrarySeatBookingRecord
import cn.edu.haut.campus.core.campusservices.LibrarySeatBookingStatus
import cn.edu.haut.campus.core.campusservices.LibrarySeatOverviewSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionState
import cn.edu.haut.campus.core.campusservices.cleanNullLiteral
import cn.edu.haut.campus.core.database.CloudIdentityBindingEntity
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachGlassSurface
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import java.time.Instant
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibrarySeatSessionStatusBar(
    sessionState: LibrarySeatSessionState,
    hasPlanScope: Boolean,
    hasObservedScope: Boolean,
    isSavingCredentials: Boolean,
    clearingSession: Boolean,
    awaitingBinding: Boolean,
    onRefreshSession: () -> Unit,
    onOpenBinding: () -> Unit
) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .border(BorderTokens.Hairline, MaterialTheme.colorScheme.outlineVariant)
            .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
    ) {
        when (sessionState) {
            is LibrarySeatSessionState.Refreshing -> {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CampusServicesInlineProgress(size = SizeTokens.Size14)
                    Text(
                        text = sessionState.hint,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!hasPlanScope && !isSavingCredentials && !clearingSession) {
                    CampusTextButton(label = "登录学号", onClick = onOpenBinding)
                }
            }
            is LibrarySeatSessionState.Authenticated -> {
                val userLabel = sessionState.snapshot.userInfo.userName.cleanNullLiteral().ifBlank {
                    sessionState.snapshot.userInfo.userNo.cleanNullLiteral("已登录同学")
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    XPeachStatusDotText(text = "已登录", dotColor = XPeachTheme.readablePrimary)
                    Text(
                        text = userLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                    CampusTextButton(label = "刷新", onClick = onRefreshSession)
                    CampusTextButton(label = "换账号", onClick = onOpenBinding)
                }
            }
            is LibrarySeatSessionState.CredentialsRequired -> {
                Text(
                    text = sessionState.message,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                CampusTextButton(label = "登录学号", onClick = onOpenBinding)
            }
            is LibrarySeatSessionState.AuthError -> {
                Text(
                    text = sessionState.message,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                    if (hasObservedScope && !awaitingBinding) {
                        CampusTextButton(label = "重试", onClick = onRefreshSession)
                    }
                    CampusTextButton(
                        label = if (awaitingBinding) "重新绑定" else "改密码",
                        onClick = onOpenBinding
                    )
                }
            }
            LibrarySeatSessionState.Idle -> Unit
        }
    }
}

/** 只保留当前账号最后一次成功读取的学校记录。失败时间不能替代快照时间。 */
internal data class SeatOverviewRead(
    val snapshot: LibrarySeatOverviewSnapshot? = null,
    val refreshing: Boolean = false,
    val failed: Boolean = false
) {
    val notice: String?
        get() = when {
            failed -> {
                val time = snapshot?.fetchedAtEpochMs?.takeIf { it > 0 }?.let {
                    Instant.ofEpochMilli(it).atZone(LibraryBookingSchoolWindow.HAUT.zoneId)
                        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                }
                if (time == null) "预约核实失败，当前状态待查" else "预约核实失败，上次核实时间 $time"
            }
            refreshing -> "正在核实预约状态…"
            snapshot == null -> "预约状态待核实"
            else -> null
        }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibrarySeatOverviewStrip(
    overview: SeatOverviewRead,
    nowEpochMs: Long,
    onOpenOfficialManage: () -> Unit,
    onOpenRecords: () -> Unit
) {
    val seatOverview = overview.snapshot
    val activeBooking = if (overview.failed) null else {
        seatOverview?.currentBooking?.takeIf { it.isActive }
            ?: seatOverview?.inProgressBookings?.firstOrNull { it.isActive }
    }
    val historyCount = (seatOverview?.inProgressBookings?.size ?: 0) + (seatOverview?.recentHistory?.size ?: 0)

    XPeachGlassSurface(
        shape = RoundedCornerShape(RadiusTokens.None),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (activeBooking != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        val badgeColor = when (activeBooking.status) {
                            LibrarySeatBookingStatus.FULFILLED -> MaterialTheme.colorScheme.tertiaryContainer
                            LibrarySeatBookingStatus.LEAVING -> MaterialTheme.colorScheme.errorContainer
                            else -> MaterialTheme.colorScheme.primaryContainer
                        }
                        val badgeTextColor = when (activeBooking.status) {
                            LibrarySeatBookingStatus.FULFILLED -> MaterialTheme.colorScheme.onTertiaryContainer
                            LibrarySeatBookingStatus.LEAVING -> MaterialTheme.colorScheme.onErrorContainer
                            else -> MaterialTheme.colorScheme.onPrimaryContainer
                        }
                        Box(
                            modifier = Modifier
                                .background(badgeColor, RoundedCornerShape(RadiusTokens.Xs))
                                .padding(horizontal = SpacingTokens.Sm, vertical = SpacingTokens.Xxs)
                        ) {
                            Text(
                                text = activeBooking.status.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = badgeTextColor
                            )
                        }
                        Text(
                            text = activeBooking.displaySeatTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    CampusTextButton(label = "预约记录", onClick = onOpenRecords)
                }

                Text(
                    text = "预约时段：${activeBooking.timeWindowText}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (activeBooking.status == LibrarySeatBookingStatus.FULFILLED) {
                    val remainSec = activeBooking.remainingSecondsBeforeStart(nowEpochMs)
                    if (remainSec != null && remainSec > 0L) {
                        val mm = remainSec / 60L
                        val ss = remainSec % 60L
                        Text(
                            text = "免入馆取消剩余 %d分%02d秒（生效后未刷脸入馆不可直接取消）".format(mm, ss),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    } else if (activeBooking.hasStarted(nowEpochMs)) {
                        val nextSync = LibrarySeatBookingRecord.computeNextGateSyncTimeText(nowEpochMs)
                        Text(
                            text = "预约已生效：已刷脸入馆预计 $nextSync 同步签到后可签退释放；未入馆需先过闸机签到。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                CampusTonalButton(
                    label = "前往学校管理座位",
                    onClick = onOpenOfficialManage
                )
            }
        } else {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Xs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = overview.notice ?: "本次未查到有效预约",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (overview.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                    CampusTextButton(label = "学校官方入口", onClick = onOpenOfficialManage)
                    CampusTextButton(
                        label = if (historyCount > 0) "预约记录 ($historyCount)" else "预约记录",
                        onClick = onOpenRecords
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibrarySeatWorkbenchIntroCards(
    sessionState: LibrarySeatSessionState,
    cloudBinding: CloudIdentityBindingEntity?,
    onSyncCloudRecords: () -> Unit,
    onNavigateToXpeachCloud: (() -> Unit)?,
    onRequireLogin: () -> Unit
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
            Text(
                text = "到点提醒",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "按自定义目标时刻 T 依次执行 T−30 初检、T−5 复检与到点提醒；到达后请在学校官方入口手动选座。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (cloudBinding != null) {
                CampusTextButton(label = "同步已有云端记录", onClick = onSyncCloudRecords)
            } else if (onNavigateToXpeachCloud != null) {
                CampusTextButton(
                    label = "连接 XPeach 查看已有云端记录",
                    onClick = onNavigateToXpeachCloud
                )
            }
        }
    }

    if (sessionState !is LibrarySeatSessionState.Authenticated) {
        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                    Text(
                        text = "尚未登录校园学号",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "登录学校账号后可读取实时空座与本人预约状态",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                CampusPrimaryButton(label = "登录学号", onClick = onRequireLogin)
            }
        }
    }
}
