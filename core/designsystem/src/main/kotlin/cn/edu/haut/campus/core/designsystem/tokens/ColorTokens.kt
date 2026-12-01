package cn.edu.haut.campus.core.designsystem.tokens

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * 成对的容器色、前景色与描边色语义色组，保证浅色与深色模式均可直接取用。
 */
@Immutable
data class SemanticColorPair(
    val container: Color,
    val onContainer: Color,
    val border: Color,
    val accent: Color = onContainer
)

/**
 * 全局颜色设计 Token。
 *
 * 全模块所有原始色值集中于此，禁止在 `theme/` 与 `components/` 中散落 `Color(0x...)` 魔法值。
 * 工大蓝品牌主色精确锁定校徽深蓝 `#053968`（#14 回归红线）。
 */
object ColorTokens {

    // --- 品牌主色：工大校徽深蓝 #053968 ---
    const val HautBlueSeedArgb: Long = 0xFF053968L
    const val HautBlueRgbMask: Long = 0x053968L
    const val FallbackAccentSeedArgb: Long = 0xFF0EA5E9L

    val BrandLight = Color(0xFF053968)
    val BrandHoverLight = Color(0xFF042D52)
    val BrandSoftLight = Color(0xFFEAF3FF)
    val BrandBorderLight = Color(0xFFC2DDFB)
    val BrandOnContainerLight = Color(0xFF004C99)

    val BrandDark = Color(0xFF479BFF)
    val BrandSoftDark = Color(0xFF192D4B)
    val BrandBorderDark = Color(0xFF2B4C7E)
    val BrandOnContainerDark = Color(0xFFD8EBFF)

    // --- 语义色：成功 / 警告 / 危险 / 信息 ---
    val SuccessLight = Color(0xFF16A34A)
    val SuccessSoftLight = Color(0xFFEAF7EE)
    val SuccessContainerLight = Color(0xFFDCFCE7)
    val OnSuccessContainerLight = Color(0xFF15803D)

    val SuccessDark = Color(0xFF34D399)
    val OnSuccessDark = Color(0xFF052E16)
    val SuccessSoftDark = Color(0xFF133324)
    val SuccessContainerSeedDark = Color(0xFF103121)
    val OnSuccessContainerDark = Color(0xFF6EE7B7)
    val OnSuccessContainerSeedDark = Color(0xFFD1FAE5)

    val WarnLight = Color(0xFFD97706)
    val WarnSoftLight = Color(0xFFFEF3C7)
    val OnWarnContainerLight = Color(0xFFB45309)

    val WarnDark = Color(0xFFFBBF24)
    val WarnSoftDark = Color(0xFF382812)

    val DangerLight = Color(0xFFDC2626)
    val DangerSoftLight = Color(0xFFFEE2E2)
    val OnDangerContainerLight = Color(0xFFB91C1C)

    val DangerDark = Color(0xFFF87171)
    val OnDangerDark = Color(0xFF450A0A)
    val DangerSoftDark = Color(0xFF3B1A1E)
    val DangerContainerSeedDark = Color(0xFF3B1A1F)
    val OnDangerContainerDark = Color(0xFFFCA5A5)
    val OnDangerContainerSeedDark = Color(0xFFFEE2E2)

    val InfoLight = Color(0xFF0284C7)
    val InfoContainerLight = Color(0xFFE0F2FE)
    val OnInfoContainerLight = Color(0xFF075985)

    val InfoDark = Color(0xFF38BDF8)
    val OnInfoDark = Color(0xFF082F49)
    val InfoContainerDark = Color(0xFF162C40)
    val OnInfoContainerDark = Color(0xFFD6F0FF)

    // --- 浅色中性表面体系 ---
    val BgLight = Color(0xFFF5F7FA)
    val CardLight = Color(0xFFFFFFFF)
    val WellLight = Color(0xFFF2F5F9)
    val SidebarLight = Color(0xFFF8FAFC)
    val SurfaceContainerHighLight = Color(0xFFF8FAFC)
    val SurfaceContainerHighestLight = Color(0xFFEEF2F7)
    val BorderLight = Color(0xFFE8ECF2)
    val BorderStrongLight = Color(0xFFD8E0EA)
    val TextLight = Color(0xFF0F172A)
    val Text2Light = Color(0xFF334155)
    val MutedLight = Color(0xFF64748B)

