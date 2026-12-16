package cn.edu.haut.campus.feature.procedures

import cn.edu.haut.campus.feature.procedures.state.MapPrecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProcedureMapTargetResolverTest {

    @Test
    fun buildingPlaceRefKeepsItsCampusAndBuildingIdentity() {
        val target = ProcedureMapTargetResolver.resolve("haut/lianhuajie/building/b_hospital")

        assertEquals(MapPrecision.BUILDING, target.precision)
        assertEquals("校医院与后勤楼", target.label)
        assertEquals("haut/lianhuajie/building/b_hospital", target.destinationRef)
    }

    @Test
    fun campusPlaceRefOpensCampusWithoutFabricatingBuilding() {
        val target = ProcedureMapTargetResolver.resolve("haut/songshanlu/campus/songshanlu")

        assertEquals(MapPrecision.CAMPUS, target.precision)
        assertEquals("嵩山路校区", target.label)
        assertEquals("haut/songshanlu/campus/songshanlu", target.destinationRef)
    }

    @Test
    fun unknownOrMalformedPlaceRefFailsClosed() {
        assertNull(ProcedureMapTargetResolver.resolve("bad-input").destinationRef)
        assertNull(ProcedureMapTargetResolver.resolve("haut/songshanlu/building/b_hospital").destinationRef)
    }
}
