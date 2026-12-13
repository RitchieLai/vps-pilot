# VPS Pilot — 架构设计

## 1. 总体架构

采用**分层 + 模块化**架构，单向依赖：`UI → Domain → Data`。

```
┌───────────────────────────────────────────────────────────┐
│                    :app (壳工程)                            │
│          MainActivity · Application · Navigation           │
└──────────────────────────┬────────────────────────────────┘
                           │
        ┌──────────────────┼──────────────────┐
        ▼                  ▼                  ▼
┌───────────────┐  ┌───────────────┐  ┌───────────────┐
│  :feature:*   │  │  :core:ui     │  │  :core:design │
│  UI + VM      │  │  通用组件      │  │  M3 主题       │
└───────┬───────┘  └───────────────┘  └───────────────┘
        │
        ▼
┌───────────────────────────────────────────────────────────┐
│                      :domain                               │
│   UseCase · Repository 接口 · 领域模型（纯 Kotlin）          │
└──────────────────────────┬────────────────────────────────┘
                           │
        ┌──────────────────┼──────────────────┬─────────────┐
        ▼                  ▼                  ▼             ▼
┌──────────────┐  ┌──────────────┐  ┌──────────────┐  ┌─────────┐
│ :data:ssh    │  │ :data:net    │  │ :data:vpn    │  │:data:db │
│ JSch         │  │ OkHttp       │  │ libbox(待定)  │  │ Room    │
└──────────────┘  └──────────────┘  └──────────────┘  └─────────┘
        │                  │                  │             │
        └──────────────────┴──────────────────┴─────────────┘
                           ▼
                  ┌─────────────────┐
                  │  :core:security │
                  │  Keystore·Bio   │
                  └─────────────────┘
```

## 2. 模块依赖关系

```
app
 ├─ feature:dashboard  ─┐
 ├─ feature:servers    ─┤
 ├─ feature:terminal   ─┼─→ domain ─→ core:model
 ├─ feature:vpn        ─┤              core:common
 ├─ feature:nettest    ─┤              core:security
 ├─ feature:diagnostics─┤
 └─ feature:settings   ─┘
        │
        ▼
   core:ui · core:design
        │
        ▼
   data:ssh · data:net · data:vpn · data:db
        │
        ▼
   core:security · core:datastore
```

**规则：**
- `domain` 不依赖任何 Android 框架（纯 Kotlin JVM），便于单元测试
- `feature` 之间**禁止横向依赖**，通过 `domain` 的接口通信
- `data` 层实现 `domain` 定义的 Repository 接口
- `core:*` 只提供能力，不含业务逻辑

## 3. 分层详解

### 3.1 UI 层（Compose + MVVM）

每个 Feature 模块内部结构：

```
feature/dashboard/
├── DashboardScreen.kt        # Composable 页面
├── DashboardViewModel.kt     # 状态持有 + 事件处理
├── DashboardUiState.kt       # 不可变状态类
├── components/               # 该页面专用组件
└── navigation/
    └── DashboardNavigation.kt
```

**状态管理约定：**
- `ViewModel` 暴露 `StateFlow<UiState>`
- `UiState` 为不可变 `data class`，含 `loading / error / data` 三态
- 单向数据流：UI 发 Event → VM 处理 → 更新 State → UI 重组

### 3.2 Domain 层（纯 Kotlin）

```
domain/
├── model/           # 领域模型，无框架注解
├── repository/      # 接口定义
└── usecase/         # 单个业务动作，可组合
```

### 3.3 Data 层

```
data/ssh/
├── JschSshClient.kt          # JSch 封装
├── SshRepositoryImpl.kt      # 实现 domain 接口
├── model/                    # DTO + Mapper
└── di/                       # Hilt Module
```

## 4. 数据库设计（Room）

### 4.1 ER 关系

```
┌─────────────┐       ┌──────────────┐
│   server    │──1:N──│ server_metric│
│  (VPS 配置)  │       │  (监控历史)   │
└──────┬──────┘       └──────────────┘
       │
       │ N:1
┌──────▼──────┐
│ server_group│
└─────────────┘

┌─────────────┐       ┌──────────────┐
│    node     │──1:N──│  node_probe  │
│  (代理节点)  │       │  (测速历史)   │
└──────┬──────┘       └──────────────┘
       │
       │ N:1
┌──────▼──────┐
│  node_group │
└─────────────┘

┌──────────────────┐
│  ip_history      │  出口 IP 变化记录
└──────────────────┘

┌──────────────────┐
│  app_setting     │  非敏感配置（敏感项走 Keystore）
└──────────────────┘
```

