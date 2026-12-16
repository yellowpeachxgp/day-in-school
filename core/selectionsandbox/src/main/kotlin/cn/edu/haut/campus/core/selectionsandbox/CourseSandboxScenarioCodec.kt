package cn.edu.haut.campus.core.selectionsandbox

import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.plan.RequirementKind
import cn.edu.haut.campus.core.selection.ClassCapacity
import cn.edu.haut.campus.core.selection.ClassSlot
import cn.edu.haut.campus.core.selection.TeachingWeeks
import cn.edu.haut.campus.core.solver.SolveCompletion
import java.math.BigDecimal
import java.time.Instant

/** course-sandbox-scenario/v1 canonical JSON 编解码；存储与备份恢复都走同一对称格式。 */
object CourseSandboxScenarioCodec {
    const val FORMAT = "course-sandbox-scenario/v1"

    fun toCanonicalText(scenario: CourseSandboxScenario): String = Json.canonical(toJson(scenario))

    fun toJson(scenario: CourseSandboxScenario): JsonValue.Obj {
        val fields = linkedMapOf<String, JsonValue>()
        fields["format"] = str(FORMAT)
        fields["id"] = str(scenario.id)
        fields["name"] = str(scenario.name)
        fields["scope"] = encodeScope(scenario.scope)
        fields["termId"] = str(scenario.termId)
        fields["createdAt"] = str(scenario.createdAt.toString())
        fields["updatedAt"] = str(scenario.updatedAt.toString())
        fields["status"] = str(scenario.status.name)
        fields["selections"] = arr(scenario.selections.map(::encodeSelection))
        fields["metrics"] = scenario.metrics?.let(::encodeMetrics) ?: JsonValue.Null
        fields["requirementCoverages"] = arr(scenario.requirementCoverages.map(::encodeCoverage))
        fields["warnings"] = arr(scenario.warnings.map(::str))
        fields["conflictCoreLabels"] = arr(scenario.conflictCoreLabels.map(::str))
        fields["relaxationHints"] = arr(scenario.relaxationHints.map(::str))
        fields["completion"] = scenario.completion?.let { str(it.name) } ?: JsonValue.Null
        fields["solutionSignature"] = scenario.solutionSignature?.let(::str) ?: JsonValue.Null
        fields["constraints"] = encodeConstraints(scenario.constraints)
        fields["sourceDraftRevision"] = num(scenario.sourceDraftRevision)
        return JsonValue.Obj(fields)
    }

    fun fromCanonicalText(text: String): CourseSandboxScenario {
        val obj = Json.parse(text).asObjOrNull ?: throw IllegalArgumentException("选课方案文档必须是 object")
        requireString(obj, "format").takeIf { it == FORMAT } ?: throw IllegalArgumentException("选课方案文档格式不受支持")
        return CourseSandboxScenario(
            id = requireString(obj, "id"),
            name = requireString(obj, "name"),
            scope = decodeScope(requireObject(obj, "scope")),
            termId = requireString(obj, "termId"),
            createdAt = Instant.parse(requireString(obj, "createdAt")),
            updatedAt = Instant.parse(requireString(obj, "updatedAt")),
            status = CourseSandboxScenarioStatus.valueOf(requireString(obj, "status")),
            selections = requireArray(obj, "selections").map { decodeSelection(requireObjValue(it, "教学班选择")) },
            metrics = obj.obj("metrics")?.asObjOrNull?.let(::decodeMetrics),
            requirementCoverages = requireArray(obj, "requirementCoverages").map { decodeCoverage(requireObjValue(it, "缺口覆盖")) },
            warnings = requireArray(obj, "warnings").mapNotNull { it.stringOrNull() },
            conflictCoreLabels = requireArray(obj, "conflictCoreLabels").mapNotNull { it.stringOrNull() },
            relaxationHints = requireArray(obj, "relaxationHints").mapNotNull { it.stringOrNull() },
            completion = obj.str("completion")?.let(SolveCompletion::valueOf),
            solutionSignature = obj.str("solutionSignature"),
            constraints = obj.obj("constraints")?.asObjOrNull?.let(::decodeConstraints) ?: SandboxConstraints(),
            sourceDraftRevision = optionalLong(obj, "sourceDraftRevision") ?: 0L
        )
    }

