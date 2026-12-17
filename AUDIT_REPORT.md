# VPS Pilot — 全面审查报告（验收交付）

> 审查方式：**直接检查真实代码与构建产物**，不依据 README 或开发总结。
> 审查时间：2026-12-17 · CI 构建 #36 success

---

## 一、构建检查

| 项 | 实际值 | 状态 |
|---|---|---|
| Gradle | 8.14.3 | ✅ |
| Android Gradle Plugin | 8.13.0 | ✅ |
| Kotlin | 2.2.20 | ✅ |
| KSP | 2.2.20-2.0.4 | ✅ |
| Hilt | 2.57.2（兼容 AGP 8.x 最高版本） | ✅ |
| androidx.hilt | 1.3.0（曾用 1.4.0，与 Hilt 2.57.2 不兼容） | ✅ 已修 |
| Compose BOM | 2026.06.01 | ✅ |
| JDK | 17 | ✅ |
| compileSdk / targetSdk | 36 / 36 | ✅ |
| minSdk | 29（Android 10） | ✅ |
| NDK | 未使用（不编译 native，Xray 为预编译 AAR） | ✅ N/A |
| ARM64 原生库 | `lib/arm64-v8a/libgojni.so` 34.8 MB | ✅ |
| Debug 构建 | success，42.08 MB | ✅ |
| Release 构建 | success（R8 开启） | ✅ |
| R8 混淆 | 22 dex → **1 dex**（2.8 MB），APK 20.32 MB | ✅ |
| Release 签名 | **未配置签名**（无 keystore） | ⚠️ 见下 |

### Release 签名说明

签名配置已写好，由环境变量驱动：

```
VPSPILOT_KEYSTORE_PATH / VPSPILOT_KEYSTORE_PASSWORD
VPSPILOT_KEY_ALIAS    / VPSPILOT_KEY_PASSWORD
```

未配置时产出 `app-release-unsigned.apk`（可构建，**不能直接安装**）。
配置环境变量后自动签名。

---

## 二、功能检查（逐项）

| 功能 | 实现状态 | 编译 | 单元测试 | 集成测试 | 真机测试 |
|---|---|---|---|---|---|
| VPS 添加与编辑 | ❌ 未实现（仅列表展示） | — | — | — | — |
| SSH 密码认证 | ✅ 代码完整 | ✅ | ⚠️ 无直测 | ❌ | ❌ |
| SSH 私钥认证 | ✅ 代码完整 | ✅ | ⚠️ 无直测 | ❌ | ❌ |
| SSH Host Key 验证 | ✅ DefaultHostKeyVerifier | ✅ | ❌ 未写单测 | ❌ | ❌ |
| SSH 交互终端 | ✅ PTY + 模拟器 + 扩展键盘 | ✅ | ✅ 39 项 | ❌ | ❌ |
| SFTP 文件管理 | ✅ 接口完整 | ✅ | ✅ 4 项 | ❌ | ❌ |
| CPU 采集 | ✅ 含两次采样差值 | ✅ | ✅ 22 项（解析） | ❌ | ❌ |
| 内存采集 | ✅ MemAvailable 优先 | ✅ | ✅ 同上 | ❌ | ❌ |
| 磁盘采集 | ✅ df + diskstats | ✅ | ✅ 同上 | ❌ | ❌ |
| 网络流量采集 | ✅ 含虚拟网卡排除 | ✅ | ✅ 同上 | ❌ | ❌ |
| VLESS 导入与连接 | ⚠️ 配置生成✅，**导入未做** | ✅ | ✅ 12 项 | ❌ | ❌ |
| Hysteria2 | ❌ Xray 不支持（需 sing-box） | — | — | — | — |
| VPN 断开 | ✅ 含配置清理 | ✅ | ✅ 10 项 | ❌ | ❌ |
| 网络切换 | ⚠️ 状态机有 Reconnecting，**监听未接** | ✅ | — | ❌ | ❌ |
| 多节点测速 | ✅ measureOutboundDelay | ✅ | ⚠️ 间接 | ❌ | ❌ |
| 网站测速 | ✅ OkHttp EventListener | ✅ | ✅ 10 项 | ❌ | ❌ |
| 出口 IP 查询 | ✅ 3 数据源 | ✅ | ✅ 6 项 | ❌ | ❌ |
| 数据持久化 | ✅ Room 16 表 + 迁移 | ✅ | ✅ 27 项 | ❌ | ❌ |
| 历史记录 | ✅ 分层聚合 + 图表 UI | ✅ | ✅ 10 项 | ❌ | ❌ |
| 告警通知 | ⚠️ 判定✅ + Notifier✅，**调度未接** | ✅ | ✅ 17 项 | ❌ | ❌ |

### 明确未实现的功能

| 功能 | 说明 |
|---|---|
| VPS 添加/编辑 UI | 只有列表页，无表单 |
| Hysteria2 支持 | Xray 内核不支持该协议，需换 sing-box（GPL-3.0） |
| 节点导入 | URI / 二维码 / 剪贴板 三种入口**均未实现** |
| 订阅管理 | 未实现 |
| 网络切换监听 | `ConnectivityManager` 回调未接 |
| 告警调度接线 | `AlertEvaluator` 与 `AlertNotifier` 都写好了，但**没有调用方把它们串起来** |
| 终端接入真实会话 | `TerminalScreen` 用 `remember{}` 空状态，未接 `JschShellSession` |

---

## 三、敏感信息检查

