# KitsuneApp

KitsuneApp 是一个本地优先的 Android 个人记录工具，支持离线记账、记录三餐和管理备忘与待办。适用于 Android 16（API 36）及以上，默认使用简体中文。

## 下载与升级

打开 [Android 构建记录](https://github.com/sirarikako/KitsuneApp/actions/workflows/android.yml?query=branch%3Amain)，选择最近一次成功的 `main` 推送构建，在页面底部的 **Artifacts** 下载 `kitsune-release`，解压后安装 `app-release.apk`。下载 Artifacts 需要登录 GitHub。

需要调试时下载 `kitsune-debug`。这两个安装包使用同一应用标识和固定签名，同版本可直接覆盖切换。升级前建议导出完整 JSON 备份。若手机上的旧包签名不同，先导出备份，再卸载旧包、安装固定签名版并恢复。回退旧版本前请核对数据兼容性。

## 主要功能

| 功能 | 支持内容 |
| --- | --- |
| [记账](docs/features/05-ledger.md) | 多钱包、独立币种、收支分类、计算器、转账、退款和统计 |
| [用餐](docs/features/03-meals.md) | 按日记录三餐，周历用日期数字的圆形底色标记今天，记录用餐方式、制作分类、菜品和备注，支持查询和统计，可筛选未填写制作分类的记录 |
| [记事](docs/features/10-notes.md) | 备忘与待办、期限、置顶、搜索和筛选，分类可设为默认隐藏 |
| [数据管理](docs/features/08-data-management.md)与[备份](docs/features/09-backup.md) | 完整 JSON 备份与恢复，三类记录的 CSV 导入导出，可选本地文件夹和 GitHub 私有仓库备份 |
| [外观](docs/features/07-appearance.md) | 预设或自选主色、系统明暗、支持设备上的壁纸取色 |

记账、用餐和记事共用图标筛选入口与组合筛选面板。用餐可按标签清除整组条件，记事可独立清空搜索词或恢复详细筛选默认值。

完整 JSON 可用于换机与恢复，会整体替换当前业务数据。CSV 适合批量录入和表格查看。JSON 备份包含可直接阅读的个人记录，请妥善保管。

## 本地构建

使用 JDK 21、正式版 Android SDK Platform 37.1（`platforms;android-37.1`）和 Build Tools 37.0.0。目标 SDK 为 API 37，最低为 API 36。项目使用 Gradle Wrapper 9.9.2，依赖版本见[版本目录](gradle/libs.versions.toml)，应用标识、版本和 SDK 配置见 [app/build.gradle.kts](app/build.gradle.kts)。模拟器要求见 [兼容性验收](docs/testing/ACCEPTANCE.md#android-16-与-17-兼容性验收)。

在仓库根目录执行。使用 Windows PowerShell 时，将 `./gradlew` 换成 `.\gradlew.bat`。

```bash
./gradlew :app:assembleDebug :app:assembleRelease :app:testDebugUnitTest :app:lintDebug :app:lintRelease
./gradlew :app:assembleDebugAndroidTest
# 启动模拟器或连接设备后
./gradlew :app:connectedDebugAndroidTest
./gradlew :app:installDebug
```

- Debug APK 位于 `app/build/outputs/apk/debug/app-debug.apk`，使用本机调试签名。
- 本地 Release 产物为 `app/build/outputs/apk/release/app-release-unsigned.apk`。手机安装请使用 Actions 的签名产物。
- 测试与 lint 报告位于 `app/build/reports/`。

## 项目文档

- [设计导航](docs/README.md)覆盖功能、界面、架构和数据契约。
- [开发进度与验证证据](docs/IMPLEMENTATION_PROGRESS.md)记录构建与设备验证。
- [协作约定](AGENTS.md)和[验收清单](docs/testing/ACCEPTANCE.md)说明开发、测试和交付要求。
- [狐狸图标](artwork/README.md)记录原创资产和 Android 接入方式。
