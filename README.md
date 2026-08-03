# 倒计时 · Countdown Widget

> 一款极简、无广告、纯本地离线的 Android 桌面倒计时小组件应用。
> 在桌面上钉一块小组件，剩下的天数一眼即知——不用打开 App，也没有任何云端依赖。

---

## 项目简介

「倒计时」是一款面向 Android 11+（API 30）的桌面小组件应用。核心产品就是那块**桌面小组件**：把倒计时钉在桌面上，抬头就能看到"距目标日期还剩几天"。应用内的界面仅用于创建、编辑与美化倒计时条目。

- **极简**：打开 → 添加倒计时 → 钉到桌面，30 秒内完成，之后几乎不再需要打开 App。
- **无广告**：没有任何广告位，也没有任何形式的商业化打扰。
- **纯本地离线**：无账号、无网络、无同步。所有数据仅保存在设备本地。

## 核心功能亮点

- **4 种桌面尺寸**：支持 `2x2` / `3x2` / `2x4` / `3x3` 四种网格尺寸，适配不同桌面布局与信息密度需求。
- **自定义背景图**：可从系统相册（PhotoPicker）选择任意图片作为倒计时背景，并自动叠加遮罩保证前景文字始终清晰可读。
- **6 套内置预设主题**：纯白、经典黑、活力橙、马卡龙粉、莫兰迪绿、系统动态色（随系统动态取色）。
- **左右循环翻页**：当存在多个倒计时时，小组件可左右滑动切换显示，翻页在两端无缝循环，始终可操作。
- **全简体中文**：界面与小组件文案全部为简体中文，开箱即用。
- **低功耗刷新**：不轮询、不常驻；仅在日期翻转与数据变化时刷新剩余天数。

## 技术架构与技术栈

| 层次 | 技术 |
| --- | --- |
| 语言 | [Kotlin](https://kotlinlang.org/) |
| 应用内 UI | [Jetpack Compose](https://developer.android.com/jetpack/compose) + Material 3 |
| 桌面小组件 | [Jetpack Glance](https://developer.android.com/jetpack/compose/glance) (App Widget) |
| 本地持久化 | [Room Database](https://developer.android.com/training/data-storage/room)（含已导出迁移 Schema，支持版本升级校验） |
| 图片选择 | Android PhotoPicker（系统相册选择器，无存储权限） |
| 架构 | MVVM：`data` / `domain` / `ui` / `widget` 四层分包，单向数据流 |
| 构建与瘦身 | Gradle KTS + R8/ProGuard 资源与代码压缩 + `abiFilters` 精简原生库 |

### 项目结构

```
app/src/main/kotlin/com/countdown/widget/
├── data/      # Room 数据库、DAO、迁移、背景图存储
├── domain/    # 倒计时实体、主题定义、仓库接口与校验规则
├── ui/        # Compose 应用界面（列表 / 添加编辑 / 主题选择）
└── widget/    # Glance 桌面小组件（渲染、翻页、广播与状态管理）
```

## 开发与测试质量

- **221 个单元测试 100% Pass**：覆盖 DAO（Robolectric 真实内存 SQLite）、主题解析、翻页状态机、时间计算、输入校验等核心逻辑，全部为本地 JVM 测试，无需模拟器。
- **发布包瘦身优化**：开启 R8 代码压缩 + 资源压缩，原生库仅保留 `arm64-v8a`，Release 包体积压缩至 **~4.6 MB**。
- **版本管理**：已导出 Room Schema 作为测试资产，为后续数据库迁移提供可验证基线。

## 编译与运行说明

环境要求：Android SDK（`compileSdk = 36`）、JDK 17+（项目以 JDK 21 工具链构建，Java 17 字节码）。

```bash
# 构建 Release 包（启用 R8 压缩，输出 app/build/outputs/apk/release/app-release.apk）
./gradlew assembleRelease

# 构建 Debug 包
./gradlew assembleDebug

# 运行全部单元测试
./gradlew testDebugUnitTest

# 清理构建产物
./gradlew clean
```

> **签名说明**：当前 Release 包使用 Debug 签名（便于直接安装体验），**不可作为应用商店分发身份**。正式发布前请自行生成并配置独立 keystore 签名。

## 许可证

本项目基于 [MIT License](LICENSE) 开源发布（Copyright © 2026 myri-wq）。允许任何人免费使用、复制、修改、合并、发布、分发、再许可与销售本软件副本，详情请参阅根目录 [LICENSE](LICENSE) 文件。

---

**隐私承诺**：App 不申请网络权限、不收集任何用户数据、不包含任何第三方统计 SDK——所有倒计时数据仅保存在您的设备本地。
