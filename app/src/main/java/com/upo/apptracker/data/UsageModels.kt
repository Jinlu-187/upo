package com.upo.apptracker.data

/** 时间范围：今日 / 本周 / 本月 */
enum class TimeRange(val label: String) {
    TODAY("今日"),
    WEEK("本周"),
    MONTH("本月"),
}

/** 单个应用的使用情况 */
data class AppUsage(
    val packageName: String,
    val appName: String,
    val durationMillis: Long,
)

/** 汇总结果 */
data class UsageSummary(
    val range: TimeRange,
    val totalMillis: Long,
    val apps: List<AppUsage>,
) {
    val appCount: Int get() = apps.size
    val topApp: AppUsage? get() = apps.firstOrNull()
    /** 单个应用占总时长的比例，0f..1f */
    fun shareOf(app: AppUsage): Float =
        if (totalMillis <= 0L) 0f else (app.durationMillis.toFloat() / totalMillis.toFloat()).coerceIn(0f, 1f)
}

/** 把毫秒格式化为「x小时y分钟」或「x分钟」或「x秒」 */
fun formatDuration(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return when {
        hours > 0 -> "${hours}小时${minutes}分钟"
        minutes > 0 -> "${minutes}分钟"
        else -> "${seconds}秒"
    }
}

/** 紧凑格式，例如 "2h35m" / "12m" / "45s"，用于列表 */
fun formatDurationCompact(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return when {
        hours > 0 -> "${hours}h${minutes}m"
        minutes > 0 -> "${minutes}m"
        else -> "${seconds}s"
    }
}
