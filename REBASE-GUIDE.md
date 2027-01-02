# 换底包操作手册（OwnBox 补丁集 rebase 指南）

本手册讲：上游 OwnBox 出新版时，如何把 MyBox 的 15 项移植改动 + 正式版修复/撤销
补丁（15–31、33–62；无 32 号）贴到新底包上，不用从头重做。

- 底包（本次补丁基于）：Own716/OwnBoxForAndroid **v26.12.12**（正式版 tag），
  commit `2febdba1`（2026-12-13 由 v26.12.1.27-preview `3eebbc85` 跟进；SINGBOX_VERSION
  **v1.15.0-beta.1**；旧版记录见本文件 git 历史：.27-preview `3eebbc85` / alpha.17）
- .85 参考（移植效果的来源）：Z1Y2Y/OwnBoxForAndroid `mybox` 分支，
  commit `db83f95f`（"MyBox 26.11.3.85"，2026-11-14）
- 移植后状态：test6，test1 分支 HEAD `08cd4562`（= 远程 test1 `d9bd716a`）
- 正式版当前状态：**27.1.1.1 / 2708**（2027-01-02，nb4a VERSION_NAME / PRE_VERSION_NAME 27.1.1.1、VERSION_CODE 645、LATEST_RELEASE_VERSION 仍 27.1.1，
  `-PoverrideVersionCode=2708`；SINGBOX_VERSION v1.15.0-beta.6 不变），formal `1b89f464`（补丁 62 + nb4a + 单测）+ workflow `22910086`，CI run 53304995213，
  APK `MyBox-27.1.1.1-arm64-v8a`（26,616,346 字节，sha256 c47bc08b…，未真机测试）。新增补丁 62：上游 v27.1.1.1-preview 4d81fe0e 策略组删除成员同步
  （MyBox 只对 autoselect 组在线删成员，最低延迟 urltest / 负载均衡保持到重建）+ 701bcf1e AmneziaWG 关闭修复 + v27.1.1.2-preview c46e1994 仅日志脱敏；
  beta.8 相关（go.mod、DeviceHostname、WireGuard 出站列表、IPMatchPTR、CreateEndpoint 测试桩）与运行时配置导出/排障 ZIP 不取。下一次修复 **27.1.1.2 / 2709**（nb4a 646，按惯例推断）。
- 前一状态：**27.1.1 / 2707**（2027-01-01，同代码重编：版本标签改为与上游正式版名称相同的 **27.1.1**，代码与 27.1.1.1 / 2707
  （`4db39a95`）及 26.12.12.7 / 2706 同版重编 `b269d4a5` 完全相同；nb4a VERSION_NAME / PRE_VERSION_NAME 27.1.1、VERSION_CODE 644 不变、
  LATEST_RELEASE_VERSION 27.1.1，靠 `-PoverrideVersionCode=2707`），formal `42f73877`（nb4a + 单测）+ workflow `804ced43`，CI run 53003407863，
  APK `MyBox-27.1.1-arm64-v8a`（26,607,835 字节，sha256 11d35364…，未真机测试）。版本标签约定：**标签 = 上游正式版名称**；下一次修复按惯例为 **27.1.1.1 / 2708**（nb4a 645）。
  **底包仍冻结在 v26.12.12（`2febdba1`）**；上游评估到 **v27.1.1（`ee186074`）**＝ .97-preview + 文档/发布 CI/贡献者，无新功能代码；
  上游内置指南模块（`guides.xml`、`DocsCatalog` 重写）有意不取。补丁 62 块不变。
- 同版修复（27.1.1 / 2707 不改版本号，只改补丁 40，48 仅上下文）：2027-01-01 晚 `692f2626` + `472ee1fd`（复测结果显示，run 53161969929，APK sha256 57149de3…）；
  2027-01-02 `eccbfbf6`（复测进度行只显示「重试 x / y」，删 `connection_test_retry_progress_testing`，run 53164988594，APK 26,610,114 字节，sha256 9efbdad3…，未真机测试）。当前 formal HEAD = `eccbfbf6`。
- 前一标签：**27.1.1.1 / 2707**（同一 versionCode，标签 27.1.1.1，formal `e3efac4a` + `4db39a95`，CI run 53000901789，
  APK 26,607,857 字节，sha256 1d243db1…），已由 27.1.1 / 2707 取代（同 versionCode，可直接覆盖安装）。
- 上一状态：**26.12.12.7 / 2706**（nb4a VERSION_NAME 26.12.12.7、VERSION_CODE 643，靠
  `-PoverrideVersionCode=2706`；SINGBOX_VERSION v1.15.0-beta.6 不变），formal 分支 HEAD `8bfd9c67`，CI run
  52939804490 成功，APK `MyBox-26.12.12.7-arm64-v8a`（26,607,750 字节，sha256 ba270dd1…，未真机测试）。
  2706 新增补丁 57–61：57 流量图表开关（.86）、58 多选更多菜单/批量导出（.97）、59 路由追踪准确性（.88+.90 净效果）、
  60 选择器启动同步（.89 选择器部分；部分撤销补丁 54 的 selector 回调守卫）、61 策略组检测提速 + 按组检测超时/并发（.95 移植，
  并扩展到最低延迟 urltest 组；留空保持 MyBox 默认 5 s / 并发 8 或 6，不跟随全局——偏离上游）（`81804f99`…`aaedbf68`，workflow `8bfd9c67`）。
  同日**同版重编**（2026-12-31 晚，补丁 53 修订，不改版本号）：formal HEAD `b269d4a5`，CI run 52958415084 成功，
  APK `MyBox-26.12.12.7-arm64-v8a`（26,607,715 字节，sha256 1e212928…，未真机测试）；亮屏后台通知栏测速（listenPostSpeed）
  改为有流量 2 s / 无流量 6 s（去掉 15 s 退避，唤醒锁不影响该档；性能优先 2 s / 3 s），其余档位不变。
  2705 为 `7b59bc9b`（run 52764145868）：只改补丁 56：路由规则节点闸门在对照不通/没有对照时改跑共享直连检测（不看 VALIDATED）、路由节点就是当前主节点时只发主节点提醒且反复中断只记一次、
  直连检测强制门户规则（任一 204 通；有非 204 响应即不通，TCP53 只在 204 全无响应时算）（`1c91a481`，workflow `7b59bc9b`）。
  2704 为 `324cbf23`（run 52758802323）：只改补丁 56：主节点提醒网络闸门不再要求 VALIDATED，直连检测单独决定（`e376cc92`，workflow `324cbf23`）。
  2703 为 `2b367fcd`（run 52756554481）：  无上游内容：新建补丁 56（当前主节点失效提醒、反复中断提示），路由节点亮屏快档并入补丁 36，URL 测试复测提速并入补丁 40，
  补丁 48 仅上下文重生成（zh-rTW 整文件 hunk 带上补丁 40 新增的一行）。
  上游已评估到 **v27.1.1.2-preview**（`c46e1994`；v27.1.1 `ee186074` = .97-preview + 文档/发布/贡献者，内置指南模块不取；v27.1.1.1-preview `4d81fe0e`+`701bcf1e` 与 v27.1.1.2-preview `c46e1994` 选择性 → 补丁 62，beta.8 升级与运行时配置导出不取）；补丁对应关系截至 **v26.12.12.97-preview**（.77 `b18f9c97`、.80、.81、.83 跳过；.82 `4e2c061d` 部分 → 补丁 55；.84 `f3df457e` 部分 → 并入补丁 40；.85、.87 UA、.91、.92 CI、.93/.94/.96 UI、.89 UI 开关、.97 ProfileNameView/SmoothMenuPopup 跳过；.86 `e9f21d71` → 57、.97 `9abddacb` → 58、.88 `ae93b072`+.90 `889684ea` → 59、.89 `da293490` → 60、.95 `7970bd5e` → 61），
  **选择性 backport 模式**：补丁 41–55、57–62 每块对应上游 SHA（见下表与 README；61 含 MyBox 自有 urltest 扩展），补丁 56 为自有新功能，树 = v26.12.12 + 63 块补丁 + 正式版身份。
  26.12.12.5 / 2702 为 `b5ed8d2a`（run 52731401135）；26.12.12.4 / 2701 为 `1ca898a6`（run 52519626534）；26.12.12.3 / 2700 为 `214f001d`（run 52479473254）；
  26.12.12.2 / 2699 为 `d7f03a3a`（run 51572063949）；
  formal 历史不改写：换底包提交（26.12.12 / 2695，`41fc21cb`）叠在 26.12.1.16（`c2302af2`）之上，其后 .1 四轮、
  .2 两轮、.3 一轮（补丁 41–52 + workflow，及补丁 40 修订）、.4 一轮（补丁 53 + workflow）、.5 一轮（补丁 54、补丁 40 修订、补丁 55 + workflow）、.6 一轮（补丁 36 快档、补丁 56、补丁 40 修订 + workflow、补丁 40 追加修订）、2704 一轮（补丁 56 闸门修订 + workflow）、2705 一轮（补丁 56 路由闸门/去重/强制门户修订 + workflow）、2706 一轮（补丁 57–61 + workflow）、2706 同版重编一轮（补丁 53 修订：亮屏后台通知栏测速 2 s/6 s + 新单测）、2707 一轮（只改版本标签 27.1.1.1 + workflow）、2707 同代码重编一轮（版本标签改 27.1.1 + workflow）、2707 同版修复一轮（补丁 40：复测结果显示，`472ee1fd`，run 53161969929）、2707 同版修复二（补丁 40：进度行只显示计数，`eccbfbf6`，run 53164988594）、2708 一轮（补丁 62 + workflow，`22910086`，run 53304995213）依次叠加
