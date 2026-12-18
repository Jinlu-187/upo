package com.upo.apptracker.data

import android.app.AppOpsManager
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
 */
class UsageRepository(private val context: Context) {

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
        val stats: List<UsageStats> = try {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_BEST, start, end) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }

        // 同一包名可能返回多个时间桶，需累加
        val totalByPackage = HashMap<String, Long>()
        for (s in stats) {
            val pkg = s.packageName ?: continue
            val time = s.totalTimeInForeground
            if (time <= 0L) continue
            totalByPackage[pkg] = (totalByPackage[pkg] ?: 0L) + time
        }

        val launcherPackages = getLauncherPackages()
        val ownPackage = context.packageName
        val pm = context.packageManager

        val apps = totalByPackage
            .filterKeys { it != ownPackage && launcherPackages.contains(it) }
            .mapNotNull { (pkg, time) ->
                val appName = appLabel(pm, pkg) ?: return@mapNotNull null
                AppUsage(packageName = pkg, appName = appName, durationMillis = time)
            }
            .sortedByDescending { it.durationMillis }

        UsageSummary(
            range = range,
            totalMillis = apps.sumOf { it.durationMillis },
            apps = apps,
        )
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
        return resolved.mapNotNull { it.activityInfo?.packageName }.toSet()
    }

    private fun appLabel(pm: PackageManager, pkg: String): String? = try {
        val info = pm.getApplicationInfo(pkg, 0)
        pm.getApplicationLabel(info).toString()
    } catch (e: Exception) {
        null
    }
}
