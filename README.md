# 要求—文件对照表（OwnBox 补丁集）

底包：Own716/OwnBoxForAndroid **v26.11.24**，commit `86b6c31a`。
参考：MyBox .85，commit `db83f95f`（Z1Y2Y/OwnBoxForAndroid `mybox` 分支）。
移植后状态：test6，test1 分支 HEAD `08cd4562`（= 远程 test1 `d9bd716a`）。
正式版修复后状态：26.11.24.5，formal-26.11.24 分支 HEAD `bd6103c4`
（远程 `191caa18`；26.11.24.1 的 Play 修复 3 项 + 26.11.24.2 的 B-list 修复 6 项
+ 26.11.24.3 的订阅无变化不弹对话框 1 项 + 26.11.24.4 的工具页底部遮挡修复 1 项
+ 26.11.24.5 的自定义图标页底部遮挡修复 1 项，
见 15、16、17、18、19）。
要求来源：`~/workspace/ownbox/REQUIREMENTS-26.11.24.md`（15 项）。

## v26.12.12 换底包（2026-12-13）

底包换成上游正式版 **v26.12.12**，commit `2febdba1`（汇总 26.12.1.1–.71-preview；相对上一底包
v26.12.1.27-preview `3eebbc85` 326 文件 +48854/-3693；SINGBOX_VERSION alpha.17 → **v1.15.0-beta.1**）。
正式版状态：**26.12.12 / 2695**（nb4a VERSION_CODE 保留上游 632，workflow 用
`-PoverrideVersionCode=2695`；包名 com.ownbox.fork、应用名 MyBox）。formal 历史不改写：
换底包提交叠在 26.12.1.16 `c2302af2` 之上（树 = 底包 + 36 块补丁 + 身份），CI 结果见
“校验结果（26.12.12）”。

应用顺序不变：`00a → 00b → 00c → 01 → … → 11 → 13 → 14 → … → 31 → 33 → 34 → 35 → 36 → 37 → 38 → 39 → 40 → 41 → … → 52`（无 12、32；
00 是测试版身份，正式版不贴）。

## v26.12.12.1（2026-12-13）

在 26.12.12 基础上出 **26.12.12.1 / 2696**（nb4a VERSION_NAME 26.12.12.1、VERSION_CODE 633；
workflow 用 `-PoverrideVersionCode=2696`），补丁集增至 **37 块**（00a–35 + 本轮新增 36）。
本轮四项改动全部围绕“改路由规则时别打断我”，详见下面 36 号补丁小节：

1. 规则变更触发的服务重载不再作废旧探测结果、不清已提醒、不全量重测；
2. 路由页/编辑页期间不弹模态告警框、不发系统通知（跨进程静默标记）；
3. 流量异常门槛 15 秒/2KB → 30 秒/8KB，后台探测单次超时保底 8 秒，确认失败先等 30 秒观望再发通知；
4. 主代理是策略组时，对照探测改用组里当前选中的出站节点（原先直接跳过对照）。

代码提交 `a62bb361` + `09484c01` + `20438821`（第二个并入 `RouteSettingsActivity` 已有的
`onResume` 覆写、修掉重复覆写；第三个修正契约测试里的守卫匹配），workflow 期望由 `184a840a` 另提交。CI 与 APK 校验结果见
“校验结果（26.12.12.1）”。

## 校验结果（26.12.12.1，2026-12-13）

- formal HEAD `20438821`（叠在 26.12.12 `41fc21cb` 之上，3 个功能/修复提交 + 1 个 workflow 提交，非强推）。
- **重放校验**：全新 v26.12.12（`2febdba1`）副本按 `00a → 00b → 00c → 01 → 02 → … → 31 → 33 → 34 → 35 → 36`
  顺序（不含 00）逐块 `git apply --check` + `git apply`，**37 块全部干净贴上、零冲突、零 .rej**；重放树与
  formal `20438821` `diff -r` 仅差 10 个文件：`preview.yml`、`release.yml`（上游 action 版本）、
  `test1-artifact-only.yml`（只在 formal）、6 个身份文件（`Constants.kt`、`OwnBoxWidgetProvider.kt`、
  `values/strings.xml`、`values-zh-rCN/strings.xml`、`shortcuts.xml`、`DashboardManagerTest.kt`）+ `nb4a.properties`。
- **CI**：Formal Artifact Only run **49074290030**（head `20438821`）一次通过：versioned sing-box
  patch 回归、libcore Go 测试、`app:testPreviewDebugUnitTest`（BUILD SUCCESSFUL 2m22s，509 tests，
  含新增的 6 个 RouteNodeHealthTest 用例与 4 个 RouteNodeQuietWiringTest 契约用例）、签名/身份/ABI 自检全过。
  前一轮（`09484c01`）只挂在本轮新写的契约测试守卫匹配上（应用代码已编译通过），已修。
- **APK**：artifact `MyBox-26.12.12.1-arm64-v8a`（id `16659662527`，到期 2026-12-20 06:04 UTC），
  26,118,936 字节，SHA256 `28edd93743e40555e89737712ab6ae492143bca0d83c3f5581df2d4a888eb23d`
  （与 CI 的 sha256sums.txt 一致），本地 `downloads/MyBox-26.12.12.1-arm64-v8a.apk`。
  独立核对（自带 AXML/DEX 解析脚本 `tmp/apk_verify.py`）：manifest 包名 `com.ownbox.fork`、
  versionName `26.12.12.1`、versionCode `2696`、minSdk 21 / targetSdk 35；CI 侧 aapt 报
  `label=MyBox versionName=26.12.12.1 versionCode=2696 ABI=arm64-v8a`；证书
  CN=OwnBox Personal，SHA256 `a9094d2fa0f54b4f35bbf9e86feb7a9a419b832894b21ef45bdcaff7838616bf`；
  只有 `lib/arm64-v8a/libgojni.so`，`classes.dex` + `classes2.dex`。
- **DEX 抽查**：`routeNodeControlProfileId`、`routeNodeQuietUntilMs`、`routeNodeRuleReloadAtMs`、
  `scheduleFailureNotification`、`routeNodeProbeTimeoutMs`、`isRouteNodeQuiet` 均在；
  `showHealthDialog` / `maybeShowHealthDialog` / `suppressHealthDialogOnce` 已消失；
  `com.ownbox.app` / `MyBoxTest` 均无；`route_node_checking_keep_rows` 在 DEX 与 resources.arsc 中。
- 未真机测试，待用户装机验收。重点：① 告警条里多条规则指向同一失效节点时，改完一条返回、其余失败行
  仍在且可点，不再整片消失；② 连续改几条不弹模态框；③ 改规则期间与保存返回后不弹系统通知；
  ④ 后台误报变少（需 30 秒/8KB 持续无回包才测），确认失败约 30 秒后才响，真挂仍会标红；
  ⑤ 主代理用策略组时，路由节点真挂仍能排除本机网络波动并标红。

改编情况（相对 v26.12.1.27-preview 版补丁文件）：

| 情况 | 补丁 |
|---|---|
| 原样贴上（文件未改） | 00b、00c、02、03、05、08、10、11、14、15、17、18、20、24、26、31、33、34（18 块） |
| 改编后重新生成 | 00a、01、04、06、07、09、13、16、19、21、22、23、25、27、28、29、30、35（18 块） |

改编要点：
- **00a**：上游 strings.xml 内容变化，按新底包重新生成（仍为两份 strings.xml 整文件 CRLF→LF）。
- **01**：MainActivity 上游别处改动导致偏移，内容与旧版逐行一致，仅重新生成。
- **04**：上游重写 `formatPreviewSummary`（去掉 `type` 参数，改显示 `ui_pool_counts` 池计数）；保留上游新文案，
  混合型策略组的 `balancer_preview_summary_mixed_extra` 追加改用 `DataStore.balancerType` 判断。
- **06**：N3（fallback 保持 resolver 顺序）上游已修（`isPriorityMode() || isFallbackMode()`），该 hunk 丢弃；其余不变。
- **07**：上游把标题从 `balancer_settings_autoselect` 改成 `balancer`（“策略组”）；仍按 .85 设为
  `balancer_settings`（“策略组设置”），N1 的 `legacyDropdownTouched` 恢复行一并落到新位置。
- **09**：`libcore/box.go` 的 `activeConnectionItem` 上游新增 `StrategyGroup/StrategyMember`，与我们的
  `ActiveOutbound` 合并，`buildConnectionItem` 照旧改为 `BoxInstance` 方法；版本化 libcore 补丁目录
  `v1.15.0-alpha.17/` → `v1.15.0-beta.1/`（4 个文件内容不变，beta.1 上 `test_patches.sh` 三包通过）。
- **13**：AAAA reject `addAll` 块挪到上游新增的 `landingProbeDnsRule` 插入之后。
- **16**：ConfigBuilder 6 个 hunk 手贴——上游给 QUIC reject 规则加了 `.excludeAwgTransport(...)`，连同后缀整段删；
  Play DNS 专线改为追加在用户 DNS 规则之后，上游新增的 `landingProbeDnsRule`（落地 IP 探测域名 → dns-remote）
  保持上游的“插在首条 dns-direct 之前”。
- **19**：`ListListener` import 挪到上游新增的 `ToolboxUiHelper` import 之后。
- **21**：上游改了 `renderBasicInfo`（改用字符串资源）与卡片边距/描边/标题字重；仍整段恢复 .85（函数删除、
  `layout_group_item.xml` 与 26.12.1.16 formal 完全一致）。
- **22**：上游新增的 `syncSnackbarAnchorPosition(style = DataStore.bottomBarStyle…)` 引用了已删的设置，
  改为 `style: Int = 2`（否则编译失败）。
- **23**：`MotionIntensityDialog.kt` 删除段因上游改了 2 行而失败（`--reject` 不报），已补删；其余偏移。
- **25 / 27 / 29**：上游把经典样式 FAB 的 `bottomMargin` 从 0 改成 `navInset + 18dp - ringHalf`（锚定凹槽），
  25/27 的补偿块落到该行之后，29 照旧解锚并以 `notchBottomMargin` 取代；29 的 FAB 尺寸监听插在上游新增的
  snackbar 锚点监听旁边。
- **28**：节点列表滚动驱动按新位置重写，保留上游新增的快速滚动条拖动时不驱动底栏（`isFastScrolling`）；
  StatsBar 的 `setStatusIpVisible/setStatusTitleVisible` 替换与切换锁冻结守卫重贴在上游落地 IP 按 profile 校验、
  文案资源化之后。
- **30 / 35**：新字符串改为追加到文件末尾（上游在 `strategy_check_done` 后加了大量字符串）；健康告警条插在
  上游改名的 `SmoothFastScrollRecyclerView` 之前；MainActivity 连接后巡检钩子落到新位置。

与上游新功能的关系（真机验收时留意）：
- **底栏 / 动效 / 侧栏 / 关于页**：上游 26.12.12 重做了侧栏底部（设置胶囊 + 圆形「关于」）和关于页，这两处
  补丁未碰，跟上游走；22 的底栏样式写死 2、23 的动效强度恒 0 不变。上游 snackbar 锚点计算对经典样式以
  “FAB 锚定 stats”为前提取实测位置，29 解锚后走其回退估算（底栏顶 − FAB 高/2），提示条位置可能与上游略有出入。
- **路由节点健康（30/33/34/35/36）**：上游没有对应功能，无冲突；上游的「策略组稳定性/检查时机」改动在
  autoselect/loadbalance 内部，与路由节点探测互不调用。
- **路由规则 OR 语义**：见 REBASE-GUIDE 第 3 节 v26.12.12 第 6 条——来自 OwnBox 自身的子规则拆分（formal
  早已包含），sing-box beta.1 未改规则匹配；13/14/15/16 不依赖跨字段 AND。

## 26.12.12.1 重出（2697，2026-12-13）：路由编辑页没改动不再提示保存

用户实测：路由设置里点进规则编辑页，什么都没改直接返回，却弹“是否保存修改”。本轮只改这一个问题，
版本名仍是 `26.12.12.1`：`nb4a.properties` VERSION_CODE 633 → **634**，workflow
`-PoverrideVersionCode=2697` / `EXPECTED_VERSION_CODE=2697`；补丁集增至 **38 块**（00a–36 + 新增 37）。

补丁 **37-route-editor-dirty-guard.patch**（5 文件）：

1. `route_preferences.xml`：规则 JSON 的界面映射控件全部标 `app:persistent="false"`（22 个 `rr_*`
   Preference；`rr_advanced` 是分类条目，本来就不存值）。运行期 `RouteRulePreferences.bind()` 也会置
   `isPersistent=false`，但控件挂载、回填显示值时生效的是 XML 属性，回填值会被当用户修改写进
   `profileCacheStore`，触发 `onPreferenceDataStoreChanged` 把 `dirty` 误置成 `true`。
2. `RouteSettingsActivity.onPreferenceDataStoreChanged`：忽略 `rr_` 前缀 key（防御性兜底）。
3. `needSave()`：不再只看共享的 `DataStore.dirty`，改成和打开时的快照比对——`RouteDraft.signature()`
   只序列化 `RuleEntity` 真正会保存的 12 个字段；基线在所有控件回填完成后记录，旋转/重建用
   `onSaveInstanceState` 还原；新建规则带预填条件（连接页「按域名/按应用创建」）仍保留一次退出确认。
4. `RouteRulePreferences`：`rr_` 前缀收成 `KEY_PREFIX` 常量，bind/refresh 共用。
5. 新增 `RouteSettingsDirtyContractTest`（4 用例）：XML 里每个 `rr_*` 必须 `persistent=false`、
   重载同一规则签名不变、12 个保存字段任一变化签名必变、编辑页接线（基线在 `bind()` 之后记录、
   `rr_` key 被忽略）。

说明：androidx 的 `persistString`/`persistBoolean` 对“写入值与已存值相同”有短路，所以具体是哪个控件、
哪一次回填写进 `dirty` 无法在真机上逐条确认；因此第 3 条把“是否要弹保存”与 `DataStore.dirty` 解耦——
只有会被保存的字段真的变了才弹，这样不论哪条回填路径写库都不会再误报。

提交：`35ff84ca`（修复）+ `1495d9e9`（workflow 期望 2697，走保险库令牌 Contents API）+ `11734a4c`
（契约测试断言修正：原来断言 `needSave()` 函数体里有 `RouteDraft.signature(`，该调用实际在
`currentDraftSignature()` 里，改成断言 `currentDraftSignature()`）。第一次 run `49076061442` 就挂在这条
断言上（513 tests, 1 failed，应用代码已编译通过）。

### 校验结果（26.12.12.1 / 2697）

- **重放校验**：全新 v26.12.12（`2febdba1`）副本按 00a → 00b → 00c → 01 → … → 36 → 37 逐块
  `git apply --check` + `git apply`，**38 块全部干净贴上、零冲突、零 .rej**；重放树与 formal `11734a4c`
  `diff -r` 仍只差 10 个文件（`preview.yml`、`release.yml`、`test1-artifact-only.yml` + 6 个身份文件
  + `nb4a.properties`）。
- **CI**：Formal Artifact Only run **49076603499**（head `11734a4c`）：libcore 命中缓存，
  `app:testPreviewDebugUnitTest` BUILD SUCCESSFUL 2m38s（513 tests，含新增 4 个
  RouteSettingsDirtyContractTest 用例），签名/身份/ABI 自检全过（`versionCode=2697`、
  `signerSHA256=a9094d2f…`、`ABI=arm64-v8a`）。
- **APK**：artifact `MyBox-26.12.12.1-arm64-v8a`（id `16660677589`，到期 2026-12-20 06:32 UTC），
  26,119,332 字节，SHA256 `59ab2028d879ca838968a731e4d47d5ab4c491814eb68f44196dafe4c68774bb`
  （与 CI 的 sha256sums.txt 一致），本地 `downloads/MyBox-26.12.12.1-arm64-v8a.apk`。
  独立核对（`tmp/apk_verify.py`）：包名 `com.ownbox.fork`、versionName `26.12.12.1`、versionCode `2697`、
  minSdk 21 / targetSdk 35、证书 CN=OwnBox Personal（`A9094D2F…`）、只有 `lib/arm64-v8a/libgojni.so`、
  `classes.dex` + `classes2.dex`。
- **DEX 抽查**：`RouteDraft`、`currentDraftSignature`、`draftBaseline`、`prefillPending`、`KEY_PREFIX`
  均在。
- 未真机测试，待用户装机验收：① 进出规则编辑页不再弹“是否保存修改”；② 真改过一个字段、改完不保存
  返回仍应弹；③ 新建规则（＋）直接返回不弹；④ 从连接页「按域名/按应用创建」带预填进编辑页直接返回
  仍弹一次确认。

## 26.12.12.1 再重出（2697 不变，2026-12-17）：导出菜单文案固定为「导出配置（本组）」

用户实测：主界面菜单里导出项有时显示「导出」、换一个分组又显示
「导出配置（本组）」。根因：菜单 XML（`add_profile_menu.xml`）默认标题是
`@string/action_export`（「导出」），代码 `ConfigurationFragment.updateToolbarMenuTitles()`
只在切换分组/搜索等时机动态改名，菜单 inflate 后不立即调用，批量/排序模式
还会直接 return——刚进页面第一次打开菜单就露出默认的「导出」，切一次分组后
才变成「导出配置（本组）」。用户要求统一为后者、版本号不更新。

补丁 **38-export-menu-title.patch**（4 文件，+6 / -10）：新增字符串
`action_export_group_config`（中「导出配置（本组）」/ 英 "Export config (this group)"）；
菜单 XML 默认标题改用该字符串；动态改名恒定设为该字符串，不再随分组/搜索
变化（原「导出配置（全部）」「导出搜索结果」一并取消）。导出功能本身未动。
提交 formal `5ce4bfb5`（标注 patch 38），版本保持 26.12.12.1 / 2697，
补丁集增至 **39 块**。

### 校验结果（26.12.12.1 / 2697 再重出）

- **重放校验**：全新 v26.12.12（`2febdba1`）副本按 00a → 00b → 00c → 01 → … → 37 → 38
  逐块 `git apply --check` + `git apply`，**39 块全部干净贴上、零冲突、零 .rej**；
  底包→补丁集规模 142 文件、+14767 / -6610（`git add -A` 后 numstat 实测）；
  重放树与 formal `5ce4bfb5` `diff -r` 仍只差 10 个文件（`preview.yml`、`release.yml`、
  `test1-artifact-only.yml` + 6 个身份文件 + `nb4a.properties`），两份 strings 的差异
  只有 OwnBox→MyBox 改名，新键 `action_export_group_config` 两边都在。
- **CI**：Formal Artifact Only run **49999540052**（head `5ce4bfb5`）completed/success。
- **APK**：artifact `MyBox-26.12.12.1-arm64-v8a`（id `17091620579`，到期 2026-12-24 07:23 UTC），
  26,120,073 字节，SHA256 `eccb03c5bc0e3ba7b471764c699094271a584d107cf975471b96a25cc1abf8a5`
  （与 CI 的 sha256sums.txt 一致；同版本号重建，与上一包 26,119,332 字节 /
  `59ab2028…` 不同），本地 `downloads/MyBox-26.12.12.1-arm64-v8a.apk`（已覆盖旧包）。
  独立核对：manifest 包名 `com.ownbox.fork`、versionName `26.12.12.1`、versionCode `2697`；
  证书 SHA256 `a9094d2fa0f54b4f35bbf9e86feb7a9a419b832894b21ef45bdcaff7838616bf`
  （CN=OwnBox Personal）；只有 `lib/arm64-v8a/libgojni.so`，`classes.dex` + `classes2.dex`；
  `action_export_group_config` 在 DEX 与 resources.arsc 中，「导出配置（本组）」与
  "Export config (this group)" 在 resources.arsc 中；`com.ownbox.app` / `MyBoxTest` 均无。
- 未真机测试，待用户装机验收：刚进页面第一次打开菜单、切换分组后、搜索时，
  导出项恒显示「导出配置（本组）」。

## 26.12.12.1 三重出（2697 不变，2026-12-22）：订阅更新中可取消

订阅更新一旦开始只能等它跑完（网络慢时卡很久）。本轮给更新中的分组卡片加
取消按钮：占编辑按钮的位置（更新中编辑按钮隐藏、取消按钮显示，平时反之），
点击真取消更新任务并弹「已取消更新 X」。版本号不更新。

补丁 **39-subscription-update-cancel.patch**（8 文件，+336 / -44）：

1. `GroupUpdater`：更新任务登记表（`activeJobs` + 单调递增 token）；
   `executeUpdate` 改为 LAZY 启动的 job + token 守卫，取消/重开时旧任务的
   finish/失败回调不会清掉新任务状态；新增 `cancelUpdate()` 立即清
   updating/progress 并 `job.cancel()`、刷新卡片；`finishUpdate` 按 token
   校验后在 `NonCancellable` 里发 postUpdate；forceResolve 的
   `CancellationException` 不再被吞、lookup 池 finally 关闭。
2. `RawUpdater`：网络请求 `request.execute()` 移到 IO 线程用
   `suspendCancellableCoroutine` 等待，取消后协程立即返回（底层阻塞请求
   返回后才 close client，结果丢弃）；请求前/响应后/解析后/forceResolve
   前后/写库前/更新 `lastUpdated` 前/成功回调前都有 `ensureActive()`
   检查点；UA 回退与代理回退不再吞 `CancellationException`。
3. `GroupFragment` + `layout_group_item.xml`：新增 `cancel_update` 按钮
   （`ic_navigation_close` 图标、默认 gone），更新中与编辑按钮互换显示；
   点击遵循震动设置、清 `recentlyUpdatedGroupIds`、取消成功弹 snackbar。
4. 字符串 `cancel_subscription_update` / `subscription_update_cancelled`
   新增 en / zh-rCN / zh-rTW 三份，其余语言回退英文（与补丁 38 的做法
   一致；zh-rHK 无 strings.xml）。
5. 新增 `SubscriptionUpdateCancelContractTest`（5 用例，源码契约断言：
   按钮位置/默认隐藏、编辑与取消互换、job/token 登记、取消传播、三份
   字符串齐全）。

审计备注（2026-12-22 同步时核对）：取消是真取消不是只藏 UI；但底层阻塞
请求不会被立即打断，可能在后台跑到返回/超时，结果被丢弃、不写库；若取消
恰好发生在写库循环中，插入/更新/删除循环本身不可中断，数据可能已写入，
但 `lastUpdated` 不更新、成功回调不发；重复点取消第二次返回 false 不弹
提示；自动更新（SubscriptionUpdater）走同一 `executeUpdate`，也能被该
按钮取消。提交 formal `529b7b5e`（标注 patch 39），版本保持
26.12.12.1 / 2697，补丁集增至 **40 块**。

### 校验结果（26.12.12.1 / 2697 三重出）

- **重放校验**：全新 v26.12.12（`2febdba1`）底包按 00a → 00b → 00c →
  01 → … → 38 → 39 逐块 `git apply --check` + `git apply`，**40 块全部
  干净贴上、零冲突、零 .rej**；底包→补丁集规模 145 文件、
  +15105 / -6656（去掉补丁 39 正好复现上一轮的 142 文件 +14767 / -6610）；
  重放树与 formal `529b7b5e` 逐文件比对仅差 10 个文件（`preview.yml`、
  `release.yml`、`test1-artifact-only.yml` + 6 个身份文件 +
  `nb4a.properties`），两份 strings 的差异只有 OwnBox→MyBox 改名，
  `Constants.kt` 只有包名身份差异，代码零差异。
- **CI**：Formal Artifact Only run **51085818328**（head `529b7b5e`）
  completed/success；工作流期望版本仍为 26.12.12.1 / 2697，未改。
- **APK**：artifact `MyBox-26.12.12.1-arm64-v8a`（id `17559511611`，
  到期 2026-12-29 14:55 UTC），26,138,405 字节，SHA256
  `e5e4285b0e979e663faf9e3b659970422e1e1f1fc9b34df95d0d5e44fb33a8c0`
  （与 CI 的 sha256sums.txt 一致；同版本号重建，与上一包 26,120,073 字节 /
  `eccb03c5…` 不同），本地 `downloads/MyBox-26.12.12.1-arm64-v8a.apk`
  （已覆盖旧包）。独立核对：manifest 包名 `com.ownbox.fork`、
  versionName `26.12.12.1`、versionCode `2697`、minSdk 21 / targetSdk 35、
  应用名 MyBox；证书 SHA256
  `a9094d2fa0f54b4f35bbf9e86feb7a9a419b832894b21ef45bdcaff7838616bf`
  （CN=OwnBox Personal）；只有 `lib/arm64-v8a/libgojni.so`，
  `classes.dex` + `classes2.dex`；`cancel_subscription_update` /
  `subscription_update_cancelled` 在 DEX 与 resources.arsc 中，
  「已取消更新」在 resources.arsc 中；`com.ownbox.app` / `MyBoxTest` 均无。
- 未真机测试，待用户装机验收：更新中卡片出现取消按钮、点取消后立即恢复
  编辑按钮且弹「已取消更新」；取消后节点不被改动；取消后立刻重新更新
  正常；更新正常完成时取消按钮消失。

## 27.1.1.1 / 2708（2027-01-02）：上游 v27.1.1.1/.2-preview 选择性跟进——策略组删除成员同步、AmneziaWG 关闭修复、日志脱敏加固（新增补丁 62）

版本：versionName **27.1.1.1** / versionCode **2708**（nb4a `VERSION_NAME`/`PRE_VERSION_NAME` 27.1.1.1、`VERSION_CODE=645`；`LATEST_RELEASE_VERSION` 仍为 27.1.1）。
内核不变：sing-box **v1.15.0-beta.6**（上游这两个 preview 升到 beta.8，go.mod 与所有依赖升级**不取**）。补丁数 62 → **63 块（00a–62）**。
上游评估到 **v27.1.1.2-preview**（`c46e1994`）。一块补丁即可（三项都是上游小修复，互不依赖，拆开反而增加维护），命名为补丁 62。

### 取了什么
1. **上游 4d81fe0e（v27.1.1.1-preview）策略组删除成员同步**：
   - 删除节点后，运行中的策略组不再检测、不再选用、不再锁定已删节点；统计页/通知/主节点跟踪按数据库实际成员显示。
   - Kotlin：`Action.PROFILES_DELETED`（MyBox 包名 `com.ownbox.fork.PROFILES_DELETED`）；`BaseService` 注册该广播，100 ms 去抖后 `syncDeletedMembers`（启动中先等 connectingJob；成员被删空且数据库里已有替换成员、仍是当前配置时整体 reload）；`canReloadSelector` 遇到成员被删空的策略组不走 selector 快切；`StrategySnapshotHelper` 新增 `missingMembers`（去重后按 500 分批查 `ProxyDao.existingIds`，查询失败抛出、绝不当成删除）/`syncDeletedMembers`/`hasReplacementMembers`/`removeMembers`，快照读到已删成员时先同步再重读内核快照（701bcf1e 把 `removeMembers` 参数改为 `BoxInstance`）；`ConfigBuildResult.balancerMemberMap` 改 `@Volatile var`，整表替换发布给流量循环与在用节点跟踪。
   - 所有删除路径在提交后各发一次通知：单个删除（`deleteProfile`，含编辑页删除与左滑撤销提交）、多选批量删除（补丁 58，改用新的 `ProfileManager.deleteProfiles`，去掉 `deleteProfile2`）、「删除不可用」、去重、清空分组、删除分组（单个/批量）、订阅更新删除（`RawUpdater`）。
   - Go：`BoxInstance.RemoveStrategyMembers`（遍历所有 autoselect 组，含链式/规则引用的组；活动节点被删时 reset URL 测试客户端）；autoselect `RemoveMembers`（同时更新 scorer 顺序/成员、pin、活动节点并重新评估、被动学习记录、持久化），`outboundByTag` 已知 nil 不再从管理器回填，`All()`/`URLTest` 走 `prober.allTargets`（加 RLock），`shouldRetryFailedMember` 对已删成员返回 false，`InterfaceUpdated` 仅在已启动时转发；urltest `InterfaceUpdated` 增加 started/closed/pause-nil 守卫。
   - 测试：Go `removal_test.go`（3 种模式删除 71/97 个备用、删 pin、删空；检测进行中删除不复活）、`TestInterfaceUpdateOutsideGroupLifetime`、根包 `strategy_member_removal_test.go`（上游 `TestRemoveStrategyMembersAcrossGroups` + MyBox 的 urltest 不支持断言）；Kotlin `StrategySnapshotTest` 2 例、`SpeedTestAndroidContractTest` 删除路径契约。
2. **上游 701bcf1e AmneziaWG 桥关闭修复**：`Close` 先 `Down()` 立即释放对端与 UDP 套接字，等所有流（含未完成的隧道 DNS 写）退出后再异步 `Close()`，避免重载时 DNS 写入向已关闭通道发送而崩溃；`bridge_test` 增加关闭后拒绝握手、设备最终释放断言。
3. **上游 c46e1994 只取日志脱敏加固**：`SendLog.redactLogText` 增加 PEM 私钥块、JSON 敏感字段（password/uuid/secret/token/private_key/public_key/peer_public_key/pre_shared_key/auth_str/auth/short_id/client_key）、敏感设置行（webdav*/mixedUsername/mixedPassword/clashApiSecret）、多行 dnsHosts 块脱敏；导出逻辑抽成 `buildRedactedLogText()`；新增 `SendLogRedactionTest`。

### MyBox 适配（偏离上游之处）
- **只有 AutoSelect 组（智能选择/优先级/故障转移）在运行中删成员**。上游所有策略组都是 autoselect；MyBox 的「最低延迟」是 urltest、负载均衡是 loadbalance，内核里无法在线删成员。新增 Go `BoxInstance.SupportsStrategyMemberRemoval(tag)`，Kotlin `removeMembers` 只裁剪 autoselect 组的成员表；最低延迟/负载均衡组保持现状（已删节点留到下次重建/重连，与 27.1.1 行为相同，不会把成员表裁掉却让内核继续测旧节点）。如需把最低延迟也做成在线删除，需要另做 urltest 的 RemoveMembers（未做）。
- MyBox 的 scorer 没有上游的 `fastestTag`/`lastGoodTag`，改为清掉指向已删节点的 `prevActiveTag`。
- 上游 `acceptReady` 的成员守卫不适用（MyBox 没有 `latency.go`），未取。
- `All()` 在 prober 为 nil 时回退读 scorer 顺序（上游直接解引用）。
- `StrategyStatsActivity`：节点名查询按 500 分批；成员为空时「全部检测」不可点（MyBox 无 `pinUpdating`）。
- `AboutUpdateCheckTest`：正式版元数据断言改为 `LATEST_RELEASE_VERSION` ≤ 标签（27.1.1 ≤ 27.1.1.1），并加 27.1.1.1 用例（正式通道不提示更新）。注意：关于页手动「检查预览版更新」会把上游 v27.1.1.2-preview 判为更新（27.1.1.2 > 27.1.1.1），属预期提示，不影响正式通道。

### 没取什么（及原因）
- 4d81fe0e：`go.mod` 依赖升级与 sing-box beta.8 适配——`platform_box` `TailscaleHostname`→`DeviceHostname` 改名、`resetStatefulUDPTransports` 把 WireGuard 移到出站列表（保留我们的 endpoint 循环）、`ruleset_kind.go` 的 `IPMatchPTR` 及其测试、测试桩的 `CreateEndpoint`（beta.8 接口）；CHANGELOG/RELEASE_NOTES/nb4a。
- c46e1994：运行时配置导出、排障 ZIP、`RuntimeConfigRedactor`/`RuntimeConfigSnapshotStore`/`DiagnosticExporter`、导出对话框与 UI/字符串、AIDL、`BoxInstance.kt`、`box.go` 生效配置及其测试——全部不取。
- 其余上游提交（`0f3c5e8d` 生效配置序列化测试断言）只涉及未取部分，不取。

### 交互审查
- 补丁 61（.95 检测提速）：删除成员后快速复测不再针对已删成员（nil 守卫），`All()` 取实时成员；按组超时/并发不受影响；urltest 扩展部分因不在线删成员而不受影响。
- 补丁 56/60（主节点/选择器跟踪）：`canReloadSelector` 多一条空策略组守卫；主节点跟踪读到的是整表替换后的成员表；选择器启动同步不变。
- 补丁 53（BaseService/流量循环）：同步成功后 `looper.triggerWakeup()`，不改轮询档位。
- 补丁 40（URL 测试重试）：复测在副本上进行，与删除同步无共享状态。
- 补丁 58（多选删除）：改调 `ProfileManager.deleteProfiles`（单事务 + 一次通知），选中项清理逻辑相同；「删除不可用」「去重」同样改走它。
- 无需用户决定的冲突。

| 补丁 | 文件 | formal 提交 | 情况 |
|---|---|---|---|
| 62（新增） | `62-upstream-27111-strategy-member-sync-awg-log-redaction.patch` | `1b89f464` | 25 文件（app 14、libcore 11），内容如上 |

### 校验结果（27.1.1.1 / 2708）
- formal HEAD `22910086`（`eccbfbf6` 之上 `1b89f464` 代码 + nb4a + 单测、`22910086` workflow 期望，快进推送，非强推）。
- **本地测试**：Go 1.26.11 + 官方 sing-box v1.15.0-beta.6（加仓库内 beta.6 补丁）下 `go test ./protocol/autoselect ./protocol/urltest ./protocol/appsticky ./protocol/loadbalance ./protocol/amneziawg` 与根包 `TestRemoveStrategyMembersAcrossGroups` 通过（本地无 cgo，`-race` 由 CI 跑）；Kotlin 单测由 CI 跑。
- **重放校验**：全新 v26.12.12（`2febdba1`）按 00a → … → 61 → 62（不含 00）逐块 `git apply --check` + `git apply`，**63 块全部通过**；结果树与 formal `22910086` 相比只差正式版身份、workflow、nb4a 与 AboutUpdateCheckTest（与上次相同的文件集合），补丁 62 涉及的文件完全一致。
- **CI**：Formal Artifact Only run **53304995213**（head `22910086`）通过（libcore Go `-race` 测试、LibCore 重新编译、`app:testPreviewDebugUnitTest`、`app:assemblePreviewRelease`、签名/身份/ABI 自检；versionName 27.1.1.1、versionCode 2708）。
- **APK**：artifact `MyBox-27.1.1.1-arm64-v8a`（id `18469093162`，到期 `2027-01-09 21:50 CST`），**26,616,346 字节**，SHA256 `c47bc08ba43d6e360f8e8c90d8daa29b77dc376c6f59b5ec850afbb21bef2f63`（与 CI 的 sha256sums.txt 一致）。未真机测试。

## 27.1.1 / 2707 同版修复二（2027-01-02，不改版本号）：复测进度行只显示计数（补丁 40 重新生成，补丁 48 仅上下文重生成）

**版本号不变**：versionName 27.1.1 / versionCode 2707（nb4a `VERSION_CODE=644`、workflow 均未改）。同一标签下现有三个不同 APK，按 sha256 区分（最新 `9efbdad3…`）。

- 对话框底部进度行恢复原格式，只显示「重试 x / y」，去掉「 · 测试中 节点」；最小化时通知的进度文字同样只显示计数。
- 其余不变：标题/主行显示最后一个已完成的复测节点及结果；第一个结果前显示「准备重试 N 个节点…」；复测结束停留 1.2 s 再关闭。
- `retryStarted` 现在只记账（`UrlTestRetryDisplay.started(id)`），不改屏幕、不发通知（最小化时「准备重试…」一行保留到第一个结果出来）。`UrlTestRetryDisplay` 精简为按 id 记在测节点 + `lastFinishedId`（去掉 `testingName`/`progressLine`）。
- 删除字符串 `connection_test_retry_progress_testing`（4 个语言）；补丁 48 的 zh-rTW 整文件 hunk 随之去掉这一行（仅上下文）。
- 单测：`UrlTestRetryDisplayTest` 改为 4 例（同帧完成+开测、双 worker、同节点重复开测只计一次、首个结果前）；`UrlTestRetrySettingsContractTest`：retryStarted 不碰进度行/通知、updateRetry 写计数、`retryProgressText() = retryProgressBase`、旧字符串已不存在、字符串清单去掉该项。

| 补丁 | 文件 | formal 提交 | 情况 |
|---|---|---|---|
| 40（重新生成） | `40-url-test-auto-retry.patch` | `eccbfbf6` | 仍 19 文件，内容如上 |
| 48（仅上下文重生成） | `48-subscription-ua-reset.patch` | 无（formal 不变） | zh-rTW 整文件 hunk 去掉 `connection_test_retry_progress_testing` 一行 |

### 校验结果（27.1.1 / 2707 同版修复二）
- formal HEAD `eccbfbf6`（`472ee1fd` 之上快进，非强推）。
- **重放校验**：全新 v26.12.12（`2febdba1`）按 00a → … → 61（不含 00）逐块应用，**62 块全部通过**；结果树与 formal `eccbfbf6` 相比只差正式版身份、workflow、nb4a 与 AboutUpdateCheckTest，与上次（`472ee1fd`）的差异逐字相同（仅 blob 索引不同）。
- **CI**：Formal Artifact Only run **53164988594**（head `eccbfbf6`）一次通过（LibCore 缓存命中、`app:testPreviewDebugUnitTest`、`app:assemblePreviewRelease`、签名/身份/ABI 自检）。
- **APK**：artifact `MyBox-27.1.1-arm64-v8a`（id `18411887414`，到期 `2027-01-09 00:24 CST`），**26,610,114 字节**，SHA256 `9efbdad37f24d0aa0c21aee33785e7fbe11f723cc578badf25d2f390d4711308`（与 CI 的 sha256sums.txt 一致），只有 `lib/arm64-v8a/libgojni.so`。未真机测试。

## 27.1.1 / 2707 同版修复（2027-01-01 晚，不改版本号）：URL 测试自动重试显示复测结果（补丁 40 重新生成，补丁 48 仅上下文重生成）

**版本号不变**：versionName 27.1.1 / versionCode 2707（nb4a `VERSION_CODE=644`、workflow 均未改）。同一标签下现有两个不同 APK，按 APK sha256 区分（见下）。

问题：分组批量 URL 测试的自动重试阶段，对话框一直显示「测试中…」，看不到复测出的延迟；列表里待重试的节点被清空成「测试中」。
根因：
- 对话框：每个复测 worker 调 `updateRetry(profile)`（贴出「可用 xx ms」）后立即取下一个节点调 `retryStarted(next)`（贴出「测试中…」），两个 runnable 在主线程连着跑，结果行在同一帧被覆盖、从未绘制；并发 2 时另一个 worker 的 `retryStarted` 也会覆盖。
- 列表：入队节点被设为 status 0 并 `postUpdate`，而 `postUpdate` 把同一个 `ProxyEntity` 实例放进行缓存（`configurationList`），复测 worker 再改 `profile.status = 0` 也直接改到行缓存，导致整个复测期间行被清空、并进入待测区。
- 最后一个节点：最后的 `updateRetry` 之后立即关闭对话框，最后结果同样来不及绘制。

