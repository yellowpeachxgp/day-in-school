package cn.edu.haut.campus.core.campusservices

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParcelRefreshParsingTest {
    @Test
    fun xiaomiAcceptsExplicitEmptyButRejectsMissingOrMalformedList() {
        val empty = """{"code":0,"data":{"expressList":[]}}"""
        assertTrue(XiaomiExpressApi.parseExpressList(empty).isEmpty())
        listOf(
            """{"code":0}""",
            """{"code":0,"data":{}}""",
            """{"code":0,"data":{"expressList":[{}]}}""",
            """{"code":9,"data":{"expressList":[]}}""",
            """{"data":{"expressList":[]}}"""
        ).forEach { raw ->
            assertTrue(runCatching { XiaomiExpressApi.parseExpressList(raw) }.isFailure)
        }
    }

    @Test
    fun cloudParserPreservesMissingStationAndExposesInvalidRowsByCount() {
        val input = JSONArray("""[{"tracking_number":"TEST001"},null,{"tracking_number":" "}]""")
        val rows = parseCloudParcels(input)
        assertEquals(1, rows.size)
        assertEquals("TEST001", rows.single().trackingNumber)
        assertEquals(null, rows.single().stationName)
    }
}
