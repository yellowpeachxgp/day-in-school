package cn.edu.haut.campus.core.community

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

/**
 * Line-oriented structural extraction of the checked-in OpenAPI copy. The test intentionally reads
 * the authoritative YAML text instead of duplicating a generated manifest: adding, renaming, or
 * flipping a W4 community operation in contracts/ immediately breaks this structural parity test.
 * It intentionally does not claim field-level schema parity; typed request validation is covered separately.
 */
class CommunityContractParityTest {
    private data class ContractOperation(
        val operationId: String,
        val method: String,
        val path: String,
        val requestSchema: String?,
        val successEnvelopes: Set<String>,
        val idempotencyRequired: Boolean,
        val status: String,
    )

    @Test
    fun handwrittenOperationTableHasStructuralParityWithOpenApi() {
        val yaml = Files.readString(Path.of("contracts/openapi/cloud-v1.yaml"))
        // CT-J23 在首份权威契约中为 planned。排班接口也逐项比对，不把计划状态当作上线证明。
        val active = extractCommunityOperations(yaml)
        val plannedShifts = extractCommunityOperations(yaml, setOf("planned"))
            .filterValues { "/shifts" in it.path }
        val contractOperations = active + plannedShifts
        val localOperations = CommunityOperation.all.associateBy { it.operationId }

        assertEquals("structural parity: contract operation ids must match handwritten client ids", contractOperations.keys, localOperations.keys)
        assertEquals("structural parity: community contract operation count", contractOperations.size, localOperations.size)

        for ((operationId, contract) in contractOperations) {
            val local = requireNotNull(localOperations[operationId])
            assertEquals(operationId + " method", contract.method, local.method)
            assertEquals(operationId + " path", contract.path, local.pathTemplate)
            assertEquals(operationId + " request schema", contract.requestSchema, local.requestSchema)
            assertEquals(
                operationId + " must have exactly one 2xx envelope shape",
                setOf(contract.successEnvelopes.single()),
                contract.successEnvelopes,
            )
            assertEquals(operationId + " success envelope", contract.successEnvelopes.single(), local.successEnvelope)
            assertEquals(operationId + " idempotency", contract.idempotencyRequired, local.idempotencyRequired)
            if (operationId in plannedShifts) {
                assertEquals(CommunityFeature.SHIFTS, local.feature)
                assertEquals("planned", contract.status)
            } else assertEquals(operationId + " runtime status", "active", contract.status)
        }
    }

    @Test
    fun pollListActiveContractIsInHandwrittenClient() {
        val activeOperations = extractCommunityOperations(Files.readString(Path.of("contracts/openapi/cloud-v1.yaml")))

        val operation = activeOperations.getValue("listGroupPolls")
        assertEquals("GET", operation.method)
        assertEquals("/api/v1/groups/{groupId}/polls", operation.path)
        assertEquals(null, operation.requestSchema)
        assertEquals(setOf("GroupPollListEnvelope"), operation.successEnvelopes)
        assertTrue(!operation.idempotencyRequired)

        val local = requireNotNull(CommunityOperation.byOperationId("listGroupPolls"))
        assertEquals(CommunityOperation.LIST_GROUP_POLLS, local)
        assertTrue(local.readOnly)
        assertTrue(!local.offlineCacheAllowed)
    }

    @Test
    fun offlineCacheWhitelistIsExactlyGroupMetadataSnapshots() {
        assertEquals(
            setOf("listGroups", "getGroup"),
            CommunityOperation.all.filter { it.offlineCacheAllowed }.map { it.operationId }.toSet(),
        )
    }

    @Test
    fun everyWriteOperationRequiresIdempotencyAndEveryGetIsReadOnly() {
        for (operation in CommunityOperation.all) {
            if (operation.method == "GET") {
                assertTrue(operation.operationId + " GET must be cache-readable", operation.readOnly)
                assertTrue(operation.operationId + " GET must not require idempotency", !operation.idempotencyRequired)
            }
            if (operation.method in setOf("POST", "PUT", "PATCH", "DELETE")) {
                assertTrue(operation.operationId + " write/query operation must require idempotency", operation.idempotencyRequired)
            }
        }
    }

