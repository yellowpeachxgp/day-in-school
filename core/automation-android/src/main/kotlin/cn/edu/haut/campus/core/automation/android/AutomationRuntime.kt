package cn.edu.haut.campus.core.automation.android

import android.content.Context
import androidx.room.withTransaction
import cn.edu.haut.campus.core.automation.ActionOutcomeStatus
import cn.edu.haut.campus.core.automation.AutomationEngine
import cn.edu.haut.campus.core.automation.AutomationExtensionRegistry
import cn.edu.haut.campus.core.automation.AutomationKeys
import cn.edu.haut.campus.core.automation.AutomationRule
import cn.edu.haut.campus.core.automation.AutomationRun
import cn.edu.haut.campus.core.automation.AutomationRunLink
import cn.edu.haut.campus.core.automation.BuiltinActionExecutors
import cn.edu.haut.campus.core.automation.BuiltinAutomationTemplates
import cn.edu.haut.campus.core.automation.BuiltinAutomationTypes
import cn.edu.haut.campus.core.automation.BuiltinConditionEvaluators
import cn.edu.haut.campus.core.automation.BuiltinTriggerPlanner
import cn.edu.haut.campus.core.automation.DataFreshnessPort
import cn.edu.haut.campus.core.automation.DefaultAutomationEngine
import cn.edu.haut.campus.core.automation.DomainEventTriggerSupport
import cn.edu.haut.campus.core.automation.FocusStatePort
import cn.edu.haut.campus.core.automation.HomeRefreshActionPort
import cn.edu.haut.campus.core.automation.HttpsWeatherHttpTransport
import cn.edu.haut.campus.core.automation.MetNorwayWeatherProvider
import cn.edu.haut.campus.core.automation.PlannedTriggerInstance
import cn.edu.haut.campus.core.automation.TriggerExecutionResult
import cn.edu.haut.campus.core.automation.TriggerInstance
import cn.edu.haut.campus.core.automation.TriggerSpec
import cn.edu.haut.campus.core.automation.WeatherHttpTransport
import cn.edu.haut.campus.core.automation.builtinTriggerProviders
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.database.automationDatabase
import cn.edu.haut.campus.core.database.automationEntityWritePort
import cn.edu.haut.campus.core.database.automationScope
import cn.edu.haut.campus.core.events.CanonicalEventEnvelopeCodec
import cn.edu.haut.campus.core.events.CanonicalJson
import cn.edu.haut.campus.core.events.DomainEvent
import cn.edu.haut.campus.core.events.DomainEventCodecRegistry
import cn.edu.haut.campus.core.model.CapabilityKind
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import cn.edu.haut.campus.core.timeline.CourseTimelineSource
import cn.edu.haut.campus.core.timeline.DefaultTimelineService
import cn.edu.haut.campus.core.timeline.ExamTimelineSource
import cn.edu.haut.campus.core.timeline.PersonalTimelineSource
import cn.edu.haut.campus.core.timeline.PracticeTimelineSource
import cn.edu.haut.campus.core.timeline.TimelineService
import cn.edu.haut.campus.core.vault.EntityWriter
import cn.edu.haut.campus.core.vault.RoomEventOutbox
import cn.edu.haut.campus.core.vault.RoomPersonalEventStore
import cn.edu.haut.campus.core.vault.RoomSearchIndex
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class AutomationOutboxConsumptionException(eventId: String, cause: Throwable? = null) :
    IllegalStateException("自动化 outbox 事件处理失败，保留未 ack 等待补处理: " + eventId, cause)

data class AutomationWakeSummary(
    val geofenceEventsPublished: Int,
    val utilityEventsPublished: Int,
    val outboxEventsConsumed: Int,
    val scheduledTriggersFired: Int,
    val nextWakeAt: Instant?
)

