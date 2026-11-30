package cn.edu.haut.campus.core.community

import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption
import java.nio.file.FileVisitResult
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.ConcurrentHashMap
import java.util.stream.Collectors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 当前云身份在缓存键中的最小事实。原始 cloudUserId 只参与进程内哈希键材料，不写入缓存文件。 */
data class CommunityCacheIdentity(
    val cloudUserId: String,
    val identityGeneration: Long,
) {
    init {
        require(cloudUserId.isNotBlank() && cloudUserId.length <= 256) { "cloudUserId 不能为空且不能超过 256 字符" }
        require(identityGeneration >= 0L) { "identityGeneration 不能为负" }
    }

    internal fun keyMaterial(): JsonValue.Obj = JsonValue.Obj(
        linkedMapOf(
            "cloud_user_id" to JsonValue.Str(cloudUserId),
            "identity_generation" to JsonValue.Num(identityGeneration.toString()),
        ),
    )
}

/** 读响应缓存键。绝不包含 Authorization、refresh token、cookie 或设备秘密。 */
data class CommunityCacheKey(
    val cloudIdentity: CommunityCacheIdentity,
    val apiBaseUrl: String,
    val operationId: String,
    val resolvedPath: String,
    val queryParams: Map<String, List<String>> = emptyMap(),
    val body: JsonValue.Obj? = null,
) {
    init {
        require(apiBaseUrl.isNotBlank()) { "apiBaseUrl 不能为空" }
        require(operationId.isNotBlank()) { "operationId 不能为空" }
        require(resolvedPath.startsWith("/api/v1/")) { "缓存路径必须是 /api/v1 相对路径" }
    }

    val storageId: String
        get() = Digests.sha256Hex(Json.canonical(keyMaterial()))

    internal fun keyMaterial(): JsonValue.Obj {
        val queryFields = linkedMapOf<String, JsonValue>()
        queryParams.toSortedMap().forEach { (name, values) ->
            queryFields[name] = JsonValue.Arr(values.map { JsonValue.Str(it) })
        }
        return JsonValue.Obj(
            linkedMapOf(
                "cloud_identity" to cloudIdentity.keyMaterial(),
                "api_base_url" to JsonValue.Str(apiBaseUrl),
                "operation_id" to JsonValue.Str(operationId),
                "path" to JsonValue.Str(resolvedPath),
                "query" to JsonValue.Obj(queryFields),
                "body" to (body ?: JsonValue.Null),
            ),
        )
    }
}

data class CommunityCachedEnvelope(
    val envelope: CommunityEnvelope,
    val cachedAtEpochMillis: Long,
)

interface CommunityCacheStore {
    suspend fun read(key: CommunityCacheKey): CommunityCachedEnvelope?
    suspend fun write(key: CommunityCacheKey, envelope: CommunityEnvelope, cachedAtEpochMillis: Long)

    /** 单调递增的失效代际；客户端必须在网络请求发出前捕获，并在写缓存前用 writeIfCurrent 复核。 */
    suspend fun invalidationGeneration(): Long

    /** 只有捕获代际仍当前时才写入；返回 false 表示在途响应已被 mutation/403/404/wipe 失效。 */
    suspend fun writeIfCurrent(
        key: CommunityCacheKey,
        envelope: CommunityEnvelope,
        cachedAtEpochMillis: Long,
        expectedInvalidationGeneration: Long,
    ): Boolean

    suspend fun invalidateAll()
    suspend fun wipe()
    suspend fun countEntries(): Int
}

object CommunityCacheDirectories {
    /** 路径只包含 profileId 的 SHA-256 摘要，不把学号、学校或用户命名写入文件名。 */
    fun rootForProfile(filesDir: File, profileId: String): File {
        require(profileId.isNotBlank()) { "账号 Profile 标识不能为空" }
        return File(filesDir, "community-cache/account_" + Digests.sha256Hex(profileId))
    }
}

/**
 * Room v17 尚未按 D14 顺序可用前的 Profile 隔离文件缓存。
 * 原子写入、损坏 fail-closed、条数/字节上限与彻底擦除都在本类内完成。
 */
