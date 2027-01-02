# 任务清单

> 状态：`[ ]` 待办 · `[~]` 进行中 · `[x]` 完成 · `[!]` 阻塞
> **本文件按真实代码核对过（2026-12-17）**，不再反映过期的开发计划。

---

## 阶段 0：项目底座 ✅

- [x] 多模块 Gradle 结构（17 模块）
- [x] 版本目录 `libs.versions.toml`（23 个依赖，全部经 Maven 实测存在）
- [x] 依赖版本对齐 AGP 8.13（Hilt 2.57.2 / Compose BOM 2026.06.01 等）
- [x] 敏感信息检查脚本 + CI 阻断

---

## 阶段 1：安全与数据层 ✅

- [x] `AesGcmCrypto` AES-256-GCM
- [x] `KeystoreCredentialStore`（主密钥不可导出）
- [x] `BiometricGate`
- [x] `LogSanitizer` 日志脱敏
- [x] `core:datastore`（13 项配置，Flow 响应式）
- [x] `data:db` Room **16 张表** + 5 个 DAO
- [x] 数据库迁移（v1→v2，禁用 destructive migration）
- [x] DI 装配
- [x] 单元测试 AesGcmCrypto 16 / LogSanitizer 17

---

## 阶段 2：SSH 监控采集 ✅

- [x] `JschSshClient`（密码 / 私钥 / 口令 / 自定义端口 / KeepAlive）
- [x] `DefaultHostKeyVerifier`（TOFU：未见过→NeedConfirm、一致→Match、不同→Mismatch）
- [x] `MetricsCollector`（两次采样算 CPU 使用率与网络速率）
- [x] `ProcParser`（/proc/stat、meminfo、net/dev、diskstats、loadavg、uptime、df）
- [x] `CollectScript`（多项采集合并为单次 SSH 执行）
- [x] `ReconnectBackoff`（指数退避，上限 60s）
- [x] `CollectionPacing`（前台/后台/IDLE 三种活跃级别）
- [x] 单元测试 ProcParser 22 / BackoffAndPacing 12
- [ ] SSH 集成测试（需真实 VPS）

---

## 阶段 3：Dashboard 看板 ✅

- [x] `DashboardViewModel`（MetricsCollector → DashboardData）
- [x] 看板 UI（VPN 卡 / 三环 / 折线图 / 站点延迟 / 快捷操作）
- [x] 设计系统（调色板 / 间距 / 圆角 / 等宽数字）
- [x] 组件库（VpsCard / RingProgress / DualLineChart / 六种状态）

---

## 阶段 4：网络质量测速 ✅

- [x] `StageTimingListener`（OkHttp EventListener，nanoTime 单调时钟）
- [x] `WebsiteTester`（Cold / Warm 双模式，禁缓存）
- [x] `ErrorClassifier`（9 类错误，区分可达 / 可用）
- [x] `BatchTestRunner`（并发 3、限频、429 退避）
- [x] `DefaultTargets`（30 个站点，6 大分类）
- [x] 单元测试 ErrorClassifier 10

---

## 阶段 5：IP 诊断 + 告警 ✅

- [x] `IpInfoClient`（3 数据源，各源分别保留）
- [x] `DnsDiagnostics`（A / AAAA，耗时）
- [x] `SiteDiagnostics`（DNS→TCP→TLS→HTTPS 分步）
- [x] `AlertEvaluator`（7 条默认规则、冷却、恢复、免打扰）
- [x] `AlertNotifier`（NotificationChannel 接线）
- [x] 单元测试 AlertEvaluator 17 / IpInfoConsensus 6

---

## 阶段 6：VPN ⚠️ 部分

- [x] Xray 内核接入（libv2ray.aar，LGPL-3.0）
- [x] `XrayConfigBuilder`（VLESS + REALITY，12 项单测）
- [x] `VpnEngine` 接口 + 7 态状态机
- [x] `VpsPilotVpnService`（前台服务、TUN、分应用代理、防环路）
- [x] `XrayVpnEngine`（testNodeLatency 用 measureOutboundDelay）
- [x] `SecureConfigFile`（0600 + 零覆盖删除）
- [x] `VpnViewModel`（订阅真实状态流）
- [x] 节点添加表单（VLESS / Hysteria2，12 项单测）
- [ ] **Hysteria2 连接**（Xray 内核不支持）
- [ ] **节点导入**：URI / 二维码 / 剪贴板
- [ ] **订阅管理**
- [ ] 网络切换监听（ConnectivityManager 回调）
- [ ] 分应用代理 UI

