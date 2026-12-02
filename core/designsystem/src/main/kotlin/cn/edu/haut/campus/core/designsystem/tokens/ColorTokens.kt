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

    // --- 通用光学纯色与阴影墨色（供组件层替代裸 Color.White / Color.Black） ---
    val PureWhite = Color(0xFFFFFFFF)
    val ElevationShadowInk = Color(0xFF000000)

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

        /**
         * 紧凑状态卡片（`CampusCompactStateCard` / `CampusStateBanner`）说明正文色：
         * 在全部 9 种浅色与深色语义容器底色上对比度均 >= 8.4:1（满足 WCAG AA >= 4.5:1）。
         */
        fun compactDescriptionColor(isDark: Boolean): Color =
            if (isDark) Text2Dark else Text2Light
    }
}

/**
 * 地图室外底图、路线导航、拥挤度三档与室内楼层平面图语义色板。
 *
 * 供 `:feature:map` 等地图与空间可视化模块直接引用，替代 Canvas 与叠层中的硬编码色值。
 */
object MapSurfaceTokens {
    // --- 室外底图与地物 ---
    val CanvasBgLight = ColorTokens.Map.CanvasBgLight
    val CanvasBgDark = ColorTokens.Map.CanvasBgDark
    val WarmPaperBgLight = Color(0xFFF2EFE9)
    val WarmPaperBgDark = Color(0xFF0F151E)
    val SatelliteOverlayScrim = Color(0x6E0B1018)

    val CampusBoundaryLight = ColorTokens.Map.CampusBoundaryLight
    val CampusBoundaryDark = ColorTokens.Map.CampusBoundaryDark
    val CampusGroundLight = Color(0xFFF5F6F8)
    val CampusGroundDark = Color(0xFF131B26)
    val PlazaLight = Color(0xFFEFF2F6)
    val PlazaDark = Color(0xFF192230)

    val GreenSpaceLight = Color(0xFFDCFCE7)
    val GreenSpaceDark = Color(0xFF112920)
    val WaterBodyLight = Color(0xFFBAE6FD)
    val WaterBodyDark = Color(0xFF0E2E47)
    val WaterStrokeLight = Color(0xFF38BDF8)
    val WaterStrokeDark = Color(0xFF0284C7)
    val SportsFieldLight = Color(0xFFFFEDD5)
    val SportsFieldDark = Color(0xFF2D1F18)
    val SportsFieldStrokeLight = Color(0xFFFB923C)
    val SportsFieldStrokeDark = Color(0xFFD97706)

    val RoadCasingLight = Color(0xFFCBD5E1)
    val RoadCasingDark = Color(0xFF0B1017)
    val RoadCoreLight = Color(0xFFFFFFFF)
    val RoadCoreDark = Color(0xFF283446)

    val BuildingShadowLight = Color(0x1E0F172A)
    val BuildingShadowDark = Color(0x45000000)
    val BuildingFillLight = Color(0xFFE2E8F0)
    val BuildingFillDark = Color(0xFF222D3D)
    val BuildingStrokeLight = Color(0xFF94A3B8)
    val BuildingStrokeDark = Color(0xFF475569)
    val BuildingSelectedFillLight = Color(0xFFBAE6FD)
    val BuildingSelectedFillDark = Color(0xFF15385C)
    val BuildingSelectedStrokeLight = Color(0xFF0284C7)
    val BuildingSelectedStrokeDark = Color(0xFF38BDF8)

    val ZoneFill = Color(0x4438BDF8)
    val ZoneDraftFill = Color(0x280EA5E9)
    val ZoneStroke = Color(0xFF0284C7)
    val ZoneInactiveStroke = Color(0x55053968)

    val LabelMutedLight = Color(0xFF475569)
    val LabelMutedDark = Color(0xFF94A3B8)
    val ScaleBarLight = Color(0xFF475569)
    val ScaleBarDark = Color(0xFF94A3B8)

    // --- 路线、起终点与回放高亮 ---
    val RoutePrimaryLight = Color(0xFF0284C7)
    val RoutePrimaryDark = Color(0xFF38BDF8)
    val RouteCoreDeep = Color(0xFF004B8D)
    val RouteHighlight = Color(0xFF0EA5E9)
    val RouteAlternate = Color(0xFFD97706)
    val RouteStart = Color(0xFF7C3AED)
    val RouteEnd = Color(0xFFDC2626)
    val RoutePlayback = Color(0xFFDC2626)
    val CurrentLocationHalo = Color(0x44F97316)
    val CurrentLocationCore = Color(0xFFEA580C)

