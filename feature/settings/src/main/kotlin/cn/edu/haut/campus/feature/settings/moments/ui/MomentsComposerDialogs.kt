package cn.edu.haut.campus.feature.settings.moments.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CampusMajorTrack
import cn.edu.haut.campus.core.model.MomentsIsbnCatalogEntry
import cn.edu.haut.campus.core.model.MomentsItemCategory
import cn.edu.haut.campus.core.model.MomentsPostType
import cn.edu.haut.campus.core.model.PresetCampusMomentsCatalog
import cn.edu.haut.campus.feature.settings.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PublishMomentsPostDialog(
    isCloudSignedIn: Boolean = true,
    onLogin: () -> Unit = {},
    submitting: Boolean = false,
    failure: String? = null,
    onDismiss: () -> Unit,
    onSubmit: (
        type: MomentsPostType,
        title: String,
        category: String,
        campus: String,
        location: String,
        description: String,
        contact: String,
        rewardNote: String,
        contactVisibility: String
    ) -> Unit
) {
    var postType by remember { mutableStateOf(MomentsPostType.LOST) }
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(MomentsItemCategory.CAMPUS_CARD.label) }
    var campus by remember { mutableStateOf("莲花街校区") }
    var location by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var contactVisibility by remember { mutableStateOf("ON_REQUEST") }
    var rewardNote by remember { mutableStateOf("") }

    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "发布寻物 / 招领",
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                XPeachWell(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (isCloudSignedIn) {
                            "发布后可用同一云账号在其他设备管理。标题、地点、描述和备注会公开，请保留核对特征。"
                        } else {
                            "请先登录云账号。登录后回到这份草稿，确认后再发布。草稿仅在本页暂存。"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isCloudSignedIn) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    XPeachFilterPill(
                        label = "寻物",
                        selected = postType == MomentsPostType.LOST,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        onClick = { postType = MomentsPostType.LOST }
                    )
                    XPeachFilterPill(
                        label = "招领",
                        selected = postType == MomentsPostType.FOUND,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        onClick = { postType = MomentsPostType.FOUND }
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("物品名称 *") },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    for (cat in MomentsItemCategory.entries) {
                        XPeachFilterPill(
                            label = cat.label,
                            selected = category == cat.label,
                            compact = true,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                            onClick = { category = cat.label }
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    for (cp in PresetCampusMomentsCatalog.CAMPUS_OPTIONS) {
                        XPeachFilterPill(
                            label = cp.removeSuffix("校区"),
                            selected = campus == cp,
                            compact = true,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                            onClick = { campus = cp }
                        )
                    }
                }

                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("地点 *") },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    for (locChip in PresetCampusMomentsCatalog.QUICK_LOCATIONS) {
                        XPeachFilterPill(
                            label = locChip,
                            selected = location == locChip,
                            compact = true,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                            onClick = { location = locChip }
                        )
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("描述") },
                    maxLines = 3,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = contact,
                    onValueChange = { contact = it },
                    label = { Text("联系方式 *") },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    XPeachFilterPill(
                        label = "仅申请通过后可见（推荐）",
                        selected = contactVisibility == "ON_REQUEST",
                        compact = true,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        onClick = { contactVisibility = "ON_REQUEST" }
                    )
                    XPeachFilterPill(
                        label = "直接公开",
                        selected = contactVisibility == "PUBLIC",
                        compact = true,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        onClick = { contactVisibility = "PUBLIC" }
                    )
                }

                OutlinedTextField(
                    value = rewardNote,
                    onValueChange = { rewardNote = it },
                    label = { Text("备注（选填）") },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Column {
                if (failure != null) Text(failure, color = MaterialTheme.colorScheme.error)
                CampusPrimaryButton(
                    label = when {
                        !isCloudSignedIn -> "登录后继续"
                        submitting -> "发布中"
                        else -> "发布"
                    },
                    enabled = !submitting && (!isCloudSignedIn || (title.isNotBlank() && contact.isNotBlank())),
                    onClick = {
                        if (!isCloudSignedIn) onLogin() else onSubmit(
                            postType,
                            title,
                            category,
                            campus,
                            location.ifBlank { "校内" },
                            description,
                            contact,
                            rewardNote,
                            contactVisibility
                        )
                    }
                )
            }
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.settings_hub_action_cancel),
                onClick = onDismiss
            )
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PublishMomentsBookDialog(
    courseNames: List<String>,
    isbnCatalog: List<MomentsIsbnCatalogEntry>,
    defaultTrack: CampusMajorTrack,
    onDismiss: () -> Unit,
    onSubmit: (
        title: String,
        isbn: String,
        publisher: String,
        courseName: String,
        track: CampusMajorTrack,
        campus: String,
        condition: String,
        priceYuan: Int,
        originalPriceYuan: Int,
        deliveryMode: String,
        contact: String
    ) -> Unit
) {
    val isLargeFont = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    var title by remember { mutableStateOf("") }
    var isbn by remember { mutableStateOf("") }
    var publisher by remember { mutableStateOf("") }
    var courseName by remember { mutableStateOf("") }
    var majorTrack by remember { mutableStateOf(defaultTrack) }
    var campus by remember { mutableStateOf("莲花街校区") }
    var condition by remember { mutableStateOf(PresetCampusMomentsCatalog.BOOK_CONDITIONS[1]) }
    var priceText by remember { mutableStateOf("") }
    var origPriceText by remember { mutableStateOf("") }
    var deliveryMode by remember { mutableStateOf(PresetCampusMomentsCatalog.BOOK_DELIVERY_MODES[0]) }
    var contact by remember { mutableStateOf("") }

    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "发布二手教材",
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                if (courseNames.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        for (cName in courseNames) {
                            XPeachFilterPill(
                                label = cName,
                                selected = courseName == cName,
                                compact = true,
                                modifier = Modifier.minimumInteractiveComponentSize(),
                                onClick = {
                                    courseName = cName
                                    val matched = isbnCatalog.firstOrNull {
                                        it.courseName.contains(cName) || cName.contains(it.courseName)
                                    }
                                    if (matched != null) {
                                        title = matched.title
                                        isbn = matched.isbn
                                        publisher = matched.authorPublisher
                                        majorTrack = matched.majorTrack
                                        origPriceText = matched.originalPriceYuan.toString()
                                    } else if (title.isBlank()) {
                                        title = cName
                                    }
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("书名 *") },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = isbn,
                    onValueChange = { input ->
                        isbn = input
                        val clean = input.trim()
                        val matched = isbnCatalog.firstOrNull { it.isbn == clean }
                        if (matched != null) {
                            title = matched.title
                            publisher = matched.authorPublisher
                            courseName = matched.courseName
                            majorTrack = matched.majorTrack
                            origPriceText = matched.originalPriceYuan.toString()
                        }
                    },
                    label = { Text("ISBN（选填）") },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = publisher,
                    onValueChange = { publisher = it },
                    label = { Text("出版社（选填）") },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )

                if (isLargeFont) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        OutlinedTextField(
                            value = priceText,
                            onValueChange = { priceText = it.filter(Char::isDigit) },
                            label = { Text("转让价 (¥) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(RadiusTokens.Control),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = origPriceText,
                            onValueChange = { origPriceText = it.filter(Char::isDigit) },
                            label = { Text("原价 (¥)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(RadiusTokens.Control),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                        OutlinedTextField(
                            value = priceText,
                            onValueChange = { priceText = it.filter(Char::isDigit) },
                            label = { Text("转让价 (¥) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(RadiusTokens.Control),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = origPriceText,
                            onValueChange = { origPriceText = it.filter(Char::isDigit) },
                            label = { Text("原价 (¥)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(RadiusTokens.Control),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    for (cond in PresetCampusMomentsCatalog.BOOK_CONDITIONS) {
                        XPeachFilterPill(
                            label = cond,
                            selected = condition == cond,
                            compact = true,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                            onClick = { condition = cond }
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    for (mode in PresetCampusMomentsCatalog.BOOK_DELIVERY_MODES) {
                        XPeachFilterPill(
                            label = mode,
                            selected = deliveryMode == mode,
                            compact = true,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                            onClick = { deliveryMode = mode }
                        )
                    }
                }

                OutlinedTextField(
                    value = contact,
                    onValueChange = { contact = it },
                    label = { Text("联系方式 *") },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = "发布",
                enabled = title.trim().isNotEmpty() && contact.trim().isNotEmpty(),
                onClick = {
                    val p = priceText.toIntOrNull() ?: 15
                    val op = origPriceText.toIntOrNull() ?: p
                    onSubmit(
                        title,
                        isbn,
                        publisher,
                        courseName,
                        majorTrack,
                        campus,
                        condition,
                        p,
                        op,
                        deliveryMode,
                        contact
                    )
                }
            )
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.settings_hub_action_cancel),
                onClick = onDismiss
            )
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CreateAntiLostTagDialog(
    onDismiss: () -> Unit,
    onSubmit: (
        itemName: String,
        category: String,
        campus: String,
        ownerContact: String,
        returnNote: String
    ) -> Unit
) {
    var itemName by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(MomentsItemCategory.CUP_UMBRELLA.label) }
    var campus by remember { mutableStateOf("莲花街校区") }
    var ownerContact by remember { mutableStateOf("") }
    var returnNote by remember { mutableStateOf("") }

    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "生成防丢码",
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                OutlinedTextField(
                    value = itemName,
                    onValueChange = { itemName = it },
                    label = { Text("物品名称 *") },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    for (cat in MomentsItemCategory.entries) {
                        XPeachFilterPill(
                            label = cat.label,
                            selected = category == cat.label,
                            compact = true,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                            onClick = { category = cat.label }
                        )
                    }
                }

                OutlinedTextField(
                    value = ownerContact,
                    onValueChange = { ownerContact = it },
                    label = { Text("联系方式 *") },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = returnNote,
                    onValueChange = { returnNote = it },
                    label = { Text("归还说明（选填）") },
                    maxLines = 3,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = "生成",
                enabled = itemName.trim().isNotEmpty() && ownerContact.trim().isNotEmpty(),
                onClick = { onSubmit(itemName, category, campus, ownerContact, returnNote) }
            )
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.settings_hub_action_cancel),
                onClick = onDismiss
            )
        }
    )
}

@Composable
internal fun ReportAntiLostFoundDialog(
    initialTagCode: String,
    onDismiss: () -> Unit,
    onSubmit: (
        tagCode: String,
        finderName: String,
        foundLocation: String,
        finderContact: String,
        message: String
    ) -> Unit
) {
    var tagCode by remember(initialTagCode) { mutableStateOf(initialTagCode) }
    var finderName by remember { mutableStateOf("") }
    var foundLocation by remember { mutableStateOf("") }
    var finderContact by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "上报拾得",
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                OutlinedTextField(
                    value = tagCode,
                    onValueChange = { tagCode = it.uppercase() },
                    label = { Text("防丢码 *") },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = foundLocation,
                    onValueChange = { foundLocation = it },
                    label = { Text("放置位置 *") },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = finderContact,
                    onValueChange = { finderContact = it },
                    label = { Text("联系方式（选填）") },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("留言（选填）") },
                    maxLines = 2,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = "提交",
                enabled = tagCode.trim().isNotEmpty() && foundLocation.trim().isNotEmpty(),
                onClick = { onSubmit(tagCode, finderName, foundLocation, finderContact, message) }
            )
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.settings_hub_action_cancel),
                onClick = onDismiss
            )
        }
    )
}
