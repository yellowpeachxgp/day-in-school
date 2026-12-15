/*
 * Clean-room refactored parcel parsing and deduplication engine.
 * Reference studied: ExpressAssistant (https://github.com/Halo0sama/ExpressAssistant, commit b892565502d381a58a5a2c57e6d9068e07648c7a, MIT License).
 * See THIRD_PARTY_NOTICES.md and docs/provenance/PARCEL_HUB_UPSTREAM.md.
 */
package cn.edu.haut.campus.core.campusservices

enum class ParcelAuthorityStatus(val label: String) {
    PRODUCTION_ENABLED("正式启用"),
    MANUAL_IMPORT_ONLY("仅限主动录入"),
    RESEARCH_SANDBOX_ONLY("研究中，未开放"),
    DISABLED("已停用")
}

data class ParcelProviderSpec(
    val providerId: String,
    val displayName: String,
    val authorityStatus: ParcelAuthorityStatus,
    val allowBackgroundCloudPoll: Boolean,
    val allowClientImport: Boolean,
    val sourcePriority: Int,
    val description: String
)

enum class ParcelLifecycleStatus(val wireName: String, val label: String, val rank: Int) {
    CREATED("CREATED", "已揽收", 10),
    IN_TRANSIT("IN_TRANSIT", "运输中", 20),
    OUT_FOR_DELIVERY("OUT_FOR_DELIVERY", "派送中", 30),
    EXCEPTION("EXCEPTION", "物流异常", 35),
    READY_FOR_PICKUP("READY_FOR_PICKUP", "待取件", 40),
    PICKED_UP("PICKED_UP", "已取件", 50);

    companion object {
        fun fromWire(raw: String?): ParcelLifecycleStatus =
            entries.firstOrNull { it.wireName.equals(raw, ignoreCase = true) } ?: IN_TRANSIT
    }
}

data class ExtractedPickupInfo(
    val pickupCode: String,
    val codeType: String, // SHELF_CODE | CABINET_PIN
    val stationName: String?
)

object ParcelHubEngine {

    const val UNKNOWN_STATION = "驿站待核对"
    const val LEGACY_ESTIMATE = "运输中，预计 1-2 日送达校园驿站"
    const val MANUAL = "parcel.manual"
    const val NOTIFICATION = "parcel.notification-parser"
    const val XIAOMI = "parcel.xiaomi.personal-assistant"

    // 这里登记的是实际可用的入口。插件声明、旧连接状态和手机号均不能授予查询权限。
    val PROVIDER_AUTHORITY_MATRIX: Map<String, ParcelProviderSpec> = listOf(
        ParcelProviderSpec(MANUAL, "手动录入", ParcelAuthorityStatus.MANUAL_IMPORT_ONLY,
            false, true, 80, "填写运单号、取件码、驿站和备注，可按同一运单号补全。"),
        ParcelProviderSpec(NOTIFICATION, "粘贴取件通知", ParcelAuthorityStatus.MANUAL_IMPORT_ONLY,
            false, true, 90, "只解析你主动粘贴的文字，确认后保存，不读取短信箱。"),
        ParcelProviderSpec("parcel.campus-station", "校园驿站", ParcelAuthorityStatus.DISABLED,
            false, false, 100, "仅按已保存的驿站分组，未接入实时入库通知。"),
        ParcelProviderSpec("parcel.kd100", "快递100", ParcelAuthorityStatus.DISABLED,
            false, false, 70, "未接入正式轨迹查询，物流进度请到承运方核对。"),
        ParcelProviderSpec(XIAOMI, "小米智能助理", ParcelAuthorityStatus.RESEARCH_SANDBOX_ONLY,
            false, false, 95, "未获快递查询许可。原账号可从本机移除，绑定手机号不代表获得查询许可。"),
        ParcelProviderSpec("parcel.jd.orders", "京东", ParcelAuthorityStatus.DISABLED,
            false, false, 60, "未接入京东订单。可从订单复制运单号后手动录入。"),
        ParcelProviderSpec("parcel.taobao.cainiao", "淘宝与菜鸟", ParcelAuthorityStatus.RESEARCH_SANDBOX_ONLY,
            false, false, 55, "未开放订单读取，可复制自己的取件通知后粘贴。"),
        ParcelProviderSpec("parcel.pdd.orders", "拼多多", ParcelAuthorityStatus.RESEARCH_SANDBOX_ONLY,
            false, false, 50, "未开放订单读取，可手动补全运单和取件信息。")
    ).associateBy { it.providerId }

    val syncProviders: List<ParcelProviderSpec>
        get() = PROVIDER_AUTHORITY_MATRIX.values.filter { it.authorityStatus == ParcelAuthorityStatus.PRODUCTION_ENABLED }

    val xiaomiSyncAvailable: Boolean
        get() = syncProviders.any { it.providerId == XIAOMI }

