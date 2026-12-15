package cn.edu.haut.campus.feature.selectionsandbox

import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.vault.EntityWriter

/** 本地候选与方案、草稿使用同一账号 Vault，按学期独立存放。 */
internal class VaultSandboxCandidates(
    private val scope: SchoolAccountScope,
    private val documents: VersionedSelectionScenarioDocumentStore,
    private val writer: EntityWriter,
    private val now: () -> java.time.Instant = java.time.Instant::now
) {
    suspend fun read(termId: String): String {
        val id = documentId(termId)
        val document = documents.readDocument(id) ?: return ""
        if ((document.obj("deleted") as? JsonValue.Bool)?.value == true) return ""
        require(document.str("format") == FORMAT && document.requiredString("id") == id) { "本地候选类型不匹配" }
        require(decodeScope(document.requiredField("scope")) == scope) { "本地候选账号不匹配" }
        return document.requiredString("text")
    }

    suspend fun updatedAt(termId: String): java.time.Instant? =
        documents.readDocument(documentId(termId))?.nullableLong("savedAt")?.let(java.time.Instant::ofEpochMilli)

    suspend fun save(termId: String, text: String) {
        if (read(termId) == text) return
        val id = documentId(termId)
        writer.write(
            ref = EntityRef(EntityType.SELECTION_SCENARIO, id, scope),
            actor = Actor.USER,
            actorDetail = "selection-candidates-save"
        ) {
            val revision = Math.addExact(documents.readDocument(id)?.nullableLong("revision") ?: 0L, 1L)
            documents.writeDocument(
                id,
                jsonObjectOf(
                    "format" to JsonValue.Str(FORMAT),
                    "id" to JsonValue.Str(id),
                    "scope" to encodeScope(scope),
                    "revision" to JsonValue.Num(revision.toString()),
                    "savedAt" to JsonValue.Num(now().toEpochMilli().toString()),
                    "text" to JsonValue.Str(text)
                )
            )
        }
    }

    private fun documentId(termId: String): String = "local-candidates:$termId"

    private companion object {
        const val FORMAT = "course-sandbox-local-candidates/v1"
    }
}
