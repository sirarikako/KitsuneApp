# KitsuneApp 产品范围与实施计划

<a name="kitsuneapp-开发计划与交接说明"></a>

<a name="1-如何使用本文件"></a>

## 阅读入口

跨功能的产品边界和实施阶段记录在这里。开发时按[设计导航](README.md)查阅功能规范和数据契约，按[跨模块验收清单](testing/ACCEPTANCE.md)验证。安装、构建和已交付功能见[项目首页](../README.md)，实际验证结果见[开发进度](IMPLEMENTATION_PROGRESS.md)。

<a name="2-产品定位范围与默认值"></a>

## 产品范围

<a name="21-目标"></a>

### 目标

面向个人长期使用的 Android 工具，涵盖[用餐](features/03-meals.md)、[多钱包记账](features/05-ledger.md)、[备忘与待办](features/10-notes.md)、[数据交换](features/08-data-management.md)、[备份](features/09-backup.md)和[外观设置](features/07-appearance.md)。

<a name="22-使用边界"></a>

### 使用边界

- 以单设备使用为主，日常记录、查询和统计可离线完成。GitHub 私有仓库用于备份，换机由用户主动恢复。
- 应用无需注册账号或部署服务器。用餐、记账与记事独立录入。
- 预算、信用卡账单、借贷、分期、照片附件、汇率及总资产自动折算、多设备冲突自动合并、运行时插件均在当前范围之外。

<a name="23-实施默认值"></a>

### 实施默认值

