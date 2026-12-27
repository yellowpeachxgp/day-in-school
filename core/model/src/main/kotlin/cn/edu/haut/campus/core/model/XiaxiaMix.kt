package cn.edu.haut.campus.core.model

/** 外观叠加在现有主题之上，关闭后还原原来的配色、壁纸和材质。 */
enum class XiaxiaSkin(val title: String, val description: String) {
    BASE("原有外观", "使用下方的界面风格和配色"),
    INK("墨晶", "深墨底色、银灰卡面与荧绿卡槽"),
    GEOMETRY("几何版画", "钴蓝、几何色块与直角边线"),
    ICE("冰蓝拟物", "冰蓝高光与内嵌轮廓"),
    MONO("黑白极简", "单色平面与细分隔线"),
    SOFT("新拟物", "雾灰底色与柔和浮雕"),
    BRUTAL("新粗野主义", "明黄、粗描边与硬投影"),
    HALO("弥散光", "紫罗兰光晕与柔和边缘"),
    GLOW("浮光", "琥珀渐光与暖色玻璃"),
    BAUHAUS("包豪斯", "几何原色与不对称切角"),
    CLAY("黏土", "桃粉色与圆润厚边"),
    CYBER("赛博朋克", "蓝紫霓虹与折角高光"),
    EDITORIAL("杂志编辑", "砖红细线与衬线标题"),
    GLASS("玻璃拟态", "水蓝透光与斜向折射"),
    PIXEL("像素风", "阶梯方块与等宽数字"),
    SKETCH("手绘涂鸦", "紫色墨迹与错位双线"),
    SWISS("瑞士平面", "纯红标记与网格对齐"),
    Y2K("千禧银光", "银蓝反光与椭圆弧线")
}

enum class MotionSlot(val title: String) {
    BUTTON("按钮"), CARD("卡片"), NAV("导航"), SWITCH("开关"), SLIDER("滑杆与旋钮"),
    PROGRESS("进度"), LOADING("加载"), CLOCK("时钟"), COUNT("数字"), INPUT("输入"),
    LIKE("点赞与收藏"), REFRESH("下拉刷新"), BANNER("通知与提示")
}

enum class MotionKit(val title: String) {
    ORIGINAL("原有动效"), SPRING("果冻回弹"), LIGHT("流光玻璃"), MACHINE("机械节奏"),
    PRINT("几何印刷"), NATURE("花开水滴"), SPACE("星轨霓虹"), INK("墨晶抽拉")
}

data class XiaxiaMix(
    val skin: XiaxiaSkin = XiaxiaSkin.BASE,
    val kit: MotionKit = MotionKit.ORIGINAL,
    val overrides: Map<MotionSlot, String> = emptyMap(),
    val reduced: Boolean = false,
    val keepPalette: Boolean = false
) {
    fun effect(slot: MotionSlot): XiaxiaEffect? {
        if (kit == MotionKit.ORIGINAL && overrides.isEmpty()) return null
        val key = overrides[slot] ?: XiaxiaCatalog.kits[kit]?.get(slot) ?: return null
        return XiaxiaCatalog.byId[key]?.takeIf { it.slot == slot }
    }

    fun encode(): String = buildList {
        add("1")
        add(skin.name)
        add(kit.name)
        add(if (reduced) "1" else "0")
        add(if (keepPalette) "1" else "0")
        for (slot in MotionSlot.entries) {
            val id = overrides[slot] ?: continue
            if (isAllowedOverride(slot, id)) add("${slot.name}=$id")
        }
    }.joinToString(";")

    companion object {
        const val ORIGINAL = "original"

        private fun isAllowedOverride(slot: MotionSlot, id: String): Boolean =
            id == ORIGINAL || XiaxiaCatalog.byId[id]?.slot == slot

        fun decode(value: String?): XiaxiaMix {
            if (value == null || value.length > 2048) return XiaxiaMix()
            val fields = value.split(';')
            if (fields.size < 5 || fields.first() != "1") return XiaxiaMix()
            val custom = buildMap {
                for (field in fields.drop(5)) {
                    val slot = MotionSlot.entries.find { it.name == field.substringBefore('=') } ?: continue
                    val id = field.substringAfter('=')
                    if (isAllowedOverride(slot, id)) put(slot, id)
                }
            }
            return XiaxiaMix(
                XiaxiaSkin.entries.find { it.name == fields[1] } ?: XiaxiaSkin.BASE,
                MotionKit.entries.find { it.name == fields[2] } ?: MotionKit.ORIGINAL,
                custom, fields[3] == "1", fields[4] == "1"
            )
        }
    }
}
