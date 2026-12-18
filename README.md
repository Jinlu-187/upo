# upo！— 手机应用使用时间监测（Android）

> 用 **upo！** 一眼看清「时间去哪了」：按 今日 / 本周 / 本月 汇总各应用的前台使用时长并排行。

当前版本：**1.0**

## ✨ 功能（1.0）

- 📊 **总览卡片**：当前时间范围的总使用时长、使用最多的应用
- 🏆 **应用使用排行**：按时长降序，带名次徽章、占比进度条、紧凑时长
- 🗓 **时间范围切换**：今日 / 本周（周一起算）/ 本月
- 🔐 **权限引导**：未授权时一键跳转系统「使用情况访问」设置，返回自动重新检测
- 🛡 **隐私优先**：数据只在本机通过 UsageStatsManager 实时计算，不联网、不上传、不落盘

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
