# VPS Pilot — 技术可行性评估报告

> 本报告基于 2026-12-03 对官方文档、Maven Central、Google Maven、GitHub API 的**实际查证**编写。
> 所有依赖版本均来自真实仓库元数据，未使用任何推测值。

---

## 一、开发环境评估（关键结论）

### 当前服务器无法完成 Android 编译

| 资源 | 实测值 | 编译需求 | 结论 |
|---|---|---|---|
| 内存 | 957 MB（可用 212 MB） | 最低 8 GB | ❌ 严重不足 |
| CPU | 1 核 | 4 核+ | ❌ 不足 |
| 磁盘 | 剩余 8.5 GB | 30–40 GB | ❌ 不足 |
| JDK | 未安装 | JDK 17 | ❌ 缺失 |
| Android SDK | 未安装 | ~6 GB | ❌ 缺失 |

**额外风险：** 该服务器同时运行用户的代理服务（sing-box）。Gradle 构建 Compose 项目会瞬间耗尽内存触发 OOM，**可能连带杀死代理服务**，影响用户正常使用。

**结论：必须使用外部构建环境。** 见 `ROADMAP.md` 的构建策略章节。

---

## 二、核心依赖查证结果

### 2.1 VPN 内核 —— ⚠️ 本项目最大技术风险

**查证过程（2026-12-03 实测）：**

| 查证项 | 结果 |
|---|---|
| Maven Central `io.nekohasekai/libbox` | ❌ 404，不存在 |
| Maven Central `io.nekohasekai/` 组织 | ❌ 404，不存在 |
| JitPack `com.github.SagerNet:sing-box` | ⚠️ 返回 200，但**所有版本状态均为 `Error` / `gitError`** |
| GitHub Release 资产 | ⚠️ 仅有 APK 产物，**无 AAR** |
| 源码 `experimental/libbox/` | ✅ 存在（Go 源码） |
| 本机 Go 工具链 | ❌ 未安装 |

**事实：截至 2026-12-03，sing-box 官方不发布可直接依赖的 AAR/Maven 产物。**

#### 三条可行路线

| 路线 | 做法 | 可行性 | 代价 |
|---|---|---|---|
| **A. gomobile 自行编译** | 装 Go + gomobile，从 `experimental/libbox` 编译出 AAR | ✅ 可行 | 需 Go 环境（~1.5GB），编译产物 ~40MB/架构，构建链复杂，版本升级需重编 |
| **B. 复用开源客户端内核** | 使用 v2rayNG (GPL-3.0) / NekoBox 等已验证的集成方案 | ✅ 最稳 | **GPL-3.0 传染性**：整个 App 必须开源并以 GPL 分发 |
| **C. 先做壳 + 跳转** | 自身不实现 VPN，深度链接唤起已装客户端 | ⚠️ 妥协方案 | 无法满足"在 App 内连接/断开 VPN"的核心需求 |

**建议：** 阶段 1–5 优先完成 **不依赖 VPN 内核**的模块（监控、SSH、测速、诊断），
VPN 模块作为独立阶段（阶段 6）单独攻坚。这样即使 VPN 内核受阻，其余 80% 功能可用。

**⚠️ 此决策需要用户拍板：** 选择路线 A（自编译、保持闭源自由）还是路线 B（开源但省力）。

### 2.2 SSH —— ✅ 可行

| 库 | 版本 | 许可证 | 说明 |
|---|---|---|---|
| `com.github.mwiede:jsch` | **2.28.9** | BSD-3-Clause | JSch 活跃 fork，支持现代加密算法、ed25519、Agent 转发。**推荐** |
| `com.jcraft:jsch` | 0.1.55 | BSD-3-Clause | 原版，已停止维护，不支持 ed25519。不推荐 |
| `org.bouncycastle:bcprov-jdk18on` | **1.87** | MIT | 提供 ed25519 等算法支持 |

**Host Key 验证可行性：** JSch 提供 `HostKeyRepository` 接口，可实现
- `KnownHosts` 风格的文件存储
- 首次连接记录指纹 + 后续比对（TOFU 模型）
- 指纹变更时告警

可满足"必须验证 SSH Host Key"的安全要求。

**SFTP：** JSch 自带 `ChannelSftp`，支持完整文件管理。