- 正式版修复后状态：26.12.1.16 / 2694，formal 分支 HEAD `c2302af2`（代码 `8bdd2c8f`
  + workflow 期望单独提交；26.12.1.15 为 `2670024c`，.14 为 `40aad30b`，.13 为 `27c8e94c`，
  .12 为 `0daaf0d6`，.9 为 `4e9e342b`），CI run（见 README 校验结果），APK
  `MyBox-26.12.1.16-arm64-v8a`
  （补丁 29 FAB 解锚底栏由其他 AI 会话直接提交 formal 后补录；supersede 补丁 27
  锚定定位，补丁 28 滚动迟滞+切换锁定不变，设计参考 NekoBoxForAndroid 1.4.2-rev-24，
  见 README 补丁 27/28/29 节。26.12.1.3 / 2681 真机启动失败：补丁 13 的 DNS reject
  规则带 route-only `disable_cache`，被 sing-box alpha.16 严格解码拒绝；修复已折进补丁 13）
  （15、16、17、18、19、20、21、22、23、24、25、26、27、28、29、30、31、33、34、35 二十块补丁，见第 0 节；另有 00b、00c 两个前置补丁。补丁 30 路由规则状态检测经 .10–.12 迭代、.12 为最终版，只保留最终形态一块；补丁 31 为 26.12.1.13 的顶部闪电测速 IPv6 修复；补丁 33 为 26.12.1.14 的路由节点告警确认/熄屏不探测，无 32 号；补丁 34 为 26.12.1.15 的路由节点只在在用流量异常时探测；补丁 35 为 26.12.1.16 的改完一条返回保留未改失败行/只重测新节点）
- 补丁目录：本文件同目录（patches 分支根目录）

## 0. 补丁一览与顺序

按顺序贴（文件名即顺序）。00a 必须最先；00 是测试版身份，正式版见第 5 节；
15、16、17、18、19、20、21、22、23、24、25、26、27、28、29、30、31、33、34、35、36、37、38、39、40、41–62 是正式版修复/撤销/新增与上游选择性跟进（无 32 号），必须在 14 之后、按 15 → 16 → 17 → 18 → 19 → 20 → 21 → 22 → 23 → 24 → 25 → 26 → 27 → 28 → 29 → 30 → 31 → 33 → 34 → 35 → 36 → 37 → 38 → 39 → 40 → 41 → 42 → 43 → 44 → 45 → 46 → 47 → 48 → 49 → 50 → 51 → 52 → 53 → 54 → 55 → 56 → 57 → 58 → 59 → 60 → 61 → 62 的顺序贴。补丁 43 升内核到 sing-box v1.15.0-beta.6，nb4a.properties 的 SINGBOX_VERSION 需同步改为 v1.15.0-beta.6（该文件不在补丁内）。

