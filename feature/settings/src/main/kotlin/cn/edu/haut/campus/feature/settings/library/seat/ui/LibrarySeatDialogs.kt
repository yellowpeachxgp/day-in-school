package cn.edu.haut.campus.feature.settings.library.seat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.components.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.settings.library.state.parseLibrarySeatPreferences

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibrarySeatRecordsDialog(
    overview: SeatOverviewRead,
    onOpenOfficialSeatPage: (manageBookings: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val seatOverview = overview.snapshot
    val activeItems = remember(seatOverview) {
        val cur = seatOverview?.currentBooking
        val inProg = seatOverview?.inProgressBookings.orEmpty()
        (listOfNotNull(cur) + inProg).distinctBy { it.bookingId }.filter { it.isActive }
    }
    val historyItems = remember(seatOverview) {
        seatOverview?.recentHistory.orEmpty()
    }
    val itemCardShape = RoundedCornerShape(RadiusTokens.Md)
    val historyCardShape = RoundedCornerShape(RadiusTokens.Sm)

    LibrarySeatDialog(
        onDismissRequest = onDismiss,
        title = { Text("我的座位预约与管理") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
            ) {
                val notice = overview.notice
                if (notice != null) {
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (overview.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (activeItems.isEmpty() && historyItems.isEmpty()) {
                    if (notice == null) Text("本次未查到预约记录，请以学校官方页面为准。")
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = TouchTargetTokens.DialogMinWidth),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
                    ) {
                        if (activeItems.isNotEmpty()) {
                            item {
                                Text(
                                    text = if (overview.failed) "上次查到的有效预约" else "当前有效预约",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = XPeachTheme.readablePrimary
                                )
                            }
                            items(activeItems, key = { "active_${it.bookingId}" }) { item ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(itemCardShape)
                                        .background(XPeachTheme.primaryAccentCardColor, itemCardShape)
                                        .border(
                                            width = BorderTokens.Subtle,
                                            color = XPeachTheme.readablePrimary.copy(alpha = AlphaTokens.ContainerSoft),
                                            shape = itemCardShape
                                        )
                                        .padding(SpacingTokens.Regular),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                                ) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                                    ) {
                                        Text(
                                            text = item.displaySeatTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = item.status.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = XPeachTheme.readablePrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(
                                        text = item.timeWindowText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    CampusTextButton(
                                        label = "前往学校管理座位",
                                        onClick = { onOpenOfficialSeatPage(true) }
                                    )
                                }
                            }
                        }

                        if (historyItems.isNotEmpty()) {
                            item {
                                XPeachInsetDivider(verticalPadding = SpacingTokens.Xxs)
                                Text(
                                    text = "最近预约记录（点击打开官方选座）",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            items(historyItems, key = { "his_${it.bookingId}" }) { item ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = TouchTargetTokens.MinInteractive)
                                        .clip(historyCardShape)
                                        .background(
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = AlphaTokens.ContainerSoft),
                                            historyCardShape
                                        )
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "${item.displaySeatTitle}，${item.timeWindowText}，${item.status.label}，点击打开官方选座"
                                        }
                                        .clickable(role = Role.Button) { onOpenOfficialSeatPage(false) }
                                        .padding(
                                            horizontal = SpacingTokens.Regular,
                                            vertical = SpacingTokens.Md
                                        ),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                ) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                    ) {
                                        Text(
                                            text = item.displaySeatTitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = item.status.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = item.timeWindowText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            CampusTextButton(
                label = "系统浏览器打开",
                onClick = { onOpenOfficialSeatPage(true) }
            )
        },
        dismissButton = {
            CampusTextButton(
                label = "关闭",
                onClick = onDismiss
            )
        }
    )
}

@Composable
internal fun LibrarySeatBindCredentialDialog(
    inputStudentId: String,
    inputPassword: String,
    showPasswordPlain: Boolean,
    isSavingCredentials: Boolean,
    focusManager: FocusManager,
    onStudentIdChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onToggleShowPassword: () -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    val fieldShape = RoundedCornerShape(RadiusTokens.Control)
    LibrarySeatDialog(
        onDismissRequest = { if (!isSavingCredentials) onDismiss() },
        title = { Text("登录图书馆选座账号") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
            ) {
                Text(
                    text = "保存当前学校账号以读取预约记录。官方选座和座位管理请在学校页面办理。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = inputStudentId,
                    onValueChange = { onStudentIdChange(it.trim()) },
                    label = { Text("学号") },
                    singleLine = true,
                    shape = fieldShape,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = inputPassword,
                    onValueChange = onPasswordChange,
                    label = { Text("统一身份认证密码") },
                    singleLine = true,
                    shape = fieldShape,
                    visualTransformation = if (showPasswordPlain) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        CampusTextButton(
                            label = if (showPasswordPlain) "隐藏" else "显示",
                            onClick = onToggleShowPassword,
                            contentDescription = if (showPasswordPlain) "隐藏密码" else "显示密码"
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { focusManager.clearFocus() }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            CampusTonalButton(
                label = if (isSavingCredentials) "正在登录…" else "保存并登录",
                enabled = !isSavingCredentials && inputStudentId.isNotBlank() && inputPassword.isNotBlank(),
                onClick = onSubmit
            )
        },
        dismissButton = {
            CampusTextButton(
                label = "取消",
                enabled = !isSavingCredentials,
                onClick = onDismiss
            )
        }
    )
}

@Composable
internal fun LibrarySeatClearSessionDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    LibrarySeatDialog(
        onDismissRequest = onDismiss,
        title = { Text("清除本机图书馆会话") },
        text = { Text("清除后，再次读取预约记录时会核验当前学校账号。") },
        confirmButton = {
            CampusTextButton(
                label = "清除本机会话",
                onClick = onConfirm
            )
        },
        dismissButton = {
            CampusTextButton(
                label = "取消",
                onClick = onDismiss
            )
        }
    )
}

@Composable
internal fun LibrarySeatKnownEditorDialog(
    knownArea: String,
    knownSeats: String,
    onAreaChange: (String) -> Unit,
    onSeatsChange: (String) -> Unit,
    onConfirm: (area: String, candidates: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val candidates = parseLibrarySeatPreferences(knownSeats)
    val fieldShape = RoundedCornerShape(RadiusTokens.Control)
    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("指定已知座位") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                Text(
                    text = "填写学校显示的自习室和座位名称，最多 3 个，按首选、备选排序。收到提醒后到学校官方页面手动预约。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = knownArea,
                    onValueChange = onAreaChange,
                    label = { Text("自习室名称") },
                    singleLine = true,
                    shape = fieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = knownSeats,
                    onValueChange = onSeatsChange,
                    label = { Text("首选和备选座位，用逗号分隔") },
                    singleLine = true,
                    shape = fieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
                if (candidates.size > 3) {
                    Text(
                        text = "最多选择 3 个座位",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            CampusTextButton(
                label = "使用这些座位",
                enabled = knownArea.isNotBlank() && candidates.size in 1..3,
                onClick = { onConfirm(knownArea.trim(), candidates) }
            )
        },
        dismissButton = {
            CampusTextButton(label = "取消", onClick = onDismiss)
        }
    )
}