### 2.3 其他依赖（全部实测存在）

| 组件 | 版本 | 许可证 | 来源 |
|---|---|---|---|
| Compose BOM | **2026.12.00** | Apache-2.0 | Google Maven ✅ |
| Room | **2.8.5** | Apache-2.0 | Google Maven ✅ |
| Navigation Compose | **2.10.2** | Apache-2.0 | Google Maven ✅ |
| DataStore Preferences | **1.3.0** | Apache-2.0 | Google Maven ✅ |
| Security Crypto | **1.1.0** | Apache-2.0 | Google Maven ✅ |
| Biometric | **1.4.0** | Apache-2.0 | Google Maven ✅ |
| Hilt | **2.61** | Apache-2.0 | Maven Central ✅ |
| OkHttp | **5.5.1** | Apache-2.0 | Maven Central ✅ |
| kotlinx-coroutines | **1.11.0** | Apache-2.0 | Maven Central ✅ |
| kotlinx-serialization-json | **1.13.0** | Apache-2.0 | Maven Central ✅ |
| Coil 3 (Compose) | **3.7.0** | Apache-2.0 | Maven Central ✅ |
| Gson | **2.15.0** | Apache-2.0 | Maven Central ✅ |

> AndroidX 系列位于 Google Maven (`dl.google.com/dl/android/maven2`)，非 Maven Central。
> 版本号取自各库 `maven-metadata.xml` 的 `<latest>` 字段，均为 2026-12-03 实测值。

---

## 三、Android VPN 路由技术评估

### 3.1 VpnService 基本模型

Android `VpnService` 通过 `Builder` 建立 TUN 接口，接管流量后交给本地代理内核处理。

```kotlin
val builder = VpnService.Builder()
    .addAddress("10.10.0.2", 32)
    .addRoute("0.0.0.0", 0)          // 全局代理
    .addDnsServer("192.0.2.1")
    .setBlocking(true)
    .setMtu(9000)                     // 高 MTU，减少小包
```

### 3.2 全局代理 vs 分应用代理

| 模式 | 实现 | 说明 |
|---|---|---|
| 全局代理 | `addRoute("0.0.0.0", 0)` 不调用 `addDisallowedApplication` | 所有 App 流量走 VPN |
| 分应用代理 | 对选中的应用调用 `addAllowedApplication(pkg)` | 白名单模式 |
| 分应用排除 | 对排除的调用 `addDisallowedApplication(pkg)` | 黑名单模式 |

**必须排除自身包名**：`addDisallowedApplication(packageName)`，否则 App 自身流量会绕进自己的 TUN 造成环路。

### 3.3 ⚠️ 独立测速的核心难题（用户特别要求评估）

**问题：** 需要在"不走 VPN"和"走指定节点"之间切换测速，且不能影响用户当前的 VPN 连接。

#### 方案对比

| 方案 | 原理 | 优点 | 缺点 |
|---|---|---|---|
| **A. 本地 SOCKS 代理**（推荐） | 内核在本机开 SOCKS5 端口，测试通过 `OkHttp` 的 `Proxy` 指向它 | 无需改 VPN；可并发测多节点；不影响当前全局 VPN | 需内核支持运行多实例或多 outbound |
| B. 切换全局 VPN | 每次测速重建 VpnService | 简单 | 会中断用户正在进行的连接；无法并发；体验差 |
| C. 保护套接字 | `VpnService.protect(socket)` 让 socket 绕过 VPN 直连 | 适合"直连测试" | 只能测直连，无法测"经节点" |

**推荐组合：**
- **直连测试（A 类）**：`VpnService.protect()` 保护 socket，绕过 VPN 直达目标
- **节点测试（B 类）**：启动轻量内核实例，本地 SOCKS5 端口，OkHttp 走该代理
- **VPS 自测（C 类）**：通过 SSH 通道执行 `curl`，采集各阶段耗时

此方案可实现用户要求的"矩阵式测试：多节点 × 多网站"且互不干扰。

### 3.4 MTU 与性能

用户当前服务器的实际 MTU 为 **1400**（实测：1372 payload 通，1380 不通）。App 测速模块需支持可配置 MTU，避免大包被丢弃导致的假超时。

---

## 四、网络测试技术评估

### 4.1 分阶段耗时采集