| 顺序 | 补丁 | 对应要求 | 说明 |
|---|---|---|---|
| 1 | 00a-strings-crlf-to-lf.patch | 前置 | strings.xml CRLF→LF；新底包若已是 LF 则跳过 |
| 2 | 00b-versioncode-override.patch | 前置 | build.gradle.kts 加 `-PoverrideVersionCode` 支持（正式版 versionCode 不是 5 的倍数时必需；v26.12.1 换底包时丢过一次，CI 出 2800 报错） |
| 3 | 00c-arm64-only-splits.patch | 前置 | Helpers.kt 只出 arm64-v8a（上游默认 4 个 ABI，多出的包会让工作流 ABI 校验失败；同 00b，换底包时丢过一次） |
| 4 | 00-test-identity.patch | 测试版身份 | 包名 test1 / 应用名 MyBoxTest；正式版不贴，见第 5 节 |
| 5 | 01-theme.patch | 1 主题 | 42 文件 |
| 6 | 02-telegram-sidebar.patch | 2 删侧边栏 Telegram | 2 文件 |
| 7 | 03-strategy-group.patch | 3 策略组 5 项 | 25 文件，最大一块（v26.12.1 版已去掉 2 个 forExport hunk，上游自己加了该参数） |
| 8 | 04-strategy-retained.patch | 4 保留策略组功能 | 3 文件 |
| 9 | 05-balance-switch.patch | 5 分配流量开关 | 1 文件 |
| 10 | 06-dead-features.patch | 6 死功能修复 | 6 文件 |
| 11 | 07-settings-title.patch | 7 标题改名 | 1 文件 |
| 12 | 08-sticky-switches.patch | 8 粘性开关位置 | 3 文件 |
| 13 | 09-connection-chain.patch | 9 代理链显示 | 11 文件（版本化 libcore 补丁目录名随 SINGBOX_VERSION：v26.12.1 是 alpha.15，.25-preview 是 alpha.16，.27-preview 是 alpha.17，v26.12.12 是 beta.1） |
| 14 | 10-connection-icons-layout.patch | 10 图标/布局 | 4 文件 |
| 15 | 11-connection-traffic.patch | 11 流量显示 | 1 文件（仅核心函数，其余行随 10/09，见 README） |
| 16 | 13-ipv6.patch | 13 IPv6 | 5 文件；AAAA reject 规则不得带 server/disable_cache/rewrite_ttl/rcode（alpha.16 严格解码，26.12.1.4 修复） |
| 17 | 14-smart-routing.patch | 14 分应用智能分流 | 11 文件 |
| 18 | 15-play-routing-fixes.patch | 正式版修复 26.11.24.1 | 6 文件：去内置 Play 路由规则、去 getRules() 整段；“多选”图标 hunk 在 v26.12.1 上游已修，不再含 |
| 19 | 16-blist-routing-fixes.patch | 正式版修复 26.11.24.2 | 15 文件：QUIC 全套删、DNS 隔离去 AdGuard + 补规则 7、reject 提前桶删、Telegram 补全删、下载分裂删、Play DNS 改 append |
| 20 | 17-subscription-no-change-dialog.patch | 正式版修复 26.11.24.3 | 2 文件：订阅更新无变化时只弹 snackbar、不弹居中对话框（按 .85） |
| 21 | 18-backup-window-insets.patch | 正式版修复 26.11.24.4 | 1 文件：工具页 BackupFragment 恢复 .85 的 ListListener 3 行，底部按钮不再被导航栏遮挡 |
| 22 | 19-custom-icon-window-insets.patch | 正式版修复 26.11.24.5 | 1 文件：工具页 CustomIconFragment 照搬备份页做法加 ListListener 3 行，底部按钮不再被导航栏遮挡 |
| 23 | 20-strategy-group-save-restart.patch | 正式版新增 26.12.1（要求 16） | 1 文件：编辑当前在用的策略组并保存，代理正在运行时自动 reload 重启一次 |
| 24 | 21-subscription-card-restore.patch | 正式版修复 26.12.1.1（要求 17） | 2 文件：订阅卡片恢复到 .85（删 renderSubscriptionInfo / groupTrafficProgress 及布局进度条）；即 26.11.24.6 的提交 8d015032，换底包时因没写成补丁而丢过，这次补进补丁集 |
| 25 | 22-revert-bottom-bar-styles.patch | 正式版撤销 26.12.1.2（要求 18） | 10 文件：撤销上游 .12.1 底部控制栏三种样式——删设置/键/文案/数组，MainActivity 与 StatsBar 样式写死 2（经典凹槽）；现代容器与悬浮分支保留不显示 |
| 26 | 23-revert-motion-intensity.patch | 正式版撤销 26.12.1.2（要求 19） | 12 文件：撤销上游 .12.1 动效强度调节——删设置/档位对话框/键/文案/数组，SmoothMotion.level() 写死 0，修对话框与单选弹窗两处 0 档回退；引擎保留恒关闭 |
| 27 | 24-hide-learn-switch.patch | 正式版修复 26.12.1.3（要求 21） | 1 文件：恢复隐藏「从连接中学习」死开关（隐藏行在 v26.12.1 rebase 时丢失、26.12.1.2 可见；功能继续搁置不移植） |
| 28 | 25-fab-classic-compensation.patch | 正式版修复 26.12.1.5 | 2 文件：经典底栏隐藏时 FAB 容器反向补偿 `-stats.translationY`，StatsBar 无条件通知边界变化，恢复 .85 飞机按钮完整常驻 |
| 29 | 26-drawer-connections-order.patch | 正式版调整 26.12.1.5 | 2 文件：侧边栏 `nav_connections` 移到可选 `nav_dashboard` 之前，紧贴自定义路由下方；同步顺序契约测试 |
| 30 | 27-bottom-bar-fab-unified-motion.patch | 正式版优化 26.12.1.6（要求 24） | 4 文件：StatsBar 单一 ValueAnimator 进度（显示 240ms/隐藏 200ms/FastOutSlowIn）一体平移底栏与 FAB，Connecting/Stopping 保持目标，Behavior slide/hide-on-scroll 与 FAB show/hide 缩放禁用；supersede 补丁 25 运动模型；BottomBarMotion 数学+单测 |
| 31 | 28-bottom-bar-scroll-hysteresis-switch-lock.patch | 正式版修复 26.12.1.7（要求 25） | 6 文件：滚动判定迟滞（隐藏 32dp/显示 20dp/fling 显示 40dp/400ms 方向锁/64dp 破锁/到顶与不可滚动强制显示，短列表常驻），切换锁定窗口吸收 reload 中间态 Stopped（6000ms 超时、手动停止豁免），内容冻结，status_title/status_ip 几何固定，silent 测试三路去重 |
| 32 | 29-fab-deanchored-from-bottom-bar.patch | 正式版修复 26.12.1.8（要求 26） | 4 文件：FAB 容器解锚底栏（layout_gravity bottom|center 固定凹槽位），translationY=(1-progress)·hiddenDelta 只随同一进度，几何只用布局值；supersede 补丁 27 锚定定位，补丁 28 不变；其他 AI 提交 formal 后补录 |
| 33 | 30-route-node-health.patch | 正式版新增 26.12.1.12 最终版 | 16 文件：路由规则状态检测——启用规则指向的单节点探测（最多 10 个、并发 2、跳过策略组）、结果跨进程持久化与 epoch 时效、配置页结果 2 分钟内复用、:bg 事件+TrafficLooper 巡检（省电）、告警条逐行直达编辑、顶部闪现、route-warning-v2 高重要性通知、同签名只提醒一次、⋮ 总开关+工具栏闪电手动测速；.10–.12 迭代只留 .12 最终形态 |
| 34 | 31-fix-ipv6-urltest-policy.patch | 正式版修复 26.12.1.13 | 4 文件：顶部闪电测速对 IPv6 节点恒「不可用」的修复——`buildConfig` 的 `Libcore.setDirectIPv6Policy` / `NetworkIPv6Detector.syncToCore()` 不再跳过 `forTest`（`:main` 进程 Go 侧 `policyIPv6Mode` 原本一直是零值 Disable，guard 把 dns-direct 的 AAAA 全压掉）；`inspectDefaultPhysicalNetwork()` 在 underlying 缺失/是 VPN 时回退扫描 `cm.allNetworks` 物理网并优先带公网 IPv6 的候选；新增 `DirectIpv6PolicyWiringTest` 与 `choosePhysicalCapabilities` 单测 |
| 35 | 33-route-node-alert-confirm.patch | 正式版修复 26.12.1.14 | 2 文件：路由节点告警防误报——单次失败只算疑似，后台 8s/20s、前台/手动 3s 复测确认全失败才记 FAILED；标记新失败前要求底层网络已验证 + 当前主节点对照探测通过，否则按本机网络问题不标红不通知；熄屏完全不探测，亮屏巡检 10 分钟一轮、亮屏补测；过期（>3 分钟）FAILED 打开 App 先复核。无 32 号补丁，编号按 formal 提交 40aad30b 的标注 |
| 36 | 34-route-node-in-use-probe.patch | 正式版修复 26.12.1.15 | 5 文件：路由节点取消定时巡检，只在在用流量异常时探测——TrafficLooper 喂 per-node tx/rx 记账，rx 在涨零探测判恢复；有 tx 没 rx 15 秒/≥2KB、近期用过节点静默 10 分钟、切网络 epoch 后 15 秒三触发；确认 15s+45s 复测连败 3 次、退避 10/20/40 分钟；本机断网判定对照优先于 VALIDATED；系统通知只发在用节点，备用路由只标红 |
| 37 | 35-route-node-edit-keep-rows.patch | 正式版修复 26.12.1.16 | 7 文件：改完一条返回保留未改的失败行——探测中不再清空失败规则行（新文案 `route_node_checking_keep_rows` 四份 strings）；已定结论在复测期间不翻成「检测中」（`keepDecidedResultDuringProbe`）；返回只重测新节点（`routeNodeEditRetestIds` 取代 `routeNodeOutboundIds`） |
| 38 | 36-route-node-quiet-and-grace.patch | 正式版修复 26.12.12.1；26.12.12.6/2703 并入亮屏快档 | 9 文件：改规则时不再打断——规则变更重载通过跨进程标记跳过 epoch 作废/清提醒/全量重测；路由页与编辑页 10 分钟静默窗口，删模态详情框、不发系统通知；流量异常门槛 30 秒/8KB、后台探测超时保底 8 秒、确认失败先等 30 秒观望（真实 rx 回来即判恢复）；策略组主代理的对照探测改用组内当前选中的出站节点；2703：亮屏且节点 60 秒内有流量时卡顿窗口 15 秒、复测 +5s/+10s（约 30 秒），熄屏/闲置沿用 30 秒、15s+45s（`routeRuleNodeTier`，新增 RouteNodeFastTierTest） |
| 39 | 37-route-editor-dirty-guard.patch | 正式版修复 26.12.12.1 重出（2697） | 5 文件：路由编辑页没改也弹“是否保存修改”——`rr_*` 映射控件全部 `app:persistent="false"`（回填显示值不再写 `profileCacheStore`）；监听器忽略 `rr_` key；`needSave()` 改成与打开时的 `RouteDraft.signature()` 快照比对（只序列化规则真正保存的 12 个字段，旋转/重建用 instance state 还原，预填新建仍确认一次）；`RouteRulePreferences` 的 `rr_` 前缀收成 `KEY_PREFIX`；新增 `RouteSettingsDirtyContractTest` 4 用例 |
| 40 | 38-export-menu-title.patch | 正式版修复 26.12.12.1 再重出（2697 不变） | 4 文件：导出菜单文案固定「导出配置（本组）」——菜单 XML 默认标题原为「导出」、代码只在切换分组时动态改名，首次打开露出默认文案；新增字符串 `action_export_group_config`，XML 默认标题与动态改名恒定用它，不再随分组/搜索变化 |
| 41 | 39-subscription-update-cancel.patch | 正式版新增 26.12.12.1 三重出（2697 不变） | 8 文件：订阅更新中可取消——更新中分组卡片在编辑按钮位置显示取消按钮；`GroupUpdater` 登记 job+token、`cancelUpdate()` 真取消且旧任务回调不误清新状态；`RawUpdater` 请求移 IO 线程可取消等待、各阶段 ensureActive 检查点、回退逻辑不吞 CancellationException；字符串 en/zh-rCN/zh-rTW 三份；新增契约测试 5 用例 |
| 42 | 40-url-test-auto-retry.patch | 正式版新增 26.12.12.2 最终版（2699；2698 首版并入；26.12.12.3/2700 修订并入，不改版本号）；26.12.12.5/2702 并入上游 f3df457e 的 TestInstance 部分；26.12.12.6/2703 复测提速；27.1.1/2707 同版修复：复测结果显示 | 19 文件：连通性测试设置新增「失败自动重试」区（开关默认开；并发默认 2（2703 前 1，已存值不变）；最多默认 10，0=不限、超过只重试前 N 个；失败占比默认 30，0/100=不限；关闭时数字项禁用；三条说明文字）；`urlTest()` 第一轮行为不变，与复测共用 `runBatchUrlTest`；只有 status==3 且 `isTransientUrlTestError` 判为偶发（超时/断流/重置等；证书/认证/NXDOMAIN/拒绝/插件/配置错误不算，未知按偶发）的进候补；`planUrlTestRetry`（关闭/空/全失败/失败数>5 且占比超限跳过，≤5 免占比）+ `orderUrlTestRetryCandidates`（之前可用且延迟低的优先，再按原顺序）取前 N；入队节点保持首轮失败结果与失败名次（27.1.1/2707 起；复测在 `ProxyEntity.copy()` 上进行，不改行缓存实例），复测结果到达后替换；先等第一轮 `TestInstance.liveCount` 归零（100 ms 轮询、8 s 上限）再等 500 ms，`min(复测并发, N)` 复测同一 targetUrl，复测单次超时 `max(5000, min(2×t, t+5000))`（`UrlTest` 的 `timeoutOverride`），快速偶发失败等 300 ms 再试一次（超时不再试）（每节点最多 2 次，只落库最终结果），进度「重试 x / y」独立计数，复测阶段一开始即显示「准备重试 N 个节点…」；对话框主行保持最后一个已完成的复测结果，进度行（对话框与最小化通知）只显示「重试 x / y」（`UrlTestRetryDisplay` 按 id 记在测节点与最后完成节点，多 worker 不互相覆盖；复测结束对话框停留 1.2 s 显示最后结果；27.1.1/2707 起；「· 测试中 节点」一版已于 2027-01-02 撤回）；21+7+1 单测 + UrlTestRetryDisplayTest 4 例；2698→2699→2700 迭代只留最终形态 |
| 43 | 41-utls-fingerprint-compat.patch | 上游选择性跟进 26.12.12.3（2700），上游 b1490e6d | 3 文件：uTLS 指纹兼容：按 TLS 类型处理 fp=unsafe，未知指纹在自动组中隔离（libcore utls_compat.go + box.go 钩子 + 测试）。未移植：流量统计 XML（我们的布局无该问题） |
| 44 | 42-base64-vless-import.patch | 上游选择性跟进 26.12.12.3（2700），上游 9443b0ff | 2 文件：Base64 编码的 VLESS 节点导入 + 兼容测试 |
| 45 | 43-sing-box-beta6.patch | 上游选择性跟进 26.12.12.3（2700），上游 7d35179b 43326beb 2271e424 6823f0c1 | 35 文件：内核 sing-box v1.15.0-beta.1 → beta.6：libcore go.mod、legacy TLS fragment 迁移、autoselect/VLESS IPOnly、urltest/loadbalance/autoselect OutboundReference、WireGuard peer、版本化 sing-box 补丁目录改为 beta.6 并在 beta.6 上重新生成。保留我们的 appsticky（sticky_by_app）。未移植：测速/上传统计 UI、路由编辑器 route_only/新嗅探 UI、remote_rules 托管缓存、autoselect site-memory。注意：nb4a.properties 的 SINGBOX_VERSION=v1.15.0-beta.6 不在补丁里（随身份/版本文件处理） |
| 46 | 44-pure-ip-rule-sets.patch | 上游选择性跟进 26.12.12.3（2700），上游 255ca59b | 6 文件：识别纯 IP 规则集，不放进 dns.rules；InspectRuleSetKind 去掉上游托管远程缓存分支，沿用我们的 externalAssetsPath/srs 缓存命名 |
| 47 | 45-protocol-hy2-reality-anytls-masque.patch | 上游选择性跟进 26.12.12.3（2700），上游 11f643df 4a640f64 967bb281 | 63 文件：协议修复：Hy2 证书指纹获取/锁定保护、严格订阅解析与事务式更新、beta.5 引用校验、Reality/AnyTLS 解析、官方 MASQUE 客户端。判断：保留我们宽松的路由规则缺失目标处理（跳过+提示/回退），不采用上游 fail-closed；链/前置严格校验保留。未移植：托管规则缓存、LatencyPanel 旋转修复、公共规则缓存复用 |
| 48 | 46-mixed-inbound-subscription-hy2-dup.patch | 上游选择性跟进 26.12.12.3（2700），上游 8eec13a9 | 8 文件：关闭混合入站时主进程经 box_proxy unix socket 更新订阅；Hy2 重复节点误拦修复 |
| 49 | 47-gb-unit-region-fix.patch | 上游选择性跟进 26.12.12.3（2700），上游 cc6d2eca | 5 文件：GB/GiB/Gbps 不再被识别成英国（RegionExtractor/CountryFlagUtils/LiveUpdateFormatter + 测试）。未移植：多出口加固、BalancerCountries |
| 50 | 48-subscription-ua-reset.patch | 上游选择性跟进 26.12.12.3（2700），上游 3ea95e8d | 10 文件：订阅 User-Agent 启动时不再被重置，只有显式“更新现有订阅”才改未锁定分组；UA 预设加“自定义”。未移植：贡献者主页。26.12.12.6/2703 仅上下文重生成（zh-rTW 整文件 hunk 带上补丁 40 新增的 `connection_test_retry_preparing`）；27.1.1/2707 同版修复再次仅上下文重生成（带上 `connection_test_retry_progress_testing`）；2027-01-02 再次仅上下文重生成（该字符串已删，hunk 去掉此行） |
| 51 | 49-dns-hosts-bootstrap-reuse.patch | 上游选择性跟进 26.12.12.3（2700），上游 e9f53d1c | 2 文件：dns-direct / dns-remote / dns-sub-* 的 domain_resolver 优先复用内置与自定义 DNS Hosts（按 IPv6 模式检查有可用 IP，否则回退 dns-local / dns-direct）；DNS Hosts 域名小写化。上游 extractDnsHost/buildDnsHostsMap 等辅助函数来自未移植的中间提交，改为内联取 host |
| 52 | 50-restart-crash-route-editor-guards.patch | 上游选择性跟进 26.12.12.3（2700），上游 6db856d4 faeaf84c | 5 文件：进阶设置“需要重启”Snackbar 在页面销毁后点应用闪退修复；路由编辑页保存离开后不再刷新已销毁页面；resolve 动作 DNS server 预校验（按运行时 tag，fake-ip 时含 dns-fake）。未移植：侧栏返回/ConfigurationReturn/SeamlessAppBar/MenuScrim（我们没有该 UI）、route_only |
| 53 | 51-subscription-403-direct-fallback.patch | 上游选择性跟进 26.12.12.3（2700），上游 db5ce917 | 2 文件：自动模式（优先代理）且代理已连接时，所有 UA 经代理都返回普通 HTTP 403，则用首选 UA 直连重试一次。保留我们的“仅在连接时更新”选项（上游删除），开启该选项的订阅不回退直连。上游 SubscriptionDownload 类在我们的树里不存在，改为在 RawUpdater 内联实现 |
| 54 | 52-settings-search.patch | 上游选择性跟进 26.12.12.3（2700），上游 1e3b1ca9 | 27 文件：设置搜索：读取打包的设置 XML 标签建索引（不读取实际值），结果跳转到目标页并高亮；URL 测试“失败自动重试”加入搜索别名；5 条字符串覆盖 20 个语言目录。未移植：同提交的订阅下载/探测策略/延迟面板/首页 IP 隐藏等 |
| 55 | 53-background-power-wakelock-tiers.patch | 上游选择性跟进 26.12.12.4（2701），上游 a70b7ed6 | 36 文件：后台功耗/CPU 优化与唤醒锁分级节能（回调按 IBinder 记、选择器更新只发前台、主进程网络监听随可见性、后台暂停出口 IP/静默测速、通知与小部件不变不重发、PackageCache 按需重载、订阅定时更新需联网、网络事件过滤、关唤醒锁时放慢后台刷新/落库并放宽 TCP keepalive；libcore autoselect 持久化缓存与跳写、urltest 取消后不拨备用并复用 TLS 会话、日志少 Stat）。未移植：TrafficCadence/ChartSampling（依赖未移植的 .34 通知节奏重构）、LiveUpdateCard 封装、landingIpMode、ProbePinnedMemberAsync。2706 同版重编修订（`b269d4a5`）：亮屏后台通知栏测速（listenPostSpeed）有流量 2 s / 无流量 6 s（去掉不持唤醒锁时退避 15 s，持不持唤醒锁同档；性能优先 2 s / 3 s），轮询表抽到 `TrafficLoopDelayPolicy.kt` + `TrafficLoopDelayPolicyTest.kt`（+2 文件） |
| 56 | 54-upstream-79-core-ui-protocol-fixes.patch | 上游选择性跟进 26.12.12.5（2702），上游 b7248c14（.79） | 27 文件：autoselect/urltest/loadbalance 关闭清理、定时器重排、取消不记失败；主界面选择器/小部件同步（selectedProxy 对齐、PROFILE_ID 时先刷小部件）、BaseService 回调注册/关闭加锁；后台订阅更新/TCP 测试/网卡监视改用 `resolveActivePhysicalNetwork()`（不用陈旧 Network）；libcore 共享日志截断修复；去掉跨节点共享的 urltest TLS 会话缓存（撤销补丁 53 中该项）；VLESS XHTTP；仅 geoip:private 的规则不再判空；Trojan/ShadowTLS 去重含密码；Clash TUIC 带 ip 保留 SNI；域名改写 SNI 覆盖 TUIC/AnyTLS/Juicity；分应用反选用快照；TrafficStatsDb PRAGMA moveToFirst。未移植：图表采样/GAP（ChartSampling，依赖未移植的 .34）、小米焦点岛 onFocusReady（依赖未移植的 LiveUpdateNotification，我们的焦点参数无异步权限门，不存在该问题）、默认规则 rulesFirstCreate（补丁 15 已删 getRules() 默认规则创建）、CHANGELOG/RELEASE_NOTES/nb4a |
| 57 | 55-loopback-subscription-http-sni-link.patch | 上游选择性跟进 26.12.12.5（2702），上游 4e2c061d（.82）部分 | 9 文件：回环订阅（127.0.0.0/8、localhost、::1）固定本地直连——跳过仅代理模式限制与明文/未连接警告（“仅在连接时更新”的确认与定时过滤保留），libcore ForceDirect 对回环主机不走外部 DNS、不 protect；只带 `?sni=` 的 http/https 代理链接在多行订阅中不再被当成订阅 URL 跳过（HttpLinkParseTest）。非回环订阅的补丁 51 规则不变（从不回退直连）。上游 SubscriptionDownload 类不存在，判定函数放在新文件 SubscriptionLoopback.kt。未移植：单 URL 探测、超时菜单、实时排序、批量测速提速 |
| 58 | 56-route-node-main-node-alert-and-flapping.patch | 正式版新增 26.12.12.6（2703）；2704 闸门不再要求 VALIDATED；2705 路由闸门共享直连检测、去重、强制门户 | 8 文件（2705 起含 RouteNodeHealthTest.kt）：当前主节点失效提醒——监控 selectedProxy（策略组取实际出站叶子），亮屏 10 秒卡顿 + 立即/+5s/+10s 三次探测全失败、熄屏 30 秒 + 15s/45s；网络闸门 = 直连 204/TCP53 检测单独决定（受保护 socket，不经主节点；2704 起不再要求 VALIDATED，国内很多 ROM 不置位），不通则不提醒、1 分钟后再试；切换节点/换网 15 秒内不判；任一次测通清零确认，主节点测通冷却亮屏 2 分钟/熄屏 10 分钟，失败退避 10/20/40 分钟，提醒仍在不重复；「当前节点 X 不可用」独立通知，恢复/换节点/关开关/停服务撤掉；反复中断提示（30 分钟内 ≥3 次失败→恢复发一条「不稳定」提示，每节点 2 小时一次，窗口内压普通提醒、持续失败 10 分钟仍提醒一次，主节点与路由节点共用）；2705：路由规则节点闸门对照不通或没有对照时跑共享直连检测（10 秒复用，不看 VALIDATED，改的是补丁 33/34 的 `isRouteNodeNetworkIssue`），直连检测任一 204 通、有非 204 响应（强制门户）即不通、TCP53 只在 204 全无响应时算；路由节点就是当前主节点时只发主节点提醒、反复中断只由主节点记、路由检测先确认时交给主节点复核；RouteNodeMainHealthTest 30 用例 |
| 59 | 57-traffic-charts-switch.patch | 上游选择性跟进 26.12.12.7（2706），上游 e9f21d71（.86）改写 | 22 文件：高级设置「启用流量图表」开关（默认开，广播即时生效）；关闭时停流量历史/实时图表/内核应用与工具箱排空、隐藏侧栏入口；节点计数、routeTrafficTotals→RouteNodeHealth（补丁 34/36/56）、ActiveOutboundTracker、通知网速、补丁 53 不受影响 |
| 60 | 58-multi-select-more-menu-batch-export.patch | 上游选择性跟进 26.12.12.7（2706），上游 9abddacb（.97）改写 | 10 文件：多选工具栏「反选」（`ic_baseline_compare_arrows_24`）+ ⋮ 更多（导出所选、URL/TCP/测速所选、清除所选测试结果/流量、删除所选）；batchTcpPing 真跑 TCP；节点选中对勾按 primaryColor 亮度自动选黑/白；未取 ProfileNameView、SmoothMenuPopup（树里没有） |
| 61 | 59-route-trace-fakedns-resolve.patch | 上游选择性跟进 26.12.12.7（2706），上游 ae93b072（.88）+ 889684ea（.90）净效果 | 21 文件：路由追踪 FakeIP 下不隐式解析、resolve 规则按自身 server/strategy 解析（BoxInstance.rulesContext）、纯 IP 规则无真实 IP 时报跳过、解析失败返回 resolve_failed；FakeDNS/解析目标说明改正；未取 .88 ConfigBuilder 隐式 resolve（.90 已删） |
| 62 | 60-selector-startup-sync.patch | 上游选择性跟进 26.12.12.7（2706），上游 da293490（.89）选择器部分 | 3 文件：内核启动后立即选中当前配置 tag（仅 selector）；selector_OnProxySelected 节点已在运行时直接返回不改写 DataStore——**部分撤销补丁 54（.79）的更严守卫**；未取「隐藏卡片流量」UI |
| 63 | 61-strategy-probe-speedup-tuning.patch | 上游选择性跟进 26.12.12.7（2706），上游 7970bd5e（.95）+ MyBox 扩展 | 23 文件：autoselect 按组 probe_concurrency(1–16)/probe_timeout(1–15 s)、失败成员快速复测（只复测冷启动/曾可用，≤2.5 s，已知不可用不复测）、统计页检测中 1 秒刷新；**扩展到最低延迟 urltest 组**（libcore/protocol/urltest `ProbeSettings`）；**留空保持 MyBox 默认 5 s（故障转移 3 s）/ 并发 autoselect 8、urltest 6，不跟随全局 URL 测试设置（偏离上游）**；UI「高级设置 → 健康检查与切换 → 检测超时/检测并发数」，loadbalance 策略隐藏；BalancerBean v13（仅设值时写） |
| 64 | 62-upstream-27111-strategy-member-sync-awg-log-redaction.patch | 上游选择性跟进 27.1.1.1（2708），上游 4d81fe0e（v27.1.1.1-preview）+ 701bcf1e + c46e1994（v27.1.1.2-preview，仅 SendLog） | 25 文件：删除节点后运行中 autoselect 组同步成员（PROFILES_DELETED 广播 → BaseService 去抖同步；Go RemoveStrategyMembers/RemoveMembers；所有删除路径发通知，批量删除统一 ProfileManager.deleteProfiles）；MyBox 适配：SupportsStrategyMemberRemoval，仅 autoselect 在线删，最低延迟 urltest/负载均衡保持到重建；AmneziaWG 桥 Close 先 Down、流退出后再 Close；SendLog 脱敏加固 + SendLogRedactionTest。不取 beta.8 部分（go.mod、DeviceHostname、WireGuard 出站列表、IPMatchPTR、CreateEndpoint 桩）与运行时配置导出/排障 ZIP |

