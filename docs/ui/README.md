# KitsuneApp UI 设计与验证

Android Jetpack Compose 是唯一正式 UI 实现。设计意图以所属功能规范为准，具体实现参数由正式组件与主题集中维护。本目录仅保留导航，不再同步维护网页模拟界面。

## 规范入口

- [导航、公共组件、布局、动效及底部选择面板](../features/01-common.md)
- [首页](../features/02-home.md)、[用餐](../features/03-meals.md)、[钱包](../features/04-wallets.md)、[记账](../features/05-ledger.md)、[分类](../features/06-categories.md)、[记事](../features/10-notes.md)
- [外观、主题与图标](../features/07-appearance.md)、[数据管理](../features/08-data-management.md)、[备份](../features/09-backup.md)
- [正式主题实现](../../app/src/main/java/com/kitsuneapp/ui/Theme.kt)、[原创图标资产](../../artwork/README.md)
- [验收计划](../testing/ACCEPTANCE.md)、[实际开发与验证记录](../IMPLEMENTATION_PROGRESS.md)

## 维护与历史

开发与验证流程统一见 [AGENTS.md](../../AGENTS.md)。应用内调色草稿预览属于正式功能，继续保留；Compose Preview 可按需使用。历史 HTML、源稿、打包工具及原验证记录保留在 [清理前的 Git 版本](https://github.com/sirarikako/KitsuneApp/tree/6d5b60a5b08fdc75864c60cadd74b9320b7a2027/docs/ui)，仅供追溯，不作为现行设计或 Android 验收依据。