| 检查项 | 结果 |
|---|---|
| SharedPreferences | ✅ 未使用 |
| DataStore | ✅ 仅存非敏感设置（主题/间隔/阈值） |
| Room | ✅ 只存 `credential_alias`，**无明文凭据** |
| Logcat | ✅ 无凭据日志（`Log` 仅打印状态码与错误） |
| 崩溃日志 | ✅ 无凭据 |
| Android Backup | ✅ `allowBackup="false"` + `fullBackupContent="false"` |
| 剪贴板 | ✅ 未向剪贴板写入凭据 |
| 配置导出 | ⚠️ 未实现该功能 |
| 临时文件 | ✅ **本次已修**（见下） |

### 🔴 本次审计修复的安全问题

**1. Xray 配置明文落盘（严重）**

原代码：
```kotlin
cfgFile.writeText(configJson)   // 含 UUID / 密码，0600 都没设
```
且 `stop()` **从不删除**该文件 —— 凭据长期留在 `filesDir/vpn/xray_active.json`。

修复：新增 `SecureConfigFile`
- 先创建空文件 → 立即 `chmod 0600` → 再写内容 → 写完再确认权限
- 停止 VPN 时零覆盖后删除
- 测速临时文件同样安全删除

**2. Release 无签名配置（高）** — 已加载环境变量驱动的 signingConfig

---

## 四、网络路径检查

| 检查项 | 结论 |
|---|---|
| VPN 路由循环 | ✅ 已排除自身：`addDisallowedApplication(packageName)` |
| SSH 管理连接路由 | ✅ `AlwaysBypassApps` 含 `com.vpspilot`、`com.termux` |
| 直连测速走底层 | ⚠️ 无 VPN 时成立；**有 VPN 时未验证绕过** |
| 指定节点测速 | ✅ 独立配置 + 独立端口（10809 vs 10808） |
| 节点间路径串用 | ✅ 每个测速节点生成独立临时配置 |
| DNS / IPv6 | ⚠️ VPN 内 DNS 设为 `10.10.0.1`（隧道内）；IPv6 可选开启 |
| 连接状态一致性 | ✅ 以 `CoreController.isRunning` 为准，不因点击就标已连接 |

---

## 五、性能检查

| 检查项 | 结果 |
|---|---|
| 内存泄漏 | ✅ 无静态 Context 持有；无匿名内部类持有 Activity |
| 文件描述符泄漏 | ✅ TUN fd 在 `onDestroy` 关闭；`telnet` 通道断开 |
| SSH 会话泄漏 | ⚠️ `JschShellSession` 需调用 `close()`，**调用方尚未接线** |
| VPN 服务泄漏 | ✅ `onRevoke` / `onDestroy` 均清理 |
| 协程泄漏 | ✅ 无 `GlobalScope`；用 `viewModelScope` |
| 重复网络请求 | ✅ IP 查询 5 分钟缓存；测速有同站点限频 1.5s |
| Compose 重组 | ⚠️ `TerminalView` 每帧重建 AnnotatedString（未优化） |
| 数据库无限增长 | ✅ 分层保留 + `AggregateWorker` 清理 |
| 后台耗电 | ✅ WorkManager 约束 + 最短 15 分钟 |
| 启动速度 | ⚠️ Hilt + Room 初始化，未测量 |

---

## 六、兼容性测试

**⚠️ 以下全部为「未验证」—— 本机无 Android 设备**

| 项 | 状态 |
|---|---|
| Android 10 ~ 最新 | ❌ 未验证（仅静态检查 minSdk 29） |
| ARM64 真机 | ❌ 未验证（APK 已确认只含 arm64-v8a） |
| Wi-Fi ↔ 移动网络切换 | ❌ 未验证 |
| 手机锁屏 | ❌ 未验证 |
| 应用进后台 | ❌ 未验证 |
| 系统回收进程 | ❌ 未验证 |
| VPN 授权撤销 | ❌ 未验证（代码有 `onRevoke()`） |
| SSH 服务不可用 | ❌ 未验证 |
| VPS 重启 | ⚠️ 单元测试覆盖计数器归零 |
| 节点配置错误 | ⚠️ 单元测试覆盖部分 |
| DNS 不可用 | ⚠️ 单元测试覆盖 DNS_FAIL |

---

## 七、单元测试汇总

CI 实际执行，13 个测试类 **193 项全部通过**：

| 测试类 | 用例 |
|---|---|
| TerminalBufferTest | 25 |
| ProcParserTest | 22 |
| LogSanitizerTest | 17 |
| AlertEvaluatorTest | 17 |
| AesGcmCryptoTest | 16 |
| TerminalKeysTest | 14 |
| BackoffAndPacingTest | 12 |
| XrayConfigBuilderTest | 12 |
| ErrorClassifierTest | 10 |
| MetricAggregatorTest | 10 |
| VpnStateTest | 10 |
| SeriesSegmenterTest | 10 |
| IpInfoConsensusTest | 6 |
| RemoteFileTest | 4 |
| FormatTest | 9 |
| **合计** | **194** |

---

## 八、本次审查修复的问题（7 项）

| # | 问题 | 严重度 | 修复 |
|---|---|---|---|
| 1 | Xray 配置明文落盘且不删 | **严重** | SecureConfigFile（0600 + 零覆盖删除） |
| 2 | Release 无签名配置 | 高 | 环境变量驱动 signingConfig |
| 3 | Release 构建失败 | 高 | 删除残留的 debug-only import |
| 4 | MonitorTaskHandler 无实现 | 中 | 新增 DefaultMonitorTaskHandler |
| 5 | 告警只判定不发送 | 中 | 新增 AlertNotifier |
| 6 | data:db 引用 data:ssh 导致 KSP 失败 | 中 | Handler 移到 app 层 |
| 7 | DemoDataProvider 死代码 | 低 | 删除 |
