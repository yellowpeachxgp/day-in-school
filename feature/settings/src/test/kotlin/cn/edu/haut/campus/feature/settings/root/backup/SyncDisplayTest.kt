package cn.edu.haut.campus.feature.settings.root.backup

import cn.edu.haut.campus.core.vault.sync.E2eeSyncProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncDisplayTest {
    @Test
    fun timeAndStatisticsOnlyUseKnownFields() {
        assertEquals("拉取 4，应用 3，新增冲突 1，超限未同步 2",
            syncRunLabel(0, "pulled=4,applied=3,conflicts=1,oversized=2,unknown=private"))
        assertTrue(syncRunLabel(1_800_000_000_000L, "conflict-resolution=KEEP_LOCAL")
            .orEmpty().endsWith("，保留本机版本"))
        assertNull(syncRunLabel(0, "uploaded=-1,deleted=private"))
    }

    @Test
    fun localAndRemoteChoicesCanBeComparedWithoutExposingRawPayload() {
        fun payload(table: String, label: String, version: Int) = """
            {"format":"${E2eeSyncProtocol.PAYLOAD_FORMAT}","table":"$table","logicalClock":$version,
             "row":{"name":{"type":"text","value":"$label"},"pickupCode":{"type":"text","value":"private"}},
             "blobs":[{"base64":"private"}]}
        """.trimIndent()
        assertEquals("旧课程 · 版本 2", conflictExcerpt("courses", payload("courses", "旧课程", 2)))
        assertEquals("新课程 · 版本 4", conflictExcerpt("courses", payload("courses", "新课程", 4)))
        assertEquals("版本 4", conflictExcerpt("parcel_items", payload("parcel_items", "private", 4)))
        assertFalse(conflictExcerpt("courses", payload("parcel_items", "private", 4)).orEmpty().contains("private"))
        assertFalse(conflictExcerpt("courses", "private").orEmpty().contains("private"))
        assertFalse(conflictRowLabel("parcel_items", "private").contains("private"))
        assertNull(conflictExcerpt("courses", null))
    }
}
