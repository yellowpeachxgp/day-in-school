package cn.edu.haut.campus.feature.map.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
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
import cn.edu.haut.campus.feature.map.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MapHospitalPharmacyDialog(
    onDismiss: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val stackRow = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<HospitalMedicineCategory?>(null) }
    val filteredItems = remember(searchQuery, selectedCategory) {
        CampusHospitalPharmacyCatalog.search(
            query = searchQuery,
            categoryFilter = selectedCategory
        )
    }
    val contributorA11y = stringResource(
        R.string.cis_map_pharmacy_a11y_contributor,
        CampusHospitalPharmacyCatalog.CONTRIBUTOR_HANDLE
    )

    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Text(
                        text = stringResource(R.string.cis_map_pharmacy_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    ProvenanceBadge(
                        kind = ProvenanceBadgeKind.UNVERIFIED,
                        compact = true
                    )
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = TouchTargetTokens.MinInteractive)
                        .semantics { contentDescription = contributorA11y }
                        .clickable(role = Role.Button) {
                            onOpenUrl(CampusHospitalPharmacyCatalog.CONTRIBUTOR_GITHUB_URL)
                        },
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = stringResource(
                            R.string.cis_map_pharmacy_subtitle,
                            CampusHospitalPharmacyCatalog.ITEMS.size,
                            CampusHospitalPharmacyCatalog.CONTRIBUTOR_HANDLE
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = XPeachTheme.readablePrimary
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                Text(
                    text = stringResource(R.string.cis_map_pharmacy_disclaimer),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.cis_map_pharmacy_search_placeholder)) },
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
                    XPeachFilterPill(
                        label = stringResource(
                            R.string.cis_map_pharmacy_all_category,
                            CampusHospitalPharmacyCatalog.ITEMS.size
                        ),
                        selected = selectedCategory == null,
                        compact = true,
                        onClick = { selectedCategory = null }
                    )
                    for (cat in HospitalMedicineCategory.entries) {
                        XPeachFilterPill(
                            label = cat.label,
                            selected = selectedCategory == cat,
                            compact = true,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat }
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.cis_map_pharmacy_match_count, filteredItems.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                for (item in filteredItems) {
                    XPeachWell(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(
                            horizontal = SpacingTokens.Lg,
                            vertical = SpacingTokens.Md
                        )
                    ) {
                        val priceText = "¥${item.disclosedPriceYuan}/${item.unit}"
                        if (stackRow) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                            ) {
                                Text(
                                    text = "${item.name} (${item.category.label}) · ${item.provenanceBadgeText}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = priceText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = XPeachTheme.readablePrimary
                                )
                                Text(
                                    text = "${item.specification} · ${item.dosageForm} · ${item.manufacturer} · ${item.approvalNumber}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                item.verificationNote?.let { vNote ->
                                    Text(
                                        text = vNote,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = SpacingTokens.Md)
                                ) {
                                    Text(
                                        text = "${item.name} (${item.category.label}) · ${item.provenanceBadgeText}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${item.specification} · ${item.dosageForm} · ${item.manufacturer} · ${item.approvalNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    item.verificationNote?.let { vNote ->
                                        Text(
                                            text = vNote,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                                Text(
                                    text = priceText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = XPeachTheme.readablePrimary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            CampusTextButton(
                label = stringResource(R.string.cis_map_action_close),
                onClick = onDismiss
            )
        }
    )
}
