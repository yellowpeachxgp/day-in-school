package cn.edu.haut.campus.core.packages.datapack.catalog

import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.packages.PackageException
import cn.edu.haut.campus.core.packages.datapack.DIS_DATAPACK_FORMAT
import cn.edu.haut.campus.core.packages.datapack.DIS_DATAPACK_VERIFICATION_LEVELS
import cn.edu.haut.campus.core.packages.datapack.DataPackSource
import cn.edu.haut.campus.core.packages.datapack.DisDatapackKind
import cn.edu.haut.campus.core.packages.datapack.DisDatapackSignature
import cn.edu.haut.campus.core.packages.datapack.Rfc8785Json
import cn.edu.haut.campus.core.packages.manifest.PackageVersion
import java.net.URLEncoder
import java.time.LocalDate

data class DataPackCatalogGet(val pathAndQuery: String, val accept: String, val maxBytes: Int)

class DataPackCatalogResponse(
    val status: Int,
    val headers: Map<String, String>,
    val bytes: ByteArray
) {
    fun header(name: String): String? = headers.entries.filter { it.key.equals(name, ignoreCase = true) }
        .singleOrNull()?.value
}

fun interface DataPackCatalogTransport {
    suspend fun get(request: DataPackCatalogGet): DataPackCatalogResponse
}

