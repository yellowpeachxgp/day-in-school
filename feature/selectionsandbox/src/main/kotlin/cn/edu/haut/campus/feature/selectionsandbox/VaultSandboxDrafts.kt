package cn.edu.haut.campus.feature.selectionsandbox

import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.selection.SelectionDraft
import cn.edu.haut.campus.core.selection.SelectionScope
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxScenario
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxScenarioCodec
import cn.edu.haut.campus.core.vault.EntityWriter

/** 使用已有账号 Vault 文档信封保存导出的草稿，按完整 scope 和学期读取。 */
internal class VaultSandboxDrafts(
    private val scope: SchoolAccountScope,
    private val documents: VersionedSelectionScenarioDocumentStore,
    private val writer: EntityWriter
) {
    suspend fun load(termId: String): SelectionDraft {
        val draftScope = SelectionScope(scope.schoolId, scope.accountId, termId)
        val id = documentId(termId)
        val document = documents.readDocument(id) ?: return SelectionDraft.empty(draftScope)
        if ((document.obj("deleted") as? JsonValue.Bool)?.value == true) return SelectionDraft.empty(draftScope)
        require(document.str("format") == FORMAT && document.requiredString("id") == id) { "本地草稿类型不匹配" }
        require(decodeScope(document.requiredField("scope")) == scope) { "本地草稿账号不匹配" }
        val scenario = CourseSandboxScenarioCodec.fromCanonicalText(Json.canonical(document.requiredObject("scenario")))
        require(scenario.scope == scope && scenario.termId == termId) { "本地草稿学期或身份不匹配" }
        val revision = requireNotNull(document.nullableLong("revision")) { "本地草稿缺少版本" }
        return scenario.exportDraft(revision)
    }

    suspend fun export(scenario: CourseSandboxScenario): SelectionDraft {
        require(scenario.scope == scope) { "不能将其他账号的方案写入本地草稿" }
        val id = documentId(scenario.termId)
        return writer.write(
            ref = EntityRef(EntityType.SELECTION_SCENARIO, id, scope),
            actor = Actor.USER,
            actorDetail = "selection-draft-export"
        ) {
            val revision = Math.addExact(documents.readDocument(id)?.nullableLong("revision") ?: 0L, 1L)
            val draft = scenario.exportDraft(revision)
            documents.writeDocument(
                id,
                jsonObjectOf(
                    "format" to JsonValue.Str(FORMAT),
                    "id" to JsonValue.Str(id),
                    "scope" to encodeScope(scope),
                    "revision" to JsonValue.Num(revision.toString()),
                    "scenario" to CourseSandboxScenarioCodec.toJson(scenario)
                )
            )
            draft
        }
    }

    private fun documentId(termId: String): String = "exported-draft:" + termId

    private companion object {
        const val FORMAT = "course-sandbox-exported-draft/v1"
    }
}
