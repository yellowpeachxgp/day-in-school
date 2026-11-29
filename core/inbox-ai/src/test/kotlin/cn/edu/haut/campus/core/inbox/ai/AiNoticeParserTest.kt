package cn.edu.haut.campus.core.inbox.ai

import cn.edu.haut.campus.core.ai.AiConsentCenter
import cn.edu.haut.campus.core.ai.AiConsentToken
import cn.edu.haut.campus.core.ai.AiEndpoint
import cn.edu.haut.campus.core.ai.AiError
import cn.edu.haut.campus.core.ai.AiKeyMaterialAccess
import cn.edu.haut.campus.core.ai.AiKeyStatus
import cn.edu.haut.campus.core.ai.AiLocalRedactor
import cn.edu.haut.campus.core.ai.AiProviderPort
import cn.edu.haut.campus.core.ai.AiRequest
import cn.edu.haut.campus.core.ai.AiResult
import cn.edu.haut.campus.core.ai.AiSendPreview
import cn.edu.haut.campus.core.ai.AiSettings
import cn.edu.haut.campus.core.ai.AiSettingsAccess
import cn.edu.haut.campus.core.ai.AiTransport
import cn.edu.haut.campus.core.ai.AiTransportResponse
import cn.edu.haut.campus.core.ai.HttpsUrl
import cn.edu.haut.campus.core.ai.OpenAiCompatibleProvider
import cn.edu.haut.campus.core.inbox.Confidence
import cn.edu.haut.campus.core.inbox.ExtractedText
import cn.edu.haut.campus.core.inbox.InboxCourseCandidate
import cn.edu.haut.campus.core.inbox.OccurrenceChange
import cn.edu.haut.campus.core.inbox.ParseContext
import cn.edu.haut.campus.core.inbox.ProposalGeneration
import cn.edu.haut.campus.core.inbox.ProposedAction
import cn.edu.haut.campus.core.inbox.RuleNoticeParser
import cn.edu.haut.campus.core.inbox.TermContext
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.timeline.BusyLevel
import cn.edu.haut.campus.core.timeline.TimelineTimeSemantics
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class AiNoticeParserTest {
    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val scope = SchoolAccountScope(
        schoolId = SchoolId("synthetic-school"),
        accountId = AccountId("synthetic-account"),
        profileId = ProfileId("synthetic-profile")
    )
    private val mathRef = EntityRef(EntityType.COURSE, "course-math", scope)
    private val physicsRef = EntityRef(EntityType.COURSE, "course-physics", scope)
    private val endpoint = AiEndpoint(
        baseUrl = HttpsUrl("https://provider.example/v1"),
        model = "fixture-chat-model",
        supportsVision = false
    )
    private val term = TermContext(
        termId = "2026-2027-1",
        startDate = LocalDate.of(2026, 9, 7),
        weekStartDay = DayOfWeek.MONDAY,
        weekCount = 20
    )
    private val context = ParseContext(
        scope = scope,
        referenceDate = LocalDate.of(2026, 11, 25),
        term = term,
        zone = zone,
        provenance = DataProvenance(
            providerId = "inbox-test",
            schoolId = scope.schoolId,
            accountId = scope.accountId,
            sourceSystem = "synthetic-notice",
            trust = VerificationLevel.UNVERIFIED
        ),
        courses = listOf(
            InboxCourseCandidate(mathRef, "高等数学", aliases = listOf("高数"), teacher = "王老师"),
            InboxCourseCandidate(physicsRef, "大学物理")
        )
    )

    @Test
    fun disabledByDefaultMakesEntryUnavailableBeforePreviewOrNetwork() = runTest {
        val provider = RecordingProvider()
        val factory = AiNoticeParserFactory(
            provider = provider,
            settingsAccess = MutableSettingsAccess(AiSettings())
        )

        val availability = factory.availability(scope)
        val preview = factory.preview(ExtractedText.fromPlainText("今晚7点讲座"), context)

        assertEquals(AiNoticeUnavailableReason.FEATURE_DISABLED, availability.reason)
        assertFalse(availability.available)
        assertTrue(availability.explanation.contains("默认关闭"))
        assertTrue(preview is AiNoticePreviewResult.Unavailable)
        assertEquals(0, provider.previewCalls)
        assertEquals(0, provider.sendCalls)
    }

    @Test
    fun missingKeyMakesEntryUnavailableWithRuleFallbackExplanation() = runTest {
        val provider = RecordingProvider()
        val factory = AiNoticeParserFactory(
            provider = provider,
            settingsAccess = MutableSettingsAccess(
                AiSettings(endpoint = null, keyStatus = AiKeyStatus.NONE, enabled = true, configurationGeneration = 1)
            )
        )

        val availability = factory.availability(scope)
        val preview = factory.preview(ExtractedText.fromPlainText("今晚7点讲座"), context)

        assertEquals(AiNoticeUnavailableReason.NOT_CONFIGURED, availability.reason)
        assertTrue(availability.explanation.contains("规则解析仍可用"))
        assertTrue(preview is AiNoticePreviewResult.Unavailable)
        assertEquals(0, provider.previewCalls)
        assertEquals(0, provider.sendCalls)
    }

    @Test
    fun previewShowsRedactedOutboundAndNeverSendsWhenUserRefuses() = runTest {
        val provider = RecordingProvider()
        val factory = enabledFactory(provider)
        val input = ExtractedText.fromPlainText("联系老师 +86 138 1234 5678。" + 10.toChar().toString() + "今晚7点在A203举办就业讲座")

        val result = factory.preview(input, context)

        assertEquals(1, provider.previewCalls)
        assertEquals("拒绝发送时不创建 parser，因此不能产生网络请求", 0, provider.sendCalls)
        val ready = result as AiNoticePreviewResult.Ready
        val outbound = ready.preview.sendPreview.outboundMessages.joinToString("\n") { it.role.name + ":" + it.text }
        assertFalse(outbound.contains("+86 138 1234 5678"))
        assertFalse(outbound.contains("8613812345678"))
        assertFalse(outbound.contains("13812345678"))
        assertTrue(outbound.contains("[已脱敏:手机号]"))
        assertTrue(outbound.contains("高等数学"))
        assertFalse("课程名唯一时教师名不得因 AI 解析额外出站", outbound.contains("王老师"))
        assertFalse("课程 EntityRef id 不得进入 prompt", outbound.contains("course-math"))
        assertFalse("accountId 不得进入 prompt", outbound.contains(scope.accountId.value))
        assertFalse("schoolId 不得进入 prompt", outbound.contains(scope.schoolId.value))
        assertFalse("profileId 不得进入 prompt", outbound.contains(scope.profileId.value))
    }

    @Test
    fun teacherIsIncludedOnlyWhenCourseNamesAreAmbiguous() = runTest {
        val provider = RecordingProvider()
        val factory = enabledFactory(provider)
        val duplicatedContext = context.copy(
            courses = listOf(
                InboxCourseCandidate(mathRef, "高等数学", teacher = "王老师"),
                InboxCourseCandidate(physicsRef, "高等数学", teacher = "李老师")
            )
        )
        val input = ExtractedText.fromPlainText("今晚7点在A203举办就业讲座")

        val result = factory.preview(input, duplicatedContext)

        val ready = result as AiNoticePreviewResult.Ready
        val outbound = ready.preview.sendPreview.outboundMessages.joinToString("\n") { it.text }
        assertTrue(outbound.contains("王老师"))
        assertTrue(outbound.contains("李老师"))
        assertFalse(outbound.contains("course-math"))
        assertEquals(0, provider.sendCalls)
    }

    @Test
    fun consentedParserSendsExactPreparedRequestAndDecodesModelGeneratedCandidate() = runTest {
        val input = ExtractedText.fromPlainText("高等数学本周五第3-4节停课")
        val provider = RecordingProvider(initialSendResult = successJson(validCancellationJson()))
        val factory = enabledFactory(provider)
        val ready = factory.preview(input, context) as AiNoticePreviewResult.Ready
        val token = consentToken()
        val parser = factory.parser(ready.preview, token)

        val report = parser.parseReport(input, context)

        assertEquals(AiNoticeParseStatus.SUCCESS, report.status)
        assertEquals(1, provider.sendCalls)
        assertEquals(ready.preview.request, provider.lastSendRequest)
        assertEquals(token, provider.lastConsent)
        val action = report.actions.single() as ProposedAction.ModifyCourseOccurrence
        assertEquals(ProposalGeneration.MODEL_GENERATED, action.generation)
        assertEquals(mathRef, action.courseRef)
        assertEquals(LocalDate.of(2026, 11, 27), action.date)
        assertTrue(action.change is OccurrenceChange.Cancel)
        assertEquals(Confidence.MEDIUM, action.confidence["course"])
        val evidenceText = action.sourceSpans.map { input.plainText.substring(it.startOffset, it.endOffset) }
        assertTrue(evidenceText.contains("高等数学本周五"))
        assertTrue(evidenceText.contains("第3-4节停课"))
    }

    @Test
    fun inputMismatchFailsClosedBeforeConsentConsumptionOrNetwork() = runTest {
        val original = ExtractedText.fromPlainText("高等数学本周五第3-4节停课")
        val changed = ExtractedText.fromPlainText("大学物理本周五第1-2节停课")
        val provider = RecordingProvider(initialSendResult = successJson(validCancellationJson()))
        val factory = enabledFactory(provider)
        val ready = factory.preview(original, context) as AiNoticePreviewResult.Ready
        val parser = factory.parser(ready.preview, consentToken())

        val report = parser.parseReport(changed, context)

        assertEquals(AiNoticeParseStatus.INPUT_MISMATCH, report.status)
        assertTrue(report.actions.isEmpty())
        assertEquals(0, provider.sendCalls)
    }

    @Test
    fun malformedOrProseWrappedResponseIsInvalidAndFallsBackToEmptyAiCandidateSet() = runTest {
        val input = ExtractedText.fromPlainText("高等数学本周五第3-4节停课")
        val provider = RecordingProvider(initialSendResult = successJson("""我先解释一下：{"actions":[]}"""))
        val parser = consentedParser(input, provider)

        val report = parser.parseReport(input, context)

        assertEquals(AiNoticeParseStatus.INVALID_RESPONSE, report.status)
        assertTrue(report.actions.isEmpty())
        assertEquals(1, provider.sendCalls)
    }

    @Test
    fun untrustedRemoteModelMetadataIsDroppedInsteadOfCrashing() = runTest {
        val input = ExtractedText.fromPlainText("高等数学本周五第3-4节停课")
        val response = successJson("""{"actions":[]}""").copy(model = "bad\nmodel")
        val provider = RecordingProvider(initialSendResult = response)
        val parser = consentedParser(input, provider)

        val report = parser.parseReport(input, context)

        assertEquals(AiNoticeParseStatus.NO_ACTION, report.status)
        assertNull(report.model)
    }

    @Test
    fun hallucinatedEvidenceIsRejectedWithoutCopyingItIntoDiagnostics() = runTest {
        val input = ExtractedText.fromPlainText("高等数学本周五第3-4节停课")
        val response = """
{
  "actions": [
    {
      "type": "modify_course_occurrence",
      "courseIndex": 1,
      "sourceDate": "2026-11-27",
      "change": {"kind": "cancel", "reason": null},
      "evidence": [{"lineIndex": 0, "text": "完全不存在的证据"}],
      "confidence": {"course": "high", "date": "high", "action": "high"}
    }
  ]
}
""".trimIndent()
        val provider = RecordingProvider(initialSendResult = successJson(response))
        val parser = consentedParser(input, provider)

        val report = parser.parseReport(input, context)

        assertEquals(AiNoticeParseStatus.INVALID_RESPONSE, report.status)
        assertTrue(report.actions.isEmpty())
        assertEquals(1, report.rejectedCandidateCount)
        val diagnostics = report.issues.joinToString("\n") { it.message }
        assertFalse(diagnostics.contains("完全不存在的证据"))
    }

    @Test
    fun ambiguousEvidenceWithinSameLineIsRejected() = runTest {
        val input = ExtractedText.fromPlainText("明天明天高等数学停课")
        val response = """
{"actions":[{"type":"modify_course_occurrence","courseIndex":1,"sourceDate":"2026-11-26","change":{"kind":"cancel","reason":null},"evidence":[{"lineIndex":0,"text":"明天"}],"confidence":{"course":"low","date":"low","action":"low"}}]}
""".trimIndent()
        val provider = RecordingProvider(initialSendResult = successJson(response))
        val parser = consentedParser(input, provider)

        val report = parser.parseReport(input, context)

        assertEquals(AiNoticeParseStatus.INVALID_RESPONSE, report.status)
        assertTrue(report.actions.isEmpty())
    }

    @Test
    fun decoderCreatesEventAndTaskWithOriginalOffsetsAndConservativeTimeSemantics() = runTest {
        val rawText = "今晚7点在A203举办就业讲座" + 10.toChar().toString() + "实验报告后天前提交"
        val input = ExtractedText.fromPlainText(rawText)
        val response = """
{
  "actions": [
    {
      "type": "create_event",
      "title": "就业讲座",
      "date": "2026-11-25",
      "startTime": "19:00",
      "endTime": null,
      "placeText": "A203",
      "note": null,
      "evidence": [{"lineIndex": 0, "text": "今晚7点在A203举办就业讲座"}],
      "confidence": {"title": "medium", "date": "high", "time": "high", "room": "high", "action": "medium"}
    },
    {
      "type": "create_task",
      "title": "提交实验报告",
      "dueDate": "2026-11-27",
      "dueTime": null,
      "checklist": [],
      "evidence": [{"lineIndex": 1, "text": "实验报告后天前提交"}],
      "confidence": {"title": "medium", "date": "high", "action": "medium"}
    }
  ]
}
""".trimIndent()
        val provider = RecordingProvider(initialSendResult = successJson(response))
        val parser = consentedParser(input, provider)

        val report = parser.parseReport(input, context)

        assertEquals(AiNoticeParseStatus.SUCCESS, report.status)
        assertEquals(2, report.actions.size)
        val event = report.actions[0] as ProposedAction.CreateEvent
        assertEquals(ProposalGeneration.MODEL_GENERATED, event.generation)
        assertEquals(LocalDate.of(2026, 11, 25).atTime(19, 0).atZone(zone).toInstant(), event.draft.start)
        assertNull(event.draft.end)
        assertEquals(TimelineTimeSemantics.UNCERTAIN, event.draft.timeSemantics)
        assertEquals(BusyLevel.FREE, event.draft.busy)
        assertEquals("A203", event.draft.placeText)
        assertEquals(0, event.sourceSpans.single().lineIndex)
        val task = report.actions[1] as ProposedAction.CreateTask
        assertEquals(LocalDate.of(2026, 11, 27).atTime(LocalTime.of(23, 59)).atZone(zone).toInstant(), task.due)
        assertEquals(Confidence.LOW, task.confidence["dueTime"])
        assertEquals(1, task.sourceSpans.single().lineIndex)
        val span = task.sourceSpans.single()
        assertEquals("实验报告后天前提交", rawText.substring(span.startOffset, span.endOffset))
    }

    @Test
    fun partiallyInvalidResponseKeepsOnlyValidatedCandidates() = runTest {
        val input = ExtractedText.fromPlainText("高等数学本周五第3-4节停课")
        val response = """
{
  "actions": [
    {"type":"update_existing","evidence":[{"lineIndex":0,"text":"高等数学"}],"confidence":{"action":"high"}},
    {"type":"modify_course_occurrence","courseIndex":1,"sourceDate":"2026-11-27","change":{"kind":"cancel","reason":null},"evidence":[{"lineIndex":0,"text":"高等数学本周五"}],"confidence":{"course":"high","date":"high","action":"high"}}
  ]
}
""".trimIndent()
        val provider = RecordingProvider(initialSendResult = successJson(response))
        val parser = consentedParser(input, provider)

        val report = parser.parseReport(input, context)

        assertEquals(AiNoticeParseStatus.PARTIAL_SUCCESS, report.status)
        assertEquals(1, report.actions.size)
        assertEquals(1, report.rejectedCandidateCount)
        assertTrue(report.issues.isNotEmpty())
    }

    @Test
    fun outOfRangeCourseIndexCannotFabricateEntityRef() = runTest {
        val input = ExtractedText.fromPlainText("高等数学本周五第3-4节停课")
        val response = """
{"actions":[{"type":"modify_course_occurrence","courseIndex":99,"sourceDate":"2026-11-27","change":{"kind":"cancel","reason":null},"evidence":[{"lineIndex":0,"text":"高等数学本周五"}],"confidence":{"course":"high","date":"high","action":"high"}}]}
""".trimIndent()
        val provider = RecordingProvider(initialSendResult = successJson(response))
        val parser = consentedParser(input, provider)

        val report = parser.parseReport(input, context)

        assertEquals(AiNoticeParseStatus.INVALID_RESPONSE, report.status)
        assertTrue(report.actions.isEmpty())
    }

    @Test
    fun forgedBuildingIdIsDiscardedInsteadOfEnteringCandidate() = runTest {
        val input = ExtractedText.fromPlainText("下周三大学物理改到B302")
        val response = """
{"actions":[{"type":"modify_course_occurrence","courseIndex":2,"sourceDate":"2026-12-02","change":{"kind":"change_room","room":"B302","buildingId":"forged-building-id"},"evidence":[{"lineIndex":0,"text":"下周三大学物理改到B302"}],"confidence":{"course":"high","date":"high","room":"high","action":"high"}}]}
""".trimIndent()
        val provider = RecordingProvider(initialSendResult = successJson(response))
        val parser = consentedParser(input, provider)

        val report = parser.parseReport(input, context)

        assertEquals(AiNoticeParseStatus.SUCCESS, report.status)
        val action = report.actions.single() as ProposedAction.ModifyCourseOccurrence
        val change = action.change as OccurrenceChange.ChangeRoom
        assertEquals("B302", change.room)
        assertNull("AI 伪造的 buildingId 不得进入候选", change.buildingId)
    }

    @Test
    fun enhancedParserAddsAiOnlyCandidateWhenRulesHaveNoAction() = runTest {
        val input = ExtractedText.fromPlainText("请大家留意：周五晚上的创新创业分享会，19点开始，地点A203")
        val response = """
{"actions":[{"type":"create_event","title":"创新创业分享会","date":"2026-11-27","startTime":"19:00","endTime":null,"placeText":"A203","note":null,"evidence":[{"lineIndex":0,"text":"周五晚上的创新创业分享会，19点开始，地点A203"}],"confidence":{"title":"medium","date":"high","time":"high","room":"medium","action":"medium"}}]}
""".trimIndent()
        val provider = RecordingProvider(initialSendResult = successJson(response))
        val aiParser = consentedParser(input, provider)
        val enhanced = AiEnhancedNoticeParser(ruleParser = RuleNoticeParser(), aiParser = aiParser)

        val report = enhanced.parseReport(input, context)

        assertEquals(1, report.actions.size)
        assertEquals(ProposalGeneration.MODEL_GENERATED, report.actions.single().generation)
        assertEquals(1, report.aiContributedCount)
        assertFalse(report.fellBackToRules)
        assertEquals(AiNoticeParseStatus.SUCCESS, report.aiReport?.status)
    }

    @Test
    fun enhancedParserKeepsRuleActionWhenAiDuplicatesIt() = runTest {
        val input = ExtractedText.fromPlainText("高等数学本周五第3-4节停课")
        val provider = RecordingProvider(initialSendResult = successJson(validCancellationJson()))
        val aiParser = consentedParser(input, provider)
        val enhanced = AiEnhancedNoticeParser(ruleParser = RuleNoticeParser(), aiParser = aiParser)

        val report = enhanced.parseReport(input, context)

        assertEquals(1, report.actions.size)
        assertEquals(ProposalGeneration.RULE_BASED, report.actions.single().generation)
        assertEquals(0, report.aiContributedCount)
        assertEquals(1, report.duplicateAiCandidateCount)
        assertTrue(report.fellBackToRules)
    }

    @Test
    fun aiProviderFailureFallsBackToRuleActions() = runTest {
        val input = ExtractedText.fromPlainText("高等数学本周五第3-4节停课")
        val provider = RecordingProvider(
            initialSendResult = AiResult.Failure(AiError.NETWORK_OFFLINE, retryable = true, detail = "network canary")
        )
        val aiParser = consentedParser(input, provider)
        val enhanced = AiEnhancedNoticeParser(ruleParser = RuleNoticeParser(), aiParser = aiParser)

        val report = enhanced.parseReport(input, context)

        assertEquals(1, report.actions.size)
        assertEquals(ProposalGeneration.RULE_BASED, report.actions.single().generation)
        assertEquals(AiNoticeParseStatus.PROVIDER_FAILED, report.aiReport?.status)
        assertEquals(AiError.NETWORK_OFFLINE, report.aiReport?.aiError)
        assertTrue(report.fellBackToRules)
        assertFalse(report.toString().contains("network canary"))
    }

    @Test
    fun missingConfidenceForFilledFieldRejectsModelCandidate() = runTest {
        val input = ExtractedText.fromPlainText("今晚7点在A203举办就业讲座")
        val response = """
{"actions":[{"type":"create_event","title":"就业讲座","date":"2026-11-25","startTime":"19:00","endTime":null,"placeText":"A203","note":null,"evidence":[{"lineIndex":0,"text":"今晚7点在A203举办就业讲座"}],"confidence":{"title":"medium","date":"high","time":"high","action":"medium"}}]}
""".trimIndent()
        val provider = RecordingProvider(initialSendResult = successJson(response))
        val parser = consentedParser(input, provider)

        val report = parser.parseReport(input, context)

        assertEquals(AiNoticeParseStatus.INVALID_RESPONSE, report.status)
        assertTrue(report.actions.isEmpty())
        assertTrue(report.issues.any { it.message.contains("confidence.room") })
    }

    @Test
    fun wrongTypeChecklistIsRejectedInsteadOfSilentlyDropped() = runTest {
        val input = ExtractedText.fromPlainText("实验报告后天前提交")
        val response = """
{"actions":[{"type":"create_task","title":"提交实验报告","dueDate":"2026-11-27","dueTime":null,"checklist":{"unexpected":"object"},"evidence":[{"lineIndex":0,"text":"实验报告后天前提交"}],"confidence":{"title":"medium","date":"high","action":"medium"}}]}
""".trimIndent()
        val provider = RecordingProvider(initialSendResult = successJson(response))
        val parser = consentedParser(input, provider)

        val report = parser.parseReport(input, context)

        assertEquals(AiNoticeParseStatus.INVALID_RESPONSE, report.status)
        assertTrue(report.actions.isEmpty())
    }

    @Test
    fun realByokProviderConsumesSingleUseConsentExactlyOnceBeforeTransport() = runTest {
        val input = ExtractedText.fromPlainText("高等数学本周五第3-4节停课")
        val consentCenter = AiConsentCenter(
            clock = { Instant.parse("2026-11-29T00:00:00Z") },
            ttl = Duration.ofSeconds(30)
        )
        val transport = object : AiTransport {
            var calls = 0
            override suspend fun postJson(url: String, bearerKey: CharArray, body: String): AiTransportResponse {
                calls += 1
                val encodedContent = Json.canonical(JsonValue.Str(validCancellationJson()))
                return AiTransportResponse(
                    200,
                    """{"model":"real-fixture-model","choices":[{"finish_reason":"stop","message":{"content":""" + encodedContent + """}}]}"""
                )
            }
        }
        val keyAccess = object : AiKeyMaterialAccess {
            override suspend fun <T> withKeyMaterial(
                scope: SchoolAccountScope,
                block: suspend (endpoint: AiEndpoint, key: CharArray, configurationGeneration: Long) -> T
            ): T = block(endpoint, "unit-test-key-material".toCharArray(), 1)
        }
        val realProvider = OpenAiCompatibleProvider(
            settingsAccess = MutableSettingsAccess(enabledSettings()),
            keyMaterialAccess = keyAccess,
            consentCenter = consentCenter,
            transport = transport
        )
        val factory = AiNoticeParserFactory(
            provider = realProvider,
            settingsAccess = MutableSettingsAccess(enabledSettings())
        )
        val ready = factory.preview(input, context) as AiNoticePreviewResult.Ready
        val token = consentCenter.issue(scope, endpoint, ready.preview.sendPreview)
        val parser = factory.parser(ready.preview, token)

        val first = parser.parseReport(input, context)
        val replay = parser.parseReport(input, context)

        assertEquals(AiNoticeParseStatus.SUCCESS, first.status)
        assertEquals(1, first.actions.size)
        assertEquals(ProposalGeneration.MODEL_GENERATED, first.actions.single().generation)
        assertEquals(AiNoticeParseStatus.PROVIDER_FAILED, replay.status)
        assertEquals(AiError.CONSENT_CONSUMED, replay.aiError)
        assertEquals("重放 consent 不得产生第二次网络请求", 1, transport.calls)
    }

    @Test
    fun promptRejectsOversizedInputInsteadOfTruncatingEvidence() = runTest {
        val provider = RecordingProvider()
        val factory = enabledFactory(provider)
        val oversized = ExtractedText.fromPlainText("一".repeat(AiNoticePromptFactory.MAX_NOTICE_CHARS + 1))

        val result = factory.preview(oversized, context)

        assertTrue(result is AiNoticePreviewResult.Unavailable)
        assertEquals(
            AiNoticeUnavailableReason.INPUT_TOO_LARGE,
            (result as AiNoticePreviewResult.Unavailable).availability.reason
        )
        assertEquals(0, provider.sendCalls)
    }

    private fun validCancellationJson(): String = """
{
  "actions": [
    {
      "type": "modify_course_occurrence",
      "courseIndex": 1,
      "sourceDate": "2026-11-27",
      "change": {"kind": "cancel", "reason": null},
      "evidence": [
        {"lineIndex": 0, "text": "高等数学本周五"},
        {"lineIndex": 0, "text": "第3-4节停课"}
      ],
      "confidence": {"course": "high", "date": "high", "action": "high"}
    }
  ]
}
""".trimIndent()

    private suspend fun consentedParser(input: ExtractedText, provider: RecordingProvider): AiNoticeParser {
        val factory = enabledFactory(provider)
        val ready = factory.preview(input, context) as AiNoticePreviewResult.Ready
        return factory.parser(ready.preview, consentToken())
    }

    private fun enabledFactory(provider: RecordingProvider): AiNoticeParserFactory =
        AiNoticeParserFactory(provider = provider, settingsAccess = MutableSettingsAccess(enabledSettings()))

    private fun enabledSettings(): AiSettings = AiSettings(
        endpoint = endpoint,
        keyStatus = AiKeyStatus.CONFIGURED,
        enabled = true,
        configurationGeneration = 1
    )

    private fun successJson(text: String): AiResult.Success = AiResult.Success(
        text = text,
        model = "fixture-remote-model",
        finishReason = "stop",
        usage = null
    )

    private fun consentToken(): AiConsentToken = AiConsentToken(
        tokenId = "consent-" + "a".repeat(64),
        scopeFingerprint = "b".repeat(64),
        requestFingerprint = "c".repeat(64),
        expiresAt = Instant.parse("2027-01-01T00:00:00Z")
    )

    private inner class RecordingProvider(
        initialSendResult: AiResult? = null
    ) : AiProviderPort {
        var sendResult: AiResult = initialSendResult ?: AiResult.Success(
            text = """{"actions":[]}""",
            model = "fixture-remote-model",
            finishReason = "stop",
            usage = null
        )
        var previewCalls = 0
        var sendCalls = 0
        var lastSendRequest: AiRequest? = null
        var lastConsent: AiConsentToken? = null

        override suspend fun preview(scope: SchoolAccountScope, req: AiRequest): AiSendPreview {
            previewCalls += 1
            val redacted = AiLocalRedactor.redact(req.messages)
            return AiSendPreview(
                endpointHost = endpoint.host,
                model = endpoint.model,
                textChars = redacted.messages.sumOf { it.text.length },
                attachmentCount = req.attachments.size,
                redactions = redacted.redactions,
                outboundMessages = redacted.messages,
                estimatedRequestBytes = 2048,
                purpose = req.purpose,
                maxTokens = req.maxTokens,
                attachmentSha256 = req.attachments.map { it.sha256 },
                configurationGeneration = 1
            )
        }

        override suspend fun send(scope: SchoolAccountScope, req: AiRequest, consent: AiConsentToken): AiResult {
            sendCalls += 1
            lastSendRequest = req
            lastConsent = consent
            return sendResult
        }
    }

    private class MutableSettingsAccess(
        private var current: AiSettings
    ) : AiSettingsAccess {
        override suspend fun settings(scope: SchoolAccountScope): AiSettings = current
    }
}