    private fun extractCommunityOperations(
        yaml: String,
        includedStatuses: Set<String> = setOf("active"),
    ): Map<String, ContractOperation> {
        val operations = linkedMapOf<String, ContractOperation>()
        var currentPath: String? = null
        var currentMethod: String? = null
        var operationId: String? = null
        var requestSchema: String? = null
        var idempotencyRequired = false
        var status: String? = null
        var insideRequestBody = false
        var insideResponses = false
        var currentStatusCode: String? = null
        val successEnvelopes = linkedSetOf<String>()

        fun resetOperationState() {
            operationId = null
            requestSchema = null
            idempotencyRequired = false
            status = null
            insideRequestBody = false
            insideResponses = false
            currentStatusCode = null
            successEnvelopes.clear()
        }

        fun flush() {
            val oid = operationId
            val method = currentMethod
            val path = currentPath
            if (
                oid != null && method != null && path != null &&
                isCommunityPath(path) && (status ?: "") in includedStatuses
            ) {
                operations[oid] = ContractOperation(
                    operationId = oid,
                    method = method.uppercase(),
                    path = path,
                    requestSchema = requestSchema,
                    successEnvelopes = successEnvelopes.toSet(),
                    idempotencyRequired = idempotencyRequired,
                    status = status ?: "",
                )
            }
        }

        resetOperationState()
        yaml.lines().forEach { line ->
            val pathMatch = Regex("^  (/api/v1\\S*):").find(line)
            if (pathMatch != null) {
                flush()
                currentPath = pathMatch.groupValues[1]
                currentMethod = null
                resetOperationState()
                return@forEach
            }

            val methodMatch = Regex("^    (get|post|put|patch|delete):\\s*$").find(line)
            if (methodMatch != null) {
                flush()
                currentMethod = methodMatch.groupValues[1]
                resetOperationState()
                return@forEach
            }
            if (currentMethod == null) return@forEach

            val trimmed = line.trim()
            when {
                trimmed.startsWith("operationId: ") -> operationId = trimmed.removePrefix("operationId: ").trim()
                trimmed.startsWith("x-dis-status: ") -> status = trimmed.removePrefix("x-dis-status: ").trim()
                trimmed.startsWith("x-dis-idempotency: ") -> idempotencyRequired = trimmed.endsWith("required")
                trimmed == "requestBody:" -> {
                    insideRequestBody = true
                    insideResponses = false
                    currentStatusCode = null
                }
                trimmed == "responses:" -> {
                    insideRequestBody = false
                    insideResponses = true
                    currentStatusCode = null
                }
            }

            if (insideRequestBody && requestSchema == null) {
                extractSchemaRef(trimmed)?.let { requestSchema = it }
            }
            if (insideResponses) {
                val statusMatch = Regex("^'(\\d{3})':").find(trimmed)
                if (statusMatch != null) currentStatusCode = statusMatch.groupValues[1]
                if (currentStatusCode?.startsWith("2") == true) {
                    extractSchemaRef(trimmed)?.let { successEnvelopes += it }
                }
            }
        }
        flush()
        return operations
    }

    private fun extractSchemaRef(trimmedLine: String): String? {
        val prefix = '$'.toString() + "ref: '#/components/schemas/"
        if (!trimmedLine.startsWith(prefix) || !trimmedLine.endsWith("'")) return null
        return trimmedLine.removePrefix(prefix).removeSuffix("'").takeIf { it.isNotBlank() }
    }

    private fun isCommunityPath(path: String): Boolean = listOf(
        "/groups",
        "/group-invites",
        "/polls",
        "/ledger",
        "/settlements",
        "/rotas",
        "/duty",
        "/repairs",
        "/places",
        "/place-reports",
        "/place-report-flags",
    ).any { path.contains(it) }
}
