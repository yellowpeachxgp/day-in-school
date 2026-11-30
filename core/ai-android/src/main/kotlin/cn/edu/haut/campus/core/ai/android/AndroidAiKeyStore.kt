package cn.edu.haut.campus.core.ai.android

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import cn.edu.haut.campus.core.ai.AiEndpoint
import cn.edu.haut.campus.core.ai.AiError
import cn.edu.haut.campus.core.ai.AiKeyAccessException
import cn.edu.haut.campus.core.ai.AiKeyMaterialAccess
import cn.edu.haut.campus.core.ai.AiKeyStatus
import cn.edu.haut.campus.core.ai.AiKeyStore
import cn.edu.haut.campus.core.ai.AiProviderException
import cn.edu.haut.campus.core.ai.AiSettings
import cn.edu.haut.campus.core.ai.AiSettingsStore
import cn.edu.haut.campus.core.ai.AiTransportCall
import cn.edu.haut.campus.core.ai.AiTransportKey
import cn.edu.haut.campus.core.ai.AiTransportResponse
import cn.edu.haut.campus.core.ai.HttpsUrl
import cn.edu.haut.campus.core.model.SchoolAccountScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal interface AiAesKeyProvider {
    fun existing(scope: SchoolAccountScope): SecretKey?
    fun getOrCreate(scope: SchoolAccountScope): SecretKey
    fun delete(scope: SchoolAccountScope)
}

private class AndroidAiAesKeyProvider : AiAesKeyProvider {
    private fun store(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private fun alias(scope: SchoolAccountScope): String =
        "cn.edu.haut.campus.ai.byok.v1." + AiByokStorageFormat.scopeStorageKey(scope)

    override fun existing(scope: SchoolAccountScope): SecretKey? =
        runCatching { store().getKey(alias(scope), null) as? SecretKey }.getOrElse {
            runCatching { store().deleteEntry(alias(scope)) }
            null
        }

    override fun getOrCreate(scope: SchoolAccountScope): SecretKey {
        existing(scope)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(
                    alias(scope),
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .build()
            )
        }.generateKey()
    }

    override fun delete(scope: SchoolAccountScope) {
        val store = store()
        if (store.containsAlias(alias(scope))) {
            store.deleteEntry(alias(scope))
        }
        check(!store.containsAlias(alias(scope))) { "AI Keystore 密钥材料清除失败" }
    }
}

/**
 * D3/C10 的 Android Key 仓：Keystore 非导出 AES-256-GCM、AAD 绑定完整 SchoolAccountScope、
 * 密文与 enabled 标记都只写入 context.noBackupFilesDir/ai_byok_v1。公开接口绝不返回 Key。
 */
