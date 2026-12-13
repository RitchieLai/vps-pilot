# 任务追踪

> 状态：`[ ]` 待办 · `[~]` 进行中 · `[x]` 完成 · `[!]` 阻塞

## 阶段 0：项目底座 ✅

- [x] 环境评估（本机无法编译，已记录约束）
- [x] 依赖版本查证（全部经仓库元数据验证）
- [x] 可行性报告 `docs/FEASIBILITY.md`
- [x] 架构设计 `docs/ARCHITECTURE.md`
- [x] 需求清单 `REQUIREMENTS.md`
- [x] Gradle 多模块骨架（16 个模块）
- [x] 版本目录 `gradle/libs.versions.toml`
- [x] 根 build / settings / wrapper
- [x] 核心数据模型（`ServerProfile` / `ServerMetrics` / `TestResult` / `TestSummary`）
- [x] 统计计算 `TestStatistics` + 9 项单元测试（已实际执行，全部通过）
- [x] M3 主题（深/浅/跟随系统）+ 语义色 + 排版
- [x] 复用组件（`RingProgress` / `MetricBar` / `StatusDot` / `EmptyState`）
- [x] 五 Tab 导航骨架 + 占位页面
- [x] 国际化（zh 默认 / en 预留）
- [x] 应用图标（矢量自适应图标）
- [x] 网络安全配置（禁明文，仅系统 CA）
- [x] GitHub Actions 构建流水线
- [x] 11 份根目录文档

## 阶段 1：数据层与安全基座 ✅

- [x] `core:security` AES-256-GCM 加解密封装（`AesGcmCrypto`）
- [x] `CredentialStore` 接口定义
- [x] `KeystoreCredentialStore` Android Keystore 实现（主密钥不可导出）
- [x] `BiometricGate` 生物识别封装（含可用性检查、错误码映射）
- [x] `LogSanitizer` 日志脱敏（UUID / 代理 URI / PEM 私钥 / key=value / Bearer）
- [x] `core:datastore` 偏好设置（12 项配置，Flow 响应式）
- [x] `data:db` Room 9 张表 + 3 个 DAO
- [x] 数据库迁移策略（禁用 destructive migration）
- [x] DI 装配（SecurityModule / DatabaseModule）
- [x] 单元测试：AesGcmCrypto 15 项、LogSanitizer 17 项 **全部实际执行通过**
- [ ] 数据保留清理 Worker（阶段 5 实现）
- [ ] instrumented 测试（Keystore / Room 需真机）

## 安全整改（2026-12-13）✅

- [x] 移除测试代码中的真实 IP / UUID / REALITY 公钥 / shortId
- [x] 全部测试数据替换为 RFC 5737 文档地址与明显虚构占位符
- [x] AAR 二进制移出仓库，改由 CI 下载 + SHA-256 校验
- [x] 新增 `docs/ZERO_PRESET_POLICY.md` 零预置配置规范
- [x] 新增 `scripts/check-no-secrets.sh` 自动化敏感信息检查
- [x] CI 集成检查，检出即阻断构建
- [x] 注入假数据验证检查器有效性（检出私钥 / IP / UUID）

## 阶段 2：服务器管理 + SSH

- [ ] `data:ssh` JSch 连接封装
- [ ] 密码 / 私钥 / 私钥口令三种认证
- [ ] Host Key TOFU 校验
- [ ] SSH 连接测试（握手耗时）
- [ ] 系统信息解析（`/proc/stat`、`/proc/meminfo`、`df`、`uptime`）
- [ ] 服务器 CRUD UI + 分组 + 多服务器切换
- [ ] 集成测试（需真实 VPS）

## 阶段 3：Dashboard

- [ ] 指标采集 UseCase + 轮询
- [ ] 实时速率计算（采样差值）
- [ ] 看板 UI（环形进度 + 状态卡）
- [ ] 前台服务保活
- [ ] 离线判定

## 阶段 4：网络质量测试

- [ ] `data:net` OkHttp + EventListener 分阶段计时
- [ ] 直连测试（`VpnService.protect`）
- [ ] VPS 侧测试（SSH 执行 curl）
- [ ] 矩阵测试 UI
- [ ] 历史曲线图表

## 阶段 5：IP 诊断 + 告警

- [ ] 出口 IP / ASN / ISP 查询（多源）
- [ ] IP 变化历史
- [ ] 告警规则引擎 + NotificationChannel

## 阶段 6：VPN ⚠️ 阻塞

- [!] **等待 D1 决策**：gomobile 自编译 vs 复用 GPL 客户端
- [ ] 6a 内核技术验证
- [ ] 6b 节点模型 + URI 解析
- [ ] 6c 二维码/剪贴板/订阅导入
- [ ] 6d VpnService 集成（全局代理）
- [ ] 6e 分应用代理
- [ ] 6f 节点独立测速

## 阶段 7：SSH 终端

- [ ] ANSI 终端渲染
- [ ] 扩展按键栏
- [ ] 多会话
- [ ] SFTP

## 阻塞项与待决

| # | 事项 | 需要谁决定 |
|---|---|---|
| B1 | VPN 内核方案（影响开源协议） | 用户 |
| B2 | 构建环境（GitHub Actions 需仓库） | 用户 |
| B3 | 真实 VPS 凭据（阶段 2 集成测试） | 用户 |