---

## 阶段 7：SSH 终端 + SFTP ✅

- [x] `JschShellSession`（PTY、setPtySize、原始字节流）
- [x] `JschSftpSession`（列表/上传/下载/重命名/文本读写）
- [x] `TerminalBuffer`（ANSI 解析：光标/清屏/SGR/滚屏/UTF-8，25 项单测）
- [x] `TerminalView`（Compose 渲染，256 色）
- [x] `TerminalKeys`（20 个扩展键 + CTRL/ALT 组合，14 项单测）
- [x] `TerminalExtraKeys`（Compose 键栏）
- [x] 单元测试 RemoteFile 4
- [ ] **终端接真实会话**（TerminalScreen 仍是 remember{} 空状态）
- [ ] 多会话管理

---

## 阶段 8：历史统计 ✅

- [x] 7 张新表（聚合/流量/站点/会话/结果/规则/免打扰）
- [x] `RetentionPolicy`（24h / 7d / 90d / 365d 分层）
- [x] `MetricAggregator`（跨桶增量、重启归零，10 项单测）
- [x] `TimeSeriesChart`（时间戳 X 轴、缺失断线）
- [x] `SeriesSegmenter`（缺失分段，10 项单测）
- [x] `HistoryScreen`（10 指标 × 5 时间段）
- [x] `HistoryDao`

---

## 阶段 9：后台调度 ✅

- [x] `MonitorScheduler`（WorkManager，最短 15 分钟）
- [x] `MonitorWorker`（@HiltWorker，重试）
- [x] `AggregateWorker`（分层清理）
- [x] `DefaultMonitorTaskHandler`（采集并入库至 server_metric，位于 app 层）
- [ ] 告警判定串进采集流程（Evaluator + Notifier 未串联）

---

## 阶段 10：可操作 UI ✅

- [x] 服务器添加/编辑表单（13 项单测）
- [x] 节点添加/编辑表单（12 项单测）
- [x] 设置页：主题 / 生物识别 / 通知 / 阈值滑块 / 保留天数 / 隐私模式
- [x] 语言设置页
- [x] 安全中心页
- [x] 关于页
- [ ] 语言切换**界面文本未随动**（缺 AppCompatDelegate.setApplicationLocales）
- [ ] 隐私模式**未真正脱敏 IP 显示**
- [ ] HostKeyStore 未持久化（当前内存实现）

---

## 当前总计

**单元测试 218 项全部通过**（CI 实测）
**APK**：debug 42.17 MB（可安装）· release 20.45 MB（未签名）

## 本地修订 01 · 待验收

- [ ] GitHub Actions 运行 testDebugUnitTest 和 assembleDebug，检查 Compose、Room、依赖注入并在 Android 真机验证保存、导入、终端和看板。
- [ ] 补齐 VpnService 授权、TUN 流量转发、上游路由与断开恢复。当前本机 SOCKS 不能保护系统流量。
- [ ] HY2 内核、节点实际出口验证、历史存储、文件和日志入口仍待实现。检查旧版同名凭据冲突与凭据清理。
- [ ] 验证网站矩阵和失败分类。轻量端点响应不证明账号或服务可用。
待真机确认 · 对比冷启动与异常后重启。
待真机验证 VLESS 手动保存和 URI 导入后重启读取。
检查真机授权、通知断开、DNS 以及节点测速。排除本应用避免回环，网络切换后如断线需手动重连。
验收 · 允许通知后检查配置名，切换主题并重启，比较独立测速和外部 YouTube。
待真机核对私钥登录、加密私钥口令及首页采集。
真机检查点击卡片、核验指纹、查看终端输出与断开重连。
核对服务器主机指纹后再登录。
待真机验证看板选择、指纹核验和采集。

