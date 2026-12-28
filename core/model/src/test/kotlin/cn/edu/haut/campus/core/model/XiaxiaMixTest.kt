package cn.edu.haut.campus.core.model

import org.junit.Assert.*
import org.junit.Test

class XiaxiaMixTest {
    @Test fun allPublicEffectsResolveInExactlyOneControl() {
        assertEquals(362, XiaxiaCatalog.byId.size)
        assertEquals(362, XiaxiaCatalog.all.size)
        assertEquals(265, XiaxiaCatalog.all.count { it.upstreamInteractive })
        assertEquals((1..38).toSet(), XiaxiaCatalog.all.map { it.issue }.toSet())
        XiaxiaCatalog.all.forEach {
            val mix = XiaxiaMix(overrides = mapOf(it.slot to it.id))
            assertEquals(it, XiaxiaMix.decode(mix.encode()).effect(it.slot))
        }
    }

    @Test fun skinsDoNotChangeMotionAndAllKitsAreComplete() {
        for (kit in MotionKit.entries) for (skin in XiaxiaSkin.entries) {
            val mix = XiaxiaMix(skin, kit, reduced = true, keepPalette = true)
            assertEquals(mix, XiaxiaMix.decode(mix.encode()))
            for (slot in MotionSlot.entries) {
                if (kit == MotionKit.ORIGINAL) assertNull(mix.effect(slot))
                else assertEquals("$kit $slot", slot, mix.effect(slot)?.slot)
                assertEquals(mix.copy(skin = XiaxiaSkin.BASE).effect(slot), mix.effect(slot))
            }
        }
        val custom = XiaxiaMix(kit = MotionKit.SPRING)
        assertNull(custom.copy(overrides = mapOf(MotionSlot.CARD to XiaxiaMix.ORIGINAL)).effect(MotionSlot.CARD))
    }

    @Test fun encodingKeepsOnlyOriginalAndKnownEffectsInTheirOwnSlot() {
        val mix = XiaxiaMix(
            skin = XiaxiaSkin.INK, kit = MotionKit.LIGHT, reduced = true, keepPalette = true,
            overrides = mapOf(
                MotionSlot.NAV to "37-nav-flip",
                MotionSlot.CARD to XiaxiaMix.ORIGINAL,
                MotionSlot.BUTTON to "37-nav-flip",
                MotionSlot.INPUT to "未知",
                MotionSlot.COUNT to "无效;NAV=original"
            )
        )
        val encoded = mix.encode()
        assertEquals("1;INK;LIGHT;1;1;CARD=original;NAV=37-nav-flip", encoded)
        val restored = XiaxiaMix.decode(encoded)
        assertEquals(mix.copy(overrides = mapOf(
            MotionSlot.CARD to XiaxiaMix.ORIGINAL, MotionSlot.NAV to "37-nav-flip"
        )), restored)
        assertEquals(mix.copy(overrides = emptyMap()).effect(MotionSlot.BUTTON), restored.effect(MotionSlot.BUTTON))
        assertNull(restored.effect(MotionSlot.CARD))
    }

    @Test fun malformedOrMovedItemsNeverRunInAnotherSlot() {
        assertEquals(XiaxiaMix(), XiaxiaMix.decode(null))
        assertEquals(XiaxiaMix(), XiaxiaMix.decode("2;INK;LIGHT;1;1"))
        assertEquals(XiaxiaMix(), XiaxiaMix.decode("1;未知;未知;0;0;BUTTON=37-nav-label;CARD=丢失;未知=ab"))
    }
}
