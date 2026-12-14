# 建筑维度（build_dimension）

同一模组支持多个 Minecraft 版本，**一个版本一条长期分支**：

| 游戏版本 | 加载器 | 分支 | 状态 |
|---|---|---|---|
| 1.21.1 | NeoForge 21.1.x | `main`（本页） | ✅ 正式版 1.0.4 |
| 1.18.2 | Forge 40.3.11 | [`1.18.2`](https://github.com/YicIbeet/build_dimension/tree/1.18.2) | ✅ 正式版 1.0.4 |

- 下载走 [Releases](https://github.com/YicIbeet/build_dimension/releases)，**一个游戏版本一条 Release**。
- 每条分支的根目录就是该版本的完整工程，各自带自己的 Gradle wrapper 与 JDK 要求。
- 本分支正式版：[`v1.0.4`](https://github.com/YicIbeet/build_dimension/releases/tag/v1.0.4)。

---

**Minecraft 1.21.1 / NeoForge 21.1.x** 的超平坦建筑画布模组：一个遥控器形状的传送器，蓄力后给你开一个新维度
（同参数、独立方块），地表按区块分成亮/暗两色棋盘。

- 需求：[docs/需求文档.md](docs/需求文档.md)
- 计划：[docs/0.1.0-计划.md](docs/0.1.0-计划.md)、[docs/1.0.4-计划.md](docs/1.0.4-计划.md)
- 状态：[docs/当前状态.md](docs/当前状态.md)
- 介绍（对外文案）：[docs/模组介绍.md](docs/模组介绍.md)

## 玩法

1. 创造模式「工具与实用物品」页拿到 **建筑维度传送器**（遥控器贴图）。
2. 在主世界右键**按住 1.6 s** 松手 → 新建 `build_dimension:<6 位 id>`（如 `build_dimension:k3f9a2`）并传送过去。
3. 在建筑维度里，用**未绑定**的传送器蓄力 → 绑定当前维度；用**已绑定**的传送器 → 回到绑定维度；
   已在该维度时使用则回到主世界重生点（睡过床回床边，没睡过回世界出生点）。
4. 传送器按状态换材质：**未激活**（灰屏）/ **已激活**（青屏）/ **当前维度**（绿屏）；tooltip 第一行是状态、第二行是维度 id（如 `ID：k3f9a2`）；附魔光效只在「当前维度」出现。每个维度创建时分配 6 位 id（小写字母+数字），维度键就是 `build_dimension:<id>`。传送与绑定的隐藏式字幕是「传送器：传送 / 传送器：绑定」。

## 命令（1.0.4）

`/builddim new`、`/builddim list`、`/builddim goto <id>`；`goto` 不带 id 等同 `list`。
`/builddim goto <id>` 的 `<id>` 支持 Tab 补全当前已有的建筑维度 id（本线也包含旧 `build_N`）。
根命令需要命令权限 2：单人世界 = 作弊打开，专用服 = OP 2 级及以上；控制台可用 `list`，`new` / `goto` 需要玩家。
作弊关闭时命令不可用。本线 `list` 也包含旧存档的 `build_N` 维度。

## 获得与改造传送器

| 入口 | 配方 / 操作 | 结果 |
|---|---|---|
| 工作台 | `铁锭 铁锭 铁锭` / `铁锭 红石粉 铁锭` / `红砖块 下界石英 红砖块` | 1 个传送器（未激活） |
| 锻造台 | 模板槽 = 已绑定传送器（**模板不消耗**），基础槽 = 传送器 | 基础传送器变成模板的 id |
| 锻造台 | 模板槽留空，基础槽 = 已绑定传送器 | 变成未激活 |
| 砂轮 | 放一个已绑定传送器 | 变成未激活 |

> 锻造台的「复制 id」与「去绑定」用「模板槽是否为空」区分；附魔台槽（addition）可以空着。原版锻造台会扣掉模板，本模组在取走结果时自动补回一个同 id 传送器（净效果 = 模板不消耗）。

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

```powershell
# 离线编译（需要 libs/ 里的 joined jar 与 mc 依赖；libs/ 不入库）
build.cmd build --offline

# 离线自检（56 项；没有 jar 时 jar 项自动跳过）
python -X utf8 tools\test_offline.py
```

> `材质/` 是贴图源图，只留在工程里；构建和发布包都不包含它（发布 `include` 只有 jar + 安装说明）。

> `build.cmd` 优先用 `JAVA_HOME`（必须是 JDK 21）；没设或版本不对时回退到 `%USERPROFILE%\.jdks\temurin-21`。若 Gradle wrapper 因用户目录写权限报
> `gradle-8.14.2-bin.zip.lck` 拒绝访问，用本机已解压的发行版并指定工作区内的
> `GRADLE_USER_HOME` 即可（见工作区台账的环境说明）。

## 版本

`1.0.4`（2026-12-14 实机通过并出正式版）—— 新增 `/builddim new / list / goto`；单人世界需作弊打开、专用服 OP 2 级及以上；`list` 支持控制台；`goto <id>` 支持 Tab 补全已有维度 id；命令反馈中文化。包 `dist/build_dimension-1.0.4.zip`，归档 `正式版模组/build_dimension-1.0.4/`。

`1.0.3` —— 1.0.1 的清理版，**无行为变化**：删掉未用的 `idOf`、`ModWorldgen` 两个字段、`release.json` 的 `exclude`、失效的 `.gitattributes`；把「人在绑定维度」的三份判断收敛成 `BuildDimensions.isInBoundDimension`；简化生成器地表选择、去掉永远走不到的非棋盘 fallback（`bright_biome` 字段保留给旧存档）；修正「紫草方块 / build_1 / 同维度无效果 / purple grass」等旧文案。`材质/` 源图只留工程，不进 jar/zip。已实机通过（2026-11-04）并出正式版：`dist/build_dimension-1.0.3.zip`，归档 `正式版模组/build_dimension-1.0.3/`。
`1.0.1` —— 锁定「恒晴中午」：主世界下雨/打雷时天光与雾色保持晴天中午（不压暗、不播雨声），床与重生锚可用；已实机通过。`1.0.0` 是首个正式版：动态建筑维度 + 棋盘群系 + 蓄力传送器 + 四态传送逻辑 + 三态材质/光效 + 6 位 id + 工作台/锻造/砂轮改造（`dist/build_dimension-1.0.0.zip`）。
