package cn.edu.haut.campus.core.packages.datapack.catalog

import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.packages.manifest.PackageVersion
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class DataPackCatalogClientTest {
    private val school = SchoolId("haut")
    private val packId = "haut.procedures"
    private val version = PackageVersion("1.0.0")

    @Test
    fun legacy404RouteNotFoundAnd501MapToUnsupportedWithChineseMessage() = runBlocking {
        assertEquals("当前云端暂未启用内容包目录", CatalogFailure.UNSUPPORTED.messageZh)
        val responses = listOf(
            DataPackCatalogResponse(
                status = 404,
                headers = mapOf("Content-Type" to "application/json; charset=utf-8"),
                bytes = """{"ok":false,"code":"NOT_FOUND","request_id":"req-legacy","error":{"code":"NOT_FOUND","message":"Route not found: GET /api/v1/content-packs"}}"""
                    .toByteArray(Charsets.UTF_8)
            ),
            DataPackCatalogResponse(
                status = 404,
                headers = mapOf("Content-Type" to "application/json"),
                bytes = """{"ok":false,"code":"NOT_FOUND","message":"Route not found: GET /api/v1/content-packs/haut.procedures/versions/1.0.0"}"""
                    .toByteArray(Charsets.UTF_8)
            ),
            DataPackCatalogResponse(
                status = 501,
                headers = mapOf("Content-Type" to "application/json"),
                bytes = """{"ok":false,"code":"FEATURE_NOT_ENABLED","error":{"code":"FEATURE_NOT_ENABLED","message":"Feature not enabled"}}"""
                    .toByteArray(Charsets.UTF_8)
            ),
            DataPackCatalogResponse(
                status = 501,
                headers = emptyMap(),
                bytes = ByteArray(0)
            )
        )
        for (response in responses) {
            val client = DataPackCatalogClient(school) { response }
            assertCatalogFailure(CatalogFailure.UNSUPPORTED) { client.list() }
            assertCatalogFailure(CatalogFailure.UNSUPPORTED) { client.detail(packId, version) }
        }
    }

    @Test
    fun empty404NonJson404AndBusinessMissingVersion404RemainNotFound() = runBlocking {
        val notFoundResponses = listOf(
            DataPackCatalogResponse(404, emptyMap(), ByteArray(0)),
            DataPackCatalogResponse(
                404,
                mapOf("Content-Type" to "text/html"),
                "<html><body>Route not found: GET /api/v1/content-packs</body></html>".toByteArray(Charsets.UTF_8)
            ),
            DataPackCatalogResponse(
                404,
                mapOf("Content-Type" to "application/json"),
                """{"ok":false,"code":"CONTENT_PACK_NOT_FOUND","error":{"code":"CONTENT_PACK_NOT_FOUND","message":"Content pack version not found"}}"""
                    .toByteArray(Charsets.UTF_8)
            ),
            DataPackCatalogResponse(
                404,
                mapOf("Content-Type" to "application/json"),
                """{"ok":false,"code":"NOT_FOUND","error":{"code":"NOT_FOUND","message":"Pack version 1.0.0 not found"}}"""
                    .toByteArray(Charsets.UTF_8)
            )
        )
        for (response in notFoundResponses) {
            val client = DataPackCatalogClient(school) { response }
            assertCatalogFailure(CatalogFailure.NOT_FOUND) { client.detail(packId, version) }
        }

        val unavailableClient = DataPackCatalogClient(school) {
            DataPackCatalogResponse(503, emptyMap(), ByteArray(0))
        }
        assertCatalogFailure(CatalogFailure.UNAVAILABLE) { unavailableClient.list() }
    }

    private suspend fun assertCatalogFailure(expected: CatalogFailure, block: suspend () -> Unit) {
        try {
            block()
            fail("预期抛出 CatalogException($expected)")
        } catch (actual: CatalogException) {
            assertEquals(expected, actual.failure)
        }
    }
}
