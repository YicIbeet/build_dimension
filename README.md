# 建筑维度（build_dimension）

同一模组支持多个 Minecraft 版本，**一个版本一条长期分支**：

| 游戏版本 | 加载器 | 分支 | 状态 |
|---|---|---|---|
| 1.21.1 | NeoForge 21.1.x | [`main`](https://github.com/YicIbeet/build_dimension/tree/main) | ✅ 正式版 1.0.4 |
| 1.18.2 | Forge 40.3.11 | `1.18.2`（本页） | ✅ 正式版 1.0.4 |

- 下载走 [Releases](https://github.com/YicIbeet/build_dimension/releases)，**一个游戏版本一条 Release**。
- 每条分支的根目录就是该版本的完整工程，各自带自己的 Gradle wrapper 与 JDK 要求。
- 本分支正式版：[`v1.0.4-1.18.2`](https://github.com/YicIbeet/build_dimension/releases/tag/v1.0.4-1.18.2)。

---

**Minecraft 1.18.2 / Forge 40.3.11** 的超平坦建筑画布模组：一个遥控器形状的传送器，蓄力后给你开一个新维度
（同参数、独立方块），地表按区块分成亮/暗两色棋盘。

- 安装说明：[docs_release/安装说明.md](docs_release/安装说明.md)
- 状态：[docs/当前状态.md](docs/当前状态.md)
- 下一版计划：[1.0.4-计划](docs/1.0.4-计划.md)

## 玩法

1. 创造模式「工具与实用物品」页拿到 **建筑维度传送器**（遥控器贴图）。
2. 在主世界右键**按住 1.6 s** 松手 → 新建 `build_dimension:<6 位 id>`（如 `build_dimension:k3f9a2`）并传送过去。
3. 在建筑维度里，用**未绑定**的传送器蓄力 → 绑定当前维度；用**已绑定**的传送器 → 传送到绑定维度；
   已在该维度时使用则回到主世界重生点（睡过床回床边，没睡过回世界出生点）。
4. 传送器按状态换材质：**未激活**（灰屏）/ **已激活**（青屏）/ **当前维度**（绿屏）；tooltip 第一行是状态、第二行是维度 id（如 `ID：k3f9a2`）；附魔光效只在「当前维度」出现。每个维度创建时分配 6 位 id（小写字母+数字），维度键就是 `build_dimension:<id>`。传送与绑定的隐藏式字幕是「传送器：传送 / 传送器：绑定」。

## 命令（1.0.4）

`/builddim new`、`/builddim list`、`/builddim goto <id>`；`goto` 不带 id 等同 `list`。
`/builddim goto <id>` 的 `<id>` 支持 Tab 补全当前已有的建筑维度 id。
根命令需要命令权限 2：单人世界 = 作弊打开，专用服 = OP 2 级及以上；控制台可用 `list`，`new` / `goto` 需要玩家。
作弊关闭时命令不可用。

## 获得与改造传送器

| 入口 | 配方 / 操作 | 结果 |
|---|---|---|
| 工作台 | `铁锭 铁锭 铁锭` / `铁锭 红石粉 铁锭` / `红砖块 下界石英 红砖块` | 1 个传送器（未激活） |
| 锻造台 | 基础槽 = 传送器，附加槽 = 已绑定传送器 | 基础传送器变成附加槽的 id |
| 锻造台 | 基础槽 = 已绑定传送器，附加槽留空 | 变成未激活 |
| 砂轮 | 放一个已绑定传送器 | 变成未激活 |

> 1.18.2 的锻造台只有**基础槽 + 附加槽**两槽，没有 1.21 的独立模板槽。复制 id 时附加槽当模板，
> 原版会扣掉它；取走结果时模组自动补回一件同 id 传送器（净效果 = 附加槽不消耗）。
> 砂轮只接受「一个槽有东西、另一个槽空」；两个槽都放东西时不产出，避免第二件被吃。

## 维度长什么样

| 层 | 方块 |
|---|---|
| y = -16 | 基岩 |
| y = -15 .. -1 | 平滑石头 |
| y = 0 | 亮块：平滑砂岩 / 暗块：平滑红砂岩 |
| y ≥ 1 | 空气（可建到 y=271） |

群系按**区块**分：`(chunkX + chunkZ)` 为偶数 = 亮块，(0,0) 是亮块，四邻必为暗块 —— 整张图是国际象棋棋盘。
固定白天 6000、无怪、无结构/矿物；两个群系都不降水，所以维度里不会下雨下雪。
天光与雾色恒为**晴天中午**：主世界下雨/打雷时这里也不会变暗、不会播雨声（mixin 拦天气循环 + 天气等级 getter）。
床和重生锚都能用（`bed_works` / `respawn_anchor_works` = true），可以睡床设重生点、给重生锚充能。

## 构建 / 自检

需要 **JDK 17**。

```powershell
# 通用：Gradle wrapper（8.14.2）
./gradlew build

# Windows 辅助脚本（本机钉 JDK 17 路径，复用已解包的 Gradle 8.14.2）
build.cmd build

# 离线自检（66 项；没有 jar 时 jar 项自动跳过）
python -X utf8 tools\test_offline.py
```

Windows 用 `gradlew.bat build`。`build.cmd` 是作者本机的 Windows 辅助脚本（`JAVA_HOME` 写死为
`C:\Program Files\Java\jdk-17.0.4`），换机器时请用 wrapper 或改 `build.cmd` 里的 JDK 路径。

## 版本

`1.0.4` —— 恢复 `/builddim new / list / goto`；单人世界需作弊打开、专用服 OP 2 级及以上；`list` 支持控制台；`goto <id>` 支持 Tab 补全；命令反馈中文化。已实机验收。

`1.0.3` —— **Minecraft 1.18.2 / Forge 40.3.11 移植线首个正式版**：动态建筑维度、棋盘群系、蓄力传送器、
三态材质与附魔光效、工作台 / 锻造台 / 砂轮改造、恒晴天气、床与重生锚；旧存档与新存档格式均实机验证。
发布包由仓库的 `tools/release/make_release.ps1` 生成（不手工 zip），从 Releases 下载。

## 许可证

MIT，见 [LICENSE](LICENSE)。
