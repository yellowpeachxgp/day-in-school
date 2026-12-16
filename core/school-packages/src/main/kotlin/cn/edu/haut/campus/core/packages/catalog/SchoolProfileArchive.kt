package cn.edu.haut.campus.core.packages.catalog

import cn.edu.haut.campus.core.model.AcademicProtocolFamily
import cn.edu.haut.campus.core.model.AcademicSystemProfile
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.CampusProfile
import cn.edu.haut.campus.core.model.CapabilityEvidence
import cn.edu.haut.campus.core.model.CapabilityKind
import cn.edu.haut.campus.core.model.CapabilityStatus
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.SchoolProfile
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.packages.bundle.PackageBundle
import cn.edu.haut.campus.core.packages.install.HostEnvironment
import cn.edu.haut.campus.core.packages.install.InstallOutcome
import cn.edu.haut.campus.core.packages.install.InstallRequest
import cn.edu.haut.campus.core.packages.install.InstallScope
import cn.edu.haut.campus.core.packages.install.PackageInstaller
import cn.edu.haut.campus.core.packages.manifest.PackageType
import java.time.ZoneId
import java.util.Base64

/** 单校离线资料。坐标为示意图百分比，绝不是 GPS 或导航数据。 */
data class SchoolLandmark(val label: String, val x: Int, val y: Int)

class SchoolProfileArchive internal constructor(
    val entry: CatalogEntry,
    val publisher: String,
    val serviceGuide: String?,
    val landmarks: List<SchoolLandmark>,
    val digest: String,
    internal val document: JsonValue.Obj
) {
    val school get() = entry.school
    val packageId get() = checkNotNull(entry.packageId)
    val version get() = checkNotNull(entry.packageVersion)

    companion object {
        const val MAX_BYTES = 128 * 1024
        private val reads = setOf(
            CapabilityKind.ACADEMIC_TERMS_READ, CapabilityKind.ACADEMIC_CALENDAR_READ,
            CapabilityKind.TIMETABLE_READ, CapabilityKind.GRADES_READ, CapabilityKind.EXAMS_READ,
            CapabilityKind.SELECTION_QUERY
        )

        /** 传输外壳只携带清单、签名和一个签名覆盖的文件，不接受来源地址或包内信任根。 */
        internal fun install(document: JsonValue.Obj, host: HostEnvironment, installer: PackageInstaller): SchoolProfileArchive {
            require(document.fields.keys == setOf("manifest", "profile", "signature"))
            val data = checkNotNull(document.obj("profile")?.asObjOrNull)
            val schoolId = SchoolId(data.text("schoolId"))
            val provider = data.text("provider")
            val request = InstallRequest(
                manifestBytes = Json.canonical(checkNotNull(document.obj("manifest"))).toByteArray(),
                bundle = PackageBundle.ofContents(mapOf("profile/school.json" to Json.canonical(data).toByteArray())),
                signature = Base64.getDecoder().decode(checkNotNull(document.str("signature"))),
                scope = InstallScope(schoolId, provider),
                host = host
            )
            val result = installer.install(request)
            require(result is InstallOutcome.Installed) { "学校包验签、权限或宿主兼容性检查未通过" }
            val manifest = result.active.manifest
            require(manifest.type == PackageType.SCHOOL_PROFILE && manifest.targets.single().schoolId == schoolId)
            require(manifest.targets.single().provider == provider && manifest.permissions.isEmpty())
            require(manifest.verification.level == VerificationLevel.UNVERIFIED)
            require(manifest.capabilities.all { it in reads || it == CapabilityKind.CAMPUS_MAP })
            require(data.fields.keys.all {
                it in setOf("schoolId", "displayName", "aliases", "campuses", "provider", "protocol", "guide", "landmarks")
            })
            val campuses = checkNotNull(data.arr("campuses")).also { require(it.size in 1..16) }.mapIndexed { index, row ->
                require(row.asObjOrNull?.fields?.keys == setOf("id", "name", "timeZone"))
                CampusProfile(
                    id = CampusId(row.text("id")), name = row.text("name"),
                    timeZone = ZoneId.of(row.text("timeZone")), isPrimary = index == 0
                )
            }
            val points = data.arr("landmarks").orEmpty().also { require(it.size <= 30) }.map { row ->
                require(row.asObjOrNull?.fields?.keys == setOf("label", "x", "y"))
                SchoolLandmark(row.text("label"), row.percent("x"), row.percent("y"))
            }
            require((CapabilityKind.CAMPUS_MAP in manifest.capabilities) == points.isNotEmpty())
            val evidence = CapabilityEvidence(
                level = VerificationLevel.UNVERIFIED, evidenceId = result.manifestDigest,
                sourceReference = manifest.id + "@" + manifest.version.value,
                note = "签名离线资料，未经学校核验，不提供在线登录或提交"
            )
            val system = AcademicSystemProfile(
                providerId = provider, protocolFamily = AcademicProtocolFamily.valueOf(data.text("protocol")),
                baseUrl = "", allowOrigins = emptySet(), sourceReference = evidence.sourceReference,
                capabilityStatuses = manifest.capabilities.intersect(reads).associateWith { kind ->
                    CapabilityStatus(kind, providerSupports = true, evidence = evidence)
                }
            )
            val profile = SchoolProfile(
                id = schoolId, displayName = data.text("displayName"),
                aliases = data.arr("aliases").orEmpty().also { require(it.size <= 16) }.map {
                    checkNotNull(it.stringOrNull()).also { name -> require(name.isNotBlank() && name.length <= 80) }
                },
                campuses = campuses, academicSystems = listOf(system), verification = evidence
            )
            return SchoolProfileArchive(
                CatalogEntry(profile, manifest.id, manifest.version), manifest.publisher,
                data.obj("guide")?.let { data.text("guide", 400) }, points, result.manifestDigest, document
            )
        }

        private fun JsonValue.text(key: String, max: Int = 80) = checkNotNull(str(key)).also {
            require(it.isNotBlank() && it.length <= max && it == it.trim() && it.none(Char::isISOControl))
        }

        private fun JsonValue.percent(key: String) =
            checkNotNull((obj(key) as? JsonValue.Num)?.literal?.toIntOrNull()).also { require(it in 0..100) }
    }
}