    private fun encodeConstraints(constraints: SandboxConstraints): JsonValue.Obj = objOf(
        "creditMinimum" to str(constraints.creditMinimum.toPlainString()),
        "creditMaximum" to str(constraints.creditMaximum.toPlainString()),
        "requiredOfferingIds" to arr(constraints.requiredOfferingIds.sorted().map(::str)),
        "mutuallyExclusiveOfferingGroups" to arr(constraints.mutuallyExclusiveOfferingGroups.map { group -> arr(group.sorted().map(::str)) }),
        "excludeFullClasses" to bool(constraints.excludeFullClasses),
        "allowUnknownCapacity" to bool(constraints.allowUnknownCapacity),
        "excludeFirstSection" to bool(constraints.excludeFirstSection),
        "commuteBufferMinutes" to num(constraints.commuteBufferMinutes.toLong()),
        "allowUnknownTravel" to bool(constraints.allowUnknownTravel),
        "maxSectionsPerDay" to num(constraints.maxSectionsPerDay.toLong()),
        "preferDegreeRequirements" to bool(constraints.preferDegreeRequirements),
        "keepFridayAfternoonFree" to bool(constraints.keepFridayAfternoonFree),
        "preferLunchBreak" to bool(constraints.preferLunchBreak),
        "maxSolutions" to num(constraints.maxSolutions.toLong())
    )

    private fun decodeConstraints(obj: JsonValue.Obj): SandboxConstraints = SandboxConstraints(
        creditMinimum = decimal(obj, "creditMinimum"),
        creditMaximum = decimal(obj, "creditMaximum"),
        requiredOfferingIds = requireArray(obj, "requiredOfferingIds").mapNotNull { it.stringOrNull() }.toSet(),
        mutuallyExclusiveOfferingGroups = requireArray(obj, "mutuallyExclusiveOfferingGroups").map { group ->
            group.asArrOrNull?.items?.mapNotNull { it.stringOrNull() }?.toSet() ?: emptySet()
        }.filter { it.isNotEmpty() },
        excludeFullClasses = obj.obj("excludeFullClasses")?.boolOrNull() ?: true,
        allowUnknownCapacity = obj.obj("allowUnknownCapacity")?.boolOrNull() ?: true,
        excludeFirstSection = obj.obj("excludeFirstSection")?.boolOrNull() ?: false,
        commuteBufferMinutes = optionalLong(obj, "commuteBufferMinutes")?.toInt() ?: 10,
        allowUnknownTravel = obj.obj("allowUnknownTravel")?.boolOrNull() ?: false,
        maxSectionsPerDay = optionalLong(obj, "maxSectionsPerDay")?.toInt() ?: 8,
        preferDegreeRequirements = obj.obj("preferDegreeRequirements")?.boolOrNull() ?: true,
        keepFridayAfternoonFree = obj.obj("keepFridayAfternoonFree")?.boolOrNull() ?: false,
        preferLunchBreak = obj.obj("preferLunchBreak")?.boolOrNull() ?: false,
        maxSolutions = optionalLong(obj, "maxSolutions")?.toInt() ?: 3
    )

    private fun encodeSelection(selection: CourseSandboxScenarioSelection): JsonValue.Obj = objOf(
        "offeringId" to str(selection.offeringId),
        "teachingClassId" to str(selection.teachingClassId),
        "courseName" to str(selection.courseName),
        "credits" to str(selection.credits.toPlainString()),
        "slots" to arr(selection.slots.map(::encodeSlot)),
        "capacity" to encodeCapacity(selection.capacity),
        "requirementGaps" to arr(selection.requirementGaps.map(::encodeGap))
    )

    private fun decodeSelection(obj: JsonValue.Obj): CourseSandboxScenarioSelection = CourseSandboxScenarioSelection(
        offeringId = requireString(obj, "offeringId"),
        teachingClassId = requireString(obj, "teachingClassId"),
        courseName = requireString(obj, "courseName"),
        credits = decimal(obj, "credits"),
        slots = requireArray(obj, "slots").map { decodeSlot(requireObjValue(it, "上课时段")) },
        capacity = obj.obj("capacity")?.asObjOrNull?.let(::decodeCapacity) ?: ClassCapacity.Unknown,
        requirementGaps = requireArray(obj, "requirementGaps").map { decodeGap(requireObjValue(it, "要求缺口")) }
    )

