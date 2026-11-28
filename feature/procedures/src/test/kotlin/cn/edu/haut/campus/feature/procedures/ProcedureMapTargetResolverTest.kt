package cn.edu.haut.campus.feature.procedures

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProcedureMapTargetResolverTest {

    @Test
    fun buildingPlaceRefResolvesToMainMapBuildingQuery() {
        val target = ProcedureMapTargetResolver.resolve("haut/lianhuajie/building/b_hospital")

        assertTrue(target.resolved)
        assertEquals("校医院与后勤楼", target.label)
        assertEquals("校医院", target.query)
    }

    @Test
    fun campusPlaceRefOpensCampusWithoutFabricatingBuilding() {
        val target = ProcedureMapTargetResolver.resolve("haut/lianhuajie/campus/lianhuajie")

        assertTrue(target.resolved)
        assertEquals("莲花街校区", target.label)
        assertNull(target.query)
    }

    @Test
    fun unknownOrMalformedPlaceRefFailsClosed() {
        assertFalse(ProcedureMapTargetResolver.resolve("bad-input").resolved)
        assertFalse(ProcedureMapTargetResolver.resolve("haut/lianhuajie/building/not_in_graph").resolved)
    }
}