OkHttp 的 `EventListener` 可精确采集：

| 指标 | EventListener 回调 |
|---|---|
| DNS 解析时间 | `dnsStart` → `dnsEnd` |
| TCP 建连时间 | `connectStart` → `connectEnd` |
| TLS 握手时间 | `secureConnectStart` → `secureConnectEnd` |
| TTFB | `requestHeadersEnd` → `responseHeadersStart` |
| 总耗时 | `callStart` → `callEnd` |
| 状态码 | `responseHeadersStart` 中的 response |

**局限性：** 连接池复用会导致 `connectStart` 不触发。**测速时必须禁用连接池**
（`ConnectionPool(0, 1, TimeUnit.NANOSECONDS)`）以保证每阶段数据真实。

### 4.2 统计指标计算

P50/P95 需对样本排序后取分位；抖动（Jitter）定义为相邻样本差的平均值。
这些均为纯 Kotlin 计算，无需第三方库。

### 4.3 HTTPS 证书信息

通过 `Handshake.peerCertificates` 获取 X509 证书，可读：
- 颁发者 / 主体
- 有效期
- SAN 列表
- 指纹（SHA-256）

**注意：** 测速场景下若需获取证书信息，不能跳过证书校验，必须使用系统信任链。

### 4.4 IP / ASN 查询

需要外部 API。候选（需在实现时验证可用性与隐私政策）：
- `ipinfo.io`（免费额度，需 token 才能稳定）
- `ip-api.com`（免费，限制 45 次/分钟）
- 自建：在用户自己的 VPS 上部署查询脚本，通过 SSH 调用

**推荐：** 优先走"用户自有 VPS 查询"，符合"核心功能本地运行，不依赖第三方管理服务器"的要求。

---

## 五、技术风险清单

| # | 风险 | 等级 | 影响 | 缓解措施 |
|---|---|---|---|---|
| R1 | sing-box 无官方 AAR | 🔴 高 | VPN 模块阻塞 | 阶段 6 单独攻坚；先做 gomobile 编译验证 |
| R2 | GPL-3.0 传染性（若走路线 B） | 🔴 高 | 整个 App 必须开源 | 需用户决策 |
| R3 | 本机无法编译 | 🔴 高 | 无法验证构建 | 用 GitHub Actions 云端构建 |
| R4 | 独立测速需多内核实例 | 🟡 中 | 内存占用 | 测试时串行执行，测完即释放 |
| R5 | Android 10–15 后台限制 | 🟡 中 | 前台服务被杀 | 使用 `FOREGROUND_SERVICE_SPECIAL_USE` + 常驻通知 |
| R6 | 分应用代理 API 差异 | 🟢 低 | 兼容性 | `addAllowedApplication` 自 API 21 稳定 |
| R7 | SSH 私钥口令管理 | 🟡 中 | 安全性 | Keystore 加密存储，生物识别解锁 |
| R8 | 第三方 IP 查询 API 限流 | 🟡 中 | 功能降级 | 多源 fallback + 本地缓存 |
| R9 | 后台持续监控耗电 | 🟡 中 | 用户体验 | WorkManager 最小间隔 15 分钟，可配置 |
| R10 | Compose 在 Android 10 的兼容性 | 🟢 低 | 无 | Compose 最低 API 21，无需担心 |

---

## 六、可行性结论

| 模块 | 可行性 | 依赖 |
|---|---|---|
| Dashboard 监控 | ✅ 高 | SSH ✅ |
| 服务器管理 | ✅ 高 | JSch ✅ |
| SSH 终端 | ✅ 高 | JSch ✅ |
| VPN 节点管理 | ⚠️ 中 | **sing-box 内核（阻塞）** |
| 网络质量测试 | ✅ 高 | OkHttp ✅ |
| IP 诊断 | ✅ 高 | OkHttp ✅ |
| 历史数据告警 | ✅ 高 | Room + WorkManager ✅ |

**总体判断：7 个模块中 6 个技术路径清晰、依赖齐备、可立即开发。
VPN 模块（模块四）存在内核依赖阻塞，需用户决策后单独推进。**

建议开发顺序：**先做 6 个确定性模块，把 VPN 内核作为独立技术攻坚**——
这样能最快交付一个真正可用的 App，而不是卡在内核上寸步难行。