修复（只改显示，不动复测策略：超时/次数/并发/上限/libcore 全部不变）：
- 对话框两行：主行始终是**最后一个已完成**的复测结果（节点名 + 协议 + 可用 xx ms / 失败原因；第一个结果出来前显示「准备重试 N 个节点…」）；进度行「重试 3 / 6 · 测试中 香港03」（新字符串 `connection_test_retry_progress_testing`，4 个语言）。`retryStarted` 只改进度行。新的纯函数类 `UrlTestRetryDisplay` 按节点 id 记录在测节点（多 worker 互不覆盖，一个完成后回落到另一个仍在测的节点）。最小化时通知显示「最后结果 + 进度行」。复测阶段结束时，对话框在屏幕上则先停留 1.2 s（`UrlTestRetryDefaults.RESULT_HOLD_MS`，可取消）再关闭，保证最后一个复测结果真正画出来（否则最后的 `updateRetry` 与关闭对话框在主线程连着跑）。
- 列表：复测改在 `ProxyEntity.copy()` 上进行（保留 `dirty`），不再把入队节点设为 status 0、不再 post；行保持首轮红色失败直到复测结果替换。实时延迟排序里它们保持失败名次（`beginRetry` 不再 `order.record(it, 0, 0)`），复测结果到达后按新延迟重排。取消/结束时 `reloadProfiles(afterLatencyTest = true)` 从数据库重载：已复测的显示复测结果，未复测的仍是首轮结果（数据库里本来就是首轮结果）。紧凑行与详细行都按 status 3 显示红色「不可用/错误」，无行高跳动。
- 单测：新增 `UrlTestRetryDisplayTest`（4 例：进度行、同帧完成+开测、双 worker 不互相覆盖、首个结果前）；`LiveLatencyOrderTest` 把「入队回待测区」改为「保持失败名次直到复测结果」并加 2 例；`UrlTestRetrySettingsContractTest` 改/加契约（不再 status-0 重置、retryStarted 不碰主行、复测用副本、新字符串四语言齐全）。
- 交互审查：补丁 36/56（服务进程 RouteNodeHealth 自有 UrlTest）、53（通知栏测速轮询，与 ConnectionTestNotification 无关）、54、57、61 与此无共享代码；补丁 58 的多选「URL 测试所选」走同一 `urlTest(targetProfileIds)`，同样受益；无阻塞问题。

| 补丁 | 文件 | formal 提交 | 情况 |
|---|---|---|---|
| 40（重新生成） | `40-url-test-auto-retry.patch` | `472ee1fd` | 17 → 19 文件（新增 `UrlTestRetryDisplay.kt`、`UrlTestRetryDisplayTest.kt`；另改 `UrlTestRetryPolicy.kt` 加 `RESULT_HOLD_MS`），内容如上 |
| 48（仅上下文重生成） | `48-subscription-ua-reset.patch` | 无（formal 不变） | 48 的 zh-rTW 整文件 CRLF→LF hunk 必须带上补丁 40 新增的 `connection_test_retry_progress_testing` 一行，内容改动不变 |

### 校验结果（27.1.1 / 2707 同版修复）
- formal HEAD `472ee1fd`（`804ced43` 之上 `692f2626` 显示修复 + `472ee1fd` 最后结果停留，快进推送，非强推；`692f2626` 的 CI run 53161807516 因追加修订已手动取消）。
- **重放校验**：全新 v26.12.12（`2febdba1`）按 00a → … → 39 → 40（重新生成）→ 41 → … → 47 → 48（上下文重生成）→ 49 → … → 61（不含 00）逐块 `git apply --check` + `git apply`，**62 块全部通过**；结果树与 formal `472ee1fd` 相比只差正式版身份、workflow、nb4a 与 AboutUpdateCheckTest（与此前一致），补丁 40 涉及的文件完全一致。
- **CI**：Formal Artifact Only run **53161969929**（head `472ee1fd`）通过（libcore Go 测试、`app:testPreviewDebugUnitTest` 含新用例、`app:assemblePreviewRelease`、签名/身份/ABI 自检；versionName 27.1.1、versionCode 2707）。
- **APK**：artifact `MyBox-27.1.1-arm64-v8a`（id `18411825377`，到期 `2027-01-09 00:09 CST`），**26,611,494 字节**，SHA256 `57149de306d0e3c3d8510b8c5d0d0d618b92b728903f39d3149471b09ad99440`（与 CI 的 sha256sums.txt 一致）。与上一个 27.1.1 / 2707（sha256 `11d35364…`）不同，靠 sha256 区分。未真机测试。

## 27.1.1 / 2707（2027-01-01）：同代码重编，版本标签改为 27.1.1（= 上游正式版名称）

**补丁内容不变**：62 块（00a–61）一字未改，功能代码与 27.1.1.1 / 2707（formal `4db39a95`）、26.12.12.7 / 2706（`b269d4a5`）完全相同。

- **版本标签**：versionName `27.1.1.1` → **`27.1.1`**，versionCode **`2707` 不变**（workflow `-PoverrideVersionCode=2707`）；nb4a `VERSION_NAME` / `PRE_VERSION_NAME` = **27.1.1**，`VERSION_CODE=644` 不变，`LATEST_RELEASE_VERSION=27.1.1` 不变。
  约定：**版本标签 = 上游正式版名称**；之后的修复按惯例为 **27.1.1.1 / 2708**（nb4a 645），依次 +1。
- **检查更新**：`compareVersionNames("v27.1.1", "27.1.1") == 0` → `haveUpdate = cmp > 0` 为假，不提示更新；`v27.1.1-preview`、`v26.12.12.97-preview` 均判为更旧。名字不含 preview/beta/alpha，MainActivity 的预览版提示框不弹。`AboutUpdateCheckTest`：原 27.1.1.1 用例改为 27.1.1（相等 = 0），并新增 `formalMetadataIsNotAPreReleaseLabel`（读 nb4a：PRE_VERSION_NAME 不含 preview/beta/alpha、等于 VERSION_NAME、与 LATEST_RELEASE_VERSION 比较为 0）。
- **底包仍冻结在 v26.12.12（`2febdba1`）**；上游评估到 v27.1.1（`ee186074`）。
- formal：`42f73877`（nb4a + 单测）+ `804ced43`（workflow 期望 27.1.1 / 2707、artifact/APK 名 `MyBox-27.1.1-arm64-v8a`），叠在 `4db39a95` 之上（快进，不改写历史）。
- **CI**：Formal Artifact Only run **53003407863**（head `804ced43`）一次通过：LibCore 因 nb4a 变更缓存未命中、重新编译通过（含 sing-box 补丁回归与 libcore Go 测试）、`app:testPreviewDebugUnitTest` 通过（含新用例）、`app:assemblePreviewRelease` 通过、签名/身份/ABI 自检全过（versionName 27.1.1、versionCode 2707、signer `a9094d2fa0f54b4f35bbf9e86feb7a9a419b832894b21ef45bdcaff7838616bf`、arm64-v8a）。
- **APK**：artifact `MyBox-27.1.1-arm64-v8a`（id `18346342651`，到期 `2027-01-08 01:06 CST`），**26,607,835 字节**，SHA256 `11d3536480d0094a21f98393487d1bbc4e1eee526e2914850c25c7277e434940`（与 CI 的 sha256sums.txt 一致）；只有 `lib/arm64-v8a/libgojni.so`；DEX 里只有 `27.1.1`，已无 `27.1.1.1` 与 `26.12.1.71-preview`。 未真机测试（代码与 27.1.1.1 / 2707 相同）。

## 27.1.1.1 / 2707（2027-01-01）：只改版本标签，跟随上游正式版 v27.1.1（代码与 26.12.12.7 完全相同）

**补丁内容不变**：62 块（00a–61）一字未改，树 = v26.12.12 + 62 块补丁 + 正式版身份，与 26.12.12.7 / 2706（formal `b269d4a5`）功能代码相同。

- **版本标签**：versionName `26.12.12.7` → **`27.1.1.1`**，versionCode `2706` → **`2707`**（workflow `-PoverrideVersionCode=2707`）；以后本系列标签为 **27.1.1.x**。
  nb4a：`VERSION_NAME=27.1.1.1`、`VERSION_CODE` 643 → **644**、`LATEST_RELEASE_VERSION` 26.12.12 → **27.1.1**、`PRE_VERSION_NAME` 26.12.1.71-preview → **27.1.1.1**；`SINGBOX_VERSION` v1.15.0-beta.6 不变。
  改 `PRE_VERSION_NAME` 的原因：正式版用 `app:assemblePreviewRelease`（preview flavor，`isPreview == true`），关于页大字版本号（`SagerNet.appVersionNameForDisplay`）、崩溃报告和「检查更新」的本机版本都取 `BuildConfig.PRE_VERSION_NAME`；保留 26.12.1.71-preview 会显示旧预览号，且检查正式版更新时会把上游 v27.1.1 判为新版本。改为 27.1.1.1 后：`compareVersionNames("v27.1.1", "27.1.1.1") < 0`（不提示更新），上游预览 tag（如 v26.12.12.97-preview、v27.1.1-preview）也不提示；MainActivity 的预览版提示框只在名字含 preview/beta/alpha 时出现，因此不再弹。`AboutUpdateCheckTest` 加了对应用例。
- **底包仍冻结在 v26.12.12（`2febdba1`）**，不换底包。
- **上游评估到 v27.1.1（`ee186074`，code 730，sing-box beta.6）**：相对 v26.12.12.97-preview 只多文档/发布 CI/贡献者名单，没有新的功能代码（.97 已评估）。上游的内置指南模块（`guides.xml`、`DocsCatalog` 重写）**有意不取**。
- formal：`e3efac4a`（nb4a + 单测）+ `4db39a95`（workflow 期望 27.1.1.1 / 2707），叠在 `b269d4a5` 之上（快进，不改写历史）。
- **CI**：Formal Artifact Only run **53000901789**（head `4db39a95`）一次通过：LibCore 因 nb4a 变更缓存未命中、重新编译通过（含 sing-box 补丁回归与 libcore Go 测试）、`app:testPreviewDebugUnitTest` BUILD SUCCESSFUL 2m 10s、`app:assemblePreviewRelease` BUILD SUCCESSFUL 2m 29s、签名/身份/ABI 自检全过（versionName 27.1.1.1、versionCode 2707、signer `a9094d2fa0f54b4f35bbf9e86feb7a9a419b832894b21ef45bdcaff7838616bf`、arm64-v8a）。
- **APK**：artifact `MyBox-27.1.1.1-arm64-v8a`（id `18344054014`，到期 `2027-01-08 00:48 CST`），**26,607,857 字节**，SHA256 `1d243db177e650cf2109a244986d7639350543af2ce524323e63fb31f6970248`（与 CI 的 sha256sums.txt 一致）；只有 `lib/arm64-v8a/libgojni.so`；DEX 里已无 `26.12.1.71-preview`，含 `27.1.1.1`。未真机测试（代码与 26.12.12.7 / 2706 相同）。

## 26.12.12.7 / 2706 同版重编（2026-12-31 晚，不改版本号）：亮屏后台通知栏测速轮询 有流量 2 s / 无流量 6 s（补丁 53 修订）

**版本号不变**：versionName `26.12.12.7`、versionCode `2706`、nb4a `VERSION_CODE=643`、workflow 期望与 `nb4a.properties` 均未改（本轮没有单独的 workflow 提交）。

- **改动**（formal 提交 `b269d4a5`，补丁 53 重新生成）：`TrafficLooper.kt` 的下一拍轮询间隔抽到新文件 `TrafficLoopDelayPolicy.kt`（纯函数 `nextDelayMs`）：
  - 亮屏 + 后台 + 通知栏测速（`listenPostSpeed == true`）：**有流量 2 s**（`lastActiveTraffic == true`）、**无流量 6 s**（`lastActiveTraffic == false`）；删掉不持唤醒锁时退避到 15 s 的分支，持不持唤醒锁同档。
  - 性能优先（`performancePriorityMode`）保持不比默认慢：有流量 2 s、无流量 3 s（原固定 3 s；默认有流量已到 2 s，不再继续压低）。
  - 未改档位：前台 `baseDelayMs`；熄屏 60 s（性能优先）/ 300 s；亮屏后台但未开通知栏测速 5 s（性能优先）/ 15 s（持唤醒锁）/ 30 s。
  - 未改：`appDrainIntervalMs`（5 s/15 s）、`statsFlushIntervalMs`（30 s/60 s）、`profileFlushIntervalMs`（10 s/30 s）、`ServiceNotification` 的 `shouldNotifyStandard` / `shouldNotifyLive` 去重。
  - 新增单测 `TrafficLoopDelayPolicyTest.kt`（7 个用例）：2 s / 6 s 两档、唤醒锁不影响空闲档、性能优先不慢于默认、前台保持 `baseDelayMs`、熄屏两档、无通知栏后台三档、`TrafficLooper` 改为调用策略表且旧 15 s 内联分支已删。
- **重放校验**：全新 v26.12.12（`2febdba1`）按 00a → … → 52 → 53（新版）→ 54 → … → 61 顺序（不含 00）逐块 `git apply --check` + `git apply`，**62 块全部干净贴上、零 .rej**；新 53 补丁在 base+52 上重贴的树与 `b269d4a5` 一致，全量重放树与 formal `b269d4a5` 只差已知 10 个文件（`preview.yml`、`release.yml`、`test1-artifact-only.yml`、6 个身份文件、`nb4a.properties`）。
- 补丁 53 由 34 个文件增至 **36 个文件**（新增 `TrafficLoopDelayPolicy.kt`、`TrafficLoopDelayPolicyTest.kt`），+1531 / −247。
- **CI**：Formal Artifact Only run **52958415084**（head `b269d4a5`）一次通过：Build LibCore 缓存命中通过、`app:testPreviewDebugUnitTest` BUILD SUCCESSFUL 1m 56s、`app:assemblePreviewRelease` BUILD SUCCESSFUL 2m 26s、签名/身份/ABI 自检全过（versionName 26.12.12.7、versionCode 2706、signer `a9094d2fa0f54b4f35bbf9e86feb7a9a419b832894b21ef45bdcaff7838616bf`、arm64-v8a）。
- **APK**：artifact `MyBox-26.12.12.7-arm64-v8a`（id `18326757859`，到期 `2027-01-07 11:48:23 UTC` = `2027-01-07 19:48:23 CST`），**26,607,715 字节**，SHA256 `1e212928908844650b4ef7ccc1057aa3534bc4c909647b690716fa9bdcd217ec`（与 CI 的 sha256sums.txt 一致），本地 `downloads/MyBox-26.12.12.7-arm64-v8a.apk`。`apk_verify.py`：包名 `com.ownbox.fork`、versionName `26.12.12.7`、versionCode `2706`、只有 `lib/arm64-v8a/libgojni.so`、`classes.dex` + `classes2.dex`；DEX 含 `TrafficLoopDelayPolicy`、`nextDelayMs`。
- 未真机测试。验收点：屏幕亮着、App 在后台、默认不持唤醒锁时，起流量后通知栏速度约 2 秒一跳；静止约 6 秒一查（不再等 15 秒）；熄屏待机仍 5 分钟一循环。

## v26.12.12.7 / 2706（2026-12-31）：流量图表开关、多选更多菜单、路由追踪准确性、选择器启动同步、策略组检测提速与按组超时/并发（补丁 57–61 新增）

**versionName 26.12.12.7 / versionCode 2706**（nb4a VERSION_NAME 26.12.12.6→26.12.12.7、VERSION_CODE 642→643；workflow `-PoverrideVersionCode=2706`；
SINGBOX_VERSION v1.15.0-beta.6 不变）。上游评估到 **v26.12.12.97-preview**（`9abddacb`）。补丁数 57 → **62 块（00a–61）**。

上游 .85–.97 取舍：
- 采用（部分/改写）：.86 `e9f21d71` → 补丁 57；.97 `9abddacb` → 补丁 58（跳过 ProfileNameView、SmoothMenuPopup 宽度提示：我们树里没有这些文件）；
  .88 `ae93b072` + .90 `889684ea` 净效果 → 补丁 59；.89 `da293490` 选择器部分 → 补丁 60（跳过「隐藏卡片流量」开关 UI）；.95 `7970bd5e` → 补丁 61（含 MyBox 扩展）。
- 跳过：.85、.87（UA）、.91、.92（CI）、.93 / .94 / .96（UI）、.89 的 UI 开关、.97 的 ProfileNameView / SmoothMenuPopup。

| 补丁 | 文件 | formal 提交 | 情况 |
|---|---|---|---|
| 57（新增） | `57-traffic-charts-switch.patch` | `81804f99`（另含 nb4a 版本号，不在补丁内） | 高级设置新增「启用流量图表」（默认开，key `trafficHistoryEnabled`），通过 `SWITCH_TRAFFIC_HISTORY` 广播即时生效、不重连。关闭：隐藏侧栏「流量图表」，停止 TrafficStatsRecorder / LiveStatsRecorder / 实时图表采样 / 内核应用与工具箱流量排空，先冲刷已记录增量再清会话与实时数据；重新开启时重新对齐基线（不补关闭期间）。不受开关影响：节点流量计数与持久化、transmittingIds、routeTrafficTotals → RouteNodeHealth（补丁 34/36/56）、ActiveOutboundTracker、通知网速、补丁 53 功耗分级。改写自上游 .86 `e9f21d71`（我们没有 ChartSampling/TrafficCadence） |
| 58（新增） | `58-multi-select-more-menu-batch-export.patch` | `e439a839` | 多选工具栏只留「反选」（`ic_baseline_compare_arrows_24` 图标）+ ⋮ 更多：导出所选（剪贴板/文件/二维码，按显示顺序，标题显示数量）、URL 测试/TCP 测试/测速所选、清除测试结果（仅所选，Dao `clearTestResultsByIds` 每批 500）、清除流量统计（仅所选，:bg resetTraffic 每批 500）、删除所选（危险项着色）；`batchTcpPing` 真正跑 TCP 测试（原来调用了测速）；退出多选关闭菜单并恢复标题（补丁 38 的导出标题保持）；节点选中对勾按 `primaryColor` 亮度自动选黑/白以适配浅色主色主题。改写自上游 .97 `9abddacb` |
| 59（新增） | `59-route-trace-fakedns-resolve.patch` | `a371b753` | 路由追踪准确性（上游 .88 `ae93b072` + .90 `889684ea` 净效果，只取路由追踪）：FakeIP DNS 下不做隐式解析；命中 resolve 规则才按该规则的 server/strategy 解析（新 `BoxInstance.rulesContext`）；纯 IP 规则（含纯 IP 规则集 / geoip:*）无真实 IP 时报「跳过：无真实 IP」；解析失败返回 resolve_failed 而不是猜出站；无条件 resolve 规则汇总并视为非终止。改正 FakeDNS / 解析目标地址设置说明（上游改到的所有语言）。未取 .88 ConfigBuilder 隐式 resolve 插入（.90 已删，净零），契约测试保证自定义 IP 规则不隐式解析 |
| 60（新增） | `60-selector-startup-sync.patch` | `da68a25a` | 选择器模式内核启动后立即选中当前配置的 tag（`resolveInitialSelectorTag`：仅 selector、tag 非空），内核不再沿用 cache.db 里上次的节点，界面、落地信息、底栏延迟与补丁 56 主节点提醒一致；`selector_OnProxySelected` 回调报告的节点已在运行时直接返回、不改写 DataStore（避免覆盖连接中用户刚点的节点）——**部分撤销补丁 54（上游 .79）加的更严守卫**。上游 .89 `da293490` 选择器部分 |
| 61（新增） | `61-strategy-probe-speedup-tuning.patch` | `aaedbf68` | 见下方「补丁 61 详情」 |

### 补丁 61 详情：策略组检测提速 + 按组「检测超时 / 检测并发数」（上游 .95 `7970bd5e` 移植 + MyBox urltest 扩展）

- **autoselect（优先级 / 故障转移组，以及旧策略为空的最低延迟组）**，libcore/protocol/autoselect：
  - 新选项 `probe_concurrency`（1–16）；`probe_timeout_ms` 改由按组设置给出（1–15 秒）。所有批量检测（`runProbeBatchLocked`、`verifyActiveHealth`、启动分批 `startupPhases`）按 `effectiveConcurrency()`。
  - 一轮检测后，对失败的**非当前**成员做一次快速复测（`retryFailedMembers`）：只复测从未测过或之前可用的成员（`scorer.shouldRetryFailedMember`），**已知连续不可用的成员不当场复测**；复测并发 `min(并发, max(4, 并发/2))`、单次上限 `min(检测超时, 2.5 秒)`；本轮全失败且本机离线时不复测；被父 context 取消的复测结果丢弃、保留首轮失败。我们的 autoselect 原来没有复测轮（上游有 latency.go 复测轮、我们没有该文件），这里按上游行为补上。
  - 「自动选择统计」页面在内核检测中每秒刷新（原 3 秒），更快结束「正在检查…」。
- **MyBox 扩展：最低延迟（leastPing，非粘性，建为 sing-box urltest）**，libcore/protocol/urltest：同样支持 `probe_timeout_ms` / `probe_concurrency`（`ProbeSettings`、`URLTestOutboundsWithSettings`），单节点探测超时 = 设置值，批次守卫 = 超时 + 1 秒（默认 5 s / 6 s 不变）；嵌套 urltest 组用各自设置；loadbalance 与其它调用方仍走默认（`URLTestOutboundsWithMeta` 不变）。
- **默认值偏离上游（用户决定）**：留空或 0 = **保持 MyBox 现有默认**——检测超时 5 秒（故障转移 3 秒），并发 autoselect 8、urltest 6；**不跟随全局 URL 测试超时/并发**（上游 .95 默认跟随全局，超时 4 秒/并发 ≤12）。复测轮与 1 秒刷新与上游一致。
- **设置 UI**：策略组编辑页「高级设置 → 健康检查与切换」新增「检测超时」「检测并发数」，摘要显示当前生效值或默认值（默认并发按当前策略显示 6 或 8）；只对用 autoselect 或 urltest 的组显示，**粘性分应用的延迟组及 leastLoad / random / roundRobin / consistentHash（loadbalance）隐藏**。字符串 values / zh-rCN / zh-rHK / zh-rTW。
- **数据**：BalancerBean v13（`probeTimeoutSec`、`probeConcurrency`），只有设了值才写 v13，未设置的组仍写 v12，旧正式版可读。
- 测试：Go `probe_tuning_test.go`（默认 8/5 s、钳制、峰值并发、只复测冷启动/曾可用、复测 ≤2.5 s 且失败记录、离线不复测）、`probe_settings_test.go`（默认 5 s/6、钳制、JSON、批次峰值与守卫、组用自己的设置）；Kotlin ConfigBuilderAutoSelectTest（默认不输出、故障转移 3000、覆盖与钳制、按路由分发：urltest/autoselect 输出、loadbalance 不输出）、ConfigBuilderLoadBalanceTest、BalancerBeanMigrationTest（v13 往返、未设置仍为 v12 长度、v12 读为 0）、BalancerSettingsSafetyContractTest（两个新 key）。
- 交互审查：补丁 40（手动 URL 测试复测，Kotlin TestInstance）与组内检测无共享代码；补丁 53 功耗分级不改组检测并发/超时；补丁 56 主节点提醒读 ActiveOutboundTracker 的实际叶子，复测轮最多让「首轮无任何成功」时的最终切换晚 ≤2.5 秒（首轮有成功时仍提前切换）；补丁 60 只涉及 selector。现有 autoselect / urltest / loadbalance Go 测试全部通过。

workflow 期望由 `8bfd9c67` 另提交。

## 校验结果（26.12.12.7 / 2706，2026-12-31）

- formal HEAD `8bfd9c67`（`7b59bc9b` 之上 `81804f99` → `4fa22b39` → `a371b753` → `da68a25a` → `aaedbf68` + workflow 期望 `8bfd9c67`，快进推送，非强推）。
- **重放校验**：全新 v26.12.12（`2febdba1`）按 00a → … → 56 → 57 → 58 → 59 → 60 → 61 顺序（不含 00）逐块 `git apply`，**62 块全部干净贴上、零 .rej**；
  补丁 57–61 涉及的 62 个文件中 59 个与 formal `8bfd9c67` 逐字节一致，其余 3 个（Constants.kt、values / values-zh-rCN strings.xml）只差已知的正式版身份
  （com.ownbox.app→com.ownbox.fork、OwnBox→MyBox 品牌字符串，不在补丁集里）。
- **本地 Go**：`go build ./...`、`go vet`、`go test ./protocol/autoselect ./protocol/urltest ./protocol/loadbalance` 通过（sing-box v1.15.0-beta.6 + 版本化补丁）。Kotlin 首次在 CI 编译。
- **CI**：Formal Artifact Only run **52939804490**（head `8bfd9c67`）通过（含 `app:testPreviewDebugUnitTest`、签名/身份 versionName 26.12.12.7、versionCode 2706/ABI 自检）。
- **APK**：artifact `MyBox-26.12.12.7-arm64-v8a`（id `18319858484`），26,607,750 字节，SHA256 `ba270dd1909681a34614be2278ffedcf5628be48d8cca69876350a5af7112cb1`（与 CI sha256sums.txt 一致）。
- 未真机测试。重点：策略组「检测超时/并发」留空时行为同 2705；设 2 秒/12 并发后自动选择统计页检测明显变快；粘性或 loadbalance 策略下两项隐藏；
  流量图表开关关闭后路由节点/主节点提醒照常；选择器模式重启后内核节点与界面一致。

## v26.12.12.6 / 2705（2026-12-30）：路由节点闸门改用共享直连检测、主节点/路由节点提醒去重、强制门户判不通（补丁 56 重新生成）

**versionName 26.12.12.6 不变 / versionCode 2705**（nb4a VERSION_CODE 641→642；workflow `-PoverrideVersionCode=2705`，
名称仍 26.12.12.6；SINGBOX_VERSION v1.15.0-beta.6 不变）。上游仍评估到 **v26.12.12.84-preview**（本轮没有上游内容）。补丁数不变（57 块，00a–56）。

| 补丁 | 文件 | formal 提交 | 情况 |
|---|---|---|---|
| 56（重新生成） | `56-route-node-main-node-alert-and-flapping.patch` | `1c91a481`（含 nb4a 版本号） | ① 路由规则节点网络闸门（`isRouteNodeNetworkIssue`）：对照通 → 照旧判节点失败；对照**测不通**（主节点自己可能也挂了）或拿不到对照时，跑与主节点闸门共用的直连检测（`sharedDirectReachable`，10 秒内复用、串行）：直连通 → 不是网络问题，照常提醒；直连不通 → 网络问题，不提醒。不再看 VALIDATED。② 去重：路由节点恰好是当前主节点叶子时只发「当前节点 X 不可用」，路由提醒在安排时和观望结束发出时都把它剔除（`routeRulesExcludingMainNode`），其它失败路由节点照常；该节点的反复中断账只由主节点路径记（`isFlapAccountedByMainNode`），每次失败→恢复只算一次；路由检测先确认了主节点失败时立即交给主节点路径复核并提醒（`shouldHandOffToMainNode`，防止“IP 被封、tx 为 0”时主节点卡顿判据抓不到而漏提醒）；节点成为主节点时作废它作为路由节点留下的持续失败计时。路由页照常标红。③ 直连检测强制门户规则（`isDirectCheckPass`）：任一 generate_204 回 204 → 通；否则任一地址回非 204（30x、200 带内容、4xx 等）→ 强制门户/未认证 → 不通，即使 TCP 53 能连上；只有 204 地址全部没响应（连不上/超时/零字节）时 TCP 53 才算通。RouteNodeMainHealthTest 30 用例、RouteNodeHealthTest 闸门用例改写 |

workflow 期望由 `7b59bc9b` 另提交。

## 校验结果（26.12.12.6 / 2705，2026-12-30）

- formal HEAD `7b59bc9b`（`324cbf23` 之上补丁 56 修订 `1c91a481`（含 nb4a 版本号）+ workflow 期望 `7b59bc9b`，快进推送，非强推）。
- **重放校验**：全新 v26.12.12（`2febdba1`）按 00a → … → 55 → 56（重新生成）顺序（不含 00）逐块 `git apply`，
  **57 块全部干净贴上、零 .rej**；补丁 56 涉及的 8 个文件中 BaseService.kt、RouteNodeHealth.kt、RouteNodeHealthTest.kt、RouteNodeMainHealthTest.kt、
  values-zh-rHK/zh-rTW strings.xml 与 formal `7b59bc9b` 逐字节一致；values / values-zh-rCN strings.xml 仅差已知的正式版身份（OwnBox→MyBox 品牌字符串，不在补丁集里）。
- **CI**：Formal Artifact Only run **52764145868**（head `7b59bc9b`）通过（含 `app:testPreviewDebugUnitTest`、签名/身份 versionName 26.12.12.6、versionCode 2705/ABI 自检）。
- **APK**：artifact `MyBox-26.12.12.6-arm64-v8a`（id `18247263266`），26,578,021 字节，SHA256 `9753c177024b53c15b0636140cfd0fdd5814ee3c3d394fd363034424e23b7f23`（与 CI sha256sums.txt 一致）。
- 未真机测试。重点：主节点挂掉时路由节点（不同节点）也挂 → 两条提醒都应出现；路由节点就是当前节点 → 只有「当前节点 X 不可用」一条；
  连上需要网页认证的 Wi-Fi（未登录）→ 不弹任何节点提醒。

## v26.12.12.6 / 2704（2026-12-30）：主节点提醒的网络闸门不再要求 VALIDATED，直连检测单独决定（补丁 56 重新生成）

**versionName 26.12.12.6 不变 / versionCode 2704**（nb4a VERSION_CODE 640→641；workflow `-PoverrideVersionCode=2704`，
名称仍 26.12.12.6；SINGBOX_VERSION v1.15.0-beta.6 不变）。上游仍评估到 **v26.12.12.84-preview**（本轮没有上游内容）。补丁数不变（57 块，00a–56）。

| 补丁 | 文件 | formal 提交 | 情况 |
|---|---|---|---|
| 56（重新生成） | `56-route-node-main-node-alert-and-flapping.patch` | `e376cc92`（含 nb4a 版本号） | 主节点提醒的网络闸门去掉“底层网络 VALIDATED”前提：国内很多 ROM 从不置 VALIDATED，2703 的闸门会让主节点提醒永远不响。现在只看直连检测（受保护、绑定物理网络的 socket：miui/hicloud/vivo/google.cn generate_204 或 TCP 223.5.5.5:53 / 119.29.29.29:53）：通 → 网络正常，可提醒；不通 → 本机网络问题，不提醒，1 分钟后再试。`isMainNodeNetworkIssue(directOk)` 单参数；RouteNodeMainHealthTest 21 用例（闸门用例改为“直连单独决定”，新增“网络问题 1 分钟后再试”） |

workflow 期望由 `324cbf23` 另提交。路由规则节点的闸门（补丁 33/34/36 的 `isRouteNodeNetworkIssue`）**未改**：它对照优先（别的节点 60 秒内有回包，
或主节点/组内选中节点测通），只有拿不到对照（`controlProbe` 返回 null：没有选中节点、选中的普通节点本身就是被测节点、策略组里没有可用的对照成员、对照是嵌套策略组、读不到配置）时才看
VALIDATED——这种情况下在不置 VALIDATED 的机型上路由节点失败会被当成网络问题压下（与主节点闸门是不同函数，不共享）。仅记录，未改动。

## 校验结果（26.12.12.6 / 2704，2026-12-30）

- formal HEAD `324cbf23`（`2b367fcd` 之上补丁 56 修订 `e376cc92`（含 nb4a 版本号）+ workflow 期望 `324cbf23`，快进推送，非强推）。
- **重放校验**：全新 v26.12.12（`2febdba1`）按 00a → … → 55 → 56（重新生成）顺序（不含 00）逐块 `git apply --check` + `git apply`，
  **57 块全部干净贴上、零 .rej**；重放树的 RouteNodeHealth.kt / RouteNodeMainHealthTest.kt 与 formal `324cbf23` 逐字节一致。
- **CI**：Formal Artifact Only run **52758802323**（head `324cbf23`）通过（含 `app:testPreviewDebugUnitTest`、签名/身份 versionName 26.12.12.6、versionCode 2704/ABI 自检）。
- **APK**：artifact `MyBox-26.12.12.6-arm64-v8a`（id `18245615493`），26,575,843 字节，SHA256 `107d02e996e11c1ce9272b0bda4caa40c6e2ac4e777431f8b50d02800706e3ee`（与 CI sha256sums.txt 一致）。
- 未真机测试。重点：在不置 VALIDATED 的国内机型上，当前节点断流约 25 秒（亮屏）后应弹「当前节点 X 不可用」；本机断网/飞行模式仍不弹。

## v26.12.12.6 / 2703（2026-12-30）：当前主节点失效提醒、反复中断提示、路由节点亮屏快档、URL 测试复测提速（补丁 56 新增，补丁 36、40 重新生成，补丁 48 仅上下文重生成）

**versionName 26.12.12.6 / versionCode 2703**（nb4a VERSION_NAME 26.12.12.6、VERSION_CODE 640；workflow
`-PoverrideVersionCode=2703`；SINGBOX_VERSION v1.15.0-beta.6 不变）。上游仍评估到 **v26.12.12.84-preview**（本轮没有上游内容）；
选择性 backport 模式不变。补丁集增至 **57 块**（00a–56，无 12、32；00 为测试版身份不计）。

按“归到所属补丁、已有的更新、只有真正新的才新建”的规则：

| 补丁 | 文件 | formal 提交 | 情况 |
|---|---|---|---|
| 36（重新生成） | `36-route-node-quiet-and-grace.patch` | `07bb092e`（含 nb4a 版本号） | 路由节点亮屏快档属于既有路由节点健康功能的时序（流量门槛/复测由 36 最后定型），并入 36 |
| 56（新建） | `56-route-node-main-node-alert-and-flapping.patch` | `bb4d5ba7` | 当前主节点监控 + 直连网络闸门 + 时好时坏节点冷却 + 反复中断提示，全新功能 |
| 40（重新生成） | `40-url-test-auto-retry.patch` | `9cd2624e` + `2b367fcd` | 复测阶段立即显示“准备重试 N 个节点…”、开测即显示节点名、延迟 500/300 ms、默认复测并发 2；超时失败不再做第二次尝试（只对快速偶发失败） |
| 48（仅上下文重生成） | `48-subscription-ua-reset.patch` | 无（formal 不变） | 48 把 zh-rTW strings.xml 整文件 CRLF→LF；补丁 40 在该文件新增一行后，48 的整文件 hunk 必须带上这一行才能贴上，内容改动不变 |

workflow 期望由 `e47eeefe` 另提交；`2b367fcd` 为补丁 40 的追加修订（复测超时不再二次尝试 + 契约测试跟随新进度文案；第一次 CI run 52754637840 只挂在该契约测试上）。

## 校验结果（26.12.12.6，2026-12-30）

- formal HEAD `2b367fcd`（`b5ed8d2a` 之上补丁 36 快档 `07bb092e`（含 nb4a 版本号）+ 补丁 56 `bb4d5ba7` + 补丁 40 修订 `9cd2624e`
  + workflow 期望 `e47eeefe` + 补丁 40 追加修订 `2b367fcd`，快进推送，非强推）。
- **重放校验**：全新 v26.12.12（`2febdba1`）按 00a → … → 35 → 36（重新生成）→ 37 → 38 → 39 → 40（重新生成）→ 41 → … → 47 →
  48（上下文重生成）→ 49 → … → 55 → 56 顺序（不含 00）逐块 `git apply --check` + `git apply`，**57 块全部干净贴上、零 .rej**；
  重放树与 formal `2b367fcd` 仅差已知 10 个非代码文件（preview.yml、release.yml、test1-artifact-only.yml、6 个身份文件、nb4a.properties）。
- **CI**：Formal Artifact Only run **52756554481**（head `2b367fcd`）通过：版本化 sing-box 补丁回归、libcore Go 测试、
  `app:testPreviewDebugUnitTest`（含新增 RouteNodeFastTierTest 4 用例、RouteNodeMainHealthTest 20 用例、改过的 UrlTestRetry 用例）、
  签名/身份（versionName 26.12.12.6、versionCode 2703）/ABI 自检。
- **APK**：artifact `MyBox-26.12.12.6-arm64-v8a`（id `18243528906`），26,575,846 字节，SHA256
  `79de442c8256f7ad185906e97e44e1ce6704f8273e1ca8dc9933e69dc07a4308`（与 CI sha256sums.txt 一致）。
- 未真机测试。重点：① 当前节点断流约 25 秒（亮屏）后弹「当前节点 X 不可用」，切换节点/节点恢复后通知自动撤掉；
  ② 本机断网/飞行模式不弹；③ 时好时坏的节点 30 分钟内断 3 次以上只弹一条「不稳定」提示；④ 组内测速后复测阶段立即显示
  「准备重试 N 个节点…」，每个复测节点开测即显示名字；超时的节点不再二次尝试，4 个超时节点在默认 2 路并发下约 2 × 复测超时结束。

## v26.12.12.5 / 2702（2026-12-30）：上游 .79 修复、测速盒先关后放槽、回环订阅与 ?sni= 链接（补丁 54、55，补丁 40 修订）

**versionName 26.12.12.5 / versionCode 2702**（nb4a VERSION_NAME 26.12.12.5、VERSION_CODE 639；workflow
`-PoverrideVersionCode=2702`；SINGBOX_VERSION v1.15.0-beta.6 不变）。上游已评估到 **v26.12.12.84-preview**；仍为选择性
backport 模式。补丁集增至 **56 块**（00a–55，无 12、32；00 为测试版身份不计）。

| 补丁 | 文件 | formal 提交 | 上游 SHA | 方式 |
|---|---|---|---|---|
| 54 | `54-upstream-79-core-ui-protocol-fixes.patch` | `ab146b84`（含 nb4a 版本号） | b7248c14（.79） | cherry-pick + 冲突改编 |
| 40（修订） | `40-url-test-auto-retry.patch` | `2f85147d` | f3df457e（.84）TestInstance 部分 | 手工并入，补丁 40 整块重新生成 |
| 55 | `55-loopback-subscription-http-sni-link.patch` | `c3ba38c7` | 4e2c061d（.82）部分 | 手工改编 |

上游 .79–.84 评估结论：
- `.79` b7248c14：移植（补丁 54），跳过的 hunk 见补丁 54 小节。
- `.80`、`.81`、`.83`：跳过（UI/功能或依赖未移植代码，用户已确认不跟）。
- `.82` 4e2c061d：只取回环订阅本地直连与 `?sni=` 代理链接解析（补丁 55）；单 URL 探测、超时菜单、实时排序、批量测速提速不移植。
- `.84` f3df457e：只取 TestInstance“先 close() 测速盒再放并发槽”（并入补丁 40）；DoH 缓存（`urltest_dns_cache.go`）与 ConfigBuilder 改动不移植。

## 校验结果（26.12.12.5，2026-12-30）

- formal HEAD `b5ed8d2a`（`1ca898a6` 之上补丁 54 `ab146b84`（含 nb4a 版本号）+ 补丁 40 修订 `2f85147d` + 补丁 55 `c3ba38c7`
  + workflow 期望 `b5ed8d2a`，快进推送，非强推）。