无 32 号补丁：26.12.1.14 的 formal 提交直接标注 patch 33，编号照此走。
无 12 号补丁：要求 12（连接时间）底包→test6 净 diff 为 0（.24 自带，test6 恢复），
换底包时无需操作。无 15 号补丁：要求 15（从连接中学习）已搁置，见 README。
15、16、17、18、19、20、21、22、23、24、25、26、27、28、29、30 不是要求编号，是正式版修复/撤销/新增补丁（26.11.24.1 / 26.11.24.2 / 26.11.24.3 / 26.11.24.4 / 26.11.24.5 / 26.12.1 / 26.12.1.1 / 26.12.1.2 / 26.12.1.3 / 26.12.1.5 / 26.12.1.6 / 26.12.1.7 / 26.12.1.8 / 26.12.1.12），
正式版身份（包名/应用名/版本号）不含在内，见第 5 节。

## 1. 拉新版上游

```bash
# 在本地 test1 仓库（~/workspace/ownbox/test1）操作；不要动 base / formal 分支
cd ~/workspace/ownbox/test1
git fetch origin
git checkout -b rebase-<新版本> origin/main        # 或新版对应的 tag，如 v26.12.xx
git log --oneline -3                               # 记下新底包 commit，填到本手册顶部
```

- 新分支名建议带版本号（如 `rebase-26.12.01`），与旧的 test1 / formal 分支分开。
- 先确认新底包能干净检出、文件结构无大改（尤其注意 `app/src/main/res/values/strings.xml`
  的行尾是 LF 还是 CRLF，决定 00a 是否跳过）。