/** 当前账号的自动化运行时组合根：Room store、纯 JVM 引擎、内置 SPI、批量调度与 outbox 消费。 */
class AutomationRuntime internal constructor(
    private val appContext: Context,
    private val session: ActiveSession,
    private val homeRefreshPort: HomeRefreshActionPort?,
    private val clock: Clock = Clock.systemUTC(),
    weatherTransport: WeatherHttpTransport = HttpsWeatherHttpTransport()
) {
    private val repository: CampusRepository = session.repository
    private val database: HautDatabase = repository.automationDatabase
    val scope: SchoolAccountScope = repository.automationScope
    val campusZone get() = repository.timeZone

    private val ruleStore = RoomAutomationRuleStore(database, scope, clock::instant)
    private val runStore = RoomAutomationRunStore(database)
    private val dedupeStore = RoomAutomationDedupeStore(database)
    private val checkpointStore = RoomAutomationActionCheckpointStore(database)
    private val outbox = RoomEventOutbox(database)
    private val geofenceMonitor = CoarseGeofenceMonitor(appContext, database, scope, outbox = outbox)
    private val utilityBalanceProjector = UtilityBalanceEventProjector(database, scope, outbox = outbox)
    private val utilityBalanceHistoryProvider = RoomUtilityBalanceHistoryProvider(database, scope)
    private val utilityBalanceReadPort = RoomUtilityBalanceReadPort(database, scope)
    private val weatherLocationPort = RepositoryWeatherLocationPort(repository)
    private val courseCancellationStatePort = RoomCourseCancellationStatePort(database, scope) {
        clock.instant().atZone(repository.timeZone).toLocalDate()
    }
    private val weatherProvider = MetNorwayWeatherProvider(
        transport = weatherTransport,
        clock = clock,
        cacheStore = FileWeatherResponseCacheStore(appContext, scope)
    )
    private val wakeRunner = ExclusiveWakeRunner()

    private val personalEventStore: RoomPersonalEventStore? =
        (repository.automationEntityWritePort as? EntityWriter)?.let { writer ->
            RoomPersonalEventStore(
                database = database,
                scope = scope,
                writer = writer,
                searchIndex = RoomSearchIndex(database)
            )
        }

    private val zoneProvider: (cn.edu.haut.campus.core.automation.RunContext) -> java.time.ZoneId = {
        repository.timeZone
    }
    private val timelineService: TimelineService = run {
        val courseInput = RepositoryCourseScheduleTimelineInputProvider(repository, scope, repository.timeZone)
        val examInput = RepositoryExamTimelineInputProvider(repository, scope, repository.timeZone)
        val sources = buildList {
            add(CourseTimelineSource(courseInput))
            add(PracticeTimelineSource(courseInput))
            add(ExamTimelineSource(examInput))
            personalEventStore?.let { add(PersonalTimelineSource(it)) }
        }
        DefaultTimelineService(sources)
    }

    private val registry = AutomationExtensionRegistry().also { registry ->
        builtinTriggerProviders().forEach(registry::registerTriggerProvider)
        BuiltinConditionEvaluators(
            zoneProvider = zoneProvider,
            campusPresencePort = geofenceMonitor,
            focusStatePort = RepositoryFocusStatePort(repository),
            commuteDurationPort = null,
            courseCampusPort = RepositoryCourseCampusPort(scope, repository.timetableRepository.buildingsFlow) {
                repository.campusServicesRepository.preferencesFlow.first().selectedCampusId
            },
            dataFreshnessPort = RepositoryDataFreshnessPort(repository),
            weatherProvider = weatherProvider,
            weatherLocationPort = weatherLocationPort,
            utilityBalanceReadPort = utilityBalanceReadPort,
            courseCancellationStatePort = courseCancellationStatePort
        ).all().forEach(registry::registerConditionEvaluator)
        BuiltinActionExecutors(
            notificationPort = AutomationNotificationPoster(appContext, accountScope(), clock),
            personalEventStore = personalEventStore,
            refreshPort = homeRefreshPort,
            zoneProvider = zoneProvider
        ).all().forEach(registry::registerActionExecutor)
    }

    private val executionEngine = DefaultAutomationEngine(
        ruleStore = ruleStore,
        runStore = runStore,
        dedupeStore = dedupeStore,
        registry = registry,
        clock = clock,
        timelineService = timelineService,
        checkpointStore = checkpointStore
    )

    // 直接唤醒也与保存、暂停串行。批量唤醒和事件消费已持有同一把锁，不能再次进入。
    val engine: AutomationEngine = object : AutomationEngine by executionEngine {
        override suspend fun onTrigger(ruleId: String, triggerInstanceKey: String) {
            executeDirect(ruleId, triggerInstanceKey, null)
        }

        override suspend fun executeTrigger(instance: TriggerInstance): TriggerExecutionResult =
            executeDirect(instance.ruleId, instance.triggerInstanceKey, instance)
    }

    private suspend fun executeDirect(
        ruleId: String,
        key: String,
        supplied: TriggerInstance?
    ): TriggerExecutionResult = wakeRunner.call {
        requireCurrent()
        val rule = requireNotNull(ruleStore.get(ruleId)) { "规则不存在，请刷新列表" }
        val cutoff = requireNotNull(activationCutoff(ruleId)) { "规则尚未激活" }
        val now = clock.instant()
        require(rule.enabled && supplied?.firedAt?.isBefore(cutoff) != true &&
            supplied?.event?.occurredAt?.isBefore(cutoff) != true) { "规则已暂停或触发早于本次授权" }
        val instance = when (rule.trigger) {
            is TriggerSpec.AtTime, is TriggerSpec.BeforeEvent -> {
                // 只有实例键的回调也必须还原原定时间，不能拿收到回调的时间补作授权。
                val plan = requireNotNull(planRule(rule, now).singleOrNull { it.triggerInstanceKey == key }) {
                    "当前规则没有对应的定时触发"
                }
                require(supplied == null || (supplied.event == null && supplied.firedAt == plan.fireAt)) {
                    "触发时间与当前计划不符"
                }
                TriggerInstance(ruleId, key, plan.fireAt, source = plan.source)
            }
            is TriggerSpec.Plugin -> supplied ?: TriggerInstance(ruleId, key, now)
            else -> {
                val event = requireNotNull(supplied?.event) { "该触发必须携带原始事件" }
                requireNotNull(outboxProcessor().resolveTrigger(rule, event)) { "事件与当前规则或授权时间不符" }
            }
        }
        require(!instance.firedAt.isBefore(cutoff) && !instance.firedAt.isAfter(now)) { "触发不在有效授权时间内" }
        executionEngine.executeTrigger(instance)
    }

    private suspend fun activationCutoff(ruleId: String): Instant? =
        database.automationDao().getRule(ruleId)?.activatedAtEpochMs?.let(Instant::ofEpochMilli)

    fun observeRules(): Flow<List<AutomationRule>> = ruleStore.observeRules()

    /** 通知可能比运行记录提交更早被点击，与唤醒串行后才读取最终记录。 */
    suspend fun notificationRun(link: AutomationRunLink): AutomationRun? = wakeRunner.call {
        if (!accountScope().isActive(appContext) || !clock.instant().isBefore(link.expiresAt)) return@call null
        val run = runStore.get(link.runId) ?: return@call null
        val rule = ruleStore.get(run.ruleId) ?: return@call null
        val activation = database.automationDao().getRule(rule.id)?.activatedAtEpochMs ?: return@call null
        run.takeIf {
            rule.enabled && AutomationKeys.sha256Hex(rule.id) == link.ruleDigest &&
                !run.dryRun && run.firedAt.toEpochMilli() >= activation &&
                run.outcomes.any { it.actionType == BuiltinAutomationTypes.ACTION_LOCAL_NOTIFICATION &&
                    it.status == ActionOutcomeStatus.SUCCESS }
        }
    }

    suspend fun upsertRule(rule: AutomationRule): AutomationWakeSummary = wakeRunner.call {
        requireCurrent()
        require(rule.scope == scope) { "只能写入当前档案的规则" }
        BuiltinAutomationTemplates.validationError(rule)?.let { throw IllegalArgumentException(it) }
        ruleStore.upsert(rule)
        rescheduleAfterEdit(rule.id)
    }

    suspend fun deleteRule(ruleId: String): AutomationWakeSummary = wakeRunner.call {
        requireCurrent()
        if (ruleStore.get(ruleId) != null) {
            val dao = database.automationDao()
            database.withTransaction {
                dao.deleteCheckpointsForRule(ruleId)
                dao.deleteDedupeForRule(ruleId)
                dao.deleteRunsForRule(ruleId)
                ruleStore.delete(ruleId)
            }
        }
        rescheduleAfterEdit(ruleId)
    }

    suspend fun setRuleEnabled(ruleId: String, enabled: Boolean): AutomationWakeSummary = wakeRunner.call {
        requireCurrent()
        val rule = requireNotNull(ruleStore.get(ruleId)) { "规则不存在，请刷新列表" }
        ruleStore.upsert(rule.copy(enabled = enabled))
        rescheduleAfterEdit(ruleId)
    }

    /** 编辑不消费历史事件。暂停和删除立即撤销已投递通知，再按剩余规则重排。 */
    private suspend fun rescheduleAfterEdit(ruleId: String): AutomationWakeSummary {
        AutomationNotificationPoster.cancel(appContext, accountScope(), ruleId)
        val now = clock.instant()
        val next = planEnabledRules(now).firstOrNull { it.second.fireAt.isAfter(now) }?.second
        AutomationAlarmScheduler.synchronize(appContext, accountScope(), next)
        return AutomationWakeSummary(0, 0, 0, 0, next?.fireAt)
    }

    private fun requireCurrent() {
        check(repository.profileDataWiper.wipeState.value.allowsAccess) { "清除未完成，自动化已暂停" }
        repository.requireActiveSession()
        check(repository.sessionGeneration == session.generation) { "身份已变更，请重新打开自动化" }
    }

    suspend fun dryRun(rule: AutomationRule, at: Instant = clock.instant()): AutomationRun {
        requireCurrent()
        require(rule.scope == scope) { "只能试运行当前档案的规则" }
        val trigger = rule.trigger as? TriggerSpec.OnEvent
        val event = if (rule.enabled && trigger != null &&
            rule.templateId == BuiltinAutomationTemplates.TEMPLATE_COURSE_CANCELLED_STUDY
        ) {
            latestCourseChange(database, scope, trigger)
        } else null
        return engine.dryRun(rule, at, event)
    }

    /**
     * 批量唤醒入口：低频粗围栏采样 → outbox at-least-once 消费 → 到期时间触发补处理 → 下一次 inexact 唤醒。
     * 进程在任意点被杀都不会重复副作用：事件不提前 ack、dedupe/checkpoint/run 三层对账。
     */
    suspend fun processWake(reason: String): AutomationWakeSummary = wakeRunner.call {
        processWakeExclusive(reason)
    }

    private suspend fun processWakeExclusive(reason: String): AutomationWakeSummary {
        requireCurrent()
        val enabled = ruleStore.list().filter { it.enabled }
        if (enabled.isEmpty()) {
            AutomationAlarmScheduler.cancel(appContext, accountScope())
            return AutomationWakeSummary(0, 0, 0, 0, null)
        }
        // wipe/账号异常导致周期任务被取消后，任何后续手动或闹钟唤醒都必须自愈 backstop；
        // UPDATE 是幂等重排，不是保活循环。
        AutomationRuntimeCoordinator.schedulePeriodic(appContext, accountScope())
        val publishedGeofence = if (enabled.any { it.trigger is TriggerSpec.Geofence }) {
            geofenceMonitor.sampleAndPublish()
        } else 0
        val publishedUtility = if (enabled.any { it.trigger is TriggerSpec.Threshold }) {
            utilityBalanceProjector.publishChangedBalances()
        } else 0
        val readsEvents = enabled.any {
            it.trigger is TriggerSpec.Geofence || it.trigger is TriggerSpec.Threshold || it.trigger is TriggerSpec.OnEvent
        }
        val consumed = if (readsEvents) consumeOutboxExclusive() else 0
        val now = clock.instant()
        val planned = planEnabledRules(now)
        val activationCutoffs = database.automationDao().getRulesSnapshot().associate { row ->
            row.id to row.activatedAtEpochMs?.let(Instant::ofEpochMilli)
        }
        val due = planned.filter { (rule, trigger) ->
            val cutoff = activationCutoffs[rule.id]
            cutoff != null && !trigger.fireAt.isAfter(now) && !trigger.fireAt.isBefore(cutoff)
        }
        var fired = 0
        for ((rule, trigger) in due) {
            val result = executionEngine.executeTrigger(
                TriggerInstance(
                    ruleId = rule.id,
                    triggerInstanceKey = trigger.triggerInstanceKey,
                    firedAt = trigger.fireAt,
                    source = trigger.source + ":" + reason.take(24)
                )
            )
            if (result is TriggerExecutionResult.Executed &&
                result.run.outcomes.any { it.status == ActionOutcomeStatus.SUCCESS }) fired++
        }
        val replanned = planEnabledRules(clock.instant())
        val next = replanned.filter { it.second.fireAt.isAfter(clock.instant()) }
            .minByOrNull { it.second.fireAt }?.second
        AutomationAlarmScheduler.synchronize(appContext, accountScope(), next)
        return AutomationWakeSummary(
            geofenceEventsPublished = publishedGeofence,
            utilityEventsPublished = publishedUtility,
            outboxEventsConsumed = consumed,
            scheduledTriggersFired = fired,
            nextWakeAt = next?.fireAt
        )
    }

    /** 消费一批当前未 ack 事件；与完整 processWake 共用同一互斥，避免并发 ack/执行交错。 */
    suspend fun consumeOutboxOnce(): Int = wakeRunner.call {
        requireCurrent()
        consumeOutboxExclusive()
    }

    private suspend fun consumeOutboxExclusive(): Int = outboxProcessor().consumeOnce()

    private fun outboxProcessor() = AutomationOutboxProcessor(
        outbox = outbox,
        ruleStore = ruleStore,
        engine = executionEngine,
        consumerGroup = CONSUMER_GROUP,
        clock = clock::instant,
        utilitySamplesProvider = { utilityBalanceHistoryProvider.samples() },
        activationCutoffProvider = { ruleId -> activationCutoff(ruleId) ?: Instant.MAX }
    )

    private suspend fun planRule(rule: AutomationRule, now: Instant): List<PlannedTriggerInstance> {
        val horizon = Duration.ofHours(36)
        val lookbehind = Duration.ofHours(2)
        return when (rule.trigger) {
            is TriggerSpec.AtTime -> BuiltinTriggerPlanner.planAtTime(rule, now, repository.timeZone, horizon, lookbehind)
            is TriggerSpec.BeforeEvent -> BuiltinTriggerPlanner.planBeforeEvent(rule, timelineService, now, horizon, lookbehind)
            else -> emptyList()
        }
    }

    private suspend fun planEnabledRules(now: Instant): List<Pair<AutomationRule, PlannedTriggerInstance>> =
        ruleStore.list().filter { it.enabled }
            .flatMap { rule -> planRule(rule, now).map { rule to it } }
            .sortedBy { it.second.fireAt }

    internal fun close() = outbox.close()

    private fun accountScope(): AccountBackgroundScope = AccountBackgroundScope.from(session)

    companion object {
        const val CONSUMER_GROUP: String = "automation"

        @Volatile private var instance: AutomationRuntime? = null

        fun bind(
            context: Context,
            session: ActiveSession,
            homeRefreshPort: HomeRefreshActionPort? = null
        ): AutomationRuntime = synchronized(this) {
            val expected = AccountBackgroundScope.from(session)
            instance?.takeIf { it.session === session }?.let { return@synchronized it }
            AutomationRuntime(context.applicationContext, session, homeRefreshPort).also { runtime ->
                instance = runtime
                session.repository.profileDataWiper.registerBeforeWipeHook("automation_runtime_wipe") {
                    runtime.wakeRunner.call {
                        AutomationRuntimeCoordinator.cancelForWipe(context.applicationContext, expected)
                        AutomationNotificationPoster.cancel(context.applicationContext, expected)
                    }
                }
                if (session.repository.profileDataWiper.wipeState.value.allowsAccess) {
                    AutomationRuntimeCoordinator.schedulePeriodic(context.applicationContext, expected)
                }
            }
        }

        fun current(session: ActiveSession): AutomationRuntime? = synchronized(this) {
            instance?.takeIf { it.session === session }
        }

        suspend fun deactivateCurrent(context: Context) {
            val old = synchronized(this) { instance.also { instance = null } } ?: return
            AutomationRuntimeCoordinator.cancelAll(context.applicationContext, AccountBackgroundScope.from(old.session))
            AutomationNotificationPoster.cancel(context.applicationContext, old.accountScope())
            AutomationAlarmScheduler.cancel(context.applicationContext, AccountBackgroundScope.from(old.session))
            // Runtime 独占一个 outbox 门面；账号切换时必须摘除强引用 observer，避免被长寿命数据库 tracker 钉住。
            old.close()
        }
    }
}

