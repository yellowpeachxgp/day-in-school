package cn.edu.haut.campus.core.vault

import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue

/** 知识归档既有版本的结构解码，资料查看与完整知识库解码共同使用。 */
object KnowledgeArchiveCodec {
    const val DOCUMENT_FORMAT = "versioned-knowledge-document/v1"
    const val MATERIAL_FORMAT = "course-material/v1"
    const val EXTRACTION_FORMAT = "knowledge-extraction/v1"
    const val MATERIAL_MIME = "application/vnd.dis.course-material+json"
    const val EXTRACTION_MIME = "application/vnd.dis.knowledge-extraction+json"

    data class Envelope(
        val ownerId: String,
        val writeAtEpochMs: Long,
        val writeNonce: String,
        val document: JsonValue.Obj,
    )

    data class MaterialHeader(
        val id: String,
        val scope: SchoolAccountScope,
        val courseId: String,
        val courseName: String,
        val courseCode: String?,
        val termId: String?,
        val teachingWeek: Int,
        val title: String,
        val note: String?,
        val fileName: String,
        val extractionBlobId: String?,
    ) {
        init {
            require(title.isNotBlank() && title.length <= 256 && title.none { it.isISOControl() }) { "资料标题非法" }
            require(note == null || note.length <= 8 * 1024) { "资料备注过长" }
            require(fileName.isNotBlank() && fileName.length <= 256 && fileName.none { it.isISOControl() }) { "文件名非法" }
            require(courseName.isNotBlank() && courseName.length <= 256 && courseName.none { it.isISOControl() }) {
                "课程名称非法"
            }
            require(teachingWeek in 1..60) { "教学周必须在 1..60" }
            require(extractionBlobId == null || extractionBlobId.startsWith("blob-")) { "抽取 blobId 非法" }
        }
    }

    data class Extraction(val plainText: String, val lines: List<JsonValue>)
    data class TextLine(val lineIndex: Int, val pageIndex: Int, val text: String) {
        init {
            require(lineIndex >= 0 && pageIndex >= 0) { "文本行/页索引不能为负" }
            require(text.length <= 16 * 1024) { "单行抽取文本过长" }
        }
    }

    fun decodeEnvelope(text: String): Envelope {
        val obj = Json.parse(text).asObjOrNull ?: throw IllegalArgumentException("版本化知识文档必须是 object")
        require(obj.string("format") == DOCUMENT_FORMAT) { "版本化知识文档格式不受支持" }
        return Envelope(
            ownerId = obj.string("ownerId"),
            writeAtEpochMs = (obj.fields["writeAtEpochMs"] as? JsonValue.Num)?.literal?.toLongOrNull()
                ?: throw IllegalArgumentException("知识归档写入时间非法"),
            writeNonce = obj.string("writeNonce"),
            document = obj.objectField("document"),
        )
    }

    fun decodeMaterialHeader(obj: JsonValue.Obj): MaterialHeader? {
        require(obj.string("format") == MATERIAL_FORMAT) { "课程资料快照格式不受支持" }
        if (obj.fields["deleted"]?.boolOrNull() == true) return null
        val course = obj.objectField("course")
        return MaterialHeader(
            id = obj.string("id"),
            scope = decodeScope(obj.objectField("scope")),
            courseId = course.string("courseId"),
            courseName = course.string("courseName"),
            courseCode = course.fields["courseCode"]?.stringOrNull(),
            termId = course.fields["termId"]?.stringOrNull(),
            teachingWeek = course.integer("teachingWeek"),
            title = obj.string("title"),
            note = obj.fields["note"]?.stringOrNull(),
            fileName = obj.string("fileName"),
            extractionBlobId = obj.fields["extraction"]?.asObjOrNull?.string("blobId"),
        )
    }

    fun decodeScope(obj: JsonValue.Obj): SchoolAccountScope = SchoolAccountScope(
        schoolId = SchoolId(obj.string("schoolId")),
        accountId = AccountId(obj.string("accountId")),
        profileId = ProfileId(obj.string("profileId")),
        campusId = obj.fields["campusId"]?.stringOrNull()?.let(::CampusId),
    )

    fun decodeExtraction(text: String): Extraction {
        val obj = Json.parse(text).asObjOrNull ?: throw IllegalArgumentException("抽取 payload 必须是 object")
        require(obj.string("format") == EXTRACTION_FORMAT) { "抽取 payload 格式不受支持" }
        val lines = obj.fields["lines"]?.asArrOrNull?.items
            ?: throw IllegalArgumentException("抽取正文行必须是数组")
        return Extraction(obj.string("plainText"), lines)
    }

    fun decodeTextLine(value: JsonValue): TextLine {
        val obj = value.asObjOrNull ?: throw IllegalArgumentException("抽取行必须是 object")
        return TextLine(obj.integer("lineIndex"), obj.integer("pageIndex"), obj.string("text"))
    }

    private fun JsonValue.Obj.string(key: String): String =
        fields[key]?.stringOrNull() ?: throw IllegalArgumentException("知识归档字段须为字符串 " + key)

    private fun JsonValue.Obj.integer(key: String): Int =
        fields[key]?.intOrNull() ?: throw IllegalArgumentException("知识归档字段须为整数 " + key)

    private fun JsonValue.Obj.objectField(key: String): JsonValue.Obj =
        fields[key]?.asObjOrNull ?: throw IllegalArgumentException("知识归档字段须为对象 " + key)
}