class AndroidAiKeyStore internal constructor(
    context: Context,
    internal val rootDir: File = File(context.applicationContext.noBackupFilesDir, "ai_byok_v1"),
    private val keys: AiAesKeyProvider = AndroidAiAesKeyProvider(),
    private val allocateKeyChars: (Int) -> CharArray = ::CharArray
) : AiKeyStore, AiSettingsStore, AiKeyMaterialAccess {
    private val appContext = context.applicationContext
    private val statusFlows = ConcurrentHashMap<String, MutableStateFlow<AiKeyStatus?>>()
    private val settingsFlows = ConcurrentHashMap<String, MutableStateFlow<AiSettings?>>()

    override suspend fun put(scope: SchoolAccountScope, endpoint: AiEndpoint, key: CharArray) {
        require(key.isNotEmpty() && key.size <= 4096) { "AI Key 为空或过长" }
        require(key.none { it.isWhitespace() || it.isISOControl() }) { "AI Key 不能包含空白或控制字符" }
        withContext(Dispatchers.IO) {
            mutexFor(scope).withLock {
                val keyCopy = key.copyOf()
                var keyBytes: ByteArray? = null
                var payload: ByteArray? = null
                var envelopeWriteCompleted = false
                try {
                    keyBytes = charsToUtf8(keyCopy)
                    require(keyBytes.size <= AiByokStorageFormat.MAX_KEY_BYTES) { "AI Key UTF-8 长度超限" }
                    val normalizedEndpoint = endpoint.copy(baseUrl = HttpsUrl(endpoint.baseUrl.withoutTrailingSlash))
                    payload = AiByokStorageFormat.encodePayload(normalizedEndpoint, keyBytes)
                    writeAtomic(envelopeFile(scope), encrypt(scope, payload))
                    envelopeWriteCompleted = true
                    val verified = decryptEnvelopeLocked(scope) as? EnvelopeRead.Valid
                    check(verified != null && verified.payload.endpoint == normalizedEndpoint) { "AI Key 安全保存校验失败" }
                    try {
                        val roundTrip = verified.payload.keyBytes
                        check(roundTrip.contentEquals(keyBytes)) { "AI Key 安全保存校验失败" }
                    } finally {
                        verified.payload.wipe()
                    }
                } finally {
                    keyCopy.fill(0.toChar())
                    keyBytes?.fill(0)
                    payload?.fill(0)
                    if (envelopeWriteCompleted) advanceConfigurationGeneration(scope)
                }
            }
            publish(scope)
        }
    }

    override suspend fun clear(scope: SchoolAccountScope) {
        withContext(Dispatchers.IO) {
            var failure: Throwable? = null
            mutexFor(scope).withLock {
                runCatching { deleteAtomic(envelopeFile(scope)) }.onFailure { if (failure == null) failure = it }
                runCatching { deleteAtomic(enabledFile(scope)) }.onFailure { if (failure == null) failure = it }
                runCatching { keys.delete(scope) }.onFailure { if (failure == null) failure = it }
                advanceConfigurationGeneration(scope)
            }
            publish(scope)
            failure?.let { throw IllegalStateException("AI Key 安全擦除未完成", it) }
        }
    }

    /** 全量擦除入口；语义与 clear 相同，但命名让注册点明确表达连 enabled/config 也不保留。 */
    suspend fun wipeAll(scope: SchoolAccountScope) = clear(scope)

    override fun status(scope: SchoolAccountScope): Flow<AiKeyStatus> = flow {
        val storageKey = AiByokStorageFormat.scopeStorageKey(scope)
        emit(readStatus(scope))
        statusFlow(storageKey).filterNotNull().collect { emit(it) }
    }.distinctUntilChanged()

    override fun observeSettings(scope: SchoolAccountScope): Flow<AiSettings> = flow {
        val storageKey = AiByokStorageFormat.scopeStorageKey(scope)
        emit(readSettings(scope))
        settingsFlow(storageKey).filterNotNull().collect { emit(it) }
    }.distinctUntilChanged()

    override suspend fun settings(scope: SchoolAccountScope): AiSettings = readSettings(scope)

    override suspend fun setEnabled(scope: SchoolAccountScope, enabled: Boolean) {
        withContext(Dispatchers.IO) {
            mutexFor(scope).withLock {
                if (enabled) {
                    val valid = when (val read = decryptEnvelopeLocked(scope)) {
                        is EnvelopeRead.Valid -> {
                            read.payload.wipe()
                            true
                        }
                        else -> false
                    }
                    check(valid) { "请先保存有效的 AI endpoint 与 Key" }
                }
                writeAtomic(enabledFile(scope), byteArrayOf(if (enabled) 1 else 0))
                advanceConfigurationGeneration(scope)
            }
            publish(scope)
        }
    }

    override suspend fun <T> withKeyMaterial(
        scope: SchoolAccountScope,
        block: suspend (endpoint: AiEndpoint, key: CharArray, configurationGeneration: Long) -> T
    ): T = withStoredKey(scope) { material ->
        val chars = withCurrentConfiguration(scope, material.configurationGeneration) {
            material.handoff { it }
        }
        block(material.endpoint, chars, material.configurationGeneration)
    }

    override suspend fun <T> withTransportKey(
        scope: SchoolAccountScope,
        block: suspend (endpoint: AiEndpoint, key: AiTransportKey, configurationGeneration: Long) -> T
    ): T = withTransportKey(scope, submitInSession = null, block = block)

    internal fun keyAccessForSession(
        expectedScope: SchoolAccountScope,
        submit: (AiTransportCall) -> DisposableHandle?
    ): AiKeyMaterialAccess = object : AiKeyMaterialAccess by this {
        override suspend fun <T> withTransportKey(
            scope: SchoolAccountScope,
            block: suspend (endpoint: AiEndpoint, key: AiTransportKey, configurationGeneration: Long) -> T
        ): T {
            if (scope != expectedScope) throw revokedSession()
            return this@AndroidAiKeyStore.withTransportKey(scope, submit, block)
        }
    }

    private suspend fun <T> withTransportKey(
        scope: SchoolAccountScope,
        submitInSession: ((AiTransportCall) -> DisposableHandle?)?,
        block: suspend (endpoint: AiEndpoint, key: AiTransportKey, configurationGeneration: Long) -> T
    ): T = withStoredKey(scope) { material ->
        val key = ProfileTransportKey(scope, material, currentCoroutineContext()[Job], submitInSession)
        key.ensureCurrent()
        block(material.endpoint, key, material.configurationGeneration)
    }

    private suspend fun <T> withStoredKey(
        scope: SchoolAccountScope,
        block: suspend (KeyMaterial) -> T
    ): T = KeyMaterial.use(
        load = {
            mutexFor(scope).withLock {
                when (val read = decryptEnvelopeLocked(scope)) {
                    is EnvelopeRead.Valid -> try {
                        val generation = currentConfigurationGeneration(scope)
                        KeyMaterial(read.payload.endpoint, utf8ToChars(read.payload.keyBytes, allocateKeyChars), generation)
                    } finally {
                        read.payload.wipe()
                    }
                    EnvelopeRead.Missing -> throw AiKeyAccessException(AiKeyStatus.NONE)
                    EnvelopeRead.Invalid -> throw AiKeyAccessException(AiKeyStatus.INVALID)
                }
            }
        },
        block = block
    )

    private suspend fun <T> withCurrentConfiguration(
        scope: SchoolAccountScope,
        generation: Long,
        action: () -> T
    ): T {
        val caller = currentCoroutineContext()
        // 配置写入与领用共享当前作用域的锁；这里只允许同步交接。
        return mutexFor(scope).withLock {
            caller.ensureActive()
            if (currentConfigurationGeneration(scope) != generation) throw revokedKey()
            action()
        }
    }

    private inner class ProfileTransportKey(
        private val scope: SchoolAccountScope,
        private val material: KeyMaterial,
        private val owner: Job?,
        private val submitInSession: ((AiTransportCall) -> DisposableHandle?)?
    ) : AiTransportKey {
        override suspend fun execute(create: suspend (CharArray) -> AiTransportCall): AiTransportResponse {
            val chars = withCurrentConfiguration(scope, material.configurationGeneration) {
                owner?.ensureActive()
                material.handoff { it }
            }
            // 准备阶段可以挂起，此时还没有提交客户端调用。
            val call = create(chars)
            var configurationRevocation: DisposableHandle? = null
            var sessionRevocation: DisposableHandle? = null
            try {
                withCurrentConfiguration(scope, material.configurationGeneration) {
                    owner?.ensureActive()
                    configurationRevocation = configurationFor(scope).revocation.invokeOnCompletion { call.cancel() }
                    // 锁顺序为配置、会话提交、Call。切换关闭会话许可后在该锁外取消 Call。
                    if (submitInSession == null) {
                        call.enqueue()
                    } else {
                        sessionRevocation = submitInSession.invoke(call) ?: throw revokedSession()
                    }
                }
                return call.awaitResponse()
            } catch (failure: Throwable) {
                runCatching { call.cancel() }
                throw failure
            } finally {
                sessionRevocation?.dispose()
                configurationRevocation?.dispose()
            }
        }

        override suspend fun ensureCurrent() {
            withCurrentConfiguration(scope, material.configurationGeneration) {
                owner?.ensureActive()
                material.ensureHeld()
            }
        }
    }

    private suspend fun readStatus(scope: SchoolAccountScope): AiKeyStatus = withContext(Dispatchers.IO) {
        mutexFor(scope).withLock {
            when (val read = decryptEnvelopeLocked(scope)) {
                is EnvelopeRead.Valid -> {
                    read.payload.wipe()
                    AiKeyStatus.CONFIGURED
                }
                EnvelopeRead.Missing -> AiKeyStatus.NONE
                EnvelopeRead.Invalid -> AiKeyStatus.INVALID
            }
        }
    }

    private suspend fun readSettings(scope: SchoolAccountScope): AiSettings = withContext(Dispatchers.IO) {
        mutexFor(scope).withLock {
            val generation = currentConfigurationGeneration(scope)
            when (val read = decryptEnvelopeLocked(scope)) {
                is EnvelopeRead.Valid -> {
                    val endpoint = read.payload.endpoint
                    read.payload.wipe()
                    AiSettings(endpoint, AiKeyStatus.CONFIGURED, readEnabledLocked(scope), generation)
                }
                EnvelopeRead.Missing -> AiSettings(null, AiKeyStatus.NONE, false, generation)
                EnvelopeRead.Invalid -> AiSettings(null, AiKeyStatus.INVALID, false, generation)
            }
        }
    }

    private suspend fun publish(scope: SchoolAccountScope) {
        val storageKey = AiByokStorageFormat.scopeStorageKey(scope)
        statusFlow(storageKey).value = readStatus(scope)
        settingsFlow(storageKey).value = readSettings(scope)
    }

    private fun statusFlow(storageKey: String): MutableStateFlow<AiKeyStatus?> =
        statusFlows.getOrPut(storageKey) { MutableStateFlow(null) }

    private fun settingsFlow(storageKey: String): MutableStateFlow<AiSettings?> =
        settingsFlows.getOrPut(storageKey) { MutableStateFlow(null) }

    private fun envelopeFile(scope: SchoolAccountScope): File =
        File(rootDir, AiByokStorageFormat.scopeStorageKey(scope) + ".vault")

    private fun enabledFile(scope: SchoolAccountScope): File =
        File(rootDir, AiByokStorageFormat.scopeStorageKey(scope) + ".enabled")

    private fun readEnabledLocked(scope: SchoolAccountScope): Boolean {
        val file = enabledFile(scope)
        if (!file.isFile) return false
        return runCatching { file.readBytes().contentEquals(byteArrayOf(1)) }.getOrDefault(false)
    }

    private fun encrypt(scope: SchoolAccountScope, payload: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keys.getOrCreate(scope))
        cipher.updateAAD(AiByokStorageFormat.associatedData(scope))
        val iv = cipher.iv
        check(iv != null && iv.size == AiByokStorageFormat.IV_BYTES) { "AI Key 加密初始化失败" }
        val encrypted = cipher.doFinal(payload)
        return ByteArrayOutputStream().use { output ->
            DataOutputStream(output).use { data ->
                data.writeInt(AiByokStorageFormat.ENVELOPE_VERSION)
                data.write(iv)
                data.write(encrypted)
            }
            output.toByteArray()
        }
    }

    private fun decryptEnvelopeLocked(scope: SchoolAccountScope): EnvelopeRead {
        val file = envelopeFile(scope)
        if (!file.isFile && !File(file.path + ".bak").isFile) return EnvelopeRead.Missing
        return try {
            val envelope = readAtomic(file)
            require(envelope.size in 4 + AiByokStorageFormat.IV_BYTES + 16 + 8..AiByokStorageFormat.MAX_ENVELOPE_BYTES) {
                "AI BYOK 密文长度非法"
            }
            val input = DataInputStream(ByteArrayInputStream(envelope))
            require(input.readInt() == AiByokStorageFormat.ENVELOPE_VERSION) { "AI BYOK 密文版本非法" }
            val iv = ByteArray(AiByokStorageFormat.IV_BYTES).also(input::readFully)
            val key = keys.existing(scope) ?: return EnvelopeRead.Invalid
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            cipher.updateAAD(AiByokStorageFormat.associatedData(scope))
            val payloadBytes = cipher.doFinal(input.readBytes())
            try {
                EnvelopeRead.Valid(AiByokStorageFormat.decodePayload(payloadBytes))
            } finally {
                payloadBytes.fill(0)
            }
        } catch (_: Exception) {
            EnvelopeRead.Invalid
        }
    }

    private fun writeAtomic(file: File, bytes: ByteArray) {
        check(rootDir.isDirectory || rootDir.mkdirs()) { "无法创建 AI 安全存储目录" }
        val atomic = AtomicFile(file)
        val output = atomic.startWrite()
        try {
            output.write(bytes)
            atomic.finishWrite(output)
        } catch (error: Exception) {
            atomic.failWrite(output)
            throw error
        }
    }

    private fun readAtomic(file: File): ByteArray {
        val atomic = AtomicFile(file)
        return atomic.openRead().use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(2048)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(output.size() + count <= AiByokStorageFormat.MAX_ENVELOPE_BYTES) { "AI BYOK 密文长度非法" }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
    }

    private fun deleteAtomic(file: File) {
        AtomicFile(file).delete()
        check(!file.exists() && !File(file.path + ".bak").exists()) { "AI 安全存储清除失败" }
    }

    internal class KeyMaterial(
        val endpoint: AiEndpoint,
        keyChars: CharArray,
        val configurationGeneration: Long
    ) {
        private var chars: CharArray? = keyChars
        private var handedOff = false

        @Synchronized
        fun <T> handoff(accept: (CharArray) -> T): T {
            val current = chars ?: throw revokedKey()
            if (handedOff) throw AiProviderException(AiError.CONSENT_CONSUMED, "AI 临时凭据已领用")
            handedOff = true
            return accept(current)
        }

        @Synchronized
        fun ensureHeld() {
            if (chars == null) throw revokedKey()
        }

        @Synchronized
        private fun wipe() {
            chars?.fill(0.toChar())
            chars = null
        }

        companion object {
            suspend fun <T> use(
                load: suspend () -> KeyMaterial,
                block: suspend (KeyMaterial) -> T
            ): T {
                val owned = AtomicReference<KeyMaterial?>()
                try {
                    val material = withContext(Dispatchers.IO) {
                        // 在切回调用方前登记副本。即使取消丢弃返回值，外层仍持有清零责任。
                        load().also { owned.set(it) }
                    }
                    return block(material)
                } finally {
                    owned.getAndSet(null)?.wipe()
                }
            }
        }
    }

    private sealed interface EnvelopeRead {
        data class Valid(val payload: DecodedAiPayload) : EnvelopeRead
        data object Missing : EnvelopeRead
        data object Invalid : EnvelopeRead
    }

    private class ProfileConfiguration {
        val mutex = Mutex()
        var generation = 0L
        var revocation = Job()
    }

    companion object {
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        /** Profile 级进程锁：擦除 hook 会新建 store 实例，实例内 mutex 无法阻止 put/wipe 跨实例交错。 */
        private val profiles = ConcurrentHashMap<String, ProfileConfiguration>()

        private fun configurationFor(scope: SchoolAccountScope): ProfileConfiguration =
            profiles.computeIfAbsent(AiByokStorageFormat.scopeStorageKey(scope)) { ProfileConfiguration() }

        private fun mutexFor(scope: SchoolAccountScope): Mutex = configurationFor(scope).mutex

        /** consent 只需进程内串行世代：进程死亡后 token 已按设计全部失效，因此世代无需持久化。 */
        private fun currentConfigurationGeneration(scope: SchoolAccountScope): Long = configurationFor(scope).generation

        /** 所有写入方均持有同一配置锁。先推进世代，再取消已交给客户端的旧调用。 */
        private fun advanceConfigurationGeneration(scope: SchoolAccountScope) {
            val profile = configurationFor(scope)
            val previous = profile.revocation
            profile.generation++
            profile.revocation = Job()
            previous.cancel()
        }

        private fun revokedKey() =
            AiProviderException(AiError.CONSENT_MISMATCH, "AI 配置已变更，本次同意已失效")

        private fun revokedSession() =
            AiProviderException(AiError.CONSENT_MISMATCH, "账号会话已变化，本次同意已失效")

        private fun charsToUtf8(chars: CharArray): ByteArray {
            val encoded = StandardCharsets.UTF_8.newEncoder().encode(CharBuffer.wrap(chars))
            val out = ByteArray(encoded.remaining())
            encoded.get(out)
            if (encoded.hasArray()) encoded.array().fill(0)
            return out
        }

        private fun utf8ToChars(bytes: ByteArray, allocate: (Int) -> CharArray): CharArray {
            val decoded = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes))
            try {
                val out = allocate(decoded.remaining())
                try {
                    decoded.get(out)
                    return out
                } catch (failure: Throwable) {
                    out.fill(0.toChar())
                    throw failure
                }
            } finally {
                if (decoded.hasArray()) decoded.array().fill(0.toChar())
            }
        }
    }
}