### 4.2 表结构

#### `server` — 服务器配置

| 字段 | 类型 | 说明 |
|---|---|---|
| id | Long (PK, autoGen) | |
| alias | String | 显示名称 |
| host | String | IP 或域名 |
| port | Int | SSH 端口，默认 22 |
| username | String | |
| authType | Enum | PASSWORD / PRIVATE_KEY |
| credentialRef | String | **Keystore 别名，非明文** |
| hostKeyFingerprint | String? | 首次连接记录的指纹 |
| groupId | Long? | FK → server_group |
| createdAt / updatedAt | Long | |

> ⚠️ **密码/私钥绝不入库**，数据库仅存 Keystore 别名。

#### `server_metric` — 监控采样

| 字段 | 类型 | 说明 |
|---|---|---|
| id | Long (PK) | |
| serverId | Long (FK, INDEX) | |
| timestamp | Long (INDEX) | 采样时间 |
| cpuPercent | Float | |
| memUsedKb / memTotalKb | Long | |
| swapUsedKb / swapTotalKb | Long | |
| diskUsedKb / diskTotalKb | Long | |
| load1 / load5 / load15 | Float | |
| uptimeSec | Long | |
| rxBytes / txBytes | Long | 累计流量 |
| sshLatencyMs | Int | SSH 往返延迟 |

复合索引 `(serverId, timestamp)` 支持按时间范围查询曲线数据。

#### `node` — 代理节点

| 字段 | 类型 | 说明 |
|---|---|---|
| id | Long (PK) | |
| name | String | |
| protocol | Enum | VLESS / HY2 / (预留 TROJAN, SS, TUIC) |
| transport | Enum? | TCP / WS / GRPC |
| server / port | String / Int | |
| credentialRef | String | UUID/密码存 Keystore |
| tlsEnabled | Boolean | |
| sni | String? | |
| realityPublicKey / realityShortId | String? | REALITY 公钥非敏感，可入库 |
| wsPath / grpcServiceName | String? | |
| rawUri | String? | 原始导入 URI（引用凭证，不含明文） |
| groupId | Long? | |
| createdAt / updatedAt | Long | |

#### `node_probe` — 测速历史

| 字段 | 类型 | 说明 |
|---|---|---|
| id | Long (PK) | |
| nodeId | Long (FK, INDEX) | |
| targetUrl | String | |
| timestamp | Long (INDEX) | |
| dnsMs / connectMs / tlsMs / ttfbMs / totalMs | Int? | 各阶段耗时 |
| statusCode | Int? | |
| success | Boolean | |
| testMode | Enum | DIRECT / VIA_NODE / VIA_VPS |

#### `ip_history` — 出口 IP 变化

| 字段 | 类型 | 说明 |
|---|---|---|
| id | Long (PK) | |
| timestamp | Long (INDEX) | |
| mode | Enum | DIRECT / VPN |
| ipAddress | String | |
| asn / isp / country | String? | |

### 4.3 数据保留策略

- `server_metric`：保留 30 天，超期由 WorkManager 定期清理
- `node_probe`：保留 30 天
- `ip_history`：保留 90 天
- 采样频率可配：默认 5 分钟（监控）/ 手动触发（测速）

## 5. 页面结构与导航

### 5.1 导航图

```
MainActivity
└── NavHost (底部导航栏)
    ├── dashboard      DashboardScreen
    ├── servers        ServerListScreen
    │   ├── server/{id}          ServerDetailScreen
    │   ├── server/{id}/edit     ServerEditScreen
    │   └── server/{id}/terminal TerminalScreen
    ├── vpn            VpnScreen
    │   ├── node/{id}/edit       NodeEditScreen
    │   ├── node/import          NodeImportScreen (URI/二维码/剪贴板)
    │   └── subscription         SubscriptionScreen
    ├── nettest        NetTestScreen
    │   ├── nettest/matrix       MatrixTestScreen
    │   └── nettest/history      TestHistoryScreen
    └── settings       SettingsScreen
        ├── settings/diagnostics DiagnosticsScreen
        └── settings/about       AboutScreen
```