private class RepositoryFocusStatePort(
    private val repository: CampusRepository
) : FocusStatePort {
    override suspend fun isFocusActive(scope: SchoolAccountScope, now: Instant): Boolean =
        repository.campusServicesRepository.activeFocusSessionFlow.first() != null
}

private class RepositoryDataFreshnessPort(
    private val repository: CampusRepository
) : DataFreshnessPort {
    override suspend fun lastSuccessfulAt(scope: SchoolAccountScope, capability: CapabilityKind): Instant? {
        val prefs = repository.campusServicesRepository.preferencesFlow.first()
        val epochMs = when (capability) {
            CapabilityKind.TIMETABLE_READ,
            CapabilityKind.ACADEMIC_CALENDAR_READ,
            CapabilityKind.ACADEMIC_TERMS_READ -> academicDataFreshnessEpochMillis(prefs)
            CapabilityKind.UTILITIES -> prefs.lastUtilitySampleEpochMillis
            else -> null
        }
        return epochMs?.let(Instant::ofEpochMilli)
    }

    /** 专用键缺失时只允许用“当前学期”的 import audit 升级回填；跨学期历史不得冒充当前课表新鲜度。 */
    private suspend fun academicDataFreshnessEpochMillis(
        prefs: cn.edu.haut.campus.core.database.AppPreferencesState
    ): Long? {
        val currentTermId = repository.termRepository.currentTermFlow.first()?.id ?: return null
        return resolveAcademicDataFreshnessEpochMs(
            prefs = prefs,
            currentTermId = currentTermId,
            importAudits = repository.timetableRepository.importAuditsFlow.first()
        )
    }
}

/** 试跑读取已提交的最近一次课程变更（含已消费事件），不改变消费进度、不伪造停课。 */
internal suspend fun latestCourseChange(
    database: HautDatabase,
    scope: SchoolAccountScope,
    trigger: TriggerSpec.OnEvent
): DomainEvent.CourseChanged? = database.vaultDao().getOutboxSnapshot().asSequence()
    .filter { it.eventType == "course.changed" }
    .mapNotNull { row ->
        runCatching {
            DomainEventCodecRegistry.DEFAULT.decode(
                CanonicalEventEnvelopeCodec.decode(CanonicalJson.of(row.envelopeJson))
            ) as? DomainEvent.CourseChanged
        }.getOrNull()
    }
    .filter { it.scope == scope && DomainEventTriggerSupport.matches(trigger, it) }
    .maxByOrNull { it.occurredAt }
