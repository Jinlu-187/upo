# upo！— 手机应用使用时间监测（Android）

> 用 **upo！** 一眼看清「时间去哪了」：按 今日 / 本周 / 本月 汇总各应用的前台使用时长并排行。

当前版本：**1.1**

## ✨ 功能（1.1）

- 📊 **总览卡片**：当前时间范围的总使用时长、使用最多的应用
- 🏆 **应用使用排行**：按时长降序，带名次徽章、占比进度条、紧凑时长
- 🗓 **时间范围切换**：今日 / 本周（周一起算）/ 本月
- 🔐 **权限引导**：未授权时一键跳转系统「使用情况访问」设置，返回自动重新检测
- 🛡 **隐私优先**：数据只在本机通过 UsageStatsManager 实时计算，不联网、不上传、不落盘

## 🆕 v1.1 更新

- 统计口径改为**事件流逐会话累加**（`queryEvents` 的 ACTIVITY_RESUMED / ACTIVITY_PAUSED），
  并处理息屏、锁屏、关机、开机造成的中断，时长更接近系统自带「屏幕使用时长」，精确到秒。
- 修复 v1.0 中文/第三方应用不显示的问题：原先只保留「能通过桌面查询到的启动器应用」，
  在 Android 11+ 包可见性限制下只能看到少数系统应用；现在改为排除自家和桌面，其余全部显示。
- 事件流不可用（如系统只保留约 10 天事件明细、跨月范围）时自动退回 `queryUsageStats` 聚合桶。
- 应用名读取失败时用包名兜底，不再整条丢弃。

## 📱 环境要求

| 项目 | 要求 |
| --- | --- |
| 最低系统 | Android 8.0（API 26） |
| 目标 SDK | 35（Android 15） |
| 构建工具 | Android Studio Ladybug+，JDK 17 |
| 语言 | Kotlin 2.0.21 + Jetpack Compose |

## 🚀 构建安装

1. Android Studio → Open → 选择本仓库文件夹
2. 等待 Gradle 同步（首次需联网下载依赖）
3. 连接手机（开启 USB 调试）或启动模拟器，点击 ▶ Run
4. 首次打开后点「去设置」→ 找到 **upo！** → 打开开关 → 返回应用

命令行：`./gradlew assembleDebug` → 产物 `app/build/outputs/apk/debug/app-debug.apk`

### GitHub Actions 自动出包

仓库内置 `.github/workflows/android.yml`：每次 push 到 main，Actions 会自动构建 Debug APK，可在该次运行的 **Artifacts** 下载 `upo-debug-apk`。

## 🔐 权限说明

依赖 Android 特殊权限 **使用情况访问（Usage Access）**（`android.permission.PACKAGE_USAGE_STATS`）。
该权限无法弹窗授权，需手动开启：

> 设置 → 应用 → 特殊应用权限 → 使用情况访问 → upo！ → 允许

数据只存在内存，应用关闭即清空。

Android 11+ 另需声明 `QUERY_ALL_PACKAGES` 以读取其他应用的名称（仅个人侧载，不发布 Google Play）。

## 🗂 项目结构

```
upo/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── gradlew / gradlew.bat
├── gradle/wrapper/
├── .github/workflows/android.yml
└── app/
    ├── build.gradle.kts
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/com/upo/apptracker/
        │   ├── MainActivity.kt
        │   ├── data/{UsageModels.kt, UsageRepository.kt}
        │   └── ui/{HomeScreen.kt, theme/Theme.kt}
        └── res/...
```

## 📄 License

MIT