## 2. 逐个打补丁

```bash
PATCHES=~/workspace/ownbox/patches
for p in 00a-strings-crlf-to-lf 00b-versioncode-override 00c-arm64-only-splits \
         00-test-identity 01-theme 02-telegram-sidebar \
         03-strategy-group 04-strategy-retained 05-balance-switch 06-dead-features \
         07-settings-title 08-sticky-switches 09-connection-chain \
         10-connection-icons-layout 11-connection-traffic 13-ipv6 14-smart-routing \
         15-play-routing-fixes 16-blist-routing-fixes 17-subscription-no-change-dialog \
         18-backup-window-insets 19-custom-icon-window-insets \
         20-strategy-group-save-restart 21-subscription-card-restore \
         22-revert-bottom-bar-styles 23-revert-motion-intensity \
         24-hide-learn-switch 25-fab-classic-compensation \
         26-drawer-connections-order 27-bottom-bar-fab-unified-motion \
         28-bottom-bar-scroll-hysteresis-switch-lock \
         29-fab-deanchored-from-bottom-bar 30-route-node-health \
         31-fix-ipv6-urltest-policy; do
  echo "== $p =="
  git apply --check "$PATCHES/$p.patch" || { echo "$p 贴不上，先停下处理冲突"; break; }
  git apply "$PATCHES/$p.patch"
done
git status --short | head -30
```

