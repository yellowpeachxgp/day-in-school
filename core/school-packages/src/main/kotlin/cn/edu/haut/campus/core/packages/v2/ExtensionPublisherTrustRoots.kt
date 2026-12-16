package cn.edu.haut.campus.core.packages.v2

import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.packages.crypto.PublisherKeyRegistry

/** 宿主版本固定的公钥，既不从网络更新也不读取插件包提供的公钥。 */
object ExtensionPublisherTrustRoots {
    const val OFFICIAL_EXAMPLES_KEY_ID = "dis-official-examples-2026"
    private const val OFFICIAL_EXAMPLES_SPKI_BASE64 =
        "MCowBQYDK2VwAyEArHKa2jgA8ALyo4xS8gB7jJs8HNS9LJy670FXblTj8XA="

    fun officialExamplesRegistry(
        additionalKeys: Map<String, ByteArray> = emptyMap()
    ): PublisherKeyRegistry {
        require(OFFICIAL_EXAMPLES_KEY_ID !in additionalKeys) { "不能替换内置发布者" }
        return PublisherKeyRegistry(
            mapOf(OFFICIAL_EXAMPLES_KEY_ID to ExtensionPublicKeyCodec.spkiBase64ToRaw(OFFICIAL_EXAMPLES_SPKI_BASE64)) + additionalKeys
        )
    }

    /** 只在宿主构建时配置目录签发公钥。无配置或配置损坏时，旧版内置包仍可用。 */
    fun directoryIssuers(): PublisherKeyRegistry? = runCatching {
        val input = ExtensionPublisherTrustRoots::class.java
            .getResourceAsStream("/extension-publisher-issuers.json") ?: return@runCatching null
        input.use { stream ->
            val buffer = ByteArray(8193)
            var size = 0
            while (size < buffer.size) {
                val count = stream.read(buffer, size, buffer.size - size)
                if (count < 0) break
                require(count > 0)
                size += count
            }
            require(size in 1..8192)
            decodeIssuers(buffer.decodeToString(0, size, throwOnInvalidSequence = true))
        }
    }.getOrNull()

    internal fun decodeIssuers(text: String): PublisherKeyRegistry {
        val entries = requireNotNull(Json.parse(text, 8192).asObjOrNull).fields
        require(entries.size in 1..16)
        val exampleKey = ExtensionPublicKeyCodec.spkiBase64ToRaw(OFFICIAL_EXAMPLES_SPKI_BASE64)
        return PublisherKeyRegistry(entries.mapValues { (id, value) ->
            require(id != OFFICIAL_EXAMPLES_KEY_ID && id.matches(Regex("[A-Za-z0-9][A-Za-z0-9_.-]{2,63}")))
            ExtensionPublicKeyCodec.spkiBase64ToRaw(requireNotNull(value.stringOrNull())).also {
                require(!it.contentEquals(exampleKey))
            }
        })
    }
}
