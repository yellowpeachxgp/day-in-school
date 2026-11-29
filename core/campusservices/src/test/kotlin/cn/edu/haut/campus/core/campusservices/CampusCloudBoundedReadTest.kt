package cn.edu.haut.campus.core.campusservices

import java.io.ByteArrayInputStream
import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CampusCloudBoundedReadTest {
    @Test
    fun acceptsTheExactByteBudget() {
        val content = ByteArray(8193) { it.toByte() }
        assertArrayEquals(content, readBoundedCloudResponse(ByteArrayInputStream(content), content.size) {})
    }

    @Test
    fun stopsAfterTheFirstByteOutsideTheBudget() {
        val input = ByteArrayInputStream(ByteArray(20_000))
        assertThrows(IOException::class.java) { readBoundedCloudResponse(input, 8193) {} }
        assertEquals(20_000 - 8194, input.available())
    }
}
