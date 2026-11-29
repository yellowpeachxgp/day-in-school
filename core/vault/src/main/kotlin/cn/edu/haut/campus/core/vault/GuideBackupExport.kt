package cn.edu.haut.campus.core.vault

import cn.edu.haut.campus.core.guide.GuideProgressCodec
import cn.edu.haut.campus.core.guide.ProcedureMaterialProgressCodec
import cn.edu.haut.campus.core.guide.ProcedureRunSnapshot
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.SchoolAccountScope
import java.nio.charset.CharacterCodingException

/** 仅转换已冻结的手动备份。数据库、同步快照和恢复入口仍使用已有行。 */
internal fun normalizeGuideProgressForExport(
    archive: PreparedBackupArchive,
    registerBlob: (ByteArray, MutableMap<String, ByteArray>) -> BackupCell.BlobValue
): PreparedBackupArchive {
    val table = archive.tables.firstOrNull { it.policy.table == "blob_store" } ?: return archive
    val legacyRows = table.rows.mapNotNull { row ->
        readLegacyInline(row, archive)?.let { row to it }
    }
    if (legacyRows.isEmpty()) return archive

    val replacedIds = legacyRows.mapTo(hashSetOf()) { (row, _) -> row.blobId() }
    val retained = table.rows.filterNot { it.blobId() in replacedIds }
    val byId = retained.associateBy { it.blobId() }.toMutableMap()
    val materialsByOwner = retained.filter {
        it.text("ownerEntityType") == EntityType.PROCEDURE.name &&
            it.text("mimeType") == ProcedureMaterialProgressCodec.MIME_TYPE
    }.groupBy { it.text("ownerEntityId") }.mapValues { (_, rows) -> rows.toMutableList() }.toMutableMap()
    val additions = mutableListOf<BackupRow>()
    val blobs = archive.blobs.toMutableMap()

    fun addOrReuse(row: BackupRow) {
        val present = byId.putIfAbsent(row.blobId(), row)
        if (present == null) {
            additions += row
        } else if (present.cells - "createdAtEpochMs" != row.cells - "createdAtEpochMs") {
            throw BackupValidationException("办事进度备份记录标识冲突")
        }
    }

    for ((source, snapshot) in legacyRows) {
        val base = registerBlob(GuideProgressCodec.encodeProcedureRun(snapshot).toByteArray(Charsets.UTF_8), blobs)
        addOrReuse(source.rebindBlob(archive.scope, base, ProcedureMaterialProgressCodec.BASE_MIME_TYPE))

        val materials = materialsByOwner.getOrPut(source.text("ownerEntityId")) { mutableListOf() }
        val matches = materials.mapNotNull { row ->
            val payload = row.blobBytes(blobs).toString(Charsets.UTF_8)
            ProcedureMaterialProgressCodec.read(snapshot, base.sha256, payload)
        }
        if (matches.size > 1 || matches.any { it != snapshot }) {
            throw BackupValidationException("同一办事进度有多份不一致的材料记录，请保留原资料")
        }
        if (matches.isEmpty() && (snapshot.completedMaterials.isNotEmpty() || snapshot.materialNotes.isNotEmpty())) {
            val payload = ProcedureMaterialProgressCodec.encode(snapshot, base.sha256).toByteArray(Charsets.UTF_8)
            val material = source.rebindBlob(
                archive.scope, registerBlob(payload, blobs), ProcedureMaterialProgressCodec.MIME_TYPE
            )
            addOrReuse(material)
            materials += material
        }
    }

    val normalized = BackupTableData(table.policy, table.columns, mergeBlobRows(retained, additions))
    val tables = archive.tables.map { if (it === table) normalized else it }
    val referenced = hashSetOf<String>()
    tables.forEach { currentTable ->
        currentTable.rows.forEach { row ->
            row.cells.values.filterIsInstance<BackupCell.BlobValue>().forEach { referenced += it.sha256 }
        }
    }
    return PreparedBackupArchive(archive.scope, tables, blobs.filterKeys { it in referenced })
}

private fun readLegacyInline(row: BackupRow, archive: PreparedBackupArchive): ProcedureRunSnapshot? {
    val ownerId = row.text("ownerEntityId") ?: return null
    if (row.text("mimeType") != ProcedureMaterialProgressCodec.BASE_MIME_TYPE ||
        row.text("ownerEntityType") != EntityType.PROCEDURE.name ||
        !ProcedureMaterialProgressCodec.isProcedureOwner(ownerId)
    ) return null

    val content = row.blobBytes(archive.blobs)
    val snapshot = try {
        ProcedureMaterialProgressCodec.readLegacyInline(content.decodeToString(throwOnInvalidSequence = true))
    } catch (_: IllegalArgumentException) {
        throw BackupValidationException("办事进度的旧材料记录损坏，已停止备份")
    } catch (_: CharacterCodingException) {
        throw BackupValidationException("办事进度的旧材料记录编码损坏，已停止备份")
    } ?: return null
    val digest = requireNotNull(row.text("sha256"))
    if (snapshot.scope != archive.scope ||
        ownerId != ProcedureMaterialProgressCodec.ownerId(snapshot.scope, snapshot.packId, snapshot.itemId) ||
        row.blobId() != VaultBlobStore.blobIdFor(archive.scope, digest)
    ) {
        throw BackupValidationException("办事进度的身份或记录归属不匹配，已停止备份")
    }
    return snapshot
}

private fun BackupRow.rebindBlob(scope: SchoolAccountScope, blob: BackupCell.BlobValue, mimeType: String): BackupRow =
    BackupRow(cells + mapOf(
        "blobId" to BackupCell.TextValue(VaultBlobStore.blobIdFor(scope, blob.sha256)),
        "mimeType" to BackupCell.TextValue(mimeType),
        "sha256" to BackupCell.TextValue(blob.sha256),
        "byteCount" to BackupCell.LongValue(blob.byteCount),
        "content" to blob
    ))

private fun BackupRow.blobBytes(blobs: Map<String, ByteArray>): ByteArray {
    val content = cells["content"] as? BackupCell.BlobValue
        ?: throw BackupValidationException("备份中的办事进度缺少内容引用")
    return blobs[content.sha256] ?: throw BackupValidationException("备份中的办事进度缺少内容")
}

private fun BackupRow.text(column: String): String? = (cells[column] as? BackupCell.TextValue)?.value

private fun BackupRow.blobId(): String = requireNotNull(text("blobId"))

private fun mergeBlobRows(retained: List<BackupRow>, additions: List<BackupRow>): List<BackupRow> {
    val sortedAdditions = additions.sortedBy { it.blobId() }
    var next = 0
    return buildList(retained.size + additions.size) {
        // 新标识均是 ASCII，和现有 SQLite 排序归并，保留其余行的相对顺序。
        for (row in retained) {
            while (next < sortedAdditions.size && sortedAdditions[next].blobId() < row.blobId()) {
                add(sortedAdditions[next++])
            }
            add(row)
        }
        while (next < sortedAdditions.size) add(sortedAdditions[next++])
    }
}