- 每块先 `--check` 再贴；某块失败就停下，按第 3 节处理，不要跳过继续贴后面的
  （后面的块可能依赖前面的内容）。
- 00a 若 `--check` 失败且新底包 strings.xml 已是 LF：跳过 00a，继续下一块。
- 00 若做正式版：跳过 00，改按第 5 节做正式版身份。
- **补丁文件若用 `git show` 重新生成，必须用二进制模式**：`git show --binary`，
  或 Python 里用 bytes 而不用 text 模式——text 模式的通用换行会吃掉 CRLF 文件里的
  `\r`，导致 00a 及所有含 CRLF 上下文的块贴不上；缺 `--binary` 时 01 里 10 个 PNG
  删除的二进制内容会丢成 “Binary files differ”，同样贴不上（v26.12.1 换底包时
  踩过这个坑）。

## 3. 有冲突只解决冲突处

- 冲突时 `git apply` 会报 `patch does not apply` 并指出文件和行号。用
  `git apply --reject` 生成 `.rej` 文件，或手动打开冲突文件，只改冲突的那几行：
  保留上游的新内容，把补丁的改动挪到对应的新位置上。
- 不要把整个文件重写、不要按旧版从头移植——补丁集的意义就是只动冲突处。
- 常见冲突点（按本次经验）：
  - `strings.xml`：上游新增/改名了字符串键。只处理冲突的键；其余键照贴。
    16 删 `block_quic` / `block_quic_summary` 两键——若上游改了这两个键的
    文案，先看改了什么再决定删不删。
  - `BalancerSettingsActivity.kt`：策略组页是改动最密的文件（03/04/05/06/07/08
    六块都碰它），上游若改了同一区域，按行对齐后逐块贴。
  - `ConfigBuilder.kt`：03/06/13 三块都碰它；先贴 03，再贴 06、13。
    15、16 也碰它（15 删 Play 路由块，16 删 QUIC 块/AdGuard 行/reject 桶/
    Telegram 补全、改 Play DNS 插入点、补规则 7）：15 必须在 16 之前贴，
    两块的 hunk 各有各的位置，冲突时按注释里的编号（“8. Google Play…”、
    “7. 未拦截远程 DNS 兜底保护”）定位。
  - `ConnectionsFragment.kt`：09/10/11 三块；09 的调用点、10 的重写、11 的流量
    函数各有各的位置，冲突时按函数名定位。
  - `themes.xml` / drawable：上游换图标/主题色时，01 的图标删除与新增可能冲突，
    按文件逐个确认（删 PNG 的补丁带完整 index 行，文件内容变了会直接报错，
    不要硬贴——先看上游把图标换成什么了）。
- 解决完一块后，重新 `git apply --check` 该块，通过再继续下一块。
- 冲突解决后，把改动 `git add` 并提交（一个补丁一个提交，提交信息写补丁名，
  如 `rebase: apply 03-strategy-group`，方便以后回查）。
- **v26.12.1 换底包时的三处 CI 失败教训（正式版构建才暴露，贴补丁时看不出来）：**
  1. **版本化 libcore 补丁目录名**：`buildScript/lib/core/patches/v1.15.0-alpha.13/`
     是 09 号补丁建的；上游把 SINGBOX_VERSION 升到 alpha.15 后，目录必须同步改名
     （`git mv`），否则 CI 的 `test_patches.sh` 报 `no versioned sing-box patch directory`。
     目录名要跟 nb4a.properties 里的 SINGBOX_VERSION 对上。
  2. **上游已有的参数不要重复加**：03 号补丁给 `ChainGraphContext` 加的 `forExport`
     参数，上游 v26.12.1 自己已在参数表末尾加了；重复加会报 `Conflicting declarations`，
     构建在 `compilePreviewReleaseKotlin` 失败。改编时先查上游有没有同名参数，
     有就只留补丁里用它的地方（`forExport = true`、`!forExport` 条件），删掉声明与传参。
  3. **只在 formal 分支上的构建配置会丢**：`-PoverrideVersionCode`（00b）与
     arm64-only splits（00c）本来只存在于 formal 分支，不在编号补丁里；换底包后
     CI 分别报 `Unexpected versionCode (2800); expected 2678` 与
     `APK ABI is not arm64-v8a`。这两个配置现已收进 00b、00c 补丁，以后换底包
     不再丢；下次换底包前，先把 formal 分支与底包的 `app/build.gradle.kts`、
     `buildSrc/src/main/kotlin/Helpers.kt` 逐项对一遍，确认没有别的 formal-only
     改动被漏掉。
  4. **只在 formal 分支上的功能修复也会丢**：26.11.24.6 的订阅卡片恢复（提交
     `8d015032`）当时只提交到 formal，没写成补丁文件；26.12.1 换底包重打补丁时
     被静默丢掉，成品出厂就不带它，直到用户 2026-12-02 指出才补成 21 号补丁。
     教训：**任何直接提交到 formal 的修复，必须立刻写成补丁文件**；换底包前，
     先把 formal 分支与上一个正式版的提交逐个对一遍，确认每个提交都有对应的
     编号补丁，没有 formal-only 的功能改动被漏掉。
- **v26.12.1.25-preview 跟进时的五轮 CI 教训（2026-12-06）：**
  1. **单元测试步骤要带失败详情**：workflow 新增 `app:testPreviewDebugUnitTest`
     后首轮 6 个失败无详情，靠给 workflow 加 annotation（测试 XML 堆栈）才定位。
     以后新增 CI 步骤时同步加失败输出透传，日志 API 不可达时 annotation 是唯一通道。
  2. **上游契约测试会断言上游行为**：上游新增的契约测试（抽屉顺序、策略组偏好、
     Play enrichment、QUIC 文案）与 MyBox 有意改动冲突时，按 .85 行为适配测试并
     折进对应补丁（02/03/16），不要改产品代码迁就测试。
  3. **Kryo ByteBufferInput.getBuffer() 直接抛异常**：补丁 03 的 v6 嗅探用
     `input.getBuffer()[input.position()]` 偷看下一字节，Kryo 5.2.1 的
     ByteBufferInput.getBuffer() 抛 UnsupportedOperationException，所有 v6 blob
     反序列化失败且被 KryoConverters catch 吞掉（单测里又被 Logs.e 触发的
     Libcore UnsatisfiedLinkError 掩盖）。偷看字节用
     `input.getByteBuffer().get(input.position())`。教训：被 catch 吞掉的异常
     要靠单测 + 堆栈透传才看得见；迁移测试的 blob 布局必须与真实旧版 serialize
     逐字节对过（原名为 mybox-85-format 的测试写的其实是上游布局）。
  4. **有意排除在补丁集外的行也会丢**：「从连接中学习」隐藏行曾有意排除，
     v26.12.1 rebase 时丢失、死开关在 26.12.1.2 可见；现收进补丁 24。
     任何要保留的行为都必须进补丁集，没有“残留”例外。
  5. **sing-box 升版会把宽容解码变严格**：补丁 13 的 AAAA reject DNS 规则带
     route-only 的 `disable_cache`，alpha.15 忽略未知字段所以能启动，alpha.16
     改 UnmarshalContextDisallowUnknownFields 后 26.12.1.3 真机启动直接
     `decode config ... unknown field "disable_cache"`。以后 sing-box 升版，
     逐个核对每种 action 的字段归属（reject/predefined/respond 不得带
     server/disable_cache/rewrite_ttl 等 route-only 字段，克隆规则要显式清掉
     继承值）；无 action 的隐含 route/server 规则带 disable_cache 合法，不要误删。
