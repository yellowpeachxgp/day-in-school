package cn.edu.haut.campus.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AiModelsAndRedactorTest {
    @Test
    fun httpsUrlRejectsPlainHttpCredentialsQueryAndFragment() {
        listOf(
            "http://provider.example/v1",
            "https://" + "user" + "@provider.example/v1",
            "https://provider.example/v1?format=json",
            "https://provider.example/v1#frag",
            "https://provider.example/v1 with-space"
        ).forEach { raw ->
            assertThrows(IllegalArgumentException::class.java) { HttpsUrl(raw) }
        }
        val valid = HttpsUrl("https://provider.example:8443/v1/")
        assertEquals("provider.example", valid.host)
    }

    @Test
    fun aiSettingsDefaultIsDisabledConfiguredOnlyWhenEndpointAndKeyAreReady() {
        val empty = AiSettings()
        assertFalse(empty.enabled)
        assertFalse(empty.configured)
        assertEquals(AiKeyStatus.NONE, empty.keyStatus)
        assertEquals(null, empty.endpoint)

        val endpoint = AiEndpoint(HttpsUrl("https://provider.example/v1"), "chat-test", supportsVision = false)
        val configured = AiSettings(endpoint, AiKeyStatus.CONFIGURED, enabled = true)
        assertTrue(configured.configured)
        assertTrue(configured.enabled)
        assertFalse(AiSettings(endpoint, AiKeyStatus.NONE, enabled = false).configured)
    }

    @Test
    fun redactorMasksStudentPhoneNationalIdAndDormWithoutRetainingOriginals() {
        val student = "202012345678"
        val phone = "13812345678"
        val nationalId = "110101199003071234"
        val dorm = "3-502"
        val input = "学号：$student，手机 $phone，身份证 $nationalId，宿舍 $dorm，请提炼通知"

        val redacted = AiLocalRedactor.redact(listOf(AiMessage(AiMessageRole.USER, input)))
        val outbound = redacted.messages.single().text

        listOf(student, phone, nationalId, dorm).forEach { original ->
            assertFalse("出站文本不得保留原文片段 $original", outbound.contains(original))
        }
        assertTrue(outbound.contains("[已脱敏:学号]"))
        assertTrue(outbound.contains("[已脱敏:手机号]"))
        assertTrue(outbound.contains("[已脱敏:身份证号]"))
        assertTrue(outbound.contains("[已脱敏:宿舍号]"))
        val kinds = redacted.redactions.map { it.kind }.toSet()
        assertEquals(
            setOf(RedactionKind.STUDENT_ID, RedactionKind.PHONE_NUMBER, RedactionKind.NATIONAL_ID, RedactionKind.DORM_ROOM),
            kinds
        )
    }

    @Test
    fun redactorMasksSeparatedAndInternationalPhoneForms() {
        val variants = listOf(
            "138-1234-5678",
            "138 1234 5678",
            "138.1234.5678",
            "138—1234—5678",
            "+8613812345678",
            "+86 138 1234 5678",
            "+86　138　1234　5678",
            "+86-138-1234-5678",
            "008613812345678",
            "0086 138 1234 5678",
            "8613812345678"
        )

        variants.forEach { phone ->
            val redacted = AiLocalRedactor.redact(
                listOf(AiMessage(AiMessageRole.USER, "联系电话：" + phone))
            )
            val outbound = redacted.messages.single().text
            val digitsOnly = phone.filter { it.isDigit() }

            assertFalse("原形态不得出站：$phone", outbound.contains(phone))
            assertFalse("归一化数字串不得出站：$digitsOnly", outbound.contains(digitsOnly))
            assertTrue(outbound.contains("[已脱敏:手机号]"))
            assertEquals(1, redacted.redactions.single { it.kind == RedactionKind.PHONE_NUMBER }.count)
        }
    }

    @Test
    fun redactorStillMasksPhoneWhenFollowedByDateOrOtherDigitsAfterWhitespace() {
        val phone = "138 1234 5678"
        val input = "电话 " + phone + " 2026年再联系"

        val redacted = AiLocalRedactor.redact(listOf(AiMessage(AiMessageRole.USER, input)))
        val outbound = redacted.messages.single().text

        assertFalse(outbound.contains(phone))
        assertFalse(outbound.contains("13812345678"))
        assertTrue(outbound.contains("[已脱敏:手机号]"))
    }

    @Test
    fun redactorDoesNotTreatIsoDateAsSeparatedPhone() {
        val benign = "日期 2026-11-29，时间 07:30"

        val redacted = AiLocalRedactor.redact(listOf(AiMessage(AiMessageRole.USER, benign)))

        assertEquals(benign, redacted.messages.single().text)
        assertTrue(redacted.redactions.none { it.kind == RedactionKind.PHONE_NUMBER })
    }

    @Test
    fun redactionPreviewStoresOnlyKindsAndCounts() {
        val redacted = AiLocalRedactor.redact(
            listOf(AiMessage(AiMessageRole.USER, "电话 13812345678，再写一次 13812345678"))
        )

        val phone = redacted.redactions.single { it.kind == RedactionKind.PHONE_NUMBER }
        assertEquals(2, phone.count)
        assertFalse(redacted.redactions.toString().contains("13812345678"))
    }
}