    // --- 拥挤度 / 负载语义三档（绿 / 黄 / 红） ---
    val CrowdLowLight = ColorTokens.SuccessLight
    val CrowdLowDark = ColorTokens.SuccessDark
    val CrowdMediumLight = ColorTokens.WarnLight
    val CrowdMediumDark = ColorTokens.WarnDark
    val CrowdHighLight = ColorTokens.DangerLight
    val CrowdHighDark = ColorTokens.DangerDark

    val CrowdLowPairLight = SemanticColorPair(
        container = ColorTokens.SuccessContainerLight,
        onContainer = ColorTokens.OnSuccessContainerLight,
        border = Color(0xFF86EFAC)
    )
    val CrowdLowPairDark = SemanticColorPair(
        container = ColorTokens.SuccessSoftDark,
        onContainer = ColorTokens.OnSuccessContainerDark,
        border = Color(0xFF166534)
    )
    val CrowdMediumPairLight = ColorTokens.Provenance.EstimatedLight
    val CrowdMediumPairDark = ColorTokens.Provenance.EstimatedDark
    val CrowdHighPairLight = ColorTokens.State.ErrorLight
    val CrowdHighPairDark = ColorTokens.State.ErrorDark

    // --- 室内楼层平面图（底色 / 网格 / 墙体 / 路径 / 功能房间分类） ---
    val IndoorFloorBgLight = Color(0xFFF8FAFC)
    val IndoorFloorBgDark = Color(0xFF0C121B)
    val IndoorGridLineLight = Color(0xFFE2E8F0)
    val IndoorGridLineDark = Color(0xFF182232)
    val IndoorShellFillLight = Color(0xFFF1F5F9)
    val IndoorShellFillDark = Color(0xFF151E2B)
    val IndoorWallStrokeLight = Color(0xFF475569)
    val IndoorWallStrokeDark = Color(0xFF64748B)
    val IndoorShadowLight = Color(0x180F172A)
    val IndoorShadowDark = Color(0x55000000)
    val IndoorCorridorLight = Color(0xFFF8FAFC)
    val IndoorCorridorDark = Color(0xFF121A26)

    val IndoorRoomDefaultFillLight = Color(0xFFE2E8F0)
    val IndoorRoomDefaultFillDark = Color(0xFF1D2736)
    val IndoorRoomDefaultStrokeLight = Color(0xFF94A3B8)
    val IndoorRoomDefaultStrokeDark = Color(0xFF475569)
    val IndoorRoomSelectedFillLight = Color(0xFFF97316)
    val IndoorRoomSelectedFillDark = Color(0xFFEA580C)
    val IndoorRoomSelectedStrokeLight = Color(0xFFC2410C)
    val IndoorRoomSelectedStrokeDark = Color(0xFFFB923C)

    val IndoorClassroomFillLight = Color(0xFFDBEAFE)
    val IndoorClassroomFillDark = Color(0xFF16325B)
    val IndoorClassroomStrokeLight = Color(0xFF3B82F6)
    val IndoorClassroomStrokeDark = Color(0xFF60A5FA)

    val IndoorLabFillLight = Color(0xFFD1FAE5)
    val IndoorLabFillDark = Color(0xFF11382C)
    val IndoorLabStrokeLight = Color(0xFF10B981)
    val IndoorLabStrokeDark = Color(0xFF34D399)

    val IndoorOfficeFillLight = Color(0xFFFEF3C7)
    val IndoorOfficeFillDark = Color(0xFF382813)
    val IndoorOfficeStrokeLight = Color(0xFFF59E0B)
    val IndoorOfficeStrokeDark = Color(0xFFFBBF24)

    val IndoorStairsFillLight = Color(0xFFEDE9FE)
    val IndoorStairsFillDark = Color(0xFF2B1C4E)
    val IndoorStairsStrokeLight = Color(0xFF7C3AED)
    val IndoorStairsStrokeDark = Color(0xFFA78BFA)