    // --- 四层递进式深色表面体系 ---
    val BgDark = Color(0xFF0D1117)
    val CardDark = Color(0xFF161B22)
    val WellDark = Color(0xFF1F2631)
    val ElevatedPillDark = Color(0xFF262F3D)
    val SidebarDark = Color(0xFF11161E)
    val SurfaceContainerHighDark = Color(0xFF212834)
    val BorderDark = Color(0xFF283140)
    val BorderStrongDark = Color(0xFF384457)
    val TextDark = Color(0xFFF1F5F9)
    val Text2Dark = Color(0xFFCBD5E1)
    val MutedDark = Color(0xFF94A3B8)
    val OnDarkAccentInk = Color(0xFF09111E)

    // --- 风格专属底色与光晕 ---
    val CreamCardLight = Color(0xFFFFFDF9)
    val CreamWellLight = Color(0xFFF7F2EA)
    val CreamBgLight = Color(0xFFFAF6F0)
    val CreamBorderLight = Color(0xFFEDE3D5)
    val CreamBorderStrongLight = Color(0xFFE2D5C3)
    val CreamCardBorderBaseLight = Color(0xFFEBDCCB)
    val CreamCourseBaseLight = Color(0xFFFFFDF8)
    val CreamAmbientWarmTint = Color(0xFFFDE68A)
    val FreshCourseBaseLight = Color(0xFFFAFFFD)

    // --- 壁纸底幕与 Liquid Glass 光学色 ---
    val WallpaperBackdropLight = Color(0xFFF3F7FC)
    val WallpaperBackdropDark = Color(0xFF0A0F18)
    val LiquidAmbientBaseLight = Color(0xFFEEF5FC)
    val LiquidAmbientBaseDark = Color(0xFF0A101C)
    val LiquidDialogBaseLight = Color(0xFFFAFCFF)
    val LiquidDialogBaseDark = Color(0xFF141D2B)
    val LiquidGlassDarkFloor = Color(0xFF151E2E)
    val LiquidGlassDarkNestedFloor = Color(0xFF1D273A)
    val LiquidGlassLightLift = Color(0xFFFCFEFF)
    val LiquidRimSideShadeLight = Color(0xFF1E293B)
    val LiquidRimSideShadeDark = Color(0xFF060A12)
    val LiquidSwitchTrackOff = Color(0xFF788296)
    val LiquidSwitchThumbDark = Color(0xFFF8FAFC)
    val SegmentedTrackDark = Color(0xFF10151D)
    val SegmentedTrackGlassDark = Color(0xFF0E1520)

    // --- 预设调色板种子色 ---
    object PaletteSeeds {
        const val HautBlue: Long = HautBlueSeedArgb
        const val MintBreeze: Long = 0xFF10B981L
        const val SkySoda: Long = 0xFF0EA5E9L
        const val PeachOolong: Long = 0xFFF472B6L
        const val MatchaCream: Long = 0xFF22C55EL
        const val LavenderMist: Long = 0xFF8B5CF6L
        const val PomeloSun: Long = 0xFFFB7185L
        const val LiquidGlass: Long = 0xFF0EA5E9L
        const val PineTeal: Long = 0xFF0D9488L
        const val JadeGreen: Long = 0xFF16A34AL
        const val AmberGold: Long = 0xFFD97706L
        const val CoralRed: Long = 0xFFE11D48L
        const val IrisPurple: Long = 0xFF7C3AEDL
        const val SakuraPink: Long = 0xFFDB2777L
        const val SlateInk: Long = 0xFF334155L

        val DefaultSystemFallbackSwatches: List<Long> = listOf(
            0xFF0EA5E9L,
            0xFF6366F1L,
            0xFF0D9488L,
            0xFF7C3AEDL,
            HautBlueSeedArgb
        )

