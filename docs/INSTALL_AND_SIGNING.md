# VPS Pilot — 安装与使用说明

## 一、安装

### Debug 版（可直接安装）

1. 打开 CI 构建页：https://github.com/RitchieLai/vps-pilot/actions
2. 选最新一次 success 的构建
3. 页面底部 **Artifacts** → 下载 `vps-pilot-debug-apk`
4. 解压得到 `app-debug.apk`
5. 手机上安装（需允许「安装未知来源应用」）

**包名**：`com.vpspilot.debug`

### Release 版（需先签名）

CI 产出的是 `app-release-unsigned.apk` —— **不能直接安装**。

要得到可安装的 release 包，见下文「签名密钥管理」。

---

## 二、首次使用

### 1. 添加服务器

> ⚠️ **当前版本还没有「添加服务器」界面**（见 KNOWN_ISSUES KI-101）。
> 数据需要通过其他方式写入 Room 数据库。

### 2. 连接 VPN

1. 底部导航 → **VPN**
2. 点右上角 **+** 添加节点（同样尚未实现导入 UI）
3. 选中节点 → 点电源按钮
4. 首次会弹出系统 VPN 授权对话框 → 允许

### 3. 查看监控

1. 底部导航 → **首页**
2. 会显示 CPU / 内存 / 磁盘 环形图、网络曲线、网站延迟

### 4. SSH 终端

> ⚠️ 终端页面已实现 UI（含 ANSI 渲染、扩展键盘），
> 但尚未接入真实 SSH 会话（KI-107）。

---

## 三、权限说明

| 权限 | 用途 |
|---|---|
| INTERNET | SSH、测速、IP 查询 |
| ACCESS_NETWORK_STATE | 区分 Wi-Fi / 蜂窝 |
| FOREGROUND_SERVICE | VPN 前台服务 |
| FOREGROUND_SERVICE_SPECIAL_USE | VPN 服务类型 |
| POST_NOTIFICATIONS | 告警通知 |
| USE_BIOMETRIC | 保护敏感页面 |

**无**存储权限、**无**位置权限、**无**通讯录权限。

---

## 四、安全说明

- 所有凭据经 Android Keystore 加密后存储，**不明文落盘**
- VPN 配置文件写入时权限 0600，停止时零覆盖删除
- `allowBackup=false`，不参与系统备份
- 无第三方统计/广告 SDK
- 无预置任何服务器信息（零预置原则）

---

## 五、签名密钥管理

### 生成密钥（只需一次）

```bash
keytool -genkeypair -v \
  -keystore vpspilot-release.jks \
  -keyalg RSA -keysize 4096 -validity 10000 \
  -alias vpspilot \
  -storepass <你的密码> -keypass <你的密码>
```

### 在 CI 中启用签名

到 GitHub 仓库 **Settings → Secrets and variables → Actions**，添加四个 Secret：

| Secret 名 | 值 |
|---|---|
| `VPSPILOT_KEYSTORE_PATH` | CI 上 keystore 的路径（需先把 jks 以 base64 存入另一个 secret 并解码） |
| `VPSPILOT_KEYSTORE_PASSWORD` | keystore 密码 |
| `VPSPILOT_KEY_ALIAS` | `vpspilot` |
| `VPSPILOT_KEY_PASSWORD` | key 密码 |

然后在 workflow 的 `Build release APK` 步骤前加：

```yaml
- name: Decode keystore
  run: |
    echo "${{ secrets.VPSPILOT_KEYSTORE_BASE64 }}" | base64 -d > $RUNNER_TEMP/release.jks
  env:
    VPSPILOT_KEYSTORE_PATH: ${{ runner.temp }}/release.jks
```

### ⚠️ 密钥丢失后果

**keystore 一旦丢失，已发布的 App 永远无法升级**（签名不一致会被系统拒绝）。
请务必将 `.jks` 文件与密码备份到安全位置。

**密钥绝不进版本库** —— `.gitignore` 已排除 `*.jks` / `*.keystore`。

---

## 六、后续升级

1. 修改代码 → push 到 `main`
2. GitHub Actions 自动构建
3. 下载新 APK 覆盖安装

`versionCode` 在 `app/build.gradle.kts` 中递增。
