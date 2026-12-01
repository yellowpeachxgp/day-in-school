package cn.edu.haut.campus.feature.settings.contentpack

import android.security.keystore.KeyGenParameterSpec
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.createContentPackCatalog
import cn.edu.haut.campus.core.model.NetworkProxyConfig
import cn.edu.haut.campus.core.packages.datapack.catalog.CatalogFailure
import cn.edu.haut.campus.feature.settings.root.data.SettingsDataRouteSection
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.Socket
import java.net.SocketAddress
import java.net.SocketException
import java.net.URI
import java.security.Key
import java.security.KeyStore
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.AlgorithmParameterSpec
import java.util.Collections
import java.util.Date
import java.util.Enumeration
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.KeyGenerator
import javax.crypto.KeyGeneratorSpi
import javax.crypto.SecretKey
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w500dp-h1000dp")
class ContentPackSettingsLoopbackTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun installsWithThePackagedPublisherAndRejectsAnotherValidCloudPublisher() {
        val fixture = System.getenv("CIS_C19_LOOPBACK_RECEIPT")
        assumeTrue("在具备独立 Cloud 回环供应端的开发机门禁运行", fixture != null)
        val file = File(requireNotNull(fixture))
        val receipt = JSONObject(file.readText())
        val directory = checkNotNull(file.parentFile)
        val baseUrl = receipt.getString("cloudApiBaseUrl")
        check(
            baseUrl == NetworkProxyConfig.DEFAULT_CLOUD_API_BASE_URL &&
                receipt.getString("proxyAddress") == LOOPBACK_ADDRESS &&
                receipt.getString("serverAddress") == LOOPBACK_ADDRESS
        ) {
            "内容包夹具的默认 Cloud 地址或回环监听不匹配"
        }
        val proxyPort = receipt.getInt("proxyPort")
        check(proxyPort in 1..65_535) { "内容包夹具的代理端口无效" }
        val issuer = receipt.getString("issuer")
        val subject = receipt.getString("subject")
        check(issuer == "https://identity.example.invalid" && subject == "synthetic-c19-viewer") {
            "内容包夹具必须使用合成账号"
        }
        val trusted = receipt.getString("trustedPack")
        val untrusted = receipt.getString("untrustedPack")
        val version = receipt.getString("version")
        assertDirectTlsIsRejected()
        withLocalCloud(directory, proxyPort, checkNotNull(URI(baseUrl).host)) {
            val context = RuntimeEnvironment.getApplication()
            val sessions = AccountSessionCoordinator.getInstance(context)
            val active = runBlocking {
                withTimeout(15_000) {
                    // Robolectric 沙箱已有独立档案。保留它，避免将切档的 WebView 清理带入目录用例。
                    sessions.initialize().also { session ->
                        check(session.school.id.value == receipt.getString("schoolId")) { "内容包夹具学校范围不匹配" }
                        val identity = session.repository.cloudIdentityRepository
                        check(identity.snapshotCloudIdentitySession() == null) { "内容包夹具需要未绑定 Cloud 的测试档案" }
                        val network = session.repository.campusServicesRepository.getNetworkProxyConfigSnapshot()
                        check(network.customCloudApiBaseUrl == baseUrl) { "测试档案应使用默认 Cloud 地址" }
                        identity.saveVerifiedXpeachCloudAccount(
                            XpeachCloudAccountProfile(
                                cloudUserId = receipt.getString("cloudUserId"),
                                ssoIssuer = issuer,
                                ssoSubject = subject,
                                displayName = "合成目录读者",
                                peachBalanceMicropeach = 0,
                                linkedAtEpochMillis = 1,
                                accessToken = receipt.getString("bearer")
                            )
                        )
                    }
                }
            }
            compose.setContent {
                SettingsDataRouteSection(
                    repository = active.repository,
                    onBack = null,
                    isHautCampus = true,
                    onFeedback = {},
                    onRefreshWidgets = {},
                    viewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current)
                )
            }
            compose.onNodeWithText("内容包").assertIsDisplayed().performClick()
            val untrustedTag = "content-pack-install:" + untrusted
            compose.waitUntil(15_000) { compose.onAllNodesWithTag(untrustedTag).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag(untrustedTag).assertIsEnabled().performClick()
            val refusal = CatalogFailure.UNTRUSTED_PUBLISHER.messageZh
            waitForText(refusal)
            compose.onNodeWithText("暂无已安装内容包").assertIsDisplayed()

            compose.onNodeWithTag("content-pack-install:" + trusted).assertIsEnabled().performClick()
            waitForText("查看")
            compose.onNodeWithText("查看").performClick()
            waitForText("签名内容")
            val title = receipt.getString("title")
            waitForText(title)
            compose.onNodeWithText("内容未核验").assertIsDisplayed()

            val packaged = context.assets.open("content-packs/trusted-publishers.json").use {
                checkNotNull(decodeHostContentPackTrust(it, active.school.id))
            }
            val local = runBlocking {
                withTimeout(15_000) { sessions.createContentPackCatalog(active, packaged).refresh().installed }
            }
            assertEquals(listOf(trusted), local.map { it.packId })
            assertEquals(version, local.single().version.value)
            val events = directory.resolve("http-events.txt").readLines()
            assertTrue(events.contains("200 /api/v1/content-packs"))
            assertTrue(events.contains("200 /api/v1/content-packs/$untrusted/versions/$version"))
            assertFalse(events.any { it.endsWith("/$untrusted/versions/$version/download") })
            assertTrue(events.contains("200 /api/v1/content-packs/$trusted/versions/$version/download"))
        }
    }

    private fun waitForText(text: String) {
        compose.waitUntil(15_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(text).assertIsDisplayed()
    }

    /** 保留 JDK TLS 主机校验，用一次性证书信任与只连回环的代理隔离网络。 */
    private fun withLocalCloud(directory: File, proxyPort: Int, expectedHost: String, block: () -> Unit) {
        val previousProxy = ProxySelector.getDefault()
        val previousTls = HttpsURLConnection.getDefaultSSLSocketFactory()
        val certificate = directory.resolve("tls-cert.pem").inputStream().use {
            CertificateFactory.getInstance("X.509").generateCertificate(it)
        }
        val roots = KeyStore.getInstance("PKCS12").apply {
            load(null)
            setCertificateEntry("合成供应端", certificate)
        }
        val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(roots) }
        val tls = SSLContext.getInstance("TLS").apply { init(null, trust.trustManagers, null) }
        val proxyAddress = InetSocketAddress(LOOPBACK_ADDRESS, proxyPort)
        val loopbackProxy = Proxy(Proxy.Type.HTTP, proxyAddress)
        ProxySelector.setDefault(object : ProxySelector() {
            override fun select(uri: URI): List<Proxy> = listOf(loopbackProxy)
            override fun connectFailed(uri: URI, address: SocketAddress, error: IOException) = Unit
        })
        HttpsURLConnection.setDefaultSSLSocketFactory(LoopbackTlsSocketFactory(tls.socketFactory, proxyAddress, expectedHost))
        val provider = object : Provider("AndroidKeyStore", 1.0, "回环测试的内存密钥端口") {
            init {
                put("KeyStore.AndroidKeyStore", TestKeyStore::class.java.name)
                put("KeyGenerator.AES", TestKeyGenerator::class.java.name)
            }
        }
        try {
            check(Security.addProvider(provider) > 0)
            block()
        } finally {
            Security.removeProvider(provider.name)
            keys.clear()
            HttpsURLConnection.setDefaultSSLSocketFactory(previousTls)
            ProxySelector.setDefault(previousProxy)
        }
    }

    private class LoopbackTlsSocketFactory(
        private val delegate: SSLSocketFactory,
        private val proxyAddress: InetSocketAddress,
        private val expectedHost: String
    ) : SSLSocketFactory() {
        override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites

        override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

        override fun createSocket(socket: Socket, host: String, port: Int, autoClose: Boolean): Socket {
            if (!socket.isConnected || socket.isClosed || socket.remoteSocketAddress != proxyAddress ||
                host != expectedHost || port != 443
            ) {
                throw SocketException("内容包 TLS 只接受连接本轮回环代理的目标套接字")
            }
            return delegate.createSocket(socket, host, port, autoClose)
        }

        // JDK 在分层 TLS 建立失败时可能尝试直连。测试作用域的工厂须拒绝该回退。
        private fun rejectDirect(): Nothing = throw SocketException("内容包 TLS 禁止直接建连")

        override fun createSocket(): Socket = rejectDirect()
        override fun createSocket(host: String, port: Int): Socket = rejectDirect()
        override fun createSocket(host: String, port: Int, local: InetAddress, localPort: Int): Socket = rejectDirect()
        override fun createSocket(host: InetAddress, port: Int): Socket = rejectDirect()
        override fun createSocket(host: InetAddress, port: Int, local: InetAddress, localPort: Int): Socket = rejectDirect()
        override fun createSocket(socket: Socket, consumed: InputStream, autoClose: Boolean): Socket = rejectDirect()
    }

    private fun assertDirectTlsIsRejected() {
        // 若以后误把直连交给委托，断言仍会失败，而且这个委托永远不拨号。
        val delegate = object : SSLSocketFactory() {
            private fun unexpected(): Nothing = error("直连不得调用 TLS 委托")

            override fun getDefaultCipherSuites(): Array<String> = emptyArray()
            override fun getSupportedCipherSuites(): Array<String> = emptyArray()
            override fun createSocket(): Socket = unexpected()
            override fun createSocket(host: String, port: Int): Socket = unexpected()
            override fun createSocket(host: String, port: Int, local: InetAddress, localPort: Int): Socket = unexpected()
            override fun createSocket(host: InetAddress, port: Int): Socket = unexpected()
            override fun createSocket(host: InetAddress, port: Int, local: InetAddress, localPort: Int): Socket = unexpected()
            override fun createSocket(socket: Socket, host: String, port: Int, autoClose: Boolean): Socket = unexpected()
        }
        val syntheticHost = "c19-direct-probe.invalid"
        val factory = LoopbackTlsSocketFactory(delegate, InetSocketAddress(LOOPBACK_ADDRESS, 1), syntheticHost)
        assertThrows(SocketException::class.java) { factory.createSocket(syntheticHost, 443) }
    }

    companion object {
        private const val LOOPBACK_ADDRESS = "127.0.0.1"
        private val keys = ConcurrentHashMap<String, Key>()
    }

    /** Robolectric 不提供硬件密钥，令牌仍由实际 AES-GCM 路径密封。 */
    class TestKeyStore : KeyStoreSpi() {
        override fun engineGetKey(alias: String, password: CharArray?) = keys[alias]
        override fun engineGetCertificateChain(alias: String): Array<Certificate>? = null
        override fun engineGetCertificate(alias: String): Certificate? = null
        override fun engineGetCreationDate(alias: String) = Date(0)
        override fun engineSetKeyEntry(alias: String, key: Key, password: CharArray?, chain: Array<out Certificate>?) {
            keys[alias] = key
        }
        override fun engineSetKeyEntry(alias: String, key: ByteArray, chain: Array<out Certificate>?) {
            error("不支持字节密钥")
        }
        override fun engineSetCertificateEntry(alias: String, cert: Certificate) { error("不支持证书写入") }
        override fun engineDeleteEntry(alias: String) { keys.remove(alias) }
        override fun engineAliases(): Enumeration<String> = Collections.enumeration(keys.keys)
        override fun engineContainsAlias(alias: String) = keys.containsKey(alias)
        override fun engineSize() = keys.size
        override fun engineIsKeyEntry(alias: String) = keys.containsKey(alias)
        override fun engineIsCertificateEntry(alias: String) = false
        override fun engineGetCertificateAlias(cert: Certificate): String? = null
        override fun engineStore(stream: OutputStream?, password: CharArray?) = Unit
        override fun engineLoad(stream: InputStream?, password: CharArray?) = Unit
    }

    class TestKeyGenerator : KeyGeneratorSpi() {
        private lateinit var alias: String
        override fun engineInit(random: SecureRandom?) = Unit
        override fun engineInit(size: Int, random: SecureRandom?) = Unit
        override fun engineInit(params: AlgorithmParameterSpec, random: SecureRandom?) {
            alias = (params as KeyGenParameterSpec).keystoreAlias
        }
        override fun engineGenerateKey(): SecretKey =
            KeyGenerator.getInstance("AES", "SunJCE").apply { init(256) }.generateKey().also { keys[alias] = it }
    }
}