        val DefaultBitmapFallbackSwatches: List<Long> = listOf(
            0xFF0EA5E9L,
            HautBlueSeedArgb,
            0xFF0D9488L
        )

        val MeshFallbackSwatches: List<Long> = listOf(
            0xFF0EA5E9L,
            0xFF6366F1L,
            0xFF14B8A6L,
            0xFF8B5CF6L,
            0xFF38BDF8L
        )
    }

    // --- 课程色板 ---
    val CourseSwatchesArgb: List<Long> = listOf(
        0xFF10B981L, // 薄荷晨风
        0xFF0EA5E9L, // 晴空苏打
        0xFFF472B6L, // 白桃乌龙
        0xFF8B5CF6L, // 海盐香芋
        0xFF22C55EL, // 抹茶奶盖
        0xFFFB7185L, // 西柚暖阳
        0xFF0D9488L, // 松石青
        0xFF2563EBL, // 经典蓝
        0xFF7C3AEDL, // 学院紫
        0xFFEA580CL, // 暖阳橙
        0xFFDB2777L, // 樱花粉
        0xFF4F46E5L, // 靛青蓝
    )

    // --- 地图语义色彩 ---
    object Map {
        val CanvasBgLight = Color(0xFFEEF4FA)
        val CanvasBgDark = Color(0xFF0F172A)
        val CampusBoundaryLight = Color(0xFFF6F9FC)
        val CampusBoundaryDark = Color(0xFF152033)
        val GreenSpaceLight = Color(0xFFDDF3E4)
        val GreenSpaceDark = Color(0xFF132F25)
        val WaterBodyLight = Color(0xFFCFEAFE)
        val WaterBodyDark = Color(0xFF112E48)
        val SportsFieldLight = Color(0xFFD1FAE5)
        val SportsFieldDark = Color(0xFF1E3A2F)
        val RoadCasingLight = Color(0xFFD6E0EB)
        val RoadCasingDark = Color(0xFF1E293B)
        val RoadCoreLight = Color(0xFFFFFFFF)
        val RoadCoreDark = Color(0xFF334155)
        val BuildingShadowLight = Color(0x240F172A)
        val BuildingShadowDark = Color(0x66000000)
        val IndoorFloorPlateLight = Color(0xFFF8FAFC)
        val IndoorFloorPlateDark = Color(0xFF162032)
        val IndoorCorridorLight = Color(0xFFEFF4F9)
        val IndoorCorridorDark = Color(0xFF1E293B)
    }

    // --- ProvenanceBadge 语义色组（全部满足 WCAG AA >= 4.5:1 前景/背景对比度） ---
    object Provenance {
        val OfficialLight = SemanticColorPair(
            container = Color(0xFFE6F0FA),
            onContainer = Color(0xFF053968),
            border = Color(0xFF9AC0E5)
        )
        val OfficialDark = SemanticColorPair(
            container = Color(0xFF132A46),
            onContainer = Color(0xFF93C5FD),
            border = Color(0xFF2D5482)
        )

        val DerivedLight = SemanticColorPair(
            container = Color(0xFFE8EDFF),
            onContainer = Color(0xFF2B3F9E),
            border = Color(0xFFB3C2F7)
        )
        val DerivedDark = SemanticColorPair(
            container = Color(0xFF1E2547),
            onContainer = Color(0xFFA5B4FC),
            border = Color(0xFF3E4B8A)
        )

        val EstimatedLight = SemanticColorPair(
            container = Color(0xFFFEF3C7),
            onContainer = Color(0xFF92400E),
            border = Color(0xFFF5C96B)
        )
        val EstimatedDark = SemanticColorPair(
            container = Color(0xFF38270D),
            onContainer = Color(0xFFFCD34D),
            border = Color(0xFF6B4C1A)
        )

