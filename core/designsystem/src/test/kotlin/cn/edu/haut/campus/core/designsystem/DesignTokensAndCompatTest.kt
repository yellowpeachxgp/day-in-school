package cn.edu.haut.campus.core.designsystem

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.components.CampusUiStateKind
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.toDescriptionStringRes
import cn.edu.haut.campus.core.designsystem.components.toProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.CampusDesignTokens
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.ElevationTokens
import cn.edu.haut.campus.core.designsystem.tokens.HautMotion
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SemanticColorPair
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.model.VerificationLevel
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * N-01 设计 Token、向后兼容别名、WCAG 对比度与领域模型映射纯 JVM 单测。
 */
class DesignTokensAndCompatTest {

    @Test
    fun rootCompatibilityConstantsMatchTokenDefinitions() {
        assertEquals(Color(0xFF053968), ColorTokens.BrandLight)
        assertEquals(ColorTokens.BrandLight, XPeachBrandLight)
        assertEquals(ColorTokens.BrandDark, XPeachBrandDark)
        assertEquals(ColorTokens.SuccessLight, XPeachOk)
        assertEquals(ColorTokens.WarnLight, XPeachWarn)
        assertEquals(ColorTokens.DangerLight, XPeachDanger)
        assertEquals(ColorTokens.InfoLight, XPeachInfo)
        assertEquals(ColorTokens.BgLight, XPeachBgLight)
        assertEquals(ColorTokens.BgDark, XPeachBgDark)
        assertEquals(ColorTokens.CardLight, XPeachCardLight)
        assertEquals(ColorTokens.CardDark, XPeachCardDark)

        assertEquals(SpacingTokens.PageHorizontal, FlutterM3Tokens.PageHorizontalPadding)
        assertEquals(SpacingTokens.CardPadding, XPeachTokens.Spacing.CardPadding)
        assertEquals(RadiusTokens.Card, XPeachTokens.Radius.Card)
        assertEquals(BorderTokens.Hairline, XPeachTokens.Border.Hairline)
        assertEquals(TouchTargetTokens.MinInteractive, 48.dp)
        assertEquals(TouchTargetTokens.MinInteractive, TouchTargetTokens.MinTouchTarget)
        assertEquals(TouchTargetTokens.ActionButtonMinHeight, 48.dp)
        assertEquals(CampusDesignTokens.Colors, ColorTokens)
        assertEquals(CampusDesignTokens.Spacing, SpacingTokens)
        assertEquals(CampusDesignTokens.Radius, RadiusTokens)
        assertEquals(CampusDesignTokens.Elevation, ElevationTokens)
        assertEquals(CampusDesignTokens.Motion, MotionTokens)
        assertEquals(CampusDesignTokens.TouchTarget, TouchTargetTokens)
    }

    @Test
    fun spacingAndElevationScalesAreMonotonicAndNonNegative() {
        val spacings = listOf(
            SpacingTokens.None,
            SpacingTokens.Hairline,
            SpacingTokens.Xxs,
            SpacingTokens.Compact,
            SpacingTokens.Xs,
            SpacingTokens.Sm,
            SpacingTokens.Md,
            SpacingTokens.Regular,
            SpacingTokens.Lg,
            SpacingTokens.Xl,
            SpacingTokens.Xxl,
            SpacingTokens.Xxxl,
            SpacingTokens.SectionLg
        )
        for (i in 1 until spacings.size) {
            assertTrue("Spacing scale must increase monotonically", spacings[i] > spacings[i - 1])
        }

        val elevations = listOf(
            ElevationTokens.Level0,
            ElevationTokens.Level1,
            ElevationTokens.Level2,
            ElevationTokens.Level3,
            ElevationTokens.Level4,
            ElevationTokens.Level5
        )
        for (i in 1 until elevations.size) {
            assertTrue("Elevation scale must increase monotonically", elevations[i] > elevations[i - 1])
        }
    }

    @Test
    fun reducedMotionDegradesDurationAndAnimationSpecsToSnap() {
        assertEquals(220, MotionTokens.durationMs(220, reducedMotion = false))
        assertEquals(0, MotionTokens.durationMs(220, reducedMotion = true))
        assertTrue(HautMotion.tween<Float>(reducedMotion = false) is TweenSpec)
        assertTrue(HautMotion.tween<Float>(reducedMotion = true) is SnapSpec)
        assertTrue(HautMotion.spring<Float>(reducedMotion = false) is SpringSpec)
        assertTrue(HautMotion.spring<Float>(reducedMotion = true) is SnapSpec)
    }

