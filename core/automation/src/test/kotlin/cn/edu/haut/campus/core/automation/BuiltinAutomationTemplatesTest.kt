package cn.edu.haut.campus.core.automation

import cn.edu.haut.campus.core.events.DomainEvent
import cn.edu.haut.campus.core.model.ChangeKind
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.FieldChange
import cn.edu.haut.campus.core.model.FieldChangeKind
import cn.edu.haut.campus.core.model.FieldDiff
import cn.edu.haut.campus.core.model.GeoPoint
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SnapshotCompleteness
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.timeline.BusyLevel
import cn.edu.haut.campus.core.timeline.EventStatus
import cn.edu.haut.campus.core.timeline.TimeWindow
import cn.edu.haut.campus.core.timeline.TimelineEvent
import cn.edu.haut.campus.core.timeline.TimelineEventId
import cn.edu.haut.campus.core.timeline.TimelineFilter
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.core.timeline.TimelineService
import java.math.BigDecimal
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltinAutomationTemplatesTest {
    private val scope = AutomationTestFixtures.scope
    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val mondayMorning: Instant = Instant.parse("2026-03-02T00:00:00Z") // 周一 08:00 +08

    @Test
    fun fourBuiltinTemplatesArePresentAndInstantiateDisabled() {
        assertEquals(
            setOf(
                BuiltinAutomationTemplates.TEMPLATE_EARLY_RAIN_UMBRELLA,
                BuiltinAutomationTemplates.TEMPLATE_CROSS_CAMPUS_COMMUTE,
                BuiltinAutomationTemplates.TEMPLATE_FRIDAY_UTILITY_LOW_BALANCE,
                BuiltinAutomationTemplates.TEMPLATE_COURSE_CANCELLED_STUDY
            ),
            BuiltinAutomationTemplates.all.map { it.id }.toSet()
        )
        BuiltinAutomationTemplates.all.forEach { template ->
            val rule = template.instantiate(scope)
            assertFalse("模板必须默认关闭，等待用户显式启用", rule.enabled)
            assertEquals(template.id, rule.templateId)
            assertEquals(BuiltinAutomationTypes.ACTION_LOCAL_NOTIFICATION, rule.actions.single().type)
            val legacy = rule.copy(actions = rule.actions + ActionSpec(BuiltinAutomationTypes.ACTION_REFRESH_HOME))
            assertEquals(rule.actions, BuiltinAutomationTemplates.effectiveRule(legacy).actions)
        }
    }

    @Test
    fun earlyRainUmbrellaTemplateDryRunPassesWithFreshAttributedWeatherEvidence() = runTest {
        val template = BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_EARLY_RAIN_UMBRELLA)!!
        val rule = acceptWeatherAndEnable(template.instantiate(scope))
        val engine = engineAt(
            at = mondayMorning,
            timelineService = StaticTimelineService(listOf(timelineEvent(mondayMorning.plusSeconds(1800)))),
            weatherProvider = StaticWeatherProvider(WeatherProviderResult.Success(weatherSnapshot(mondayMorning)))
        )

        val run = engine.dryRun(rule, mondayMorning)

        assertEquals(RunStatus.WOULD_EXECUTE, run.status)
        assertTrue(run.evaluations.all { it.effectivePassed })
        assertTrue(run.evaluations.flatMap { it.evidence }.any { it.source == "weather-attribution" && it.detail.contains("MET Norway") })
    }

    @Test
    fun crossCampusCommuteTemplateDryRunUsesCommuteEvidence() = runTest {
        val template = BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_CROSS_CAMPUS_COMMUTE)!!
        val rule = template.instantiate(scope).copy(enabled = true)
        val engine = engineAt(
            at = mondayMorning,
            timelineService = StaticTimelineService(listOf(commuteEvent("other"))),
            commuteMinutes = 35
        )

        val run = engine.dryRun(rule, mondayMorning)

        assertEquals(RunStatus.WOULD_EXECUTE, run.status)
        assertTrue(run.evaluations.single { it.conditionType == BuiltinAutomationTypes.CONDITION_COMMUTE_TIME }.effectivePassed)
    }

    @Test
    fun configuredTravelNeedsMatchingActiveClassAndDistinctCampuses() = runTest {
        val template = BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_CROSS_CAMPUS_COMMUTE)!!
        val initial = template.instantiate(scope).copy(enabled = true)
        val rule = initial.copy(conditions = initial.conditions.map { spec ->
            if (spec.type != BuiltinAutomationTypes.CONDITION_COMMUTE_TIME) spec
            else spec.copy(config = JsonValue.Obj(spec.config.fields + ("travelMinutes" to JsonValue.Num("35"))))
        })
        val other = commuteEvent("other")
        val same = commuteEvent("campus")
        val unknown = other.copy(place = null)
        val simultaneous = same.copy(id = TimelineEventId("course:course-2"))
        for (events in listOf(listOf(same), listOf(unknown), listOf(other, simultaneous), emptyList())) {
            val result = engineAt(mondayMorning, StaticTimelineService(events)).dryRun(rule, mondayMorning)
            assertEquals(RunStatus.CONDITIONS_NOT_MET, result.status)
            assertTrue(result.outcomes.isEmpty())
        }
        val engine = engineAt(mondayMorning, StaticTimelineService(listOf(other)))
        assertEquals(RunStatus.CONDITIONS_NOT_MET, engine.dryRun(initial, mondayMorning).status)
        assertEquals(RunStatus.WOULD_EXECUTE, engine.dryRun(rule, mondayMorning).status)
        val store = InMemoryAutomationRuleStore()
        store.upsert(rule)
        val changed = engineAt(mondayMorning, StaticTimelineService(listOf(other)), ruleStore = store)
        val replaced = BuiltinTriggerPlanner.beforeEventKey(rule.id, rule.trigger as TriggerSpec.BeforeEvent, simultaneous)
        val result = changed.executeTrigger(TriggerInstance(rule.id, replaced, mondayMorning)) as TriggerExecutionResult.Executed
        assertEquals(RunStatus.CONDITIONS_NOT_MET, result.run.status)
    }

    @Test
    fun delayedCommuteUsesClassStartForCountdownAndFreshnessForLinkExpiry() = runTest {
        val template = BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_CROSS_CAMPUS_COMMUTE)!!
        val initial = template.instantiate(scope)
        val rule = initial.copy(enabled = true, conditions = initial.conditions.map { spec ->
            if (spec.type != BuiltinAutomationTypes.CONDITION_COMMUTE_TIME) spec
            else spec.copy(config = JsonValue.Obj(spec.config.fields + ("travelMinutes" to JsonValue.Num("35"))))
        })
        val event = commuteEvent("other")
        val before = rule.trigger as TriggerSpec.BeforeEvent
        val key = BuiltinTriggerPlanner.beforeEventKey(rule.id, before, event)
        val trigger = TriggerInstance(rule.id, key, event.start.minus(before.offset))
        // 晚唤醒五分钟，此时距开课还有 55 分钟，课表只剩 10 分钟有效期。
        val now = trigger.firedAt.plusSeconds(300)
        val expiresAt = now.plusSeconds(600)
        val store = InMemoryAutomationRuleStore()
        store.upsert(rule)
        val posted = mutableListOf<Pair<String, String?>>()
        val engine = engineAt(
            now, StaticTimelineService(listOf(event)), ruleStore = store,
            lastRefresh = expiresAt.minus(Duration.ofDays(7)),
            notificationPort = object : LocalNotificationActionPort {
                override suspend fun post(
                    scope: SchoolAccountScope, actionExecutionKey: String, title: String,
                    body: String, channel: String?, deeplink: String?
                ): Boolean {
                    posted.add(body to deeplink)
                    return true
                }
            }
        )

        val result = engine.executeTrigger(trigger) as TriggerExecutionResult.Executed
        assertEquals(RunStatus.EXECUTED, result.run.status)
        assertTrue(engine.executeTrigger(trigger) is TriggerExecutionResult.Duplicate)
        val (body, link) = posted.single()
        assertEquals("距上课约 55 分钟，跨校单程约 35 分钟。建议在 20 分钟内出发。", body)
        assertEquals(expiresAt, AutomationRunLink.parse(link, now)?.expiresAt)
        assertEquals(null, AutomationRunLink.parse(link, expiresAt))
    }

    @Test
    fun fridayUtilityLowBalanceTemplateDryRunUsesFreshBalanceEvidence() = runTest {
        val fridayEvening = Instant.parse("2026-03-06T09:30:00Z") // 周五 17:30 +08
        val template = BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_FRIDAY_UTILITY_LOW_BALANCE)!!
        val rule = template.instantiate(scope).copy(enabled = true)
        val engine = engineAt(
            at = fridayEvening,
            timelineService = StaticTimelineService(emptyList()),
            utilityReadings = listOf(utilityReading(fridayEvening.minusSeconds(3600), balanceCents = 1999L))
        )

        val run = engine.dryRun(rule, fridayEvening)

        assertEquals(RunStatus.WOULD_EXECUTE, run.status)
        assertTrue(run.evaluations.single { it.conditionType == BuiltinAutomationTypes.CONDITION_DAY_OF_WEEK }.effectivePassed)
        assertTrue(run.evaluations.single { it.conditionType == BuiltinAutomationTypes.CONDITION_UTILITY_BALANCE }.effectivePassed)
    }

    @Test
    fun utilityReminderRejectsMissingNormalFutureAndWrongWeekdayReadings() = runTest {
        val template = BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_FRIDAY_UTILITY_LOW_BALANCE)!!
        val rule = template.instantiate(scope).copy(enabled = true)
        val friday = Instant.parse("2026-03-06T09:30:00Z")
        val cases = listOf(
            friday to emptyList(),
            friday to listOf(utilityReading(friday, 2000L)),
            friday to listOf(utilityReading(friday.plusSeconds(1), 100L)),
            mondayMorning to listOf(utilityReading(mondayMorning, 100L))
        )
        for ((at, readings) in cases) {
            val engine = engineAt(at, StaticTimelineService(emptyList()), utilityReadings = readings)
            val run = engine.dryRun(rule, at)
            assertEquals(RunStatus.CONDITIONS_NOT_MET, run.status)
            assertTrue(run.outcomes.isEmpty())
        }
    }

    @Test
    fun staleUtilityBalanceIsUnknownAndDoesNotTriggerFridayTemplate() = runTest {
        val fridayEvening = Instant.parse("2026-03-06T09:30:00Z")
        val template = BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_FRIDAY_UTILITY_LOW_BALANCE)!!
        val rule = template.instantiate(scope).copy(enabled = true)
        val engine = engineAt(
            at = fridayEvening,
            timelineService = StaticTimelineService(emptyList()),
            utilityReadings = listOf(utilityReading(fridayEvening.minusSeconds(8L * 24L * 3600L), balanceCents = 1999L))
        )

        val run = engine.dryRun(rule, fridayEvening)

        assertEquals(RunStatus.CONDITIONS_NOT_MET, run.status)
        val utility = run.evaluations.single { it.conditionType == BuiltinAutomationTypes.CONDITION_UTILITY_BALANCE }
        assertEquals(Certainty.UNKNOWN, utility.certainty)
        assertTrue(run.outcomes.isEmpty())
    }

    @Test
    fun courseCancelledStudyTemplateDryRunRequiresExplicitCancellationEvidence() = runTest {
        val template = BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_COURSE_CANCELLED_STUDY)!!
        val rule = template.instantiate(scope).copy(enabled = true)
        val event = courseCancellationEvent(mondayMorning)
        val engine = engineAt(at = mondayMorning, timelineService = StaticTimelineService(emptyList()))

        val run = engine.dryRun(rule, mondayMorning, triggerEvent = event)

        assertEquals(RunStatus.WOULD_EXECUTE, run.status)
        assertTrue(run.evaluations.single { it.conditionType == BuiltinAutomationTypes.CONDITION_COURSE_CANCELLATION }.effectivePassed)
    }

    @Test
    fun ordinaryCourseUpdateDoesNotPassCancellationTemplateCondition() = runTest {
        val template = BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_COURSE_CANCELLED_STUDY)!!
        val rule = template.instantiate(scope).copy(enabled = true)
        val ordinary = courseCancellationEvent(mondayMorning).copy(
            diff = FieldDiff(
                listOf(
                    FieldChange(
                        path = "/room",
                        kind = FieldChangeKind.MODIFIED,
                        before = JsonValue.Str("W111"),
                        after = JsonValue.Str("W112")
                    )
                )
            )
        )
        val engine = engineAt(at = mondayMorning, timelineService = StaticTimelineService(emptyList()))

        val run = engine.dryRun(rule, mondayMorning, triggerEvent = ordinary)

        assertEquals(RunStatus.CONDITIONS_NOT_MET, run.status)
        assertFalse(run.evaluations.single().effectivePassed)
    }

    @Test
    fun restorationAndNegatedCancellationValuesDoNotPassTemplateCondition() = runTest {
        val template = BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_COURSE_CANCELLED_STUDY)!!
        val rule = template.instantiate(scope).copy(enabled = true)
        val negativeCases = listOf(
            FieldChange(
                path = "/occurrence/status",
                kind = FieldChangeKind.MODIFIED,
                before = JsonValue.Str("CANCELLED_TODAY"),
                after = JsonValue.Str("SCHEDULED")
            ),
            FieldChange(
                path = "/occurrence/status",
                kind = FieldChangeKind.MODIFIED,
                before = JsonValue.Str("SCHEDULED"),
                after = JsonValue.Str("NOT_CANCELLED")
            ),
            FieldChange(
                path = "/occurrence/status",
                kind = FieldChangeKind.MODIFIED,
                before = JsonValue.Str("CANCELLED_TODAY"),
                after = JsonValue.Str("uncancelled")
            ),
            FieldChange(
                path = "/occurrence/status",
                kind = FieldChangeKind.MODIFIED,
                before = JsonValue.Str("停课"),
                after = JsonValue.Str("未停课")
            ),
            FieldChange(
                path = "/occurrenceOverride/canceled",
                kind = FieldChangeKind.MODIFIED,
                before = JsonValue.Bool(true),
                after = JsonValue.Bool(false)
            )
        )
        negativeCases.forEach { change ->
            val engine = engineAt(at = mondayMorning, timelineService = StaticTimelineService(emptyList()))
            val event = courseEventWithChanges(mondayMorning, listOf(change))

            val run = engine.dryRun(rule, mondayMorning, triggerEvent = event)

            assertEquals("否定/复课值不得触发: " + change.after, RunStatus.CONDITIONS_NOT_MET, run.status)
            val evaluation = run.evaluations.single()
            assertEquals("否定/复课值应给出确定不通过: " + change.after, Certainty.CERTAIN, evaluation.certainty)
            assertFalse(evaluation.effectivePassed)
        }
    }

    @Test
    fun finalActiveCancellationWinsWhenReplacementDeletesFalseAndAddsTrue() = runTest {
        val template = BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_COURSE_CANCELLED_STUDY)!!
        val rule = template.instantiate(scope).copy(enabled = true)
        val replacementEvent = courseEventWithChanges(
            mondayMorning,
            listOf(
                FieldChange(
                    path = "/occurrenceOverrides/byId/ov_mod/canceled",
                    kind = FieldChangeKind.REMOVED,
                    before = JsonValue.Bool(false),
                    after = null
                ),
                FieldChange(
                    path = "/occurrenceOverrides/byId/ov_cancel/canceled",
                    kind = FieldChangeKind.ADDED,
                    before = null,
                    after = JsonValue.Bool(true)
                )
            )
        )
        val engine = engineAt(at = mondayMorning, timelineService = StaticTimelineService(emptyList()))

        val run = engine.dryRun(rule, mondayMorning, triggerEvent = replacementEvent)

        assertEquals(RunStatus.WOULD_EXECUTE, run.status)
        assertTrue(run.evaluations.single().effectivePassed)
    }

    @Test
    fun finalRestoredStateDoesNotTriggerWhenReplacementDeletesTrueAndAddsFalse() = runTest {
        val template = BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_COURSE_CANCELLED_STUDY)!!
        val rule = template.instantiate(scope).copy(enabled = true)
        val replacementEvent = courseEventWithChanges(
            mondayMorning,
            listOf(
                FieldChange(
                    path = "/occurrenceOverrides/byId/ov_cancel/canceled",
                    kind = FieldChangeKind.REMOVED,
                    before = JsonValue.Bool(true),
                    after = null
                ),
                FieldChange(
                    path = "/occurrenceOverrides/byId/ov_edit/canceled",
                    kind = FieldChangeKind.ADDED,
                    before = null,
                    after = JsonValue.Bool(false)
                )
            )
        )
        val engine = engineAt(at = mondayMorning, timelineService = StaticTimelineService(emptyList()))

        val run = engine.dryRun(rule, mondayMorning, triggerEvent = replacementEvent)

        assertEquals(RunStatus.CONDITIONS_NOT_MET, run.status)
        assertFalse(run.evaluations.single().effectivePassed)
        assertTrue(run.outcomes.isEmpty())
    }

    @Test
    fun unsupportedCancellationEvidenceIsUnknownRatherThanTriggering() = runTest {
        val template = BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_COURSE_CANCELLED_STUDY)!!
        val rule = template.instantiate(scope).copy(enabled = true)
        val unsupportedEvent = courseEventWithChanges(
            mondayMorning,
            listOf(
                FieldChange(
                    path = "/occurrence/status",
                    kind = FieldChangeKind.MODIFIED,
                    before = JsonValue.Str("SCHEDULED"),
                    after = JsonValue.Str("PENDING_REVIEW")
                )
            )
        )
        val engine = engineAt(at = mondayMorning, timelineService = StaticTimelineService(emptyList()))

        val run = engine.dryRun(rule, mondayMorning, triggerEvent = unsupportedEvent)

        assertEquals(RunStatus.CONDITIONS_NOT_MET, run.status)
        val evaluation = run.evaluations.single()
        assertEquals(Certainty.UNKNOWN, evaluation.certainty)
        assertFalse(evaluation.effectivePassed)
        assertTrue(run.outcomes.isEmpty())
    }

    @Test
    fun queuedCancellationDoesNotExecuteAfterRestoreBeforeWake() = runTest {
        val template = BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_COURSE_CANCELLED_STUDY)!!
        val rule = template.instantiate(scope).copy(enabled = true)
        val event = courseCancellationEvent(mondayMorning)
        val ruleStore = InMemoryAutomationRuleStore()
        ruleStore.upsert(rule)
        val engine = engineAt(
            at = mondayMorning,
            timelineService = StaticTimelineService(emptyList()),
            courseCancellationActive = false,
            ruleStore = ruleStore
        )

        val result = engine.executeTrigger(DomainEventTriggerSupport.triggerInstance(rule.id, event))

        val executed = result as TriggerExecutionResult.Executed
        assertEquals(RunStatus.CONDITIONS_NOT_MET, executed.run.status)
        assertTrue("复课后的 queued cancellation 不得产生任何动作", executed.run.outcomes.isEmpty())
        assertTrue(executed.run.evaluations.single().reason?.contains("当前已无有效停课") == true)
    }

    @Test
    fun expiredWeatherCacheIsUnknownAndDoesNotTriggerTemplate() = runTest {
        val template = BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_EARLY_RAIN_UMBRELLA)!!
        val rule = acceptWeatherAndEnable(template.instantiate(scope))
        val staleSnapshotBase = mondayMorning.minusSeconds(2 * 3600)
        val engine = engineAt(
            at = mondayMorning,
            timelineService = StaticTimelineService(listOf(timelineEvent(mondayMorning.plusSeconds(1800)))),
            weatherProvider = StaticWeatherProvider(WeatherProviderResult.Success(weatherSnapshot(staleSnapshotBase)))
        )

        val run = engine.dryRun(rule, mondayMorning)

        assertEquals(RunStatus.CONDITIONS_NOT_MET, run.status)
        val weather = run.evaluations.single { it.conditionType == BuiltinAutomationTypes.CONDITION_WEATHER_PRECIPITATION }
        assertEquals(Certainty.UNKNOWN, weather.certainty)
        assertTrue("过期天气必须给出可审计原因，实际=" + weather.reason, weather.reason?.contains("可信缓存") == true)
        assertTrue(run.outcomes.isEmpty())
    }

    @Test
    fun unavailableWeatherIsUnknownAndDoesNotTriggerTemplate() = runTest {
        val template = BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_EARLY_RAIN_UMBRELLA)!!
        val rule = acceptWeatherAndEnable(template.instantiate(scope))
        val engine = engineAt(
            at = mondayMorning,
            timelineService = StaticTimelineService(listOf(timelineEvent(mondayMorning.plusSeconds(1800)))),
            weatherProvider = StaticWeatherProvider(
                WeatherProviderResult.Unavailable(
                    providerId = "met-norway",
                    reason = WeatherUnavailableReason.NETWORK_ERROR,
                    detail = "合成网络失败"
                )
            )
        )

        val run = engine.dryRun(rule, mondayMorning)

        assertEquals(RunStatus.CONDITIONS_NOT_MET, run.status)
        assertTrue(run.outcomes.isEmpty())
        val weather = run.evaluations.single { it.conditionType == BuiltinAutomationTypes.CONDITION_WEATHER_PRECIPITATION }
        assertEquals(Certainty.UNKNOWN, weather.certainty)
        assertFalse(weather.effectivePassed)
    }

    @Test
    fun rateLimitedWeatherIsUnknownAndDoesNotTriggerTemplate() = runTest {
        val template = BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_EARLY_RAIN_UMBRELLA)!!
        val rule = acceptWeatherAndEnable(template.instantiate(scope))
        val engine = engineAt(
            at = mondayMorning,
            timelineService = StaticTimelineService(listOf(timelineEvent(mondayMorning.plusSeconds(1800)))),
            weatherProvider = StaticWeatherProvider(
                WeatherProviderResult.Unavailable(
                    providerId = "met-norway",
                    reason = WeatherUnavailableReason.RATE_LIMITED,
                    detail = "合成限流"
                )
            )
        )

        val run = engine.dryRun(rule, mondayMorning)

        assertEquals(RunStatus.CONDITIONS_NOT_MET, run.status)
        assertEquals(
            Certainty.UNKNOWN,
            run.evaluations.single { it.conditionType == BuiltinAutomationTypes.CONDITION_WEATHER_PRECIPITATION }.certainty
        )
        assertTrue(run.outcomes.isEmpty())
    }

    @Test
    fun missingPrecipitationFieldsAreUnknownAndDoNotTriggerTemplate() = runTest {
        val template = BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_EARLY_RAIN_UMBRELLA)!!
        val rule = acceptWeatherAndEnable(template.instantiate(scope))
        val base = weatherSnapshot(mondayMorning)
        val missingFields = base.copy(
            periods = listOf(
                base.periods.single().copy(
                    precipitationProbabilityPercent = null,
                    precipitationAmountMillimeters = null,
                    weatherSymbol = null
                )
            )
        )
        val engine = engineAt(
            at = mondayMorning,
            timelineService = StaticTimelineService(listOf(timelineEvent(mondayMorning.plusSeconds(1800)))),
            weatherProvider = StaticWeatherProvider(WeatherProviderResult.Success(missingFields))
        )

        val run = engine.dryRun(rule, mondayMorning)

        assertEquals(RunStatus.CONDITIONS_NOT_MET, run.status)
        val weather = run.evaluations.single { it.conditionType == BuiltinAutomationTypes.CONDITION_WEATHER_PRECIPITATION }
        assertEquals(Certainty.UNKNOWN, weather.certainty)
        assertTrue(weather.reason?.contains("降水") == true)
        assertTrue(run.outcomes.isEmpty())
    }

    @Test
    fun noConsentAndStartedOrAfternoonClassesCannotPassRainTemplate() = runTest {
        val template = BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_EARLY_RAIN_UMBRELLA)!!
        val rule = template.instantiate(scope).copy(enabled = true)
        val weather = StaticWeatherProvider(WeatherProviderResult.Success(weatherSnapshot(mondayMorning)))
        val engine = engineAt(mondayMorning, StaticTimelineService(listOf(timelineEvent(mondayMorning.plusSeconds(600)))), weather)
        val unconfirmed = engine.dryRun(rule, mondayMorning)
        assertEquals(RunStatus.CONDITIONS_NOT_MET, unconfirmed.status)
        assertTrue(unconfirmed.evaluations.single().reason!!.contains("同意"))
        assertEquals(0, weather.calls)
        for (start in listOf(mondayMorning, mondayMorning.plusSeconds(21600))) {
            val late = engineAt(mondayMorning, StaticTimelineService(listOf(timelineEvent(start))), weather)
            assertEquals(RunStatus.CONDITIONS_NOT_MET, late.dryRun(acceptWeatherAndEnable(rule), mondayMorning).status)
        }
    }

    @Test
    fun expiredTemplateDoesNotReplayOnWakeOrRedelivery() = runTest {
        for (template in BuiltinAutomationTemplates.all) {
            val rule = template.instantiate(scope).copy(enabled = true)
            val store = InMemoryAutomationRuleStore()
            store.upsert(rule)
            val engine = engineAt(mondayMorning.plusSeconds(7200), StaticTimelineService(emptyList()), ruleStore = store)
            val trigger = if (rule.trigger is TriggerSpec.OnEvent) {
                DomainEventTriggerSupport.triggerInstance(rule.id, courseCancellationEvent(mondayMorning))
            } else TriggerInstance(rule.id, "missed", mondayMorning)
            val result = engine.executeTrigger(trigger) as TriggerExecutionResult.Executed
            assertEquals(RunStatus.CONDITIONS_NOT_MET, result.run.status)
            assertTrue(result.run.statusReason!!.contains("不补发"))
            assertTrue(result.run.outcomes.isEmpty())
            assertTrue(engine.executeTrigger(trigger) is TriggerExecutionResult.Duplicate)
        }
    }

    @Test
    fun cancellationRemainsSuggestionOnlyForLegacySavedRules() = runTest {
        val template = BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_COURSE_CANCELLED_STUDY)!!
        val rule = template.instantiate(scope)
        val legacy = rule.copy(enabled = true, actions = rule.actions + ActionSpec(BuiltinAutomationTypes.ACTION_CREATE_PERSONAL_EVENT))
        val engine = engineAt(mondayMorning, StaticTimelineService(emptyList()))
        val run = engine.dryRun(legacy, mondayMorning, courseCancellationEvent(mondayMorning))
        assertEquals(BuiltinAutomationTypes.ACTION_LOCAL_NOTIFICATION, run.outcomes.single().actionType)
    }

    private fun acceptWeatherAndEnable(rule: AutomationRule): AutomationRule = rule.copy(
        enabled = true,
        conditions = rule.conditions.map { spec ->
            if (spec.type == BuiltinAutomationTypes.CONDITION_WEATHER_PRECIPITATION) {
                spec.copy(config = JsonValue.Obj(spec.config.fields + ("termsAccepted" to JsonValue.Bool(true))))
            } else {
                spec
            }
        }
    )

    private fun engineAt(
        at: Instant,
        timelineService: TimelineService,
        weatherProvider: WeatherProvider? = null,
        commuteMinutes: Int? = null,
        utilityReadings: List<UtilityBalanceReading> = emptyList(),
        courseCancellationActive: Boolean? = true,
        ruleStore: InMemoryAutomationRuleStore = InMemoryAutomationRuleStore(),
        lastRefresh: Instant = at.minusSeconds(60),
        notificationPort: LocalNotificationActionPort? = null
    ): DefaultAutomationEngine {
        val conditions = BuiltinConditionEvaluators(
            zoneProvider = { zone },
            campusPresencePort = null,
            focusStatePort = null,
            commuteDurationPort = object : CommuteDurationPort {
                override suspend fun estimateMinutes(
                    scope: SchoolAccountScope,
                    fromCampus: cn.edu.haut.campus.core.model.CampusId?,
                    toCampus: cn.edu.haut.campus.core.model.CampusId?,
                    at: Instant
                ): Int? = commuteMinutes
            },
            dataFreshnessPort = object : DataFreshnessPort {
                override suspend fun lastSuccessfulAt(
                    scope: SchoolAccountScope,
                    capability: cn.edu.haut.campus.core.model.CapabilityKind
                ) = lastRefresh
            },
            weatherProvider = weatherProvider,
            weatherLocationPort = object : WeatherLocationPort {
                override suspend fun referencePoint(scope: SchoolAccountScope, campusId: cn.edu.haut.campus.core.model.CampusId?): GeoPoint =
                    GeoPoint(34.8301, 113.5406)
            },
            utilityBalanceReadPort = object : UtilityBalanceReadPort {
                override suspend fun latestSamples(scope: SchoolAccountScope): List<UtilityBalanceReading> = utilityReadings
            },
            courseCancellationStatePort = object : CourseCancellationStatePort {
                override suspend fun hasActiveCancellation(
                    scope: SchoolAccountScope,
                    courseRef: EntityRef,
                    overrideIds: Set<String>
                ): Boolean? = courseCancellationActive
            }
        )
        val actions = BuiltinActionExecutors(
            notificationPort = notificationPort,
            personalEventStore = null,
            refreshPort = null,
            zoneProvider = { zone }
        )
        val registry = AutomationExtensionRegistry(
            initialTriggerProviders = builtinTriggerProviders(),
            initialConditionEvaluators = conditions.all(),
            initialActionExecutors = actions.all()
        )
        return DefaultAutomationEngine(
            ruleStore = ruleStore,
            runStore = InMemoryAutomationRunStore(),
            dedupeStore = InMemoryAutomationDedupeStore(),
            registry = registry,
            clock = Clock.fixed(at, ZoneOffset.UTC),
            timelineService = timelineService
        )
    }

    private fun weatherSnapshot(at: Instant): WeatherSnapshot {
        val provenance = provenance(at)
        return WeatherSnapshot(
            providerId = "met-norway",
            location = GeoPoint(34.8301, 113.5406),
            fetchedAt = at.minusSeconds(300),
            validFrom = at.minusSeconds(600),
            validUntil = at.plusSeconds(6 * 3600),
            cacheExpiresAt = at.plusSeconds(3600),
            attributionLines = listOf("Data from MET Norway"),
            licenseUrl = "https://api.met.no/doc/License",
            termsUrl = "https://api.met.no/doc/TermsOfService",
            periods = listOf(
                WeatherPeriodForecast(
                    start = at.minusSeconds(600),
                    end = at.plusSeconds(3000),
                    precipitationProbabilityPercent = 80,
                    precipitationAmountMillimeters = BigDecimal("1.2"),
                    weatherSymbol = "rain",
                    temperatureCelsius = BigDecimal("8.5")
                )
            ),
            provenance = provenance.copy(providerId = "met-norway")
        )
    }

    private fun utilityReading(at: Instant, balanceCents: Long): UtilityBalanceReading = UtilityBalanceReading(
        meterId = "online/electricity/room-1/device-1",
        balanceCents = balanceCents,
        sampledAt = at,
        provenance = provenance(at)
    )

    private fun courseEventWithChanges(at: Instant, changes: List<FieldChange>): DomainEvent.CourseChanged =
        courseCancellationEvent(at).copy(diff = FieldDiff(changes))

    private fun courseCancellationEvent(at: Instant): DomainEvent.CourseChanged {
        val ref = EntityRef(EntityType.COURSE, "course-1", scope)
        return DomainEvent.CourseChanged(
            eventId = "course-cancel-1",
            scope = scope,
            occurredAt = at,
            courseRef = ref,
            change = ChangeKind.UPDATED,
            diff = FieldDiff(
                listOf(
                    FieldChange(
                        path = "/occurrenceOverrides/byId/ov_cancel/canceled",
                        kind = FieldChangeKind.MODIFIED,
                        before = JsonValue.Bool(false),
                        after = JsonValue.Bool(true)
                    )
                )
            )
        )
    }

    private fun commuteEvent(destination: String): TimelineEvent = timelineEvent(mondayMorning.plusSeconds(3600)).copy(
        place = cn.edu.haut.campus.core.model.PlaceRef(
            "haut/$destination/building/a", scope.schoolId, cn.edu.haut.campus.core.model.CampusId(destination)
        )
    )

    private fun timelineEvent(start: Instant): TimelineEvent {
        val ref = EntityRef(EntityType.COURSE, "course-1", scope)
        val provenance = provenance(mondayMorning)
        return TimelineEvent(
            id = TimelineEventId("course:course-1"),
            scope = scope,
            kind = TimelineKind.COURSE,
            title = "高等数学",
            start = start,
            end = start.plusSeconds(3600),
            zone = zone,
            place = null,
            source = cn.edu.haut.campus.core.model.SourceRef(ref, provenance),
            provenance = provenance,
            status = EventStatus.SCHEDULED,
            busy = BusyLevel.BUSY,
            revision = 1L
        )
    }

    private fun provenance(at: Instant): DataProvenance = DataProvenance(
        providerId = "test-provider",
        schoolId = scope.schoolId,
        accountId = scope.accountId,
        sourceSystem = "test-fixture",
        sourceRecordId = "fixture-1",
        fetchedAt = at,
        completeness = SnapshotCompleteness.COMPLETE,
        trust = VerificationLevel.MOCK_TESTED
    )

    private class StaticWeatherProvider(
        private val result: WeatherProviderResult
    ) : WeatherProvider {
        override val info: WeatherProviderInfo = WeatherProviderInfo(
            providerId = "met-norway",
            displayName = "MET Norway fixture",
            authenticationRequirement = WeatherAuthenticationRequirement.NONE,
            attributionLines = listOf("Data from MET Norway"),
            licenseUrl = "https://api.met.no/doc/License",
            termsUrl = "https://api.met.no/doc/TermsOfService"
        )

        var calls = 0
        override suspend fun forecast(request: WeatherForecastRequest): WeatherProviderResult {
            calls++
            return result
        }
    }

    private class StaticTimelineService(
        private val events: List<TimelineEvent>
    ) : TimelineService {
        override fun observe(scope: SchoolAccountScope, window: TimeWindow, filter: TimelineFilter): Flow<List<TimelineEvent>> =
            flowOf(events.filter { it.overlaps(window) && filter.matches(it) })

        override suspend fun busyBlocks(scope: SchoolAccountScope, window: TimeWindow, granularity: Duration) =
            emptyList<cn.edu.haut.campus.core.timeline.BusyBlock>()

        override suspend fun freeSlots(
            scope: SchoolAccountScope,
            window: TimeWindow,
            minLength: Duration,
            constraints: cn.edu.haut.campus.core.timeline.SlotConstraints
        ) = emptyList<cn.edu.haut.campus.core.timeline.FreeSlot>()
    }
}
