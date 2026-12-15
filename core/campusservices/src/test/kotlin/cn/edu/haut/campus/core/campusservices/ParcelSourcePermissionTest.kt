package cn.edu.haut.campus.core.campusservices

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParcelSourcePermissionTest {
    @Test
    fun onlyExplicitInputIsAvailableAndNoProviderCanPoll() {
        val matrix = ParcelHubEngine.PROVIDER_AUTHORITY_MATRIX
        assertEquals(8, matrix.size)
        val input = setOf("parcel.manual", "parcel.notification-parser")
        assertEquals(input, matrix.filterValues { it.allowClientImport }.keys)
        assertTrue(ParcelHubEngine.syncProviders.isEmpty())
        for (id in matrix.keys + "parcel.unknown") {
            assertTrue(runCatching { ParcelHubEngine.enforceProviderAuthority(id, isBackgroundPoll = true) }.isFailure)
            val result = runCatching { ParcelHubEngine.enforceProviderAuthority(id, sandboxOverride = true) }
            if (id in input) assertEquals(ParcelAuthorityStatus.MANUAL_IMPORT_ONLY, result.getOrThrow().authorityStatus)
            else assertTrue(result.exceptionOrNull() is SecurityException)
        }
        assertTrue(runCatching { XiaomiPassportClient.getLoginUrl() }.exceptionOrNull() is SecurityException)
    }

    @Test
    fun sameCodeWithoutTrackingDoesNotMergeOrEncodeTheCode() {
        val code = "A-1-2345"
        val first = ParcelHubEngine.entryNumber("", code)
        val second = ParcelHubEngine.entryNumber("  ", code)
        assertTrue(first != second)
        assertTrue(ParcelHubEngine.isLocalNumber(first))
        assertEquals(first, ParcelHubEngine.normalizeTrackingNumber(first))
        assertEquals("SF123456", ParcelHubEngine.entryNumber(" sf-123 456 ", code))
        assertTrue(runCatching { ParcelHubEngine.entryNumber(" ", "  ") }.isFailure)
        assertTrue(runCatching { ParcelHubEngine.entryNumber("??", code) }.isFailure)
    }

    @Test
    fun mixedVerificationAndPickupNoticesAreNeverImported() {
        val pickup = "【校园驿站】请凭取件码 A-1-2345 领取包裹"
        assertEquals("A-1-2345", ParcelHubEngine.resolvePickupCodeFromText(pickup)?.pickupCode)
        assertNull(ParcelHubEngine.resolvePickupCodeFromText("请勿分享登录验证码。$pickup"))
        assertNull(ParcelHubEngine.resolvePickupCodeFromText("$pickup 银行动态码"))
    }
}
