package cn.edu.haut.campus.core.designsystem

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haut.campus.core.designsystem.components.CampusUiStateKind
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.toDescriptionStringRes
import cn.edu.haut.campus.core.designsystem.components.toProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.theme.DefaultDarkColorScheme
import cn.edu.haut.campus.core.designsystem.theme.DefaultLightColorScheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.CampusDesignTokens
import cn.edu.haut.campus.core.designsystem.tokens.CategoryColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.ElevationTokens
import cn.edu.haut.campus.core.designsystem.tokens.HautMotion
import cn.edu.haut.campus.core.designsystem.tokens.MapSurfaceTokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SemanticColorPair
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.designsystem.tokens.TypographyTokens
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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * N-01 设计 Token、向后兼容别名、WCAG 对比度与领域模型映射回归单测。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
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
        assertEquals(96.dp, SpacingTokens.FloatingDockClearance)
        assertEquals(SpacingTokens.FloatingDockClearance, XPeachTokens.Spacing.FloatingDockClearance)
        assertEquals(SpacingTokens.FloatingDockClearance, XPeachTokens.Size.FloatingDockClearance)
        assertEquals(SpacingTokens.FloatingDockClearance, SizeTokens.FloatingDockClearance)
        assertEquals(RadiusTokens.Xxs, 4.dp)
        assertEquals(RadiusTokens.Xxs, XPeachTokens.Radius.XXS)
        assertEquals(RadiusTokens.Card, XPeachTokens.Radius.Card)
        assertEquals(BorderTokens.Hairline, XPeachTokens.Border.Hairline)
        assertEquals(2.dp, BorderTokens.Medium)
        assertEquals(3.dp, BorderTokens.Heavy)
        assertEquals(BorderTokens.Medium, XPeachTokens.Border.Medium)
        assertEquals(BorderTokens.Heavy, XPeachTokens.Border.Heavy)
        assertEquals(24.dp, TouchTargetTokens.IconDefault)
        assertEquals(24.dp, SizeTokens.IconDefault)
        assertEquals(10.sp, TypographyTokens.MicroSize)
        assertEquals(10.5.sp, TypographyTokens.CompactLabelSize)
        assertTrue(AlphaTokens.HudSurfaceMinAlpha >= 0.62f)
        assertEquals(TouchTargetTokens.MinInteractive, 48.dp)
        assertEquals(TouchTargetTokens.MinInteractive, TouchTargetTokens.MinTouchTarget)
        assertEquals(TouchTargetTokens.ActionButtonMinHeight, 48.dp)
        assertEquals(CampusDesignTokens.Colors, ColorTokens)
        assertEquals(CampusDesignTokens.MapSurface, MapSurfaceTokens)
        assertEquals(CampusDesignTokens.Categories, CategoryColorTokens)
        assertEquals(CampusDesignTokens.Spacing, SpacingTokens)
        assertEquals(CampusDesignTokens.Size, SizeTokens)
        assertEquals(CampusDesignTokens.Radius, RadiusTokens)
        assertEquals(CampusDesignTokens.Elevation, ElevationTokens)
        assertEquals(CampusDesignTokens.Motion, MotionTokens)
        assertEquals(CampusDesignTokens.TouchTarget, TouchTargetTokens)
        assertEquals(7, CategoryColorTokens.HueSpectrumStops.size)
        assertEquals(3, CategoryColorTokens.LiquidPreviewStops.size)
        assertNotEquals(MapSurfaceTokens.warmPaperBg(false), MapSurfaceTokens.warmPaperBg(true))
        assertNotEquals(CategoryColorTokens.teaching(false), CategoryColorTokens.teaching(true))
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
            SpacingTokens.LgPlus,
            SpacingTokens.Xl,
            SpacingTokens.XlPlus,
            SpacingTokens.Xxl,
            SpacingTokens.XxlPlus,
            SpacingTokens.Xxxl,
            SpacingTokens.SectionMd,
            SpacingTokens.SectionLg,
            SpacingTokens.SectionXl,
            SpacingTokens.SectionXxl,
            SpacingTokens.FloatingDockClearance
        )
        for (i in 1 until spacings.size) {
            assertTrue("Spacing scale must increase monotonically", spacings[i] > spacings[i - 1])
        }

        val sizes = listOf(
            SizeTokens.IndicatorThin,
            SizeTokens.IndicatorSm,
            SizeTokens.IndicatorMd,
            SizeTokens.IndicatorLg,
            SizeTokens.Size12,
            SizeTokens.Size14,
            SizeTokens.Size16,
            SizeTokens.Size18,
            SizeTokens.Size20,
            SizeTokens.Size22,
            SizeTokens.Size24,
            SizeTokens.Size28,
            SizeTokens.Size32,
            SizeTokens.Size36,
            SizeTokens.Size40,
            SizeTokens.Size44,
            SizeTokens.Size48,
            SizeTokens.Size56,
            SizeTokens.Size64,
            SizeTokens.Size72,
            SizeTokens.Size80,
            SizeTokens.Size96
        )
        for (i in 1 until sizes.size) {
            assertTrue("SizeTokens scale must increase monotonically", sizes[i] > sizes[i - 1])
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
            Triple("State.Loading.light", false, ColorTokens.State.LoadingLight),
            Triple("State.Loading.dark", true, ColorTokens.State.LoadingDark),
            Triple("State.Empty.light", false, ColorTokens.State.EmptyLight),
            Triple("State.Empty.dark", true, ColorTokens.State.EmptyDark),
            Triple("State.Partial.light", false, ColorTokens.State.PartialLight),
            Triple("State.Partial.dark", true, ColorTokens.State.PartialDark),
            Triple("State.Stale.light", false, ColorTokens.State.StaleLight),
            Triple("State.Stale.dark", true, ColorTokens.State.StaleDark),
            Triple("State.Error.light", false, ColorTokens.State.ErrorLight),
            Triple("State.Error.dark", true, ColorTokens.State.ErrorDark),
            Triple("State.NeedsPermission.light", false, ColorTokens.State.NeedsPermissionLight),
            Triple("State.NeedsPermission.dark", true, ColorTokens.State.NeedsPermissionDark),
            Triple("State.NeedsLogin.light", false, ColorTokens.State.NeedsLoginLight),
            Triple("State.NeedsLogin.dark", true, ColorTokens.State.NeedsLoginDark),
            Triple("State.Offline.light", false, ColorTokens.State.OfflineLight),
            Triple("State.Offline.dark", true, ColorTokens.State.OfflineDark),
            Triple("State.Unsupported.light", false, ColorTokens.State.UnsupportedLight),
            Triple("State.Unsupported.dark", true, ColorTokens.State.UnsupportedDark)
        )
        for ((name, isDark, pair) in statePairs) {
            assertWcagAa(name, pair)
            val compactDescColor = ColorTokens.State.compactDescriptionColor(isDark = isDark)
            assertWcagAaColors(
                label = "$name.compactDescription",
                fg = compactDescColor,
                bg = pair.container
            )
        }

        // 地图拥挤度三档容器色组同样满足 WCAG AA >= 4.5:1
        val crowdPairs = listOf(
            "Map.CrowdLow.light" to MapSurfaceTokens.CrowdLowPairLight,
            "Map.CrowdLow.dark" to MapSurfaceTokens.CrowdLowPairDark,
            "Map.CrowdMedium.light" to MapSurfaceTokens.CrowdMediumPairLight,
            "Map.CrowdMedium.dark" to MapSurfaceTokens.CrowdMediumPairDark,
            "Map.CrowdHigh.light" to MapSurfaceTokens.CrowdHighPairLight,
            "Map.CrowdHigh.dark" to MapSurfaceTokens.CrowdHighPairDark
        )
        for ((name, pair) in crowdPairs) {
            assertWcagAa(name, pair)
        }
    }

    @Test
    fun defaultLightAndDarkColorSchemesSatisfyWcagAaContrastRatio() {
        assertWcagAaCoreScheme(
            schemeName = "DefaultLightColorScheme",
            scheme = DefaultLightColorScheme,
            checkSecondaryAndTertiary = false
        )

        assertEquals(ColorTokens.OnDarkAccentInk, DefaultDarkColorScheme.onPrimary)
        assertEquals(ColorTokens.OnDangerDark, DefaultDarkColorScheme.onError)
        assertWcagAaCoreScheme(
            schemeName = "DefaultDarkColorScheme",
            scheme = DefaultDarkColorScheme,
            checkSecondaryAndTertiary = true
        )
    }

    @Test
    fun allFifteenPresetDarkSeedColorSchemesAndBoundarySeedsSatisfyWcagAa() {
        assertEquals(15, PresetThemePalette.entries.size)
        for (preset in PresetThemePalette.entries) {
            val style = preset.recommendedStyle ?: UiDesignStyle.FLUTTER_M3
            val scheme = buildSeedColorScheme(
                seedArgb = preset.seedArgb,
                darkTheme = true,
                hasCustomWallpaper = false,
                uiDesignStyle = style
            )
            assertWcagAaCoreScheme(
                schemeName = "DarkSeed.${preset.key}",
                scheme = scheme,
                checkSecondaryAndTertiary = true
            )
        }

        // 极端与临界相对亮度自定义种子同样保证 primary/onPrimary 与 secondary/onSecondary >= 4.5:1
        val boundarySeeds = listOf(
            0xFFFF0000L,
            0xFF00FF00L,
            0xFF0000FFL,
            0xFFFFFF00L,
            0xFF00FFFFL,
            0xFFFF00FFL,
            0xFF000000L,
            0xFFFFFFFFL,
            0xFF7C3AEDL,
            0xFF4338CAL,
            0xFF64748BL,
            0xFF053968L
        )
        for (seed in boundarySeeds) {
            val scheme = buildSeedColorScheme(seedArgb = seed, darkTheme = true)
            assertWcagAaColors("BoundaryDark(0x${seed.toString(16)}).primary", scheme.onPrimary, scheme.primary)
            assertWcagAaColors("BoundaryDark(0x${seed.toString(16)}).secondary", scheme.onSecondary, scheme.secondary)
            assertWcagAaColors("BoundaryDark(0x${seed.toString(16)}).error", scheme.onError, scheme.error)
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

    private fun assertWcagAaCoreScheme(
        schemeName: String,
        scheme: ColorScheme,
        checkSecondaryAndTertiary: Boolean
    ) {
        assertWcagAaColors("$schemeName.primary", scheme.onPrimary, scheme.primary)
        assertWcagAaColors("$schemeName.primaryContainer", scheme.onPrimaryContainer, scheme.primaryContainer)
        assertWcagAaColors("$schemeName.error", scheme.onError, scheme.error)
        assertWcagAaColors("$schemeName.errorContainer", scheme.onErrorContainer, scheme.errorContainer)
        assertWcagAaColors("$schemeName.surface", scheme.onSurface, scheme.surface)
        assertWcagAaColors("$schemeName.surfaceVariantText", scheme.onSurfaceVariant, scheme.surface)
        assertWcagAaColors("$schemeName.background", scheme.onBackground, scheme.background)
        if (checkSecondaryAndTertiary) {
            assertWcagAaColors("$schemeName.secondary", scheme.onSecondary, scheme.secondary)
            assertWcagAaColors("$schemeName.secondaryContainer", scheme.onSecondaryContainer, scheme.secondaryContainer)
            assertWcagAaColors("$schemeName.tertiary", scheme.onTertiary, scheme.tertiary)
            assertWcagAaColors("$schemeName.tertiaryContainer", scheme.onTertiaryContainer, scheme.tertiaryContainer)
        }
    }

    private fun assertWcagAa(label: String, pair: SemanticColorPair) {
        assertWcagAaColors(label = label, fg = pair.onContainer, bg = pair.container)
    }

    private fun assertWcagAaColors(label: String, fg: Color, bg: Color) {
        val ratio = contrastRatio(fg, bg)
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
