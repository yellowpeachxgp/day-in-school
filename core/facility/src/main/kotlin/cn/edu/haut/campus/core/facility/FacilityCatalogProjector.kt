package cn.edu.haut.campus.core.facility

import cn.edu.haut.campus.core.campusgraph.BuildingNode
import cn.edu.haut.campus.core.campusgraph.CampusGraphFacilityKind
import cn.edu.haut.campus.core.campusgraph.CampusGraphSnapshot
import cn.edu.haut.campus.core.campusgraph.FacilityNode
import cn.edu.haut.campus.core.campusgraph.FloorNode
import cn.edu.haut.campus.core.campusgraph.RoomNode
import java.time.LocalDate
import java.util.Locale

/** Campus Graph → 设施雷达目录投影。只读取图事实，不补充未核验的价格、支付或实时能力。 */
class FacilityCatalogProjector {

    fun project(snapshot: CampusGraphSnapshot): List<FacilityCatalogEntry> =
        snapshot.facilities().map { facility -> projectFacility(snapshot, facility) }

    fun projectFacility(
        snapshot: CampusGraphSnapshot?,
        facility: FacilityNode,
        asOf: LocalDate? = null
    ): FacilityCatalogEntry {
        val building = facility.buildingRef?.let { snapshot?.entity(it) as? BuildingNode }
        val floor = facility.floorRef?.let { snapshot?.entity(it) as? FloorNode }
        val room = facility.roomRef?.let { snapshot?.entity(it) as? RoomNode }
        val campus = snapshot?.campus(facility.ref.campusId)
        val typeKey = normalizeTypeKey(facility.attributes["facilityType"]) ?: defaultTypeKey(facility.kind)
        val capabilities = linkedSetOf<String>()
        capabilities += splitCapabilities(facility.attributes["capabilities"])
        capabilities += inherentCapabilities(typeKey)
        val instructions = firstText(
            facility.attributes["instructions"],
            facility.attributes["accessNotes"],
            facility.attributes["summary"],
        )?.let(::unescapeGraphText)
        val locationLabel = listOfNotNull(
            campus?.name,
            building?.name,
            floor?.floorLabel?.let { it + "层" },
            room?.name,
        ).distinct().joinToString(" · ").ifBlank { "位置待补充" }
        return FacilityCatalogEntry(
            placeRef = facility.ref.id,
            name = facility.name,
            typeKey = typeKey,
            typeLabel = typeLabel(typeKey, facility.kind),
            campusId = facility.ref.campusId.value,
            campusName = campus?.name,
            buildingName = building?.name,
            floorLabel = floor?.floorLabel,
            roomName = room?.name,
            locationLabel = locationLabel,
            location = facility.location ?: room?.location ?: building?.location,
            openingHours = facility.openingHours,
            capabilities = capabilities,
            priceLabel = firstText(facility.attributes["priceLabel"], facility.attributes["price"], facility.attributes["priceText"]),
            paymentLabel = firstText(facility.attributes["paymentMethods"], facility.attributes["payment"], facility.attributes["paymentLabel"]),
            instructions = instructions,
            catalogItemCount = facility.catalogItems.size,
            provenance = facility.provenance,
            catalogVersion = facility.attributes["datapackVersion"],
            catalogWarning = if (asOf != null && facility.provenance.reviewBy?.isBefore(asOf) == true) {
                "该设施已过复核期，仅供参考"
            } else null,
            buildingRef = facility.buildingRef?.id,
        )
    }

    private fun defaultTypeKey(kind: CampusGraphFacilityKind): String = when (kind) {
        CampusGraphFacilityKind.DINING -> "dining"
        CampusGraphFacilityKind.STUDY -> "study"
        CampusGraphFacilityKind.MEDICAL -> "medical"
        CampusGraphFacilityKind.PHARMACY -> "pharmacy"
        CampusGraphFacilityKind.EXPRESS -> "express"
        CampusGraphFacilityKind.CLUB_VENUE -> "club-venue"
        CampusGraphFacilityKind.LIBRARY -> "library"
        CampusGraphFacilityKind.SPORTS -> "sports"
        CampusGraphFacilityKind.SERVICE_DESK -> "service-desk"
        CampusGraphFacilityKind.OTHER -> "other"
    }

    private fun normalizeTypeKey(raw: String?): String? {
        val normalized = raw?.trim()?.lowercase(Locale.ROOT)?.replace('_', '-')?.takeIf { it.isNotBlank() } ?: return null
        return when (normalized) {
            "washing-machine", "washer", "laundry", "laundry-washer" -> "washer"
            "dryer", "drying-machine", "laundry-dryer" -> "dryer"
            "print", "printer", "print-station" -> "printer"
            "water", "water-dispenser", "drinking-water", "drinking-water-station" -> "water-dispenser"
            "bike-charger", "bicycle-charger", "bike-charging", "bicycle-charging", "charging-point" -> "bike-charger"
            "club", "clubvenue" -> "club-venue"
            "office" -> "service-desk"
            else -> normalized
        }
    }

