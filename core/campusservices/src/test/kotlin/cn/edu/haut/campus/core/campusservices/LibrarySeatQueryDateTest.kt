package cn.edu.haut.campus.core.campusservices

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.net.URLDecoder

class LibrarySeatQueryDateTest {
    @Test fun `学校实际查询端口保持目标绝对日期且不伪造未来空闲`() = runBlocking {
        val target = "2030-01-02"
        val queries = mutableListOf<String>()
        val get: (String, String) -> String = { url, _ ->
            queries += URLDecoder.decode(url, "UTF-8")
            when {
                url.contains("/getDefaultTime") -> """{"code":200,"startDate":"2000-01-01","endDate":"2000-01-01","startTime":"07:30","endTime":"22:00"}"""
                url.contains("/layout/building") -> """{"code":200,"builderInfo":[{"id":1,"buildingName":"测试馆"}]}"""
                url.contains("/layout/region") -> """{"code":200,"regionList":[{"id":7,"regionName":"测试区","num":10,"cannum":3}]}"""
                url.contains("/layout/query") -> """{"code":200,"layout":{"regionName":"测试区"},"seatList":[{"id":1,"seatName":"测试区01","seatStatus":1}]}"""
                else -> error("未预期端口：$url")
            }
        }
        val regions = HautLibrarySeatAuthClient.fetchLibraryStudyRegions("test-query-token-0000", target, get).getOrThrow()
        val seats = HautLibrarySeatAuthClient.fetchLibraryRegionSeats("test-query-token-0000", 7, target, get).getOrThrow()
        assertEquals(3, regions.single().availableSeats)
        assertFalse(seats.seats.single().isAvailable)
        assertEquals(target, seats.bookingDate)
        assertTrue(queries.filter { it.contains("starttime=") }.all { it.contains("starttime=$target ") && it.contains("endtime=$target ") })
        assertTrue(queries.filter { it.contains("bookingdate=") }.all { it.contains("bookingdate=$target") })
    }

    @Test fun `目标日期查询未开放不得静默改查今天`() = runBlocking {
        val calls = mutableListOf<String>()
        val target = "2030-01-02"
        val result = HautLibrarySeatAuthClient.fetchLibraryRegionSeats("test-query-token-0000", 7, target) { url, _ ->
            calls += URLDecoder.decode(url, "UTF-8")
            if (url.contains("getDefaultTime")) """{"code":200,"startTime":"07:30","endTime":"22:00"}"""
            else """{"code":500,"msg":"seat.10057"}"""
        }
        assertTrue(result.isFailure)
        assertTrue(calls.all { !it.contains("starttime=") || it.contains("starttime=$target ") })
    }

    @Test fun `完整空预约和空占位可确认空而错误响应不能`() = runBlocking {
        val empty = """{"code":200,"rows":[],"total":0}"""
        val valid = """{"code":200,"data":{"id":null,"bookingStatus":null}}"""
        suspend fun overview(current: String, list: String) =
            HautLibrarySeatAuthClient.fetchSeatBookingOverview(java.util.UUID.randomUUID().toString()) { url, _ ->
                if (url == HautLibrarySeatAuthClient.WSLIB_CURRENT_BOOKING_URL) current else list
            }
        val success = overview(valid, empty).getOrThrow()
        assertNull(success.currentBooking)
        assertTrue(success.recentHistory.isEmpty())
        assertTrue(success.inProgressBookings.isEmpty())
        assertTrue(overview("""{"code":200,"data":null}""", empty).isSuccess)
        for (bad in listOf("", "<html>", """{"code":500}""", """{"code":200}""",
            """{"code":200,"data":{}}""", """{"code":200,"data":{"id":3,"bookingStatus":99}}""")) {
            assertTrue(overview(bad, empty).isFailure)
        }
        for (bad in listOf("", "{}", """{"code":500,"rows":[]}""", """{"code":200,"rows":null}""",
            """{"code":200,"rows":[],"total":1}""", """{"code":200,"rows":[{"id":1,"bookingStatus":1},{}]}""")) {
            assertTrue(overview(valid, bad).isFailure)
        }
        assertTrue(overview(valid, """{"code":401}""").exceptionOrNull() is LibrarySeatSessionExpiredException)
    }

    @Test fun `任一预约读取超时或取消均不能产生新快照`() = runBlocking {
        for (missing in 1..3) {
            var reads = 0
            val result = HautLibrarySeatAuthClient.fetchSeatBookingOverview(java.util.UUID.randomUUID().toString()) { _, _ ->
                if (++reads == missing) throw java.net.SocketTimeoutException("合成读取超时")
                if (reads == 1) """{"code":200,"data":{"id":1,"bookingStatus":1}}""" else """{"code":200,"rows":[]}"""
            }
            assertTrue(result.exceptionOrNull() is java.net.SocketTimeoutException)
            assertEquals(missing, reads)
        }
        try {
            HautLibrarySeatAuthClient.fetchSeatBookingOverview(java.util.UUID.randomUUID().toString()) { _, _ ->
                throw kotlinx.coroutines.CancellationException("页面关闭")
            }
            fail("取消不能被转成成功快照或普通失败")
        } catch (_: kotlinx.coroutines.CancellationException) {
            // 保留调用方取消。
        }
    }
}