/** CT-06 的声明式数据包客户端。路由只从已验证坐标构造，响应路径及来源地址始终不会被跟随。 */
class DataPackCatalogClient(
    val school: SchoolId,
    private val transport: DataPackCatalogTransport
) {
    init {
        if (!schoolIdPattern.matches(school.value)) throw CatalogException(CatalogFailure.ACCESS_DENIED)
    }

    suspend fun list(cursor: String? = null): DataPackCatalogPage {
        val continuation = cursor?.let {
            if (it.isBlank() || it.length > 4096) invalidCatalog()
            "&cursor=" + URLEncoder.encode(it, "UTF-8")
        }.orEmpty()
        val response = jsonGet(
            "$ROOT?school_id=" + school.value + "&artifact_format=dis-datapack%2Fv1&limit=$PAGE_LIMIT" + continuation,
            "CONTENT_PACKS_LISTED"
        )
        val entries = (response.obj("data") as? JsonValue.Arr)?.items ?: invalidCatalog()
        if (entries.size > PAGE_LIMIT) invalidCatalog()
        val summaries = entries.map { item ->
            val obj = item as? JsonValue.Obj ?: invalidCatalog()
            val packId = identity(obj)
            DataPackCatalogSummary(packId, obj.kind(), obj.text("title", 120), obj.version("latest_version"), obj.date("review_by"))
        }
        if (summaries.map { it.packId }.distinct().size != summaries.size) invalidCatalog()
        val meta = response.obj("meta") as? JsonValue.Obj ?: invalidCatalog()
        val next = when (val value = meta.obj("next_cursor")) {
            JsonValue.Null -> null
            is JsonValue.Str -> value.value.takeIf { it.isNotBlank() && it.length <= 4096 && it != cursor }
                ?: invalidCatalog()
            else -> invalidCatalog()
        }
        return DataPackCatalogPage(summaries, next)
    }

    suspend fun detail(packId: String, version: PackageVersion): DataPackCatalogVersion {
        requirePackScope(school, packId)
        val path = versionPath(packId, version)
        val envelope = jsonGet(path, "CONTENT_PACK_VERSION_OK")
        val obj = envelope.obj("data") as? JsonValue.Obj ?: invalidCatalog()
        if (identity(obj) != packId || obj.version("version") != version ||
            obj.str("download_path") != "$path/download" ||
            obj.obj("min_host_api") != JsonValue.Null || obj.obj("min_app_version_code") != JsonValue.Null
        ) invalidCatalog()
        val size = (obj.obj("artifact_size_bytes") as? JsonValue.Num)?.literal?.toIntOrNull()
            ?.takeIf { it in 1..MAX_CATALOG_ARTIFACT_BYTES } ?: invalidCatalog()
        val signature = try {
            DisDatapackSignature.parseDetached(obj.obj("signature"))
        } catch (_: PackageException) {
            invalidCatalog()
        }
        val sources = obj.nonEmptyArray("sources").map { entry ->
            val source = entry as? JsonValue.Obj ?: invalidCatalog()
            DataPackSource(source.text("url", 2048), source.text("title", 200), source.date("retrieved_at").toString())
        }
        val maintainers = obj.nonEmptyArray("maintainers").map {
            it.stringOrNull()?.takeIf { name -> name.length in 2..120 && name.isNotBlank() } ?: invalidCatalog()
        }
        val level = obj.text("verification_level", 32).takeIf { it in DIS_DATAPACK_VERIFICATION_LEVELS }
            ?: invalidCatalog()
        return DataPackCatalogVersion(
            school = school,
            packId = packId,
            kind = obj.kind(),
            version = version,
            retired = when (obj.str("lifecycle_status")) {
                "PUBLISHED" -> false
                "RETIRED" -> true
                else -> invalidCatalog()
            },
            artifactSha256 = obj.text("artifact_sha256", 64).takeIf(catalogDigestPattern::matches)
                ?: invalidCatalog(),
            artifactSizeBytes = size,
            signature = signature,
            verifiedAt = obj.date("verified_at"),
            reviewBy = obj.date("review_by"),
            verificationLevel = VerificationLevel.valueOf(level),
            sources = sources,
            maintainers = maintainers
        )
    }

    suspend fun download(version: DataPackCatalogVersion): ByteArray {
        requirePackScope(school, version.packId)
        if (version.school != school) throw CatalogException(CatalogFailure.ACCESS_DENIED)
        if (version.retired) throw CatalogException(CatalogFailure.RETIRED)
        if (version.artifactSizeBytes !in 1..MAX_CATALOG_ARTIFACT_BYTES) invalidCatalog()
        val response = transport.get(
            DataPackCatalogGet(versionPath(version.packId, version.version) + "/download", BINARY, version.artifactSizeBytes)
        )
        requireOk(response, isDownload = true)
        if (response.mediaType() != BINARY || response.bytes.size != version.artifactSizeBytes ||
            response.header("X-Content-Pack-Artifact-Sha256") != version.artifactSha256 ||
            response.header("X-Content-Pack-Format") != DIS_DATAPACK_FORMAT ||
            response.header("X-Content-Pack-Version") != version.version.value
        ) throw CatalogException(CatalogFailure.INVALID_ARTIFACT)
        return response.bytes
    }

    private fun identity(obj: JsonValue.Obj): String {
        if (obj.str("school_id") != school.value || obj.str("artifact_format") != DIS_DATAPACK_FORMAT) invalidCatalog()
        return obj.text("pack_id", 128).also { requirePackScope(school, it) }
    }

    private suspend fun jsonGet(path: String, expectedCode: String): JsonValue.Obj {
        val response = transport.get(DataPackCatalogGet(path, JSON, MAX_CATALOG_JSON_BYTES))
        requireOk(response)
        if (response.mediaType() != JSON) invalidCatalog()
        val envelope = parseEnvelope(response.bytes)
        if (envelope.obj("ok") != JsonValue.Bool(true) || envelope.str("code") != expectedCode) invalidCatalog()
        return envelope
    }

    private fun requireOk(response: DataPackCatalogResponse, isDownload: Boolean = false) {
        if (response.status == 200) return
        val failure = when (response.status) {
            401 -> CatalogFailure.AUTH_REQUIRED
            403 -> CatalogFailure.ACCESS_DENIED
            404 -> if (isLegacyRouteNotFound(response)) CatalogFailure.UNSUPPORTED else CatalogFailure.NOT_FOUND
            410 -> {
                val error = if (isDownload && response.mediaType() == JSON) parseEnvelope(response.bytes) else invalidCatalog()
                if (error.obj("ok") != JsonValue.Bool(false) ||
                    error.str("code") != "CONTENT_PACK_VERSION_RETIRED"
                ) invalidCatalog()
                CatalogFailure.RETIRED
            }
            501 -> CatalogFailure.UNSUPPORTED
            429, in 500..599 -> CatalogFailure.UNAVAILABLE
            else -> CatalogFailure.INVALID_RESPONSE
        }
        throw CatalogException(failure)
    }

    /**
     * UCR-003：仅将旧版 Cloud 缺路由（JSON 404 + code="NOT_FOUND" + message="Route not found: ..."）
     * 判为 UNSUPPORTED；空体 404、非 JSON 404 或单包缺版本的业务级 404 保持 NOT_FOUND。
     */
    private fun isLegacyRouteNotFound(response: DataPackCatalogResponse): Boolean {
        if (response.bytes.size !in 1..MAX_CATALOG_JSON_BYTES) return false
        val mediaType = response.mediaType()
        if (mediaType != null && mediaType != JSON) return false
        val root = try {
            Json.parse(Rfc8785Json.strictUtf8Decode(response.bytes), MAX_CATALOG_JSON_BYTES) as? JsonValue.Obj
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: PackageException) {
            null
        } ?: return false
        val detail = root.obj("error")?.asObjOrNull
        val code = detail?.str("code") ?: root.str("code")
        val message = detail?.str("message") ?: root.str("message")
        return code == "NOT_FOUND" && message?.startsWith(LEGACY_ROUTE_NOT_FOUND_PREFIX) == true
    }

    private fun versionPath(packId: String, version: PackageVersion): String = "$ROOT/$packId/versions/" + version.value

    private fun DataPackCatalogResponse.mediaType(): String? =
        header("Content-Type")?.substringBefore(';')?.trim()?.lowercase(java.util.Locale.ROOT)

    private fun parseEnvelope(bytes: ByteArray): JsonValue.Obj {
        if (bytes.size !in 1..MAX_CATALOG_JSON_BYTES) invalidCatalog()
        return try {
            Json.parse(Rfc8785Json.strictUtf8Decode(bytes), MAX_CATALOG_JSON_BYTES) as? JsonValue.Obj ?: invalidCatalog()
        } catch (_: IllegalArgumentException) {
            invalidCatalog()
        } catch (_: PackageException) {
            invalidCatalog()
        }
    }

    private fun JsonValue.Obj.text(key: String, max: Int): String =
        str(key)?.takeIf { it.length in 1..max && it.isNotBlank() } ?: invalidCatalog()

    private fun JsonValue.Obj.nonEmptyArray(key: String): List<JsonValue> =
        arr(key)?.takeIf { it.isNotEmpty() } ?: invalidCatalog()

    private fun JsonValue.Obj.kind(): DisDatapackKind =
        DisDatapackKind.fromWireId(text("kind", 40)) ?: invalidCatalog()

    private fun JsonValue.Obj.version(key: String): PackageVersion =
        PackageVersion.parseOrNull(text(key, 64)) ?: invalidCatalog()

    private fun JsonValue.Obj.date(key: String): LocalDate {
        val value = text(key, 10)
        val parsed = runCatching { LocalDate.parse(value) }.getOrNull()
        return parsed?.takeIf { it.toString() == value } ?: invalidCatalog()
    }

    private companion object {
        const val ROOT = "/api/v1/content-packs"
        const val JSON = "application/json"
        const val BINARY = "application/octet-stream"
        const val PAGE_LIMIT = 20
        const val LEGACY_ROUTE_NOT_FOUND_PREFIX = "Route not found:"
    }
}