### 5.2 底部导航（5 个 Tab）

| Tab | 图标语义 | 页面 |
|---|---|---|
| 看板 | Dashboard | `dashboard` |
| 服务器 | Dns | `servers` |
| VPN | Shield | `vpn` |
| 测速 | Speed | `nettest` |
| 设置 | Settings | `settings` |

> SSH 终端从「服务器」详情页进入，不占底部栏位。

### 5.3 关键页面交互

**Dashboard**
- 顶部：当前 VPN 状态卡（连接/断开 + 节点名 + 出口 IP）
- 中部：服务器卡片网格（CPU/内存/磁盘环形进度 + 实时速率）
- 底部：常用网站延迟条（水平条形图）

**Terminal**
- 全屏终端区（等宽字体，ANSI 着色）
- 顶部可折叠扩展键栏：`Ctrl` `Alt` `Esc` `Tab` `↑↓←→` `|` `/` `-`
- 底部输入法跟随，支持复制粘贴
- 多会话通过 Tab 切换

**NetTest 矩阵**
- 横轴：目标网站  纵轴：节点
- 单元格显示延迟热力色（绿→黄→红）
- 点击单元格看详细分阶段数据

## 6. 安全架构

### 6.1 凭据管理

```
用户输入密码/私钥
       ↓
Android Keystore (硬件级，StrongBox 优先)
   AES-256-GCM 加密
       ↓
DataStore 存 { alias → ciphertext }
       ↓
Room 表仅存 alias 引用
```

**访问控制：**
- 敏感页面（凭据查看、节点二维码导出）需生物识别
- `BiometricPrompt` 结合 `CryptoObject`，实现"认证即解密"

### 6.2 SSH Host Key 策略（TOFU）

1. 首次连接：获取服务器公钥 → 计算 SHA-256 指纹 → 展示给用户确认 → 存入 `server.hostKeyFingerprint`
2. 后续连接：比对指纹，不一致时**阻断连接并强提示**
3. 用户可显式信任新指纹（需二次确认）

### 6.3 网络安全配置

```xml
<!-- network_security_config.xml -->
<base-config cleartextTrafficPermitted="false">
    <trust-anchors>
        <certificates src="system" />
    </trust-anchors>
</base-config>
```

- 禁止明文 HTTP（测速目标若为 http:// 需单独放行域名白名单）
- 不实现"信任所有证书"的 `TrustManager`

### 6.4 日志脱敏

统一 `SafeLogger` 包装，自动过滤：
- 正则匹配 UUID / 密码 / 私钥块 / `vless://` `hysteria2://` URI
- Release 变体禁止输出任何网络详情

## 7. 并发与异步

| 场景 | 方案 |
|---|---|
| UI 状态 | `StateFlow` + `repeatOnLifecycle` |
| 一次性操作 | `suspend fun` + `viewModelScope` |
| SSH 长连接 | 独立 `CoroutineScope(SupervisorJob + Dispatchers.IO)` |
| 监控轮询 | `WorkManager` 周期任务（≥15 分钟）+ 前台服务（实时速率） |
| 测速并发 | `Semaphore` 限制最大并发数，避免耗尽连接 |
| 数据流 | Room 返回 `Flow`，自动推送 UI 更新 |

## 8. 构建策略

由于开发服务器资源不足（见 `FEASIBILITY.md`），采用：

**GitHub Actions 云端构建**
- 触发：push 到 main / 手动 workflow_dispatch
- 产物：签名的 debug APK（后续可加 release）
- 缓存：Gradle 依赖 + Android SDK，缩短构建时间

本地仅做代码编写与静态检查（ktlint / detekt，无需 Android SDK）。

## 9. 国际化

- 默认 `values/strings.xml` → 简体中文
- 预留 `values-en/strings.xml` → 英文
- 所有用户可见文本走 `stringResource()`，禁止硬编码
- 支持 `values-night/` 深色主题资源

## 10. 待决策项

| # | 决策点 | 选项 | 影响 |
|---|---|---|---|
| D1 | VPN 内核方案 | A: gomobile 自编译 / B: 复用 GPL 客户端 | 决定开源协议与开发量 |
| D2 | 构建环境 | GitHub Actions / 用户自有机器 | 决定交付方式 |
| D3 | IP 查询来源 | 第三方 API / 自有 VPS | 影响隐私与稳定性 |