    private fun typeLabel(typeKey: String, kind: CampusGraphFacilityKind): String = when (typeKey) {
        "washer" -> "洗衣机"
        "dryer" -> "烘干机"
        "printer" -> "打印机"
        "water-dispenser" -> "饮水机"
        "bike-charger" -> "自行车充电点"
        "dining" -> "餐饮"
        "study" -> "学习空间"
        "medical" -> "医疗"
        "pharmacy" -> "药房"
        "express" -> "快递"
        "club-venue" -> "社团场地"
        "library" -> "图书馆"
        "sports" -> "体育设施"
        "service-desk" -> "服务窗口"
        else -> when (kind) {
            CampusGraphFacilityKind.OTHER -> if (typeKey == "other") "其他设施" else typeKey
            else -> defaultTypeLabel(kind)
        }
    }

    private fun defaultTypeLabel(kind: CampusGraphFacilityKind): String = when (kind) {
        CampusGraphFacilityKind.DINING -> "餐饮"
        CampusGraphFacilityKind.STUDY -> "学习空间"
        CampusGraphFacilityKind.MEDICAL -> "医疗"
        CampusGraphFacilityKind.PHARMACY -> "药房"
        CampusGraphFacilityKind.EXPRESS -> "快递"
        CampusGraphFacilityKind.CLUB_VENUE -> "社团场地"
        CampusGraphFacilityKind.LIBRARY -> "图书馆"
        CampusGraphFacilityKind.SPORTS -> "体育设施"
        CampusGraphFacilityKind.SERVICE_DESK -> "服务窗口"
        CampusGraphFacilityKind.OTHER -> "其他设施"
    }

    private fun splitCapabilities(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(Regex("[,，;；\\s]+"))
            .map { it.trim().lowercase(Locale.ROOT).replace('_', '-') }
            .filter { it.isNotBlank() }
            .toSet()
    }

    /** 类型自身表达的用途可以参与筛选；彩色/双面/接口数量等能力绝不按类型默认真。 */
    private fun inherentCapabilities(typeKey: String): Set<String> = when (typeKey) {
        "washer" -> setOf("laundry")
        "dryer" -> setOf("drying")
        "water-dispenser" -> setOf("drinking-water")
        "bike-charger" -> setOf("bike-charging")
        else -> emptySet()
    }

    private fun firstText(vararg values: String?): String? =
        values.firstOrNull { !it.isNullOrBlank() }?.trim()

    companion object {
        /** Facility 能力筛选的常用标签；未知能力键仍原样保留，不在内核伪造语义。 */
        fun capabilityLabel(key: String): String = when (key) {
            "color-printing", "color-print" -> "彩色打印"
            "duplex-printing", "duplex" -> "双面打印"
            "laundry" -> "洗衣"
            "drying" -> "烘干"
            "drinking-water" -> "饮用水"
            "hot-water" -> "热水"
            "bike-charging" -> "自行车充电"
            "usb-charging" -> "USB 充电"
            "mobile-payment" -> "移动支付"
            "card-payment" -> "刷卡支付"
            "coin-payment" -> "投币"
            "accessible" -> "无障碍"
            else -> key
        }

        /** DisDatapackCampusGraphDecoder 为图属性做的可逆控制字符转义，这里只在展示边界还原。 */
        fun unescapeGraphText(raw: String): String {
            val out = StringBuilder(raw.length)
            var index = 0
            while (index < raw.length) {
                val ch = raw[index]
                if (ch != '\\' || index + 1 >= raw.length) {
                    out.append(ch)
                    index++
                    continue
                }
                when (raw[index + 1]) {
                    '\\' -> { out.append('\\'); index += 2 }
                    'n' -> { out.append('\n'); index += 2 }
                    'r' -> { out.append('\r'); index += 2 }
                    't' -> { out.append('\t'); index += 2 }
                    'u' -> {
                        if (index + 5 < raw.length) {
                            val hex = raw.substring(index + 2, index + 6)
                            val code = hex.toIntOrNull(16)
                            if (code != null) {
                                out.append(code.toChar())
                                index += 6
                            } else {
                                out.append("\\u")
                                index += 2
                            }
                        } else {
                            out.append("\\u")
                            index += 2
                        }
                    }
                    else -> { out.append(raw[index + 1]); index += 2 }
                }
            }
            return out.toString()
        }
    }
}