    val IndoorRestroomFillLight = Color(0xFFCFFAFE)
    val IndoorRestroomFillDark = Color(0xFF103344)
    val IndoorRestroomStrokeLight = Color(0xFF0891B2)
    val IndoorRestroomStrokeDark = Color(0xFF22D3EE)

    val IndoorPathLight = Color(0xFF0284C7)
    val IndoorPathDark = Color(0xFF38BDF8)
    val IndoorPathCasingLight = Color(0xFFFFFFFF)
    val IndoorPathCasingDark = Color(0xFF0C121B)

    fun warmPaperBg(isDark: Boolean): Color = if (isDark) WarmPaperBgDark else WarmPaperBgLight
    fun campusGround(isDark: Boolean): Color = if (isDark) CampusGroundDark else CampusGroundLight
    fun plaza(isDark: Boolean): Color = if (isDark) PlazaDark else PlazaLight
    fun greenSpace(isDark: Boolean): Color = if (isDark) GreenSpaceDark else GreenSpaceLight
    fun waterBody(isDark: Boolean): Color = if (isDark) WaterBodyDark else WaterBodyLight
    fun waterStroke(isDark: Boolean): Color = if (isDark) WaterStrokeDark else WaterStrokeLight
    fun sportsField(isDark: Boolean): Color = if (isDark) SportsFieldDark else SportsFieldLight
    fun sportsFieldStroke(isDark: Boolean): Color = if (isDark) SportsFieldStrokeDark else SportsFieldStrokeLight
    fun roadCasing(isDark: Boolean): Color = if (isDark) RoadCasingDark else RoadCasingLight
    fun roadCore(isDark: Boolean): Color = if (isDark) RoadCoreDark else RoadCoreLight
    fun buildingShadow(isDark: Boolean): Color = if (isDark) BuildingShadowDark else BuildingShadowLight
    fun buildingFill(isDark: Boolean, selected: Boolean = false): Color = when {
        selected -> if (isDark) BuildingSelectedFillDark else BuildingSelectedFillLight
        else -> if (isDark) BuildingFillDark else BuildingFillLight
    }
    fun buildingStroke(isDark: Boolean, selected: Boolean = false): Color = when {
        selected -> if (isDark) BuildingSelectedStrokeDark else BuildingSelectedStrokeLight
        else -> if (isDark) BuildingStrokeDark else BuildingStrokeLight
    }
    fun routePrimary(isDark: Boolean): Color = if (isDark) RoutePrimaryDark else RoutePrimaryLight
    fun indoorFloorBg(isDark: Boolean): Color = if (isDark) IndoorFloorBgDark else IndoorFloorBgLight
    fun indoorGridLine(isDark: Boolean): Color = if (isDark) IndoorGridLineDark else IndoorGridLineLight
    fun indoorShellFill(isDark: Boolean): Color = if (isDark) IndoorShellFillDark else IndoorShellFillLight
    fun indoorWallStroke(isDark: Boolean): Color = if (isDark) IndoorWallStrokeDark else IndoorWallStrokeLight
    fun indoorShadow(isDark: Boolean): Color = if (isDark) IndoorShadowDark else IndoorShadowLight
    fun indoorCorridor(isDark: Boolean): Color = if (isDark) IndoorCorridorDark else IndoorCorridorLight
    fun indoorPath(isDark: Boolean): Color = if (isDark) IndoorPathDark else IndoorPathLight
    fun indoorPathCasing(isDark: Boolean): Color = if (isDark) IndoorPathCasingDark else IndoorPathCasingLight
    fun scaleBar(isDark: Boolean): Color = if (isDark) ScaleBarDark else ScaleBarLight
    fun crowdLow(isDark: Boolean): Color = if (isDark) CrowdLowDark else CrowdLowLight
    fun crowdMedium(isDark: Boolean): Color = if (isDark) CrowdMediumDark else CrowdMediumLight
    fun crowdHigh(isDark: Boolean): Color = if (isDark) CrowdHighDark else CrowdHighLight
}

/**
 * 校园建筑分类、社区/社团/竞赛标签与色轮辅助语义色板。
 *
 * 供 `:feature:map`、`:feature:settings`（含校园社区中心/主题调色盘）等模块直接复用，消除业务层硬编码色。
 */
