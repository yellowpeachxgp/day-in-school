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
    fun unnumberedEntryNeverBecomesAnUploadOrPickupUpdate() {
        val local = CloudSyncedParcelDto(
            id = "local", trackingNumber = ParcelHubEngine.entryNumber("", "A-1-2345"),
            carrierCode = "LOCAL", carrierName = "本机", status = "PICKED_UP",
            pickupCode = "A-1-2345", stationName = "本机驿站", itemTitle = "本机备注", rawNotificationText = null
        )
        val numbered = local.copy(id = "other", trackingNumber = "YT123456", carrierCode = "YT",
            carrierName = "合成快递", pickupCode = null, stationName = ParcelHubEngine.UNKNOWN_STATION,
            itemTitle = null, rawNotificationText = ParcelHubEngine.LEGACY_ESTIMATE)
        val body = org.json.JSONObject().apply { putParcelSnapshotChanges(listOf(local, numbered)) }
        for (name in listOf("parcel_upserts", "parcel_status_updates")) {
            val rows = body.getJSONArray(name)
            assertEquals(1, rows.length())
            assertEquals(numbered.trackingNumber, rows.getJSONObject(0).getString("tracking_number"))
        }
        assertTrue(listOf(local.trackingNumber, "A-1-2345", "本机", ParcelHubEngine.UNKNOWN_STATION, ParcelHubEngine.LEGACY_ESTIMATE).none { body.toString().contains(it) })
    }

    @Test
    fun mixedVerificationAndPickupNoticesAreNeverImported() {
        val pickup = "【校园驿站】请凭取件码 A-1-2345 领取包裹"
        assertEquals("A-1-2345", ParcelHubEngine.resolvePickupCodeFromText(pickup)?.pickupCode)
        assertNull(ParcelHubEngine.resolvePickupCodeFromText("请勿分享登录验证码。$pickup"))
        assertNull(ParcelHubEngine.resolvePickupCodeFromText("$pickup 银行动态码"))
    }
}