- **重放校验**：全新 v26.12.12（`2febdba1`）按 00a → … → 39 → 40（修订版）→ 41 → … → 53 → 54 → 55 顺序（不含 00）逐块
  `git apply --check` + `git apply`，**56 块全部干净贴上**；重放树与 formal `b5ed8d2a` 仅差已知 10 个非代码文件（preview.yml、
  release.yml、test1-artifact-only.yml、6 个身份文件、nb4a.properties）。
- **本地 Go 校验**（go1.26.11，sing-box v1.15.0-beta.6 + 版本化补丁，构建 tags 同 CI）：`go vet` 通过（libcore 根包、autoselect、
  loadbalance、urltest、vless/...）；`go test` 通过（同上各包，含新增 log_test、autoselect/loadbalance/urltest 关闭与重排测试、
  XHTTP 测试、`TestForceDirectLoopbackHosts`）。
- **CI**：Formal Artifact Only run **52731401135**（head `b5ed8d2a`）一次通过：版本化 sing-box 补丁回归、libcore Go 测试、`app:testPreviewDebugUnitTest`、签名/身份（versionName 26.12.12.5、versionCode 2702）/ABI 自检。
- **APK**：artifact `MyBox-26.12.12.5-arm64-v8a`（id `18233745567`），26,556,616 字节，SHA256
  `4e93a8e8ced9bb28de1fc17be0d5b74050317beddf1bb11b15e9836b608c68c9`（与 CI sha256sums.txt 一致）。
- 未真机测试。

## v26.12.12.4 / 2701（2026-12-29）：后台功耗与 CPU 优化、唤醒锁分级节能（补丁 53）

**versionName 26.12.12.4 / versionCode 2701**（nb4a VERSION_NAME 26.12.12.4、VERSION_CODE 638；workflow
`-PoverrideVersionCode=2701`）。上游已评估到 **v26.12.12.78-preview**；仍为选择性 backport 模式。补丁集增至 **54 块**
（00a–53，无 12、32；00 为测试版身份不计）。补丁 29（StatsBar/FAB 动效）、30/33–35（路由节点状态）、40（URL 测试自动复测，
含 TestInstance 计数）、43（自动选择按应用粘性）与 libcore 版本化 sing-box 补丁保持不变。

| 补丁 | 文件 | formal 提交 | 上游 SHA | 方式 |
|---|---|---|---|---|
| 53 | `53-background-power-wakelock-tiers.patch` | `c4679716` | a70b7ed6 | 改编 |

评估后**未移植**：
- `b18f9c97`（v26.12.12.77-preview）：价值低，且依赖已与我们分叉的 ConfigurationFragment，跳过。

## 校验结果（26.12.12.4，2026-12-29）

- formal HEAD `1ca898a6`（`214f001d` 之上补丁 53 提交 `c4679716`（含 nb4a 版本号）+ workflow 期望提交 `1ca898a6`，快进推送，非强推）。
- **重放校验**：全新 v26.12.12（`2febdba1`）按 00a → … → 52 → 53 顺序（不含 00）逐块 `git apply --check` + `git apply`，
  **54 块全部干净贴上**；重放树与 formal `c4679716` 仅差已知 10 个非代码文件（preview.yml、release.yml、test1-artifact-only.yml、
  6 个身份文件、nb4a.properties）。
- **CI**：Formal Artifact Only run **52519626534**（head `1ca898a6`）一次通过：版本化 sing-box 补丁回归、libcore Go 测试
  （含新增 log_test、persist 跳写/缓存失效、probe 取消后不拨备用地址）、`app:testPreviewDebugUnitTest`（测试源 @Test 611 个）、签名/身份/ABI 自检。
- **APK**：artifact `MyBox-26.12.12.4-arm64-v8a`（id `18144347612`），26,554,785 字节，SHA256
  `75fb66f02fea546d4d965b9477651917e20615aef2e21e4e3df47806679585a5`（与 CI sha256sums.txt 一致）；manifest
  package com.ownbox.fork、versionName 26.12.12.4、versionCode 2701。
- 未真机测试。

## v26.12.12.3 / 2700（2026-12-29）：选择性跟进上游（补丁 41–52）

**versionName 26.12.12.3 / versionCode 2700**（nb4a VERSION_NAME 26.12.12.3、VERSION_CODE 637；workflow
`-PoverrideVersionCode=2700`）。上游已评估到 **v26.12.12.76-preview**；本轮为**选择性 backport 模式**：
只挑与我们相关的修复/功能，按上游提交移植相关 hunk，补丁 00a–40 的行为（StatsBar 补丁 29、路由节点状态
30/33–35、URL 测试自动复测 40）保持不变。每块补丁注明对应上游 SHA。补丁集增至 **53 块**（00a–52，无 12、32；
00 为测试版身份不计）。内核 SINGBOX_VERSION 升至 **v1.15.0-beta.6**（nb4a.properties，不在补丁内）。

| 补丁 | 文件 | formal 提交 | 上游 SHA | 方式 |
|---|---|---|---|---|
| 41 | `41-utls-fingerprint-compat.patch` | `b6dba657` | b1490e6d | 移植 |
| 42 | `42-base64-vless-import.patch` | `5b3008f5` | 9443b0ff | 原样 |
| 43 | `43-sing-box-beta6.patch` | `17b931ad` | 7d35179b 43326beb 2271e424 6823f0c1 | 改编 |
| 44 | `44-pure-ip-rule-sets.patch` | `7e0d199c` | 255ca59b | 改编 |
| 45 | `45-protocol-hy2-reality-anytls-masque.patch` | `9bcd581d` | 11f643df 4a640f64 967bb281 | 改编 |
| 46 | `46-mixed-inbound-subscription-hy2-dup.patch` | `ca8284cd` | 8eec13a9 | 原样 |
| 47 | `47-gb-unit-region-fix.patch` | `eaf771f8` | cc6d2eca | 改编 |
| 48 | `48-subscription-ua-reset.patch` | `2108858c` | 3ea95e8d | 改编 |
| 49 | `49-dns-hosts-bootstrap-reuse.patch` | `e7e99669` | e9f53d1c | 改编 |
| 50 | `50-restart-crash-route-editor-guards.patch` | `da722402` | 6db856d4 faeaf84c | 改编 |
| 51 | `51-subscription-403-direct-fallback.patch` | `61a823a3` | db5ce917 | 改编 |
| 52 | `52-settings-search.patch` | `d00d3cc1` | 1e3b1ca9 | 改编 |

评估后**未移植**：
- `7b715d60`（链式代理前后置引用/嵌套顺序/取消选择残留）：依赖未移植的中间 ConfigBuilder 改动（emptyBalancers、
  excludedCount/filteredByInclusion），且引入新的 fail-closed 链校验模型（InvalidChainException/requiredHop/
  wouldCreateChainCycle）与 NodeTopology 顺序变更，须与 ConfigBuilder 同步改；我们保留宽松的前置/落地处理，风险过高，放弃。
- 其余上游提交（7d35179b 测速 UI、b2dffe6c 托管远程规则、多出口加固、贡献者主页、侧栏返回动画等）属于我们不需要的功能或依赖未移植工作。

## 校验结果（26.12.12.3，2026-12-29）

- formal HEAD `e9060112`（d7f03a3a 之上 12 个补丁提交 + 1 个 workflow 提交，快进推送，非强推）。
- **重放校验**：全新 v26.12.12（`2febdba1`）副本按 `00a → 00b → 00c → 01 → … → 11 → 13 → … → 31 → 33 → … → 52`
  顺序（不含 00）逐块 `git apply --check` + `git apply`，**53 块全部干净贴上**；重放树与 formal `e9060112` 仅差已知
  10 个非代码文件（preview.yml、release.yml、test1-artifact-only.yml、6 个身份文件、nb4a.properties）。
- **CI**：Formal Artifact Only run **52475498975**（head `e9060112`）一次通过：版本化 sing-box beta.6 补丁回归、
  libcore Go 测试、`app:testPreviewDebugUnitTest`（BUILD SUCCESSFUL；测试源 @Test 600 个，2699 时 542 个）、签名/身份/ABI 自检。
- **APK**：artifact `MyBox-26.12.12.3-arm64-v8a`（id `18125324444`），26,547,468 字节，SHA256
  `6ee8178983284dba815457b2a90be329301bba5104defef5d0dd5039ba9d5deb`（与 CI sha256sums.txt 一致）；CI aapt：
  package com.ownbox.fork、label MyBox、versionName 26.12.12.3、versionCode 2700、arm64-v8a，证书 SHA256 `a9094d2f…`。
- 未真机测试。

## 26.12.12.3 / 2700 补丁 40 修订（2026-12-29，不改版本号）

用户反馈：组内 URL 测试后被复测的节点仍报超时，随后单独测同一节点却正常；要求「跟这个功能之前的补丁合并，不更新版本」。
**补丁 40 已修订，不改版本号**（仍为 26.12.12.3 / 2700，nb4a VERSION_CODE 637，workflow 不动；同 versionCode 可覆盖安装）。
补丁集仍为 **53 块**（00a–52）。改动见下方补丁 40 小节：复测前等第一轮 `TestInstance` 全部关闭（≤8 s）再等 2000 ms、
复测默认串行（用户已设 >1 仍照用）、复测单次超时 `max(5000, min(2×t, t+5000))`、偶发失败 800 ms 后每节点再试一次（最多 2 次，
只落库最终结果）、逐次 trace 记录所用超时与等待实例关闭时长。说明文字不含这些数字，四份 locale 字符串未改。

- formal HEAD `214f001d`（`e9060112` 之上 1 个提交，快进推送）。
- **重放校验**：全新 v26.12.12（`2febdba1`）按 00a → … → 39 → 40（修订版）→ 41 → … → 52 逐块 `git apply`，**53 块全部干净贴上**；
  41–52 无需重新生成（只有 45 动 ConfigurationFragment，未碰复测代码）。重放树与 formal `214f001d` 仅差已知 10 个非代码文件。
- **CI**：Formal Artifact Only run **52479473254**（head `214f001d`）一次通过（含 `app:testPreviewDebugUnitTest`，测试源 @Test 605 个）。
- **APK**：artifact `MyBox-26.12.12.3-arm64-v8a`（id `18127032324`），26,548,313 字节，SHA256
  `0d2e9c804ee1e6950ce8cc3add682ccd4283cbfee23501bc1591cafa9de819d4`（与 CI sha256sums.txt 一致）；manifest versionName 26.12.12.3、versionCode 2700、package com.ownbox.fork。
- 未真机测试。

## v26.12.12.2（2026-12-24）：URL 测试失败自动复测与设置项

用户提出把「复测和保护自定义做成一个设置写进连通性测试的设置里」，并确认「开始吧」。
在 26.12.12.1 基础上出 **26.12.12.2 / 2698**（nb4a VERSION_NAME 26.12.12.2、VERSION_CODE 635；
workflow 用 `-PoverrideVersionCode=2698`），补丁集增至 **41 块**（00a–40）。
（本节是 2698 首版记录；补丁 40 已按 2699 最终版重新生成，「超过最多复测个数就不复测」等行为
已改，见紧接的「v26.12.12.2 / 2699」一节与下方补丁 40 小节。）

- 连通性测试设置对话框（`UrlTestPreference` / `layout_urltest_preference_dialog.xml`）新增
  「失败自动复测」区：开关默认开；复测并发数默认 2（≤0/非法回退 2）；最多复测个数默认 10
  （0=不限，<0/非法回退 10）；失败占比上限 % 默认 30（0 或 100=不限，越界/非法回退 30）。
  开关关闭时 3 个数字框变灰禁用。
- `urlTest()` 第一轮保持原并发与 `repeat(DataStore.connectionTestConcurrent)` 不变，只把
  `status == 3` 的超时/网络失败列为候补（`PluginNotFoundException` 的 status 2 与取消不参与）；
  纯函数 `planUrlTestRetry` 决定是否跑第二轮：关闭/无候补/全失败（passed=0）/超过最多复测个数/
  失败数 >5 且失败占比超过上限时不复测（≤5 个小分组不受占比上限限制）。
- 第二轮只复测候补节点，并发 = `min(retryConcurrency, 候选数)`，复用同一 `targetUrl`；进度
  对话框/最小化通知显示「复测 x / y」；成功写回 status 1/ping/error=null、DB、时间戳、小组件与
  `postUpdate`，仍失败保留 status 3 并更新 error；取消沿用原 job/清理流程。
- 提交：`4d64c1c1`（代码/测试/布局/字符串 + nb4a 版本号）+ `85d48023`（workflow 期望，经保险库
  `GITHUB_WORKFLOW_TOKEN` 的 Contents API 提交；本仓库 App 无 workflows 权限）。
- 新增 `UrlTestRetryPolicyTest`（11 用例：纯函数决策与边界、默认值/非法值回退）与
  `UrlTestRetrySettingsContractTest`（4 用例：默认资源、布局 ID 与默认隐藏、DataStore/配置页接线、
  三份 locale 字符串）。

### 校验结果（26.12.12.2 / 2698）

- **重放校验**：全新 v26.12.12（`2febdba1`）底包按 00a → 00b → 00c → 01 → … → 39 → 40
  逐块 `git apply --check` + `git apply`（不含测试身份 00），**41 块全部干净贴上、零冲突、零 .rej**；
  重放树与 formal `85d48023`（内容同 `4d64c1c1` 加 workflow 提交）逐文件比对仅差 10 个文件
  （`preview.yml`、`release.yml`、`test1-artifact-only.yml` + 6 个身份文件 + `nb4a.properties`）。
- **CI**：Formal Artifact Only run **51549939219**（head `85d48023`）completed/success：
  libcore 因 workflow 文件哈希变化重建（versioned sing-box patch 回归 + Go 测试 + Native Build 全过），
  `app:testPreviewDebugUnitTest` BUILD SUCCESSFUL 1m54s（源码树共 533 个 `@Test`，较上版 +15），
  APK 构建/签名/身份/ABI 自检全过（versionName 26.12.12.2、versionCode 2698、signerSHA256 a9094d2f…、
  ABI arm64-v8a）。
- **APK**：artifact `MyBox-26.12.12.2-arm64-v8a`（id `17753288322`，到期 2026-12-31 09:06:44 UTC
  = 2026-12-31 17:06:44 CST），26,148,162 字节，SHA256
  `dc67fa3dd38253fc5ee14eeeaf0add725dab31078b7f1cc51b51b2d58ab01989`
  （与 CI 的 sha256sums.txt 一致），本地 `downloads/MyBox-26.12.12.2-arm64-v8a.apk`。
  独立核对（`tmp/apk_verify.py`）：包名 `com.ownbox.fork`、versionName `26.12.12.2`、
  versionCode `2698`、minSdk 21 / targetSdk 35、证书 CN=OwnBox Personal
  （SHA256 a9094d2f…）、只有 `lib/arm64-v8a/libgojni.so`、`classes.dex` + `classes2.dex`；
  `connection_test_retry_*` 键在 resources.arsc 与 DEX，中文「失败自动复测」「失敗自動複測」
  「复测并发数」在 resources.arsc，`planUrlTestRetry` / `UrlTestRetryPolicyKt` /
  `normalizeUrlTestRetryConcurrent` / `updateRetry` / `beginRetry` 在 DEX；`com.ownbox.app` /
  `MyBoxTest` 均无。
- 未真机测试，待用户装机验收：连通性测试设置里出现「失败自动复测」区与 3 个数字项；关闭开关后
  数字项变灰；组内测试第一轮有少量超时失败时自动低并发复测并刷新为可用；全失败/失败过多时不
  复测；最小化通知与弹窗显示复测进度；取消正常。

## v26.12.12.2 / 2699（2026-12-24）：自动复测改进（补丁 40 最终版）

对 26.12.12.2 / 2698 的自动复测做评审改进，**versionName 不变（26.12.12.2），versionCode
2698 → 2699**（nb4a VERSION_CODE 635 → 636；workflow `-PoverrideVersionCode=2699`，与
26.12.12.1 在同一版本名下 2696 → 2697 同一做法）。这是同一功能的迭代，**不新增补丁号**：
改动并入 `40-url-test-auto-retry.patch`，补丁 40 只记最终形态（同补丁 30 折叠 .10–.12），
补丁集仍为 **41 块**（00a–40）。

1. **只复测偶发错误**：新增纯函数 `isTransientUrlTestError(error)`。证书（x509 / certificate /
   unknown authority / self-signed / expired / 主机名不符）、认证（authenticat / unauthorized /
   forbidden / invalid user / password）、NXDOMAIN / no such host、connection refused、
   unsupported / plugin / unknown method、配置错误一律不复测（永久标记优先判定）；超时 /
   deadline / i/o timeout / EOF / connection reset / broken pipe / 网络不可达 / no route /
   HTTP2·QUIC 断流与空闲超时 / AWG handshake wait timeout / 「URL test timeout」属偶发。
   **未识别的错误按偶发处理**（保守，保持 2698 对所有 status 3 都复测的行为）。只有 status 3
   且偶发的进候补，`eligibleFailureCount` 只计这些；`Protocols.genFriendlyMsg` 依赖
   app context、不是纯函数，故未直接复用，关键词与其分类对齐。
2. **超过上限只复测前 N 个**：不再「超过最多复测个数就整轮不复测」，而是复测前 N 个
   （N = 最多复测个数，0 = 不限）。候补排序 `orderUrlTestRetryCandidates`：本轮前曾成功
   （上次 status 1 且 ping>0）的优先、上次延迟低的优先，再按组内原顺序。失败占比上限语义
   不变（偶发失败数 >5 且占比超限视为整网异常、整轮不复测，≤5 免除；0/100=不限）；
   `planUrlTestRetry` 返回 `retryCount = min(候补数, N)`。
3. **复测前等待 1500 ms**：`UrlTestRetryDefaults.RETRY_DELAY_MS`，可取消的 `delay`，取消
   对话框会取消 mainJob 立即结束等待。
4. **共用测试路径**：第一轮与复测共用 `runBatchUrlTest(urlTest, profile, workerId, stage)`
   （置 status 0、`withTimeoutOrNull` doTest、PluginNotFound/Cancellation/Exception 分支、
   DB `updatePingResult`、`recordProfileTestTimestamp`、小组件刷新、`postUpdate`）。第一轮
   行为与 trace 日志逐字不变（stage = `batch`）；复测轮 stage = `retry`，也有 dispatch/result 日志。
5. **复测进度独立计数**：弹窗与最小化通知在复测阶段显示「重试 x / y」，进度条 0 → y
   （不再把总数跳成 proxyN + retryN）。`connection_test_retry_progress` 四个 locale 均改为
   「重试/重試/Retry」。
6. **排队复测的节点不再显示红色失败**：复测开始时把入队节点内存 status 置 0 并 `postUpdate`，
   `order.record(id, 0, 0)` 让其回到实时排序的待测区（`LiveLatencyOrder.record` 对 status 0
   改为移除结果 = pending），复测结果出来后才落位；DB 保留第一轮结果直到被复测结果覆盖，
   取消时 `reloadProfiles` 从 DB 恢复。不复测时一切不变。
7. **设置说明文字**：最多复测个数下「0 = 不限；超过时只重试前 N 个」，失败占比下「失败超过
   5 个且占比超过此值时视为网络异常，不重试；0 或 100 = 不限」，开关下「只重试超时、断流等
   偶发错误，证书/认证等错误不重试」（en / zh-rCN / zh-rHK / zh-rTW）。同时把该区中文标签
   「复测/複測」统一为「重试/重試」，与进度文字一致。
- 测试：`UrlTestRetryPolicyTest` 11 → 17 用例（「超过最多就跳过」改为「只复测前 N 个」，新增
  占比上限优先于前 N、偶发/永久错误分类、未知/空错误按偶发、候补排序、延迟常量），
  `UrlTestRetrySettingsContractTest` 4 → 6 用例（偶发分类与前 N 接线、延迟位置、共用测试路径、
  复测独立进度与 pending 回归、四份 locale 与新布局 ID），`LiveLatencyOrderTest` +1
  （status 0 回到待测区）。源码树共 542 个 `@Test`（较 2698 +9）。
- 提交：formal `f1a1e794`（代码/测试/布局/字符串 + nb4a VERSION_CODE 636）+ `d7f03a3a`
  （workflow 期望 2699）；formal 历史不改写。

### 校验结果（26.12.12.2 / 2699）

- **重放校验**：全新 v26.12.12（`2febdba1`）底包按 00a → 00b → 00c → 01 → … → 39 → 40（最终版）
  逐块 `git apply --check` + `git apply`（不含测试身份 00），**41 块全部干净贴上、零冲突、零 .rej**；
  重放树与 formal `d7f03a3a` 逐文件比对仅差 10 个文件（`preview.yml`、`release.yml`、
  `test1-artifact-only.yml` + 6 个身份文件 + `nb4a.properties`），与 2698 时相同，差异中不含任何
  retry / urltest 相关行。
- **CI**：Formal Artifact Only run **51572063949**（head `d7f03a3a`）completed/success：libcore 因
  workflow 文件哈希变化重建并通过；`app:testPreviewDebugUnitTest` 通过；APK 构建/签名/身份/ABI
  自检全过（versionName 26.12.12.2、versionCode 2699、signerSHA256 a9094d2f…、ABI arm64-v8a）。
- **APK**：artifact `MyBox-26.12.12.2-arm64-v8a`（id `17763665449`，到期 2026-12-31 19:16 CST），
  26,152,961 字节，SHA256 `f4e13aefd78235c25c5f43f4c451b137739fe897bb898ba0d6b65a474f5d9e22`
  （与 CI 的 sha256sums.txt 一致）。独立核对：只有 `lib/arm64-v8a/libgojni.so`、`classes.dex` +
  `classes2.dex`；Manifest 含 versionCode 2699；resources.arsc 含「只重试超时、断流等偶发错误」
  「重试 %1$d / %2$d」「重試 %1$d / %2$d」「失败自动重试」；DEX 含 `isTransientUrlTestError` /
  `orderUrlTestRetryCandidates` / `runBatchUrlTest` / `UrlTestRetryCandidate` / `beginRetry`。
- 未真机测试，待用户装机验收：证书/密码错误的节点不再被复测；失败多于「最多复测个数」时只复测
  前 N 个（之前可用的先测）；第一轮结束约 1.5 秒后开始复测，期间可取消；复测阶段弹窗/通知显示
  「重试 x / y」；排队复测的节点在列表里不再先沉底标红；设置里显示三条说明文字。

## v26.12.1 换底包（2026-12-02）

底包已换成上游 **v26.12.1**，commit `1e1e4731`（tag 对象 `2fff0119`，2026-12-01 发布；
SINGBOX_VERSION v1.15.0-alpha.15）。正式版状态：**26.12.1.2 / 2680**，formal 分支
`684fe250`（包名 com.ownbox.fork、应用名 MyBox、证书 a9094d2f）。
要求清单：`~/workspace/ownbox/REQUIREMENTS-26.12.1.md`（15 项沿用 + 第 16 项 = 补丁 20
+ 第 17 项 = 补丁 21 + 第 18 项 = 补丁 22 + 第 19 项 = 补丁 23）。

应用顺序（v26.12.1 底包）：
`00a → 00b → 00c → 01 → 02 → 03 → 04 → 05 → 06 → 07 → 08 → 09 → 10 → 11 → 13 → 14 → 15 → 16 → 17 → 18 → 19 → 20 → 21 → 22 → 23`
（无 12、无 15，见下；00 是测试版身份，正式版不贴）。25 块均已 `git apply` 逐块贴上；
全贴后与正式版 26.12.1.2 树对比，仅差 9 个正式版身份文件（见“校验结果”）。

改编情况（相对 26.11.24 版补丁文件）：

| 情况 | 补丁 |
|---|---|
| 干净打上 | 04、07、08、10、11、13、17、18、19（9 块） |
| 改编打上 | 00a、01、02、03、05、06、09、14、15、16（10 块） |
| 上游已修 | 15 的“多选”菜单图标 hunk——v26.12.1 自己在纯文字菜单重构里删了那行，本补丁不再重复删，其余部分照改编打上 |
| 新增 | 00b（versionCode override）、00c（arm64-only splits）、20（策略组保存重启）、21（订阅卡片恢复，.6 修复补进补丁集）、22（撤销底部控制栏样式）、23（撤销动效强度） |

改编要点（只列与旧版补丁文件的差异）：
- **00a**：等效转换——上游改了 strings.xml 内容，旧补丁文件贴不上；按新底包重新生成（仍为整文件 CRLF→LF）。
- **01**：4 处改编——refreshNavMenu 双参调用、ic_navigation_menu 上游双杠图标换回 .85 汉堡、nav_connections 图标/可见性、amoled 文字色。
- **02**：2 处改编——nav_faq 已被上游删、diagnostics 从 misc 移到 about 组。
- **03**：ConfigBuilder 3 处 + autoselect/loadbalance Go 侧随上游重构改编；**另删 2 个 hunk**：上游 v26.12.1 自己已在 `ChainGraphContext` 末尾加了 `forExport` 参数（补丁旧版又加了一份，构建报重复声明），补丁文件里已去掉 `private val forExport` 声明与 `forExport = forExport` 传参两处，保留 `forExport = true`（assembleChainGraphForTest）与 `!forExport` 条件。
- **05**：容忍度行保留上游 v26.12.1 的优先级层级条件，另加 probeSettingsVisible()。
- **06**：N3 处上游把 isGroupDisabled 参数改名为 ::isGroupDisabledCached。
- **09**：35 个新字符串插到 connections_history_empty 之后（上游在其后加了行）；**版本化 libcore 补丁目录随 sing-box 版本改名**：`buildScript/lib/core/patches/v1.15.0-alpha.13/` → `v1.15.0-alpha.15/`（4 个文件，内容不变；SINGBOX_VERSION 升 alpha.15 后旧目录名会导致 CI 的 `test_patches.sh` 报错缺目录）。
- **14**：smartAppPolicies 处上游新增 liveGraphRange/liveGraphSmooth 行。
- **15**：除“多选”图标 hunk 上游已修外，其余照改编打上。
- **16**：QUIC 删除等 hunk 上下文漂移，按新位置改编；其余不变。
- **00b / 00c**：见下两节。**20**：见“20-strategy-group-save-restart.patch”一节。**21**：见“21-subscription-card-restore.patch”一节。

注意：补丁文件若用 `git show` 重新生成，必须用**二进制模式**（`git show --binary`，
Python 里用 bytes 而不用 text 模式）——text 模式的通用换行会吃掉 CRLF 文件里的 `\r`，
导致 00a 及所有含 CRLF 上下文的块贴不上；`--binary` 否则 01 里 10 个 PNG 删除的
二进制内容会丢成 “Binary files differ”，同样贴不上。

行数统计口径：`+` 新增行 / `-` 删除行（按补丁文件实测；`00a` 为整文件行尾改写，
`+`/`-` 相等不代表无变化）。

## v26.12.1.25-preview 换底包（2026-12-06）

底包换成上游 **v26.12.1.25-preview**，commit `b4a92bc1`（用户 2026-12-06 确认跟进
preview 线做正式版；相对 v26.12.1 稳定版领先 61 个提交、152 个文件；
SINGBOX_VERSION v1.15.0-alpha.16）。正式版状态：**26.12.1.8 / 2686**，formal 分支
`2b94ef63`（包名 com.ownbox.fork、应用名 MyBox、证书 a9094d2f），CI run 47651196441
成功；补丁 29 由其他 AI 会话直接提交 formal 后补录进补丁集：FAB 容器解锚底栏，
固定 bottom-gravity 凹槽位、只随同一进度平移，修滚动反向抖动（supersede 补丁 27
的锚定定位模型；补丁 28 迟滞/切换锁定/短列表常驻不变）。26.12.1.7（formal
`2cd1f0ae`，CI run 47647883188）为上一版，用户真机反馈上滑再下滑仍抖；
26.12.1.3（formal `882bed66`，CI run 47620909635）真机启动失败，根因与修复见
下面补丁 13 与“校验结果”末尾记录。要求清单：`~/workspace/ownbox/REQUIREMENTS-26.12.1.25.md`（15 项沿用
+ 第 16–19 项 + 第 20 项 = 补丁 24 隐藏死开关 + 第 21 项 = explicit-nodes 入口常显跟上游
+ 第 22 项 = 补丁 25 FAB 补偿 + 第 23 项 = 补丁 26 侧边栏顺序
+ 第 24 项 = 补丁 27 底栏/FAB 一体平移 + 第 25 项 = 补丁 28 滚动迟滞/切换锁定
+ 第 26 项 = 补丁 29 FAB 解锚底栏）。

应用顺序（v26.12.1.25-preview 底包）：
`00a → 00b → 00c → 01 → 02 → 03 → 04 → 05 → 06 → 07 → 08 → 09 → 10 → 11 → 13 → 14 → 15 → 16 → 17 → 18 → 19 → 20 → 21 → 22 → 23 → 24 → 25 → 26 → 27 → 28 → 29`
（无 12；00 是测试版身份，正式版不贴）。31 块逐块 `git apply` 全部贴上；全贴后与
正式版 26.12.1.8 树对比，仅差 9 个正式版身份文件（见“校验结果”）。

改编情况（相对 v26.12.1 版补丁文件）：

| 情况 | 补丁 |
|---|---|
| 干净打上 | 00b、00c、02、04、05、07、08、10、11、13、17、18、19、20、21、22（16 块） |
| 改编打上 | 00a、01、03、06、09、14、15、16、23（9 块） |
| 上游已吸收 | 无（0 块） |
| 新增 | 24（隐藏「从连接中学习」死开关，恢复 v26.12.1 rebase 时丢失的隐藏行）；25（经典底栏隐藏时 FAB 容器反向补偿，恢复 .85 完整常驻）；26（侧边栏「分流连接」移到可选仪表盘之前，紧贴自定义路由下方）；27（底栏/FAB 单一进度一体平移，supersede 补丁 25 运动模型）；28（滚动迟滞+切换锁定+短列表常驻）；29（FAB 解锚底栏，其他 AI 提交 formal 后补录，supersede 补丁 27 锚定定位） |

改编要点（只列与 v26.12.1 版补丁文件的差异）：
- **00a**：等效 CRLF→LF 转换（新底包 strings.xml 仍是 CRLF，按新底包重新生成）。
- **01**：MainActivity / ConfigurationFragment / themes 三方合并无冲突。
- **03**（最重）：BalancerBean 序列化升 **v12**——上游 v10 尾部 countryMatchMode 与
  MyBox v11 尾部（legacyStrategy + 4 布尔）冲突，合并为 v12 = MyBox 尾部 +
  countryMatchMode 追加；v10/v11 旧数据可读（countryMatchMode 默认 SMART），迁移
  测试补 v12 用例。autoselect/loadbalance 的 sticky 合并进上游
  watchdog/noResp/recordDialOutcome 重构（并集语义）。explicit-nodes 入口按上游
  .25-preview 常显（用户 2026-12-06 决定；GROUP 型可加指定节点自动转 MIXED）。
  构建期另修两处并折回本补丁：① libcore healthPriority 让未过期 available hint
  压过 degraded、降级节点排回首位，改为 degraded 先判；② **v6 嗅探 bug**——
  `BalancerBean.deserialize` 用 `input.getBuffer()[input.position()]` 偷看下一字节，
  但 Kryo 5.2.1 的 `ByteBufferInput.getBuffer()` 直接抛
  UnsupportedOperationException，所有 v6 blob（MyBox .85 与上游）反序列化都失败
  （被 KryoConverters 的 catch 吞掉、JVM 单测里又被 Logs.e 触发的 Libcore
  UnsatisfiedLinkError 掩盖）；改用 `input.getByteBuffer().get(input.position())`，
  并补真正的 .85 布局 v6 迁移测试（原名为 mybox-85-format 的测试实际写的是上游
  布局，已改名）。
- **06**：N3 fallback 顺序条件移位到上游搬走的 resolve 位置，删重复块。
- **09**：版本化 libcore 补丁目录 alpha.15 → **alpha.16**；两个 libcore 补丁已对
  sing-box v1.15.0-alpha.16 验证 `git apply` 干净。
- **14**：force 策略规则排在上游新增 Smart-Private / GooglePlay / Foreign-Domains
  之前，自动应用集排除强制项。
- **15**：Play 内置路由块在上游现位置删除；getRules 仍为 allRules()。
- **16**：QUIC 在上游全部 **4 处**删除（含 .25 新增的 Telegram DC UDP443 与末尾
  smart UDP443 两处旧补丁没有的）；reject 桶消失；AdGuard 隔离列表条目已删，但
  上游新增的 BUILTIN_DNS_BOOTSTRAP_HOSTS 里的 AdGuard 条目保留（仅作 DoH 引导
  解析，不强制流量，按上游新行为正常带入）。
- **23**：motion 字符串删除，上游新增 select / group-search / strategy 字符串保留；
  level() 写死 0、对话框系统动画、单选标准下拉均在。
- **02 / 03 / 16**（构建期折回）：上游新增的 4 个契约测试断言上游行为、与 MyBox
  有意改动冲突（抽屉顺序、策略组偏好、Play enrichment、QUIC 文案），已按 .85
  行为适配测试并折进对应补丁。workflow 新增单元测试步骤
  （`app:testPreviewDebugUnitTest`，上游 preview CI 同款，用户已批准保留）。

上游新行为正常带入：路由规则多条件 OR 逻辑（.23）、断流卡顿修复与策略加固、
sing-box alpha.16、VLESS Reality 握手 EOF 兼容、Hysteria2 证书 pinning 等。

## v26.12.1.27-preview 换底包（2026-12-07）

底包换成上游 **v26.12.1.27-preview**，commit `3eebbc85`（用户 2026-12-07 要求跟进
上游最新 release；相对 v26.12.1.25-preview 领先 14 个提交（compare 口径，含 3 个 dependabot
侧支提交；first-parent 10 个）、10 个文件；
SINGBOX_VERSION 升 **v1.15.0-alpha.17**）。正式版状态：**26.12.1.9 / 2687**，formal
分支 `4e9e342b`（链 `2b94ef63` → `f37004c1` rebase → `3b096681` 工作流期望 →
`4e9e342b` nb4a 身份修正；包名 com.ownbox.fork、应用名 MyBox、证书 a9094d2f）。

应用顺序（v26.12.1.27-preview 底包）：与 .25-preview 完全相同，
`00a → 00b → 00c → 01 → 02 → 03 → 04 → 05 → 06 → 07 → 08 → 09 → 10 → 11 → 13 → 14 → 15 → 16 → 17 → 18 → 19 → 20 → 21 → 22 → 23 → 24 → 25 → 26 → 27 → 28 → 29 → 30`。
（补丁 30 为路由规则状态检测，26.12.1.12 最终版，共 32 块；见本文“26.12.1.12”一节。
31 块为 .9 时的口径，下文 .27 换底包记录里的 31 块指当时状态。）
31 块逐块 `git apply --check` → `git apply` **全部干净贴上，无一处冲突、无 .rej**
（本轮不需要任何 hunk 改编）。

改编情况（相对 .25-preview 版补丁文件）：

| 情况 | 补丁 |
|---|---|
| 干净打上 | 00a、00b、00c、01–11、13–29（全部 31 块） |
| 改编打上 | 09（仅版本化 libcore 补丁目录改名 alpha.16 → alpha.17，补丁内容 0 改动） |
| 上游已吸收 | 无 |
| 新增 | 无 |

上游 .25→.27 带来的变化（都已正常带入）：
- **.26 清理不可用节点**：`ConfigurationFragment` 的「删除不可用」对话框改为批量
  `SagerDatabase.proxyDao.deleteProxy(toClear)`，删除后按组刷新节点数卡片
  （`updateSubscriptionInfoCard()`），`SpeedTestAndroidContractTest` 同步放宽断言。
  与补丁 28 在该文件的滚动透传改动不在同一区域，`git apply` 干净。