object CategoryColorTokens {
    // --- 建筑分类语义色 ---
    val TeachingLight = Color(0xFF2563EB)
    val TeachingDark = Color(0xFF60A5FA)
    val DormitoryLight = Color(0xFF7C3AED)
    val DormitoryDark = Color(0xFFA78BFA)
    val DiningLight = Color(0xFFEA580C)
    val DiningDark = Color(0xFFFB923C)
    val LibraryLight = Color(0xFF059669)
    val LibraryDark = Color(0xFF34D399)
    val SportsLight = Color(0xFFD97706)
    val SportsDark = Color(0xFFFBBF24)
    val MedicalLight = Color(0xFFDC2626)
    val MedicalDark = Color(0xFFF87171)
    val ServiceLight = Color(0xFF0891B2)
    val ServiceDark = Color(0xFF22D3EE)
    val LabLight = Color(0xFF0284C7)
    val LabDark = Color(0xFF38BDF8)
    val GateLight = Color(0xFF475569)
    val GateDark = Color(0xFF94A3B8)

    // --- 社区 / 社团 / 竞赛标签语义色 ---
    val TechBlueLight = Color(0xFF2563EB)
    val TechBlueDark = Color(0xFF60A5FA)
    val ElectronicsCyanLight = Color(0xFF0284C7)
    val ElectronicsCyanDark = Color(0xFF38BDF8)
    val ArtPinkLight = Color(0xFFDB2777)
    val ArtPinkDark = Color(0xFFF472B6)
    val AcademicPurpleLight = Color(0xFF7C3AED)
    val AcademicPurpleDark = Color(0xFFA78BFA)
    val SportsEmeraldLight = Color(0xFF059669)
    val SportsEmeraldDark = Color(0xFF34D399)
    val VolunteerAmberLight = Color(0xFFD97706)
    val VolunteerAmberDark = Color(0xFFFBBF24)
    val InnovationOrangeLight = Color(0xFFEA580C)
    val InnovationOrangeDark = Color(0xFFFB923C)

    // --- 室内图例与状态点色 ---
    val LegendClassroomBlue = Color(0xFF3B82F6)
    val LegendAvailableGreen = Color(0xFF10B981)

    // --- 主题色相滑块与液态预览渐变停靠点 ---
    val HueSpectrumStops: List<Color> = listOf(
        Color(0xFFFF0000),
        Color(0xFFFFFF00),
        Color(0xFF00FF00),
        Color(0xFF00FFFF),
        Color(0xFF0000FF),
        Color(0xFFFF00FF),
        Color(0xFFFF0000)
    )
    val LiquidPreviewStops: List<Color> = listOf(
        Color(0xFF38BDF8),
        Color(0xFF818CF8),
        Color(0xFF2DD4BF)
    )

    fun teaching(isDark: Boolean): Color = if (isDark) TeachingDark else TeachingLight
    fun dormitory(isDark: Boolean): Color = if (isDark) DormitoryDark else DormitoryLight
    fun dining(isDark: Boolean): Color = if (isDark) DiningDark else DiningLight
    fun library(isDark: Boolean): Color = if (isDark) LibraryDark else LibraryLight
    fun sports(isDark: Boolean): Color = if (isDark) SportsDark else SportsLight
    fun medical(isDark: Boolean): Color = if (isDark) MedicalDark else MedicalLight
    fun service(isDark: Boolean): Color = if (isDark) ServiceDark else ServiceLight
    fun lab(isDark: Boolean): Color = if (isDark) LabDark else LabLight
    fun gate(isDark: Boolean): Color = if (isDark) GateDark else GateLight

    fun techBlue(isDark: Boolean): Color = if (isDark) TechBlueDark else TechBlueLight
    fun electronicsCyan(isDark: Boolean): Color = if (isDark) ElectronicsCyanDark else ElectronicsCyanLight
    fun artPink(isDark: Boolean): Color = if (isDark) ArtPinkDark else ArtPinkLight
    fun academicPurple(isDark: Boolean): Color = if (isDark) AcademicPurpleDark else AcademicPurpleLight
    fun sportsEmerald(isDark: Boolean): Color = if (isDark) SportsEmeraldDark else SportsEmeraldLight
    fun volunteerAmber(isDark: Boolean): Color = if (isDark) VolunteerAmberDark else VolunteerAmberLight
    fun innovationOrange(isDark: Boolean): Color = if (isDark) InnovationOrangeDark else InnovationOrangeLight
}