## Android 修复版 6

SSH 私钥支持主动粘贴、替换及转义换行，保留遮罩输入框。更新自适应盾牌图标。新增模拟密钥换行测试，真机剪贴板和桌面显示待验证。

默认使用名单规则分流，支持断开后切换全局模式。新增出站顺序、域名、DNS 和测速隔离测试。真机分流待验证。

## 修复版 7

共用 SSH 终端，返回保留同一服务器的看板快照。新增 SFTP 浏览、文本预览、创建目录及四类日志筛选。新增文件名边界测试，真机导航和服务器权限待验证。

## 0.1.8

SSH 端口 TCP 建连延迟及回环测试。看板独立测试选中的 VLESS 节点并显示分站条形图。补充中英文菜单。正式安装包固定 com.vpspilot，版本号 8，今后递增 versionCode，必须使用相同的离线签名密钥，禁止提交密钥。临时签名诊断版不可原地升级。真机语言、网络和升级待验证。

## 0.1.9

恢复修复版 7 看板顺序，空状态与 SSH 出错时保留资源、网络和快捷操作，缺测显示横线。延迟改为网站方格和原地重测。真机布局待验证。

0.1.8 APK 缺少 JSch jce.Random 的原名，修复版 7 存在。关闭正式版压缩和混淆，新增发布 APK 的 SSH 类名检查。真机 SSH 认证待验证。

## 0.1.10

看板和 VPN 页共用内核状态、标签与授权开关。SSH 采集不再决定 VPN 状态。新增八种状态的共享显示测试，真机跨页切换待验证。

## 0.1.11

接入 Xray 原生 Hysteria 2，覆盖手动输入、链接、TLS/SNI、证书指纹、Salamander、跳端口、系统 TUN、分流和测速。混淆密码与认证信息一并加密。新增参数与兼容测试，实际服务器握手待验证。旧版未保存的参数需要重新导入。

## 0.1.12

节点链接、剪贴板、文件、扫码和相册导入。单个节点链接和二维码分享，支持批量复制、分享及保存文本文件。导出遵循身份验证开关，文件包含明文凭据。新增协议往返、文件大小及二维码编解码测试，系统选择器和扫码待真机验证。

## 0.1.13

规则模式可选应用直连，默认关闭，锁定模式和全局忽略。保留常见国内服务原目的 IP，继承底层网络计费状态。内核停止回调配合 30 秒兜底，看板离开即取消自动测速，完成后同节点同网络缓存 120 秒，手动重测除外。SSH 采样间隔至少 5 秒。新增路由隔离测试。真机功耗和小程序访问待验证。


## 0.1.14
看板显示最近十分钟 VPS 实测速率、累计和峰值。网站卡片支持调列和刷新。底部保留四项，多节点测试从网络诊断进入。沿用采样周期及测速缓存。
待真机验证切换服务器、横竖屏、大字体和诊断返回。构建与测试见本次 PR CI。

## 0.1.15
无 SSH 时也显示流量统计图与六项指标。默认本机 UID，VPS 独立切换。看板前台每 5 秒采样，15 秒统计已连接的网络套接字及进程 RSS。标题改为延迟测试。构建见 CI，真机权限和布局待验证。
五个延迟测试站点使用本地矢量标识，不额外请求图标。
延迟测试支持输入域名、勾选删除、持久化和缓存同站图标，自动按屏宽排列。新增域名校验单测。
延迟测试下方新增 IP 信息。手动查询本机 Pilot 出口，地址默认隐藏，不持久化。需真机核验网络可达性。

## 0.1.16
VPN 已连接时，看板自动通过当前内核的专用回环隧道查询 ipwho.is。规则和全局均经代理，失败不回退。应用直连使用 FilterChip 并删除计数。增加配置回归测试，构建见 PR CI，真机出口待验证。
流量卡仅显示当前 VPN 会话的 proxy 出站数据。每 5 秒前台采样，排除 direct。新增增量累加和直连排除测试。

## 0.1.17
X 使用内置矢量标识，兼容已保存的 x.com。看板按 VPN 会话自动测试一次，单站按钮优先重测并保留其余结果。保留手动整组刷新。新增 X 域名单测。CI 见 PR，设备交互待验证。

