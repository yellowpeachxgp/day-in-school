package cn.edu.haut.campus.widget.today

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.CloudLoginScope
import cn.edu.haut.campus.core.database.ParcelHubRepository
import cn.edu.haut.campus.core.database.ParcelItemEntity
import cn.edu.haut.campus.core.database.isInTransitUi
import cn.edu.haut.campus.core.database.isPendingPickup
import cn.edu.haut.campus.core.model.WidgetType
import cn.edu.haut.campus.widget.common.ScheduleSnapshotUseCase
import cn.edu.haut.campus.widget.common.WidgetDisplayStyle
import cn.edu.haut.campus.widget.common.WidgetRefreshCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class ParcelAppWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                for (id in appWidgetIds) {
                    val options = appWidgetManager.getAppWidgetOptions(id)
                    updateWidget(context, appWidgetManager, id, options)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                updateWidget(context, appWidgetManager, appWidgetId, newOptions)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == WidgetRefreshCoordinator.ACTION_REFRESH_ALL_WIDGETS ||
            intent.action == Intent.ACTION_DATE_CHANGED ||
            intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ParcelAppWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                onUpdate(context, manager, ids)
            }
        }
    }

    companion object {
        private fun String?.cleanWidgetText(): String? {
            val trimmed = this?.trim() ?: return null
            if (trimmed.isEmpty()) return null
            val lower = trimmed.lowercase()
            if (lower == "null" || lower == "undefined" || lower == "none" || lower == "nil") return null
            val cleaned = trimmed
                .replace(Regex("(?i)\\s*·\\s*null\\b"), "")
                .replace(Regex("(?i)\\bnull\\s*·\\s*"), "")
                .trim()
            if (cleaned.isEmpty() || cleaned.equals("null", ignoreCase = true)) return null
            return cleaned
        }

        private fun failureViews(context: Context, widgetId: Int): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_parcel_pickup_4x2)
            views.setTextViewText(R.id.tv_parcel_header, "校园快递")
            views.setTextViewText(R.id.tv_parcel_count_badge, "待重试")
            views.setTextViewText(R.id.tv_parcel_station, "暂时无法获取包裹")
            views.setTextViewText(R.id.tv_parcel_code_main, "读取失败")
            views.setTextViewText(R.id.tv_parcel_meta_main, "点击重新读取")
            views.setContentDescription(R.id.parcel_widget_root, "快递读取失败，点击重试")
            views.setContentDescription(R.id.tv_parcel_count_badge, "待重试")
            views.setContentDescription(R.id.tv_parcel_code_main, "读取失败")
            // 宿主可能复用旧布局，隐藏前也要清掉原取件码和读屏描述。
            views.setViewVisibility(R.id.layout_parcel_secondary, View.GONE)
            views.setContentDescription(R.id.layout_parcel_sub_1, "")
            views.setContentDescription(R.id.layout_parcel_sub_2, "")
            views.setTextViewText(R.id.tv_parcel_sub_1_code, "")
            views.setTextViewText(R.id.tv_parcel_sub_1_desc, "")
            views.setTextViewText(R.id.tv_parcel_sub_2_code, "")
            views.setTextViewText(R.id.tv_parcel_sub_2_desc, "")
            val retry = Intent(context, ParcelAppWidgetProvider::class.java)
                .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(widgetId))
            views.setOnClickPendingIntent(
                R.id.parcel_widget_root,
                PendingIntent.getBroadcast(context, widgetId, retry, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            )
            return views
        }

        suspend fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            options: Bundle?,
            readParcels: suspend (ParcelHubRepository) -> List<ParcelItemEntity> = { it.parcelItemsFlow.first() }
        ) {
            val coordinator = AccountSessionCoordinator.getInstance(context)
            val snapshot = try {
                ScheduleSnapshotUseCase.loadForWidget(
                    context = context,
                    appWidgetId = appWidgetId,
                    defaultType = WidgetType.PARCEL_4X2
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                val owner = coordinator.currentSnapshot()
                if (owner == null) {
                    WidgetRefreshCoordinator.showSwitching(context, intArrayOf(appWidgetId))
                } else {
                    coordinator.withActiveSession(owner.profileId, owner.generation) {
                        appWidgetManager.updateAppWidget(appWidgetId, failureViews(context, appWidgetId))
                    }
                }
                return
            }
            val active = coordinator.currentSnapshot()
            if (snapshot == null || active == null ||
                snapshot.profileId != active.profileId || snapshot.generation != active.generation
            ) {
                WidgetRefreshCoordinator.showSwitching(context, intArrayOf(appWidgetId))
                return
            }
            suspend fun showReadFailure() {
                // 只在原档案会话内清除旧取件码。失败占位不含包裹内容，不依赖云身份可用。
                coordinator.withActiveSession(snapshot.profileId, snapshot.generation) {
                    appWidgetManager.updateAppWidget(appWidgetId, failureViews(context, appWidgetId))
                }
            }

            val cloudGeneration: Long
            val allParcels = try {
                val owner = active.repository.cloudIdentityRepository.captureCloudLoginScope()
                cloudGeneration = owner.cloudGeneration
                // 身份提交中，快递数据流会暂时封闭并返回空列表。不能据此宣称用户无件。
                if (owner != CloudLoginScope(snapshot.profileId, snapshot.generation, cloudGeneration)) {
                    showReadFailure()
                    return
                }
                readParcels(active.repository.parcelHubRepository)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                showReadFailure()
                return
            }
            val pending = allParcels.filter { it.isPendingPickup() }
            val views = RemoteViews(context.packageName, R.layout.widget_parcel_pickup_4x2)
            val minWidthDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 260) ?: 260
            val minHeightDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
                ?.takeIf { it > 0 } ?: Int.MAX_VALUE
            val largeFont = WidgetDisplayStyle.isLargeFont(context)
            val hideSecondary = minWidthDp < 210 || (largeFont && minHeightDp < 240)
            views.setViewVisibility(
                R.id.layout_parcel_secondary,
                if (hideSecondary) View.GONE else View.VISIBLE
            )
            val density = context.resources.displayMetrics.density
            if (largeFont) {
                val rootH = (10 * density).roundToInt()
                val rootV = (4 * density).roundToInt()
                val cardH = (10 * density).roundToInt()
                val cardV = (2 * density).roundToInt()
                views.setViewPadding(R.id.parcel_widget_root, rootH, rootV, rootH, rootV)
                views.setViewPadding(R.id.layout_parcel_primary, cardH, cardV, cardH, cardV)
                views.setViewLayoutMargin(
                    R.id.layout_parcel_body, RemoteViews.MARGIN_TOP,
                    2f, TypedValue.COMPLEX_UNIT_DIP
                )
                views.setViewLayoutMargin(
                    R.id.tv_parcel_code_main, RemoteViews.MARGIN_TOP,
                    1f, TypedValue.COMPLEX_UNIT_DIP
                )
                views.setViewLayoutMargin(
                    R.id.tv_parcel_meta_main, RemoteViews.MARGIN_TOP,
                    1f, TypedValue.COMPLEX_UNIT_DIP
                )
                views.setTextViewTextSize(
                    R.id.tv_parcel_header, TypedValue.COMPLEX_UNIT_SP,
                    WidgetDisplayStyle.cappedLargeFontSp(context, 12.5f, 20f)
                )
                views.setTextViewTextSize(
                    R.id.tv_parcel_count_badge, TypedValue.COMPLEX_UNIT_SP,
                    WidgetDisplayStyle.cappedLargeFontSp(context, 11f, 17f)
                )
                views.setTextViewTextSize(
                    R.id.tv_parcel_station, TypedValue.COMPLEX_UNIT_SP,
                    WidgetDisplayStyle.cappedLargeFontSp(context, 10.5f, 17f)
                )
                views.setTextViewTextSize(
                    R.id.tv_parcel_code_main, TypedValue.COMPLEX_UNIT_SP,
                    WidgetDisplayStyle.cappedLargeFontSp(context, 19f, 30f)
                )
                views.setTextViewTextSize(
                    R.id.tv_parcel_meta_main, TypedValue.COMPLEX_UNIT_SP,
                    WidgetDisplayStyle.cappedLargeFontSp(context, 11f, 18f)
                )
            } else {
                val rootP = (13 * density).roundToInt()
                val cardH = (11 * density).roundToInt()
                val cardV = (9 * density).roundToInt()
                views.setViewPadding(R.id.parcel_widget_root, rootP, rootP, rootP, rootP)
                views.setViewPadding(R.id.layout_parcel_primary, cardH, cardV, cardH, cardV)
                views.setViewLayoutMargin(
                    R.id.layout_parcel_body, RemoteViews.MARGIN_TOP,
                    8f, TypedValue.COMPLEX_UNIT_DIP
                )
                views.setViewLayoutMargin(
                    R.id.tv_parcel_code_main, RemoteViews.MARGIN_TOP,
                    3f, TypedValue.COMPLEX_UNIT_DIP
                )
                views.setViewLayoutMargin(
                    R.id.tv_parcel_meta_main, RemoteViews.MARGIN_TOP,
                    3f, TypedValue.COMPLEX_UNIT_DIP
                )
                views.setTextViewTextSize(
                    R.id.tv_parcel_header, TypedValue.COMPLEX_UNIT_PX,
                    WidgetDisplayStyle.xmlTextSizePx(context, 12.5f)
                )
                views.setTextViewTextSize(
                    R.id.tv_parcel_count_badge, TypedValue.COMPLEX_UNIT_PX,
                    WidgetDisplayStyle.xmlTextSizePx(context, 11f)
                )
                views.setTextViewTextSize(
                    R.id.tv_parcel_station, TypedValue.COMPLEX_UNIT_PX,
                    WidgetDisplayStyle.xmlTextSizePx(context, 10.5f)
                )
                views.setTextViewTextSize(
                    R.id.tv_parcel_code_main, TypedValue.COMPLEX_UNIT_PX,
                    WidgetDisplayStyle.xmlTextSizePx(context, 19f)
                )
                views.setTextViewTextSize(
                    R.id.tv_parcel_meta_main, TypedValue.COMPLEX_UNIT_PX,
                    WidgetDisplayStyle.xmlTextSizePx(context, 11f)
                )
            }

            val accentArgb = WidgetDisplayStyle.resolveAccentTextColor(
                context = context,
                themeAccentArgb = snapshot.themeAccentArgb,
                fallbackAccentColorRes = R.color.today_widget_accent
            )
            views.setTextColor(R.id.tv_parcel_count_badge, accentArgb)
            views.setTextColor(R.id.tv_parcel_code_main, accentArgb)
            views.setTextColor(R.id.tv_parcel_sub_1_code, accentArgb)

            if (pending.isNotEmpty()) {
                val first = pending.first()
                val stationCount = pending.map { it.stationName.cleanWidgetText() ?: "校园驿站" }.distinct().size
                val badgeText = "待取 ${pending.size} 件"
                val stationText = first.stationName.cleanWidgetText() ?: "校园快递驿站"
                val mainCodeText = first.pickupCode.cleanWidgetText() ?: "待出取件码"
                views.setTextViewText(
                    R.id.tv_parcel_header,
                    if (stationCount > 1) "待取快递 · $stationCount 个驿站" else "校园驿站取件码"
                )
                views.setTextViewText(R.id.tv_parcel_count_badge, badgeText)
                views.setContentDescription(
                    R.id.tv_parcel_count_badge,
                    context.getString(R.string.widget_parcel_a11y_count_badge, badgeText)
                )
                views.setTextViewText(R.id.tv_parcel_station, stationText)
                views.setTextViewText(R.id.tv_parcel_code_main, mainCodeText)
                views.setContentDescription(
                    R.id.tv_parcel_code_main,
                    context.getString(R.string.widget_parcel_a11y_code_main, mainCodeText)
                )
                val firstCarrier = first.carrierName.cleanWidgetText() ?: "快递"
                val firstDesc = first.itemTitle.cleanWidgetText() ?: "尾号 ${first.trackingNumber.takeLast(6)}"
                views.setTextViewText(R.id.tv_parcel_meta_main, "$firstCarrier · $firstDesc")
                views.setContentDescription(
                    R.id.parcel_widget_root,
                    context.getString(
                        R.string.widget_parcel_a11y_root_pending,
                        pending.size,
                        stationText,
                        mainCodeText
                    )
                )

                val second = pending.getOrNull(1)
                val third = pending.getOrNull(2)
                val sub1Code: String
                val sub1Desc: String
                if (second != null) {
                    sub1Code = second.pickupCode.cleanWidgetText() ?: "待出码"
                    sub1Desc = "${second.carrierName.cleanWidgetText() ?: "快递"} · ${second.stationName.cleanWidgetText() ?: second.itemTitle.cleanWidgetText() ?: second.trackingNumber.takeLast(6)}"
                } else {
                    sub1Code = "其余已取完"
                    sub1Desc = "仅剩左侧 1 件待取"
                }
                views.setTextViewText(R.id.tv_parcel_sub_1_code, sub1Code)
                views.setTextViewText(R.id.tv_parcel_sub_1_desc, sub1Desc)
                views.setContentDescription(
                    R.id.layout_parcel_sub_1,
                    context.getString(
                        R.string.widget_parcel_a11y_sub_slot,
                        WidgetDisplayStyle.cleanForTalkBack(sub1Code),
                        WidgetDisplayStyle.cleanForTalkBack(sub1Desc)
                    )
                )

                val sub2Code: String
                val sub2Desc: String
                if (third != null) {
                    val thirdCode = third.pickupCode.cleanWidgetText()
                    sub2Code = if (pending.size > 3) "${thirdCode ?: "待取"} 等${pending.size - 1}件" else (thirdCode ?: "待出码")
                    sub2Desc = "${third.carrierName.cleanWidgetText() ?: "快递"} · ${third.stationName.cleanWidgetText() ?: third.itemTitle.cleanWidgetText() ?: third.trackingNumber.takeLast(6)}"
                } else {
                    sub2Code = "去标记已取件 ›"
                    sub2Desc = "点击直达快递中心"
                }
                views.setTextViewText(R.id.tv_parcel_sub_2_code, sub2Code)
                views.setTextViewText(R.id.tv_parcel_sub_2_desc, sub2Desc)
                views.setContentDescription(
                    R.id.layout_parcel_sub_2,
                    context.getString(
                        R.string.widget_parcel_a11y_sub_slot,
                        WidgetDisplayStyle.cleanForTalkBack(sub2Code),
                        WidgetDisplayStyle.cleanForTalkBack(sub2Desc)
                    )
                )
            } else {
                val inTransitCount = allParcels.count { it.isInTransitUi() }
                val badgeText = if (inTransitCount > 0) "运输中 $inTransitCount" else "无待取"
                views.setTextViewText(R.id.tv_parcel_header, "校园驿站取件码")
                views.setTextViewText(R.id.tv_parcel_count_badge, badgeText)
                views.setContentDescription(
                    R.id.tv_parcel_count_badge,
                    context.getString(R.string.widget_parcel_a11y_count_badge, badgeText)
                )
                views.setTextViewText(R.id.tv_parcel_station, "校园菜鸟驿站 / 快递柜")
                views.setTextViewText(R.id.tv_parcel_code_main, "暂无待取件")
                views.setContentDescription(
                    R.id.tv_parcel_code_main,
                    context.getString(R.string.widget_parcel_a11y_code_empty)
                )
                views.setTextViewText(
                    R.id.tv_parcel_meta_main,
                    if (inTransitCount > 0) "有 $inTransitCount 件包裹在途，到站自动显示取件码" else "点击同步小米快递或粘贴取件短信"
                )
                views.setContentDescription(
                    R.id.parcel_widget_root,
                    if (inTransitCount > 0) {
                        context.getString(R.string.widget_parcel_a11y_root_in_transit, inTransitCount)
                    } else {
                        context.getString(R.string.widget_parcel_a11y_root_empty)
                    }
                )
                views.setTextViewText(R.id.tv_parcel_sub_1_code, "手机号同步")
                views.setTextViewText(R.id.tv_parcel_sub_1_desc, "自动拉取小米服务包裹")
                views.setContentDescription(
                    R.id.layout_parcel_sub_1,
                    context.getString(R.string.widget_parcel_a11y_sub_slot, "手机号同步", "自动拉取小米服务包裹")
                )
                views.setTextViewText(R.id.tv_parcel_sub_2_code, "短信智能识码")
                views.setTextViewText(R.id.tv_parcel_sub_2_desc, "粘贴短信秒提取件码 ›")
                views.setContentDescription(
                    R.id.layout_parcel_sub_2,
                    context.getString(
                        R.string.widget_parcel_a11y_sub_slot,
                        "短信智能识码",
                        WidgetDisplayStyle.cleanForTalkBack("粘贴短信秒提取件码 ›")
                    )
                )
            }

            val launchIntent = WidgetRefreshCoordinator.createMainActivityLaunchIntent(context).apply {
                WidgetRefreshCoordinator.stampIntent(this, snapshot, appWidgetId, "open_parcel_hub")
                putExtra(WidgetRefreshCoordinator.EXTRA_NAVIGATE_TAB, "parcel_hub")
            }
            val pi = PendingIntent.getActivity(
                context,
                appWidgetId + 30000,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.parcel_widget_root, pi)

            val published = try {
                WidgetRefreshCoordinator.publishIfCurrent(
                    context, appWidgetId, snapshot, views, parcelCloudGeneration = cloudGeneration
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            if (!published) showReadFailure()
        }
    }
}