    @Test
    fun provenanceBadgeCoversAllSevenCoreKindsPlusUnverifiedAndMapsCoreModelHonestly() {
        assertEquals(
            listOf(
                ProvenanceBadgeKind.OFFICIAL,
                ProvenanceBadgeKind.DERIVED,
                ProvenanceBadgeKind.ESTIMATED,
                ProvenanceBadgeKind.USER_REPORTED,
                ProvenanceBadgeKind.PREDICTED,
                ProvenanceBadgeKind.SIMULATED,
                ProvenanceBadgeKind.STALE
            ),
            ProvenanceBadgeKind.coreSevenKinds
        )
        assertEquals(8, ProvenanceBadgeKind.entries.size)
        assertEquals(ProvenanceBadgeKind.USER_REPORTED, ProvenanceBadgeKind.fromWireOrNull("user_reported"))
        assertNull(ProvenanceBadgeKind.fromWireOrNull("UNKNOWN"))

        // D1 诚实红线：UNVERIFIED 永远不得被渲染成 OFFICIAL；MOCK_TESTED 映射为 SIMULATED；过期映射为 STALE
        assertEquals(
            ProvenanceBadgeKind.UNVERIFIED,
            VerificationLevel.UNVERIFIED.toProvenanceBadgeKind(Staleness.FRESH)
        )
        assertEquals(
            ProvenanceBadgeKind.UNVERIFIED,
            VerificationLevel.UNVERIFIED.toProvenanceBadgeKind(Staleness.STALE)
        )
        assertEquals(
            ProvenanceBadgeKind.SIMULATED,
            VerificationLevel.MOCK_TESTED.toProvenanceBadgeKind(Staleness.FRESH)
        )
        assertEquals(
            ProvenanceBadgeKind.STALE,
            VerificationLevel.SCHOOL_VERIFIED.toProvenanceBadgeKind(Staleness.STALE)
        )
        assertEquals(
            ProvenanceBadgeKind.OFFICIAL,
            VerificationLevel.SCHOOL_VERIFIED.toProvenanceBadgeKind(Staleness.FRESH)
        )

        val unverifiedProvenance = DataProvenance(
            providerId = "datapack.haut",
            schoolId = SchoolId("haut"),
            accountId = AccountId("acc_1"),
            sourceSystem = "public-pack",
            trust = VerificationLevel.UNVERIFIED
        )
        assertEquals(ProvenanceBadgeKind.UNVERIFIED, unverifiedProvenance.toProvenanceBadgeKind())
        val officialStaleProvenance = unverifiedProvenance.copy(trust = VerificationLevel.SOURCE_CONFIRMED)
        assertEquals(
            ProvenanceBadgeKind.STALE,
            officialStaleProvenance.toProvenanceBadgeKind(staleness = Staleness.STALE)
        )
    }

    @Test
    fun allProvenanceAndStateColorPairsSatisfyWcagAaContrastRatio() {
        for (kind in ProvenanceBadgeKind.entries) {
            assertWcagAa("Provenance.${kind.name}.light", kind.colors(isDark = false))
            assertWcagAa("Provenance.${kind.name}.dark", kind.colors(isDark = true))
        }

        val statePairs = listOf(
            "State.Loading.light" to ColorTokens.State.LoadingLight,
            "State.Loading.dark" to ColorTokens.State.LoadingDark,
            "State.Empty.light" to ColorTokens.State.EmptyLight,
            "State.Empty.dark" to ColorTokens.State.EmptyDark,
            "State.Partial.light" to ColorTokens.State.PartialLight,
            "State.Partial.dark" to ColorTokens.State.PartialDark,
            "State.Stale.light" to ColorTokens.State.StaleLight,
            "State.Stale.dark" to ColorTokens.State.StaleDark,
            "State.Error.light" to ColorTokens.State.ErrorLight,
            "State.Error.dark" to ColorTokens.State.ErrorDark,
            "State.NeedsPermission.light" to ColorTokens.State.NeedsPermissionLight,
            "State.NeedsPermission.dark" to ColorTokens.State.NeedsPermissionDark,
            "State.NeedsLogin.light" to ColorTokens.State.NeedsLoginLight,
            "State.NeedsLogin.dark" to ColorTokens.State.NeedsLoginDark,
            "State.Offline.light" to ColorTokens.State.OfflineLight,
            "State.Offline.dark" to ColorTokens.State.OfflineDark,
            "State.Unsupported.light" to ColorTokens.State.UnsupportedLight,
            "State.Unsupported.dark" to ColorTokens.State.UnsupportedDark
        )
        for ((name, pair) in statePairs) {
            assertWcagAa(name, pair)
        }
    }

    @Test
    fun stateMatrixCoversAllNineNonContentKindsPlusContentAndAllCapabilityStates() {
        assertEquals(10, CampusUiStateKind.entries.size)
        assertEquals(9, CampusUiStateKind.nonContentKinds.size)
        assertFalse(CampusUiStateKind.CONTENT in CampusUiStateKind.nonContentKinds)
        assertTrue(CampusUiStateKind.CONTENT.isContentBearing)
        assertTrue(CampusUiStateKind.PARTIAL.isContentBearing)
        assertTrue(CampusUiStateKind.STALE.isContentBearing)
        assertFalse(CampusUiStateKind.LOADING.isContentBearing)
        assertFalse(CampusUiStateKind.ERROR.isContentBearing)

        val mappedCapabilityResIds = CapabilityState.entries.map { it.toDescriptionStringRes() }.toSet()
        assertEquals(CapabilityState.entries.size, mappedCapabilityResIds.size)
    }

    private fun assertWcagAa(label: String, pair: SemanticColorPair) {
        val ratio = contrastRatio(pair.onContainer, pair.container)
        assertTrue(
            "$label contrast ratio must be >= 4.5:1 for WCAG AA, actual=${"%.2f".format(ratio)}",
            ratio >= 4.5
        )
    }

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = fg.luminance().toDouble()
        val l2 = bg.luminance().toDouble()
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }
}