## 0.1.18
延迟按钮可见尺寸改为原宽度的 60% 和 20dp 高，触控区仍高 48dp。单行字号自适应。未测显示短横线，失败统一显示超时。构建与测试见 PR CI，真机排版待验证。

## 0.1.19
缩小延迟测试灰色卡片及图标，整卡可单击重测。六站按可用宽度和字体排列，优先单行或两行三列。构建见 PR CI，真机视觉待确认。

## 0.1.20
六站延迟测试固定三列两行，等宽铺满内容区，行列间距均为 10dp（窄屏 8dp）。图标 24dp，保留整卡重测。构建见 PR CI，真机排版待验证。

## 0.1.21
参考 Apple Human Interface Guidelines 的 Layout、Typography、Accessibility 和 Tab bars。保留 Android 原生导航及系统字体，优化页面标题、分组表面、深浅色状态、整行操作和辅助功能语义。六站布局及连接逻辑不变。构建见 PR CI，真机大字体、TalkBack 和夜间模式待验证。

## 0.1.22
子页面不重复增加系统栏间距。修复切换语言后异步写入及节点校验、SSH、VPN 文案。启用保护后启动和后台 30 秒返回需系统认证，允许锁屏凭据。安全中心支持分别查看和确认清除手动及首次信任的指纹。保留 SSH 严格校验。新增语言、分端口信任回归测试。CI 见 PR，真机验证待完成。

## 0.1.23
规则代理默认按代理域名表分流系统 DNS，命中经节点查询 DoH，未命中使用本机解析，嗅探仅用于路由。允许关闭分流，锁定模式保留代理 DNS。全局、独立测速、已选直连应用不变。增加 VLESS/HY2、回退和模式测试。真机 Wi-Fi/蜂窝与微信小程序待验证，构建见 PR CI。

## 0.1.24
根据 0.1.23 关闭分流恢复对话的反馈，升级默认关闭新版 DNS 分流。可选仅国内常用域名 A/AAAA 本机解析，其他查询经节点转发，恢复目标域名改写。补充 ChatGPT 和 Gemini 域名。回归测试覆盖两种模式，CI 见 PR，真实节点待验证。


## 0.1.25 Google Play 更新兼容

规则模式保留 Play 下载域名，补充 Google 服务 UID 的 IP 连接匹配（443、5228–5230）。保留全局模式、应用直连和 DNS 默认值。单测覆盖两种 DNS 设置、无 UID 和全局分支。构建结果见 PR CI。待真机验证更新、下载完成和国内应用直连。

可选 TCP 兼容默认关闭。启用时节点 DNS 使用 TCP，并对识别到的 Google UDP 443 请求触发客户端回退尝试。待验证 YouTube 播放。


## 0.1.26 节点编辑与网络设置

VPN 手动添加、按 ID 回填并更新 VLESS/HY2、保留分组和顺序。设置 → VPN 网络沿用原偏好键。构建及回归测试见 PR CI。待真机核对导入后编辑、验证身份、取消、覆盖安装与重连。

保留已导入 REALITY 的空短 ID，新建仍要求短 ID。增加旧配置改名测试。


## 0.1.27 列表管理

VPN 纯加号。节点和服务器长按多选、全选、确认删除；保护运行节点。服务器可编辑并保留凭据，修改主机或认证类型需重新提供凭据。增加编辑校验单测。PR CI 验证构建，真机长按、取消及删除待验证。


## 0.1.28 线路诊断

服务器列表按耗时分色，手动测 20 次 SSH TCP 建连。按网络各保留最近 5 轮；超时、错误分开，疑似重传仅作参考。单测覆盖统计和颜色边界。构建见 PR CI，深圳移动实测待验证。


## 0.1.29 Mihomo YAML

文件分享、保存生成完整的单节点或多节点 YAML，使用 select 组和 MATCH，未迁移 Pilot 的路由规则。链接、剪贴板、二维码不变。测试覆盖 REALITY、WS、gRPC、HY2、特殊字符、重名和不支持的 Flow。第三方实机导入待验证。
