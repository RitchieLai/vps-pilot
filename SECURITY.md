# 安全策略

## 1. 凭据存储

| 数据 | 存储位置 | 加密方式 |
|---|---|---|
| SSH 密码 | Android Keystore | AES-256-GCM，密钥不可导出 |
| SSH 私钥 | Android Keystore | 同上 |
| 私钥口令 | Android Keystore | 同上 |
| VPN UUID / 密码 | Android Keystore | 同上 |
| 服务器地址/端口/用户名 | Room | 明文（非敏感） |
| REALITY 公钥 / ShortId | Room | 明文（公开信息） |

**数据库永不存储明文凭据**，仅保存 Keystore 别名（`credentialAlias`）。

## 2. SSH 主机密钥验证（TOFU）

1. 首次连接：拉取服务器公钥 → 计算 SHA-256 指纹 → 弹窗要求用户确认 → 存入 `server.hostKeyFingerprint`
2. 后续连接：比对指纹，**不一致立即中止连接**
3. 用户可手动信任新指纹，但需二次确认并记录到日志（不含敏感信息）
4. **绝不实现"自动接受所有主机密钥"**

## 3. TLS 策略

- `network_security_config.xml` 默认 `cleartextTrafficPermitted="false"`
- 仅信任系统 CA
- **不实现** `TrustManager` 忽略证书校验
- 明文域名白名单仅限测速目标（`cp.cloudflare.com`、`www.gstatic.com`）

## 4. 敏感页面保护

以下操作需生物识别（`BiometricPrompt` + `CryptoObject`）：

- 查看 / 编辑 SSH 凭据
- 导出节点二维码或 URI
- 导出配置备份

## 5. 日志脱敏

统一使用 `SafeLogger`，自动过滤：

- UUID 格式（`[0-9a-f]{8}-[0-9a-f]{4}-...`）
- `vless://` / `hysteria2://` / `ss://` / `trojan://` URI
- `-----BEGIN ... PRIVATE KEY-----` 私钥块
- 密码字段（按 key 名匹配 `password` / `passwd` / `token` / `secret`）

**Release 构建禁止输出任何网络请求详情。**

## 6. 权限最小化

| 权限 | 用途 | 是否必需 |
|---|---|---|
| INTERNET | SSH / 测速 / 订阅 | 必需 |
| ACCESS_NETWORK_STATE | 识别 Wi-Fi / 蜂窝 | 必需 |
| ACCESS_WIFI_STATE | 同上 | 必需 |
| FOREGROUND_SERVICE[_SPECIAL_USE] | 监控与 VPN 常驻 | 阶段 3/6 |
| POST_NOTIFICATIONS | 告警通知 | 阶段 5 |
| USE_BIOMETRIC | 敏感页面保护 | 阶段 1 |

**不申请**：位置、通讯录、存储（除非 SFTP 必须，届时使用 SAF）、相机（二维码用 CameraX 时按需申请）。

## 7. 数据外传

- 不集成任何广告 / 埋点 / 崩溃统计 SDK
- 服务器配置与凭据**不上传任何第三方**
- IP 查询若使用外部 API，需在设置中明示并可关闭（优先走自有 VPS 查询）

## 8. 只读原则

- 监控采集仅执行只读命令（`/proc` 读取、`free`、`df`、`uptime`）
- 涉及写入/删除的操作（重启服务、删除文件）必须二次确认

## 9. 报告安全问题

本项目为个人自用工具。发现安全问题请在仓库提交 Issue（勿公开利用细节）。
