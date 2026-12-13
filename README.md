# VPS Pilot

一款 Android 原生应用，用于集中管理个人 VPS 与代理节点：监控运行状态、SSH 远程终端、
节点管理、网络质量测速与诊断。

## 项目状态

**阶段 0（项目底座）已完成**，其余模块按下表推进。

| 模块 | 状态 |
|---|---|
| 项目骨架与构建流水线 | ✅ 完成 |
| 主题 / 国际化 / 导航骨架 | ✅ 完成 |
| 网络测速统计核心逻辑 | ✅ 完成（9 项单元测试通过） |
| 凭据安全存储（Keystore） | ⬜ 阶段 1 |
| 服务器管理 + SSH | ⬜ 阶段 2 |
| Dashboard 看板 | ⬜ 阶段 3 |
| 网络质量测试 | ⬜ 阶段 4 |
| IP 诊断 + 历史告警 | ⬜ 阶段 5 |
| VPN 节点与连接 | ⚠️ 阶段 6（内核依赖待决策） |
| SSH 终端 + SFTP | ⬜ 阶段 7 |

详见 [`docs/ROADMAP.md`](docs/ROADMAP.md)。

## 技术栈

- Kotlin 2.2.20 · Jetpack Compose (BOM 2026.12.00) · Material 3
- MVVM + 分层架构 · Coroutines / Flow
- Hilt 2.57.2（依赖注入）· Room 2.8.5（结构化数据）· DataStore 1.3.0（配置）
- 多模块 Gradle（Kotlin DSL）· 最低 Android 10 (API 29) · 目标 API 36
- 仅 ARM64

## 构建

**本机无法编译**（1 核 / 957MB 内存 / 剩余磁盘不足），必须使用 GitHub Actions 或性能足够的机器。

### GitHub Actions（推荐）

1. 将本仓库推送到 GitHub
2. 进入 Actions 页面，运行 `Build APK` 工作流
3. 在 Artifacts 中下载 `vps-pilot-debug-apk`

### 本地构建（需 8GB+ 内存、30GB+ 磁盘、JDK 17、Android SDK 36）

```bash
./gradlew assembleDebug
# 产物: app/build/outputs/apk/debug/app-debug.apk
```

## 零预置配置（重要）

**本应用是纯通用客户端，不包含任何真实服务器信息。**

- 仓库中无任何真实 IP、UUID、密码、REALITY 密钥
- 所有服务器配置由你在 App 内本地填写
- 无内置节点、无预置订阅、无云同步
- CI 强制扫描，发现疑似凭据直接阻断构建

详见 [`docs/ZERO_PRESET_POLICY.md`](docs/ZERO_PRESET_POLICY.md)。

### 第三方内核说明

Xray 内核（`libv2ray.aar`，59MB）**不提交到仓库**，构建时由
`scripts/fetch-xray-aar.sh` 自动下载并校验 SHA-256。

```bash
./scripts/fetch-xray-aar.sh    # 手动获取
```

## 凭据安全

本项目**不存储任何明文凭据**：

- SSH 密码 / 私钥 / 口令 → Android Keystore（AES-256-GCM）
- 数据库仅保存 Keystore 别名
- 应用数据禁止云备份与设备迁移导出

详见 [`SECURITY.md`](SECURITY.md)。

## 许可证

本项目代码采用 Apache-2.0。第三方组件许可见 [`THIRD_PARTY_LICENSES.md`](THIRD_PARTY_LICENSES.md)。

> ⚠️ 若 VPN 模块采用 GPL-3.0 客户端内核，整个项目须改为 GPL-3.0 分发。此决策待定，见 `docs/ARCHITECTURE.md` 第 10 节。
