package cn.edu.haut.campus.core.protocol

import cn.edu.haut.campus.core.model.AcademicError
import cn.edu.haut.campus.core.model.AcademicResult
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.protocol.chaoxing.ChaoxingContractSpec
import cn.edu.haut.campus.core.protocol.chaoxing.ChaoxingTimeParser
import cn.edu.haut.campus.core.protocol.chengfang.ChengfangContractSpec
import cn.edu.haut.campus.core.protocol.chengfang.ChengfangParsers
import cn.edu.haut.campus.core.protocol.eams.EamsContractSpec
import cn.edu.haut.campus.core.protocol.eams.EamsParsers
import cn.edu.haut.campus.core.protocol.jinzhi.JinzhiContractSpec
import cn.edu.haut.campus.core.protocol.jinzhi.JinzhiSchedule
import cn.edu.haut.campus.core.protocol.kingosoft.KingosoftContractSpec
import cn.edu.haut.campus.core.protocol.kingosoft.KingosoftParsers
import cn.edu.haut.campus.core.protocol.qz.QzScheduleText
import cn.edu.haut.campus.core.protocol.qz.QzTimetableGrid
import cn.edu.haut.campus.core.protocol.qz.QzTimetableJson
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TeachingTimeParserTest {
    @Test
    fun paddedWeekdayColumnsKeepAllCourses() {
        for (parse in listOf(KingosoftParsers::weekday, EamsParsers::weekday, ChengfangParsers::weekday)) {
            assertEquals((1..7).toList(), (1..7).map { parse("0$it") })
            assertEquals(listOf(1, 2, 3, 4), listOf("01", "星期二", "03", "4").map(parse))
            for (bad in listOf("00", "08", "001", "12")) assertNull(parse(bad))
        }
    }

    @Test
    fun jinzhiSeparatesNumericWeekdaySectionsAndMixedWeeks() {
        val meeting = checkNotNull(JinzhiSchedule.parse("星期 3 第11 - 12节 1-8,10周"))
        assertEquals(3, meeting.weekday)
        assertEquals(11, meeting.startSection)
        assertEquals(12, meeting.endSection)
        assertEquals((1..8).toSet() + 10, meeting.weeks)
        assertEquals(setOf(1, 3, 5, 7), JinzhiSchedule.parseWeeks("周一 第1-2节 1-8周(单)"))
        assertEquals(5..5, JinzhiSchedule.parseSections("礼拜天 第5节 9-16周"))
        assertEquals(1..2, JinzhiSchedule.parseSections("星期一1-2节1-8周"))
        assertNull(JinzhiSchedule.parse("星期一 第123节 1-8周"))
        assertNull(JinzhiSchedule.parse("星期一 第3-2节 1-8周"))
        assertNull(JinzhiSchedule.parse("星期一 第3节"))
        assertNull(JinzhiSchedule.parse("星期12 第3节 1-8周"))
        assertEquals(LocalDate.of(2026, 1, 12), JinzhiSchedule.parseDate("2026 年 1 月 12 日"))
    }

    @Test
    fun weekColumnsPreserveSinglesRangesAndParityOrRejectTheWholeField() {
        val parsers = listOf(EamsParsers::weeks, ChengfangParsers::weeks, KingosoftParsers::weeks, QzScheduleText::parseWeeks)
        for (parse in parsers) {
            assertEquals((1..8).toSet() + 10, parse("1-8,10周"))
            assertEquals(setOf(3), parse("第3周"))
            assertEquals(setOf(2, 4, 6), parse("1～4、6周（双）"))
            assertEquals(setOf(1, 2, 5, 7, 10), parse("1-2周，4至7周(单)，10周"))
            assertEquals(setOf(79, 80), parse("79-80"))
            for (invalid in listOf("1-8,坏数据周", "1-999999999周", "0,2周", "1,81周", "8-3周", "1-8周(单双)", "2周(单),4周", "1,,3周")) {
                assertTrue(invalid, parse(invalid).isEmpty())
            }
        }
        assertEquals(1..2, KingosoftParsers.sections("第一大节\n第1-2节"))
        assertNull(ChengfangParsers.sections("第1-200节"))
        assertNull(EamsParsers.sections("第60-61节"))
    }

    @Test
    fun chaoxingKeepsSingleSectionsAndRejectsBrokenSlotGroups() {
        val first = "星期一 第3节 9-16周(单)"
        val slots = ChaoxingTimeParser.slots(first + "；星期二 第5-6节 1-8,10周")
        assertEquals(2, slots.size)
        assertEquals(ChaoxingTimeParser.Slot(1, 3, 3, setOf(9, 11, 13, 15)), slots.first())
        assertEquals((1..8).toSet() + 10, slots.last().weeks)
        assertTrue(ChaoxingTimeParser.slots(first + ";无法解析的安排").isEmpty())
        assertTrue(ChaoxingTimeParser.slots(first + "\n周三 第2节 8-1周").isEmpty())
        assertNull(ChaoxingTimeParser.slot("第3节 1-8周"))
    }

    @Test
    fun invalidWeeksCannotProduceACompleteTimetable() = runBlocking {
        val specs = listOf(
            JinzhiContractSpec(), ChaoxingContractSpec(), EamsContractSpec(),
            ChengfangContractSpec(), KingosoftContractSpec()
        )
        for (spec in specs) {
            val fixtures = spec.fixtures
            val path = fixtures.basePath + "/" + fixtures.timetable
            val stream = checkNotNull(TeachingTimeParserTest::class.java.getResourceAsStream("/$path"))
            val text = stream.bufferedReader().use { it.readText() }
            val invalid = text.replaceFirst("1-8", "1-999999999")
            assertTrue(path, text != invalid)
            val transport = ReplayTransport.fromJson(invalid)
            val session = GatewaySession(
                schoolId = "synthetic-school", accountId = "synthetic-account", origin = fixtures.origin,
                transport = transport, urlPolicy = spec.urlPolicy(), cookieJar = ProtocolCookieJar(fixtures.hosts)
            )
            val result = spec.createGateway().timetable(session, spec.contractTerm)
            assertTrue(path, transport.consumed.isNotEmpty())
            assertTrue(path, result is AcademicResult.Failure && result.code == AcademicError.SOURCE_DATA_INVALID)
        }
    }

    @Test
    fun qzGridDistinguishesMissingWeeksFromInvalidWeeks() {
        fun grid(weeks: String) = """
            <table>
            <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th></tr>
            <tr><td>1</td><td>数学<br>周老师<br>${weeks}教学楼</td><td></td><td></td></tr>
            </table>
        """.trimIndent()
        val meeting = checkNotNull(QzTimetableGrid.parse(grid(""))).single().meetings.single()
        assertTrue(meeting.weeks.isEmpty())
        assertEquals("教学楼", meeting.location)
        val error = runCatching { QzTimetableGrid.parse(grid("1-99999周<br>")) }.exceptionOrNull()
        assertEquals(AcademicError.SOURCE_DATA_INVALID, (error as? TransportFailure)?.error)
    }

    @Test
    fun qzJsonDistinguishesEmptyTimetablesFromInvalidMeetings() {
        assertTrue(QzTimetableJson.parse(Json.parse("""{"kbList":[]}""")).isEmpty())
        for (raw in listOf(
            """{}""",
            """{"kbList":[{"kcmc":"数学","xqj":"1","jcs":"1-2"}]}""",
            """{"kbList":[{"kcmc":"数学","xqj":"1","jcs":"5-3","zcd":"1-8周"}]}"""
        )) {
            val failure = runCatching { QzTimetableJson.parse(Json.parse(raw)) }.exceptionOrNull()
            assertTrue(raw, failure is TransportFailure)
        }
    }
}