    private fun encodeSlot(slot: ClassSlot): JsonValue.Obj = objOf(
        "weekday" to num(slot.weekday.toLong()),
        "startSection" to num(slot.startSection.toLong()),
        "endSection" to num(slot.endSection.toLong()),
        "weeks" to arr(slot.weeks.weeks.sorted().map { num(it.toLong()) }),
        "location" to (slot.location?.let(::str) ?: JsonValue.Null)
    )

    private fun decodeSlot(obj: JsonValue.Obj): ClassSlot = ClassSlot(
        weekday = requireLong(obj, "weekday").toInt(),
        startSection = requireLong(obj, "startSection").toInt(),
        endSection = requireLong(obj, "endSection").toInt(),
        weeks = TeachingWeeks.of(requireArray(obj, "weeks").mapNotNull { it.intOrNull() }),
        location = obj.str("location")
    )

    private fun encodeCapacity(capacity: ClassCapacity): JsonValue.Obj = when (capacity) {
        ClassCapacity.Unknown -> objOf("type" to str("UNKNOWN"))
        is ClassCapacity.Known -> objOf(
            "type" to str("KNOWN"),
            "total" to num(capacity.total.toLong()),
            "selected" to num(capacity.selected.toLong())
        )
    }

    private fun decodeCapacity(obj: JsonValue.Obj): ClassCapacity = when (requireString(obj, "type")) {
        "KNOWN" -> ClassCapacity.Known(requireLong(obj, "total").toInt(), requireLong(obj, "selected").toInt())
        "UNKNOWN" -> ClassCapacity.Unknown
        else -> throw IllegalArgumentException("教学班容量类型不受支持")
    }

    private fun encodeGap(gap: RequirementGapMatch): JsonValue.Obj = objOf(
        "groupId" to str(gap.groupId),
        "groupTitle" to str(gap.groupTitle),
        "kind" to str(gap.kind.name),
        "missingCredits" to str(gap.missingCredits.toPlainString()),
        "pendingCourseName" to str(gap.pendingCourseName),
        "matchedByCode" to bool(gap.matchedByCode)
    )

    private fun decodeGap(obj: JsonValue.Obj): RequirementGapMatch = RequirementGapMatch(
        groupId = requireString(obj, "groupId"),
        groupTitle = requireString(obj, "groupTitle"),
        kind = RequirementKind.valueOf(requireString(obj, "kind")),
        missingCredits = decimal(obj, "missingCredits"),
        pendingCourseName = requireString(obj, "pendingCourseName"),
        matchedByCode = obj.obj("matchedByCode")?.boolOrNull() == true
    )

    private fun encodeCoverage(coverage: SelectionRequirementCoverage): JsonValue.Obj = objOf(
        "offeringId" to str(coverage.offeringId),
        "teachingClassId" to str(coverage.teachingClassId),
        "courseName" to str(coverage.courseName),
        "groupId" to str(coverage.groupId),
        "groupTitle" to str(coverage.groupTitle),
        "kind" to str(coverage.kind.name),
        "estimatedCredits" to str(coverage.estimatedCredits.toPlainString()),
        "matchedByCode" to bool(coverage.matchedByCode)
    )

    private fun decodeCoverage(obj: JsonValue.Obj): SelectionRequirementCoverage = SelectionRequirementCoverage(
        offeringId = requireString(obj, "offeringId"),
        teachingClassId = requireString(obj, "teachingClassId"),
        courseName = requireString(obj, "courseName"),
        groupId = requireString(obj, "groupId"),
        groupTitle = requireString(obj, "groupTitle"),
        kind = RequirementKind.valueOf(requireString(obj, "kind")),
        estimatedCredits = decimal(obj, "estimatedCredits"),
        matchedByCode = obj.obj("matchedByCode")?.boolOrNull() == true
    )

