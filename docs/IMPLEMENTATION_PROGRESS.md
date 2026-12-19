# Android 开发进度

本页记录 Android 实现与验证证据。功能规则和数据字段见[设计导航](README.md)。

## 用餐记录“是否计划在家吃”默认不选择

- 基于 `main` 的 `26f3c0c`。新建用餐表单中“是否计划在家吃”默认不选择（编辑已有记录仍沿用原值），未选择时拦截保存并提示“请选择是否计划在家吃”；选择“是”后用餐方式为必选，选择“否”时用餐方式可不填。
- 仪器测试覆盖新记录默认未选状态、未选时保存拦截、选“是”清空方式拦截以及选“否”保存与重开回显。构建、Lint、JVM 单元测试、API 36／37 设备回归与固定签名覆盖安装结果随 [Android Actions](https://github.com/sirarikako/KitsuneApp/actions/workflows/android.yml?query=branch%3Afeat%2Fmeal-plan-default-unselected) 归档。

## 用餐周历当天主题色文字

- 基于 `main` 的 `b00287a`。当天的星期和日期数字使用主题色，日期数字使用粗体（700）。周历沿用原有高度、日期位置、触摸范围及选中样式。
- 浅色、深色、自选主色与 320 dp、2 倍字号下的两位数日期回归，以及固定签名覆盖安装记录见 [Android Actions](https://github.com/sirarikako/KitsuneApp/actions/workflows/android.yml?query=branch%3Afeat%2Fmeal-today-text)。

## 用餐每日记录跨日与今天标识

- 基于 `main` 的 `2be779f`。每日记录复用现有时间刷新及恢复事件，跨日后在首次返回每日记录时处理一次，前台停留时同步今天标识。支持恢复选中日期和待处理状态。日期选择框占据筛选按钮左侧空间，周历固定显示星期，并在当天数字下方绘制小圆点。
- 本地通过全部 60 项 JVM 测试，含首次启动、跨月恢复、前台跨零点、重复切换、状态恢复和「查看当天」优先级。API 36／37 设备回归覆盖周历、后台恢复与窄屏大字号，固定签名和覆盖安装结果随 [Android Actions](https://github.com/sirarikako/KitsuneApp/actions/workflows/android.yml?query=branch%3Afeat%2Fmeal-day-rollover) 归档。

## 筛选交互优化

- 基于 `main` 的 `2dabe4e`。记账、用餐和记事共用图标筛选入口与清除按钮。用餐按条件分组清除，记录保留历史结果模式，统计清除时保留日期。记事搜索与详细条件可独立清除。
- 本地通过 55 项 JVM 测试、Debug／Release lint、Debug／Release APK 和仪器测试 APK 构建。Compose 回归覆盖 320 dp、2 倍字号下的账本流水操作，以及用餐历史结果与分组清除、记事搜索与详细条件独立重置。API 36／37 设备回归和固定签名覆盖安装由 [Android Actions](https://github.com/sirarikako/KitsuneApp/actions/workflows/android.yml?query=branch%3Afeat%2Ffilter-interaction-polish) 执行。

## Android API 37 迁移

- 基于 `main` 的 `929bc1d`，沿用该基线的 Compose BOM 及 Material 3 版本。现行 SDK 与设备矩阵分别见[本地构建](../README.md#本地构建)和[兼容性验收](testing/ACCEPTANCE.md#android-16-与-17-兼容性验收)。
- 对照 Android 16 和 17 行为变化审查实码。Activity 使用 edge-to-edge、系统栏与键盘边距以及 Compose 返回回调，页面支持调整窗口大小。公开 GitHub API 使用 HTTPS，仅 Wi-Fi 条件继续检查当前网络传输类型，权限范围不含局域网。目录、JSON 和 CSV 使用系统文档选择器返回的授权，后台备份仍由 WorkManager 调度。系统云备份和设备直传的数据排除规则继续生效。[Android 16 行为变化](https://developer.android.com/about/versions/16/behavior-changes-16) · [Android 17 行为变化](https://developer.android.com/about/versions/17/summary)
- 清理旧版壁纸取色分支、启动导航栏样式及 Android 11 及更早的系统备份 XML。设备用例移除低版本条件，保留业务断言和 Room 及备份格式兼容验证。
- 早期迁移构建使用 Platform 37.0，本地通过 Debug、Release 和仪器测试 APK 构建，55 项 JVM 测试通过，Debug 与 Release lint 各为 0 错误、24 条警告。首次 Actions 的构建、API 36 和 37 完整仪器测试及窄屏专项均通过。[首次分支运行](https://github.com/sirarikako/KitsuneApp/actions/runs/46898289862)
- 首轮签名校验失败源于 Build Tools 37 的 `apksigner` 改为按签名方案标注证书。用本地 APK 比对两版输出后，校验改为读取所有证书 SHA-256 摘要，并要求唯一值与原固定证书指纹完全一致。[首次签名日志](https://github.com/sirarikako/KitsuneApp/actions/runs/46898289862/job/143531201019)
- Platform 37.1 与基线 Compose 版本的 API 36／37 设备报告及签名日志随[迁移分支工作流](https://github.com/sirarikako/KitsuneApp/actions/workflows/android.yml?query=branch%3Achore%2Fandroid-api37-migration)归档。跨版本覆盖安装使用迁移前 `main` 的固定签名 Release，覆盖账目、用餐、钱包、记事与偏好。[旧版 APK 的构建与验证](https://github.com/sirarikako/KitsuneApp/actions/runs/46895362625)

## API 37 迁移前的 main 验收快照

- 2026-12-02，`main` 的 `64f9e47` 通过 Debug／Release 构建、lint、JVM 测试、API 35／36 模拟器测试及固定签名的 Debug → Release → Debug 覆盖安装验证。构建上传了 `kitsune-release`、`kitsune-debug` 和验证报告。[Actions 46821740710](https://github.com/sirarikako/KitsuneApp/actions/runs/46821740710)
- [PR #47](https://github.com/sirarikako/KitsuneApp/pull/47)加入记事分类默认隐藏、Room v6 和 JSON v4。[PR #48](https://github.com/sirarikako/KitsuneApp/pull/48)调整记事卡片与列表收缩，其分支的固定签名作业验证了由 #47 的 Release 覆盖安装至 #48 后的业务数据和记事偏好。[Actions 46806160820](https://github.com/sirarikako/KitsuneApp/actions/runs/46806160820)
- 真机目录授权与撤销、启动器图标和真实 GitHub 私库备份的专项验收见[验收清单](testing/ACCEPTANCE.md)，应另行记录设备及结果。

## 组合筛选统一

- 基线 `b408b0f`。本地构建通过 Debug、Release 和 Android 测试 APK，54 项 JVM 测试全通过。Debug 与 Release lint 均为 0 错误、24 条警告。
- 用餐兼容性用例以该基线实际序列化的草稿为输入，覆盖旧版不限、旧版部分选择及新版显式空选择的往返恢复。原生用例覆盖草稿丢弃、重置、应用、设备重建、320dp 窄屏及 2 倍系统字号下的标签位置。
- API 35／36 设备回归、固定签名及覆盖安装结果见[本分支 Android 构建](https://github.com/sirarikako/KitsuneApp/actions/workflows/android.yml?query=branch%3Afeat%2Funified-filter-sheets)。

- 用餐制作分类追加「未填写分类」后，55 项本地 JVM 测试通过。新增用例覆盖未填写与具体分类的组合匹配、标签移除及保留显式条件。设备用例覆盖旧选择重新应用、无实际分类时选择未填写、全选及重置。

## 历史验证记录

最初的 Android 实现基于 `main` 的 `9e0dc53`，在 `feat/android-full-implementation` 开发。以下保留各阶段当时的检查结果，包括早期 HTML 原型验证和当时的待办。

## Android 16 迁移

| 平台变化 | 应用影响及处理 |
| --- | --- |
| API 36 强制全屏延伸至系统栏 | 现有 Activity 已启用 edge-to-edge。公共导航布局按安全绘制区域处理顶部、侧边和底部，覆盖横屏系统栏和屏幕挖孔，延续键盘及底栏避让。 |
| 默认预测性返回 | 显式启用平台回调。Compose `BackHandler` 接收已完成的手势，子页继续使用现有返回动画，一级页交还系统处理。设备测试以侧滑验证先收起键盘、再退出表单。 |
| 大屏方向和窗口大小约束失效 | 主界面支持自由调整窗口，未声明方向锁定或纵横比约束。原有恢复流程继续通过 ViewModel 在 Activity 重建时保留暂存库。 |
| 后台任务配额调整 | 目录与 GitHub 备份使用 WorkManager 一次性任务与重试，系统待机状态仍可能推迟后台执行。现有备份间隔规则继续适用。 |
| 局域网权限、媒体选择、广播顺序以及固定速率任务变化 | 网络请求发往 `api.github.com`，文件使用系统文档选择器。应用未使用受影响的局域网访问、媒体权限、跨进程有序广播或固定速率调度。 |

对照 [Android 16 目标版本变化](https://developer.android.com/about/versions/16/behavior-changes-16)、[影响所有应用的变化](https://developer.android.com/about/versions/16/behavior-changes-all)及 [Compose 窗口边距指南](https://developer.android.com/develop/ui/compose/system/insets-ui)。现行验证范围见[兼容性验收](testing/ACCEPTANCE.md#android-16-与-17-兼容性验收)。

| 阶段 | 状态 | Git 检查点 |
| --- | --- | --- |
| 1 工程、共享界面、Room v1、用餐与外观 | 已实现，设备验收待补齐 | `8002325` |
| 2 钱包、专属分类、记账、退款与统计 | 已实现，事务设备用例待运行 | `3c51cfc` |
| 3 JSON、CSV、目录备份与恢复 | 已实现，恢复与 SAF 设备用例待运行 | `002012d` |
| 4 GitHub 备份和交付验收 | 已实现，设备和真实私库待验收 | `13e13e7` |

## 阶段 1

- 审查覆盖用餐必填、日期餐次唯一性、分类关联和历史保留、主题修订、归属校验、系统数据备份排除。关联分类及记录使用同一事务。Room 首发 schema 为 v1，仓库没有已发布的历史 Room schema。
- 采用 JDK 21、Gradle Wrapper、SDK 35；云端原 Java 缺少编译器，已安装完整 JDK。Debug 构建、2 项 JVM 测试、lint 和仪器测试 APK 构建通过。软件模拟器的系统引导尚未完成时 ADB 安装失败，设备用例待运行。Robolectric 运行时依赖被镜像 403 拒绝，Room 测试改用 Android 原生测试；JVM 测试验证字段字节数、日期、时间和规范化名称。
- 原生页面使用现行统一主题和通用容器，后续已加入共享记录边界和配色过渡，逐屏视觉验收待补齐。文件授权和设备迁移组合未验证。
- 下一步为流水、钱包管理、精确计算和统计。设备测试继续使用 API 35 软件模拟器或 CI。

## 阶段 2

- 实现钱包、独立核算、逐方向分类模式、通用及专属词表、跨币种转账、退款、共享钱包及日期范围的流水和统计。
- 反向审查后把重名分类查询改为预计算，并修正最近使用常规钱包的选择。退款累计、余额和分类总计采用任意精度；Room 保留事务及历史引用。
- 二次构建通过 Debug APK、仪器测试包、lint 和 5 项 JVM 测试。Room 用例包括并发超额退款、无效转账回滚、专属分类与历史编辑，等待设备执行。API 35 软件模拟器因云端内存上限退出。CI 已配置硬件加速设备测试。
- 下一步为数据交换及备份，不依赖线上 GitHub 凭据。

## 阶段 3

- 完整 JSON 从同一 Room 修订分批写出，严格解析后写入独立磁盘暂存库，再核对引用、同币种转账及退款约束。恢复前按当前修订校验保护文件，替换的事务同步提升任务代次。
- CSV 支持表头映射、UTF-8 BOM、引号与多行、名称映射、同批退款、导入凭据和事务回滚预览。复查修正了 BOM 放在引号表头前的解析及同秒文件名碰撞处理。文件夹备份使用完成标记，校验发布成功后才清理同数据集旧备份。
- 二次 Debug 构建、8 项 JVM 测试、lint、仪器 APK 构建通过。暂存恢复、未发布 v1 缺省字段、失败保护、CSV 批量回滚已加入 Room 设备用例。文件提供方授权、异常与低内存峰值仍待设备验证。
- 下一步为 GitHub CAS 版本核对、尝试接续、容量及端到端测试。

## 阶段 4

- 实现私有库及分支确认、Keystore 加密凭据、以固定提交读取及校验 blob、CAS 写入、自动调度和 Wi-Fi 限制、写入不明的接续、冲突覆盖／恢复确认和容量提醒。
- 反向审查修复了表单保存后可能读到旧的忙碌状态、切换归档用餐方式后历史制作关联的清除、云端恢复保护文件写完后的版本再核对、WorkManager 任务绑定和旧文件清理状态。增加记录到详情的共享边界、配色过渡以及离场页面触摸和无障碍交互保护。
- 第一轮 Debug 构建、14 项 JVM 测试、lint、仪器 APK 构建通过。MockWebServer 验证私库路径、授权异常、固定 ref 下载与 blob 校验、带前置 SHA 的流式上传、限流与容量阈值。该结果属于本地模拟 API 测试。
- 云端无 KVM。API 35 软件模拟器达到内存限制退出。API 30 软件模拟器在尝试安装时系统包管理服务尚未完整初始化。CI 启用硬件加速设备测试，仪器用例及日常记录／设置截图由该任务产生。
- 真实 SAF 授权和撤销、真机系统备份／传输、低内存大文件峰值、真实 GitHub 私库吞吐和多设备异常竞争需验收。API 26 无壁纸配色、API 31+ 动态取色、主题过渡及启动器图标需按设备实测。
- 原生系统日期和时间选择器及 Material 3 弹层与网页预览有平台差异。弹层采用组件的默认时序，完整的 250／180 ms 视觉对照、局部更新过渡、极端字号和逐屏比对尚待验收。32 MiB 文件大小估算在 GitHub 设置及已启用 GitHub 时的 CSV 预览使用流式计量。
- 第二轮复查后再次通过 Debug 构建、14 项 JVM 测试、仪器 APK 构建和 lint（0 errors, 13 warnings）。调试 APK v2 签名验证通过。SHA-256 为 `b25e3f33c000b0ddb9163eb685ac6d40150831e0a718c7ab88e833aa793066f2`。

## CI 验收

- PR #17 的首轮 Actions（44921490414）两项作业均在工具链步骤退出。运行器 PATH 中没有 `sdkmanager`，已改为显式安装 Android 命令行工具和 SDK 组件。应用代码与本地 APK 不受该修改影响。

- Actions 44921598730 的构建作业通过，已上传 APK 及 lint／JUnit 报告。API 35 硬件加速仿真实际运行了 14 个 Room／Compose 用例，全部通过。设备作业随后在取截图时失败，原因是 emulator-runner 逐行执行脚本，不能直接运行多行 shell 循环。已将截图命令改为独立单行。
- 交付复查增加 32 MiB CSV 预览估算及图像预设对比度回归，补齐原生日期和时间选择器深色样式，修正手动限流等待及未知写入先核对条件。选择同一目录重新授权可以清除失效的倒退修订游标。
- 最终本地回归通过 Debug 构建、15 项 JVM 测试（含 182 组配色对比断言）、仪器 APK 构建及 lint（0 错误、13 条警告）。调试 APK SHA-256 为 `00b19359726b5d1787149c3704ec99c2a8718e18ceb1405ffff73c36d1162a95`。从实际 APK 核对了 minSdk 26、targetSdk 35、系统备份关闭及两版排除规则。
- 导出和恢复暂存按批处理。业务列表仍会加载当前数据集的查询状态，接近结构上限的数据集需要在低内存设备上实测。

- 源码检查点 `b0dadc2` 的 Actions 44922941356 构建和设备作业均通过。API 35 再次执行 14 个仪器用例，覆盖 CSV 备份容量估算新增断言；已上传构建及测试报告。截图提取路径另行加固，在 Gradle 清理测试安装后重新安装并执行截图用例，上传前检查 PNG 文件头。

## 完整恢复生命周期复查

- 本地 JSON、文件夹和 GitHub 恢复的预览由 ViewModel 保留。确认后由恢复任务持有暂存库，完成或取消后释放。失败时将预览交回供重试，关闭预览时清理。
- 设备回归使用真实暂存库和独立的内存业务库，覆盖恢复中旋转、Activity 重建、一次提交、保护文件写入失败时保留业务数据及关闭预览后的清理。

## 现行 UI 同步复查

- 开发分支快进到 `5703297` 后按新版 `AGENTS.md` 对照功能规范、可编辑源稿、离线预览和 Android。对照时开发分支与 `main` 的设计文件一致。
- 修正首页品牌与三餐状态、共用导航和虚线记录卡片、用餐周历与筛选标签、流水右侧金额和每币种摘要、钱包余额卡片、设置分组及独立明暗预览。页内切换和日期、筛选变化使用共用 150 ms 淡入淡出，离场内容退出触摸与无障碍树。金额精度、筛选和统计的既有计算由账本数据层提供。
- 网页源稿同步周历、账本金额、钱包编辑入口、设置和外观子页。重新生成两份 HTML 和校验清单。Chromium 实测 320／430 CSS px 视口下的浅色和深色布局、跨月周历、钱包编辑、外观草稿和主要导航。
- 增加原生周历选择、320 dp 深色流水布局、钱包入口与余额用例。CI 提取首页、设置及深色窄屏流水 PNG。云端工作区无 KVM，原生设备用例通过 CI 运行。
- 本地两轮 Debug 构建、15 项 JVM 测试、lint 和仪器 APK 构建均通过。lint 有 13 条既有警告，0 错误。已检查 JavaScript 语法、预览 SHA-256 和 Git 差异。
- 待验收范围包括系统选择器、Material 弹层与网页的 250／180 ms 时序差异、真实动态取色、极大字体和原生逐屏像素比对。网页使用示意图标、虚构数据和近似色板。

## 固定测试签名

- `kitsune-debug` 的独立签名作业读取仓库 Actions Secret 且核对已批准的证书指纹。普通验证与仪器测试继续使用运行器的临时签名，产物为 `kitsune-debug-ci`。
- 本地执行了工作流实际签名脚本。两份内容不同且使用临时证书的输入 APK 重新签名后均通过同一证书校验，包名和版本号一致。另验证了不匹配证书拒绝上传、缺少 Secret 时跳过签名及临时密钥文件清理。
- 当前云端访问 GitHub Actions Secrets API 返回 403，尚未配置仓库密钥或验证真实 CI 的固定签名产物。

## 按 HTML 逐页复查 Android UI

- 修改前检查点为 `0197088`。比较了同版本离线预览的首页、用餐列表／筛选／统计／表单、账本／钱包／统计、金额计算器、详情与删除确认，以及设置列表和分类管理。外观与调色板页面的专属界面与操作沿用原实现。
- 应用预设和自选主色的展示角色按 HTML 生成。共用表单使用标签与输入框分行、细描边和卡片底色。导航、三餐和流水使用同源 Lucide 图标，首页狐狸使用同源插画。系统壁纸配色仍采用设备实际值。
- 修正金额对齐、千分位、账目详情分组、钱包／日期筛选、用餐录入多选和统计、计算器键盘、分类管理以及删除确认。金额解析、核算和持久化沿用原数据契约。HTML 的演示范围之外，备份、导入导出和转账使用相同 Android 组件体系。
- Chromium 实测浅色、深色及 320／430 CSS px 视口的渲染与交互，并提取默认配色给 Android 回归测试。API 30 软件模拟器启动后安装失败，API 35 CI 负责设备回归及截图。系统日历、文件授权和虚拟键盘由平台呈现，弹层精确时序仍需专项验收。
- 本地 Debug APK、仪器测试 APK、16 项 JVM 测试和 lint 通过。签名证书 SHA-256 与固定测试证书一致。离线预览通过源稿哈希校验、详情币种、删除取消及计算器回填走查。
- API 35 首轮发现计算器显示结果后触摸“使用此金额”未回填。调整计算器底部操作的布局，让表达式及键盘独立滚动，并增加输入焦点下直接触摸回填的回归断言。
- 短弹层按等号后回到结果输入框。设备用例验证结果可见及两种回填方式，独立截图步骤校验其仪器测试结果后再提取图片。

## 子页滑动和底栏

- 进入子页时的底栏移除曾使页面过渡区域首帧增高。现在过渡区域独立测量，一级页面预留底栏高度，子页横向覆盖或揭开固定底栏。网页源稿和生成预览同步；子页覆盖期间，离场底栏退出交互。
- Chromium 实测 320／430 CSS px 的浅色／深色进退中间帧，以及减少动态效果时的即时切换。云端 Debug APK、仪器测试 APK、16 项 JVM 测试及 lint 通过（0 错误，13 条既有警告）。固定页面区和底栏坐标的 Compose 回归由 [PR #20](https://github.com/sirarikako/KitsuneApp/pull/20) 的设备作业运行。

## 系统壁纸配色层次

- Android 动态配色分别使用系统中性色阶绘制页面背景和卡片。浅色页面用低层容器色，卡片用最浅容器色；深色页面用系统底色，卡片用标准容器色。外观草稿和应用界面共用同一映射，网页示意配色已核对并重新生成。
- Chromium 在 320／430 CSS px、浅色／深色下验证了草稿、设置及首页、用餐、账本的卡片层次。Debug APK、仪器测试 APK、16 项 JVM 测试及 lint 通过（0 错误，13 条既有警告）。[PR #20](https://github.com/sirarikako/KitsuneApp/pull/20) 的 API 35 设备作业执行浅色和深色像素及文字对比度回归。

## 预设调色盘的底色色阶

- 五套预设各自以种子色和中性灰生成页面、卡片、柔和底色和描边。浅色及深色都以略亮的卡片与页面区分层次。应用和草稿预览采用同样的颜色规则，Android 和离线 HTML 同步。
- Chromium 验证五套预设在 320／430 CSS px、浅色／深色下的草稿、首页、用餐、账本和设置，共 20 组。实际页面色值与 Android 测试基准一致。Debug APK、仪器测试 APK、17 项 JVM 测试及 lint 通过（0 错误，13 条既有警告）。[PR #20](https://github.com/sirarikako/KitsuneApp/pull/20) 的 API 35 设备作业核对新版深色账本像素并重新生成截图。

## 冷启动外观

- 原生启动窗口和读取中的 Compose 界面共用随系统明暗变化的中性资源。主题从数据库首次可用时直接显示，之后在同一明暗模式内应用配色仍使用渐变。离线预览的空画布采用相同中性底色。
- Chromium 实测 320 CSS px 浅色和 430 CSS px 深色的空画布、保存预设及首屏动画状态。Debug APK、仪器测试 APK、17 项 JVM 测试及 lint 通过。已从 APK 核对浅色／深色资源及 API 27 起使用的启动导航栏属性。[PR #20](https://github.com/sirarikako/KitsuneApp/pull/20) 的设备作业检查启动窗口和 Compose 首帧像素。

## 文件夹备份时区

- 自动备份及写入已授权目录的恢复前备份，从同一快照时刻派生 `+0800` 文件名与 `+08:00` 导出时间。JSON 中的审计和导入凭据时间也用 UTC+8。恢复后按原时刻存为 UTC，业务日期及账目发生时间保留原值。目录可同时识别 `Z` 和 `+0800` 文件，按实际时刻与数值序号排序。
- 本地 Debug APK、仪器测试 APK、20 项 JVM 测试及 lint 通过。命名单测覆盖跨日、旧格式、同秒序号及混合排序。[PR #20](https://github.com/sirarikako/KitsuneApp/pull/20) 的设备作业检查两种文件夹快照的全部绝对时间和恢复后的 Room 记录。

## 完整备份统一时区

- 所有完整快照共用 UTC+8 序列化，涵盖 GitHub、手动导出、文件夹和恢复前保护。单次保存建议文件名带 `+0800`。恢复摘要和备份状态将旧 UTC 时间按实际时刻换算后显示。
- 本地 Debug APK、仪器测试 APK、21 项 JVM 测试及 lint 通过。命名回归覆盖跨日的手动及保护备份。[PR #20](https://github.com/sirarikako/KitsuneApp/pull/20) 的设备作业检查三种完整快照恢复、旧 UTC 文件读取和新格式的云端容量估算。

## 钱包范围弹窗

- 流水和统计共用居中弹窗。常规与全部模式提供范围说明，手动模式展开钱包列表和独立核算标识。切换模式保留手选草稿；应用、取消与恢复默认按设计提交或丢弃范围。Android 与离线预览同步。
- Chromium 验证 320／430 CSS px、浅色／深色的三种模式和提交路径，以及 180 ms 居中动效和长列表滚动布局。本地 Debug APK、仪器测试 APK、21 项 JVM 测试及 lint 通过。[PR #20](https://github.com/sirarikako/KitsuneApp/pull/20) 的设备作业验证手选和恢复默认，并采集常规与手动模式截图。

## 多层子页面返回动效

- 过渡保留进入和离开时的栈深度。全屏子页进入时从右侧滑入，逐层返回时向右滑出，上一级从左侧滑回。Android、公共动效规范和离线预览已同步。
- Chromium 验证设置与外观页之间的滑动方向、固定底栏和减少动画，覆盖 320 CSS px 浅色与 430 CSS px 深色。本地生成 Debug APK 和仪器测试 APK，21 项 JVM 测试及 lint 通过（0 错误，13 条既有警告）。[PR #20](https://github.com/sirarikako/KitsuneApp/pull/20) 的设备作业包含「设置 → 用餐方式 → 下厨」的页面返回和系统返回回归。

## 用餐记录单行输入

- 新增和编辑共用单行菜品、备注输入框。Android 以空格显示原文中的换行，仍按原文保存。用餐设计规范和离线 HTML 已同步。
- Chromium 实测 320／430 CSS px 下的浅色／深色布局、长文本横向滚动及新增、编辑往返。本地 Debug APK、仪器测试 APK、21 项 JVM 测试及 lint 通过（0 错误，13 条既有警告）。[PR #20](https://github.com/sirarikako/KitsuneApp/pull/20) 的设备作业覆盖一行排版和包含换行的原文保存。

## 账本统一日期范围

- 流水与统计顶部合并为同一日期控件。按月保留左右切月，弹窗提供年份与 12 个月份按钮，也可选择自定义起止日期。切换模式保留草稿，应用后两页共享范围，取消后保留原选择。Android、正式设计和离线 HTML 已同步。
- Chromium 验证 320／430 CSS px 下的浅色／深色布局、直接选年月、跨月范围边界、统计金额、焦点及钱包弹窗回归。本地 Debug APK、仪器测试 APK、21 项 JVM 测试通过。Lint 无错误，13 条既有警告及 3 条 Espresso 测试依赖版本提示。[PR #20](https://github.com/sirarikako/KitsuneApp/pull/20) 的设备作业覆盖两种选择方式、原生日历和应用后的账本数据。

## 本地备份缺失后重建

- 文件夹备份任务核对最新发布的 JSON 和完成标记。任一缺失时重新生成并校验当前修订，成功发布后更新 UTC+8 状态时间。残留标记预留同秒序号。
- 本地 Debug APK、仪器测试 APK、22 项 JVM 测试和 lint 通过（0 错误，16 条既有警告）。新增同秒标记碰撞单测。[PR #20](https://github.com/sirarikako/KitsuneApp/pull/20) 的 Android 仪器用例通过测试文档提供方覆盖删除 JSON／标记、写入异常保留旧成功时间和重建后的恢复预览。

## 钱包卡片和支出颜色

- 钱包卡片突出余额，右上角铅笔打开编辑，底部文字进入钱包分类，名称旁保留独立核算与归档标识。流水、账目详情及外观预览共用独立的琥珀色支出角色。Android、功能规范及离线 HTML 已同步。
- Chromium 在 320／430 CSS px 浅色及深色下验证两个入口、金额色和卡片布局，样例卡片从约 243 px 降至 198 px，支出文字与卡片对比度分别为 6.13:1 和 7.16:1。Debug APK、仪器测试 APK、22 项 JVM 测试及 lint 通过（0 错误，16 条既有警告）。[PR #20](https://github.com/sirarikako/KitsuneApp/pull/20) 的设备验证包含窄屏钱包截图、流水金额颜色及 Android 系统配色对比度。

## 用餐切周与账本分类比例条

- 日期条提供上一周和下一周，保留星期几并同步录入日期。账本收入和净支出分类复用横向比例条，按币种分组并显示原始有符号金额。负净额使用绝对值参与条长计算，零金额仅显示读数。Android、规范及离线预览已同步。
- Chromium 验证 320／430 CSS px 的浅色和深色布局、连续切周、日期边界、跨月跳转及带负净支出的多币种分类。Debug APK、仪器测试 APK、22 项 JVM 测试及 lint 通过（0 错误，16 条既有警告）。[PR #20](https://github.com/sirarikako/KitsuneApp/pull/20) 的设备用例覆盖切周后打开餐次、退款负净额、零金额和币种隔离。

## GitHub 备份操作、分类详情与日期时间选择

- GitHub 备份状态卡展示上次成功时间并突出「立即备份」。核对与恢复单独归组，覆盖和恢复保留确认及原有保护流程。分类列表保留名称与状态，详情集中改名、数字排序和启停，通用模式下仍可维护已保存的专属分类。
- Android 日期和时间使用共享的主题圆角弹窗与 Material 3 日历、24 小时时钟，支持格式化输入，窄屏日期直接显示输入框。网页同步备份和分类布局，日期时间由浏览器控件呈现。
- Chromium 验证 320／430 CSS px 浅色和深色下的操作层级、示例确认与取消、分类独立范围、排序和草稿。Debug APK、仪器测试 APK、22 项 JVM 测试和 lint 通过（0 错误，16 条既有警告）。云端本机缺少 KVM，日期范围与 24 小时时间回归由 [PR #20](https://github.com/sirarikako/KitsuneApp/pull/20) 的 API 35 作业运行。实际 GitHub 私有库和真机仍需独立验收。

## 日历直接选择年月

- 用餐与账本共用日历顶部的年月入口。展开后输入年份并点月份可直达该月，左右箭头与滑动可逐月浏览。仅确认选中的日期才提交，窄屏继续支持格式化输入。
- 离线预览在用餐日期入口演示该流程。Chromium 验证 320／430 CSS px 浅色与深色下的闰日、年份边界、切月、确认和取消。Debug APK、仪器测试 APK、22 项 JVM 测试及 lint 通过（0 错误，16 条既有警告）。Android 仪器用例覆盖无效年份、跨年跳月、逐月回切、闰日与取消，[PR #20](https://github.com/sirarikako/KitsuneApp/pull/20) 的 API 35 作业使用标准宽度设备配置并采集两张日历截图。

## 默认钱包与紧凑钱包卡片

- 钱包新增和编辑支持设置单一本机默认钱包。新建账目优先预选该钱包，独立核算钱包也适用。钱包页在卡片右上角并列放置分类和编辑按钮，减少内边距与纵向间距。
- Chromium 验证 320 CSS px 浅色与 430 CSS px 深色。样例卡片从约 198 px 降至 132 px，两个图标均打开对应钱包。验证了首页和账本预选独立核算默认钱包、重新加载后保留选择、取消设置后回退，以及常规流水仍排除独立核算钱包。
- 用 SQLite 核对 Room 生成的 1 → 2 迁移，原状态行保留，默认钱包 ID 初始为空。新增仪器用例覆盖原生数据库迁移、默认钱包优先级、归档与删除。Android 工作流会在构建与设备测试通过后使用现有固定测试证书签名。

## 钱包默认收支类型

- 钱包新增和编辑页可开启“默认记为收入”。新建表单在用户明确选择类型或分类前，随所选钱包预选收入或支出并匹配分类。编辑历史账目时使用原类型，退款和手选的转账使用对应类型。
- Chromium 在 320 CSS px 浅色和 430 CSS px 深色下验证了默认收入、换钱包、手动覆盖、重新加载、取消和关闭。SQLite 核对了 Room 2 → 3 迁移保留旧钱包数据并继续默认支出。

## 用餐统计月份选择

- 统计页日期范围可打开月份选择，支持逐月浏览及指定年份和月份。应用时仅更新日期范围，继续使用已应用的其他筛选条件。Android 和离线预览复用账本的年月选择控件。
- Chromium 在 320 CSS px 浅色和 430 CSS px 深色下验证本月、上月、取消、闰月日期、保留关键词、“所有时间”和重置，并核对账本自定义日期。Android 设备用例覆盖月份选择与现有统计筛选的组合。

## 流水合计与多选筛选

- 当前同币种钱包均设为“默认记为收入”时，流水合计以大字显示收入。类型和分类支持独立多选、全选和全不选，同名分类按规范化名称匹配。
- Chromium 验证 320 CSS px 浅色和 430 CSS px 深色下的收入优先、同币种混合偏好、同名分类跨钱包和收支方向匹配、多选、全选、全不选、关键词、取消和重置。新增 Android 布局及 JVM 回归用例。

## 用餐方式切换、失效筛选条件与餐次排序

- 编辑用餐时切到其他方式再切回原方式，不再清除历史制作分类；表单暂存已选分类，是否清除以保存时的最终方式为准。编辑已有记录时，原记录引用的停用方式和制作分类始终允许重新选择，停用方式显示“（已停用）”标识，新建记录仍只允许选择启用项目。离线预览同步上述交互。
- 记录和统计的已应用筛选会移除指向已删除方式或制作分类的条件并同步写回原筛选状态，保留其他有效条件及默认本月统计逻辑，避免恢复旧备份后已解除的条件重新生效；标签、计数与结果保持一致；方式为空显示“未填写”，无法解析的方式显示“已删除的方式”。
- 用餐数据按日期倒序、同日按早餐、午餐、晚餐读取，修正此前按餐次标识字母排序的问题。
- 本地 Debug／Release 构建、JVM 测试（新增 `MealFilterTest`）、Debug／Release lint 及仪器测试 APK 构建通过。新增的 Room 和 Compose 设备用例由 CI 的 API 35／36 模拟器运行；本机无 KVM，未在本地运行设备用例。

## Android 依赖与构建工具链升级

- 分阶段将构建工具链与依赖升级至相互兼容的最新稳定版本：Gradle `9.9.2`、AGP `9.5.3`（迁移至内置 Kotlin，移除 `org.jetbrains.kotlin.android`）、Kotlin `2.4.21`、KSP `2.3.14`、Room `2.8.5`（保持 Room 2.x 与现有 schema 兼容，未迁移至破坏性大版本 `androidx.room3`）、Compose BOM `2026.11.01`（Compose UI `1.13.0`、Material3 `1.5.0`，已确认 `ModalBottomSheet` 支持 `sheetGesturesEnabled` 参数）、Activity `1.13.0`、Lifecycle `2.11.1`、WorkManager `2.12.0`、MaterialKolor `6.0.0`（切换至 `material-kolor-material3`，并显式指定 `ColorSpec.SpecVersion.SPEC_2021` 保持原有主题配色不变）、Gson `2.15.0`、OkHttp／MockWebServer `5.5.1`、AndroidX JUnit `1.3.0`、Espresso `3.7.0`。
- 保持 `minSdk = 26`、`targetSdk = 36` 不变；因 Compose `1.13.0` 与 Lifecycle `2.11.1` 的 AAR 元数据要求，仅将 `compileSdk` 升至 `37.1`，并将 Build Tools 更新至 AGP 9.5 最低要求的 `36.0.0`。同步替换 `app/build.gradle.kts` 中已废弃的 `res.srcDir`。
- 本地 Debug／Release 构建、35 项 JVM 单元测试（含主题色精确比对与 OkHttp／MockWebServer 备份测试）、Debug／Release lint（0 错误，20 条既有／targetSdk 提示警告）及仪器测试 APK 构建通过；API 35／36 模拟器设备测试与固定测试签名覆盖安装验证由 GitHub Actions 执行。

## 底部弹窗拖动关闭手势统一优化

- 合并 Material3 `1.5.0` 升级后，在公共组件 `FloatingSheet`（覆盖流水筛选、钱包范围、分类选择、钱包选择、币种选择、用餐方式、CSV 映射与金额计算器）及 `DesignSheet` 中启用原生 `sheetGesturesEnabled = false`，并迁移已废弃的 `rememberModalBottomSheetState` 与 `BottomSheetDefaults.windowInsets` 至 `rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))` 及默认窗口边距。
- 移除多余的内容区手势拦截和嵌套滚动拦截代码，仅在 `FloatingSheet` 顶部小横条及标题区保留自定义下拉关闭与回弹手势：下拉达到阈值（默认 `100dp`，小屏按面板高度适配且不低于 `56dp`）或明显快速下拉（`≥ 800dp/s`、位移 `≥ 24dp` 且松手前未停顿）时平滑关闭；轻微拖动或快速下拉后停顿（`≥ 100ms`）再松手则自动回弹。内容区连续滑动、列表到顶继续下滑与底部操作按钮均由原生控件独立处理，不会误关闭弹窗。
- 检查日期选择（`DateSelectionDialog`／`LedgerPeriodDialog`／`MonthPickerDialog`）与时间选择（`TimeControl`）：均为居中弹窗（`Dialog`／`AlertDialog`），无下拉关闭手势。
- 同步更新 `docs/features/01-common.md`、`docs/features/05-ledger.md`、`docs/testing/ACCEPTANCE.md` 与离线网页预览；补充 `SheetGestureTest`（含快速下拉停顿回弹单测）和 `BottomSheetGestureTest`（含连续快速上下滑、列表到顶反复下滑及快拉停顿松手回归）。本地通过 Debug／Release 构建、38 项 JVM 单元测试、Debug／Release lint（0 错误）及仪器测试 APK 构建；API 35／36 模拟器设备测试与固定签名覆盖安装由 GitHub Actions 验证。

## 用餐记录筛选体验优化

- 将原本全屏滑入的“筛选用餐”子页（含二级方式弹窗及更多分类弹窗）改造为与记账流水一致的共用底部悬浮筛选面板（`MealFilterDialog` / `mealFiltersDialog`），内含关键词前置、日期范围，以及餐次、计划在家吃、用餐方式与制作分类全维度平铺多选芯片（全不选为不限，全选保留选中态不自动折叠）和固定吸底“重置条件／应用筛选”操作；记录与统计共用同一面板并各自保留已应用条件，编辑页超过 8 个制作分类时继续使用统一底部多选面板。
- 固定“用餐 → 记录”顶栏左右结构：筛选态移除重复的“按日浏览”返回按钮，左侧等宽框显示`范围：…`摘要并可点击调出筛选面板，右侧固定位置显示高亮的`筛选 (N)`（统计页存在非日期条件时同步高亮计数）；按日浏览已记录卡片有制作分类或备注时展示次要摘要行，缩小按日与筛选列表的视觉落差。
- 实现无条件自动回到按日浏览（A1）：应用空筛选、点击条件标签的关闭图标逐个移除至最后一个条件、点击“清除筛选”、引用的方式／分类被删除导致条件归零，或在 Android 筛选结果页按系统返回键，均立即清除记录筛选并回到按日浏览。
- 从记录筛选结果点开已有记录进入编辑页时，顶栏右侧提供“查看当天”按钮（B1），点击后丢弃编辑草稿、清除记录筛选并定位到该条记录所属日期的按日浏览（使用普通子页滑出过渡）。
- 同步更新 `docs/features/03-meals.md`、`docs/features/01-common.md`、`docs/testing/ACCEPTANCE.md`、`docs/ui/README.md` 与 `docs/ui/src/` 离线网页预览；补充 `MealFilterTest` 单元测试，并更新 `SelectionSheetsTest` 与 `NavigationTest` 用例。
- 排查 PR #45 的 API 35 仪器测试超时：诊断截图与 `dumpsys window`／`logcat` 确认冷启动阶段 `com.google.android.apps.nexuslauncher` 首帧耗时临界触发系统 ANR 弹窗（`Application Not Responding: com.google.android.apps.nexuslauncher`），长期占据顶层窗口焦点并拦截软键盘、`KEYCODE_BACK` 与遮罩 `input tap`；新增 `.github/scripts/prepare-android-emulator.sh` 在开测前抑制并清理冷启动系统异常弹窗，同时修正仪器测试中 `executeShellCommand` 未等待管道结束与弹窗／主窗口焦点切换的竞态，补充真实页面遮罩点击丢弃草稿及系统返回键／边缘返回手势回到原浏览日期的端到端断言。

## 记事模块 P1～P3

- P1（`7d3eb62`）新增 Room v5 记事实体、初始记入者、完成时间维护、停用和统一修订。生成的 Room 迁移 SQL 在 SQLite 验证了旧表结构、归属、修订和外键，并将迁移用例扩展至从 v1～v4 升级。
- P2（`f1e3ad0`）接入五项导航、记事及设置页面、列表筛选与首页概览。Debug、仪器 APK 和 46 项 JVM 测试通过。生成网页在 Chromium 320 px 浅色／420 px 深色执行了搜索、筛选、保存、退出确认、删除与首页开关。
- P3 接入 JSON v3、v1／v2 恢复提示与保护、记事 CSV。新增往返、旧版恢复保护、非法引用、重复及事务回滚用例；固定签名覆盖测试增加记事正文、主数据引用与偏好。阶段测试和最终交付证据以本分支对应的 Actions 运行结果为准。