        val UserReportedLight = SemanticColorPair(
            container = Color(0xFFCCFBF1),
            onContainer = Color(0xFF0F5D56),
            border = Color(0xFF7AD9C9)
        )
        val UserReportedDark = SemanticColorPair(
            container = Color(0xFF103330),
            onContainer = Color(0xFF5EEAD4),
            border = Color(0xFF236660)
        )

        val PredictedLight = SemanticColorPair(
            container = Color(0xFFF3E8FF),
            onContainer = Color(0xFF6B21A8),
            border = Color(0xFFD1B3F5)
        )
        val PredictedDark = SemanticColorPair(
            container = Color(0xFF2E1A47),
            onContainer = Color(0xFFD8B4FE),
            border = Color(0xFF5A3685)
        )

        val SimulatedLight = SemanticColorPair(
            container = Color(0xFFFCE7F3),
            onContainer = Color(0xFF9D174D),
            border = Color(0xFFF0A6CE)
        )
        val SimulatedDark = SemanticColorPair(
            container = Color(0xFF3D162C),
            onContainer = Color(0xFFF9A8D4),
            border = Color(0xFF782C58)
        )

        val StaleLight = SemanticColorPair(
            container = Color(0xFFF1F5F9),
            onContainer = Color(0xFF475569),
            border = Color(0xFFCBD5E1)
        )
        val StaleDark = SemanticColorPair(
            container = Color(0xFF252D3A),
            onContainer = Color(0xFFCBD5E1),
            border = Color(0xFF475569)
        )

        val UnverifiedLight = SemanticColorPair(
            container = Color(0xFFFFEDD5),
            onContainer = Color(0xFF9A3412),
            border = Color(0xFFF5B57B)
        )
        val UnverifiedDark = SemanticColorPair(
            container = Color(0xFF3E1F10),
            onContainer = Color(0xFFFDBA74),
            border = Color(0xFF7A3E1D)
        )
    }

    // --- 统一状态矩阵语义色组 ---
    object State {
        val LoadingLight = SemanticColorPair(
            container = BrandSoftLight,
            onContainer = BrandLight,
            border = BrandBorderLight
        )
        val LoadingDark = SemanticColorPair(
            container = BrandSoftDark,
            onContainer = BrandDark,
            border = BrandBorderDark
        )

        val EmptyLight = SemanticColorPair(
            container = WellLight,
            onContainer = Text2Light,
            border = BorderStrongLight
        )
        val EmptyDark = SemanticColorPair(
            container = WellDark,
            onContainer = Text2Dark,
            border = BorderStrongDark
        )

        val PartialLight = Provenance.EstimatedLight
        val PartialDark = Provenance.EstimatedDark

        val StaleLight = Provenance.StaleLight
        val StaleDark = Provenance.StaleDark

        val ErrorLight = SemanticColorPair(
            container = DangerSoftLight,
            onContainer = OnDangerContainerLight,
            border = Color(0xFFFCA5A5)
        )
        val ErrorDark = SemanticColorPair(
            container = DangerSoftDark,
            onContainer = OnDangerContainerDark,
            border = Color(0xFF7F1D1D)
        )

        val NeedsPermissionLight = Provenance.UnverifiedLight
        val NeedsPermissionDark = Provenance.UnverifiedDark

        val NeedsLoginLight = SemanticColorPair(
            container = InfoContainerLight,
            onContainer = OnInfoContainerLight,
            border = Color(0xFF93C5FD)
        )
        val NeedsLoginDark = SemanticColorPair(
            container = InfoContainerDark,
            onContainer = InfoDark,
            border = Color(0xFF255075)
        )

        val OfflineLight = SemanticColorPair(
            container = Color(0xFFEEF2F7),
            onContainer = Color(0xFF334155),
            border = Color(0xFFCBD5E1)
        )
        val OfflineDark = SemanticColorPair(
            container = Color(0xFF1F2735),
            onContainer = Color(0xFFCBD5E1),
            border = Color(0xFF3E4C63)
        )

        val UnsupportedLight = Provenance.PredictedLight
        val UnsupportedDark = Provenance.PredictedDark
    }
}