class FileCommunityCacheStore internal constructor(
    private val rootDir: Path,
    private val maxEntries: Int,
    private val maxBytes: Long,
    private val maxEntryBytes: Int,
    private val deleteTreeImpl: (Path) -> Unit,
    private val deleteResponseFileImpl: (Path) -> Unit = { Files.deleteIfExists(it) },
) : CommunityCacheStore {
    constructor(
        rootDir: Path,
        maxEntries: Int = 128,
        maxBytes: Long = 2L * 1024L * 1024L,
        maxEntryBytes: Int = 512 * 1024,
    ) : this(
        rootDir = rootDir,
        maxEntries = maxEntries,
        maxBytes = maxBytes,
        maxEntryBytes = maxEntryBytes,
        deleteTreeImpl = ::deleteTreeRecursively,
    )
    private val responsesDir: Path = rootDir.resolve("responses")
    private val invalidationTombstone: Path = rootDir.resolve(".invalidation-poisoned")
    private val rootKey = rootDir.toAbsolutePath().normalize().toString()
    private val lock = ROOT_LOCKS.computeIfAbsent(rootKey) { Any() }
    private val instanceWipeGeneration = WIPE_GENERATIONS[rootKey] ?: 0L
    private var diskPrepared = false

    init {
        require(maxEntries > 0) { "maxEntries 必须为正数" }
        require(maxBytes > 0L) { "maxBytes 必须为正数" }
        require(maxEntryBytes > 0) { "maxEntryBytes 必须为正数" }
    }

    constructor(rootDir: File) : this(rootDir.toPath())

    override suspend fun read(key: CommunityCacheKey): CommunityCachedEnvelope? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (!prepareAccessLocked()) return@synchronized null
            val file = responsesDir.resolve(key.storageId + ".json")
            if (!Files.isRegularFile(file)) return@synchronized null
            val snapshot = cleanResponseFileLocked(file) ?: return@synchronized null
            val decoded = decodeEntry(snapshot, key)
            if (decoded == null) {
                deleteResponseLocked(file)
            }
            decoded
        }
    }

    override suspend fun write(key: CommunityCacheKey, envelope: CommunityEnvelope, cachedAtEpochMillis: Long) =
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                if (prepareAccessLocked()) {
                    writeEntryLocked(key, envelope, cachedAtEpochMillis)
                }
                Unit
            }
        }

    override suspend fun invalidationGeneration(): Long = synchronized(lock) {
        INVALIDATION_GENERATIONS[rootKey] ?: 0L
    }

    override suspend fun writeIfCurrent(
        key: CommunityCacheKey,
        envelope: CommunityEnvelope,
        cachedAtEpochMillis: Long,
        expectedInvalidationGeneration: Long,
    ): Boolean = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if ((INVALIDATION_GENERATIONS[rootKey] ?: 0L) != expectedInvalidationGeneration) {
                false
            } else if (!prepareAccessLocked()) {
                false
            } else {
                writeEntryLocked(key, envelope, cachedAtEpochMillis)
            }
        }
    }

    private fun writeEntryLocked(
        key: CommunityCacheKey,
        envelope: CommunityEnvelope,
        cachedAtEpochMillis: Long,
    ): Boolean {
        val snapshot = projectOfflineGroupSnapshot(key.operationId, key.resolvedPath, envelope.data, envelope.meta.str("next_cursor"))
            ?: return false
        val entry = encodeEntry(key.operationId, key.resolvedPath, key.storageId, snapshot, cachedAtEpochMillis)
        Files.createDirectories(responsesDir)
        replaceResponseLocked(responsesDir.resolve(key.storageId + ".json"), entry)
        pruneOverflow()
        return true
    }

    private fun replaceResponseLocked(target: Path, entry: JsonValue.Obj) {
        val bytes = Json.canonical(entry).toByteArray(Charsets.UTF_8)
        if (bytes.size > maxEntryBytes) {
            throw IOException("community cache entry exceeds " + maxEntryBytes + " bytes")
        }
        val temporary = Files.createTempFile(responsesDir, "write-", ".tmp")
        try {
            Files.write(temporary, bytes)
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            runCatching { Files.deleteIfExists(temporary) }
        }
    }

    private fun prepareAccessLocked(): Boolean {
        if ((WIPE_GENERATIONS[rootKey] ?: 0L) != instanceWipeGeneration) return false
        if (!diskPrepared) {
            scrubResponsesLocked()
            diskPrepared = true
        }
        return !WIPE_FAILURES.containsKey(rootKey) &&
            !INVALIDATION_FAILURES.containsKey(rootKey) &&
            !invalidationTombstonePresentOrUnknown()
    }

    private fun scrubResponsesLocked() {
        if (Files.notExists(responsesDir)) return
        Files.newDirectoryStream(responsesDir).use { files ->
            for (file in files) {
                if (!Files.isRegularFile(file)) continue
                // 旧版本中止的临时文件也可能包含完整响应。
                if (file.fileName.toString().endsWith(".json")) cleanResponseFileLocked(file)
                else deleteResponseLocked(file)
            }
        }
    }

    private fun cleanResponseFileLocked(file: Path): JsonValue.Obj? {
        val entry = runCatching {
            if (Files.size(file) > maxEntryBytes) null
            else Files.newBufferedReader(file, Charsets.UTF_8).use { Json.parse(it.readText()).asObjOrNull }
        }.getOrNull()
        val cleanEntry = entry?.let { projectEntry(it, file.fileName.toString().removeSuffix(".json")) }
        if (cleanEntry == null) {
            deleteResponseLocked(file)
            return null
        }
        if (cleanEntry != entry) {
            try {
                replaceResponseLocked(file, cleanEntry)
            } catch (_: IOException) {
                // 不能原子替换时淘汰旧文件，调用者只会得到缓存未命中。
                deleteResponseLocked(file)
                return null
            }
        }
        return cleanEntry
    }

    private fun deleteResponseLocked(file: Path) {
        deleteResponseFileImpl(file)
        if (!Files.notExists(file)) {
            throw IOException("community cache response could not be removed")
        }
    }

    override suspend fun invalidateAll() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            // 先推进失效代际再删文件：即使删除期间有在途读响应迟到，其写前复核也必然失败。
            val nextGeneration = (INVALIDATION_GENERATIONS[rootKey] ?: 0L) + 1L
            INVALIDATION_GENERATIONS[rootKey] = nextGeneration
            try {
                // 持久 tombstone 先于清理落盘：清理中途失败或进程重启后，新实例也不得读残留快照。
                writeInvalidationTombstoneLocked(nextGeneration)
                if (Files.exists(responsesDir)) {
                    Files.list(responsesDir).use { stream ->
                        stream.filter { Files.isRegularFile(it) }.forEach(::deleteResponseLocked)
                    }
                }
                Files.createDirectories(responsesDir)
                Files.deleteIfExists(invalidationTombstone)
                if (Files.exists(invalidationTombstone)) {
                    throw IOException("community cache invalidation poison tombstone could not be removed")
                }
                INVALIDATION_FAILURES.remove(rootKey)
            } catch (error: Exception) {
                // 失效失败不得让既有失权快照或迟到写回继续使用；重试清理或 wipe 成功后才会解除。
                INVALIDATION_FAILURES[rootKey] = true
                scrubAfterFailedRemovalLocked(error)
                throw error
            }
        }
        Unit
    }

    override suspend fun wipe() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            // 先推进本进程内代际再删除：擦除前已在途的旧实例写入在锁释放后必然失效，
            // 而擦除后新建的实例采用新代际，可以继续正常使用同一目录。
            WIPE_GENERATIONS[rootKey] = (WIPE_GENERATIONS[rootKey] ?: 0L) + 1L
            val nextGeneration = (INVALIDATION_GENERATIONS[rootKey] ?: 0L) + 1L
            INVALIDATION_GENERATIONS[rootKey] = nextGeneration
            try {
                if (!Files.notExists(rootDir)) {
                    // 先擦响应目录，确保中途中断时阻断标记仍在。
                    writeInvalidationTombstoneLocked(nextGeneration)
                    deleteTreeImpl(responsesDir)
                    if (!Files.notExists(responsesDir)) throw IOException("community cache responses could not be wiped")
                    deleteTreeImpl(rootDir)
                    if (!Files.notExists(rootDir)) throw IOException("community cache directory could not be wiped")
                }
                WIPE_FAILURES.remove(rootKey)
                INVALIDATION_FAILURES.remove(rootKey)
            } catch (error: Exception) {
                // 擦除失败必须同时“显式传播 + 阻断后续读写”：调用方不得宣称成功，
                // 新实例也不得把可能残留的失权快照当作可用缓存。重试 wipe 成功后才解除阻断。
                WIPE_FAILURES[rootKey] = true
                scrubAfterFailedRemovalLocked(error)
                throw error
            }
            Unit
        }
    }

    private fun scrubAfterFailedRemovalLocked(error: Exception) {
        // 删除受阻时尽可能剥除残留旧文件的私有字段，并保留失效标记与原始失败。
        try {
            scrubResponsesLocked()
        } catch (scrubFailure: Exception) {
            error.addSuppressed(scrubFailure)
        }
    }

    override suspend fun countEntries(): Int = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (!Files.isDirectory(responsesDir)) return@synchronized 0
            Files.list(responsesDir).use { stream ->
                stream.filter { it.fileName.toString().endsWith(".json") && Files.isRegularFile(it) }.count().toInt()
            }
        }
    }

    private fun invalidationTombstonePresentOrUnknown(): Boolean {
        val exists = Files.exists(invalidationTombstone)
        val definitelyAbsent = Files.notExists(invalidationTombstone)
        // exists/notExists 同时为 false 表示 IO 状态未知；缓存隐私语义选择 fail-closed。
        return exists || !definitelyAbsent
    }

    private fun writeInvalidationTombstoneLocked(generation: Long) {
        Files.createDirectories(rootDir)
        val marker = JsonValue.Obj(
            linkedMapOf(
                "schema_version" to JsonValue.Num("1"),
                "kind" to JsonValue.Str("community-cache-invalidation-poisoned"),
                "invalidation_generation" to JsonValue.Num(generation.toString()),
            ),
        )
        Files.write(invalidationTombstone, Json.canonical(marker).toByteArray(Charsets.UTF_8))
    }

    private fun encodeEntry(
        operationId: String,
        path: String,
        storageId: String,
        snapshot: CommunityOfflineGroupSnapshot,
        cachedAtEpochMillis: Long,
    ): JsonValue.Obj = JsonValue.Obj(buildMap {
        put("schema_version", JsonValue.Num("2"))
        put("operation_id", JsonValue.Str(operationId))
        put("path", JsonValue.Str(path))
        put("key_sha256", JsonValue.Str(storageId))
        put("cached_at_epoch_ms", JsonValue.Num(cachedAtEpochMillis.toString()))
        put("data", snapshot.data)
        snapshot.nextCursor?.let { put("next_cursor", JsonValue.Str(it)) }
    })

    private fun projectEntry(entry: JsonValue.Obj, storageId: String): JsonValue.Obj? {
        if (!storageId.matches(storageIdPattern) || entry.str("key_sha256") != storageId) return null
        val operationId = entry.str("operation_id") ?: return null
        val path = entry.str("path") ?: return null
        val fetchedAt = entry.obj("cached_at_epoch_ms")?.longOrNull()?.takeIf { it >= 0L } ?: return null
        val snapshot = when (entry.obj("schema_version")?.intOrNull()) {
            1 -> {
                val envelope = entry.obj("envelope")?.asObjOrNull?.let(::parseCommunityEnvelope) ?: return null
                projectOfflineGroupSnapshot(operationId, path, envelope.data, envelope.meta.str("next_cursor"))
            }
            2 -> projectOfflineGroupSnapshot(operationId, path, entry.obj("data"), entry.str("next_cursor"))
            else -> null
        } ?: return null
        return encodeEntry(operationId, path, storageId, snapshot, fetchedAt)
    }

    private fun decodeEntry(entry: JsonValue.Obj, key: CommunityCacheKey): CommunityCachedEnvelope? {
        if (entry.str("operation_id") != key.operationId) return null
        if (entry.str("path") != key.resolvedPath) return null
        if (entry.str("key_sha256") != key.storageId) return null
        val cachedAt = entry.obj("cached_at_epoch_ms")?.longOrNull() ?: return null
        val data = entry.obj("data") ?: return null
        val snapshot = CommunityOfflineGroupSnapshot(data, entry.str("next_cursor"))
        return CommunityCachedEnvelope(snapshot.envelope(key.operationId), cachedAt)
    }

    private fun pruneOverflow() {
        val files = if (Files.isDirectory(responsesDir)) {
            Files.list(responsesDir).use { stream ->
                stream.filter { Files.isRegularFile(it) && it.fileName.toString().endsWith(".json") }
                    .collect(Collectors.toList())
            }
        } else {
            emptyList()
        }
        var totalBytes = files.sumOf { runCatching { Files.size(it) }.getOrDefault(0L) }
        val overflowCount = files.size - maxEntries
        val deleteCount = when {
            overflowCount > 0 || totalBytes > maxBytes -> {
                var count = 0
                val sorted = files.sortedBy { runCatching { Files.getLastModifiedTime(it).toMillis() }.getOrDefault(0L) }
                for (file in sorted) {
                    if (count >= overflowCount && totalBytes <= maxBytes) break
                    val size = runCatching { Files.size(file) }.getOrDefault(0L)
                    if (runCatching { Files.deleteIfExists(file) }.getOrDefault(false)) {
                        totalBytes -= size
                        count++
                    }
                }
                count
            }
            else -> 0
        }
        if (deleteCount < 0) error("unreachable")
    }

    private companion object {
        private val storageIdPattern = Regex("[a-f0-9]{64}")
        private val ROOT_LOCKS = ConcurrentHashMap<String, Any>()
        private val WIPE_GENERATIONS = ConcurrentHashMap<String, Long>()
        private val WIPE_FAILURES = ConcurrentHashMap<String, Boolean>()
        private val INVALIDATION_GENERATIONS = ConcurrentHashMap<String, Long>()
        private val INVALIDATION_FAILURES = ConcurrentHashMap<String, Boolean>()
    }

}

