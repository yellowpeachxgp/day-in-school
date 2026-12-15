package cn.edu.haut.campus.core.automation.android

import cn.edu.haut.campus.core.automation.AutomationEngine
import cn.edu.haut.campus.core.automation.AutomationRule
import cn.edu.haut.campus.core.automation.AutomationRuleStore
import cn.edu.haut.campus.core.automation.BuiltinTriggerPlanner
import cn.edu.haut.campus.core.automation.ThresholdEvaluationContext
import cn.edu.haut.campus.core.automation.TriggerInstance
import cn.edu.haut.campus.core.automation.TriggerSpec
import cn.edu.haut.campus.core.events.DomainEvent
import cn.edu.haut.campus.core.events.DomainEventCodecRegistry
import cn.edu.haut.campus.core.events.EventOutbox
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.SchoolAccountScope
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/** domain_outbox 的自动化消费者；ack 只发生在全部匹配规则进入引擎幂等终局之后。 */
class AutomationOutboxProcessor(
    private val outbox: EventOutbox,
    private val ruleStore: AutomationRuleStore,
    private val engine: AutomationEngine,
    private val codecRegistry: DomainEventCodecRegistry = DomainEventCodecRegistry.DEFAULT,
    private val consumerGroup: String = AutomationRuntime.CONSUMER_GROUP,
    private val utilitySamplesProvider: suspend (SchoolAccountScope) -> List<DomainEvent.UtilityBalanceSampled> = { emptyList() },
    private val activationCutoffProvider: suspend (String) -> Instant? = { null },
    private val clock: () -> Instant = Instant::now
) {
    suspend fun consumeOnce(): Int {
        val rules = ruleStore.list().filter { it.enabled }
        if (rules.isEmpty()) return 0
        val pending = outbox.pendingUnacked(consumerGroup)
        if (pending.isEmpty()) return 0
        var consumed = 0
        for (record in pending) {
            val event = codecRegistry.decode(record.envelope)
            if (event is DomainEvent.VaultEntityChanged && event.actor == Actor.AUTOMATION) {
                // 自动化写入产生的新事件不得反向触发自动化；否则“创建日程→vault 事件→再创建”会形成后台反馈环。
                outbox.acknowledge(consumerGroup, event.eventId)
                consumed++
                continue
            }
            val utilitySamples = if (event is DomainEvent.UtilityBalanceSampled &&
                rules.any { it.scope == event.scope && it.trigger is TriggerSpec.Threshold }
            ) {
                utilitySamplesProvider(event.scope)
            } else {
                emptyList()
            }
            val instances = rules.mapNotNull { rule ->
                resolveTrigger(rule, event, utilitySamples)
            }
            var failureCause: Throwable? = null
            for (instance in instances) {
                try {
                    val result = engine.executeTrigger(instance)
                    if (result is cn.edu.haut.campus.core.automation.TriggerExecutionResult.Duplicate && result.existingRun == null) {
                        throw IllegalStateException("触发实例存在未完成的 PENDING lease 且无 run，保留 outbox 等待 lease 过期恢复")
                    }
                } catch (error: Throwable) {
                    if (error is CancellationException || error is Error) throw error
                    failureCause = error
                    break
                }
            }
            val failed = failureCause != null
            if (failed) throw AutomationOutboxConsumptionException(event.eventId, failureCause)
            outbox.acknowledge(consumerGroup, event.eventId)
            consumed++
        }
        return consumed
    }

    /** 直接唤醒与队列消费共用事件发生时间、阈值冷却和规则匹配，只有消费路径确认已读。 */
    internal suspend fun resolveTrigger(
        rule: AutomationRule,
        event: DomainEvent,
        samples: List<DomainEvent.UtilityBalanceSampled>? = null
    ): TriggerInstance? {
        if (!rule.enabled || rule.scope != event.scope) return null
        if (event is DomainEvent.VaultEntityChanged && event.actor == Actor.AUTOMATION) return null
        val cutoff = activationCutoffProvider(rule.id)
        if (cutoff != null && event.occurredAt.isBefore(cutoff)) return null
        val context = if (event is DomainEvent.UtilityBalanceSampled && rule.trigger is TriggerSpec.Threshold) {
            ThresholdEvaluationContext(
                previousSamples = samples ?: utilitySamplesProvider(event.scope),
                lastTriggeredAt = latestRunStartedAt(rule.id, cutoff),
                evaluatedAt = clock()
            )
        } else null
        return BuiltinTriggerPlanner.instanceForDomainEvent(rule, event, context)
    }

    private suspend fun latestRunStartedAt(ruleId: String, activationCutoff: Instant?): Instant? =
        engine.runs(ruleId).first()
            .filter { !it.dryRun && (activationCutoff == null || !it.startedAt.isBefore(activationCutoff)) }
            .maxByOrNull { it.startedAt }
            ?.startedAt
}
