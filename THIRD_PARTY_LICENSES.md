# 第三方组件许可证清单

> 所有版本均经 2026-12-03 实际访问仓库元数据验证存在。

## 核心依赖

| 组件 | 版本 | 许可证 | 用途 | 分发要求 |
|---|---|---|---|---|
| Kotlin Stdlib | 2.2.20 | Apache-2.0 | 语言运行时 | 保留版权声明 |
| AndroidX Core KTX | 1.17.0 | Apache-2.0 | Android 基础扩展 | 同上 |
| Jetpack Compose BOM | 2026.12.00 | Apache-2.0 | UI 框架 | 同上 |
| Compose Material3 | BOM 管理 | Apache-2.0 | Material Design 3 | 同上 |
| AndroidX Lifecycle | 2.9.4 | Apache-2.0 | 生命周期 | 同上 |
| AndroidX Navigation Compose | 2.10.2 | Apache-2.0 | 导航 | 同上 |
| AndroidX Activity Compose | 1.11.0 | Apache-2.0 | Compose Activity | 同上 |
| AndroidX Room | 2.8.5 | Apache-2.0 | 本地数据库 | 同上 |
| AndroidX DataStore | 1.3.0 | Apache-2.0 | 键值配置 | 同上 |
| AndroidX WorkManager | 2.12.0 | Apache-2.0 | 后台任务 | 同上 |
| AndroidX Security Crypto | 1.1.0 | Apache-2.0 | 加密支持 | 同上 |
| AndroidX Biometric | 1.4.0 | Apache-2.0 | 生物识别 | 同上 |

## 依赖注入

| 组件 | 版本 | 许可证 | 说明 |
|---|---|---|---|
| Dagger Hilt | 2.57.2 | Apache-2.0 | 版本受限于 AGP 8.x 兼容性 |
| AndroidX Hilt | 1.4.0 | Apache-2.0 | Hilt 与 AndroidX 集成 |

## 网络

| 组件 | 版本 | 许可证 | 说明 |
|---|---|---|---|
| OkHttp | 5.5.1 | Apache-2.0 | HTTP 客户端 + EventListener 分阶段计时 |
| JSch (mwiede fork) | 2.28.9 | **BSD-3-Clause** | SSH 协议实现；需在分发时保留版权声明与免责条款 |
| Bouncy Castle | 1.87 | **MIT** | 加密算法（ed25519 等） |
| kotlinx-serialization | 1.13.0 | Apache-2.0 | JSON 解析 |
| Gson | 2.15.0 | Apache-2.0 | 备用 JSON 解析 |

## 协程与异步

| 组件 | 版本 | 许可证 |
|---|---|---|
| kotlinx-coroutines | 1.11.0 | Apache-2.0 |

## 图片

| 组件 | 版本 | 许可证 |
|---|---|---|
| Coil 3 | 3.7.0 | Apache-2.0 |

## 测试（不随应用分发）

| 组件 | 版本 | 许可证 |
|---|---|---|
| JUnit 4 | 4.13.2 | EPL-1.0 |
| MockK | 1.14.7 | Apache-2.0 |
| Turbine | 1.2.1 | Apache-2.0 |
| kotlinx-coroutines-test | 1.11.0 | Apache-2.0 |

---

## VPN 内核（已决策：方案 B）

### AndroidLibXrayLite — libv2ray.aar

| 项 | 值 |
|---|---|
| 项目 | [2dust/AndroidLibXrayLite](https://github.com/2dust/AndroidLibXrayLite) |
| 版本 | **v26.12.11** |
| 产物 | `libv2ray.aar`（61,990,203 字节 / 约 59 MB） |
| 许可证 | **LGPL-3.0** |
| 上游内核 | Xray-core |
| 含 ABI | armeabi-v7a / arm64-v8a / x86 / x86_64 |
| 本项目使用 | 仅 **arm64-v8a**（通过 `abiFilters` 裁剪） |
| 引入方式 | 本地文件 `libs/libv2ray.aar`（Maven/JitPack 均无可用发布） |

### LGPL-3.0 分发义务（重要）

LGPL 允许**闭源应用动态链接** LGPL 库，条件如下：

1. ✅ **必须声明**使用了该库及其版本，附许可证全文
2. ✅ **必须允许用户替换**该库（本项目通过 AAR 形式链接，用户可自行重新打包替换）
3. ⚠️ **修改库本身**的部分必须以 LGPL-3.0 开源（本项目不修改 AAR，直接使用原始产物）
4. ✅ 应用自身代码**无需**开源（这是 LGPL 与 GPL 的关键差异）

**本项目的做法：**
- 在「设置 → 关于」页展示第三方组件与许可证
- 仓库 `THIRD_PARTY_LICENSES.md` 附 LGPL-3.0 全文链接
- 不修改 `libv2ray.aar` 内部代码
- 在 README 说明如何替换内核

> ⚠️ 若未来改用 sing-box（GPL-3.0），则整个 App 必须以 GPL-3.0 开源。

### 许可证全文

LGPL-3.0: https://www.gnu.org/licenses/lgpl-3.0.txt

---

## 分发注意事项

1. **BSD-3-Clause (JSch)**：二进制分发时须在关于页面或文档中保留原始版权声明、条件与免责声明。
2. **MIT (Bouncy Castle)**：保留版权与许可声明。
3. **Apache-2.0**：保留 NOTICE 文件与版权声明。
4. 本清单须在每次新增依赖时同步更新。

## GFWList domain snapshot

Unmodified data from https://github.com/Loyalsoldier/v2ray-rules-dat/blob/release/gfw.txt (Git blob 6daa1f487cf285dcf757c163aafcdc12191f3ab5), derived from https://github.com/gfwlist/gfwlist (LGPL-2.1, https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html). Plain text in data/vpn/src/main/assets/gfw.txt.

- ZXing core 3.5.3 (https://github.com/zxing/zxing) and ZXing Android Embedded 4.3.0 (https://github.com/journeyapps/zxing-android-embedded), Apache License 2.0. Local QR reading and writing.