- **v26.12.1.27-preview 跟进（2026-12-07，本轮零冲突）：**
  1. **升 sing-box 只改目录名就够**：.27-preview 从 alpha.16 升到 alpha.17
     （依赖整体上抬，sing-tun / sing-quic / protobuf / x/* 全变），但两个版本化
     libcore 补丁与两个回归测试**一行未改**，对 alpha.17 原样适用。可靠性靠本地
     先验：克隆官方 tag → 贴两个补丁 → `go test ./adapter ./experimental/clashapi
     ./route`；其次 `libcore` 目录 `go mod tidy && go build ./...` 与
     `go test ./protocol/{appsticky,autoselect,loadbalance,urltest}`。四者全过再推。
  2. **`.github/workflows/*` 写入会被 GitHub App 权限拦住**：Pickle 的 GitHub App
     没 `workflows` 权限，`git push` 与 Contents API 都报
     `refusing to allow a GitHub App to create or update workflow ... without
     workflows permission`。所以正式版构建工作流里的版本期望（`-PoverrideVersionCode`、
     `EXPECTED_VERSION_NAME/CODE`、`FINAL_APK`/artifact 名）无法自己改。要么把这三类
     文件的变化从提交里剔出、先推代码（本轮做法），要么请用户授予权限/自改这 10 行；
     **不要为了绕过它而把版本号改回旧值**（会与已装版本重名，用户分不清）。
  3. **上游 .26 的“清理不可用节点”是纯新增**：`ConfigurationFragment` 只改对话框
     里的批量删除 + 刷新节点数卡片，与补丁 28 的滚动透传不同区，不需改编；契约测试
     `SpeedTestAndroidContractTest` 上游同步放宽了断言，跟着底包走即可。
  4. **rebase 时把上游 nb4a.properties 带进正式版 = 白跑一轮 CI**：formal 第一版
     rebase 提交里 nb4a 仍是 `com.ownbox.app` / `26.12.1.27`，而 applicationId 由
     `buildSrc/.../Helpers.kt` 读根目录 `nb4a.properties` 的 PACKAGE_NAME 生成，
     所以编译、签名、DEX 全过，只在最后的 APK 身份自检报
     `Unexpected package (com.ownbox.app); expected com.ownbox.fork`（同时 versionName
     也会对不上）。dispatch 前先 `git diff <新底包> HEAD -- nb4a.properties`，确认
     只剩 PACKAGE_NAME / VERSION_NAME 两类改动（VERSION_CODE 保留上游值、靠
     `-PoverrideVersionCode` 覆盖）。

- **v26.12.12 换底包（2026-12-13，上游 71 个 preview 汇总成正式版，326 文件 +48k 行）：**
  1. **`git apply --3way` 基本用不上**：补丁文件的 index 行指向“前一块补丁贴完后”的中间
     blob，仓库里没有，3-way 直接回退成普通 apply。实际做法：`--check` 失败就
     `git apply --reject`，只手改 `.rej` 里的 hunk，再 `git show --binary` 重新生成补丁文件。
  2. **`--reject` 不会为“删除文件”生成 `.rej`**：23 号补丁删 `MotionIntensityDialog.kt`
     的那一段失败时**静默跳过**（上游改了该文件 2 行），只看 `.rej` 会漏。每块用 reject
     模式贴完后，必须对比“原补丁的文件清单”与“提交实际改动的文件清单”（`grep '^diff --git'`
     vs `git show --name-only`），删除/新增文件一个都不能少。
  3. **重新生成补丁文件要按提交 hash，别用 HEAD**：脚本一口气往后贴时 HEAD 已经是下一块，
     `git show HEAD` 会把下一块（24）的内容混进 23 号补丁。用
     `git log --format='%H %s' | grep "apply <补丁名>$"` 取对应提交。
  4. **上游新代码会引用被我们删掉的符号**：上游新增的 `syncSnackbarAnchorPosition()` 默认参数
     读 `DataStore.bottomBarStyle`（22 号补丁已删），贴补丁全过但会编译失败。贴完后按补丁
     删除的 `var/const/fun/string/array` 名逐个 grep 新树里的引用（`DataStore.x`、`Key.X`、
     `R.string.x`），有就改进对应补丁（这里改成 `style: Int = 2`）。
  5. **上游自己修了的就别重复改**：06 号 N3（fallback 保持 resolver 顺序）上游已写成
     `isPriorityMode() || isFallbackMode()`，该 hunk 直接丢弃。
  6. **路由“同一规则内并列条件按任一命中”**：这是 OwnBox 自己 ConfigBuilder 的
     `generatedSubRules` 拆分（初始提交就有，formal 早已带着），不是 sing-box beta.1 的语义
     变化（beta.1 changelog 只有 IKEv2 / MASQUE）。13 号 AAAA reject 是逐条克隆子规则再加
     `query_type`，14/15/16 的规则都是单字段，均不依赖跨字段 AND，无需改。
  7. **本地先验仍然有效**：Go 1.26.12（沙箱是 arm64，下 linux-arm64 包）+ 官方 v1.15.0-beta.1
     clone，`SINGBOX_SOURCE_REPO=<clone> bash buildScript/lib/core/test_patches.sh` 三包全过；
     `libcore` 里 `go mod tidy && go build ./... && go test ./protocol/{appsticky,autoselect,loadbalance,urltest}`
     全过（跑完把 go.mod 还原、删掉生成的 go.sum）。
  8. **workflows 权限这次没拦**：`test1-artifact-only.yml` 的版本号改动随换底包提交一起推上
     formal 成功；preview.yml / release.yml 仍保留 formal 版本（不跟上游 action 上抬）。

## 4. 跑验包检查

贴完、提交后，在 rebase 分支上做：

1. **树对比**：把新树与旧 test6 树按要求逐项核对——重点看 15 项要求涉及的文件
   是否都有对应改动（对照表见同目录 `README.md`），没有文件被漏贴、没有多余改动。
   可用 `git diff --stat <新底包> HEAD` 看改动规模是否与旧的底包→test6 规模
   （102 文件、+9089 / -3883）大致相当；明显偏小说明有块没贴上，明显偏大说明
   混入了无关改动。贴了 15、16、17、18、19、20、21、22、23、24、25、26、27、28、29、30、31、33、34、35 二十块后，规模应与底包→正式版 26.12.1.16
   （144 文件、+13236 / -5411，含 9 个身份文件与 preview/release 两 workflow 的
   action 版本回退；补丁集部分 136 文件、+12936 / -5391）大致相当；与正式版树
   对比时，9 个正式版身份文件 + preview.yml / release.yml（上游 action 版本上抬
   因 workflows 权限未进 formal）
   可以不同（见 README“校验结果”），其余文件必须一致。
   **最严的校验**：把 36 块补丁按顺序贴到全新底包副本上，再与 rebase 工作树
   `diff -r`——应当仅差正式版身份文件（v26.12.12 起为 7 个：上游把 OwnBoxWidgets.kt 里的
   ACTION_TOGGLE 挪走了，OwnBoxWidgetProvider.kt 多了 ACTION_REFRESH 也要改包名）+ 三个 workflow
   文件；更早为 9 个（.27-preview 底包另差 preview.yml /
   release.yml 两个 workflow，见上）；多出任何差异都说明某块补丁文件
   与实际改动不一致（v26.12.1 这次就是这么验出来的）。
2. **DEX 检查**：构建出 APK 后跑 `~/workspace/adfinger/verify_dex.py`
  （用法见 `~/workspace/custom-skills/apk_build_verification/SKILL.md`），
   检查 invoke 参数个数、宽寄存器、寄存器越界——这是每次改 smali/DEX 相关
   内容后的固定检查；本次补丁不改 smali，但构建产物仍建议跑一遍。
3. **单元测试**：补丁集自带测试（ConfigBuilder、BalancerBean、ConnectionChainFormatter、
   ConnectionPackageResolver、DirectIpv6DnsPolicy、PerAppRoutePolicy 等），
   有条件时跑 `./gradlew testDebugUnitTest`，看新增的测试是否通过。
4. **版本号**：按惯例给新测试版 bump 版本（versionName 如 `26.12.01-test1`、
   versionCode 递增、文件名带 test 编号），与旧版区分开，不要复用旧版号。

## 5. Actions 构建测试版

与 test1–test6 同样的做法（工作流 `.github/workflows/test1-artifact-only.yml`，
在 00 补丁里，仓库已有 secret 签名）：

```bash
git push origin rebase-<新版本>     # 推送 rebase 分支
```

- 去 GitHub Actions 找到 "Test1 Artifact Only"，手动 dispatch（workflow_dispatch），
  ref 选 `rebase-<新版本>`，等跑完下载 arm64-v8a APK。
- **正式版**：不要贴 00-test-identity。正式版身份改动（包名改回
  `com.ownbox.fork`、应用名 MyBox、版本 26.12.1.14/2692 风格的正式版号）按
  formal-26.11.24 的做法单独做：改 `nb4a.properties`（PACKAGE_NAME /
  VERSION_NAME / VERSION_CODE）、两处 strings 的 MyBoxTest→MyBox、
  broadcast / widget / shortcuts 的 targetPackage → com.ownbox.fork。
  最新正式版是 26.12.12 / 2695（v26.12.12 底包 + 36 块补丁全含；包名 com.ownbox.fork、证书 a9094d2f）。
  工作流里的版本期望（`-PoverrideVersionCode`、`EXPECTED_VERSION_NAME/CODE`、
  `FINAL_APK`/artifact 名）必须同步改——注意 GitHub App 没有 `workflows` 权限时改不了
  （见第 3 节 v26.12.1.27-preview 第 2 条）。正式版构建前提醒用户先在
  应用内备份订阅与设置（回退到旧版是降级，需卸载重装）。

## 6. 真机验收

按 `REQUIREMENTS-26.12.1.md` 的 16 项逐项在真机上验收（每项一个检查点，
不要只看“能打开”）：

1. 主题/颜色/图标/开关/文字亮度与 .85 一致；
2. 侧边栏无 Telegram 开关，关于页 Telegram 链接还在；
3. 策略组页只有 .85 的 5 项策略下拉，5 项确实可区分（leastPing 测速、其余分流）；
4. 指定节点、国家筛选、测速项、切换中断、从连接中学习（隐藏）、匹配预览都在；
5. “在最佳配置之间分配流量”有策略时隐藏、无策略时保留；
6. N1–N5 + F1/F2 的死功能已修；
7. 标题是“策略组设置”；
8. 两个粘性开关在“配置”下、“高级”上，文案是“代理”不是“节点”；
9. 分连接行显示完整代理链（“代理链：Balancer 01 → 加拿大01”样式）；
10. 应用图标准确、行距拉开、应用名/包名/链完整、无截断；
11. 流量行有速率 + 累计，▲ 上传蓝、▼ 下载绿；
12. 连接时间在 TCP/UDP 徽标后同一行；
13. IPv6 节点可测速、可用；
14. 分应用智能分流与 .85 一致；
15. 已搁置——确认开关仍隐藏、无功能，不要当成 bug 报。

验收通过后再合到 test1 分支（或发正式版）；不通过时按项修，不要整批重做。

正式版修复 12 项的验收（15、16、17、18、19 五块贴上后，真机逐项确认）：

1. Play 商店路由选策略组能走策略组（直连规则排在 Play 规则之上时也不被内置
   规则截获）；
2. 路由页删掉 Play 规则的域名后保存、反复进出路由页，不再自动恢复；
3. 新装机没有任何默认规则；“重置路由”后规则表为空；
4. 配置页菜单里“多选”无图标，文字与下方对齐；
5. 核心设置里没有“拦截 QUIC”开关；UDP 443 不再被顶层拦截（想拦 QUIC 需自己
   在路由列表写 UDP + 443 → 拦截）；
6. 远程 DNS 列表里没有 AdGuard（dns.adguard-dns.com、94.140.14.14/15），
   其余 DNS 隔离规则还在；未拦截的 DNS 流量走主代理；
7. 用户自己写的拦截规则按原顺序留在用户规则区，不被提前；
8. 只给一个 Telegram 变体配节点时，另外两个变体不被绑过去；
9. 分应用白名单勾 Play 商店时，下载管理器/GMS/GSF 不再自动进 VPN，
   需手动勾选；智能分流的排除表与 .85 一致（downloads 可分类）；
10. Play DNS 专线规则贴在用户 DNS 规则之后（只决定解析路径，不影响出站）。
11. 手动更新订阅无变化时只出现底部白条（“xxx：没有变化”），不弹居中对话框；
    有变化时先出白条、再弹居中对话框，内容为变化明细。
12. 工具页备份 tab 滚到底，最后一个按钮（从 WebDAV 恢复）完整露出在导航栏上方。
13. 工具页自定义图标 tab 滚到底，最后一个按钮（应用此图标包）完整露出在导航栏上方；
    网络 tab 不动（有写死的 80dp paddingBottom）。
14. 编辑当前在用的策略组并保存 → 代理自动重启一次，新配置立即生效；改没在用的组
    → 代理不受影响；代理没运行时改组并保存 → 代理仍是停的，不会自动启动。

## 7. 常见问题

- **00a 贴不上**：新底包 strings.xml 已是 LF，跳过 00a（见第 2 节）。
- **某块大面积失败**：先看是不是上游重命名/移动了文件（如 `app/` 路径调整）。
  是则只改该块里受影响的 `diff --git` 路径；不是则按第 3 节逐 hunk 处理。
- **贴完树对比多出一行 `app:isPreferenceVisible="false"`**：那是第 15 项的
  残留行，本次有意不贴。出现它说明有人手动加了开关隐藏——确认是否需要；
  不需要就删掉。
- **版本号/包名不对**：检查 00 是否贴了（测试版）或正式版身份是否按第 5 节
  单独改了；补丁本身不含正式版身份。
- **15、16、17、18、19 贴不上**：先确认 14 之前都贴上了（15 依赖 14 之后的状态；16 依赖
  15 之后的状态，DataStore / ConfigBuilder / ConfigBuilderRouteIssuesTest
  三处是顺序衔接的）。17 只碰 GroupInterfaceAdapter.kt 与
  SubscriptionUpdateDialogContractTest.kt（15、16 未碰），贴在 16 之后即可；
  18 只碰 BackupFragment.kt（15、16、17 未碰），贴在 17 之后即可；
  19 只碰 CustomIconFragment.kt（15、16、17、18 未碰），贴在 18 之后即可；
  若上游改了 GroupInterfaceAdapter 同一区域，按第 3 节逐 hunk 处理。
- **贴完树对比多出 9 个身份文件差异**：正常。22 块贴完与正式版树对比，
  仅 9 个正式版身份文件 + balancer_preferences.xml 1 行残留可以不同
  （见 README“校验结果”）；其余文件有差异说明有块没贴上或贴错了。
- **CI 报 `Unexpected versionCode`**：见 00b——正式版 versionCode 不是 5 的倍数，
  靠 `-PoverrideVersionCode` 指定；检查 00b 是否贴上、构建命令是否带了该参数。
- **CI 报 `APK ABI is not arm64-v8a`**：见 00c——检查 splits 是否只含 arm64-v8a；
  上游默认 4 个 ABI，多出的包会让校验失败。
- **CI 报 `no versioned sing-box patch directory`**：版本化 libcore 补丁目录名
  要跟 nb4a.properties 里的 SINGBOX_VERSION 对上（见第 3 节第 1 条）。
- **CI 报 `Conflicting declarations`（如 forExport）**：补丁加的参数上游已有了，
  删掉补丁里的声明与传参，只留使用处（见第 3 节第 2 条）。
- **想补做第 15 项（从连接中学习）**：先实现功能（把被动学习包抽出来，接进
  loadbalance + urltest），再决定开关显隐；不要只把隐藏行贴回去当作“做了”。
