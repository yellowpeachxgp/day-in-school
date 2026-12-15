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
    fun xiaomiExplicitTransitBeatsPickupCodeInEarlierCheckpoint() {
        val raw = """{"code":0,"data":{"expressList":[{"mailNo":"TEST001","state":"运输中",
            "details":[{"desc":"【北苑驿站】取件码 A-1-2345"},{"desc":"运输中"}]}]}}"""
        val packet = XiaomiExpressApi.parseExpressList(raw).single()
        assertEquals("A-1-2345", packet.pickupCode)
        assertEquals(ParcelLifecycleStatus.IN_TRANSIT, packet.lifecycleStatus)
        val delivery = XiaomiExpressApi.parseExpressList(raw.replace("运输中", "派送中")).single()
        assertEquals(ParcelLifecycleStatus.OUT_FOR_DELIVERY, delivery.lifecycleStatus)
    }

    @Test
    fun cloudParserPreservesMissingStationAndExposesInvalidRowsByCount() {
        val input = JSONArray("""[
            {"tracking_number":"TEST001","status":"ready_for_pickup"},
            {"tracking_number":"TEST002"},{"tracking_number":"TEST003","status":"UNKNOWN"},
            {"tracking_number":"TEST004","status":null},null,{"tracking_number":" "}
        ]""")
        val rows = parseCloudParcels(input)
        assertEquals(1, rows.size)
        assertEquals("TEST001", rows.single().trackingNumber)
        assertEquals("READY_FOR_PICKUP", rows.single().status)
        assertEquals(null, rows.single().stationName)
    }
}