- **sing-box v1.15.0-alpha.17**：`libcore/go.mod` 依赖整体上抬（sing v0.9.7-20261206、
  sing-tun、sing-quic、protobuf 1.36.12、x/* 等）。**版本化 libcore 补丁目录必须同步
  改名**（见下），否则 CI 的 `get_source.sh` / `test_patches.sh` 找不到目录直接失败。
- `.github/dependabot.yml`、`preview.yml`、`release.yml`（gradle/actions 4→6、
  setup-go 5→7、action-gh-release 2→3，dependabot 每月一次且关掉 gradle PR）、
  `CHANGELOG.md`、`RELEASE_NOTES.md`、`contributors/contributors.json`。
- `nb4a.properties`：VERSION_NAME 26.12.1.27、VERSION_CODE 587、SINGBOX_VERSION alpha.17
  （正式版只改 PACKAGE_NAME / VERSION_NAME，见下节风险条目）。

改编要点：
- **09**：`buildScript/lib/core/patches/v1.15.0-alpha.16/` → `v1.15.0-alpha.17/`，补丁文件
  里 8 处 `diff --git` / `+++` 路径同步改写；两个 libcore 补丁（active-outbound-runtime、
  route-outbound-group-handler）与两个回归测试对 alpha.17 **原样适用**，无需改编内容。
- 其余补丁一律未改：`strings.xml` 仍是 CRLF 且内容与 .25 完全一致，00a 照贴；
  `BalancerBean`、`ConfigBuilder`、`StatsBar`、`MainActivity`、`ConnectionsFragment`
  等上游一行未动。

**正式版身份（9 个文件，同前）**：`.github/workflows/test1-artifact-only.yml`、
`Constants.kt`、`OwnBoxWidgetProvider.kt`、`OwnBoxWidgets.kt`、`values/strings.xml`、
`values-zh-rCN/strings.xml`、`shortcuts.xml`、`DashboardManagerTest.kt`、
`nb4a.properties`。其中 nb4a 本轮为 `PACKAGE_NAME=com.ownbox.fork` /
`VERSION_NAME=26.12.1.9`（VERSION_CODE 保留上游 587，实际 code 由
`-PoverrideVersionCode=2687` 指定；PRE_VERSION_NAME 保留 26.12.1.27-preview）。
工作流里的版本期望（`-PoverrideVersionCode`、`EXPECTED_VERSION_NAME`、
`EXPECTED_VERSION_CODE`、`FINAL_APK` 名、artifact 名、summary）按惯例同步升到
26.12.1.9 / 2687。

**最终结果（2026-12-07）**：formal `4e9e342b`（链：`2b94ef63` → `f37004c1` rebase →
`3b096681` 工作流版本期望（用户推的） → `4e9e342b` nb4a 身份修正）。CI run
**47678144990** 成功（LibCore alpha.17、单元测试、APK 自检均过），artifact
`MyBox-26.12.1.9-arm64-v8a`，APK 23,446,432 字节，SHA256
`a454f21a5b7369d0c1c97e8eef9cc5402e4e74f535f266698c380c465d5d4cdb`；包名
com.ownbox.fork、应用名 MyBox、versionName 26.12.1.9、versionCode 2687、证书
a9094d2f、仅 lib/arm64-v8a/libgojni.so。**未真机测试**，待用户装上验收。

**踩坑（本轮唯一一次回炉）**：rebase 提交把上游的 `nb4a.properties` 一起带进了正式版
（PACKAGE_NAME=com.ownbox.app、VERSION_NAME=26.12.1.27）。applicationId 由
`buildSrc/src/main/kotlin/Helpers.kt:153/158` 读根目录 `nb4a.properties` 的
PACKAGE_NAME 生成，所以首轮 CI（run 47676838644）编译、签名、DEX 全过，只在最后的
身份自检被 `Unexpected package (com.ownbox.app); expected com.ownbox.fork` 拦下。
**教训：换底包时先确认提交树里 nb4a.properties 的 PACKAGE_NAME / VERSION_NAME 已是
正式版值，再 dispatch**（可先 `git diff <新底包> HEAD -- nb4a.properties` 看是否只有
package/version 两类改动）。

## 26.12.1.12（2026-12-09）：路由规则状态检测最终版（补丁 30）

正式版状态：**26.12.1.12 / 2690**，formal 分支 `0daaf0d6`（代码 `5b175078` +
工作流版本期望；包名 com.ownbox.fork、应用名 MyBox、证书 a9094d2f、arm64-only）。
该功能经 26.12.1.10–26.12.1.12 三版迭代，**26.12.1.12 为最终版**，补丁库只保留
最终形态一块补丁 30，前两版的独立补丁与过程记录已删除（用户 2026-12-09 决定）。

应用顺序：与 .27-preview 相同，末位追加 30（`… → 28 → 29 → 30`），共 32 块
（00a、00b、00c、01–11、13–30；00 是测试版身份，正式版不贴）。32 块已在全新
.27-preview 底包（`3eebbc85`）上逐块 `git apply --check` → `git apply` 全部干净
贴上，全贴后与正式版 26.12.1.12 树对比仅差 9 个正式版身份文件 +
`preview.yml` / `release.yml`（见文末“校验结果（26.12.1.12）”）。

身份文件：`nb4a.properties` → `PACKAGE_NAME=com.ownbox.fork`、
`VERSION_NAME=26.12.1.12`、`VERSION_CODE=590`（APK 实际 code 由 workflow 的
`-PoverrideVersionCode=2690` 指定）；`.github/workflows/test1-artifact-only.yml`
的版本期望（`-PoverrideVersionCode`、`EXPECTED_VERSION_NAME`、
`EXPECTED_VERSION_CODE`、`FINAL_APK`/artifact 名与 summary）同步升
26.12.1.12 / 2690。工作流文件须由用户在 GitHub 上改：本 GitHub App 没有
`workflows` 权限，代码提交只带代码与 nb4a 身份。

**最终结果（2026-12-09）**：CI run **48249773276** 成功（head `0daaf0d6`；
LibCore alpha.17、单元测试 `app:testPreviewDebugUnitTest` 含新增
RouteNodeHealthTest、签名与 APK 自检均过），artifact
`MyBox-26.12.1.12-arm64-v8a`（id 16258514450）。APK 23,478,013 字节，SHA256
`5a82d37e24d029232bbd62624d1a6d66aa8647571c535878b9fe401b2c0a98c8`
（与 CI 的 sha256sums.txt 一致）；包名 com.ownbox.fork、应用名 MyBox、
versionName 26.12.1.12、versionCode 2690、证书 CN=OwnBox Personal
（SHA256 `a9094d2fa0f54b4f35bbf9e86feb7a9a419b832894b21ef45bdcaff7838616bf`）、
仅 `lib/arm64-v8a/libgojni.so`（42,353,168 字节）。DEX/资源抽查：
`route-warning-v2`、`route_node_health_last_alerted`、`manualRouteNodeCheck`、
`bindHealthRows`、`updateHealthMenu`、`alertedSignature`、
`isRouteNodeResultCurrent` 均在；resources.arsc 里 `route_health_banner_row`、
`route_node_health_off_hint`、`route_node_notification_channel_desc` 在。
**未真机测试**，待用户装机验收（重点：告警条逐行点进编辑；⋮ 里开关 + 工具栏
闪电；切后台再回来看结果还在且不重弹；节点断掉时能收到会响的通知）。

## 00a-strings-crlf-to-lf.patch（前置，非要求）

| 文件 | + / - |
|---|---|
| app/src/main/res/values/strings.xml | +1653 / -1653 |
| app/src/main/res/values-zh-rCN/strings.xml | +1574 / -1574 |

底包两个 strings.xml 是 CRLF，test6 是 LF（port(c) 三方合并时被统一）。本补丁只做
整文件 CRLF→LF，不改任何内容，必须最先贴，否则所有 strings 内容 hunk 都贴不上。
若新底包的 strings.xml 已是 LF，本补丁 `git apply --check` 会失败——属正常，直接跳过。
v26.12.1 底包 strings.xml 仍是 CRLF，照贴（文件已按新底包重新生成）。

## 00b-versioncode-override.patch（前置，v26.12.1 新增）

1 个文件，+5 / -1。

| 文件 | 说明 |
|---|---|
| app/build.gradle.kts | `versionCode = (project.findProperty("overrideVersionCode") as String?)?.toIntOrNull() ?: requireMetadata().getProperty("VERSION_CODE").toInt() * 5` |

正式版 versionCode（如 2678）不是 5 的倍数，只能靠 `-PoverrideVersionCode=N` 指定；
这个 override 本来只存在于 formal 分支的 build.gradle.kts 里，不在任何编号补丁里，
v26.12.1 换底包时丢了，导致 CI 构建出 2800（560×5）与期望 2678 不符而失败。
本补丁把它收进补丁集，以后换底包不再丢。测试版同样可用（test6 的 2666 就是这么来的）。

## 00c-arm64-only-splits.patch（前置，v26.12.1 新增）

1 个文件，+6 / -3。

| 文件 | 说明 |
|---|---|
| buildSrc/src/main/kotlin/Helpers.kt | `splits.abi` 只含 `include("arm64-v8a")`（另 3 个 ABI 删除）+ defaultConfig 里的 arm64-only 注释（含“不要加 ndk.abiFilters”警告） |

正式版只出 arm64-v8a 单包；上游默认 4 个 ABI 全出，多出的包会让工作流的 ABI 校验
（`APK ABI is not arm64-v8a`）失败。同 00b 一样，这个配置本来只存在于 formal 分支，
不在编号补丁里，换底包时丢了，本补丁把它收进补丁集。

## 00-test-identity.patch（测试版身份）

12 个文件，+304 / -41。

| 文件 | 说明 |
|---|---|
| .github/workflows/test1-artifact-only.yml（新增） | Test1 Artifact Only 工作流，只出 artifact |
| app/build.gradle.kts | arm64-only 等构建配置 |
| app/src/main/java/io/nekohasekai/sagernet/Constants.kt | 包名/应用名常量 |
| app/src/main/java/io/nekohasekai/sagernet/widget/OwnBoxWidgetProvider.kt | 小部件包名 |
| app/src/main/java/io/nekohasekai/sagernet/widget/OwnBoxWidgets.kt | 小部件包名 |
| app/src/main/res/xml/shortcuts.xml | 快捷方式 targetPackage |
| app/src/test/java/io/nekohasekai/sagernet/ui/dashboard/DashboardManagerTest.kt | com.ownbox.app→com.ownbox.test1 单行 |
| buildSrc/src/main/kotlin/Helpers.kt | 版本号等 |
| libcore/build.sh | 构建脚本 |
| nb4a.properties | PACKAGE_NAME / VERSION_NAME / VERSION_CODE |
| app/src/main/res/values/strings.xml（+12 / -12） | app_name/app_name_long、widget 名等 OwnBox→MyBoxTest；另含 lan_sharing / notification_permission_rationale 文案内的 OwnBox→MyBoxTest 改名（确属身份改名，非合并噪音） |
| app/src/main/res/values-zh-rCN/strings.xml（+10 / -10） | 同上（另含 ignore_battery_optimizations_summary） |

注意：本补丁是**测试版身份**（包名 com.ownbox.test1、应用名 MyBoxTest）。
正式版不要直接贴它——正式版身份（包名 com.ownbox.fork、应用名 MyBox、版本
26.11.24/2667）按 formal-26.11.24 的做法单独改，见《换底包操作手册》。

## 01-theme.patch（要求 1：主题/颜色/图标/开关/文字亮度同 .85）

42 个文件，+295 / -378。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/ui/MainActivity.kt | 抽屉恢复、顶部栏/抽屉图标、refreshNavMenu 去 connectionsMonitor 参数 |
| app/src/main/java/io/nekohasekai/sagernet/ui/ConfigurationFragment.kt | 主题相关 |
| app/src/main/java/io/nekohasekai/sagernet/ui/settings/AdvancedSettingsFragment.kt | 删 1 行 |
| app/src/main/res/values/themes.xml | 主题色值 |
| app/src/main/res/layout/layout_main.xml | 抽屉标题 OwnBox→MyBox（bef5f812 主题提交，非 00） |
| app/src/main/res/menu/main_drawer_menu.xml | nav_connections 取消隐藏 + 换图标（另见 02：同一 hunk 内 nav_diagnostics 的 4 行删除归 02，见“拆分说明”） |
| app/src/main/res/menu/add_profile_menu.xml | 菜单图标 |
| app/src/main/res/drawable/ic_connection_close.xml（新增） | 连接页关闭图标（被 connections.xml 菜单引用） |
| app/src/main/res/drawable/ic_platform_*.xml（新增 10 个） | chatgpt / claude / disney / gemini / netflix / prime / spotify / tiktok / wikipedia / youtube 平台图标（矢量版） |
| app/src/main/res/drawable-nodpi/ic_platform_*.png（删除 10 个） | 同名 PNG 旧图标删除（被上面 10 个矢量图标取代） |
| app/src/main/res/drawable/baseline_construction_24.xml 等 13 个 xml | 图标矢量微调（另见清单：实际 14 个改 xml，含 baseline_construction_24.xml） |

## 02-telegram-sidebar.patch（要求 2：删侧边栏 Telegram 开关，保留关于页链接）

2 个文件，+3 / -12。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/ui/MainActivity.kt | 删 nav_telegram 相关 5 行 |
| app/src/main/res/menu/main_drawer_menu.xml | 删 misc 组 nav_diagnostics 4 行（hunk 0 拆分，见“拆分说明”）+ diagnostics 移到 about 组（hunk 1，+3 / -3） |

## 03-strategy-group.patch（要求 3：策略组只留 .85 的 5 项策略下拉）

25 个文件，+3276 / -49。最大的一块。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/fmt/ConfigBuilder.kt | 5 策略映射（leastPing→urltest，其余→loadbalance）、v11 序列化 |
| app/src/main/java/io/nekohasekai/sagernet/fmt/internal/BalancerBean.java | legacy/sticky/front-landing 字段（hunk 0 打包，见“混合 hunk”） |
| app/src/main/java/io/nekohasekai/sagernet/fmt/internal/BalancerMemberResolver.kt | 成员解析 |
| app/src/main/java/io/nekohasekai/sagernet/ui/profile/BalancerSettingsActivity.kt | 策略组页重写（“选择方式”行移除等） |
| app/src/main/res/values/arrays.xml | 策略下拉 5 项 |
| app/src/main/res/xml/balancer_preferences.xml | 策略组偏好 |
| app/src/main/java/io/nekohasekai/sagernet/database/DataStore.kt | 策略组相关存储 |
| libcore/protocol/loadbalance/outbound.go | loadbalance 实现 |
| libcore/protocol/urltest/outbound.go | urltest 实现 |
| libcore/protocol/autoselect/outbound.go、options.go | autoselect（仅作策略组底层） |
| libcore/protocol/appsticky/store.go（新增）及 store_test.go | sticky 存储（libcore 侧） |
| buildScript/lib/core/get_source.sh | 取源码脚本 |
| buildScript/lib/core/test_patches.sh（新增） | 补丁测试脚本 |
| app/src/test/.../BalancerBeanMigrationTest.kt、BalancerMemberResolverTest.kt、ConfigBuilderAutoSelectTest.kt、ConfigBuilderLoadBalanceTest.kt | 测试 |
| libcore/protocol/loadbalance/*_test.go、autoselect/sticky_by_app_test.go、urltest 相关 | libcore 测试 |
| app/src/main/res/values/strings.xml、values-zh-rCN/strings.xml | group_is_url_test/sum、group_is_load_balance/sum、route_invalid_outbound_warning、route_probe_failed_no_fallback、connection_test_url_single、connection_test_tcp_ping_single（各 +8） |

## 04-strategy-retained.patch（要求 4：保留其他可用策略组功能）

3 个文件，+14 / -1。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/ui/profile/BalancerSettingsActivity.kt | 混搭预览、指定节点、国家筛选、测速项等保留项 |
| app/src/main/res/values/strings.xml、values-zh-rCN/strings.xml | balancer_preview_summary_mixed_extra、balancer_tolerance_unit（各 +2） |

## 05-balance-switch.patch（要求 5：“在最佳配置之间分配流量”开关）

1 个文件，+13 / -3。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/ui/profile/BalancerSettingsActivity.kt | 有策略时隐藏、无策略时保留 |

## 06-dead-features.patch（要求 6：死功能修复 N1–N5 + F1/F2）

6 个文件，+299 / -8。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/ui/profile/BalancerSettingsActivity.kt | N1–N5 修复 |
| app/src/main/java/io/nekohasekai/sagernet/fmt/ConfigBuilder.kt | N4 门控按 .85 放开：非 GROUP 类型忽略 front/landing 开关，仅 TYPE_GROUP 生效等 |
| app/src/main/java/io/nekohasekai/sagernet/ui/MainActivity.kt | F1：插件缺失对话框补回取消按钮 |
| app/src/main/java/io/nekohasekai/sagernet/ui/ConnectionChainFormatter.kt（新增） | chainList() 定义（F2 的链显示函数；文件主体是 test5 的，port(a) 原版只有 format()） |
| app/src/test/java/io/nekohasekai/sagernet/ui/ConnectionChainFormatterTest.kt（新增） | chainList 测试（含 test5 新增的一节，另 3 节 port(a) format() 测试随文件走） |
| app/src/test/java/io/nekohasekai/sagernet/fmt/ConfigBuilderAutoSelectTest.kt | 配套测试 |

注意：`ConnectionChainFormatter.kt` 归 06（定义 chainList），而调用它的两个位置
（ConnectionsFragment 里 libcore 路径与 Clash 路径的两处调用）归 09。06 先于 09
应用，顺序自洽。

## 07-settings-title.patch（要求 7：策略组页标题“自动选择”→“策略组设置”）

1 个文件，+8 / -1。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/ui/profile/BalancerSettingsActivity.kt | 标题改名 |

## 08-sticky-switches.patch（要求 8：两个粘性开关移到“配置”下、“高级”上）

3 个文件，+28 / -0。

| 文件 | 说明 |
|---|---|
| app/src/main/res/xml/balancer_preferences.xml | 两个开关位置（order 9500/9501） |
| app/src/main/res/values/strings.xml、values-zh-rCN/strings.xml | balancer_sticky_by_app/sum、balancer_persist_sticky_by_app/sum（各 +4，含 test5 两次中文文案改写：“节点”→“代理”） |

## 09-connection-chain.patch（要求 9：分连接行显示完整代理链）

11 个文件，+563 / -55。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/ui/ConnectionAddressFormatter.kt（新增） | 地址格式化 |
| app/src/main/java/io/nekohasekai/sagernet/ui/ConnectionsFragment.kt | 链显示调用点（libcore 路径与 Clash 路径两个调用点，归一处） |
| app/src/main/res/menu/connections.xml（新增） | 连接页菜单（刷新 + 全部关闭） |
| app/src/test/java/io/nekohasekai/sagernet/ui/ConnectionAddressFormatterTest.kt（新增） | 测试 |
| libcore/box.go | ActiveOutbound 字段（链显示的 libcore 侧） |
| buildScript/lib/core/patches/v1.15.0-alpha.17/active-outbound-runtime.patch 等 4 个（新增） | libcore 补丁：active-outbound、clashapi connections 测试、route outbound group handler、resolve_outbound 测试（目录名随 SINGBOX_VERSION：.24 底包是 alpha.13，v26.12.1 是 alpha.15，.25-preview 是 alpha.16，.27-preview 是 **alpha.17**；换底包升 sing-box 时只改目录名，两个补丁内容对 alpha.15→alpha.17 一直原样适用） |
| app/src/main/res/values/strings.xml、values-zh-rCN/strings.xml | connections_* 通用键整块（各 +35，见“混合说明”） |

## 10-connection-icons-layout.patch（要求 10：应用图标准确、行距拉开、无截断）

4 个文件，+320 / -111。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/ui/ConnectionPackageResolver.kt（新增） | 按 UID/进程提示解析应用包名（解决共享 UID 兄弟应用图标错位） |
| app/src/main/java/io/nekohasekai/sagernet/ui/ConnectionsFragment.kt | resolveAppDisplay 重写、ViewHolder 字段 + bind 重写 |
| app/src/main/res/layout/item_connection.xml | 行布局重写（拉开间距、包名行、conn_time 上下文） |
| app/src/test/java/io/nekohasekai/sagernet/ui/ConnectionPackageResolverTest.kt（新增） | 测试 |

## 11-connection-traffic.patch（要求 11：上传/下载流量，速率 + 累计，▲▼ 三角）

1 个文件，+36 / -0。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/ui/ConnectionsFragment.kt | 仅 formatShortSize + buildTrafficText（CF hunk 1 的 traffic 部分，拆分成功） |

**11 的其余部分随其他补丁走（拆分限制，见“不能干净拆分的项”）：**
- `item_connection.xml` 的 conn_traffic 行 → 在 10 的 hunk 2 里；
- `ConnectionsFragment` 的 `traffic.text = buildTrafficText` 调用、ViewHolder 的 traffic 字段 → 在 10 的 hunk 9（bind 重写）里；
- 字符串 `connections_item_traffic`、`connections_detail_traffic`、`connections_status_active` → 在 09 的 strings hunk 16 里。

## 12-connection-time（要求 12：连接时间，同 .24）

**无补丁。** 底包 .24 本就含 `conn_time`（layout 第 72 行、ConnectionsFragment bind
行）；test3 删了它，test6 又加回来，底包→test6 净 diff 为 0。`conn_time` 只作为上下文
出现在 ConnectionsFragment hunk 9 与 item_connection.xml hunk 1 里。换底包时无需任何
操作（新底包若自带 conn_time，直接保留；若上游删了它，再按 test6 的恢复方式补回）。

## 13-ipv6.patch（要求 13：IPv6 节点可测速、可用，同 .85）

5 个文件，+350 / -13。

26.12.1.4 紧急修复折进本补丁：`DirectIpv6DnsPolicy` 克隆 dns-direct 规则生成 AAAA
`action="reject"` 规则时曾发射 `disable_cache=true`。该字段只属于 DNS route/server
动作，不属于 reject（reject 只有 method/no_drop）；sing-box alpha.15 对未知字段宽容，
alpha.16 改为严格解码（UnmarshalContextDisallowUnknownFields）后直接报
`decode config: dns.rules[5].disable_cache: json: unknown field "disable_cache"`，
26.12.1.3 真机启动失败。修复为显式清掉克隆可能继承的 `server` / `disable_cache` /
`rewrite_ttl` / `rcode`，AAAA reject 语义不变；单测让源 direct 规则带
`disable_cache=true` / `rewrite_ttl=60` / `rcode=NOERROR`，断言 reject 对象与序列化
map 均不含这些字段，且源 route 规则的 `disable_cache` 仍保留。上游 ConfigBuilder
3 处无 action 的隐含 route/server DNS 规则带 `disable_cache` 是合法的，未动。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/fmt/ConfigBuilder.kt | IPv6 相关 |
| app/src/main/java/io/nekohasekai/sagernet/fmt/DirectIpv6DnsPolicy.kt（新增） | 直连 IPv6 DNS 策略 |
| app/src/test/java/io/nekohasekai/sagernet/fmt/DirectIpv6DnsPolicyTest.kt（新增） | 测试 |
| libcore/protocol/urltest/probe.go、probe_test.go | IPv6 探测 |

## 14-smart-routing.patch（要求 14：分应用智能分流，同 .85）

11 个文件，+439 / -57。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/route/PerAppRoutePolicy.kt（新增） | 分应用路由策略 |
| app/src/main/java/io/nekohasekai/sagernet/route/SmartRouteRules.kt | 智能分流规则 |
| app/src/main/java/io/nekohasekai/sagernet/bg/VpnService.kt | VPN 服务侧 |
| app/src/main/java/io/nekohasekai/sagernet/ui/AppManagerActivity.kt | 应用管理页 |
| app/src/main/java/io/nekohasekai/sagernet/database/DataStore.kt | 存储 |
| app/src/main/java/io/nekohasekai/sagernet/Constants.kt | 常量 |
| app/src/main/res/layout/layout_apps.xml、layout_apps_item.xml | 布局 |
| app/src/test/java/io/nekohasekai/sagernet/route/PerAppRoutePolicyTest.kt（新增） | 测试 |
| app/src/main/res/values/strings.xml、values-zh-rCN/strings.xml | smart_app_route_policy_* 10 键、24 键移位块（见下）、rr_apps_modes（Root TUN 措辞，归属未完全确定，见下） |

## 15-learn-from-connections（要求 15：从连接中学习移植）

**已搁置，无补丁。** 用户 2026-11-27 明确“5先不做”。
唯一相关改动是 test5 把策略组页的“从连接中学习”开关隐藏（`balancer_preferences.xml`
1 行 `app:isPreferenceVisible="false"`），该行被有意排除在补丁集之外（见“残留”），
不随任何补丁贴上——开关在 test6 里是隐藏且无功能的，.85 本来就没有这功能。

## 15-play-routing-fixes.patch（正式版修复 26.11.24.1：Play 路由三项，按 .85）

6 个文件，+23 / -183。来源：正式分支 `f80efbd2`（父提交 `ce11233b` 的身份改动已排除；
`nb4a.properties` 版本名与工作流期望值不进补丁，正式版按 formal 分支的做法单独改）。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/fmt/ConfigBuilder.kt（+0 / -25） | 删内置 Play 路由规则整块（“8. Google Play 防误杀专线保护”，含 firstUserDirectIdx）；常量与 DNS 专线规则（:2461，dns-remote）保留 |
| app/src/main/java/io/nekohasekai/sagernet/database/ProfileManager.kt（+1 / -138） | getRules() 整段（首次创建播种 + auto-enrich）→ 一行 allRules()，回 .85 语义；删了就是删了，不再恢复 |
| app/src/main/java/io/nekohasekai/sagernet/database/DataStore.kt（+0 / -2） | 删 rulesFirstCreate 字段（随 getRules 整段删除而无用） |
| app/src/main/java/io/nekohasekai/sagernet/ui/RouteFragment.kt（+0 / -1） | “重置路由”不再写 rulesFirstCreate = false |
| app/src/main/res/menu/add_profile_menu.xml（+0 / -1） | “多选”删图标（solar_checklist_minimalistic_linear），与下方文字对齐；**v26.12.1 底包上游已修**——上游在纯文字菜单重构里自己删了这行，本补丁不再含此 hunk |
| app/src/test/java/io/nekohasekai/sagernet/fmt/ConfigBuilderRouteIssuesTest.kt（+22 / -16） | 两个测试改名并按 .85 行为改断言（Play 路由规则不存在、DNS 规则仍在、下载管理器不注入） |

注意：ProfileManager 的 auto-enrich 块里还含下载管理器路由剥离（B-list 第 5 项的
5(a)），随整段删除自动消失；16 的第 5 项只需删 VpnService 一处。

## 16-blist-routing-fixes.patch（正式版修复 26.11.24.2：B-list 六项，按 .85）

15 个文件，+69 / -128。来源：正式分支 `be8b784c`（父提交 `f80efbd2`；
`nb4a.properties` 版本名不进补丁）。**必须在 15 之后贴**（DataStore /
ConfigBuilder / ConfigBuilderRouteIssuesTest 三处与 15 同文件、顺序衔接）。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/fmt/ConfigBuilder.kt（+14 / -43） | ① QUIC 规则块删除；② AdGuard 域名/IP 各删 1 行（DNS 隔离规则本身保留）；③ reject 提前桶删除（声明 + 分流 + 插入，add 改回 route.rules）；④ Telegram 三变体自动补全删 8 行；⑤ Play DNS 专线改 append（保留 27 后缀单条规则）；⑥ 补 .85 规则 7（port 53 / protocol dns → 主代理） |
| app/src/main/java/io/nekohasekai/sagernet/database/DataStore.kt（+0 / -1） | 删 blockQuic 字段 |
| app/src/main/java/io/nekohasekai/sagernet/Constants.kt（+0 / -1） | 删 BLOCK_QUIC 常量（注意：同文件的 broadcast 动作 test1→fork 是正式版身份，不在本补丁里） |
| app/src/main/res/xml/settings_core.xml（+0 / -7） | 删“拦截 QUIC”开关 |
| app/src/main/java/io/nekohasekai/sagernet/ui/settings/CoreSettingsFragment.kt（+0 / -1） | 删开关监听行 |
| app/src/main/java/io/nekohasekai/sagernet/utils/BackupCodec.kt（+0 / -1） | 删备份映射行 |
| app/src/main/res/values/strings.xml、values-zh-rCN/strings.xml（各 +0 / -2） | 删 block_quic / block_quic_summary；孤儿文案 route_opt_block_quic 按 .85 留着不动（同文件的 MyBoxTest→MyBox 是正式版身份，不在本补丁里） |
| app/src/main/java/io/nekohasekai/sagernet/bg/VpnService.kt（+0 / -11） | 删 TUN 白名单自动追加块（vending 勾选时追加 downloads/gsf/gms） |
| app/src/main/java/io/nekohasekai/sagernet/route/SmartRouteRules.kt（+0 / -9） | SYSTEM_EXCLUDED_PACKAGES 缩减为 .85 的 11 项（去掉 downloads 等 9 项） |
| app/src/main/java/io/nekohasekai/sagernet/ui/DocsCatalog.kt（+13 / -15） | 两处过时文案同步改：QUIC 推荐删除、Play 下载联动改为手动勾选 |
| app/src/test/java/io/nekohasekai/sagernet/fmt/ConfigBuilderRouteIssuesTest.kt（+23 / -17）、GoogleRouteRuleTest.kt（+5 / -4）、SmartRouteRulesTest.kt（+13 / -10）、BackupCompatibilityTest.kt（+1 / -4） | 测试按 .85 行为改 |

## 17-subscription-no-change-dialog.patch（正式版修复 26.11.24.3：订阅更新无变化不弹居中对话框，按 .85）

2 个文件，+19 / -21。来源：正式分支 `a55ab43e`（父提交 `aef46cbb`；
`nb4a.properties` 版本名与工作流期望值不进补丁，正式版按 formal 分支的做法单独改）。
**必须在 16 之后贴**（15、16 未碰这两个文件，顺序上只需在 16 之后）。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/group/GroupInterfaceAdapter.kt（+9 / -13） | `onUpdateSuccess()` 里弹居中对话框的 `onMainDispatcher { … MaterialAlertDialogBuilder … }` 一段用 `if (hasDiff)` 包起来，无变化时不弹对话框；对话框消息简化为 `status.trim()`（无变化时回退到 `group_no_difference` 的 `dialogMessage` 分支随之删除）。其余不动：`if (!byUser) return`、两个 snackbar 分支、500ms 延迟、isFinishing/isDestroyed 保护 |
| app/src/test/java/io/nekohasekai/sagernet/group/SubscriptionUpdateDialogContractTest.kt（+10 / -8） | 旧行为测试按新行为改断言：`testUserManualUpdateTriggersDialogEvenWithoutChanges` → `testUserManualUpdateWithoutChangesShowsNoDialog`（无变化只弹 snackbar、不弹对话框）；mock 的对话框守卫与正式版 `hasDiff` 同义（`changed > 0 \|\| duplicate.isNotEmpty() \|\| retained.isNotEmpty()`） |

等价性说明：正式版 `hasDiff`（`changed > 0 || status.isNotBlank() || duplicate.isNotEmpty() || retained.isNotEmpty()`）
与 .85 无变化条件（`changed == 0 && duplicate.isEmpty() && retained.isEmpty()`）的否定等价
（RawUpdater 里 `changed` 只在新增/更新/删除时递增），所以直接用现成的 `hasDiff` 作守卫即可。
.85 的同一函数无变化时只弹 snackbar（`group_no_difference`）、有变化时先弹 snackbar
（`group_updated`）1000ms 后再弹对话框；正式版保留自己的 500ms 延迟与 isFinishing/isDestroyed
保护，只改“无变化不弹对话框”这一点。

## 18-backup-window-insets.patch（正式版修复 26.11.24.4：工具页底部按钮被导航栏遮挡，按 .85）

1 个文件，+3 / -0。来源：正式分支 `f16c40ab`（父提交 `a55ab43e`；
`nb4a.properties` 版本名与工作流期望值不进补丁，正式版按 formal 分支的做法单独改）。
**必须在 17 之后贴**（15、16、17 未碰这个文件，顺序上只需在 17 之后）。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/ui/BackupFragment.kt（+3 / -0） | 恢复 .85 的 3 行：`import androidx.core.view.ViewCompat`、`import io.nekohasekai.sagernet.widget.ListListener`，以及 `onViewCreated` 里 `LayoutBackupBinding.bind(view)` 之后加 `ViewCompat.setOnApplyWindowInsetsListener(binding.root, ListListener)` |

根因：移植时漏带了 .85 的这 3 行（`git log -S ListListener` 证实 test1 历史中从未出现过）。
`ThemedActivity.kt:71` 全应用 edge-to-edge（`setDecorFitsSystemWindows(window, false)`），
`ListListener`（`widget/WindowInsetsListeners.kt:8-12`）把视图底部 padding 设为实时导航栏高度；
`BackupFragment` 的根视图是 `layout_backup.xml` 的 `ScrollView`，对它设 bottom padding 会扩大
滚动范围，让最后一个按钮（`restore_from_webdav`）滚到导航栏上方。布局改动无法在无真机环境里
看效果，需用户安装后真机确认。

注意：`CustomIconFragment` 在 .85 里同样没修（同病），见 19 号补丁；
网络 tab 有写死的 80dp paddingBottom，动它反而会坏事，同样不动。

---

## 19-custom-icon-window-insets.patch（正式版修复 26.11.24.5：自定义图标页底部按钮被导航栏遮挡，照搬备份页做法）

1 个文件，+3 / -0。来源：正式分支 `bd6103c4`（父提交 `f16c40ab`；
`nb4a.properties` 版本名与工作流期望值不进补丁，正式版按 formal 分支的做法单独改）。
**必须在 18 之后贴**（15、16、17、18 未碰这个文件，顺序上只需在 18 之后）。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/ui/CustomIconFragment.kt（+3 / -0） | 照搬备份页（18 号补丁）的做法：`import androidx.core.view.ViewCompat`、`import io.nekohasekai.sagernet.widget.ListListener`，以及 `onViewCreated` 里 `LayoutCustomIconBinding.bind(view)` 之后加 `ViewCompat.setOnApplyWindowInsetsListener(binding.root, ListListener)` |

根因：.85 的 `CustomIconFragment.kt` 与正式版逐字相同，.85 里就没有 insets 处理，
不是移植漏带；修法是照搬备份页的 3 行。`ThemedActivity.kt:71` 全应用 edge-to-edge
（`setDecorFitsSystemWindows(window, false)`），`ListListener`
（`widget/WindowInsetsListeners.kt:8-12`）把视图底部 padding 设为实时导航栏高度；
`CustomIconFragment` 的根视图是 `layout_custom_icon.xml` 的 `ScrollView`，对它设
bottom padding 会扩大滚动范围，让最后一个按钮（`btn_apply_pack`“应用此图标包”）
滚到导航栏上方。布局改动无法在无真机环境里看效果，需用户安装后真机确认。
网络 tab 有写死的 80dp paddingBottom，同样不动。

---

## 20-strategy-group-save-restart.patch（正式版新增 26.12.1：编辑策略组保存后重启代理）

1 个文件，+12 / -1。来源：正式版 26.12.1（要求 16，见 REQUIREMENTS-26.12.1.md）。
**必须在 19 之后贴**（15、16、17、18、19 未碰这个文件，顺序上只需在 19 之后）。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/ui/profile/ProfileSettingsActivity.kt（+12 / -1） | `saveAndExit()` 里保存成功后：若被改的组是当前选中组、且代理正在运行（`DataStore.serviceState.canStop`），调 `SagerNet.reloadService()` 重启一次，让新配置立即生效；代理没运行时不启动，改的不是当前组时不碰服务 |

根因：该行为三版都没有——.85、v26.12.1、26.11.24.6 保存当前在用的策略组后都只
`SagerNet.stopService()`（停了、需手动再开），不是缺陷，是缺的功能。`reloadService()`
是“配置改了、立即生效”的既定做法（GroupSettingsActivity、RouteFragment、
RouteSettingsActivity 都这么用）；运行中时它是停后启、读新配置，等于一次完整重启，
未运行时广播是 no-op。不要用“先停再启”两次广播（RELOAD 可能先重启、CLOSE 再停掉，
竞态下会留停着），也不要全局把 `stopService()` 换成 `restartService()`（会连普通节点
编辑也改行为，超出范围）。真机验收：改当前在用的组并保存 → 代理重启一次；
改没在用的组 → 不受影响；代理没运行时改组 → 仍是停的。

---

## 21-subscription-card-restore.patch（正式版修复 26.12.1.1：订阅卡片恢复到 .85）

2 个文件。来源：正式版 26.11.24.6 的提交 `8d015032`（当时只提交到 formal 分支，
没写成补丁文件，26.12.1 换底包时丢了；2026-12-02 由用户指出后补成补丁 21）。
**必须在 20 之后贴**（与 15、16、17、18、19、20 均不碰同一文件，顺序上只需在 20 之后）。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/ui/GroupFragment.kt | 删 `renderSubscriptionInfo`、`formatRelativeTime` 及 `groupTrafficProgress` 相关绑定/引用（`SimpleDateFormat`、`Color` 两个 import 也随之删），恢复 .85 式卡片绑定 |
| app/src/main/res/layout/layout_group_item.xml | 删流量进度条等新版卡片元素，恢复 .85 式布局 |

适配情况（v26.12.1 底包）：.6 的两文件 diff 原样打上，`git apply --check` 与实际
应用都是 exit 0，无 rejects，不用适配。layout_group_item.xml 上游 .24→.12.1 一行
没动，逐字重贴；GroupFragment.kt 上游只动了 4 处（两个 import、SmoothMotion 上拉、
删除组重构、弹窗菜单加 gravity），没有一处在卡片渲染区，没有新增卡片逻辑会被误删。
恢复的 .85 代码的依赖在 .12.1 里全有（Util.timeStamp2Text、7 个 R.string、
LinearLayout、app ktx import、Formatter/GroupType/java.util.*）；没有别的文件引用
groupTrafficProgress / group_traffic_progress。

已知后果（和 .6 本身一样，不是新问题）：`DataStore.compactGroupCards` 在 bind 里的
唯一使用被删掉，只剩 onResume 里的变化追踪——“紧凑卡片”开关对卡片渲染不再起作用，
无编译问题。真机验收：订阅卡片显示与 .85 一致（无流量进度条、无“到期时间”新样式）。

教训：**直接提交到 formal 分支的修复，必须立刻写成补丁文件**——.6 的修复只在
formal 提交里、没进补丁集，换底包时就被静默丢掉，26.12.1 成品出厂就不带它。
00b、00c 是同一个教训的前例（构建配置 formal-only，换底包时丢过）。

---

## 22-revert-bottom-bar-styles.patch（正式版撤销 26.12.1.2：底部控制栏三种样式，按用户 2026-12-06 要求）

10 个文件，+6 / -44。来源：正式版 26.12.1.2（要求 18，见 REQUIREMENTS-26.12.1.md）。
**必须在 21 之后贴**（与 01 同碰 MainActivity，顺序上在 21 之后即可）。

上游 v26.12.1 新增底部控制栏三种样式（默认 0 悬浮一体·右侧开关，2 才是经典凹槽），
用户要求撤销。做法 B1（用户 2026-12-06 选定）：删设置 + 强制经典，不完全删代码——
可见结果与完全删除一致，补丁小、换底包好跟；现代容器布局与悬浮分支代码保留不删，
永远不显示。

| 文件 | 说明 |
|---|---|
| app/src/main/res/xml/settings_appearance.xml | 删 `bottomBarStyle` 列表偏好整块 |
| app/src/main/java/io/nekohasekai/sagernet/Constants.kt | 删 `BOTTOM_BAR_STYLE` 键 |
| app/src/main/java/io/nekohasekai/sagernet/database/DataStore.kt | 删 `bottomBarStyle` 字段 |
| app/src/main/java/io/nekohasekai/sagernet/ui/MainActivity.kt | `applyBottomBarLayoutStyle` 样式写死 2；`syncFabPositionForBottomBar` 默认参数 2；删 `Key.BOTTOM_BAR_STYLE` 监听分支（经典分支本就是上游维护着的 .24 路径：FAB 锚点/尺寸/阴影恢复 .24 样子） |
| app/src/main/java/io/nekohasekai/sagernet/widget/StatsBar.kt | `bottomBarStyle` 字段初值写死 2；init 里 `applyStyleMode(2)`（原读 DataStore）；`applyStyleMode` 与现代容器分支保留 |
| app/src/main/res/values/strings.xml、values-zh-rCN、values-zh-rHK、values-zh-rTW | 各删 bottom_bar_style / _right / _center / _classic 4 条（zh-rTW 是 CRLF，补丁生成须 `--binary`） |
| app/src/main/res/values/arrays.xml | 删 bottom_bar_style_entries / bottom_bar_style_values 两数组 |

真机验收：底部控制栏是经典凹槽样式；外观设置里没有“底部控制栏样式”项；
显示底部栏、底部栏缩放、触感反馈等旧设置不受影响。

---

## 23-revert-motion-intensity.patch（正式版撤销 26.12.1.2：动效强度调节，按用户 2026-12-06 要求）

12 个文件，+11 / -310。来源：正式版 26.12.1.2（要求 19，见 REQUIREMENTS-26.12.1.md）。
**必须在 22 之后贴**（与 22 同碰 settings_appearance / Constants / DataStore / strings /
arrays，顺序衔接）。

上游 v26.12.1 新增整个 `ui/motion/` 动效引擎（SmoothMotion、SmoothMenuPopup、
MotionIntensityDialog、TouchOriginTracker），5 档强度（0 关闭、3 标准 Q 弹为默认），
接进 ui/motion 之外 13 个文件 49 处调用。用户要求撤销。做法 M3（用户 2026-12-06
选定）：删设置 + 档位写死 0 + 修两处 0 档回退，不完全删引擎——引擎代码保留，
所有弹簧动效走 `isEnabled()` 门控，恒为关闭。

| 文件 | 说明 |
|---|---|
| app/src/main/res/xml/settings_appearance.xml | 删 `motionEffectLevel` 偏好整块 |
| app/src/main/java/io/nekohasekai/sagernet/ui/AppearanceSettingsFragment.kt | 删动效偏好接线（onCreatePreferences 一段 + onResume 摘要两行 + MotionIntensityDialog import）；应用图标库代码块（同文件 69–77 行）不动 |
| app/src/main/java/io/nekohasekai/sagernet/ui/motion/MotionIntensityDialog.kt（删除） | 档位选择对话框整文件删（唯一引用方是上面那段接线） |
| app/src/main/java/io/nekohasekai/sagernet/Constants.kt | 删 `MOTION_EFFECT_LEVEL` 键 |
| app/src/main/java/io/nekohasekai/sagernet/database/DataStore.kt | 删 `motionEffectLevel` 字段 |
| app/src/main/java/io/nekohasekai/sagernet/ui/motion/SmoothMotion.kt | `level()` 写死 0（删 DataStore 读取与 areAnimatorsEnabled 判断，ValueAnimator/Build 两个 import 随之删）；`AlertDialog.showSmooth` 与 `BottomSheetDialog.showSmooth` 的 0 档分支不再 `setWindowAnimations(0)`，保留系统默认窗口动画（同 .24；原 0 档会把对话框动画整个关掉，比 .24 还静） |
| app/src/main/java/moe/matsuri/nb4a/ui/SimpleMenuPreference.kt | `onClick` 加 `SmoothMotion.isEnabled()` 门控：0 档走 `super.onClick()` 标准下拉（.24 本就没有 onClick 重写，即原样）；原实现无门控，0 档仍是新样式单选弹窗 |
| app/src/main/res/values/strings.xml、values-zh-rCN、values-zh-rHK、values-zh-rTW | 各删 motion_effect_level / motion_picker_hint / motion_turn_off_btn / motion_level_0–5 / motion_step_1–5 共 14 条（zh-rTW 是 CRLF，补丁生成须 `--binary`） |
| app/src/main/res/values/arrays.xml | 删 motion_intensity_levels / motion_intensity_short_labels 两数组 |

注意：上游以后改 SmoothMotion 时，0 档回退那两处要重新对。真机验收：外观设置里
没有“灵动过渡动效”项；无弹簧动效（对话框/菜单/转场/按压均为标准样式）；
对话框弹出有系统默认动画；单选偏好是标准下拉。

---

## 24-hide-learn-switch.patch（正式版修复 26.12.1.3：恢复隐藏「从连接中学习」死开关）

1 个文件，+8 / -0。来源：正式版 26.12.1.3（要求 21，见 REQUIREMENTS-26.12.1.25.md；
用户 2026-12-06 批准）。

「从连接中学习」只对没选 .85 策略的 auto-select 组生效，5 项策略下拉下够不着，
移植继续搁置（要求 15）；test5 起把死开关隐藏。但隐藏行
（`app:isPreferenceVisible="false"`）在 v26.12.1 rebase 时丢失——它当时有意排除在
补丁集外（见“残留”旧记录），26.12.1.2 里死开关实际可见。本补丁把隐藏行收进
补丁集，杜绝再丢；功能本身不移植、不改行为。

| 文件 | 说明 |
|---|---|
| app/src/main/res/xml/balancer_preferences.xml | `balancerLearnFromConnections` 开关加 `app:isPreferenceVisible="false"` + 注释说明来历 |

真机验收：策略组设置里没有「从连接中学习」开关；其余开关不受影响。

---

## 25-fab-classic-compensation.patch（正式版修复 26.12.1.5：经典底栏隐藏时飞机按钮完整常驻）

2 个文件，+12 / -6。来源：用户 2026-12-06 真机反馈关闭代理后底栏缩回半圆，
要求改回 .85。

.12.1 起 FAB 被包进锚定 StatsBar 顶部的 `fab_container`，容器没有 .85 FAB 的
Behavior 补偿；非 Connected 或滚动隐藏底栏时，容器随底栏 `translationY` 下沉，
只剩上半圆。补丁 22 强制经典样式后尤其明显。本补丁在经典样式分支给容器做
反向补偿 `fabContainer.translationY = -stats.translationY`，并让 StatsBar
`onLayout` 无条件通知 `onVisualBoundsChanged`，避免 bounds 未变但 translationY
被修正时漏同步。底栏显隐与滚动逻辑本身不动，恢复 .85 的完整飞机按钮常驻、
直接点启动。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/ui/MainActivity.kt | 经典样式下 FAB 容器反向补偿 `-stats.translationY` |
| app/src/main/java/io/nekohasekai/sagernet/widget/StatsBar.kt | `onLayout` 无条件通知视觉边界变化，保证补偿同步 |

真机验收：关闭代理后飞机按钮完整常驻并可直接启动；连接后底栏正常显示；
滚动显隐与 .85 一致。

---

## 26-drawer-connections-order.patch（正式版调整 26.12.1.5：侧边栏「分流连接」紧贴自定义路由下方）

2 个文件，+7 / -5。来源：用户 2026-12-06 要求把侧边栏「分流连接」放到
「自定义路由」下面。

改前顺序为配置→分组→代理模式卡片（智能/全局、应用代理、自定义路由）→
Sing-box 仪表盘（仅 Clash API 开启时可见）→分流连接→流量图表→工具→日志→
诊断→文档。本补丁只在 `main_drawer_menu.xml` 把 `nav_connections` 移到
`nav_dashboard` 之前，保证仪表盘无论显示与否，分流连接都紧贴代理模式卡片
（自定义路由）下方；同步 `DrawerMenuOrderContractTest` 顺序断言。入口显隐、
点击行为和高级设置里的「启用分流连接」开关均不动。

| 文件 | 说明 |
|---|---|
| app/src/main/res/menu/main_drawer_menu.xml | `nav_connections` 移到 `nav_dashboard` 之前 |
| app/src/test/java/io/nekohasekai/sagernet/ui/DrawerMenuOrderContractTest.kt | 顺序断言同步为 connections → dashboard |

真机验收：侧边栏「分流连接」位于自定义路由正下方；开启 Clash API 后仪表盘
排在分流连接下方，其余顺序不变。

---

## 27-bottom-bar-fab-unified-motion.patch（正式版优化 26.12.1.6：底栏+FAB 一体平移）

4 个文件，+468 / -196。来源：用户 2026-12-06 真机反馈 26.12.1.5 底栏/飞机图标
滑动不丝滑，要求上滑时飞机图标在最底部、与底栏一体滑出，连接中切换代理统一
不跳，图标高度不乱跳；并补充参考 NekoBoxForAndroid 1.4.2-rev-24
（starifly/NekoBoxForAndroid，tag commit `a4c5072040329a68cc139d8823d016f8aeba6094`）
的底栏/FAB 静止与滑动设计。本补丁 supersede 补丁 25 的运动模型（离散反向补偿），
补丁 22/23/24/26 行为不动，全局动效保持关（SmoothMotion level 仍为 0）。

成因：StatsBar 显隐动画门控 SmoothMotion.isEnabled()，补丁 23 后恒假，显隐全是
translationY/alpha 瞬切；补丁 25 补偿离散同步，FAB 只在起止点跳；reload 切换
Connected→Connecting→Connected 被 syncMainControls 一律 Hide 再 Show，两次瞬跳；
Behavior slideUp、fab.show() 缩放、补丁 25 补偿三套机制抢 translationY。

做法：StatsBar 持单一 ValueAnimator 驱动进度 f（0 隐藏，1 显示；显示 240ms、
隐藏 200ms、FastOutSlowIn，无弹簧无过冲无淡入淡出无缩放）。底栏
translationY=(1-f)·H；MainActivity 每帧按同一 f 把 FAB 容器放到
凹槽位+(1-f)·Δ，Δ 按父高/凹槽位/FAB 有效高/导航栏 inset+12dp 动态算，隐藏时
FAB 完整贴近最底部永不裁切，动画中途不重算、终点校正。静止位全状态仅两处：
断开/滚动隐藏=底部完整位，连接显示=凹槽位。Connecting/Stopping 保持当前目标
不触发显隐（已连接 reload 底栏不动；断开初连保持隐藏、Connected 后一体滑出）；
只有 Idle/Stopped/Suspended 滑下。滚动（配置列表外部驱动与其它页嵌套滚动）走
同一动画器正/反向，中途反向从当前进度续播、时长按剩余距离缩放，阈值仍 8dp。
BottomAppBar Behavior 的 slideUp/slideDown 与 hide-on-scroll 全部禁用，
translationY 只归统一动画器；去掉 expandFromButton 缩放与 fab.show()/hide()
缩放。状态/几何数学隔离在 BottomBarMotion 并带单元测试。

NekoBox 参考采纳/未采纳（设计借鉴，代码为原创实现，未整段复制；同为 GPL 谱系）：
采纳——FAB 锚定底栏的一体平移、两个静止位（凹槽位/底部完整位）、滑动全程
不透明纯平移、8dp 滚动阈值与外部滚动驱动、进度环随容器移动。
未采纳——Material Behavior 自带动画器（与统一进度抢 translationY，FAB 无法
同进度同曲线）；100ms 延迟隐藏；非 Connected 一律隐藏（Connecting 闪烁，与
验收标准冲突）；fab.show()/hide() 缩放；嵌套滚动直译。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/widget/StatsBar.kt | 单一进度动画器、Behavior 滑动禁用、Connecting/Stopping 保持、滚动统一驱动 |
| app/src/main/java/io/nekohasekai/sagernet/widget/BottomBarMotion.kt | 新增：目标进度/时长/几何公式（纯数学，可单测） |
| app/src/main/java/io/nekohasekai/sagernet/ui/MainActivity.kt | 每帧按同一进度放 FAB 容器；去掉 fab.show()/hide() 缩放；页面切换时 FAB 随滑到底再隐藏 |
| app/src/test/java/io/nekohasekai/sagernet/widget/BottomBarMotionTest.kt | 新增：状态目标、时长缩放、几何方程单测 |

真机验收：上滑底栏与飞机图标一体滑出（图标从最底部升到凹槽位）；下滑一体
滑下、图标完整停在最底部；连接中切换代理/reload 底栏与图标不动；断开初连
连接成功后一体滑出；真正断开一体滑下；图标高度任何状态不跳。

---


## 28-bottom-bar-scroll-hysteresis-switch-lock.patch（正式版修复 26.12.1.7：滚动迟滞+切换锁定）

6 个文件，+545 / -78。来源：用户 2026-12-06 真机录屏反馈 26.12.1.6「上滑再下滑
这种还是抖动，还有连接中并切换时也是」，并追问节点数量不够滑不动、正好卡在一屏
时怎么办。只改判定/锁定层，不动补丁 27 的单一动画器、两静止位与全局动效关；
补丁 22/23/24/26 行为不动。

成因一（上下滑抖动）：滚动判定只有 8dp 单阈值，方向反转累积清零、反向 8dp 即
翻转显隐，无迟滞/最小停留/fling 区分/到顶强制显示，上下滚动约每秒切换；动画
中途反向速度归零，半显中间态停留久（裁字压列表）。
成因二（切换抖动）：全量 reload 序列 Connected→Stopping→Stopped→Connecting→
Connected，stopRunner 无条件广播 Stopped，补丁 27 只保持 Connecting/Stopping，
Stopped 触发隐藏、Connected 再显示，一次切换一次「藏→现」；延迟文案清零+多路
测试触发二次跳变；status_title/status_ip GONE↔VISIBLE 改底栏高度、锚点移位。

做法：
- 滚动判定状态机抽为 BottomBarMotion 纯函数：非对称累积阈值隐藏 32dp / 显示
  20dp；切换后 400ms 方向锁定（锁定期反向累积保留不清零、到期由下一次 dy
  评估、无定时器；反向累积 ≥64dp 破锁立即切换）；到顶强制显示并清累积；
  fling（非触摸 dy）显示阈值 40dp、隐藏不变。
- 短列表兜底：列表不可滚动（节点少不足一屏/正好一屏）或到顶时底栏强制常驻
  显示、图标停凹槽位；ConfigurationFragment 透传 dy+触摸拖动（DRAGGING）+
  到顶+可滚动性，数据变化（换分组/搜索/删除变短）经 AdapterDataObserver 在
  布局后主动恢复显示；原不可滚动触摸兜底改为只重申强制显示，不再按手指距离
  驱动显隐。距离阈值只管可正常滚动的长列表。嵌套滚动路径用 type
  （TYPE_TOUCH/TYPE_NON_TOUCH）+目标到顶/可滚动判断。
- 切换锁定（UI 层，不动服务层广播）：Stopping 且此前 Connected 进锁定窗口，
  窗口内 Stopped/Idle 不改显隐目标，Connected 到达解除并统一 sync 一次；超时
  6000ms 未重连解除正常隐藏并补跑冻结的重置。手动停止不进锁定（FAB 点击
  canStop/Stopping 分支预先标记停止意图）。
- 内容冻结：锁定内不清零延迟文案、不 resetDisconnectedViews、不清落地 IP
  缓存，旧延迟保留至新结果直接替换，不再闪「测试中…」；真断开/超时再清零。
- 几何固定：status_title 恒预留一行（INVISIBLE 代替 GONE，minLines=1）；
  status_ip 在落地 IP 开关开启时预留一行（INVISIBLE），关闭时才 GONE，高度只
  随开关变，hiddenOffset/Δ/锚点全程不变。
- 测试触发去重：cbSelectorUpdate、PROFILE_ID 变化、changeState(Connected)
  三路 silent 测试共用 3s 冷却（resetAutoTestBackoff 只清失败退避、不再清冷却
  起点），一次切换最多一次文案更新；落地 IP auto 刷新不重启进行中的查询。

| 文件 | 说明 |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/widget/BottomBarMotion.kt | 滚动迟滞状态机纯函数、切换锁目标语义、参数常量 |
| app/src/main/java/io/nekohasekai/sagernet/widget/StatsBar.kt | 判定接线、切换锁定窗口/超时、内容冻结、几何固定、测试去重 |
| app/src/main/java/io/nekohasekai/sagernet/ui/ConfigurationFragment.kt | 透传拖动/fling/到顶/可滚动性；数据变短恢复显示；短列表触摸兜底改强制显示 |
| app/src/main/java/io/nekohasekai/sagernet/ui/MainActivity.kt | driveBottomBar 透传；FAB 手动停止标记意图 |
| app/src/main/res/layout/layout_main.xml | status_title 预留一行改 invisible；status_ip minLines=1 |
| app/src/test/java/io/nekohasekai/sagernet/widget/BottomBarMotionTest.kt | 微反转序列、迟滞阈值、方向锁/破锁、fling 阈值、短列表/到顶强制显示、切换锁目标单测 |

真机验收：长列表上滑再下滑底栏不反复弹进弹出；持续下滑够距离才隐藏、回滑
显示；连接中切换代理底栏与图标完全不动、延迟文案不闪「测试中…」；节点少
滑不动或正好一屏时底栏常驻、图标在凹槽位；长列表切到短分组立即恢复显示；
手动点停止底栏正常滑下不迟藏。

---

## 29-fab-deanchored-from-bottom-bar.patch（正式版修复 26.12.1.8：FAB 解锚底栏）

4 个文件，+78 / -46（另有 workflow 与 nb4a.properties 版本升 26.12.1.8 / 2686
两个身份文件不进补丁）。来源：用户 2026-12-06 真机反馈 26.12.1.7 上滑再下滑仍有
录屏中的抖动，让其他 AI 修改；该会话直接提交 formal `2b94ef63`（父 `2cd1f0ae`），
CI run 47651196441 成功。本补丁由补丁库同步时从该提交的 diff 补录生成，未改动
其代码。

成因（其他 AI 定位，commit message 原文要点）：CoordinatorLayout 在每次 pre-draw
把锚定 FAB 容器按底栏平移后的 rect 重新 offset，晚一帧；且静止隐藏 delta 是从
这个已偏移的 top 量出来的，hide→show 反向时按钮跳。补丁 27 的锚定+反向补偿
（fabContainerTranslationY = -barTranslationY + (1-progress)·hiddenDelta）正是
被这一帧延迟污染的路径；补丁 28 的迟滞只减少触发次数，治不了单次反向的跳变。

做法：
- layout_main.xml：fab_container 去掉 layout_anchor=@id/stats 与
  layout_anchorGravity，改 layout_gravity=bottom|center_horizontal，布局位置
  固定在凹槽位，不再是底栏的锚定子 view。
- MainActivity.syncFabPositionForBottomBar：updateLp 改 anchorId=NO_ID、
  gravity=BOTTOM|CENTER_HORIZONTAL、bottomMargin =
  BottomBarMotion.notchBottomMarginPx(barBottomMargin, barHeight, fabHeight)
  （容器中心对齐底栏静止顶边）；几何只用布局值算（parentH - margin - fabH），
  不再读可能晚一帧的 live top；hiddenDelta 仍动画中途不重算、静止重算；
  translationY 改 fabTranslationY(progress, hiddenDelta) =
  (1-progress)·hiddenDelta，与底栏同一进度同一曲线。
- BottomBarMotion：删 fabContainerTranslationY，新增 fabTranslationY 与
  notchBottomMarginPx（coerceAtLeast(0)）。
- MainActivity 新增 fabContainer layout-change 监听：自身高度变化（首帧布局、
  缩放）时 post 重新 sync 定位。
- 单测：一体平移用例改断言 bar/fab 各自 (1-progress)·offset；新增
  fabTranslation 与底栏 translation 无关、notch margin 居中两用例。

与 27/28 的关系：supersede 补丁 27 的锚定定位模型（锚定+取消底栏平移），保留
补丁 27 的单一进度动画器、两静止位（凹槽位/底部完整位）、240/200ms
FastOutSlowIn；补丁 28 全部保留（滚动迟滞、切换锁定、内容冻结、几何固定、
短列表常驻、测试去重，StatsBar 未动）；补丁 22/23/24/26 不动，全局动效保持关。

| 文件 | 说明 |
|---|---|
| app/src/main/res/layout/layout_main.xml | fab_container 解锚，bottom|center_horizontal 固定重力 |
| app/src/main/java/io/nekohasekai/sagernet/ui/MainActivity.kt | 固定凹槽 margin 定位、布局值几何、fabTranslationY、高度变化监听 |
| app/src/main/java/io/nekohasekai/sagernet/widget/BottomBarMotion.kt | fabTranslationY + notchBottomMarginPx，删锚定补偿函数 |
| app/src/test/java/io/nekohasekai/sagernet/widget/BottomBarMotionTest.kt | 一体平移断言改写 + 解锚独立性/notch margin 用例 |

真机验收：长列表上滑再下滑（含 hide→show 反向）图标不跳不抖；连接中切换代理
底栏图标不动；短列表常驻；断开图标完整停最底部、连接升入凹槽；手动停止正常
滑下。待用户装 26.12.1.8 确认。

---

## 30-route-node-health.patch（正式版新增 26.12.1.12 最终版：路由规则状态检测）

16 个文件，+1727 / -7（另有 `nb4a.properties` 版本升 26.12.1.12 / 590、workflow
期望升 26.12.1.12 / 2690 两个身份文件不进补丁）。来源：用户 2026-12-09 要求——
路由规则把流量固定到某个节点后，节点掉了（被墙/停机/密码错）只有连接超时，
界面没有任何提示；功能经 .10–.12 三版迭代，本节与补丁文件只记 .12 最终形态。

做法（最终版）：

- **探测对象**：启用的、指向具体节点的路由规则（`rule.outbound > 0L`）引用的
  节点，去重、跳过 `TYPE_BALANCER`（组内成员健康由组自身测速/切换负责），
  一次最多 10 个、并发 2，逐个走现成的单节点测速（`UrlTest`/`TestInstance`
  独立测试实例访问 `connectionTestURL`，与节点列表测速同一套路径），总超时
  `connectionTestTimeout * 2 + 4000ms`；无可用网络时整体跳过，不误判。
- **结果与时效**：结果按节点持久化进 `DataStore` 的 Room KV
  （`route_node_health_<profileId>` 等），主进程与 `:bg` 共享；回到路由页/App
  重开先 `restore()` 回填显示，不因回前台重测。`routeNodeEpochStartMs` 在 VPN
  连上、真实换网时前进，早于它的结果作废；配置页测速结果只有晚于 epoch 起点
  且 2 分钟内才复用，自己探测通过的 5 分钟、失败的 3 分钟内复用。
- **触发（省电）**：不新增常驻定时器。`:bg` 在 VPN 连上（8 秒后）、换网
  （5 秒后）、亮屏（10 分钟节流）等既有事件上一次性检查，并复用
  `TrafficLooper` 既有循环巡检（亮屏 5 分钟 / 熄屏 10 分钟一轮，到点主动测
  全部被引用单节点，死节点无流量增量也不会漏）；路由页工具栏闪电
  （`ic_electric_bolt_24`）手动全量重测。
- **告警**：路由页出站名标红「节点名（连接失败）」；顶部红色告警条逐行列出
  失败规则（`route_health_banner_row.xml`），点哪行直接进那条规则的编辑页，
  改完回来只重测改前/改后出站；App 内顶部闪现提示条（6 秒收起，点进路由页）；
  系统通知走高重要性渠道 `route-warning-v2`（震动/角标，旧 `route-warning`
  渠道启动时删除），`PRIORITY_HIGH` + `DEFAULT_ALL`，点通知落到路由页。
  弹窗/闪现/通知共用持久化“已提醒签名”`route_node_health_last_alerted`，
  同一批失败只提醒一次，手动闪电、改规则、换网/重连才重新允许提醒。
- **总开关**：路由页 ⋮ 菜单里的 checkable 项「路由节点提醒」，持久化
  `DataStore.routeNodeHealthEnabled`（默认开）；关掉后不探测、不闪现、不通知，
  并撤掉已有通知、清空结果；开关关闭时点闪电给提示。点开关后菜单勾选状态
  立即重同步（.12 最终修复）。
- 字符串：英/简中/繁中/繁港四份各 22 条 `route_node_*`。

| 文件 | + / - | 说明 |
|---|---|---|
| app/src/main/java/io/nekohasekai/sagernet/route/RouteNodeHealth.kt | +821 / -0 | 新增：目标筛选/时效纯函数、探测、跨进程结果、restore、事件与流量巡检、通知与已提醒签名、总开关 |
| app/src/main/java/io/nekohasekai/sagernet/ui/RouteFragment.kt | +256 / -4 | 逐行可点告警条、出站标红、工具栏闪电、⋮ 开关、增量重测、onResume 只恢复不重测 |
| app/src/main/java/io/nekohasekai/sagernet/ui/MainActivity.kt | +141 / -1 | 顶部闪现提示条、通知落地路由页、后台补发通知 |
| app/src/main/java/io/nekohasekai/sagernet/bg/BaseService.kt | +28 / -0 | 连上/换网/亮屏事件触发 + epoch 前进 + 清已提醒 |
| app/src/main/java/io/nekohasekai/sagernet/SagerNet.kt | +16 / -1 | `route-warning-v2` 高重要性渠道 + 删旧渠道 |
| app/src/main/java/io/nekohasekai/sagernet/bg/proto/TrafficLooper.kt | +14 / -0 | 把正在跑流量的节点 id 带出来交巡检判断（循环节奏不变） |
| app/src/main/java/io/nekohasekai/sagernet/database/DataStore.kt | +12 / -0 | `routeNodeHealthEnabled`、`routeNodeEpochStartMs` |
| app/src/main/res/layout/layout_main.xml | +68 / -0 | 顶部闪现提示条 |
| app/src/main/res/layout/layout_route.xml | +38 / -0 | 告警条（提示 + 失败规则行容器） |
| app/src/main/res/layout/route_health_banner_row.xml | +34 / -0 | 新增：失败规则行（红字 + `›` + 涟漪） |
| app/src/main/res/menu/add_route_menu.xml | +11 / -1 | 闪电（always）+ 提醒开关（checkable，never） |
| app/src/main/res/values/strings.xml | +22 / -0 | 22 条 route_node_* 字符串 |
| app/src/main/res/values-zh-rCN/strings.xml | +22 / -0 | 同上（简中） |
| app/src/main/res/values-zh-rTW/strings.xml | +22 / -0 | 同上（繁中） |
| app/src/main/res/values-zh-rHK/strings.xml | +22 / -0 | 同上（繁港） |
| app/src/test/java/io/nekohasekai/sagernet/route/RouteNodeHealthTest.kt | +200 / -0 | 新增单测：目标筛选、失败匹配、告警签名、时效窗口、epoch 失效、配置页复用边界、结果记忆 |

边界（有意为之，便于以后改）：
- 只探测「单节点」目标；指向 balancer/策略组的规则不在此探测。
- 一次最多 10 个节点，超出部分不探测（不标红也不误报）。
- 巡检节奏靠 `TrafficLooper` 循环；把「速率更新间隔」设成 0 时循环不跑，
  只剩连上/换网/亮屏三种事件触发。
- 通知能不能响最终取决于系统通知权限与渠道设置（静音/免打扰改不了）；
  `route-warning-v2` 只保证建出来是高重要性。无 `POST_NOTIFICATIONS` 权限时
  不占用“已提醒”状态。

---

## 31-fix-ipv6-urltest-policy.patch（正式版修复 26.12.1.13：顶部闪电测速对 IPv6 节点恒「不可用」）

4 个文件，+160 / -11（另有 `nb4a.properties` 版本升 26.12.1.13 / 591、workflow
期望升 26.12.1.13 / 2691 两个身份文件不进补丁）。来源：用户 2026-12-09 反馈——
Trojan 节点（服务器域名只有 AAAA）在 `:bg` 里握手、上网都正常，配置页顶部闪电
URL 测速却恒「不可用」。

根因（Go 侧 `policyIPv6Mode` / `directNetworkHasPublicIPv6` 是**进程级**全局量）：

1. `ConfigBuilder.buildConfig` 里 `Libcore.setDirectIPv6Policy(ipv6Mode,
   rawDirectDomainStrategy)` 与 `NetworkIPv6Detector.syncToCore()` 原来被
   `!forTest && !forExport` 包着。顶部闪电测速和 `RouteNodeHealth` 用的是
   `forTest = true` 的独立测试实例，跑在 `:main` 进程，于是该进程的
   `policyIPv6Mode` 永远是零值 `0` = `IPv6ModeDisable`；
   `libcore/direct_ipv6_guard.go` 的 `ShouldSuppressDirectAAAA()` 因此把
   `dns-direct` 上**所有** AAAA 应答压成空 NOERROR。测试实例里节点服务器域名
   （`route.default_domain_resolver = "dns-direct"`）只有 AAAA → 解析不出地址 →
   测速恒失败；`:bg` 跑正式配置时策略正确，所以能连通。改为只在 `forExport`
   时跳过（导出只生成配置、不建实例）。
2. `NetworkIPv6Detector.inspectDefaultPhysicalNetwork()` 原来在
   `SagerNet.underlyingNetwork == null` 时直接看 `cm.activeNetwork`；VPN 连上时
   那就是 VPN 网络 → 判成「无公网 IPv6」，ENABLE/PREFER 模式下又会触发 AAAA
   压制。现在先校验 underlying 确实是物理网络（`NET_CAPABILITY_NOT_VPN` +
   `NET_CAPABILITY_INTERNET`，且不是 `TRANSPORT_VPN`），否则遍历
   `cm.allNetworks`，优先 VALIDATED、并优先选真正带公网 IPv6 的候选（与
   `LocalResolverImpl.resolveUnderlyingNetwork()` 同一思路）；确实没有 IPv6 时
   仍返回 false，不影响「无 IPv6 网络就压 AAAA」的原设计。宁可多报 IPv6
   （最多白拨一次、由 direct 出站的 IPv4 回退兜住），也不能少报（少报会把
   IPv6 节点彻底打死）。
3. 顺带核对：`forTest` 的 DNS 规则只在 `DISABLE` 时 reject AAAA、`ONLY` 时
   reject A，与正式配置语义一致；`LocalResolverImpl` 早就有 allNetworks 回退，
   无需改动。

| 文件 | + / - | 说明 |
|---|---|---|
| app/src/main/java/io/nekohasekai/sagernet/fmt/ConfigBuilder.kt | +8 / -1 | 策略同步门控由 `!forTest && !forExport` 改为 `!forExport`（含注释说明进程级全局量） |
| app/src/main/java/io/nekohasekai/sagernet/utils/NetworkIPv6Detector.kt | +52 / -10 | 新增 `isPhysicalNetworkCapabilities()` / `choosePhysicalCapabilities()`；`inspectDefaultPhysicalNetwork()` 校验 underlying 并回退扫描 `cm.allNetworks` |
| app/src/test/java/io/nekohasekai/sagernet/utils/NetworkIPv6DetectorTest.kt | +26 / -0 | `choosePhysicalCapabilities` 用例（IPv6 候选优先、仅一个候选、全无 IPv6、空列表） |
| app/src/test/java/io/nekohasekai/sagernet/fmt/DirectIpv6PolicyWiringTest.kt | +74 / -0 | 新增源码契约测试：策略同步必须包含 forTest 实例、仍跳过 forExport、紧邻 syncToCore；检测器必须回退 `cm.allNetworks`、优先 VALIDATED、不再看 `cm.activeNetwork` |

边界：`ipv6Mode = DISABLE`（或 `domain_strategy_for_direct = ipv4_only`）时测试
实例仍会压 AAAA——这是有意与正式连接一致，此类设置下 IPv6 节点本来就该失败。

---

## 33-route-node-alert-confirm.patch（正式版修复 26.12.1.14：路由节点告警先确认再通知、熄屏不探测）

2 个文件，+162 / -21（另有 `nb4a.properties` 版本升 26.12.1.14 / 592、workflow
期望升 26.12.1.14 / 2692 两个身份文件不进补丁）。来源：formal 提交 `40aad30b`
（其他 AI 直接提交 formal 并自带 workflow 期望更新，提交信息标注 patch 33；
**无 32 号补丁**，编号按该提交的标注走）。本节与校验节由 Muse 2026-12-10
审计后补录。

改动（都在补丁 30 的 `RouteNodeHealth` 上，不新增文件、不改字符串）：

1. **单次失败只算疑似**：新失败须复测确认——后台 8 秒、20 秒后各复测一次，
   前台/手动 3 秒复测一次，全部失败才记 FAILED；上一轮已确认失败的节点不再
   重复走确认流程（`routeNodeConfirmRetryDelays`）。
2. **排除本机网络问题**：标记新失败前先要求底层（非 VPN）网络被系统验证
   可上网（`underlyingNetworkValidated()`），并对当前选中的主节点做对照探测
   （`controlProbe`）；底层未验证或对照也失败时按本机网络问题处理——不标红、
   不通知（`isRouteNodeNetworkIssue`）。
3. **熄屏不探测**：巡检只在亮屏时跑，10 分钟一轮（`SCREEN_ON_PROBE_MS`）；
   熄屏完全不探测，亮屏那一刻按需补测一次（10 分钟内测过不重复）。
4. **过期失败结果打开 App 时先复核**：超过 3 分钟的 FAILED 结果不在打开时
   直接展示，先重新验证。

| 文件 | + / - | 说明 |
|---|---|---|
| app/src/main/java/io/nekohasekai/sagernet/route/RouteNodeHealth.kt | +146 / -21 | 确认复测、对照探测与本机网络问题判定、亮屏巡检节奏、过期 FAILED 复核 |
| app/src/test/java/io/nekohasekai/sagernet/route/RouteNodeHealthTest.kt | +16 / -0 | `routeNodeConfirmRetryDelays`（后台两次/前台一次/已失败不复测）与 `isRouteNodeNetworkIssue` 用例 |

---

## 34-route-node-in-use-probe.patch（正式版修复 26.12.1.15：路由节点只在在用流量异常时探测）

5 个文件，+369 / -87（另有 `nb4a.properties` 版本升 26.12.1.15 / 593、workflow
期望升 26.12.1.15 / 2693 两个身份文件不进补丁）。来源：formal 提交 `2670024c`
（其他 AI 直接提交 formal 并自带 workflow 期望更新，提交信息标注 patch 34）。
本节与校验节由 Muse 2026-12-11 审计后补录。

改动（在补丁 30/33 的 `RouteNodeHealth` 上重构触发模型，不新增文件、不改字符串）：

1. **取消定时巡检**：不再有亮屏 10 分钟一轮的周期探测。:bg 进程复用已有流量循环，
   `TrafficLooper` 把每节点 tx/rx 累计喂给新的 `RouteNodeTrafficWatch` 做纯内存记账：
   rx 在涨 = 健康（零探测，失败过的直接判恢复并撤通知）。
2. **只在在用流量异常时探测**：① 有 tx 没 rx 持续 15 秒且发出 ≥2KB，只测该节点；
   ② 30 分钟内用过的节点突然 10 分钟无流量、而别的节点照常回包，测它一次；
   ③ 切网络/重连 VPN（新 epoch）后 15 秒，只测 30 分钟内用过的节点。
   从没用过的路由永远不在后台测。
3. **确认节奏拉长**：第一次失败只算疑似，后台 15 秒、45 秒后各复测，连续 3 次
   失败才记 FAILED；连续失败退避 10/20/40 分钟（`routeNodeBackoffMs`）。
4. **本机断网判定改序**：别的节点刚有回包 → 网络正常；否则测当前主节点对照；
   两者都拿不到时才看系统 VALIDATED 标志（`isRouteNodeNetworkIssue` 参数改序，
   对照优先于 VALIDATED）。
5. **通知只发在用节点**：系统通知只发给上面触发的在用节点（`notifyOnlyIds`），
   没在用的备用路由挂了只在路由页标红；删亮屏扫描与 App 停止时后台通知。

| 文件 | + / - | 说明 |
|---|---|---|
| app/src/main/java/io/nekohasekai/sagernet/route/RouteNodeHealth.kt | +294 / -60 | 流量异常触发模型、`RouteNodeTrafficWatch`、确认/退避、本机断网判定改序、通知限定在用节点 |
| app/src/main/java/io/nekohasekai/sagernet/bg/proto/TrafficLooper.kt | +10 / -3 | 每 tick 把 per-node tx/rx 累计喂给 RouteNodeHealth |
| app/src/main/java/io/nekohasekai/sagernet/bg/BaseService.kt | +5 / -11 | 删亮屏扫描与停止时通知，epoch 触发改走 `onNetworkEpoch` |
| app/src/main/java/io/nekohasekai/sagernet/ui/MainActivity.kt | +1 / -5 | 删打开 App 时的后台通知调用 |
| app/src/test/java/io/nekohasekai/sagernet/route/RouteNodeHealthTest.kt | +59 / -8 | 退避 10/20/40 分钟、对照优先于 VALIDATED、流量观察（卡死/小流量不算/计数重置）用例 |

---

## 35-route-node-edit-keep-rows.patch（正式版修复 26.12.1.16：改完一条返回保留未改的失败行、只重测新节点）

7 个文件，+121 / -17（另有 `nb4a.properties` 版本升 26.12.1.16 / 594、workflow
期望升 26.12.1.16 / 2694 两个身份文件不进补丁）。来源：formal 提交 `8bdd2c8f`
（workflow 期望由 `c2302af2` 另提交）。用户原话：路由页顶部告警条里 4 条规则都指向
同一个失效节点，「点击修改这些失效的，修改一个返回后，又重新测试了，那些本来没有
修改好的消失了，想改得等它再次测试，能不能保留没有修改的显示」。

根因两处：① `updateHealthBanner()` 只要 `checking == true` 就 `clearHealthRows()`，
探测期间顶部只剩「正在检测」；② `ruleEditLauncher` 返回时把「改前 + 改后」两个
节点都 `force` 重测，`check()` 又把 pending 节点一律覆写成 `CHECKING`——多条规则
共用同一个失效节点时，改完一条返回就把这个共享节点打回「检测中」，另外几条没改的
规则的失败行随之消失，用户只能干等这一轮探测跑完。

改动：

1. **探测中保留失败规则行**（`RouteFragment.updateHealthBanner()`）：`checking` 时
   先查 `currentFailingRules()`，非空就照旧逐行渲染（每行仍可点进编辑），顶部文案
   换成新字符串 `route_node_checking_keep_rows`（「正在检测路由节点…下面没改好的
   失败规则仍可点按修改：」）；只有 `failing.isEmpty()` 才清空行。新字符串同步进
   `values`、`values-zh-rCN`、`values-zh-rTW`（CRLF 保留）、`values-zh-rHK`。
2. **复测期间不把已定结论翻成「检测中」**（`RouteNodeHealth.check()`）：新增纯函数
   `keepDecidedResultDuringProbe(previous, epochStartMs)`，已有 FAILED / AVAILABLE
   且不早于本轮 epoch 的节点保留原结论，探测完成才整体替换。
3. **返回只重测该重测的那一个节点**：新增纯函数 `routeNodeEditRetestIds(beforeOutbound,
   newOutbound, previouslyNotAvailable)` 取代原来的 `routeNodeOutboundIds`——出站换了
   只测新节点，旧节点一律不重测（结论原样保留，仍指向它的其他规则继续稳定标红）；
   出站没变（只改了域名/匹配条件等）时，只有原本没结论或是失败结论才重测，已测通的
   不再打回检测中。
4. **改完一条不再弹模态框**（`maybeShowHealthDialog()`）：`suppressHealthDialogOnce`
   在从编辑页返回时置位一次，顶部告警条已经把剩下的未改失败规则列出来，这一轮只把
   这批签名记为已提醒、不弹详情弹窗打断连续修改。

| 文件 | + / - | 说明 |
|---|---|---|
| app/src/main/java/io/nekohasekai/sagernet/ui/RouteFragment.kt | +39 / -7 | 探测中保留失败行；返回只调 `routeNodeEditRetestIds`；返回时抑制一次模态框并同步刷新告警条 |
| app/src/main/java/io/nekohasekai/sagernet/route/RouteNodeHealth.kt | +38 / -3 | `keepDecidedResultDuringProbe`、`routeNodeEditRetestIds`；`check()` 保留已定结论；删 `routeNodeOutboundIds` |
| app/src/main/res/values/strings.xml | +1 / -0 | `route_node_checking_keep_rows` |
| app/src/main/res/values-zh-rCN/strings.xml | +1 / -0 | 同上 |
| app/src/main/res/values-zh-rTW/strings.xml | +1 / -0 | 同上（CRLF 行尾） |
| app/src/main/res/values-zh-rHK/strings.xml | +1 / -0 | 同上 |
| app/src/test/java/io/nekohasekai/sagernet/route/RouteNodeHealthTest.kt | +40 / -7 | 换掉旧 `routeNodeOutboundIds` 用例，新增 `editedRule_retestsOnlyTheNodeThatChangedOrIsStillFailing`、`decidedResults_stayVisibleWhileProbing` |

---

## 36-route-node-quiet-and-grace.patch（正式版修复 26.12.12.1：改规则不作废结果、编辑时静默、30 秒观望、策略组对照；26.12.12.6/2703 并入亮屏快档）

**26.12.12.6 / 2703 并入（formal `07bb092e`）**：路由节点亮屏快档。亮屏且该节点 60 秒内有过流量（rx 或 tx）时，卡顿窗口
30 秒 → **15 秒**（仍要求有 tx 没 rx 且 ≥8KB），确认复测 15 秒 + 45 秒 → **+5 秒、+10 秒**（连同卡顿约 30 秒）；熄屏或节点闲置
沿用 30 秒、15 秒 + 45 秒、退避 10/20/40 分钟、测通后冷却 10 分钟。纯函数 `routeRuleNodeTier(interactive, hadTrafficWithinActiveWindow)`
返回 `RouteNodeProbeTier`；`routeNodeConfirmRetryDelays` 增 `fast` 参数；`RouteNodeTrafficWatch.isStalled(id, now, windowMs)` 按档位
窗口判断，“最近还在发”窗口 `routeNodeStallRecentTxMs = max(窗口, 20 秒)`（流量循环亮屏 6~15 秒一 tick 不漏判）；`check()` 增
`fastIds`；流量循环按节点选档；常量 `ROUTE_NODE_EPOCH_SETTLE_MS` / `ROUTE_NODE_AFTER_OK_COOLDOWN_MS` 提到顶层（值不变）；顺手修
没有路由规则时 `targetIds` 恒空导致每 5 秒读一次库（改按刷新间隔读）。没有新的定时轮询，`PROBE_CONCURRENCY` 与退避不变。
新增 `RouteNodeFastTierTest`（4 用例）。本补丁现为 9 个文件，+652 / -108。

8 个文件，+497 / -98（26.12.12.1 原始版本；另有 `nb4a.properties` 版本升 26.12.12.1 / 633、workflow
期望升 26.12.12.1 / 2696 两个身份文件不进补丁）。来源：formal 提交 `a62bb361`
+ `09484c01` + `20438821`（workflow 期望由 `184a840a` 另提交；`09484c01` 把静默窗口并进
`RouteSettingsActivity` 已有的 `onResume` 覆写，修掉重复覆写；`20438821` 修正契约测试的守卫匹配）。用户这轮的痛点：改完一条失效规则返回，
剩下的失效规则整片消失、得重新等探测；改的时候还会弹框/弹通知。

根因与改法：

1. **区分「规则变更重载」与「真重连/换网」**：保存/切换/增删/排序规则都会
   `reloadService()`，服务回到 `Connected` 时原来一律 `beginRouteNodeEpoch()` +
   `clearAlerted()` + `onNetworkEpoch()`，于是全部结论作废、重新测。新增跨进程 KV
   `DataStore.routeNodeRuleReloadAtMs`（`markRouteNodeRuleReload` /
   `isRouteNodeRuleReloadRecent` / `clearRouteNodeRuleReload`，窗口 3 分钟，纯函数
   `isRouteNodeRuleReloadWindow`）：`RouteFragment.autoReloadServiceIfStarted()` 与
   `RouteSettingsActivity` 保存/删除规则时打标记；`BaseService.changeState(Connected)`
   命中标记就跳过三个调用，未改规则指向的 FAILED 结论原样保留；`MainActivity` 也不再
   4 秒后补测、不重置顶部闪现。用户真断开（Stopped/Idle 且非重启）或真换网时清标记。
2. **路由页/编辑页静默**：新增跨进程 KV `DataStore.routeNodeQuietUntilMs`
   （`beginRouteNodeQuiet` 续 10 分钟 / `endRouteNodeQuiet` 只留 15 秒余量 /
   `isRouteNodeQuiet`）。`RouteFragment`、`RouteSettingsActivity` 的 onResume 续期、
   onPause 收尾；`RouteNodeHealth.maybeNotify()` 命中静默窗口直接返回（不占已提醒签名）。
   同时**彻底删除路由页的模态详情框**：`maybeShowHealthDialog()` / `showHealthDialog()`
   及 `suppressHealthDialogOnce` / `lastAlertSignature` 一并移除，只剩顶部 `healthBanner`
   逐行标红 + 列表红字；`ruleEditLauncher` 返回时改为 `clearAlerted(includeNotify = false)`
   （可以再在页面里提醒，但同一批失败不再响一声）。
3. **降误报 + 30 秒恢复缓冲**：`RouteNodeTrafficWatch` 默认门槛 15 秒/2KB →
   `ROUTE_NODE_STALL_MS` 30 秒 / `ROUTE_NODE_STALL_TX_BYTES` 8KB；新增
   `routeNodeProbeTimeoutMs(configuredMs, background)`，会发通知的后台探测单次超时保底
   8000ms（前台手动保持 1 秒下限）；`check()` 确认失败后不再直接 `maybeNotify`，改走
   新增的 `scheduleFailureNotification()`：先等 `ROUTE_NODE_NOTIFY_GRACE_MS` 30 秒，期间
   真实 rx 回来就 `markRecoveredByTraffic` 判恢复、不发通知；用户仍在路由页/编辑页就继续
   等（最多 5 分钟，15 秒一查）；仍失败且没在改才按签名去重发通知。
4. **策略组主代理也有对照探测**：新增纯函数 `routeNodeControlProfileId()`；
   `controlProbe()` 在主代理是 `TYPE_BALANCER` 时先取 `DataStore.activeLeafProfileId`
   （组里当前实际选中的出站节点），拿不到再用 `BalancerMemberResolver.resolve()` 的
   第一个可用成员；对照组节点本身也是被测节点时不重复测。

| 文件 | + / - | 说明 |
|---|---|---|
| app/src/main/java/io/nekohasekai/sagernet/route/RouteNodeHealth.kt | +275 / -25 | 规则重载窗口/静默窗口/8 秒超时/流量门槛常量与纯函数；`scheduleFailureNotification` 30 秒观望；`maybeNotify` 静默判断；`controlProbe` 支持策略组；`RouteNodeTrafficWatch` 默认 30s/8KB；2703 亮屏快档（`routeRuleNodeTier`、`isStalled` 窗口参数、`fastIds`） |
| app/src/main/java/io/nekohasekai/sagernet/ui/RouteFragment.kt | +23 / -65 | 删除模态详情框与抑制标记；onResume/onPause 续静默窗口；规则变更重载打标记；返回时 `clearAlerted(includeNotify = false)` |
| app/src/main/java/io/nekohasekai/sagernet/database/DataStore.kt | +42 / -0 | 跨进程 `routeNodeRuleReloadAtMs` / `routeNodeQuietUntilMs` 及读写函数 |
| app/src/main/java/io/nekohasekai/sagernet/bg/BaseService.kt | +17 / -6 | Connected 时按规则重载标记跳过作废/清提醒/换 epoch；真断开与真换网时清标记 |
| app/src/main/java/io/nekohasekai/sagernet/ui/MainActivity.kt | +4 / -1 | 规则重载后不再调度“连接后补测” |
| app/src/main/java/io/nekohasekai/sagernet/ui/RouteSettingsActivity.kt | +11 / -0 | 保存/删除规则打重载标记；onResume/onPause 续静默窗口 |
| app/src/test/java/io/nekohasekai/sagernet/route/RouteNodeHealthTest.kt | +100 / -11 | 新门槛用例（30s/16s、大上传、8KB 边界）、规则重载窗口/静默窗口/8 秒保底/策略组对照纯函数用例 |
| app/src/test/java/io/nekohasekai/sagernet/route/RouteNodeQuietWiringTest.kt | +120 / -0 | 新增源码契约测试：服务 Connected 分支、路由页无弹框与静默、MainActivity 不补测、通知观望与 8 秒保底接线 |
| app/src/test/java/io/nekohasekai/sagernet/route/RouteNodeFastTierTest.kt | +60 / -0 | 2703：快档/慢档选择与总时长、`fast` 复测间隔、自定义卡顿窗口、“最近还在发”窗口下限 |

---

## 38-export-menu-title.patch（正式版修复 26.12.12.1 再重出：导出菜单文案固定）

4 个文件，+6 / -10（版本号不更新，无身份文件改动）。来源：formal 提交
`5ce4bfb5`。根因：菜单 XML 默认标题「导出」与代码动态改名「导出配置（本组）」
没对齐，首次打开菜单未触发改名。改法：新增字符串 `action_export_group_config`，
菜单 XML 默认标题与动态改名都恒定用它，不再随分组/搜索变化。

| 文件 | + / - | 说明 |
|---|---|---|
| app/src/main/java/io/nekohasekai/sagernet/ui/ConfigurationFragment.kt | +3 / -9 | `updateToolbarMenuTitles()` 导出项恒定 `setTitle(R.string.action_export_group_config)`，删搜索/全部/单组三分支 |
| app/src/main/res/menu/add_profile_menu.xml | +1 / -1 | 默认标题 `@string/action_export` → `@string/action_export_group_config` |
| app/src/main/res/values/strings.xml | +1 / -0 | `action_export_group_config` = "Export config (this group)" |
| app/src/main/res/values-zh-rCN/strings.xml | +1 / -0 | `action_export_group_config` =「导出配置（本组）」 |

---

## 39-subscription-update-cancel.patch（正式版新增 26.12.12.1 三重出：订阅更新中可取消）

8 个文件，+336 / -44（版本号不更新，无身份文件改动）。来源：formal 提交
`529b7b5e`。更新中的分组卡片在编辑按钮位置显示取消按钮，点击真取消更新
任务（job 取消 + token 守卫防旧任务清新状态 + 写库前 ensureActive 检查点），
弹「已取消更新 X」。

| 文件 | + / - | 说明 |
|---|---|---|
| app/src/main/java/io/nekohasekai/sagernet/group/GroupUpdater.kt | +130 / -40 | `activeJobs`/`activeTokens` 登记表与 `UpdateToken`；`executeUpdate` 改 LAZY job + token 守卫；新增 `cancelUpdate()`；`finishUpdate` token 校验 + NonCancellable postUpdate；forceResolve 取消传播、lookup 池 finally 关闭 |
| app/src/main/java/io/nekohasekai/sagernet/group/RawUpdater.kt | +69 / -4 | 请求移到 IO 线程 `suspendCancellableCoroutine` 等待；各阶段 `ensureActive()` 检查点；UA/代理回退不吞 `CancellationException` |
| app/src/main/java/io/nekohasekai/sagernet/ui/GroupFragment.kt | +16 / -0 | 取消按钮点击（震动设置、清 recentlyUpdatedGroupIds、snackbar）；更新中与编辑按钮互换显示 |
| app/src/main/res/layout/layout_group_item.xml | +12 / -0 | 新增 `cancel_update` 按钮（close 图标、默认 gone、编辑与 options 之间） |
| app/src/main/res/values/strings.xml | +2 / -0 | `cancel_subscription_update` / `subscription_update_cancelled` |
| app/src/main/res/values-zh-rCN/strings.xml | +2 / -0 | 「取消更新」/「已取消更新 %s」 |
| app/src/main/res/values-zh-rTW/strings.xml | +2 / -0 | 「取消更新」/「已取消更新 %s」 |
| app/src/test/java/io/nekohasekai/sagernet/group/SubscriptionUpdateCancelContractTest.kt | +103 / -0 | 新增契约测试 5 用例（按钮位置、互换显示、job/token、取消传播、三份字符串） |

---

## 40-url-test-auto-retry.patch（正式版新增 26.12.12.2，最终版 2699，26.12.12.3/2700 修订，26.12.12.5/2702 并入上游 f3df457e，26.12.12.6/2703 复测提速：URL 测试失败自动复测与设置项）

**26.12.12.6 / 2703 修订（formal `9cd2624e`）**：复测阶段一开始（等第一轮实例关闭之前）对话框与通知就显示「准备重试 N 个节点…」
（新字符串 `connection_test_retry_preparing`，en / zh-rCN / zh-rHK / zh-rTW 四份），不再停留在第一轮最后一个节点；每个复测节点
**开测时**就在对话框显示其名字（`TestDialog.retryStarted`，状态“测试中”），结果落地后再由 `updateRetry` 刷新。`RETRY_DELAY_MS`
2000 → **500**，`SECOND_ATTEMPT_DELAY_MS` 800 → **300**；默认复测并发 `CONCURRENT` 1 → **2**（`test_settings_defaults.xml` 同步；
TestInstance 已在 close() 之后才放槽，2 路不会叠出半关闭实例），用户已保存的值不变。等实例关闭（100 ms 轮询、8 s 上限）与复测超时
公式不变。**复测超时不再二次尝试**（`2b367fcd`）：复测第一次失败若是超时——按报错（`isUrlTestTimeoutError`：timeout / timed out /
deadline exceeded / context deadline）或按耗时（≥ 复测超时的一半）——直接定论，不再等 300 ms 再测一次；只有快速偶发失败（连接重置、EOF、
broken pipe、refused、TLS 握手中断、未识别且未超时的错误）才做第二次尝试（`isFastTransientUrlTestFailure`，`shouldRetryAttemptAgain`
增 `elapsedMs` / `timeoutMs` 参数，`runBatchUrlTest` 记录每次尝试耗时）。默认 2 路并发下 4 个超时节点约 2 × 复测超时结束
（原约 4 ×（2 × 复测超时 + 0.8 s））。测试同步更新。本补丁现为 17 个文件，+1298 / -85。

**26.12.12.5 / 2702 修订（formal `2f85147d`，上游 f3df457e 的 TestInstance 部分）**：`TestInstance.doTest()` 不再在拿到结果时立刻
resume，而是先记下延迟/异常，等 `finally` 里 `close()` 完成、`liveInstances` 递减之后再 `tryResume` / `tryResumeWithException`。
调用方的并发槽因此只在旧测速盒拆完后才释放，不再出现 N+1 个隔离 box 同时存在。补丁 40 的“复测前等 `TestInstance.liveCount`
归零（100 ms 轮询、8 s 上限）”保留：正常与超时路径现在基本立即通过（`suspendCoroutine` 不可取消，外层超时也要等 resume，
而 resume 已在 close 之后），但插件进程退出时 `GuardedProcessPool` 仍会提前 resume、box 仍在关闭，这一等待继续兜底，成本为 0。
契约测试 `testInstancesAreCountedUntilClosedAndUrlTestHonoursTimeoutOverride` 增加断言：resume/fail 在 `liveInstances.decrementAndGet()` 之后。
TestInstance.kt 现为 +24 / -4，UrlTestRetrySettingsContractTest.kt +229 / -0。


17 个文件，+1298 / -85（版本号不更新，无身份文件改动；2703 起见上段修订）。来源：formal 提交 `4d64c1c1`（2698 首版）+
`f1a1e794`（2699 改进）+ `214f001d`（2700 修订，不改版本号）+ `2f85147d`（2702，上游 f3df457e 先关后放槽），四次迭代合并为一块，本节与补丁文件只记
最终形态（同补丁 30 的做法）。连通性测试设置对话框新增「失败自动重试」区（开关默认开；并发默认 **2**（2703 前为 1）；
最多默认 10，0=不限、超过只重试前 N 个；失败占比默认 30，0/100=不限；附三条说明文字），`urlTest()`
第一轮行为不变，仅对 status==3 且 `isTransientUrlTestError` 判为偶发的失败，按 `planUrlTestRetry` 决策、
`orderUrlTestRetryCandidates` 排序取前 N 个；复测前先等第一轮所有 `TestInstance` 关闭（`TestInstance.liveCount`
归零，每 100 ms 轮询，最多 8 s，可取消），再等 **500 ms**（2703 前 2000 ms）；复测默认 2 路并发，单次请求超时用
`urlTestRetryTimeoutMillis(timeout) = max(5000, min(2×timeout, timeout+5000))`（`UrlTest` 新增 `timeoutOverride`，
`totalTimeoutMillis` 同步用它）；复测中节点**快速**偶发失败时等 300 ms（2703 前 800 ms）立即再试一次（超时不再试，2703）（每节点最多 2 次，只落库最终结果）；
每次复测尝试写 trace（所用超时、等待实例关闭的时长、剩余实例数）。两轮共用 `runBatchUrlTest`；复测进度独立计数。

2700 修订缘由：用户反馈组内测试后复测的节点仍超时，但随后单独测同一节点正常。代码路径相同（都走
`UrlTest.doTest → TestInstance`），差别在条件：第一轮超时的实例在外层 `withTimeoutOrNull` 放弃后仍在后台
`close()`（`suspendCoroutine` 不可取消），原先 1500 ms 后以并发 2、同样超时立刻复测，与这些未关闭的隔离 box
抢资源；单测则在空闲内核上独自运行。

| 文件 | + / - | 说明 |
|---|---|---|
| app/src/main/java/io/nekohasekai/sagernet/Constants.kt | +4 / -0 | 4 个 DataStore key：`connectionTestRetryEnabled` / `Concurrent` / `MaxCount` / `FailPercent` |
| app/src/main/java/io/nekohasekai/sagernet/database/DataStore.kt | +12 / -0 | 4 个 typed 属性，默认值读 `test_settings_defaults.xml` 资源 |
| app/src/main/java/io/nekohasekai/sagernet/bg/proto/TestInstance.kt | +24 / -4 | 伴生 `liveInstances`（`doTest` 启动时 +1，`finally` 中 `close()` 完成后 -1），公开 `TestInstance.liveCount`；close trace 带剩余实例数；结果在 close 之后才 resume（2702，上游 f3df457e） |
| app/src/main/java/io/nekohasekai/sagernet/bg/proto/UrlTest.kt | +3 / -1 | 构造参数 `timeoutOverride: Int? = null`，`timeout` 公开并优先用覆盖值，`totalTimeoutMillis` 随之变长 |
| app/src/main/java/io/nekohasekai/sagernet/ui/ConfigurationFragment.kt | +284 / -80 | `TestDialog` 抽出 `profileLine`，`beginRetry(queuedIds)`（入队节点 `order.record(id,0,0)` 回待测区、进度「重试 0 / y」，立即显示「准备重试 N 个节点…」）/ `retryStarted`（开测即显示节点名）/ `updateRetry`（进度与通知 0..y）；新增共用 `runBatchUrlTest`（两轮同一测试/落库/小组件/postUpdate 路径，第一轮 trace 日志不变）；`urlTest()` 记录本轮前延迟与原顺序、只收偶发 status 3 候补、排序取前 N、内存置 status 0 + postUpdate、可取消 `delay(RETRY_DELAY_MS)`、等第一轮 `TestInstance.liveCount` 归零（100 ms 轮询、8 s 上限）后可取消 `delay(RETRY_DELAY_MS)`、`min(并发, N)` 以 `UrlTest(targetUrl, service, retryTimeout)` 复测同一 `targetUrl`；`runBatchUrlTest` 增 `maxAttempts`/`liveWaitMs`，复测快速偶发失败（非超时、耗时 < 复测超时一半）等 300 ms 再试一次、只落库最终结果、逐次 trace |
| app/src/main/java/io/nekohasekai/sagernet/ui/LiveLatencyOrder.kt | +5 / -0 | `record` 遇 status 0 移除结果（回到 pending），排队复测的节点不沉底 |
| app/src/main/java/io/nekohasekai/sagernet/ui/UrlTestRetryPolicy.kt | +220 / -0 | 纯函数策略：默认常量（`CONCURRENT` 2、`RETRY_DELAY_MS` 500、`INSTANCE_DRAIN_POLL_MS` 100 / `INSTANCE_DRAIN_MAX_WAIT_MS` 8000、`RETRY_TIMEOUT_MIN_MS` 5000、`MAX_ATTEMPTS_PER_NODE` 2、`SECOND_ATTEMPT_DELAY_MS` 300）、`urlTestRetryTimeoutMillis`、`shouldRetryAttemptAgain`（2703 起只对快速偶发失败：`isUrlTestTimeoutError` / `isFastTransientUrlTestFailure`）、`normalizeUrlTestRetry*` 非法值回退、`isTransientUrlTestError`（永久标记优先，未知按偶发）、`UrlTestRetryCandidate` + `orderUrlTestRetryCandidates`、`planUrlTestRetry`（关闭/空/全失败/失败数>5 且占比超限跳过，≤5 免占比；`retryCount = min(候补, N)`） |
| app/src/main/java/moe/matsuri/nb4a/ui/UrlTestPreference.kt | +43 / -0 | 绑定/保存复测开关与 3 个数字项；关闭开关时禁用并变灰数字项 |
| app/src/main/res/layout/layout_urltest_preference_dialog.xml | +134 / -0 | 新增 `retry_layout`（默认 gone，避免影响共用该布局的 `LinkOrContentPreference`）、`switch_retry_enabled`、`retry_scope_note`、3 个数字输入框、`retry_max_count_hint` / `retry_fail_percent_hint` |
| app/src/main/res/values/strings.xml | +10 / -0 | `connection_test_retry_{section,enabled,concurrent,max_count,fail_percent,progress,preparing,max_count_hint,fail_percent_hint,scope_note}` 英文 |
| app/src/main/res/values-zh-rCN/strings.xml | +10 / -0 | 同上简体中文（「重试」；「准备重试 %1$d 个节点…」） |
| app/src/main/res/values-zh-rTW/strings.xml | +10 / -0 | 同上繁体中文（「重試」，保持 CRLF；补丁 48 再转 LF） |
| app/src/main/res/values-zh-rHK/strings.xml | +10 / -0 | 同上繁体中文（香港） |
| app/src/main/res/values/test_settings_defaults.xml | +4 / -0 | `default_connection_test_retry_*` = true / 2 / 10 / 30 |
| app/src/test/java/io/nekohasekai/sagernet/ui/LiveLatencyOrderTest.kt | +12 / -0 | 新增 1 用例：status 0 回到待测区、复测成功后前移 |
| app/src/test/java/io/nekohasekai/sagernet/ui/UrlTestRetryPolicyTest.kt | +279 / -0 | 23 个纯函数单测（决策边界、只复测前 N、占比上限优先、偶发/永久分类、未知按偶发、候补排序、延迟/等待实例常量、默认 2 路并发（已存 1 保持 1）、复测超时公式、第二次尝试只限快速偶发失败、超时识别、4 个超时节点 2 路并发约 2 × 复测超时、非法设置回退） |
| app/src/test/java/io/nekohasekai/sagernet/ui/UrlTestRetrySettingsContractTest.kt | +234 / -0 | 7 个契约测试（默认资源（复测并发 2）、布局 ID 与默认隐藏、DataStore/配置页接线与偶发分类/前 N/等实例关闭在延迟前/复测超时与第二次尝试、TestInstance 计数在 close 后递减与 UrlTest 超时覆盖、共用测试路径、复测独立进度与 pending、「准备重试」与 `retryStarted` 接线、四份 locale 字符串（含 `connection_test_retry_preparing`）） |

---

## 拆分说明（成功拆分的 hunk）

- **ConnectionsFragment hunk 1**（resolveAppDisplay 重写 + 流量函数）：按旧文件位置
  拆成两个子 hunk——10 取 resolveAppDisplay 部分（body 0–68，另补尾部上下文
  `}`/空行/`parseChainsList` 三行作锚点），11 取 formatShortSize + buildTrafficText
  部分（body 69–107）。两者均已验证可独立贴上。
- **main_drawer_menu.xml hunk 0**：02 取删 nav_diagnostics 的 4 行，01 取
  nav_connections 取消隐藏 + 换图标。02 因此完整（含 hunk 1 的 diagnostics 移到
  about 组），不再出现 nav_diagnostics 重复。
- **en strings.xml hunk 0**：00 取 app_name/app_name_long 改值 4 行，14 取其后新增的
  24 键移位块。zh 文件无 app_name 改值，hunk 0 整体归 14。

## 混合 hunk（按多数行归属，余部随 hunk 走）

- BalancerSettingsActivity hunk 10/11/12/15：混有 03/05/06/07 的行，整体归 03。
- BalancerBean hunk 0：legacy/sticky/front-landing 字段打包，整体归 03。
- BalancerSettingsActivity hunk 12：另含 sticky 开关联动（persist），随 03 走。
- ConnectionsFragment hunk 3 / hunk 7：同一改动的两个调用点（libcore 路径 / Clash
  路径），整体归 09；chainList() 定义在 06 的 ConnectionChainFormatter.kt 里。
- strings.xml 内容 hunk 16（connections_* 整块 35 键）：整体归 09，内含 11 的
  3 个流量键（connections_item_traffic、connections_detail_traffic、
  connections_status_active）。
- strings.xml 24 键移位块（hunk 0 新增 / hunk 14 删除，同一批键换位置）：
  整体归 14。其中 12 键是分应用智能分流（smart_route_country、smart_country_*、
  status_*），另 12 键是个人资料排序（action_paste、reorder_* 等，port(c) 合并
  带入，与 15 项要求无直接关系，随 14 走）。
- rr_apps_modes 改值：归 14（Root TUN 分应用说明，port(c) 带入，归属未完全确定，
  但与 14 的分应用主题最接近）。
- ConnectionChainFormatterTest.kt：整体归 06（test5 新增 chainList 一节，另 3 节
  port(a) format() 测试随文件走）。

## 不能干净拆分的项（已说明原因，未硬凑）

- **ConnectionsFragment hunk 9（ViewHolder 字段 + bind 重写）**：10、09、11 三组
  的行交错在同一 hunk 内（packageName 字段、traffic 字段、chains.text、
  traffic.text、rule/download/upload 删除彼此相邻，中间无未改动的上下文行隔开；
  且 11 的字段子 hunk 会横跨 10 的 packageName 插入点，单独贴不上）。整体归 10；
  09 的 chains.text、11 的 traffic.text 与 traffic 字段随 hunk 走。
- **item_connection.xml hunk 2（行布局三处替换）**：10（conn_network/package 行）、
  11（conn_traffic 行）、09（conn_chains 行）三组相邻，11 的子 hunk 无尾部上下文
  可锚定（后邻是 09 的删除行），单独贴不上。整体归 10；09 的 conn_chains 行、
  11 的 conn_traffic 行随 hunk 走。
- 上述两处若将来要再拆，需按“补丁应用顺序”算上下文（后贴的补丁要把先贴补丁已
  插入的行当作上下文），本次未做，保持整体归属 + 本表注明。

## 残留（已知、未进补丁）

- `balancer_preferences.xml` 1 行（`app:isPreferenceVisible="false"`，第 15 项
  的开关隐藏）：曾有意排除在补丁集外，v26.12.1 rebase 时因此丢失、26.12.1.2
  死开关可见；2026-12-06 起收进补丁 24，不再是残留。如第 15 项将来要做，
  应先实现功能再决定开关去留。
- TYPE_GROUP + front/landing 开关关闭时，预览仍排除 front/landing 实体而构建不
  排除（.85 预览同样如此，未改动）。
- sticky 诊断（libcore P3）未移植；共享 UID 图标可能显示错的兄弟应用；
  “Play 商店”链头语义未定；字体亮度需真机并排对比。

## 校验结果

- 15 块补丁（00a、00、01–11、13、14）按顺序对全新底包 `git apply --check` 全部通过，
  逐块 `git apply` 成功。
- 全贴后与 test6 树对比：文件数相同（1328 / 1328），仅差上面“残留”里的 1 行。
- 二进制文件：10 个 ic_platform_*.png 删除保留了完整 index 行（git apply 要求），
  已验证可贴上。
- 17 块补丁（00a、00、01–11、13、14、15、16）按顺序对全新底包 `git apply --check`
  全部通过，逐块 `git apply` 成功。
- 17 块全贴后与正式版 26.11.24.2 树对比：文件数相同（1328 / 1328），差异仅 10 个文件：
  9 个正式版身份文件（`.github/workflows/test1-artifact-only.yml`、`Constants.kt`、
  `OwnBoxWidgetProvider.kt`、`OwnBoxWidgets.kt`、`values/strings.xml`、
  `values-zh-rCN/strings.xml`、`shortcuts.xml`、`DashboardManagerTest.kt`、
  `nb4a.properties`——其中 `Constants.kt` 与两个 `strings.xml` 的差异经逐行核对
  仅为 `ce11233b` 的身份 hunk，其余文件仅为身份/版本号改动）+ 上面“残留”里的
  `balancer_preferences.xml` 1 行。
- 18 块补丁（00a、00、01–11、13、14、15、16、17）按顺序对全新底包 `git apply --check`
  全部通过，逐块 `git apply` 成功。
- 18 块全贴后与正式版 26.11.24.3 树对比：文件数相同（1329 / 1329），差异仅上面
  同样的 10 个文件（9 个正式版身份文件 + `balancer_preferences.xml` 1 行残留）；
  其中 `Constants.kt` 与两个 `strings.xml` 的差异仍仅为 `ce11233b` 的身份 hunk，
  `nb4a.properties` 的差异仅为包名/版本号（test1 / 26.11.24-test6 vs fork / 26.11.24.3）。
- 19 块补丁（00a、00、01–11、13、14、15、16、17、18）按顺序对全新底包 `git apply --check`
  全部通过，逐块 `git apply` 成功。
- 19 块全贴后与正式版 26.11.24.4 树对比：文件数相同（1329 / 1329），差异仅上面
  同样的 10 个文件（9 个正式版身份文件 + `balancer_preferences.xml` 1 行残留）；
  其中 `Constants.kt` 与两个 `strings.xml` 的差异仍仅为 `ce11233b` 的身份 hunk，
  `nb4a.properties` 的差异仅为包名/版本号（test1 / 26.11.24-test6 vs fork / 26.11.24.4）。
- 20 块补丁（00a、00、01–11、13、14、15、16、17、18、19）按顺序对全新底包 `git apply --check`
  全部通过，逐块 `git apply` 成功。
- 20 块全贴后与正式版 26.11.24.5 树对比：文件数相同（1329 / 1329），差异仅上面
  同样的 10 个文件（9 个正式版身份文件 + `balancer_preferences.xml` 1 行残留）；
  其中 `Constants.kt` 与两个 `strings.xml` 的差异仍仅为 `ce11233b` 的身份 hunk，
  `nb4a.properties` 的差异仅为包名/版本号（test1 / 26.11.24-test6 vs fork / 26.11.24.5）。

## 校验结果（v26.12.1 底包，2026-12-02）

- 23 块补丁（00a、00b、00c、01–11、13、14、15、16、17、18、19、20、21；00-test-identity
  不在内，正式版不贴）按顺序对全新 v26.12.1 底包逐块 `git apply` 全部成功，无 .rej。
  （注意：第一次按 `git show` 文本模式重生成的补丁文件贴不上——CRLF 的 `\r` 被吃掉、
  PNG 二进制内容丢失；改用 `git show --binary` 二进制模式重生成后全部通过。）
- 23 块全贴后与正式版 26.12.1.1 树（formal `b3687bc6`）对比：文件数相同（1362 / 1362），
  差异仅 9 个正式版身份文件（`.github/workflows/test1-artifact-only.yml`、`Constants.kt`、
  `OwnBoxWidgetProvider.kt`、`OwnBoxWidgets.kt`、`values/strings.xml`、
  `values-zh-rCN/strings.xml`、`shortcuts.xml`、`DashboardManagerTest.kt`、
  `nb4a.properties`）——`balancer_preferences.xml` 1 行残留仍在（第 15 项开关隐藏，有意排除）。
- 底包→正式版 26.12.1.1 规模：118 文件、+9568 / -4693（26.12.1 是 114 文件、+9408 / -4419；
  多出的 4 文件、+160 / -274 即补丁 21 的两文件代码改动 + workflow/nb4a 版本号）。
- 成品 APK（CI run 46867997933）：包名 com.ownbox.fork、应用名 MyBox、versionName 26.12.1.1、
  versionCode 2679、证书 a9094d2f、仅 lib/arm64-v8a/libgojni.so、SHA256
  `3aaa74d8…ef69`（与 CI sha256sums.txt 一致）；`verify_dex.py` 对 26.12.1 为 0 问题
  （305 个改动方法）。修复本身已验证：成品 DEX 里 `renderSubscriptionInfo` /
  `groupTrafficProgress` / `group_traffic_progress` 均为 0 处（对照 26.12.1 成品为 3 / 1 / 1 处），
  恢复的 .85 绑定 `timeStamp2Text` 在位。
- 26.12.1 曾漏掉的 26.11.24.6 订阅卡片修复已由补丁 21 补回（见“21”一节）；上游 .12.1
  底包里仍是新版卡片，不是上游修了。
- 25 块补丁（上 23 块 + 22、23）按顺序对全新 v26.12.1 底包逐块 `git apply` 全部成功
  （2026-12-06 复验）；全贴后与正式版 26.12.1.2 树（formal `684fe250`）对比，
  差异仅上面同样的 9 个正式版身份文件。
- 成品 APK（CI run 47604844893）：包名 com.ownbox.fork、应用名 MyBox、versionName 26.12.1.2、
  versionCode 2680、证书 a9094d2f、仅 lib/arm64-v8a/libgojni.so、SHA256
  `fc4c7679…a3673`（与 CI sha256sums.txt 一致）；`verify_dex.py` 对 26.12.1.1 为 0 问题
  （1270 个改动方法，绝大部分是删字符串/数组引起的资源 ID 重编号与 R8 lambda 重编号）。
  撤销本身已验证：成品 DEX 里 `motionEffectLevel` / `MotionIntensityDialog` /
  `bottom_bar_style` / `motion_effect_level` / `motion_intensity` 均为 0 处
  （对照 26.12.1.1 成品为 3 / 4 / 6 / 1 / 2 处；`bottomBarStyle` 剩 1 处是 StatsBar
  字段名，偏好键已删）；resources.arsc 里底部栏/动效文案（中英）均为 0 处
  （对照旧成品各 1 处）。保留三项在位：`subscriptionUpdateConnectionMode`、
  `appIconSettings` / `AppIconManager`、Android 17 本地网络权限文案。
- 断流门（用户 2026-12-06 要求，代码层面预防性核对）：① 补丁 22、23 只动界面/
  设置/资源文件（Constants/DataStore 各删一行偏好键/字段定义），不碰 bg/fmt/route/
  group/libcore；② 补丁 20 重启路径复核：保存只在「当前在用策略组 + canStop」
  时先写库再单次 reloadService，BaseService.reload 在 Connected/Connecting 时
  stopRunner(true) 重启一次，Suspended 时忽略，无停了不重启/反复重启路径；
  ③ 成品对 26.12.1.1 的 bg/fmt/route/group 包 2889 个共有方法，指令级归一化
  （掩码数值常量）后全部一致，增删均为 0；libgojni.so 大小不变、SINGBOX_VERSION
  不变（哈希不同是 Go 构建不可复现，CI 每轮重编）。

## 校验结果（v26.12.1.25-preview 底包，2026-12-06）

- 26 块补丁（00a、00b、00c、01–11、13–24；00-test-identity 不在内，正式版不贴）
  按顺序对全新 v26.12.1.25-preview 底包（`b4a92bc1`）逐块 `git apply` 全部成功；
  全贴后与正式版 26.12.1.3 树（formal `882bed66`）对比，差异仅 9 个正式版身份
  文件（`.github/workflows/test1-artifact-only.yml`、`Constants.kt`、
  `OwnBoxWidgetProvider.kt`、`OwnBoxWidgets.kt`、`values/strings.xml`、
  `values-zh-rCN/strings.xml`、`shortcuts.xml`、`DashboardManagerTest.kt`、
  `nb4a.properties`）。`balancer_preferences.xml` 残留已由补丁 24 收进补丁集，
  不再有第 10 个差异文件。
- 底包→正式版 26.12.1.3 规模：123 文件、+9459 / -5108（补丁集部分）。
- 构建迭代五轮 CI（失败记录已按用户要求删除，只留成功轮）：① libcore Go 测试
  healthPriority 排序 bug（折进补丁 03）；② 新增单元测试步骤 377 个中 6 失败、
  无详情，给 workflow 加失败 annotation；③ 4 个上游契约测试与 MyBox 有意改动
  冲突，按 .85 行为适配折进补丁 02/03/16，余 2 个 BalancerBeanMigrationTest
  v6 失败，加测试 XML 堆栈 annotation；④ 契约测试全绿，只剩 2 个 v6 migration，
  堆栈显示 KryoConverters.deserialize 抛异常被 Logs.e 的 Libcore
  UnsatisfiedLinkError 掩盖；⑤ 定位根因为 v6 嗅探 `getBuffer()` 抛
  UnsupportedOperationException（Kryo 5.2.1），修复折进补丁 03 后成功。
- 成品 APK（CI run 47620909635）：包名 com.ownbox.fork、应用名 MyBox、
  versionName 26.12.1.3、versionCode 2681、证书 a9094d2f、仅
  lib/arm64-v8a/libgojni.so（42,225,424 字节）、APK 23,392,988 字节、SHA256
  `d44e4bda…eb9ee`（与 CI sha256sums.txt 一致）；`verify_dex.py` 对 26.12.1.2
  为 0 问题（3027 个方法受检，3037 个方法代码变化，源于上游 61 个提交）。
- DEX 标记核对：`motionEffectLevel` / `MotionIntensityDialog` /
  `bottom_bar_style` / `motion_effect_level` / `motion_intensity` /
  `renderSubscriptionInfo` / `groupTrafficProgress` 均为 0 处
  （`bottomBarStyle` 剩 1 处是 StatsBar 字段名，偏好键已删）；
  resources.arsc 里 bottom_bar_style / motion 字符串 0 处。在位：
  `subscriptionUpdateConnectionMode`、`appIconSettings` / `AppIconManager`、
  `timeStamp2Text`（.85 卡片）、`countryMatchMode`、`legacyStrategy`、
  `stickyByApp`；OR 规则拆分在源码 ConfigBuilder 确认
  （domainRulesetSubRule / ipRulesetSubRule 独立子规则，局部变量名不进 DEX）。
- 断流预防检查（代码层面）：补丁增量在 bg/fmt/route/group 只碰预期文件
  （VpnService、ConfigBuilder、BalancerBean、BalancerMemberResolver、
  SmartRouteRules、PerAppRoutePolicy、DirectIpv6DnsPolicy、
  GroupInterfaceAdapter + 对应测试），不碰 BaseService / TrafficLooper / DNS
  引擎；补丁 20 重启路径复读无误（仅在用策略组 + canStop，先写库再单次
  reloadService）；libcore 为上游 alpha.16（SINGBOX_VERSION
  v1.15.0-alpha.16，版本化补丁目录已改名）。上游本轮自带断流卡顿修复与策略
  加固，整树方法一致性对比不适用，只对补丁增量负责。
- 已知限制：BalancerBean v12 降级回 26.12.1.2 读取未验证（旧代码读 v12 预计
  读 legacy + 4 布尔并忽略尾部 countryMatchMode 字符串，未真机验证）；
  preview 底包本身的风险按用户决定承担。未真机测试。

- **26.12.1.4 紧急修复复验（2026-12-06）**：26.12.1.3 真机启动报
  `decode config: dns.rules[5].disable_cache: json: unknown field "disable_cache"`，
  底栏/FAB 不显示判断为启动失败连带/遮挡，未改 UI。根因是补丁 13 的
  `DirectIpv6DnsPolicy` 给 DNS reject 规则发射 route-only 的 `disable_cache`；
  alpha.15 忽略未知字段、alpha.16 严格拒绝。修复折进补丁 13（清
  server/disable_cache/rewrite_ttl/rcode，单测覆盖克隆继承与序列化缺席），
  版本升 26.12.1.4 / 2682，formal `c55b0830`。26 块补丁对全新 .25-preview
  底包重放全部成功，与正式版树仅差 9 个身份文件（workflow、Constants.kt、
  OwnBoxWidgetProvider.kt、OwnBoxWidgets.kt、values/strings.xml、
  values-zh-rCN/strings.xml、shortcuts.xml、DashboardManagerTest.kt、
  nb4a.properties）；底包→补丁集规模 123 文件、+9477 / -5108。CI run
  47628192048 一次成功（libcore、单元测试、APK 自检均过），本周期无失败 run。
  APK 23,393,085 字节，SHA256
  `887cdcbb0b8354e2f5134d431f741553819ea7d43c8aa2972bd04d962b56c2fc`
  （与 CI sha256sums.txt 一致），包名 com.ownbox.fork、应用名 MyBox、
  versionName 26.12.1.4、versionCode 2682、证书 a9094d2f、仅
  lib/arm64-v8a/libgojni.so；`verify_dex.py` 对 26.12.1.3 为 0 findings
  （9 个方法代码变化）；motion/bottom_bar_style/renderSubscriptionInfo 标记
  缺席，subscriptionUpdateConnectionMode/appIconSettings 在场，补丁 24 隐藏行
  与 OR 拆分源码在场。未真机测试，待用户装机确认启动与底栏/FAB 恢复。

- **26.12.1.5 补丁 25/26 复验（2026-12-06）**：用户真机反馈关闭代理后经典底栏
  只剩飞机按钮上半圆，并要求侧边栏「分流连接」放到「自定义路由」下面。补丁 25
  在经典样式下给锚定 StatsBar 的 FAB 容器做反向补偿
  `fabContainer.translationY = -stats.translationY`，StatsBar `onLayout` 无条件
  通知视觉边界变化，底栏显隐/滚动逻辑不动，恢复 .85 完整飞机按钮常驻。补丁 26
  把 `nav_connections` 移到可选 `nav_dashboard` 之前，保证分流连接紧贴代理模式
  卡片（自定义路由）下方，仪表盘仅 Clash API 开启时显示在其后；同步
  DrawerMenuOrderContractTest。版本升 26.12.1.5 / 2683，formal `610fa078`
  （父 `9b24705f`，push-tree VERIFIED 1401 文件）。先派发的仅补丁 25 的 CI run
  47630348393 已取消并在成功后删除；含补丁 25/26 的 CI run 47630865251 成功
  （libcore、单元测试、APK 自检均过）。28 块补丁对全新 .25-preview 底包重放
  全部成功，与正式版树仅差 9 个身份文件（workflow、Constants.kt、
  OwnBoxWidgetProvider.kt、OwnBoxWidgets.kt、values/strings.xml、
  values-zh-rCN/strings.xml、shortcuts.xml、DashboardManagerTest.kt、
  nb4a.properties）；底包→补丁集规模 123 文件、+9494 / -5117。APK
  `~/workspace/ownbox/MyBox-26.12.1.5-arm64-v8a.apk`，23,393,087 字节，SHA256
  `73036c0ada9803de93086664ec3e1c5cc7462281d461a9c7896e3a834e4f7fa0`
  （与 CI sha256sums.txt 一致），包名 com.ownbox.fork、应用名 MyBox、
  versionName 26.12.1.5、versionCode 2683、证书 a9094d2f、仅
  lib/arm64-v8a/libgojni.so（42,225,424 字节）。`verify_dex.py` 对 26.12.1.4：
  0 findings，10 个方法代码变化，类/方法增删 0。DEX 标记：motionEffectLevel /
  MotionIntensityDialog / bottom_bar_style / motion 字符串 / renderSubscriptionInfo /
  groupTrafficProgress 缺席；subscriptionUpdateConnectionMode / appIconSettings /
  AppIconManager 在场；补丁 24 隐藏行与 OR 拆分源码在场。未真机测试，待用户装机
  确认关闭代理后飞机按钮完整常驻、连接后底栏正常、侧边栏顺序正确。

- **26.12.1.6 补丁 27 复验（2026-12-06）**：用户反馈底栏/FAB 滑动不丝滑并补充
  参考 NekoBoxForAndroid 1.4.2-rev-24。补丁 27 单一 ValueAnimator 进度
  （显示 240ms、隐藏 200ms、FastOutSlowIn）一体平移底栏与 FAB，Connecting/
  Stopping 保持目标，Behavior 滑动与 FAB 缩放禁用，supersede 补丁 25 运动
  模型；采纳/未采纳清单见补丁 27 一节。版本升 26.12.1.6 / 2684，formal
  `875ae7fc`（父 `8214d936`，push-tree VERIFIED 1403 文件）。首轮 CI run
  47644317884（head `8214d936`）单测步编译失败：StatsBar 重复
  onAttachedToWindow、MainActivity bottomGapPx Int/Float 类型错误；合并修复
  折进补丁 27 后 CI run 47645014122 成功（libcore、单元测试含新增
  BottomBarMotionTest、APK 自检均过），失败 run 已删除，本周期只留成功轮。
  29 块补丁对全新 .25-preview 底包重放全部成功，与正式版树仅差 9 个身份
  文件；底包→补丁集规模 125 文件、+9951 / -5302。APK
  `~/workspace/ownbox/MyBox-26.12.1.6-arm64-v8a.apk`，23,393,224 字节，SHA256
  `e4b257a72f0105df5b35b9b8d8ffa08d1ea6dbf86d920bca474e4970a41409db`
  （与 CI sha256sums.txt 一致），包名 com.ownbox.fork、应用名 MyBox、
  versionName 26.12.1.6、versionCode 2684、证书 a9094d2f、仅
  lib/arm64-v8a/libgojni.so。`verify_dex.py` 对 26.12.1.5：0 findings，
  BottomBarMotion 在场、StatsBar$Transition 已删。DEX 标记：motionIntensity /
  expandFromButton / commitVisible / commitHidden 缺席；
  subscriptionUpdateConnectionMode / balancerLearnFromConnections 在场。
  未真机测试，待用户装机验收一体滑动与切换不跳。

- **26.12.1.7 补丁 28 复验（2026-12-06）**：用户录屏反馈上下滑抖动与连接中
  切换抖动。补丁 28 滚动迟滞（隐藏 32dp/显示 20dp/fling 显示 40dp/400ms
  方向锁/64dp 破锁/到顶与不可滚动强制显示）+ 切换锁定（Stopping 进窗、
  Stopped/Idle 保持、6000ms 超时、手动停止豁免）+ 内容冻结 + 几何固定 +
  测试去重；短列表（不足一屏/正好一屏）底栏常驻、数据变短立即恢复。版本升
  26.12.1.7 / 2685，formal `2cd1f0ae`（父 `875ae7fc`，push-tree VERIFIED
  1403 文件）。CI run 47647883188 成功（libcore、单元测试含补丁 28 新增用例、APK 自检均过），本周期无失败 run，无需删除。30 块补丁对全新 .25-preview
  底包重放全部成功，与正式版树仅差 9 个身份文件；底包→补丁集规模 125 文件、
  +10496 / -5380。APK `~/workspace/ownbox/MyBox-26.12.1.7-arm64-v8a.apk`，
  23,396,847 字节，SHA256 `0ae398ea462c535f226a501f7480f43ac7b75d013c6f0cfc2776e146b13f8c85`（与 CI sha256sums.txt 一致），包名
  com.ownbox.fork、应用名 MyBox、versionName 26.12.1.7、versionCode 2685、
  证书 a9094d2f、仅 lib/arm64-v8a/libgojni.so。`verify_dex.py` 对 26.12.1.6：
  0 findings（174 个变更方法检查干净），BottomBarMotion$ScrollState/ScrollResult 与切换锁方法在场；DEX 标记 motionIntensity / expandFromButton / commitVisible / commitHidden / motion_effect_level / bottom_bar_style / renderSubscriptionInfo / groupTrafficProgress 缺席，subscriptionUpdateConnectionMode / balancerLearnFromConnections 在场。未真机测试，待用户装机验收上下滑不抖、切换不抖、短列表常驻。

- **26.12.1.8 补丁 29 复验（2026-12-06，补丁库同步）**：用户反馈 26.12.1.7
  上滑再下滑仍抖，其他 AI 直接提交 formal `2b94ef63`（父 `2cd1f0ae`）出
  26.12.1.8 / 2686，CI run 47651196441 成功。补丁 29 从该提交 diff 补录
  （4 代码文件 +78 / -46；workflow/nb4a 版本身份不进补丁）：FAB 容器解锚
  底栏、固定 bottom-gravity 凹槽位、translationY 只随同一进度，supersede
  补丁 27 锚定定位，补丁 28 迟滞/切换锁定/短列表常驻不变。本地正式树已同步
  至 `2b94ef63` 状态（6 文件逐文件增删行数与远端提交一致）。31 块补丁对全新
  .25-preview 底包逐块 `git apply --check` 后贴上全部成功，与正式版树仅差
  9 个身份文件（workflow、Constants.kt、OwnBoxWidgetProvider.kt、
  OwnBoxWidgets.kt、values/strings.xml、values-zh-rCN/strings.xml、
  shortcuts.xml、DashboardManagerTest.kt、nb4a.properties），集合未变；
  底包→补丁集规模 125 文件、+10522 / -5373。未重建 APK（.8 已由 CI 构建，
  用户已有）；未真机测试，待用户验收反向滑动不抖。

## 校验结果（v26.12.1.27-preview 底包，2026-12-07）

- 31 块补丁（00a、00b、00c、01–11、13–29；00-test-identity 不在内，正式版不贴）
  按顺序对全新 v26.12.1.27-preview 底包（`3eebbc85`）逐块 `git apply --check` → `git apply`，
  **全部成功，零冲突、零 .rej**；本轮补丁内容唯一的改动是 09 的版本化目录名
  alpha.16 → alpha.17（8 处路径行），没有任何 hunk 需要改编。
- 全贴后与正式版 26.12.1.9 树（formal `4e9e342b`）对比（2026-12-07 Muse 独立
  重放复验）：差 9 个正式版身份文件（`.github/workflows/test1-artifact-only.yml`、
  `Constants.kt`、`OwnBoxWidgetProvider.kt`、`OwnBoxWidgets.kt`、`values/strings.xml`、
  `values-zh-rCN/strings.xml`、`shortcuts.xml`、`DashboardManagerTest.kt`、
  `nb4a.properties`，逐文件核对均为包名/应用名/版本身份改动）**外加**
  `.github/workflows/preview.yml`、`release.yml` 两个文件——上游 .27 的 action
  版本上抬（setup-go v7、setup-gradle v6、action-gh-release v3）因 GitHub App 无
  workflows 权限未进 formal，formal 里仍是 .25 的旧版本号（各 3 行），与出包无关。
  身份文件集合与 .25-preview 那轮一致，差异集合多这 2 个 workflow。
- 底包→补丁集规模：125 文件、+10522 / -5373（与 .25 那轮相同）；
  底包→正式版树规模：133 文件、+10821 / -5392（补丁集 + 9 个身份文件 +
  preview/release 两 workflow 的版本回退）。
- **libcore 对 alpha.17 的验证（本地，2026-12-07）**：两个版本化补丁对
  SagerNet/sing-box `v1.15.0-alpha.17`（`fcb5e9c`）`git apply --check` 均通过；
  贴补丁 + 装入 2 个回归测试后，`go test ./adapter ./experimental/clashapi ./route`
  全部 ok（0.02s 级）；`libcore` 在 alpha.17 下 `go mod tidy` + `go build ./...` 通过，
  `go test ./protocol/appsticky ./protocol/autoselect ./protocol/loadbalance ./protocol/urltest`
  全部 ok（urltest 10.5s）。即 alpha.17 的依赖上抬不需要改 libcore 或两个补丁。
- 正式版 APK：CI run **47678144990** 成功（head `4e9e342b`；LibCore alpha.17、
  `app:testPreviewDebugUnitTest`、APK 自检均过），artifact `MyBox-26.12.1.9-arm64-v8a`
  （id 16000410836）。APK 23,446,432 字节，SHA256
  `a454f21a5b7369d0c1c97e8eef9cc5402e4e74f535f266698c380c465d5d4cdb`（与 CI 的
  sha256sums.txt 一致），包名 com.ownbox.fork、LABEL MyBox、versionName 26.12.1.9、
  versionCode 2687、证书 a9094d2f…616bf、仅 lib/arm64-v8a/libgojni.so（42,353,168 字节）。
  DEX/资源抽查：motionEffectLevel / MotionIntensityDialog / bottom_bar_style /
  motion_effect_level / motion_intensity / renderSubscriptionInfo /
  groupTrafficProgress 均 0；subscriptionUpdateConnectionMode、appIconSettings /
  AppIconManager、timeStamp2Text、countryMatchMode、legacyStrategy、stickyByApp、
  BottomBarMotion、fabTranslationY 均在位；AndroidManifest 无 com.ownbox.app / 26.12.1.27。
- 首轮 CI run 47676838644 失败（`Unexpected package (com.ownbox.app)`）：rebase 提交把上游
  `nb4a.properties` 带进了正式版，`4e9e342b` 已修正；失败轮已按惯例删除，只留成功轮。
- 工作流残余：使用时用户已把 `.github/workflows/test1-artifact-only.yml` 升到
  26.12.1.9 / 2687（`3b096681`，9 行）；该文件第 5 行的底包注释仍写
  v26.12.1.25-preview（b4a92bc1），纯注释、不影响构建。`preview.yml` / `release.yml`
  的上游 dependabot 版本上抬因 App 无 `workflows` 权限未推，与出包无关。
- 未真机测试，待用户装机验收。

## 校验结果（26.12.1.12，2026-12-09）

- **全量重放**：在 v26.12.1.27-preview 底包（`3eebbc85`）的全新工作树上，按
  `00a → 00b → 00c → 01 → 02 → 03 → 04 → 05 → 06 → 07 → 08 → 09 → 10 → 11 → 13 → 14
  → 15 → 16 → 17 → 18 → 19 → 20 → 21 → 22 → 23 → 24 → 25 → 26 → 27 → 28 → 29
  → 30` 顺序（正式版不贴 00）逐块 `git apply --check` + `git apply`，
  **32 块全部干净贴上、零冲突、零 .rej**（补丁 30 为 .12 最终版单块，
  2026-12-09 整理时对全新底包独立重放复验；底包→补丁集规模 133 文件、
  +12249 / -5380）。
- **树对比**：重放树 vs `formal` HEAD（`0daaf0d6`，26.12.1.12 / 2690）逐文件对比仅差：
  `.github/workflows/preview.yml`、`release.yml`（上游 action 版本上抬，App 无 workflows
  权限未推）、`.github/workflows/test1-artifact-only.yml`（只在 formal 的正式版构建工作流）、
  以及 8 个正式版身份文件（`Constants.kt`、`OwnBoxWidgetProvider.kt`、`OwnBoxWidgets.kt`、
  `shortcuts.xml`、`values/strings.xml`、`values-zh-rCN/strings.xml`、
  `DashboardManagerTest.kt` 里的 `com.ownbox.app`→`com.ownbox.fork`、`nb4a.properties`）。
  逐条核过：字符串两处差异只有 OwnBox→MyBox 改名，补丁 30 新增的 `route_node_*` 键两边一致。
- **本地编译不可用**：本机环境没有 Android 构建环境，编译与单测以 CI 为准。
- 正式版 APK：CI run **48249773276** 成功（head `0daaf0d6`，即代码 `5b175078` + 工作流期望
  26.12.1.12 / 2690；`Build LibCore` / `Run unit tests`（`app:testPreviewDebugUnitTest`，
  含本文新增的 RouteNodeHealthTest）/ 签名与 APK 自检全过），artifact
  `MyBox-26.12.1.12-arm64-v8a`（id 16258514450）。APK 23,478,013 字节，
  SHA256 `5a82d37e24d029232bbd62624d1a6d66aa8647571c535878b9fe401b2c0a98c8`
  （与 CI 的 sha256sums.txt 一致），本地 `downloads/MyBox-26.12.1.12-arm64-v8a.apk`。
  独立核对：manifest 里只有 `com.ownbox.fork`（无 com.ownbox.app）、versionName
  26.12.1.12、versionCode 2690；证书 CN=OwnBox Personal，SHA256
  `a9094d2fa0f54b4f35bbf9e86feb7a9a419b832894b21ef45bdcaff7838616bf`；只有
  `lib/arm64-v8a/libgojni.so`（42,353,168 字节）；`classes.dex` + `classes2.dex`。
  DEX/资源抽查：`route-warning-v2`、`route_node_health_last_alerted`、
  `manualRouteNodeCheck`、`bindHealthRows`、`updateHealthMenu`、`alertedSignature`、
  `isRouteNodeResultCurrent` 均在；旧的 `bindHealthSwitch` 已消失；resources.arsc 里
  `route_health_banner_row`、`route_node_health_off_hint`、
  `route_node_notification_channel_desc` 在、`route_health_switch` 已不在。
- 未真机测试，待用户装机验收（重点：告警条逐行点进编辑；⋮ 里开关 + 工具栏闪电；
  切后台再回来看结果还在且不重弹；节点断掉时能收到会响的通知）。

## 校验结果（26.12.1.13，2026-12-09）

- **全量重放**：在 v26.12.1.27-preview 底包（`3eebbc85`）的全新工作树上，按
  `00a → 00b → 00c → 01 → 02 → 03 → 04 → 05 → 06 → 07 → 08 → 09 → 10 → 11 → 13 → 14
  → 15 → 16 → 17 → 18 → 19 → 20 → 21 → 22 → 23 → 24 → 25 → 26 → 27 → 28 → 29
  → 30 → 31` 顺序（正式版不贴 00）逐块 `git apply --check` + `git apply`，
  **33 块全部干净贴上、零冲突、零 .rej**（补丁 31 是本轮新增，末位）。
  底包→补丁集规模 136 文件、+12409 / -5391。
- **树对比**：重放树 vs `formal` HEAD（`27c8e94c`，= 代码 `6a67aa93` + 用户推的
  工作流期望 26.12.1.13 / 2691）逐文件对比仅差 11 个文件：
  `.github/workflows/preview.yml`、`release.yml`（上游 action 版本上抬，App 无
  workflows 权限未推）、`.github/workflows/test1-artifact-only.yml`（只在 formal 的
  正式版构建工作流），以及 8 个正式版身份文件（`Constants.kt`、
  `OwnBoxWidgetProvider.kt`、`OwnBoxWidgets.kt`、`shortcuts.xml`、
  `values/strings.xml`、`values-zh-rCN/strings.xml`、`DashboardManagerTest.kt`
  里的 `com.ownbox.app`→`com.ownbox.fork`、`nb4a.properties`）。逐条核过：两个
  strings 的差异只有 MyBox↔OwnBox 改名与 widget/lan_sharing 等身份文案，
  代码文件（ConfigBuilder / NetworkIPv6Detector / 两个测试）零差异。
- **本地编译不可用**：本机环境没有 Android 构建环境，编译与单测以 CI 为准。
- 正式版 APK：CI run **48287954491** 成功（head `27c8e94c`，即代码 `6a67aa93` + 用户推的
  工作流期望 26.12.1.13 / 2691；`Run versioned sing-box patch regression tests`、
  `Run libcore Go tests`、`Build LibCore`、`Run unit tests`
  （`app:testPreviewDebugUnitTest`，含本补丁新增的 `DirectIpv6PolicyWiringTest` 与
  `choosePhysicalCapabilities` 用例，BUILD SUCCESSFUL 1m43s）、签名与 APK 自检全过），
  artifact `MyBox-26.12.1.13-arm64-v8a`。APK 23,478,404 字节，SHA256
  `1903ce3d4661e02704a8e919530fdb46b4cb75d98408053d662a6bbfaa0802a6`
  （与 CI 的 sha256sums.txt 一致），本地 `downloads/MyBox-26.12.1.13-arm64-v8a.apk`。
  独立核对（本机无 aapt/androguard，自带 AXML/DEX 解析脚本）：manifest 只有
  `com.ownbox.fork`（无 `com.ownbox.app`、无 `MyBoxTest`）、versionName 26.12.1.13、
  versionCode 2691；证书 CN=OwnBox Personal，SHA256
  `a9094d2fa0f54b4f35bbf9e86feb7a9a419b832894b21ef45bdcaff7838616bf`；只有
  `lib/arm64-v8a/libgojni.so`，`classes.dex` + `classes2.dex`。DEX 抽查：
  `choosePhysicalCapabilities`、`isPhysicalNetworkCapabilities`、`NetworkIPv6Detector`、
  `getAllNetworks` 均在（新回退扫描已进包）；CI 侧 aapt 报
  `label=MyBox versionName=26.12.1.13 versionCode=2691 ABI=arm64-v8a`。
- 未真机测试，待用户装机验收（重点：IPv6 节点（服务器域名只有 AAAA）顶部闪电
  测速应能出正常延迟，「不可用」消失；`:bg` 握手/上网照旧）。

## 校验结果（26.12.1.14，2026-12-10）

- **全量重放**：在 v26.12.1.27-preview 底包（`3eebbc85`）的全新工作树上，按
  `00a → 00b → 00c → 01 → 02 → 03 → 04 → 05 → 06 → 07 → 08 → 09 → 10 → 11 → 13 → 14
  → 15 → 16 → 17 → 18 → 19 → 20 → 21 → 22 → 23 → 24 → 25 → 26 → 27 → 28 → 29
  → 30 → 31 → 33` 顺序（正式版不贴 00；无 32 号）逐块 `git apply --check` +
  `git apply`，**34 块全部干净贴上、零冲突、零 .rej**（补丁 33 是本轮新增，末位）。
  底包→补丁集规模 136 文件、+12550 / -5391。
- **树对比**：重放树 vs `formal` HEAD（`40aad30b`，26.12.1.14 / 2692，代码与
  workflow 期望同一提交）逐文件对比仅差 11 个文件：
  `.github/workflows/preview.yml`、`release.yml`（上游 action 版本上抬，App 无
  workflows 权限未推）、`.github/workflows/test1-artifact-only.yml`（只在 formal 的
  正式版构建工作流），以及 8 个正式版身份文件（`Constants.kt`、
  `OwnBoxWidgetProvider.kt`、`OwnBoxWidgets.kt`、`shortcuts.xml`、
  `values/strings.xml`、`values-zh-rCN/strings.xml`、`DashboardManagerTest.kt`
  里的 `com.ownbox.app`→`com.ownbox.fork`、`nb4a.properties`）。代码文件
  （RouteNodeHealth / RouteNodeHealthTest）零差异。
- **本地编译不可用**：本机环境没有 Android 构建环境，编译与单测以 CI 为准。
- 正式版 APK：CI run **48503590067** 成功（head `40aad30b`），artifact
  `MyBox-26.12.1.14-arm64-v8a`（id 16383150342）。APK 23,481,174 字节，SHA256
  `e46f58e9cc90dd72e7f5e5c35b04a41981788e96a6ab5424fe8c2bb1f2a71fc2`
  （Muse 独立下载 artifact 核对，与 CI 的 sha256sums.txt 一致），本地
  `downloads/MyBox-26.12.1.14-arm64-v8a.apk`。独立核对：manifest 含
  `com.ownbox.fork`、versionName 26.12.1.14；DEX 含 `com.ownbox.fork`（无
  `com.ownbox.app`、无 `MyBoxTest`）、`routeNodeConfirmRetryDelays`、
  `route-warning-v2`；证书 CN=OwnBox Personal，SHA256
  `a9094d2fa0f54b4f35bbf9e86feb7a9a419b832894b21ef45bdcaff7838616bf`；只有
  `lib/arm64-v8a/libgojni.so`，`classes.dex` + `classes2.dex`。
- 未真机测试，待用户装机验收（重点：节点偶发单次失败不再误报红/误通知；
  本机网络异常时不标红；熄屏期间不探测、亮屏后补测；真故障仍能收到通知）。

## 校验结果（26.12.1.15，2026-12-11）

- **全量重放**：在 v26.12.1.27-preview 底包（`3eebbc85`）的全新工作树上，按
  `00a → 00b → 00c → 01 → 02 → 03 → 04 → 05 → 06 → 07 → 08 → 09 → 10 → 11 → 13 → 14
  → 15 → 16 → 17 → 18 → 19 → 20 → 21 → 22 → 23 → 24 → 25 → 26 → 27 → 28 → 29
  → 30 → 31 → 33 → 34` 顺序（正式版不贴 00；无 32 号）逐块 `git apply --check` +
  `git apply`，**35 块全部干净贴上、零冲突、零 .rej**（补丁 34 是本轮新增，末位）。
  底包→补丁集规模 136 文件、+12832 / -5391。
- **树对比**：重放树 vs `formal` HEAD（`2670024c`，26.12.1.15 / 2693，代码与
  workflow 期望同一提交）逐文件对比仅差 11 个文件：
  `.github/workflows/preview.yml`、`release.yml`（上游 action 版本上抬，App 无
  workflows 权限未推）、`.github/workflows/test1-artifact-only.yml`（只在 formal 的
  正式版构建工作流），以及 8 个正式版身份文件（`Constants.kt`、
  `OwnBoxWidgetProvider.kt`、`OwnBoxWidgets.kt`、`shortcuts.xml`、
  `values/strings.xml`、`values-zh-rCN/strings.xml`、`DashboardManagerTest.kt`
  里的 `com.ownbox.app`→`com.ownbox.fork`、`nb4a.properties`）。代码文件零差异。
- **本地编译不可用**：本机环境没有 Android 构建环境，编译与单测以 CI 为准。
- 正式版 APK：CI run **48578678094** 成功（head `2670024c`），artifact
  `MyBox-26.12.1.15-arm64-v8a`（id 16422610840）。APK 23,485,301 字节，SHA256
  `b59e1b5a076d80d97982ab672bcca28eea44c7a1f610e920e32d4d193a270284`
  （Muse 独立下载 artifact 核对，与 CI 的 sha256sums.txt 一致），本地
  `downloads/MyBox-26.12.1.15-arm64-v8a.apk`。独立核对：manifest 含
  `com.ownbox.fork`、versionName 26.12.1.15；DEX 含 `com.ownbox.fork`（无
  `com.ownbox.app`、无 `MyBoxTest`）、`RouteNodeTrafficWatch`、`routeNodeBackoffMs`；
  证书 CN=OwnBox Personal，SHA256
  `a9094d2fa0f54b4f35bbf9e86feb7a9a419b832894b21ef45bdcaff7838616bf`；只有
  `lib/arm64-v8a/libgojni.so`，`classes.dex` + `classes2.dex`。
- 未真机测试，待用户装机验收（重点：在用节点真卡死时能测出并通知；没在用的
  备用路由挂了只标红不通知；正常上网时零探测不误报；切网络后只测近期用过的节点）。

## 校验结果（26.12.1.16，2026-12-12）

- **全量重放**：在 v26.12.1.27-preview 底包（`3eebbc85`）的全新工作树上，按
  `00a → 00b → 00c → 01 → 02 → 03 → 04 → 05 → 06 → 07 → 08 → 09 → 10 → 11 → 13 → 14
  → 15 → 16 → 17 → 18 → 19 → 20 → 21 → 22 → 23 → 24 → 25 → 26 → 27 → 28 → 29
  → 30 → 31 → 33 → 34 → 35` 顺序（正式版不贴 00；无 32 号）逐块 `git apply --check` +
  `git apply`，**36 块全部干净贴上、零冲突、零 .rej**（补丁 35 是本轮新增，末位）。
  底包→补丁集规模 136 文件、+12936 / -5391。
- **树对比**：重放树 vs `formal` HEAD（`c2302af2`，26.12.1.16 / 2694；代码 `8bdd2c8f`，
  workflow 期望单独提交）逐文件对比仅差 11 个文件：`.github/workflows/preview.yml`、
  `release.yml`（上游 action 版本上抬，App 无 workflows 权限未推）、
  `.github/workflows/test1-artifact-only.yml`（只在 formal 的正式版构建工作流），以及
  8 个正式版身份文件（`Constants.kt`、`OwnBoxWidgetProvider.kt`、`OwnBoxWidgets.kt`、
  `shortcuts.xml`、`values/strings.xml`、`values-zh-rCN/strings.xml`、
  `DashboardManagerTest.kt` 里的 `com.ownbox.app`→`com.ownbox.fork`、`nb4a.properties`）。
  代码文件零差异；两个 strings 的差异只有 OwnBox→MyBox 改名（新键
  `route_node_checking_keep_rows` 两边都在）。
- **身份文件推送路径**：本 GitHub App 与保险库 `GITHUB_WORKFLOW_TOKEN` 都不能用
  `git push` 带 `.github/workflows/` 改动（`refusing to allow a GitHub App to create or
  update workflow … without workflows permission`），但 `GITHUB_WORKFLOW_TOKEN` 有
  contents 写 workflow 权限，本轮改用 Contents API（`PUT
  /repos/Z1Y2Y/OwnBoxForAndroid/contents/.github/workflows/test1-artifact-only.yml`）
  成功提交 `c2302af2`（200）。之后 `gh workflow run` 不认只在非默认分支的工作流，
  改用 `gh api -X POST …/actions/workflows/test1-artifact-only.yml/dispatches -f ref=formal`
  触发。
- **本地编译不可用**：本机环境没有 Android 构建环境，编译与单测以 CI 为准。
- 正式版 APK：CI run **48930619521** 成功（head `c2302af2`；`Build LibCore`、`Run unit
  tests`（`app:testPreviewDebugUnitTest`，含本轮新增的两个 RouteNodeHealthTest 用例，
  BUILD SUCCESSFUL 2m16s）、签名与 APK 自检全过），artifact
  `MyBox-26.12.1.16-arm64-v8a`（id 16597164797）。APK 23,486,670 字节，SHA256
  `fdc46c9a22282eea16b658251f3ce2d61db29c39a0871fdb384e8ae2032add1e`
  （与 CI 的 sha256sums.txt 一致），本地 `downloads/MyBox-26.12.1.16-arm64-v8a.apk`。
  独立核对（自带 AXML/DEX 解析脚本 `tmp/apk_verify.py`）：manifest 包名
  `com.ownbox.fork`、versionName 26.12.1.16、versionCode 2694、minSdk 21 / targetSdk 35；
  CI 侧 aapt 报 `label=MyBox versionName=26.12.1.16 versionCode=2694 ABI=arm64-v8a`；
  DEX 含 `route_node_checking_keep_rows`、`routeNodeEditRetestIds`、
  `keepDecidedResultDuringProbe`、`suppressHealthDialogOnce`，旧 `routeNodeOutboundIds`
  已消失，`com.ownbox.app` / `MyBoxTest` 均无；resources.arsc 含
  `route_node_checking_keep_rows`；证书 CN=OwnBox Personal，SHA256
  `a9094d2fa0f54b4f35bbf9e86feb7a9a419b832894b21ef45bdcaff7838616bf`；只有
  `lib/arm64-v8a/libgojni.so`（42,353,168 字节），`classes.dex` + `classes2.dex`。
- 未真机测试，待用户装机验收（重点：截图里 4 条规则共用同一个失效节点时，改完一条
  返回后另外几条仍在告警条里逐行可点、探测期间也不消失；连续改几条不再每次弹模态框；
  改完指向健康节点的那条不再标红）。

## 校验结果（26.12.12，2026-12-13）

- formal HEAD `41fc21cb`（“rebase 26.12.12/2695: follow upstream v26.12.12 (sing-box v1.15.0-beta.1), replay 36 patches”，
  父提交 26.12.1.16 `c2302af2`，非强推）；`git diff v26.12.12 41fc21cb -- nb4a.properties` 只有
  `PACKAGE_NAME=com.ownbox.fork` 一行（VERSION_NAME 上游已是 26.12.12，VERSION_CODE 632 保留上游、
  SINGBOX_VERSION 保留上游 v1.15.0-beta.1）。
- 规模：底包 → formal 142 文件 +14422 / -6385（含身份文件与 test1 workflow；preview.yml / release.yml 保留
  formal 版本的 action 版本号）。
- **最严校验**：全新 v26.12.12 副本按顺序 `git apply` 36 块补丁（不含 00）后与 rebase 树 `diff -r`，仅差 7 个
  正式版身份文件（Constants.kt、OwnBoxWidgetProvider.kt、values/strings.xml、values-zh-rCN/strings.xml、
  shortcuts.xml、DashboardManagerTest.kt、nb4a.properties）+ 3 个 workflow 文件（test1-artifact-only.yml、
  preview.yml、release.yml）。
- 换底包前核对：旧补丁集贴到 `3eebbc85` 后与 26.12.1.16 formal（`c2302af2`）树对比，仅差身份文件与 workflow，
  确认 30–35 号（含 35）formal 提交都已在补丁集里。
- 本地先验：官方 sing-box v1.15.0-beta.1 上 `test_patches.sh`（./adapter ./experimental/clashapi ./route）全过；
  libcore `go build ./...`、`go test ./protocol/{appsticky,autoselect,loadbalance,urltest}` 全过（Go 1.26.12）。
- CI：Formal Artifact Only run `49056568038`（一次通过：versioned patch 回归、libcore Go 测试、
  `app:testPreviewDebugUnitTest`、签名/身份/ABI 自检），artifact `16651748900`
  `MyBox-26.12.12-arm64-v8a`，APK 26116882 字节，sha256
  `daf525d8de8107c6b142c7035bb376f9163dae0b472d0af6ff286af0a7210e17`（与 sha256sums.txt 一致）。

## 41-utls-fingerprint-compat.patch（26.12.12.3 / 2700，上游 b1490e6d）

uTLS 指纹兼容：按 TLS 类型处理 fp=unsafe，未知指纹在自动组中隔离（libcore utls_compat.go + box.go 钩子 + 测试）。未移植：流量统计 XML（我们的布局无该问题）。

| 文件 | + / - |
|---|---|
| libcore/box.go | 1/0 |
| libcore/utls_compat.go | 93/0 |
| libcore/utls_compat_test.go | 67/0 |

## 42-base64-vless-import.patch（26.12.12.3 / 2700，上游 9443b0ff）

Base64 编码的 VLESS 节点导入 + 兼容测试。

| 文件 | + / - |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/fmt/v2ray/V2RayFmt.kt | 52/0 |
| app/src/test/java/io/nekohasekai/sagernet/fmt/v2ray/VLESSRealityFmtTest.kt | 60/0 |

## 43-sing-box-beta6.patch（26.12.12.3 / 2700，上游 7d35179b 43326beb 2271e424 6823f0c1）

内核 sing-box v1.15.0-beta.1 → beta.6：libcore go.mod、legacy TLS fragment 迁移、autoselect/VLESS IPOnly、urltest/loadbalance/autoselect OutboundReference、WireGuard peer、版本化 sing-box 补丁目录改为 beta.6 并在 beta.6 上重新生成。保留我们的 appsticky（sticky_by_app）。未移植：测速/上传统计 UI、路由编辑器 route_only/新嗅探 UI、remote_rules 托管缓存、autoselect site-memory。注意：nb4a.properties 的 SINGBOX_VERSION=v1.15.0-beta.6 不在补丁里（随身份/版本文件处理）。

| 文件 | + / - |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/fmt/ConfigBuilder.kt | 18/8 |
| app/src/main/java/io/nekohasekai/sagernet/fmt/wireguard/WireGuardFmt.kt | 0/1 |
| app/src/main/java/moe/matsuri/nb4a/SingBoxOptions.java | 3/0 |
| app/src/test/java/io/nekohasekai/sagernet/fmt/ConfigBuilderWireGuardTest.kt | 17/0 |
| app/src/test/java/io/nekohasekai/sagernet/fmt/wireguard/WireGuardFmtTest.kt | 6/2 |
| buildScript/lib/core/patches/{v1.15.0-beta.1 | 6/6 |
| buildScript/lib/core/patches/{v1.15.0-beta.1 | 0/0 |
| buildScript/lib/core/patches/{v1.15.0-beta.1 | 2/2 |
| buildScript/lib/core/patches/{v1.15.0-beta.1 | 3/3 |
| libcore/box.go | 146/40 |
| libcore/go.mod | 18/14 |
| libcore/outbound_sanitize_test.go | 173/17 |
| libcore/protocol/autoselect/helpers_test.go | 19/2 |
| libcore/protocol/autoselect/options.go | 27/22 |
| libcore/protocol/autoselect/outbound.go | 151/47 |
| libcore/protocol/autoselect/outbound_test.go | 21/14 |
| libcore/protocol/autoselect/persist_and_race_test.go | 5/5 |
| libcore/protocol/autoselect/probe_test.go | 12/12 |
| libcore/protocol/autoselect/route_integration_test.go | 36/4 |
| libcore/protocol/autoselect/scorer_test.go | 15/15 |
| libcore/protocol/autoselect/sticky_by_app_test.go | 2/2 |
| libcore/protocol/loadbalance/outbound.go | 24/18 |
| libcore/protocol/urltest/outbound.go | 37/13 |
| libcore/protocol/vless/outbound.go | 7/0 |
| libcore/protocol/vless/route_only_test.go | 31/0 |
| libcore/protocol/vless/xhttp/client.go | 10/5 |
| libcore/protocol/vless/xhttp/options.go | 1/1 |
| libcore/route_compat_test.go | 25/0 |
| libcore/sniff_override.go | 15/1 |
| libcore/sniff_override_test.go | 67/0 |
| libcore/toolbox_route_trace.go | 17/1 |
| libcore/toolbox_stage4_test.go | 82/3 |
| libcore/utls_compat.go | 21/19 |
| libcore/utls_compat_test.go | 4/5 |
| libcore/wireguard_config_test.go | 288/10 |

## 44-pure-ip-rule-sets.patch（26.12.12.3 / 2700，上游 255ca59b）

识别纯 IP 规则集，不放进 dns.rules；InspectRuleSetKind 去掉上游托管远程缓存分支，沿用我们的 externalAssetsPath/srs 缓存命名。

| 文件 | + / - |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/route/RuleSetCatalog.kt | 9/7 |
| app/src/main/java/io/nekohasekai/sagernet/route/RuleSets.kt | 72/5 |
| app/src/test/java/io/nekohasekai/sagernet/route/RuleSetLocalAndCacheTest.kt | 61/0 |
| libcore/box.go | 1/0 |
| libcore/ruleset_kind.go | 294/0 |
| libcore/ruleset_kind_test.go | 314/0 |

## 45-protocol-hy2-reality-anytls-masque.patch（26.12.12.3 / 2700，上游 11f643df 4a640f64 967bb281）

协议修复：Hy2 证书指纹获取/锁定保护、严格订阅解析与事务式更新、beta.5 引用校验、Reality/AnyTLS 解析、官方 MASQUE 客户端。判断：保留我们宽松的路由规则缺失目标处理（跳过+提示/回退），不采用上游 fail-closed；链/前置严格校验保留。未移植：托管规则缓存、LatencyPanel 旋转修复、公共规则缓存复用。

| 文件 | + / - |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/SagerNet.kt | 4/0 |
| app/src/main/java/io/nekohasekai/sagernet/database/DataStore.kt | 10/1 |
| app/src/main/java/io/nekohasekai/sagernet/database/DatabaseOpen.kt | 77/0 |
| app/src/main/java/io/nekohasekai/sagernet/database/RestoreGuard.kt | 117/0 |
| app/src/main/java/io/nekohasekai/sagernet/database/SagerDatabase.kt | 11/48 |
| app/src/main/java/io/nekohasekai/sagernet/database/preference/PublicDatabase.kt | 4/37 |
| app/src/main/java/io/nekohasekai/sagernet/fmt/ConfigBuilder.kt | 44/24 |
| app/src/main/java/io/nekohasekai/sagernet/fmt/MasqueClient.kt | 42/0 |
| app/src/main/java/io/nekohasekai/sagernet/fmt/hysteria/Hy2PinPolicy.java | 155/0 |
| app/src/main/java/io/nekohasekai/sagernet/fmt/hysteria/HysteriaBean.java | 36/1 |
| app/src/main/java/io/nekohasekai/sagernet/fmt/hysteria/HysteriaFmt.kt | 22/3 |
| app/src/main/java/io/nekohasekai/sagernet/group/GroupUpdater.kt | 6/1 |
| app/src/main/java/io/nekohasekai/sagernet/group/RawUpdater.kt | 311/82 |
| app/src/main/java/io/nekohasekai/sagernet/ktx/Formats.kt | 46/39 |
| app/src/main/java/io/nekohasekai/sagernet/ui/BackupFragment.kt | 26/22 |
| app/src/main/java/io/nekohasekai/sagernet/ui/ConfigurationFragment.kt | 16/5 |
| app/src/main/java/io/nekohasekai/sagernet/ui/profile/Hy2Certificate.kt | 106/0 |
| app/src/main/java/io/nekohasekai/sagernet/ui/profile/Hy2CertificateDialog.kt | 319/0 |
| app/src/main/java/io/nekohasekai/sagernet/ui/profile/Hy2PinPreference.kt | 43/0 |
| app/src/main/java/io/nekohasekai/sagernet/ui/profile/HysteriaSettingsActivity.kt | 154/3 |
| app/src/main/java/moe/matsuri/nb4a/NativeInterface.kt | 25/1 |
| app/src/main/java/moe/matsuri/nb4a/Protocols.kt | 8/6 |
| app/src/main/java/moe/matsuri/nb4a/proxy/anytls/AnyTLSFmt.kt | 29/6 |
| app/src/main/java/moe/matsuri/nb4a/proxy/config/ConfigBean.java | 2/1 |
| app/src/main/java/moe/matsuri/nb4a/proxy/config/ConfigSettingActivity.kt | 14/1 |
| app/src/main/res/layout/hy2_pin_fetch.xml | 15/0 |
| app/src/main/res/values-zh-rCN/hy2_certificate.xml | 49/0 |
| app/src/main/res/values-zh-rTW/hy2_certificate.xml | 49/0 |
| app/src/main/res/values/hy2_certificate.xml | 49/0 |
| app/src/main/res/xml/hysteria_preferences.xml | 2/2 |
| app/src/test/java/io/nekohasekai/sagernet/database/DatabaseOpenTest.kt | 32/0 |
| app/src/test/java/io/nekohasekai/sagernet/fmt/ConfigBuilderAutoSelectTest.kt | 20/0 |
| app/src/test/java/io/nekohasekai/sagernet/fmt/MasqueClientTest.kt | 74/0 |
| app/src/test/java/io/nekohasekai/sagernet/fmt/hysteria/Hy2PinPolicyTest.java | 248/0 |
| app/src/test/java/io/nekohasekai/sagernet/fmt/v2ray/VlessRealityCompatTest.kt | 60/0 |
| app/src/test/java/io/nekohasekai/sagernet/group/SubscriptionStrictTest.kt | 68/0 |
| app/src/test/java/moe/matsuri/nb4a/proxy/anytls/AnyTLSFmtTest.kt | 67/0 |
| libcore/box.go | 19/3 |
| libcore/box_include.go | 2/0 |
| libcore/flow_observation_test.go | 154/0 |
| libcore/http.go | 85/46 |
| libcore/hy2_certificate.go | 170/0 |
| libcore/hy2_certificate_test.go | 95/0 |
| libcore/nb4a.go | 15/11 |
| libcore/platform_box.go | 3/29 |
| libcore/platform_java.go | 1/0 |
| libcore/preview59_test.go | 35/0 |
| libcore/protect.go | 27/17 |
| libcore/protect_ack_test.go | 191/0 |
| libcore/protocol/urltest/outbound.go | 1/1 |
| libcore/protocol/urltest/threshold_test.go | 59/0 |
| libcore/protocol/vless/outbound.go | 20/4 |
| libcore/protocol/vless/reality_compat.go | 252/58 |
| libcore/protocol/vless/reality_compat_stub.go | 18/1 |
| libcore/protocol/vless/reality_compat_test.go | 185/7 |
| libcore/reference_validation.go | 257/0 |
| libcore/reference_validation_test.go | 162/0 |
| libcore/ruleset.go | 6/0 |
| libcore/subscription_network_test.go | 138/0 |
| libcore/third_party/sing-juicity/go.mod | 9/9 |
| libcore/transport_verification_test.go | 97/0 |
| libcore/utls_compat.go | 12/0 |
| libcore/utls_compat_test.go | 29/0 |

## 46-mixed-inbound-subscription-hy2-dup.patch（26.12.12.3 / 2700，上游 8eec13a9）

关闭混合入站时主进程经 box_proxy unix socket 更新订阅；Hy2 重复节点误拦修复。

| 文件 | + / - |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/fmt/hysteria/Hy2PinPolicy.java | 94/12 |
| app/src/main/java/io/nekohasekai/sagernet/ktx/Nets.kt | 2/2 |
| app/src/test/java/io/nekohasekai/sagernet/fmt/hysteria/Hy2PinPolicyTest.java | 67/0 |
| libcore/box.go | 33/1 |
| libcore/box_proxy.go | 196/0 |
| libcore/box_proxy_test.go | 196/0 |
| libcore/http.go | 39/7 |
| libcore/nb4a.go | 8/2 |

## 47-gb-unit-region-fix.patch（26.12.12.3 / 2700，上游 cc6d2eca）

GB/GiB/Gbps 不再被识别成英国（RegionExtractor/CountryFlagUtils/LiveUpdateFormatter + 测试）。未移植：多出口加固、BalancerCountries。

| 文件 | + / - |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/bg/LiveUpdateFormatter.kt | 28/40 |
| app/src/main/java/io/nekohasekai/sagernet/utils/CountryFlagUtils.kt | 1/1 |
| app/src/main/java/io/nekohasekai/sagernet/utils/RegionExtractor.kt | 25/4 |
| app/src/test/java/io/nekohasekai/sagernet/bg/LiveUpdateFormatterTest.kt | 14/0 |
| app/src/test/java/io/nekohasekai/sagernet/bg/RegionExtractorTest.kt | 16/0 |

## 48-subscription-ua-reset.patch（26.12.12.3 / 2700，上游 3ea95e8d）

**26.12.12.6 / 2703 仅上下文重生成**：本补丁的 zh-rTW strings.xml 是整文件 hunk（CRLF→LF + `ua_preset_custom`）。补丁 40 在该文件
新增 `connection_test_retry_preparing` 后，整文件 hunk 的旧/新两侧都要包含这一行才能贴上，因此按重放树重新生成；功能内容不变
（zh-rTW 仍为 +1121 / -1120，其余文件逐字相同）。

订阅 User-Agent 启动时不再被重置，只有显式“更新现有订阅”才改未锁定分组；UA 预设加“自定义”。未移植：贡献者主页。

| 文件 | + / - |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/SagerNet.kt | 0/1 |
| app/src/main/java/io/nekohasekai/sagernet/database/DataStore.kt | 20/38 |
| app/src/main/java/io/nekohasekai/sagernet/widget/SubscriptionUserAgentPreference.kt | 44/30 |
| app/src/main/java/io/nekohasekai/sagernet/widget/UserAgentPreference.kt | 4/26 |
| app/src/main/res/values-zh-rCN/strings.xml | 1/0 |
| app/src/main/res/values-zh-rHK/strings.xml | 1/0 |
| app/src/main/res/values-zh-rTW/strings.xml | 1120/1119 |
| app/src/main/res/values/strings.xml | 1/0 |
| app/src/test/java/io/nekohasekai/sagernet/ServiceStartupAndToggleResilienceContractTest.kt | 4/2 |
| app/src/test/java/io/nekohasekai/sagernet/group/SubscriptionIncrementalUpdateTest.kt | 30/0 |

## 49-dns-hosts-bootstrap-reuse.patch（26.12.12.3 / 2700，上游 e9f53d1c）

dns-direct / dns-remote / dns-sub-* 的 domain_resolver 优先复用内置与自定义 DNS Hosts（按 IPv6 模式检查有可用 IP，否则回退 dns-local / dns-direct）；DNS Hosts 域名小写化。上游 extractDnsHost/buildDnsHostsMap 等辅助函数来自未移植的中间提交，改为内联取 host。

| 文件 | + / - |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/fmt/ConfigBuilder.kt | 46/7 |
| app/src/test/java/io/nekohasekai/sagernet/fmt/ConfigBuilderRouteIssuesTest.kt | 32/0 |

## 50-restart-crash-route-editor-guards.patch（26.12.12.3 / 2700，上游 6db856d4 faeaf84c）

进阶设置“需要重启”Snackbar 在页面销毁后点应用闪退修复；路由编辑页保存离开后不再刷新已销毁页面；resolve 动作 DNS server 预校验（按运行时 tag，fake-ip 时含 dns-fake）。未移植：侧栏返回/ConfigurationReturn/SeamlessAppBar/MenuScrim（我们没有该 UI）、route_only。

| 文件 | + / - |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/ktx/Utils.kt | 8/1 |
| app/src/main/java/io/nekohasekai/sagernet/route/RouteRuleEditor.kt | 21/4 |
| app/src/main/java/io/nekohasekai/sagernet/ui/RouteSettingsActivity.kt | 12/2 |
| app/src/main/java/io/nekohasekai/sagernet/ui/route/RouteRulePreferences.kt | 1/0 |
| app/src/test/java/io/nekohasekai/sagernet/RouteRuleEditorTest.kt | 38/0 |

## 51-subscription-403-direct-fallback.patch（26.12.12.3 / 2700，上游 db5ce917）

自动模式（优先代理）且代理已连接时，所有 UA 经代理都返回普通 HTTP 403，则用首选 UA 直连重试一次。保留我们的“仅在连接时更新”选项（上游删除），开启该选项的订阅不回退直连。上游 SubscriptionDownload 类在我们的树里不存在，改为在 RawUpdater 内联实现。

| 文件 | + / - |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/group/RawUpdater.kt | 29/0 |
| app/src/test/java/io/nekohasekai/sagernet/group/SubscriptionForbiddenFallbackTest.kt | 24/0 |

## 52-settings-search.patch（26.12.12.3 / 2700，上游 1e3b1ca9）

设置搜索：读取打包的设置 XML 标签建索引（不读取实际值），结果跳转到目标页并高亮；URL 测试“失败自动重试”加入搜索别名；5 条字符串覆盖 20 个语言目录。未移植：同提交的订阅下载/探测策略/延迟面板/首页 IP 隐藏等。

| 文件 | + / - |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/ui/AppearanceSettingsFragment.kt | 2/0 |
| app/src/main/java/io/nekohasekai/sagernet/ui/SettingsFragment.kt | 97/5 |
| app/src/main/java/io/nekohasekai/sagernet/ui/SettingsPreferenceFragment.kt | 64/2 |
| app/src/main/java/io/nekohasekai/sagernet/ui/settings/BaseSettingsPreferenceFragment.kt | 48/0 |
| app/src/main/java/io/nekohasekai/sagernet/ui/settings/SettingsSearch.kt | 127/0 |
| app/src/main/res/layout/layout_search_settings.xml | 62/0 |
| app/src/main/res/values-ar/strings.xml | 5/0 |
| app/src/main/res/values-be/strings.xml | 5/0 |
| app/src/main/res/values-de/strings.xml | 5/0 |
| app/src/main/res/values-es/strings.xml | 5/0 |
| app/src/main/res/values-fa/strings.xml | 5/0 |
| app/src/main/res/values-fr/strings.xml | 5/0 |
| app/src/main/res/values-in/strings.xml | 5/0 |
| app/src/main/res/values-it/strings.xml | 5/0 |
| app/src/main/res/values-ja/strings.xml | 5/0 |
| app/src/main/res/values-ko/strings.xml | 5/0 |
| app/src/main/res/values-nb-rNO/strings.xml | 5/0 |
| app/src/main/res/values-nl/strings.xml | 5/0 |
| app/src/main/res/values-pt-rBR/strings.xml | 5/0 |
| app/src/main/res/values-ru/strings.xml | 5/0 |
| app/src/main/res/values-tr/strings.xml | 5/0 |
| app/src/main/res/values-uk/strings.xml | 5/0 |
| app/src/main/res/values-zh-rCN/strings.xml | 5/0 |
| app/src/main/res/values-zh-rHK/strings.xml | 5/0 |
| app/src/main/res/values-zh-rTW/strings.xml | 5/0 |
| app/src/main/res/values/strings.xml | 5/0 |
| app/src/test/java/io/nekohasekai/sagernet/ui/settings/SettingsSearchTest.kt | 22/0 |

## 53-background-power-wakelock-tiers.patch（26.12.12.4 / 2701，上游 a70b7ed6）

后台功耗与 CPU 占用优化，按“获取唤醒锁”开关分级节能。已移植：
- 主进程后台不再“装前台”：回调表改按 IBinder 记（注册/注销/死亡一致，修复同一回调重复注册泄漏），`updateConnectionId`
  同 id 不重复注册；选择器更新只发给前台主界面 / 磁贴 / 策略统计页（新增 `CONNECTION_ID_STRATEGY_FOREGROUND`）。
- 主进程默认网络监听只在有 Activity 可见时运行（停到后台 2 s 后注销）；`:bg` 进程常驻监听不变。
- MainActivity 后台时延后选择器/PROFILE_ID 刷新，回前台一次性同步；StatsBar 后台暂停自动出口 IP 查询与静默延迟测试，回前台补做
  （补丁 28 的切换锁与共享冷却保留；被暂停的静默测试清零冷却，保证回前台能补测）。
- SpeedGaugeView 不可见时停动画；VpnService 底层网络未变不重复 `setUnderlyingNetworks`。
- 去掉 Room `enableMultiInstanceInvalidation`（无跨进程观察者）；TrafficStatsDb `synchronous=NORMAL`。
- PackageCache：主进程收到应用变更只标记过期，用到时再全量扫描；`:bg` 2 s 去抖重载；SmartRouteRules 读包前检查过期。
- 定时订阅更新加 WorkManager 联网约束。
- DefaultNetworkListener / SmartAutoStopController 过滤能力位与链路属性无变化的网络事件；NetworkIPv6Detector 值不变不再写内核。
- 通知：每秒读取的偏好改为缓存（在 REFRESH_NOTIFICATION、标题刷新、连接、配置变更时重载）；标准通知与实时更新卡片渲染结果不变则不重发
  （标准通知最长 30 s 强制刷新一次）。桌面小部件速度/总量文本不变则跳过，并缓存“显示直连速度”。
- 唤醒锁分级（关闭“获取唤醒锁”时）：后台无流量时通知刷新 6 s→15 s、无通知后台轮询 15 s→30 s，应用流量汇总 5→15 s、统计落库 30→60 s、
  节点流量持久化 10→30 s；出站 TCP keepalive 45s/30s→180s/60s（`resolveOutboundTcpKeepAlive`）。熄屏且无流量时不采样实时图表（内存/连接数查询）。
- libcore：autoselect 持久化缓存（按 mtime/size 失效）+ 无变化跳写（延迟差 <15 ms 且 <15 min；Close/固定节点强制写）；urltest 取消后不再拨备用地址、
  探测复用 TLS 会话缓存；日志写入按内存计数判断上限，不再每行 Stat。

改编/未移植：
- 上游 `TrafficCadence`（及其测试）与 `ChartSampling` 来自我们未移植的 26.12.12.34 预览版通知节奏重构，**不移植**；唤醒锁分级改在我们
  TrafficLooper 原有的 `nextDelay` 与落库间隔上实现，熄屏降采样改为对 `LiveStatsRecorder.record` 加条件。屏幕点亮时的 `looper.triggerWakeup()`、
  `sampleConnections` 采样门控同属该重构，未移植。
- 通知实时卡片：我们没有上游的 `LiveUpdateCard`/`liveUpdates` 封装，改为比较格式化后的文本（标题/折叠/展开标题/内容/副文本/胶囊）。
  上游 `landingIpMode` 缓存不适用（我们没有该设置）。
- MainActivity：上游 `activeLeafProfileId` 偏好分支在我们树里不存在，只移植后台延后同步逻辑。
- autoselect：我们的持久化状态没有 FastestTag/LastGoodTag，跳写判断与测试相应去掉这两项；`ProbePinnedMemberAsync` 不存在，略去；
  “清除学习”分支保持我们原样（不落盘）。
- PackageCache / StatsBar / probe.go 按我们的结构手工改写（我们没有 allInstalledPackages、queryExit、doSingleProbeRequest）；
  probe 取消测试改用我们的 testMockOutbound。
- PowerOptimizationHelpersTest 去掉 ChartSampling 用例，实时卡片用例改用我们的渲染结构。
- CHANGELOG/RELEASE_NOTES/nb4a.properties 不在补丁内。

| 文件 | + / - |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/SagerNet.kt | 77/6 |
| app/src/main/java/io/nekohasekai/sagernet/bg/BaseService.kt | 36/10 |
| app/src/main/java/io/nekohasekai/sagernet/bg/SagerConnection.kt | 11/1 |
| app/src/main/java/io/nekohasekai/sagernet/bg/ServiceNotification.kt | 161/63 |
| app/src/main/java/io/nekohasekai/sagernet/bg/SmartAutoStopController.kt | 22/0 |
| app/src/main/java/io/nekohasekai/sagernet/bg/StrategySnapshotHelper.kt | 1/3 |
| app/src/main/java/io/nekohasekai/sagernet/bg/SubscriptionUpdater.kt | 7/0 |
| app/src/main/java/io/nekohasekai/sagernet/bg/TrafficStatsRecorder.kt | 2/2 |
| app/src/main/java/io/nekohasekai/sagernet/bg/VpnService.kt | 21/2 |
| app/src/main/java/io/nekohasekai/sagernet/bg/proto/TrafficLooper.kt | 68/26 |
| app/src/main/java/io/nekohasekai/sagernet/database/SagerDatabase.kt | 0/1 |
| app/src/main/java/io/nekohasekai/sagernet/database/TrafficStatsDb.kt | 1/0 |
| app/src/main/java/io/nekohasekai/sagernet/database/preference/PublicDatabase.kt | 0/1 |
| app/src/main/java/io/nekohasekai/sagernet/fmt/ConfigBuilder.kt | 11/2 |
| app/src/main/java/io/nekohasekai/sagernet/route/SmartRouteRules.kt | 1/1 |
| app/src/main/java/io/nekohasekai/sagernet/ui/MainActivity.kt | 44/0 |
| app/src/main/java/io/nekohasekai/sagernet/ui/StrategyStatsActivity.kt | 10/0 |
| app/src/main/java/io/nekohasekai/sagernet/utils/DefaultNetworkListener.kt | 73/2 |
| app/src/main/java/io/nekohasekai/sagernet/utils/NetworkIPv6Detector.kt | 7/1 |
| app/src/main/java/io/nekohasekai/sagernet/utils/PackageCache.kt | 79/48 |
| app/src/main/java/io/nekohasekai/sagernet/widget/OwnBoxWidgets.kt | 39/12 |
| app/src/main/java/io/nekohasekai/sagernet/widget/SpeedGaugeView.kt | 63/25 |
| app/src/main/java/io/nekohasekai/sagernet/widget/StatsBar.kt | 77/3 |
| app/src/main/java/moe/matsuri/nb4a/NativeInterface.kt | 2/6 |
| app/src/test/java/io/nekohasekai/sagernet/PowerOptimizationHelpersTest.kt | 99/0 |
| app/src/test/java/io/nekohasekai/sagernet/ServiceStartupAndToggleResilienceContractTest.kt | 1/1 |
| app/src/test/java/io/nekohasekai/sagernet/utils/DefaultNetworkListenerTest.kt | 34/0 |
| libcore/log.go | 21/7 |
| libcore/log_test.go | 61/0 |
| libcore/protocol/autoselect/outbound.go | 28/4 |
| libcore/protocol/autoselect/persist.go | 123/15 |
| libcore/protocol/autoselect/persist_and_race_test.go | 125/0 |
| libcore/protocol/urltest/probe.go | 12/2 |
| libcore/protocol/urltest/probe_test.go | 23/0 |

## 54-upstream-79-core-ui-protocol-fixes.patch（26.12.12.5 / 2702，上游 b7248c14）

上游 v26.12.12.79-preview 的 12 项修复，cherry-pick 后按我们的树解决冲突。已移植：
- libcore 策略组：autoselect / urltest / loadbalance 关闭时清理、定时器重新武装、`context.Canceled` 不记为失败（含上游单测）。
- 主界面卡“查询中…”/小部件不同步：MainActivity 回前台时对齐 `selectedProxy` 与 `currentProfile`；`PROFILE_ID` 变化时先刷小部件
  （后台也刷）；NativeInterface 选择器回调同步 `selectedProxy`、`data.proxy` 为空时不崩；BaseService 回调注册仅在 `register` 成功后入表，
  `close()` 加锁。
- 后台陈旧 Network：新增 `SagerNet.resolveActivePhysicalNetwork()`（缓存的 underlying 仍是物理联网网络才用，否则 activeNetwork，
  再否则扫描 allNetworks 优先 VALIDATED）；主进程网络监听停止时清 `underlyingNetwork`；GroupUpdater FakeDNS 预解析、TcpPing
  绑定、默认网卡监视器首次无接口时补报均改用它。
- `libcore/log.go` 共享日志被外部截断时不再清掉新日志（含 log_test）。
- urltest 探测去掉跨节点共享的 TLS 会话缓存（补丁 53 引入的 `probeTLSSessionCache` 随之删除）。
- VLESS XHTTP：client/dialer/mux/options/outbound 修复（含 xhttp_advanced_test）。
- 仅 `geoip:private` 的规则（`ip_is_private`）不再被 `checkEmpty()` 判空。
- Trojan / ShadowTLS 去重哈希含密码（ShadowTLS 另含版本），放在 StandardV2RayBean 分支之前。
- Clash TUIC 带 `ip:` 时先把原域名写入 SNI 再替换地址；域名改写的 SNI 补全覆盖 TUIC / AnyTLS / Juicity。
- 分应用代理“反选”基于快照（共享 UID 的应用不再被二次翻转）。
- TrafficStatsDb PRAGMA 游标 `moveToFirst()`。
- PowerOptimizationHelpersTest：BaseService 新注册/关闭断言、PRAGMA 断言、ip_is_private、Trojan/ShadowTLS 去重、Clash TUIC SNI、反选快照用例。

改编/未移植：
- `LiveStats.kt` 图表采样间隔与 GAP（ChartSampling 用例）：依赖未移植的 .34 TrafficCadence/ChartSampling，跳过。
- `ServiceNotification.kt` / `LiveUpdateNotification.kt` 小米焦点岛 `onFocusReady` 与 `focusAllowed` 去重字段：依赖我们没有的
  LiveUpdateNotification 异步焦点权限检查；我们的通知每次都直接带 `miui.focus.param`，不存在“权限晚到后被去重卡在 0 B/s”的问题，跳过。
- `DataStore.rulesFirstCreate` / `ProfileManager.getRules()` 默认规则不重建：补丁 15 已删除 `getRules()` 里的默认规则创建，不适用，跳过。
- TcpPing：我们的 TcpPing 结构不同（无上游的解析器缓存），只把 `underlyingNetwork` 绑定换成 `resolveActivePhysicalNetwork()`。
- StatsBar 注释冲突保留我们的；`NativeInterface` 补报调用改用我们的两参 `checkDefaultInterfaceUpdate(listener, network)`。
- CHANGELOG/RELEASE_NOTES/nb4a.properties 不在补丁内。

| 文件 | + / - |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/SagerNet.kt | 34/0 |
| app/src/main/java/io/nekohasekai/sagernet/bg/BaseService.kt | 8/5 |
| app/src/main/java/io/nekohasekai/sagernet/bg/proto/TcpPing.kt | 1/1 |
| app/src/main/java/io/nekohasekai/sagernet/database/TrafficStatsDb.kt | 2/2 |
| app/src/main/java/io/nekohasekai/sagernet/group/GroupUpdater.kt | 19/6 |
| app/src/main/java/io/nekohasekai/sagernet/group/RawUpdater.kt | 1/1 |
| app/src/main/java/io/nekohasekai/sagernet/ui/AppListActivity.kt | 4/1 |
| app/src/main/java/io/nekohasekai/sagernet/ui/MainActivity.kt | 10/4 |
| app/src/main/java/moe/matsuri/nb4a/NativeInterface.kt | 10/2 |
| app/src/main/java/moe/matsuri/nb4a/Protocols.kt | 4/2 |
| app/src/main/java/moe/matsuri/nb4a/SingBoxOptionsUtil.kt | 1/0 |
| app/src/test/java/io/nekohasekai/sagernet/PowerOptimizationHelpersTest.kt | 96/1 |
| libcore/log.go | 38/19 |
| libcore/log_test.go | 38/0 |
| libcore/protocol/autoselect/outbound.go | 12/1 |
| libcore/protocol/autoselect/persist_and_race_test.go | 51/0 |
| libcore/protocol/loadbalance/outbound.go | 32/8 |
| libcore/protocol/loadbalance/outbound_test.go | 73/4 |
| libcore/protocol/urltest/outbound.go | 24/8 |
| libcore/protocol/urltest/outbound_test.go | 23/0 |
| libcore/protocol/urltest/probe.go | 2/5 |
| libcore/protocol/vless/outbound.go | 10/2 |
| libcore/protocol/vless/xhttp/client.go | 48/13 |
| libcore/protocol/vless/xhttp/dialer.go | 2/3 |
| libcore/protocol/vless/xhttp/mux.go | 11/0 |
| libcore/protocol/vless/xhttp/options.go | 13/0 |
| libcore/protocol/vless/xhttp/xhttp_advanced_test.go | 82/0 |

## 55-loopback-subscription-http-sni-link.patch（26.12.12.5 / 2702，上游 4e2c061d 部分）

只取上游 v26.12.12.82-preview 的两小项：
- **回环订阅本地直连**：`isLoopbackSubscriptionUrl()`（新文件 `group/SubscriptionLoopback.kt`；127.0.0.0/8、localhost、::1，含尾点与
  大小写）。RawUpdater 对回环链接按“直连”模式下载（不受全局仅代理模式限制，无 403 直连回退分支）；GroupUpdater 手动更新时回环链接
  跳过“仅代理且未连接”失败与 `http://` 明文/未连接警告；SubscriptionUpdater 定时/补更新在仅代理且未连接时只放行回环订阅。
  libcore `ForceDirect` 对回环主机直接本地拨号（`dialLoopbackDirect`：不走外部 DNS、不绑定物理网卡、不 protect；localhost 依次试
  127.0.0.1 与 ::1）。
- **只带 `?sni=` 的 http/https 代理链接**：`parseProxies` 判断“像订阅 URL”时，路径为 `/` 且查询参数只有 `sni` 的链接视为代理，
  多行订阅中不再被跳过（上游 HttpLinkParseTest 原样移植）。

与我们补丁的关系：非回环订阅行为不变——补丁 51 的 403 直连回退仍只在自动模式且未开“仅在连接时更新”时生效，仅代理模式从不回退直连；
每个订阅自己的“仅在连接时更新”开关仍有效（手动更新未连接时照旧确认，定时更新照旧过滤），回环也不例外。上游的 `SubscriptionDownload`
类在我们树里不存在，判定函数与路由逻辑按 RawUpdater/GroupUpdater/SubscriptionUpdater 结构改写；上游 SubscriptionDownloadTest 用例改写为
`SubscriptionLoopbackTest`（URL 判定 + 接线契约）。未移植：单 URL 探测、超时菜单、实时排序、批量 URLTest 提速及其字符串/设置项。

| 文件 | + / - |
|---|---|
| app/src/main/java/io/nekohasekai/sagernet/bg/SubscriptionUpdater.kt | 15/5 |
| app/src/main/java/io/nekohasekai/sagernet/group/GroupUpdater.kt | 4/2 |
| app/src/main/java/io/nekohasekai/sagernet/group/RawUpdater.kt | 4/1 |
| app/src/main/java/io/nekohasekai/sagernet/group/SubscriptionLoopback.kt | 25/0 |
| app/src/main/java/io/nekohasekai/sagernet/ktx/Formats.kt | 5/1 |
| app/src/test/java/io/nekohasekai/sagernet/fmt/http/HttpLinkParseTest.kt | 39/0 |
| app/src/test/java/io/nekohasekai/sagernet/group/SubscriptionLoopbackTest.kt | 55/0 |
| libcore/http.go | 38/1 |
| libcore/subscription_network_test.go | 78/0 |

## 56-route-node-main-node-alert-and-flapping.patch（26.12.12.6 / 2703，新建：当前主节点失效提醒、时好时坏节点、反复中断提示；2704 闸门不再要求 VALIDATED；2705 路由闸门共享直连检测、去重、强制门户）

**26.12.12.6 / 2705 修订（formal `1c91a481`）**：路由规则节点闸门在对照测不通或拿不到对照时改跑共享直连检测（见第 7 条）；路由节点就是当前主节点时只发主节点提醒、反复中断只记一次（第 8 条）；直连检测的强制门户规则（第 3 条）。

**26.12.12.6 / 2704 修订（formal `e376cc92`）**：网络闸门去掉“底层网络 VALIDATED”前提（国内很多 ROM 从不置位，提醒会永远不响），只看直连检测，见第 3 条。

8 个文件，+1260 / -42（2705 起含 RouteNodeHealthTest.kt）。来源：formal 提交 `bb4d5ba7`（版本号与路由快档在 `07bb092e` / 补丁 36）。用户痛点：正在用的主节点挂了没有任何提醒——
原先只盯“启用路由规则引用的单节点”，主节点只当对照，它不通被当成本机网络问题吞掉。

1. **监控当前主节点**（只在代理服务运行时，复用 TrafficLooper 已有采样，不新增轮询）：普通节点 = `DataStore.selectedProxy`；
   策略组 = 组里实际承载流量的叶子 `ActiveOutboundTracker.activeLeafProfileId`（还没上报时不猜组员，`mainNodeLeafProfileId`）。
   选中项是否策略组在 `refreshTargets()` 读库缓存；选中项变化时立即重读。主节点叶子变化 = 切换节点：作废进行中的探测、清冷却/退避、
   撤掉旧节点提醒，15 秒内不判（`isMainNodeSettling`，与换网/重连的 `ROUTE_NODE_EPOCH_SETTLE_MS` 同值）。
2. **档位**（`mainNodeTier`）：亮屏 = 有 tx 没 rx（≥8KB）持续 **10 秒** → 立即探测，失败后 **+5 秒**、再 **+10 秒** 复测，三次都失败
   才算失败（约 25 秒，不含单次探测耗时；单次超时仍 ≥8 秒）；熄屏 = 30 秒卡顿、15 秒 + 45 秒复测。期间真实 rx 回来即判好。
3. **网络闸门不依赖主节点**（`isMainNodeNetworkIssue(directOk)`）：只看直连检测，**不要求**系统 VALIDATED（2703 曾要求 VALIDATED 且直连通，2704 去掉）。直连检测用
   绑定物理网络并 `VpnService.protect()` 的 socket，并发请求 `connect.rom.miui.com` / `connectivitycheck.platform.hicloud.com` /
   `wifi.vivo.com.cn` / `www.google.cn` 的 `/generate_204`，并 TCP 连 `223.5.5.5:53` / `119.29.29.29:53`，单目标 3 秒。
   **判定（2705，`isDirectCheckPass` / `directHttpResultOf`）**：任一 204 地址回 HTTP 204 → 通（某个地址自己坏掉不影响）；否则只要有地址回了
   非 204（30x 跳转、200 带页面、4xx/5xx、非 HTTP 数据）→ 强制门户 / 未认证 → **不通**，即使 TCP 53 能连上（门户网络常放行 DNS）；
   只有所有 204 地址都完全没响应（连不上、超时、连上后零字节）时，TCP 53 任一连上才算通。直连不通 = 本机网络问题，不提醒，1 分钟后才允许再测。
   主节点与路由节点两个闸门共用同一个检测入口（`sharedDirectReachable`：串行，10 秒内复用；换网/停服务作废）。
4. **时好时坏的节点**：任何一次测通都清零“连续 3 次失败”确认（`isRouteNodeConfirmedFailure`）；主节点测通后冷却 **亮屏 2 分钟 /
   熄屏 10 分钟**（`routeNodeNextProbeAfter`），路由节点冷却仍 10 分钟；确认失败后沿用 10/20/40 分钟退避，提醒仍挂在通知栏时不重复响
   （`shouldNotifyMainNode`，Android M+ 读 `activeNotifications`，低版本按同节点去重键）。
5. **通知**：「当前节点 <名称> 不可用」/「连续 3 次检测失败，直连网络正常。点按打开 App 切换节点。」，复用 `route-warning-v2` 高重要性渠道，
   独立通知 id（不覆盖路由节点提醒），点按打开主界面（节点列表）。确认失败后观望：亮屏 5 秒、熄屏 30 秒（沿用
   `ROUTE_NODE_NOTIFY_GRACE_MS`），期间有 rx 即撤销。节点恢复（rx 回来或再次测通）、切换节点、关闭路由节点检测开关
   （沿用 `routeNodeHealthEnabled`，`reset()` 同时撤掉）或服务停止（`BaseService` 进入 Stopped 时 `onServiceStopped()`）都会撤掉提醒。
   主节点提醒不受路由页静默窗口影响（静默窗口只为改路由规则时不打扰）。
6. **反复中断提示**（`RouteNodeFlapTracker`，主节点与路由节点共用，按节点 id，纯内存在 :bg）：同一节点 30 分钟内 ≥3 次“确认失败 → 恢复”，
   下一次确认失败时不再发普通失败提醒，而是发**一条**纯提示「节点 <名称> 不稳定（30 分钟内反复中断 N 次）」（每节点 2 小时最多一次，
   点按打开 App，不自动切换节点、不改规则）；2 小时窗口内该节点的普通失败提醒压下，除非持续失败满 10 分钟（窗口内只再提醒一次）。
   切换节点/停服务/换网只作废“持续失败”计时，不算一次恢复。路由节点的判定接在 `scheduleFailureNotification` 观望之后
   （`applyFlapDecisions`）；UI 进程回到后台补发的 `notifyCurrentFailures` 不经过该判定（它只按签名去重）。
7. **路由规则节点闸门（2705 改补丁 33/34 的 `isRouteNodeNetworkIssue`）**：对照通（别的节点 60 秒内有回包，或主节点/组内选中节点测通）→ 网络正常，判节点失败；
   对照测不通（`controlOk=false`，可能只是主节点自己也挂了）或拿不到对照（null）→ 跑共享直连检测：通 → 不是网络问题，照常提醒；不通 → 网络问题，
   还原原结论、不提醒、1 分钟后再测。不再看系统 VALIDATED（2704 及以前没有对照时看 VALIDATED，对照不通直接判网络问题）。
8. **主节点 / 路由节点去重（2705）**：路由规则指向的节点恰好是当前主节点叶子（`mainLeafId`）时，只由主节点路径提醒（「当前节点 X 不可用」）：
   `check()` 安排路由通知前、`scheduleFailureNotification` 观望结束发通知时、`notifyCurrentFailures` 都用 `routeRulesExcludingMainNode` 剔除它，其它失败路由节点照常；
   只剩它失败时路由通知一条不发（已有的路由通知不主动撤）。该节点的反复中断账只由主节点路径记（`isFlapAccountedByMainNode`：`check()` 与
   `markRecoveredByTraffic` 跳过），每次失败→恢复只算一次，`decide()` 也只由主节点调用。路由检测确认了主节点失败而主节点路径还没确认时，
   立即交给主节点路径复核（`shouldHandOffToMainNode` → `handOffToMainNode`：三次探测 + 直连闸门 + 主节点提醒；正在复核/稳定期/没网时不发起），
   避免“IP 被封、tx 为 0”时主节点卡顿判据抓不到而一条提醒都没有。主节点叶子变成某节点时作废它作为路由节点留下的持续失败计时（与换节点语义一致）。
   主节点路径和路由检测看法不一致（例如主节点复核测通）时以主节点路径为准，不发路由提醒。路由页、顶部闪现照常把该规则标红。

| 文件 | + / - | 说明 |
|---|---|---|
| app/src/main/java/io/nekohasekai/sagernet/route/RouteNodeHealth.kt | +846 / -35 | 2705：路由闸门共享直连检测（`isRouteNodeNetworkIssue` 对照不是 true 就跑直连、去掉 `underlyingNetworkValidated`）、`sharedDirectReachable`、`DirectHttpResult`/`isDirectCheckPass`/`directHttpResultOf`、`routeRulesExcludingMainNode`/`isFlapAccountedByMainNode`/`shouldHandOffToMainNode`/`handOffToMainNode`；主节点档位/叶子解析/网络闸门/稳定期/探测与冷却/通知判断纯函数；`RouteNodeFlapTracker` + `RouteNodeAlertDecision`；`RouteNodeTrafficWatch.hadRxSince` / `resetStall`；`onMainNodeTick` / `probeMainNode` / `scheduleMainNotification` / 直连检测 / 主节点与“不稳定”通知；`check()` 与 `markRecoveredByTraffic` 记中断账；`onNetworkEpoch` / `reset` / `refreshTargets` 接线 |
| app/src/main/java/io/nekohasekai/sagernet/bg/BaseService.kt | +2 / -0 | 进入 Stopped 时 `RouteNodeHealth.onServiceStopped()` |
| app/src/main/res/values/strings.xml | +4 / -0 | `main_node_failed_notification_{title,text}`、`route_node_flap_notification_{title,text}` 英文 |
| app/src/main/res/values-zh-rCN/strings.xml | +4 / -0 | 同上简体中文 |
| app/src/main/res/values-zh-rHK/strings.xml | +4 / -0 | 同上繁体中文 |
| app/src/main/res/values-zh-rTW/strings.xml | +4 / -0 | 同上繁体中文 |
| app/src/test/java/io/nekohasekai/sagernet/route/RouteNodeHealthTest.kt | +28 / -7 | 2705：路由闸门用例改为“对照通不跑直连 / 对照不通或没有对照由直连决定” |
| app/src/test/java/io/nekohasekai/sagernet/route/RouteNodeMainHealthTest.kt | +368 / -0 | 30 用例：2705 新增直连检测（任一 204 通、强制门户即使 TCP53 通也不通、TCP53 只在 204 全无响应时算、状态行分类）、去重（剔除主节点、记账归属、交接、同节点一次失败→恢复只算一次）、直连结果 10 秒复用；档位与时序、叶子解析、网络闸门（直连单独决定、网络问题 1 分钟后再试）、稳定期、是否探测、测通清零确认、冷却 2/10 分钟、退避 10/20/40、提醒仍在不重复、反复中断（3 次/30 分钟、2 小时一次、持续 10 分钟提醒一次、窗口外不计、未确认失败的恢复不计）、`hadRxSince`/`resetStall` |