private fun deleteTreeRecursively(path: Path) {
    if (!Files.exists(path)) return
    Files.walkFileTree(
        path,
        object : SimpleFileVisitor<Path>() {
            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                Files.deleteIfExists(file)
                return FileVisitResult.CONTINUE
            }

            override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                if (exc != null) throw exc
                Files.deleteIfExists(dir)
                return FileVisitResult.CONTINUE
            }
        },
    )
}

class InMemoryCommunityCacheStore : CommunityCacheStore {
    private val lock = Any()
    private val entries = LinkedHashMap<String, CommunityCachedEnvelope>()
    private var invalidationGenerationValue = 0L

    override suspend fun read(key: CommunityCacheKey): CommunityCachedEnvelope? = synchronized(lock) {
        entries[key.storageId]
    }

    override suspend fun write(key: CommunityCacheKey, envelope: CommunityEnvelope, cachedAtEpochMillis: Long) {
        synchronized(lock) {
            entries[key.storageId] = CommunityCachedEnvelope(envelope, cachedAtEpochMillis)
        }
    }

    override suspend fun invalidationGeneration(): Long = synchronized(lock) {
        invalidationGenerationValue
    }

    override suspend fun writeIfCurrent(
        key: CommunityCacheKey,
        envelope: CommunityEnvelope,
        cachedAtEpochMillis: Long,
        expectedInvalidationGeneration: Long,
    ): Boolean = synchronized(lock) {
        if (invalidationGenerationValue != expectedInvalidationGeneration) {
            false
        } else {
            entries[key.storageId] = CommunityCachedEnvelope(envelope, cachedAtEpochMillis)
            true
        }
    }

    override suspend fun invalidateAll() {
        synchronized(lock) {
            invalidationGenerationValue += 1L
            entries.clear()
        }
    }

    override suspend fun wipe() {
        synchronized(lock) {
            invalidationGenerationValue += 1L
            entries.clear()
        }
    }

    override suspend fun countEntries(): Int = synchronized(lock) {
        entries.size
    }
}

private fun JsonValue.longOrNull(): Long? = (this as? JsonValue.Num)?.literal?.toLongOrNull()

internal fun parseCommunityEnvelope(raw: JsonValue.Obj): CommunityEnvelope? {
    if (raw.obj("ok")?.boolOrNull() != true) return null
    val code = raw.str("code")?.takeIf { it.isNotBlank() } ?: return null
    val requestId = raw.str("request_id")?.takeIf { it.isNotBlank() } ?: return null
    val meta = raw.obj("meta")?.asObjOrNull ?: return null
    if (meta.str("request_id") != requestId) return null
    if (meta.str("api_version") != "v1") return null
    val data = if (raw.fields.containsKey("data")) raw.fields["data"] else return null
    return CommunityEnvelope(
        ok = true,
        code = code,
        requestId = requestId,
        data = data,
        meta = meta,
        raw = raw,
    )
}
