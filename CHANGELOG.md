# 变更日志

格式参考 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)。

## [未发布]

### 阶段 1：数据层与安全基座

#### 新增
- `AesGcmCrypto`：AES-256-GCM 加解密（随机 12B IV、128bit 认证标签）
- `CredentialStore` 接口 + `KeystoreCredentialStore` 实现
  - 主密钥由 Android Keystore 生成，永不导出
  - 凭据密文存 SharedPreferences，明文仅存内存
  - `clearAll()` 同时删除 Keystore 主密钥，历史密文永久不可恢复
- `BiometricGate`：生物识别门禁
  - 可用性四级判定（AVAILABLE / NONE_ENROLLED / UNSUPPORTED / NO_DEVICE_CREDENTIAL）
  - 错误码映射（取消 / 锁定 / 硬件不可用）
  - 支持回退到设备凭据
- `LogSanitizer`：日志脱敏
  - UUID、代理 URI（vless/hysteria2/ss/trojan/tuic）、PEM 私钥块
  - key=value 与 JSON 引号键名、Bearer token、shortId
  - IP 掩码工具
- `SettingsRepository`：12 项偏好设置，Preferences DataStore + Flow
- Room 数据库：9 张实体表 + 3 个 DAO
  - `server` / `server_metric` / `server_group`
  - `node` / `node_probe` / `node_group`
  - `ip_history` / `alert_event` / `subscription`
  - 复合索引 `(server_id, timestamp)` 支撑曲线查询
- `SecurityModule` / `DatabaseModule` 依赖注入装配

#### 修复
- **LogSanitizer JSON 脱敏漏洞**：原正则无法匹配 `"password": "xxx"` 这种带引号键名，
  单测第 99 行失败暴露此问题。修正为键名部分整体分组并保留。

#### 测试
- `AesGcmCryptoTest`：15 项（往返、IV 随机、篡改检测、错误密钥、Unicode、PEM 私钥、边界）
- `LogSanitizerTest`：17 项（各敏感类型、JSON 格式、IP 掩码）
- **均实际执行通过**

---

### VPN 内核接入（方案 B：Xray）

#### 决策
- 用户选定 **Xray 内核**（`2dust/AndroidLibXrayLite`，LGPL-3.0）
- 放弃 sing-box：查证发现 Maven Central 404、JitPack 全部构建 Error、Release 无 AAR

#### 新增
- `libs/libv2ray.aar`（v26.12.11，59MB，含 arm64-v8a）
- `:data:vpn` 模块，通过本地 AAR 引入内核
- 节点领域模型：`ProxyNode`、`NodeProtocol`、`NodeTransport`、`NodeSecurity`、`VpnState`
- `XrayConfigBuilder`：将节点模型转换为 Xray JSON 配置
  - 支持 VLESS（TCP/WS/gRPC）+ TLS / REALITY / 无 TLS
  - 自动判定 `xtls-rprx-vision` flow（仅 TLS/REALITY + TCP 时启用）
  - IPv6 地址自动加方括号
  - JSON 特殊字符转义
  - Hysteria2 显式拒绝（需 sing-box）
- `XrayConfigBuilderTest`：12 项单元测试，**实际执行全部通过**

#### 已验证的内核 API（通过 javap 反编译确认）
```
libv2ray.Libv2ray
  static native String checkVersionX()
  static native void initCoreEnv(String, String)
  static native long measureOutboundDelay(String configPath, String url)
  static native CoreController newCoreController(CoreCallbackHandler)

libv2ray.CoreController
  native void startLoop(String configPath, int displayName)
  native void stopLoop()
  native long measureDelay(String url)
  native String queryAllOutboundTrafficStats()
  native void registerProcessFinder(ProcessFinder)
```

#### 注意
- Hysteria2 不被 Xray 支持，该协议节点需 sing-box 内核（后续单独评估）

---

## [0.1.0] — 2026-12-03

### 阶段 0：项目底座

#### 新增
- 16 模块 Gradle 多项目骨架（Kotlin DSL）
- 版本目录 `gradle/libs.versions.toml`，全部版本经仓库实际验证
- 核心领域模型：`ServerProfile`、`ServerMetrics`、`ServerStatus`、`TestResult`、`TestSummary`、`TestMode`
- 网络测试统计核心 `TestStatistics`（平均/极值/P50/P95/抖动/成功率）
- 9 项单元测试并**实际执行通过**
- Material 3 主题（深色 / 浅色 / 跟随系统）+ 语义状态色 + 排版方案
- 复用 UI 组件：`RingProgress`、`MetricBar`、`StatusDot`、`EmptyState`
- 五 Tab 底部导航 + 四个页面骨架 + VPN 占位页
- 中英双语资源
- 矢量自适应应用图标
- 网络安全配置（默认禁明文，仅信任系统 CA）
- 数据备份排除规则（禁止凭据外泄）
- GitHub Actions 构建流水线（含单测 + APK 产物上传）

#### 修复
- **Hilt 版本冲突**：Hilt ≥ 2.58 强制要求 AGP 9.0+（当前 AGP 9 仅 alpha），
  实测降级到 **2.57.2** 后与 AGP 8.13 兼容并构建成功
- **`TestStatistics.percentile` 可见性**：原为 `internal` 导致测试无法访问，改为 `public`
- **WorkManager 版本**：2.10.6 不存在（404），实际最新稳定为 **2.12.0**
- **androidx.hilt 版本**：从错误引用 `hiltNavigationCompose` 拆出独立 `hiltAndroidx = 1.4.0`

#### 文档
- `README.md`、`AGENTS.md`、`ARCHITECTURE.md`（docs/）、`REQUIREMENTS.md`、
  `ROADMAP.md`（docs/）、`TASKS.md`、`CHANGELOG.md`、`TEST_REPORT.md`、
  `KNOWN_ISSUES.md`、`SECURITY.md`、`THIRD_PARTY_LICENSES.md`、`docs/FEASIBILITY.md`

#### 已知限制
- 本机无法完成 Android 编译（内存/磁盘不足），需 GitHub Actions
- VPN 模块因内核依赖阻塞，尚未开始

## 本地修订 01 · 基于 4a73e0c

- SSH 在认证前核验主机密钥，支持首次确认。服务器卡片进入独立终端，按保存的认证类型加载密码或 PEM。
- 看板按页面生命周期连接、采样、切换及断开，修复 Shell 分隔符和空字段。首次使用先在服务器页核对主机指纹。
- Xray 从内存接收 JSON，读取解密凭据及 Reality、WS 等配置。无 TUN 时显示仅本机代理。
- 测速页用 VLESS 节点对五个 HTTPS 端点逐项探测，取消在当前原生调用结束后生效。替换原空标签页。通用 HTTP 测试器修正计时、重定向和采样字节，统计区分超时及其他错误。
启动排查 · Debug 独立包名，停用动态取色，调整窗口初始化顺序，增加仅本机异常摘要。
修复节点与服务器凭据加密，交由 Keystore 生成 GCM IV。节点保存失败按阶段提示。
修复版 3 · Android 系统授权、前台服务及 Xray TUN，导入保留 flow 和 gRPC serviceName。
修复版 4 · 申请通知权限并展示配置名称，地区未知时使用服务器图标，全局跟随主题设置。
修复版 5 · SSH Key 文件导入、隐藏私钥正文和独立公钥认证。
服务器卡片直接进入 SSH，修正终端阻塞、欢迎信息丢失与输出刷新。
支持 OpenSSH SHA256 主机指纹，校验前保留 Base64 大小写，拒绝不匹配。
看板独立保留服务器选择，首次核验后自动采集，指纹变化时禁止登录。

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
