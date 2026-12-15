package cn.edu.haut.campus.feature.settings.hub.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachSearchField
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.CampusHospitalPharmacyCatalog
import cn.edu.haut.campus.core.domain.HospitalMedicineCategory
import cn.edu.haut.campus.feature.settings.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CampusHospitalPharmacyDialog(
    onDismiss: () -> Unit,
    onOpenUrl: (String, String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<HospitalMedicineCategory?>(null) }
    var showPolicyRules by remember { mutableStateOf(false) }
    val parentDensity = LocalDensity.current
    val parentConfiguration = LocalConfiguration.current
    val isLargeFont = parentDensity.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold

    val today = java.time.LocalDate.now(cn.edu.haut.campus.core.model.HAUT_ZONE_ID)
    val filteredItems = remember(searchQuery, selectedCategory) {
        CampusHospitalPharmacyCatalog.search(
            query = searchQuery,
            categoryFilter = selectedCategory
        )
    }

    val contributorA11y = stringResource(
        R.string.settings_hub_pharmacy_contributor_a11y,
        CampusHospitalPharmacyCatalog.CONTRIBUTOR_HANDLE
    )

    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            CompositionLocalProvider(
                LocalDensity provides parentDensity,
                LocalConfiguration provides parentConfiguration
            ) {
                Text(
                    text = stringResource(R.string.settings_hub_pharmacy_title),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() }
                )
            }
        },
        text = {
            CompositionLocalProvider(
                LocalDensity provides parentDensity,
                LocalConfiguration provides parentConfiguration
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
                ) {
                Text(
                    text = stringResource(
                        R.string.settings_hub_pharmacy_subtitle,
                        CampusHospitalPharmacyCatalog.ITEMS.size,
                        CampusHospitalPharmacyCatalog.CAPTURED_DATE_ISO
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                XPeachWell(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Regular)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            ProvenanceBadge(
                                kind = ProvenanceBadgeKind.UNVERIFIED,
                                compact = true
                            )
                            Text(
                                text = stringResource(
                                    R.string.settings_hub_pharmacy_contributor,
                                    CampusHospitalPharmacyCatalog.CONTRIBUTOR_HANDLE
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = XPeachTheme.readablePrimary,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                                    .clip(RoundedCornerShape(RadiusTokens.Xs))
                                    .semantics { contentDescription = contributorA11y }
                                    .clickable(role = Role.Button) {
                                        onOpenUrl(
                                            "@${CampusHospitalPharmacyCatalog.CONTRIBUTOR_HANDLE} GitHub",
                                            CampusHospitalPharmacyCatalog.CONTRIBUTOR_GITHUB_URL
                                        )
                                    }
                                    .padding(vertical = SpacingTokens.Xs)
                            )
                        }
                        Text(
                            text = stringResource(
                                R.string.settings_hub_pharmacy_notice,
                                CampusHospitalPharmacyCatalog.OUTPATIENT_REIMBURSEMENT_REFERENCE_SUMMARY
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            XPeachFilterPill(
                                label = stringResource(R.string.settings_hub_pharmacy_contributor_home),
                                selected = false,
                                compact = true,
                                modifier = Modifier.minimumInteractiveComponentSize(),
                                onClick = {
                                    onOpenUrl(
                                        "@${CampusHospitalPharmacyCatalog.CONTRIBUTOR_HANDLE} GitHub",
                                        CampusHospitalPharmacyCatalog.CONTRIBUTOR_GITHUB_URL
                                    )
                                }
                            )
                            XPeachFilterPill(
                                label = stringResource(
                                    if (showPolicyRules) {
                                        R.string.settings_hub_pharmacy_policy_collapse
                                    } else {
                                        R.string.settings_hub_pharmacy_policy_expand
                                    }
                                ),
                                selected = showPolicyRules,
                                compact = true,
                                modifier = Modifier.minimumInteractiveComponentSize(),
                                onClick = { showPolicyRules = !showPolicyRules }
                            )
                        }
                    }
                }

                if (showPolicyRules) {
                    XPeachWell(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Regular)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                            for ((title, desc) in CampusHospitalPharmacyCatalog.MEDICAL_INSURANCE_NOTES) {
                                Text(
                                    text = "• $title：$desc",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            XPeachFilterPill(
                                label = stringResource(R.string.settings_hub_pharmacy_policy_source),
                                selected = true,
                                compact = true,
                                modifier = Modifier.minimumInteractiveComponentSize(),
                                onClick = {
                                    onOpenUrl("大学生医保政策说明", CampusHospitalPharmacyCatalog.POLICY_WECHAT_URL)
                                }
                            )
                        }
                    }
                }

                Text("仅供核对历史医保前公示价，可能已经过期。当前价格及库存未知，不提供用药建议。可同时输入药名和规格。")
                CampusTextButton(
                    label = "反馈目录更正",
                    onClick = { onOpenUrl("校医院目录更正", CampusHospitalPharmacyCatalog.CORRECTION_URL) }
                )
                Text("反馈时可注明原图页码、药名和规格。请勿提交个人病历、处方或身份信息。", style = MaterialTheme.typography.labelSmall)
                XPeachSearchField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = stringResource(R.string.settings_hub_pharmacy_search_hint)
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    XPeachFilterPill(
                        label = stringResource(
                            R.string.settings_hub_pharmacy_category_all,
                            CampusHospitalPharmacyCatalog.ITEMS.size
                        ),
                        selected = selectedCategory == null,
                        compact = true,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        onClick = { selectedCategory = null }
                    )
                    for (cat in HospitalMedicineCategory.entries) {
                        XPeachFilterPill(
                            label = cat.label,
                            selected = selectedCategory == cat,
                            compact = true,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                            onClick = {
                                selectedCategory = if (selectedCategory == cat) null else cat
                            }
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.settings_hub_pharmacy_match_count, filteredItems.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (filteredItems.isEmpty()) Text("当前目录没有匹配项，请更换关键词或清除分类。")
                for (item in filteredItems) {
                    XPeachWell(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(
                            horizontal = SpacingTokens.Lg,
                            vertical = SpacingTokens.BadgeHorizontal
                        )
                    ) {
                        val priceBlock: @Composable () -> Unit = {
                            Column(horizontalAlignment = if (isLargeFont) Alignment.Start else Alignment.End) {
                                Text(
                                    text = "¥${item.disclosedPriceYuan}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = XPeachTheme.readablePrimary
                                )
                                Text(
                                    text = stringResource(R.string.settings_hub_pharmacy_price_unit, item.unit),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        val infoBlock: @Composable (Modifier) -> Unit = { blockModifier ->
                            Column(
                                modifier = blockModifier,
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                            ) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                ) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    XPeachStatusDotText(text = item.category.label)
                                    XPeachStatusDotText(
                                        text = item.provenanceBadgeText,
                                        dotColor = if (item.hasRegistryDiscrepancy) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.outline
                                        }
                                    )
                                }
                                Text(
                                    text = stringResource(
                                        R.string.settings_hub_pharmacy_spec_line,
                                        item.specification,
                                        item.dosageForm
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(
                                        R.string.settings_hub_pharmacy_maker_line,
                                        item.manufacturer,
                                        item.approvalNumber,
                                        item.sourcePage
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = CampusHospitalPharmacyCatalog.sourceLabel(item, today),
                                    style = MaterialTheme.typography.labelSmall
                                )
                                item.verificationNote?.let { vNote ->
                                    Text(
                                        text = vNote,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }

                        if (isLargeFont) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                            ) {
                                infoBlock(Modifier.fillMaxWidth())
                                priceBlock()
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                infoBlock(
                                    Modifier
                                        .weight(1f)
                                        .padding(end = SpacingTokens.Md)
                                )
                                priceBlock()
                            }
                        }
                    }
                }
            }
            }
        },
        confirmButton = {
            CompositionLocalProvider(
                LocalDensity provides parentDensity,
                LocalConfiguration provides parentConfiguration
            ) {
                CampusTextButton(
                    label = stringResource(R.string.settings_hub_action_close),
                    onClick = onDismiss
                )
            }
        }
    )
}
