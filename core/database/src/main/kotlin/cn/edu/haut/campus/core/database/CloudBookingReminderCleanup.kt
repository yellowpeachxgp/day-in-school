package cn.edu.haut.campus.core.database

import org.json.JSONArray
import org.json.JSONObject

/** 只比对被身份提交锁保护的 Room 行；同号重登也必须产生不同的行时间戳。 */
internal data class CloudBindingStamp(val userId: String, val updatedAt: Long) {
    fun encode() = JSONObject().put("user", userId).put("updated_at", updatedAt)
}

internal fun CloudIdentityBindingEntity?.reminderBindingStamp(): CloudBindingStamp? =
    this?.let { CloudBindingStamp(it.cloudUserId, it.updatedAtEpochMillis) }

internal data class BookingReminderCancellation(
    val alarmPlanId: String,
    val notificationPlanId: String?,
    val generation: Int
)

/** 准备日志只登记本机撤销目标。Room 落盘前不得执行这些操作。 */
internal data class CloudBookingReminderCleanup(
    val generation: Long,
    val previous: CloudBindingStamp?,
    val committed: CloudBindingStamp?,
    val restoreOnRollback: Boolean,
    val cancellations: List<BookingReminderCancellation>
) {
    fun encode(): String = JSONObject()
        .put("generation", generation)
        .put("previous", previous?.encode())
        .put("committed", committed?.encode())
        .put("restore", restoreOnRollback)
        .put("cancellations", JSONArray().also { entries ->
            cancellations.forEach { cancellation ->
                entries.put(JSONObject()
                    .put("alarm_plan", cancellation.alarmPlanId)
                    .put("notification_plan", cancellation.notificationPlanId)
                    .put("generation", cancellation.generation))
            }
        }).toString()

    companion object {
        fun decode(raw: String): CloudBookingReminderCleanup {
            val record = JSONObject(raw)
            fun stamp(key: String) = record.optJSONObject(key)?.let {
                CloudBindingStamp(it.getString("user"), it.getLong("updated_at"))
            }
            val entries = record.getJSONArray("cancellations")
            return CloudBookingReminderCleanup(
                record.getLong("generation"), stamp("previous"), stamp("committed"), record.getBoolean("restore"),
                List(entries.length()) { index ->
                    val entry = entries.getJSONObject(index)
                    BookingReminderCancellation(
                        entry.getString("alarm_plan"),
                        if (entry.has("notification_plan")) entry.getString("notification_plan") else null,
                        entry.getInt("generation")
                    )
                }
            )
        }
    }
}