各模块维护自己的默认值。录入规则见[用餐](features/03-meals.md#41-记录字段)和[钱包](features/04-wallets.md#51-钱包)。配色及备份设置分别见[外观](features/07-appearance.md)与[备份](features/09-backup.md)。

<a name="12-实施阶段"></a>

## 实施阶段

| 阶段 | 交付范围 |
| --- | --- |
| <a name="阶段-1项目骨架文档主题与用餐"></a>1. 工程骨架、主题与用餐 | 统一导航、主题、狐狸图标、用餐与分类管理 |
| <a name="阶段-2记账"></a>2. 记账 | 钱包、分类、计算器、收支、转账、退款、查询和统计 |
| <a name="阶段-3本地数据管理"></a>3. 本地数据管理 | 完整 JSON、保护备份、本地自动备份与 CSV |
| <a name="阶段-4github-与正式安装包"></a>4. GitHub 与正式安装包 | 私有仓库备份、异常处理、签名交付和升级验收 |
| 记事 P1～P3 | 记事数据、界面、筛选、首页概览、完整备份与 CSV，详见[历史任务交接](tasks/notes-module.md) |

## 历史章节索引

| 原章节 | 正文位置 |
| --- | --- |
| <a name="11-必须采用的最新用餐规则"></a>1.1 必须采用的最新用餐规则 | [用餐模块：最新确认的用餐规则](features/03-meals.md#最新确认的用餐规则) |
| <a name="3-信息架构与主要页面"></a>3. 信息架构与主要页面 | [公共规范](features/01-common.md) · [首页](features/02-home.md) · [记事](features/10-notes.md) |
| <a name="31-用餐与账本的共用界面"></a>3.1 用餐与账本的共用界面 | [用餐与账本的共用界面](features/01-common.md#31-用餐与账本的共用界面) |
| <a name="32-全局动效与页面过渡"></a>3.2 全局动效与页面过渡 | [全局动效与页面过渡](features/01-common.md#32-全局动效与页面过渡) |
| <a name="4-用餐功能详细规则"></a>4. 用餐功能详细规则 | [用餐](features/03-meals.md) |
| <a name="41-记录字段"></a>4.1 记录字段 | [记录字段](features/03-meals.md#41-记录字段) |
| <a name="42-用餐方式设置"></a>4.2 用餐方式设置 | [用餐方式设置](features/03-meals.md#42-用餐方式设置) |
| <a name="43-制作分类与状态切换"></a>4.3 制作分类与状态切换 | [制作分类与状态切换](features/03-meals.md#43-制作分类与状态切换) |
| <a name="44-查询复用与统计"></a>4.4 查询、复用与统计 | [查询、复用与统计](features/03-meals.md#44-查询复用与统计) |
| <a name="5-记账功能详细规则"></a>5. 记账功能详细规则 | [钱包模块](features/04-wallets.md) · [分类模块](features/06-categories.md) · [记账模块](features/05-ledger.md) |
| <a name="51-钱包"></a>5.1 钱包 | [钱包](features/04-wallets.md#51-钱包) |
| <a name="52-收支与分类"></a>5.2 收支与分类 | [收支与分类](features/06-categories.md#52-收支与分类) |
| <a name="53-金额计算器"></a>5.3 金额计算器 | [金额计算器](features/05-ledger.md#53-金额计算器) |
| <a name="54-转账"></a>5.4 转账 | [转账](features/05-ledger.md#54-转账) |
| <a name="55-退款"></a>5.5 退款 | [退款](features/05-ledger.md#55-退款) |
| <a name="56-查询与统计"></a>5.6 查询与统计 | [查询与统计](features/05-ledger.md#56-查询与统计) |
| <a name="6-外观调色板与系统主题"></a>6. 外观、调色板与系统主题 | [外观模块](features/07-appearance.md) |
| <a name="61-独立的两个设置维度"></a>6.1 独立的两个设置维度 | [独立的两个设置维度](features/07-appearance.md#61-独立的两个设置维度) |
| <a name="62-预设与自选颜色"></a>6.2 预设与自选颜色 | [预设与自选颜色](features/07-appearance.md#62-预设与自选颜色) |
| <a name="63-系统跟随与兼容"></a>6.3 系统跟随与兼容 | [系统跟随与兼容](features/07-appearance.md#63-系统跟随与兼容) |
| <a name="64-预览保存和备份"></a>6.4 预览、保存和备份 | [预览、保存和备份](features/07-appearance.md#64-预览保存和备份) |
| <a name="7-app-图标"></a>7. APP 图标 | [外观模块](features/07-appearance.md) |
| <a name="71-视觉规格"></a>7.1 视觉规格 | [视觉规格](features/07-appearance.md#71-视觉规格) |
| <a name="72-资产与接入"></a>7.2 资产与接入 | [资产与接入](features/07-appearance.md#72-资产与接入) |
| <a name="8-技术架构与核心数据接口"></a>8. 技术架构与核心数据接口 | [Android 架构模块](architecture/ANDROID.md) |
| <a name="81-结构"></a>8.1 结构 | [结构](architecture/ANDROID.md#81-结构) |
| <a name="82-实体与约束"></a>8.2 实体与约束 | [实体与约束](architecture/ANDROID.md#82-实体与约束) |
| <a name="83-事务与统一变更入口"></a>8.3 事务与统一变更入口 | [事务与统一变更入口](architecture/ANDROID.md#83-事务与统一变更入口) |
| <a name="9-完整-json-备份本地自动备份与-github"></a>9. 完整 JSON 备份、本地自动备份与 GitHub | [数据管理](features/08-data-management.md) · [备份模块](features/09-backup.md) |
| <a name="91-备份格式与边界"></a>9.1 备份格式与边界 | [备份格式与边界](features/08-data-management.md#91-备份格式与边界) |
| <a name="92-最新完整数据的可靠性"></a>9.2 最新完整数据的可靠性 | [最新完整数据的可靠性](features/08-data-management.md#92-最新完整数据的可靠性) |
| <a name="93-本地目录"></a>9.3 本地目录 | [本地目录](features/09-backup.md#93-本地目录) |
| <a name="94-github-私有库"></a>9.4 GitHub 私有库 | [GitHub 私有库](features/09-backup.md#94-github-私有库) |
| <a name="备份文件读取与大小限制"></a>备份文件读取与大小限制 | [备份模块：备份文件读取与大小限制](features/09-backup.md#备份文件读取与大小限制) |
| <a name="自动上传频率"></a>自动上传频率 | [备份模块：自动上传频率](features/09-backup.md#自动上传频率) |
| <a name="仓库容量提醒"></a>仓库容量提醒 | [备份模块：仓库容量提醒](features/09-backup.md#仓库容量提醒) |
| <a name="任务接续计时与联网"></a>任务接续、计时与联网 | [备份模块：任务接续、计时与联网](features/09-backup.md#任务接续计时与联网) |
| <a name="worker-超时与停止"></a>Worker 超时与停止 | [备份模块：Worker 超时与停止](features/09-backup.md#worker-超时与停止) |
| <a name="api-错误与重试"></a>API 错误与重试 | [备份模块：API 错误与重试](features/09-backup.md#api-错误与重试) |
| <a name="远端变化与冲突"></a>远端变化与冲突 | [备份模块：远端变化与冲突](features/09-backup.md#远端变化与冲突) |
| <a name="95-状态展示"></a>9.5 状态展示 | [状态展示](features/09-backup.md#95-状态展示) |
| <a name="96-完整恢复流程"></a>9.6 完整恢复流程 | [完整恢复流程](features/08-data-management.md#96-完整恢复流程) |
| <a name="97-android-系统备份与设备迁移"></a>9.7 Android 系统备份与设备迁移 | [Android 系统备份与设备迁移](features/08-data-management.md#97-android-系统备份与设备迁移) |
| <a name="10-csv-导入导出"></a>10. CSV 导入导出 | [数据管理](features/08-data-management.md) · [CSV 契约](data/03-csv.md) |
| <a name="101-标准模板"></a>10.1 标准模板 | [标准模板](features/08-data-management.md#101-标准模板) |
| <a name="102-预览与提交"></a>10.2 预览与提交 | [预览与提交](features/08-data-management.md#102-预览与提交) |
| <a name="11-开发文档与仓库交付"></a>11. 开发文档与仓库交付 | [设计导航](README.md) · [验收与交付](testing/ACCEPTANCE.md) · [协作约定](../AGENTS.md) |
| <a name="13-验收与测试计划"></a>13. 验收与测试计划 | [跨模块验收计划](testing/ACCEPTANCE.md) |
| <a name="131-用餐"></a>13.1 用餐 | [用餐](testing/ACCEPTANCE.md#131-用餐) |
| <a name="132-记账"></a>13.2 记账 | [记账](testing/ACCEPTANCE.md#132-记账) |
| <a name="133-外观与图标"></a>13.3 外观与图标 | [外观与图标](testing/ACCEPTANCE.md#133-外观与图标) |
| <a name="134-备份导入与恢复"></a>13.4 备份、导入与恢复 | [备份、导入与恢复](testing/ACCEPTANCE.md#134-备份导入与恢复) |
| <a name="135-测试实施与交付证据"></a>13.5 测试实施与交付证据 | [测试实施与交付证据](testing/ACCEPTANCE.md#135-测试实施与交付证据) |
| <a name="14-官方技术参考"></a>14. 官方技术参考 | [查看 Git 中的原文](https://github.com/sirarikako/KitsuneApp/blob/64f9e47893598cc8f62c1f975a0c983ceaacda0f/docs/PLAN.md#14-官方技术参考) |
| <a name="15-本次交接变更记录"></a>15. 本次交接变更记录 | [查看 Git 中的原文](https://github.com/sirarikako/KitsuneApp/blob/64f9e47893598cc8f62c1f975a0c983ceaacda0f/docs/PLAN.md#15-本次交接变更记录) |