    private fun encodeMetrics(metrics: ScenarioMetrics): JsonValue.Obj = objOf(
        "totalCredits" to str(metrics.totalCredits.toPlainString()),
        "early8Count" to num(metrics.early8Count.toLong()),
        "gapMinutes" to num(metrics.gapMinutes),
        "travelMinutes" to num(metrics.travelMinutes),
        "unknownTravelPairs" to num(metrics.unknownTravelPairs.toLong()),
        "maxDailySections" to num(metrics.maxDailySections.toLong()),
        "overloadedDayCount" to num(metrics.overloadedDayCount.toLong()),
        "unknownCapacityClassCount" to num(metrics.unknownCapacityClassCount.toLong()),
        "unknownWeeksClassCount" to num(metrics.unknownWeeksClassCount.toLong()),
        "coveredRequirementCount" to num(metrics.coveredRequirementCount.toLong()),
        "estimatedCoveredCredits" to str(metrics.estimatedCoveredCredits.toPlainString()),
        "unknownCreditsClassCount" to num(metrics.unknownCreditsClassCount.toLong())
    )

    private fun decodeMetrics(obj: JsonValue.Obj): ScenarioMetrics = ScenarioMetrics(
        totalCredits = decimal(obj, "totalCredits"),
        early8Count = requireLong(obj, "early8Count").toInt(),
        gapMinutes = requireLong(obj, "gapMinutes"),
        travelMinutes = requireLong(obj, "travelMinutes"),
        unknownTravelPairs = requireLong(obj, "unknownTravelPairs").toInt(),
        maxDailySections = requireLong(obj, "maxDailySections").toInt(),
        overloadedDayCount = requireLong(obj, "overloadedDayCount").toInt(),
        unknownCapacityClassCount = requireLong(obj, "unknownCapacityClassCount").toInt(),
        unknownWeeksClassCount = requireLong(obj, "unknownWeeksClassCount").toInt(),
        coveredRequirementCount = requireLong(obj, "coveredRequirementCount").toInt(),
        estimatedCoveredCredits = decimal(obj, "estimatedCoveredCredits"),
        unknownCreditsClassCount = optionalLong(obj, "unknownCreditsClassCount")?.toInt() ?: 0
    )

    private fun encodeScope(scope: SchoolAccountScope): JsonValue.Obj {
        val fields = linkedMapOf<String, JsonValue>()
        fields["schoolId"] = str(scope.schoolId.value)
        fields["accountId"] = str(scope.accountId.value)
        fields["profileId"] = str(scope.profileId.value)
        fields["campusId"] = scope.campusId?.let { str(it.value) } ?: JsonValue.Null
        return JsonValue.Obj(fields)
    }

    private fun decodeScope(obj: JsonValue.Obj): SchoolAccountScope = SchoolAccountScope(
        schoolId = SchoolId(requireString(obj, "schoolId")),
        accountId = AccountId(requireString(obj, "accountId")),
        profileId = ProfileId(requireString(obj, "profileId")),
        campusId = obj.str("campusId")?.let(::CampusId)
    )

    private fun objOf(vararg entries: Pair<String, JsonValue>): JsonValue.Obj =
        JsonValue.Obj(linkedMapOf(*entries))

    private fun arr(items: List<JsonValue>): JsonValue.Arr = JsonValue.Arr(items)
    private fun str(value: String): JsonValue.Str = JsonValue.Str(value)
    private fun bool(value: Boolean): JsonValue.Bool = JsonValue.Bool(value)
    private fun num(value: Long): JsonValue.Num = JsonValue.Num(value.toString())

    private fun requireObject(obj: JsonValue.Obj, key: String): JsonValue.Obj =
        obj.obj(key)?.asObjOrNull ?: throw IllegalArgumentException("文档缺少 object 字段 " + key)

    private fun requireObjValue(value: JsonValue, label: String): JsonValue.Obj =
        value.asObjOrNull ?: throw IllegalArgumentException(label + "必须是 object")

    private fun requireArray(obj: JsonValue.Obj, key: String): List<JsonValue> =
        obj.arr(key) ?: throw IllegalArgumentException("文档缺少数组字段 " + key)

    private fun requireString(obj: JsonValue.Obj, key: String): String =
        obj.str(key) ?: throw IllegalArgumentException("文档缺少字符串字段 " + key)

    private fun requireLong(obj: JsonValue.Obj, key: String): Long =
        (obj.obj(key) as? JsonValue.Num)?.literal?.toLongOrNull()
            ?: throw IllegalArgumentException("文档缺少数字字段 " + key)

    private fun optionalLong(obj: JsonValue.Obj, key: String): Long? =
        (obj.obj(key) as? JsonValue.Num)?.literal?.toLongOrNull()

    private fun decimal(obj: JsonValue.Obj, key: String): BigDecimal = BigDecimal(requireString(obj, key))
}