    fun requireXiaomiSync() {
        if (!xiaomiSyncAvailable) throw SecurityException("小米快递查询未开放，请手动录入或粘贴取件通知")
    }

    private val OTP_BLACKLIST_KEYWORDS = listOf(
        "验证码",
        "校验码",
        "动态码",
        "登录密码",
        "确认码",
        "verification code",
        "security code",
        "otp"
    )

    private val PICKUP_CONTEXT_KEYWORDS = listOf(
        "取件码",
        "提货码",
        "取货码",
        "凭码",
        "驿站",
        "菜鸟",
        "丰巢",
        "妈妈驿站",
        "兔喜",
        "近邻宝",
        "熊猫快收",
        "货架",
        "快递柜",
        "包裹"
    )

    private val SHELF_CODE_REGEX = Regex(
        """\b([A-Za-z0-9]{1,4}-[0-9]{1,3}-[0-9]{3,6}|[A-Za-z0-9]{1,4}-[0-9]{3,6})\b"""
    )

    private val EXPLICIT_PICKUP_REGEX = Regex(
        """(?:取件码|提货码|取货码|凭码)[:：\s是为【\[]*([A-Za-z0-9-]{4,14})[\]】]?"""
    )

    private val STATION_NAME_REGEX = Regex(
        """【([^】]{2,20}(?:驿站|丰巢|快递柜|服务中心))】|([^\s，,。！!：:]{2,20}(?:菜鸟驿站|妈妈驿站|兔喜生活|兔喜快递超市|丰巢智能柜|近邻宝))"""
    )

    private val localNumber = Regex("LOCAL[A-F0-9]{24}")

    fun isLocalNumber(number: String): Boolean = localNumber.matches(number)

    // 没有运单号时按次新建，取件码不作为包裹身份，也不进入替代编号。
    fun entryNumber(tracking: String, pickupCode: String?): String {
        if (tracking.isNotBlank()) return normalizeTrackingNumber(tracking)
        require(!pickupCode.isNullOrBlank()) { "请填写运单号或取件码" }
        return "LOCAL" + java.util.UUID.randomUUID().toString().replace("-", "").take(24).uppercase()
    }

    fun normalizeTrackingNumber(raw: String): String {
        val cleaned = raw.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
        require(cleaned.length in 6..32) {
            "运单号格式不合法（需为 6 至 32 位字母或数字）"
        }
        return cleaned
    }

    fun enforceProviderAuthority(
        providerId: String,
        isBackgroundPoll: Boolean = false,
        isProduction: Boolean = true,
        sandboxOverride: Boolean = false
    ): ParcelProviderSpec {
        val spec = PROVIDER_AUTHORITY_MATRIX[providerId]
            ?: throw SecurityException("此快递来源未接入")
        if (spec.authorityStatus == ParcelAuthorityStatus.DISABLED) {
            throw SecurityException("${spec.displayName}尚未开放，请通过手动录入补全")
        }
        if (isBackgroundPoll && !spec.allowBackgroundCloudPoll) {
            throw SecurityException("${spec.displayName}不允许后台自动查询")
        }
        if (spec.authorityStatus == ParcelAuthorityStatus.RESEARCH_SANDBOX_ONLY && (isProduction || !sandboxOverride)) {
            throw SecurityException("${spec.displayName}仅限研究，未开放查询或导入")
        }
        return spec
    }

    fun resolvePickupCodeFromText(rawText: String?): ExtractedPickupInfo? {
        if (rawText.isNullOrBlank()) return null
        val text = rawText.trim()
        val lower = text.lowercase()

        val hasOtpKeyword = OTP_BLACKLIST_KEYWORDS.any { lower.contains(it) }
        val hasPickupContext = PICKUP_CONTEXT_KEYWORDS.any { lower.contains(it) }

        if (hasOtpKeyword) {
            return null
        }

        val station = extractStationName(text)

        val shelfMatch = SHELF_CODE_REGEX.find(text)
        if (shelfMatch != null && hasPickupContext) {
            return ExtractedPickupInfo(
                pickupCode = shelfMatch.groupValues[1].uppercase(),
                codeType = "SHELF_CODE",
                stationName = station
            )
        }

        val explicitMatch = EXPLICIT_PICKUP_REGEX.find(text)
        if (explicitMatch != null) {
            val code = explicitMatch.groupValues[1].uppercase()
            return ExtractedPickupInfo(
                pickupCode = code,
                codeType = if (code.contains("-")) "SHELF_CODE" else "CABINET_PIN",
                stationName = station
            )
        }

        return null
    }

    private fun extractStationName(text: String): String? {
        val m = STATION_NAME_REGEX.find(text) ?: return null
        return (m.groupValues[1].ifBlank { m.groupValues[2] }).trim().takeIf { it.isNotEmpty() }
    }
}
