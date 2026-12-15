package cn.edu.haut.campus.core.guide

import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.packages.datapack.DataPackMaterial
import cn.edu.haut.campus.core.packages.datapack.DisDatapackItem
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 材料 checklist 项；validDays 从用户标记完成时刻起算，到期后不再视为有效完成。 */
data class MaterialChecklistItem(
    val index: Int,
    val material: DataPackMaterial,
    val completedAt: Instant?,
    val expiresAt: Instant?,
    val expired: Boolean
) {
    val effectivelyCompleted: Boolean get() = completedAt != null && !expired
}

data class MaterialSource(val itemId: String, val index: Int, val revision: Long)

data class OpportunityProgressState(
    val snapshot: OpportunityProgressSnapshot,
    val assessment: EligibilityAssessment,
    val materials: List<MaterialChecklistItem>,
    val deadlineAt: Instant?,
    val deadlinePassed: Boolean
)

/** 机会中心进度与资格状态追踪；所有事实都以用户/计算输入显式记录，缺失不推断符合。 */
class OpportunityProgressTracker(
    private val store: GuideProgressStore,
    private val clock: Clock = Clock.systemUTC()
) {
    private val writeMutex = Mutex()

    suspend fun track(
        scope: SchoolAccountScope,
        guidePackage: GuidePackage,
        itemId: String
    ): OpportunityProgressState = writeMutex.withLock {
        val item = requireOpportunity(guidePackage, itemId)
        requireScopeSchool(scope, guidePackage)
        val existing = store.loadOpportunityProgress(scope, guidePackage.packId, itemId)
        val snapshot = if (existing == null) {
            val now = clock.instant()
            OpportunityProgressSnapshot(
                scope = scope,
                packId = guidePackage.packId,
                itemId = item.id,
                packVersion = guidePackage.version,
                artifactSha256 = guidePackage.artifactSha256,
                createdAt = now,
                updatedAt = now,
                personal = guidePackage.recordFor(item.id),
                revision = 1
            ).also { store.saveOpportunityProgress(it) }
        } else {
            ensureCompatible(existing, guidePackage, item.id)
            existing
        }
        evaluate(guidePackage, itemId, snapshot)
    }

    suspend fun load(
        scope: SchoolAccountScope,
        guidePackage: GuidePackage,
        itemId: String
    ): OpportunityProgressState? {
        val snapshot = store.loadOpportunityProgress(scope, guidePackage.packId, itemId) ?: return null
        ensureCompatible(snapshot, guidePackage, itemId)
        return evaluate(guidePackage, itemId, snapshot)
    }

    fun evaluate(
        guidePackage: GuidePackage,
        itemId: String,
        snapshot: OpportunityProgressSnapshot
    ): OpportunityProgressState {
        val item = requireOpportunity(guidePackage, itemId)
        ensureCompatible(snapshot, guidePackage, item.id)
        val assessment = OpportunityEligibilityEvaluator.assess(item, snapshot.facts, snapshot.eligibilityOverride)
        val now = clock.instant()
        val materials = item.materials.mapIndexed { index, material ->
            val completedAt = snapshot.completedMaterials[index]
            val validDays = material.validDays
            val expiresAt = listOfNotNull(
                completedAt?.let { at -> validDays?.let { at.plus(Duration.ofDays(it.toLong())) } },
                snapshot.personal?.versions?.get(index)?.validUntil
            ).minOrNull()
            MaterialChecklistItem(
                index = index,
                material = material,
                completedAt = completedAt,
                expiresAt = expiresAt,
                expired = expiresAt != null && !now.isBefore(expiresAt)
            )
        }
        snapshot.completedMaterials.keys.forEach { index ->
            if (index !in item.materials.indices) {
                throw GuidePersistenceException("opportunity 材料下标超出当前 artifact：" + index)
            }
        }
        val deadline = item.deadlineAt?.let { OffsetDateTime.parse(it).toInstant() }
        return OpportunityProgressState(
            snapshot = snapshot,
            assessment = assessment,
            materials = materials,
            deadlineAt = deadline,
            deadlinePassed = deadline != null && !now.isBefore(deadline)
        )
    }

    suspend fun recordFact(
        scope: SchoolAccountScope,
        guidePackage: GuidePackage,
        itemId: String,
        requirementId: String,
        satisfaction: RequirementSatisfaction,
        source: RequirementFactSource,
        note: String? = null
    ): OpportunityProgressState = writeMutex.withLock {
        val snapshot = loadCompatible(scope, guidePackage, itemId)
        val item = requireOpportunity(guidePackage, itemId)
        val requirement = item.requirements.firstOrNull { it.id == requirementId }
            ?: throw GuideOperationException("资格要求不存在：" + requirementId)
        if (source == RequirementFactSource.COMPUTED && !requirement.computable) {
            throw GuideOperationException("不可计算要求不能接受 COMPUTED 事实：" + requirementId)
        }
        val fact = OpportunityRequirementFact(satisfaction, source, note, clock.instant())
        val updated = touch(snapshot.copy(facts = snapshot.facts + (requirementId to fact)))
        store.saveOpportunityProgress(updated)
        evaluate(guidePackage, itemId, updated)
    }

    suspend fun clearFact(
        scope: SchoolAccountScope,
        guidePackage: GuidePackage,
        itemId: String,
        requirementId: String
    ): OpportunityProgressState = writeMutex.withLock {
        val snapshot = loadCompatible(scope, guidePackage, itemId)
        if (!snapshot.facts.containsKey(requirementId)) {
            throw GuideOperationException("资格事实不存在：" + requirementId)
        }
        val updated = touch(snapshot.copy(facts = snapshot.facts - requirementId))
        store.saveOpportunityProgress(updated)
        evaluate(guidePackage, itemId, updated)
    }

    suspend fun setMaterialCompleted(
        scope: SchoolAccountScope,
        guidePackage: GuidePackage,
        itemId: String,
        materialIndex: Int,
        completed: Boolean
    ): OpportunityProgressState = writeMutex.withLock {
        val snapshot = loadCompatible(scope, guidePackage, itemId)
        val item = requireOpportunity(guidePackage, itemId)
        if (materialIndex !in item.materials.indices) {
            throw GuideOperationException("材料下标不存在：" + materialIndex)
        }
        val updatedMaterials = if (completed) {
            snapshot.completedMaterials + (materialIndex to clock.instant())
        } else {
            snapshot.completedMaterials - materialIndex
        }
        val personal = snapshot.personal ?: requireNotNull(guidePackage.recordFor(itemId))
        val updated = touch(snapshot.copy(
            completedMaterials = updatedMaterials,
            personal = personal.copy(versions = personal.versions - materialIndex)
        ))
        store.saveOpportunityProgress(updated)
        evaluate(guidePackage, itemId, updated)
    }

    /** 预览和提交之间只比较本次编辑的步骤列表，避免覆盖另一端或另一个窗口的变动。 */
    suspend fun replaceTasks(
        scope: SchoolAccountScope,
        guidePackage: GuidePackage,
        itemId: String,
        expected: List<OpportunityTask>,
        tasks: List<OpportunityTask>
    ) = writeMutex.withLock {
        val snapshot = loadCompatible(scope, guidePackage, itemId)
        val record = snapshot.personal ?: requireNotNull(guidePackage.recordFor(itemId))
        if (record.tasks != expected) throw GuideOperationException("步骤已变化，请重新查看后再保存")
        if (tasks.size > 100) throw GuideOperationException("每个项目最多保存 100 个个人步骤")
        store.saveOpportunityProgress(touch(snapshot.copy(personal = record.copy(tasks = tasks))))
    }

    /** 仅在用户明确确认后登记自己的材料版本，复用时再次读取原记录，不重置原有效期。 */
    suspend fun confirmMaterial(
        scope: SchoolAccountScope,
        guidePackage: GuidePackage,
        itemId: String,
        index: Int,
        version: MaterialRevision,
        reuse: MaterialSource? = null
    ) = writeMutex.withLock {
        val snapshot = loadCompatible(scope, guidePackage, itemId)
        val record = snapshot.personal ?: requireNotNull(guidePackage.recordFor(itemId))
        if (index !in requireOpportunity(guidePackage, itemId).materials.indices) {
            throw GuideOperationException("未找到材料，请重新查看清单")
        }
        val now = clock.instant()
        var prepared = now
        var revision = version
        if (reuse != null) {
            val original = loadCompatible(scope, guidePackage, reuse.itemId)
            val source = evaluate(guidePackage, reuse.itemId, original).materials.getOrNull(reuse.index)
            if (reuse.itemId == itemId || source == null || !source.effectivelyCompleted ||
                original.revision != reuse.revision ||
                original.personal?.versions?.get(reuse.index) != version
            ) throw GuideOperationException("原材料已变化或过期，请重新核对")
            prepared = requireNotNull(source.completedAt)
            revision = version.copy(validUntil = source.expiresAt)
        }
        val next = touch(snapshot.copy(
            completedMaterials = snapshot.completedMaterials + (index to prepared),
            personal = record.copy(versions = record.versions + (index to revision))
        ))
        if (!evaluate(guidePackage, itemId, next).materials[index].effectivelyCompleted) {
            throw GuideOperationException("材料已过期，请准备新版本")
        }
        store.saveOpportunityProgress(next)
    }

    /** 明确选择按新版重新核对后才切换。保留个人步骤和进度，清空不再适用的判断与材料勾选。 */
    suspend fun reconfirm(scope: SchoolAccountScope, guidePackage: GuidePackage, itemId: String, revision: Long) =
        writeMutex.withLock {
            requireScopeSchool(scope, guidePackage)
            val old = store.loadOpportunityProgress(scope, guidePackage.packId, itemId)
                ?: throw GuideOperationException("申请记录已变化，请重新查看")
            if (old.scope != scope || old.packId != guidePackage.packId || old.itemId != itemId || old.revision != revision ||
                (old.artifactSha256 == guidePackage.artifactSha256 && old.packVersion == guidePackage.version)
            ) throw GuideOperationException("申请记录已变化，请重新查看")
            requireOpportunity(guidePackage, itemId)
            val personal = requireNotNull(guidePackage.recordFor(itemId)).copy(tasks = old.personal?.tasks.orEmpty())
            val next = touch(old.copy(
                artifactSha256 = guidePackage.artifactSha256, packVersion = guidePackage.version,
                completedMaterials = emptyMap(), facts = emptyMap(), eligibilityOverride = null, personal = personal
            )).copy(archives = old.archives + OpportunityArchive.capture(old))
            evaluate(guidePackage, itemId, next)
            store.saveOpportunityProgress(next)
        }

    suspend fun setOverride(
        scope: SchoolAccountScope,
        guidePackage: GuidePackage,
        itemId: String,
        state: EligibilityState,
        reason: String
    ): OpportunityProgressState = writeMutex.withLock {
        val snapshot = loadCompatible(scope, guidePackage, itemId)
        val manualOverride = ManualEligibilityOverride(state, reason, clock.instant())
        val updated = touch(snapshot.copy(eligibilityOverride = manualOverride))
        store.saveOpportunityProgress(updated)
        evaluate(guidePackage, itemId, updated)
    }

    suspend fun clearOverride(
        scope: SchoolAccountScope,
        guidePackage: GuidePackage,
        itemId: String
    ): OpportunityProgressState = writeMutex.withLock {
        val snapshot = loadCompatible(scope, guidePackage, itemId)
        if (snapshot.eligibilityOverride == null) throw GuideOperationException("资格人工修正不存在")
        val updated = touch(snapshot.copy(eligibilityOverride = null))
        store.saveOpportunityProgress(updated)
        evaluate(guidePackage, itemId, updated)
    }

    suspend fun setApplicationStatus(
        scope: SchoolAccountScope,
        guidePackage: GuidePackage,
        itemId: String,
        status: OpportunityApplicationStatus
    ): OpportunityProgressState = writeMutex.withLock {
        val snapshot = loadCompatible(scope, guidePackage, itemId)
        val updated = touch(snapshot.copy(applicationStatus = status))
        store.saveOpportunityProgress(updated)
        evaluate(guidePackage, itemId, updated)
    }

    private suspend fun loadCompatible(
        scope: SchoolAccountScope,
        guidePackage: GuidePackage,
        itemId: String
    ): OpportunityProgressSnapshot {
        requireScopeSchool(scope, guidePackage)
        val snapshot = store.loadOpportunityProgress(scope, guidePackage.packId, itemId)
            ?: throw GuideOperationException("机会进度不存在：" + itemId)
        if (snapshot.scope != scope) throw GuideOperationException("申请记录不属于当前档案")
        ensureCompatible(snapshot, guidePackage, itemId)
        return if (snapshot.personal == null) snapshot.copy(personal = guidePackage.recordFor(itemId)) else snapshot
    }

    private fun requireOpportunity(guidePackage: GuidePackage, itemId: String): DisDatapackItem.OpportunityCatalog =
        guidePackage.opportunityOrNull(itemId)
            ?: throw GuideDefinitionException("数据包不包含机会条目：" + itemId)

    private fun requireScopeSchool(scope: SchoolAccountScope, guidePackage: GuidePackage) {
        if (scope.schoolId.value != guidePackage.schoolId) {
            throw GuideOperationException("机会数据包学校与当前 scope 不一致")
        }
    }

    private fun ensureCompatible(snapshot: OpportunityProgressSnapshot, guidePackage: GuidePackage, itemId: String) {
        val compatible = snapshot.packId == guidePackage.packId &&
            snapshot.itemId == itemId &&
            snapshot.packVersion == guidePackage.version &&
            snapshot.artifactSha256 == guidePackage.artifactSha256
        if (!compatible) {
            throw GuideOperationException("机会定义已变化，拒绝把旧进度静默套用到新 artifact")
        }
    }

    private fun touch(snapshot: OpportunityProgressSnapshot): OpportunityProgressSnapshot =
        snapshot.copy(updatedAt = clock.instant(), revision = snapshot.revision + 1)
}
