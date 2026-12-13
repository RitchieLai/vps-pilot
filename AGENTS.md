# AGENTS.md — 开发协作约定

本文件定义 AI 助手与开发者在本项目中的协作规则。

## 硬性约束

1. **禁止虚构 API 与依赖版本。** 所有第三方库版本必须经 Maven/Google Maven 实际可访问验证。
2. **禁止伪代码与省略实现。** 提交的代码必须完整可编译。
3. **禁止用固定模拟数据冒充功能。** 模拟数据仅允许出现在 `@Preview` 与测试中，且必须显式标注。
4. **未实现的功能必须明确标注**，不得在 UI 或文档中宣称已完成。
5. **每阶段必须执行 Gradle 编译**；编译失败须定位根因后修复，不得跳过后宣称完成。
6. **保留已工作的代码**，避免无必要的大规模重构。

## 已发现的环境约束（勿重复踩坑）

| 约束 | 说明 |
|---|---|
| 开发机无法编译 Android | 1 核 / 957MB 内存 / 剩余磁盘 <10GB。仅可做代码编写与纯 JVM 单元测试 |
| Hilt 版本上限 | **Hilt ≤ 2.57.2** 才兼容 AGP 8.x；2.58+ 强制要求 AGP 9.0+（当前 AGP 9 仅 alpha） |
| sing-box 无官方 AAR | Maven Central 无 `io.nekohasekai:libbox`；JitPack 全部版本构建 Error |
| AndroidX 仓库 | AndroidX 组件在 **Google Maven**（`dl.google.com/dl/android/maven2`），不在 Maven Central |
| 本机可跑 Kotlin | 已装 JDK 17 + kotlinc 2.2.20（`/tmp/kotlinc`），可编译纯 JVM 模块并跑 JUnit |

## 版本更新流程

修改任何依赖版本前，先执行：

```bash
curl -s -o /dev/null -w "%{http_code}" \
  "https://repo1.maven.org/maven2/<group-path>/<artifact>/<version>/<artifact>-<version>.pom"
```

返回 `200` 才可写入 `libs.versions.toml`。

## 文档同步

每次实质性变更必须同步更新：`TASKS.md`、`CHANGELOG.md`、`TEST_REPORT.md`。
