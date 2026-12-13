# 已知问题与限制

## 🔴 阻塞级

### KI-001：VPN 内核选型 — ✅ 已解决

**原问题：** sing-box 无任何可用的预编译 AAR（Maven Central 404、JitPack 全部 Error）。

**决策：** 用户选择 **方案 B — Xray 内核**。

**落地：**
- 采用 `2dust/AndroidLibXrayLite` v26.12.11 的 `libv2ray.aar`（59MB，LGPL-3.0）
- 已下载至 `libs/libv2ray.aar`，验证含 arm64-v8a ABI
- `data:vpn` 模块通过 `implementation(files("../../libs/libv2ray.aar"))` 引入
- 已实现 `XrayConfigBuilder`（12 项单元测试通过）

**遗留：** Hysteria2 不在 Xray 支持范围，需 sing-box；当前 Hy2 节点标记为 `requiresSingBox = true`，
UI 需提示用户该协议暂不可用（或后续单独集成 sing-box）。

---

### KI-002：开发服务器无法编译 Android 项目

**现象：** 1 核 CPU / 957MB 内存（可用约 50MB）/ 剩余磁盘 7GB。
Android 构建需 8GB+ 内存、30GB+ 磁盘。

**影响：** 无法本地出 APK，只能通过 CI 验证。

**状态：** 已通过 GitHub Actions 规避；需用户提供仓库

---

## 🟡 中等

### KI-003：Hilt 版本被锁定在 2.57.2

**现象：** Hilt 2.58 及以上强制要求 AGP 9.0+，而 AGP 9.x 目前全部为 alpha。

**影响：** 无法使用 Hilt 最新特性，但不影响功能。

**规避：** 锁定 2.57.2，待 AGP 9 稳定后升级。

---

### KI-004：Hy2 端口跳跃可能导致客户端 MTU 异常

**现象：** 用户的服务器 MTU 为 1400（上游限制），部分客户端按默认 1500 发包会被丢。

**影响：** 若本项目实现 VPN 功能，需允许用户配置 MTU。

**计划：** 节点模型增加 `mtu` 字段

---

## 🟢 轻微

### KI-005：`TestStatistics` 使用已成功样本计算平均值

**现象：** 失败样本不计入延迟统计，仅计入样本总数与超时率。

**说明：** 这是**有意设计**（失败的延迟无意义），但需在 UI 中明确标注口径。

---

### KI-006：明文白名单包含测速域名

**现象：** `cp.cloudflare.com`、`www.gstatic.com` 允许明文 HTTP。

**原因：** 测速需要对比 HTTPS 与 HTTP 差异。

**风险：** 极低（这两个域名仅用于连通性探测，不传输敏感数据）
