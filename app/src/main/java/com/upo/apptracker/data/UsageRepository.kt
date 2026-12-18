package com.upo.apptracker.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStats
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Process
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

/**
 * upo! 的核心数据仓库：通过系统的 UsageStatsManager 读取各应用的前台使用时长。
 * 数据只在本机计算，不做任何网络上传或持久化。
 *
 * v1.1 起改为「事件流」统计：遍历 queryEvents 的 ACTIVITY_RESUMED / ACTIVITY_PAUSED 事件，
 * 逐会话累加前台时长（并处理锁屏、息屏、关机等中断），与系统自带「屏幕使用时长」口径更接近。
 * 只有事件流拿不到数据时，才退回 queryUsageStats 的聚合桶。
 */
class UsageRepository(private val context: Context) {

    private companion object {
        // 直接用事件类型数值，避免引用 API 29+ 常量导致低版本兼容问题
        // 1 = ACTIVITY_RESUMED（API 29 之前为 MOVE_TO_FOREGROUND）
        const val EVENT_ACTIVITY_RESUMED = 1
        // 2 = ACTIVITY_PAUSED（API 29 之前为 MOVE_TO_BACKGROUND）
        const val EVENT_ACTIVITY_PAUSED = 2
        const val EVENT_SCREEN_NON_INTERACTIVE = 16
        const val EVENT_KEYGUARD_SHOWN = 17
        const val EVENT_DEVICE_SHUTDOWN = 26
        const val EVENT_DEVICE_STARTUP = 27
    }

    private val usageStatsManager: UsageStatsManager? =
        context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager

