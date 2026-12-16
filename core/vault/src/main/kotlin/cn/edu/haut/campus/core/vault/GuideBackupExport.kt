package cn.edu.haut.campus.core.vault

import cn.edu.haut.campus.core.guide.GuidePersonalRecordCodec
import cn.edu.haut.campus.core.guide.GuideProgressCodec
import cn.edu.haut.campus.core.guide.OpportunityProgressSnapshot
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
    val timedRows = legacyTimedOpportunities(table.rows, archive)
    if (legacyRows.isEmpty() && timedRows.isEmpty()) return archive

    val replacedIds = legacyRows.mapTo(hashSetOf()) { (row, _) -> row.blobId() }
    timedRows.forEach { (base, personal, _) ->
        replacedIds += base.blobId()
        replacedIds += personal.blobId()
    }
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
            throw BackupValidationException("指南进度备份记录标识冲突")
        }
    }

    for ((source, extra, snapshot) in timedRows) {
        val base = registerBlob(GuidePersonalRecordCodec.encodeOpportunityBase(snapshot).toByteArray(Charsets.UTF_8), blobs)
        val personal = requireNotNull(GuidePersonalRecordCodec.encodeOpportunityPersonal(snapshot, base.sha256))
        addOrReuse(source.rebindBlob(archive.scope, base, ProcedureMaterialProgressCodec.BASE_MIME_TYPE))
        val attachment = registerBlob(personal.toByteArray(Charsets.UTF_8), blobs)
        addOrReuse(extra.rebindBlob(archive.scope, attachment, GuidePersonalRecordCodec.MIME_TYPE))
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

// 早期候选把限时勾选留在基础记录中。无需先编辑申请，直接导出也应保护旧读端。
private fun legacyTimedOpportunities(
    rows: List<BackupRow>,
    archive: PreparedBackupArchive
): List<Triple<BackupRow, BackupRow, OpportunityProgressSnapshot>> {
    val opportunities = rows.filter { it.text("ownerEntityType") == EntityType.OPPORTUNITY.name }
    val extras = opportunities.filter { it.text("mimeType") == GuidePersonalRecordCodec.MIME_TYPE }
        .groupBy { it.text("ownerEntityId") }
    return opportunities.flatMap { row ->
        if (row.text("mimeType") != ProcedureMaterialProgressCodec.BASE_MIME_TYPE) return@flatMap emptyList()
        val owner = row.text("ownerEntityId") ?: return@flatMap emptyList()
        val candidates = extras[owner] ?: return@flatMap emptyList()
        val digest = requireNotNull(row.text("sha256"))
        val base = try {
            GuideProgressCodec.decodeOpportunityProgress(row.blobBytes(archive.blobs).decodeToString(throwOnInvalidSequence = true))
        } catch (_: IllegalArgumentException) {
            throw BackupValidationException("申请进度的基础记录损坏，已停止备份")
        } catch (_: CharacterCodingException) {
            throw BackupValidationException("申请进度的基础记录编码损坏，已停止备份")
        }
        val matches = candidates.mapNotNull { extra ->
            val snapshot = GuidePersonalRecordCodec.attachOpportunityPersonal(
                base, digest, extra.blobBytes(archive.blobs).toString(Charsets.UTF_8)
            ) ?: return@mapNotNull null
            Triple(row, extra, snapshot)
        }
        // 同一基础记录的所有有效分支一起转换，不能只保留其中一份个人步骤。
        val needsSplit = matches.any { (_, _, snapshot) ->
            base.completedMaterials.keys.any { snapshot.personal?.versions?.get(it)?.validUntil != null }
        }
        if (!needsSplit) return@flatMap emptyList()
        if (base.scope != archive.scope ||
            owner != GuidePersonalRecordCodec.opportunityOwnerId(base.scope, base.packId, base.itemId) ||
            row.blobId() != VaultBlobStore.blobIdFor(archive.scope, digest)
        ) throw BackupValidationException("申请进度的身份或记录归属不匹配，已停止备份")
        matches
    }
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