    /**
     * 是否已拥有「使用情况访问」权限。
     * 优先用 AppOpsManager 判断授权状态，再以实际查询结果做兜底（部分机型 op 状态可能为默认值）。
     */
    fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
        if (appOps != null) {
            val mode = try {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    appOps.unsafeCheckOpNoThrow(
                        AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(),
                        context.packageName,
                    )
                } else {
                    @Suppress("DEPRECATION")
                    appOps.checkOpNoThrow(
                        AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(),
                        context.packageName,
                    )
                }
            } catch (e: Exception) {
                -1
            }
            if (mode == AppOpsManager.MODE_ALLOWED) return true
            // MODE_DEFAULT 时部分 ROM 仍可能允许查询，继续用查询结果兜底
            if (mode == AppOpsManager.MODE_ERRORED) return false
        }
        val usm = usageStatsManager ?: return false
        return try {
            val end = System.currentTimeMillis()
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, end - 24 * 3600_000L, end)
            stats?.isNotEmpty() == true
        } catch (e: Exception) {
            false
        }
    }

    /** 跳到系统的「使用情况访问」设置页 */
    fun usageAccessIntent(): Intent =
        Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /** 读取指定时间范围的汇总，按使用时长降序排列 */
    suspend fun loadSummary(range: TimeRange): UsageSummary = withContext(Dispatchers.IO) {
        val usm = usageStatsManager
        if (usm == null || !hasUsageAccess()) {
            return@withContext UsageSummary(range, 0L, emptyList())
        }

        val (start, end) = rangeBounds(range)

        // 首选：事件流逐会话累加（精确到秒，与系统「屏幕使用时长」口径接近）
        // 事件明细的保留时间有限（约 10 天），跨度较大且探测不到旧事件时改用聚合桶
        val eventsCovered = end - start <= 2 * 24 * 3600_000L || hasEventsNearStart(usm, start, end)
        val fromEvents = if (eventsCovered) foregroundByPackageFromEvents(usm, start, end) else emptyMap()
        // 兜底：部分 ROM 的事件流可能不完整，改用 queryUsageStats 的聚合桶
        val totalByPackage = if (fromEvents.isNotEmpty()) fromEvents else fromStatsBuckets(usm, start, end)

        val launcherPackages = getLauncherPackages()
        val ownPackage = context.packageName
        val pm = context.packageManager

        val apps = totalByPackage
            // 排除自己与桌面（桌面不算「使用应用」）
            .filterKeys { it != ownPackage && !launcherPackages.contains(it) }
            .mapNotNull { (pkg, time) ->
                AppUsage(packageName = pkg, appName = appLabel(pm, pkg) ?: pkg, durationMillis = time)
            }
            .sortedByDescending { it.durationMillis }

        UsageSummary(
            range = range,
            totalMillis = apps.sumOf { it.durationMillis },
            apps = apps,
        )
    }

    /**
     * 遍历 [start, end] 内的使用事件，按包名累加前台会话时长。
     * 为捕捉「跨零点」的会话，会向前多看 12 小时的 RESUMED 事件，再把起点截到 start。
     */
    private fun foregroundByPackageFromEvents(
        usm: UsageStatsManager,
        start: Long,
        end: Long,
    ): Map<String, Long> {
        val result = HashMap<String, Long>()
        val usageEvents = try {
            usm.queryEvents(start - 12 * 3600_000L, end)
        } catch (e: Exception) {
            null
        }
        if (usageEvents == null) return emptyMap()

        val event = UsageEvents.Event()
        val activeCount = HashMap<String, Int>()
        val sessionStart = HashMap<String, Long>()
        var sawAnyEvent = false

        fun closeSession(pkg: String, ts: Long) {
            val s = sessionStart.remove(pkg) ?: return
            val from = maxOf(s, start)
            val to = minOf(ts, end)
            if (to > from) result[pkg] = (result[pkg] ?: 0L) + (to - from)
        }

        fun closeAll(ts: Long) {
            for (pkg in activeCount.keys.toList()) closeSession(pkg, ts)
            activeCount.clear()
            sessionStart.clear()
        }

        while (usageEvents.hasNextEvent()) {
            usageEvents.getNextEvent(event)
            val ts = event.timeStamp
            if (ts > end) break
            val type = event.eventType

            // 息屏 / 锁屏 / 关机 / 开机：把所有进行中的前台会话在此时刻结束
            if (type == EVENT_SCREEN_NON_INTERACTIVE ||
                type == EVENT_KEYGUARD_SHOWN ||
                type == EVENT_DEVICE_SHUTDOWN ||
                type == EVENT_DEVICE_STARTUP
            ) {
                closeAll(ts)
                continue
            }

            val pkg = event.packageName ?: continue
            when (type) {
                EVENT_ACTIVITY_RESUMED -> {
                    sawAnyEvent = true
                    val c = activeCount[pkg] ?: 0
                    if (c == 0) sessionStart[pkg] = ts
                    activeCount[pkg] = c + 1
                }
                EVENT_ACTIVITY_PAUSED -> {
                    val c = activeCount[pkg] ?: 0
                    if (c > 0) {
                        if (c == 1) {
                            activeCount.remove(pkg)
                            closeSession(pkg, ts)
                        } else {
                            activeCount[pkg] = c - 1
                        }
                    }
                }
                else -> Unit
            }
        }

        // 仍在进行中的会话（当前前台应用）算到 end 为止
        closeAll(end)
        return if (sawAnyEvent) result else emptyMap()
    }

    /**
     * 事件明细系统大约只保留 10 天。探测范围开头（前 1 小时）是否还有事件，
     * 有则说明整段区间的事件流都在，可用于逐会话统计；没有则退回聚合桶。
     */
    private fun hasEventsNearStart(usm: UsageStatsManager, start: Long, end: Long): Boolean = try {
        val probeEnd = minOf(start + 3600_000L, end)
        val probe = if (probeEnd > start) usm.queryEvents(start, probeEnd) else null
        probe != null && probe.hasNextEvent()
    } catch (e: Exception) {
        false
    }

    /** 兜底：用 queryUsageStats 的聚合桶按包名累加前台时长 */
    private fun fromStatsBuckets(usm: UsageStatsManager, start: Long, end: Long): Map<String, Long> {
        val stats: List<UsageStats> = try {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_BEST, start, end) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
        val totalByPackage = HashMap<String, Long>()
        for (s in stats) {
            val pkg = s.packageName ?: continue
            val time = s.totalTimeInForeground
            if (time <= 0L) continue
            totalByPackage[pkg] = (totalByPackage[pkg] ?: 0L) + time
        }
        return totalByPackage
    }

    private fun rangeBounds(range: TimeRange): Pair<Long, Long> {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        when (range) {
            TimeRange.TODAY -> Unit
            TimeRange.WEEK -> {
                // 周一作为一周的开始
                val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
                val offset = ((dayOfWeek + 5) % 7).toLong()
                cal.add(Calendar.DAY_OF_YEAR, -offset.toInt())
            }
            TimeRange.MONTH -> cal.set(Calendar.DAY_OF_MONTH, 1)
        }
        return cal.timeInMillis to now
    }

    private fun getLauncherPackages(): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved: List<ResolveInfo> = try {
            context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        } catch (e: Exception) {
            emptyList()
        }
        val launchers = resolved.mapNotNull { it.activityInfo?.packageName }.toMutableSet()
        // 默认桌面通常声明 CATEGORY_HOME 而非 CATEGORY_LAUNCHER，单独补上
        try {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            @Suppress("DEPRECATION")
            context.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName?.let { launchers.add(it) }
        } catch (e: Exception) {
            // ignore
        }
        return launchers
    }

    private fun appLabel(pm: PackageManager, pkg: String): String? = try {
        val info = pm.getApplicationInfo(pkg, 0)
        pm.getApplicationLabel(info).toString()
    } catch (e: Exception) {
        null
    }
}
