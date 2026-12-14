#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""build_dimension 1.18.2 离线自检（不开游戏）。

覆盖：版本三处一致、mods.toml / pack.mcmeta、维度类型、两个群系、语言与音效、
天气 mixin、传送器物品、配方/进度、jar 内容、命令（作弊/权限门）。

用法：
    python -X utf8 tools/test_offline.py
退出码：0 = 全绿；1 = 有 FAIL。
"""
from __future__ import annotations

import json
import os
import re
import struct
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "src/main/java/org/ibeet/builddimension"
RES = ROOT / "src/main/resources"
ASSETS = RES / "assets/build_dimension"
DATA = RES / "data/build_dimension"
BUILD_LIBS = ROOT / "build/libs"

PASSED = 0
FAILED = 0


def check(name: str, ok: bool, detail: str = "") -> None:
    global PASSED, FAILED
    if ok:
        PASSED += 1
    else:
        FAILED += 1
    print(f"[{'PASS' if ok else 'FAIL'}] {name}" + (f"  {detail}" if detail else ""))


def read(path: Path) -> str:
    return path.read_text(encoding="utf-8")


def load(path: Path):
    return json.loads(read(path))


def props() -> dict[str, str]:
    result: dict[str, str] = {}
    for line in read(ROOT / "gradle.properties").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        result[key.strip()] = value.strip()
    return result


def png_size(path: Path) -> tuple[int, int] | None:
    with path.open("rb") as handle:
        head = handle.read(24)
    if head[:8] != b"\x89PNG\r\n\x1a\n":
        return None
    return struct.unpack(">II", head[16:24])


def main() -> int:
    p = props()

    # ---------------------------------------------------------------- 版本 / 身份
    check("1  mod_id = build_dimension", p.get("mod_id") == "build_dimension", p.get("mod_id", ""))
    check("2  minecraft_version = 1.18.2", p.get("minecraft_version") == "1.18.2", p.get("minecraft_version", ""))
    check("3  forge_version = 40.3.11", p.get("forge_version") == "40.3.11", p.get("forge_version", ""))

    version = p.get("mod_version", "")
    metadata = read(JAVA / "BuildMetadata.java")
    check("4  gradle.properties 与 BuildMetadata 版本一致",
          f'MOD_VERSION = "{version}"' in metadata, f"{version} / {metadata[:80]}")
    check("5  mod_group_id 与 Java 包路径一致",
          p.get("mod_group_id") == "org.ibeet.builddimension"
          and (JAVA / "BuildDimension.java").is_file(), p.get("mod_group_id", ""))

    release_path = ROOT / "release.json"
    pipeline = ROOT / "tools/release/make_release.ps1"
    if release_path.is_file():
        release = load(release_path)
        check("6  release.json 版本与 gradle.properties 一致",
              release.get("version") == version, f"{release.get('version')} / {version}")
    elif pipeline.is_file():
        # 流水线一旦建立，release.json 就不能再缺；否则 #6 会静默放行
        check("6  release.json 必须存在（发布流水线已建立）", False, "缺 release.json")
    else:
        check("6  release.json（流水线尚未建立，暂不校验）", True)

    # ---------------------------------------------------------------- 元数据 / 资源包
    toml = read(RES / "META-INF/mods.toml")
    check("7  mods.toml 使用占位符（不写死版本）",
          all(token in toml for token in ("${mod_id}", "${mod_version}", "${loader_version_range}")))
    check("8  mods.toml 声明 forge + minecraft 依赖",
          'modId="forge"' in toml and 'modId="minecraft"' in toml
          and "${forge_version_range}" in toml and "${minecraft_version_range}" in toml)
    check("9  mod_description 包含恒晴 / 无怪",
          "always-clear" in p.get("mod_description", "") and "no mobs" in p.get("mod_description", ""),
          p.get("mod_description", "")[:80])

    pack = load(RES / "pack.mcmeta")["pack"]
    check("10 pack.mcmeta：数据包 9 / 资源包 8",
          pack.get("pack_format") == 9
          and pack.get("forge:resource_pack_format") == 8
          and pack.get("forge:data_pack_format") == 9,
          str(pack))

    # ---------------------------------------------------------------- 维度类型
    dim = load(DATA / "dimension_type/build.json")
    generator_src = read(JAVA / "worldgen/BuildChunkGenerator.java")
    check("11 维度 height = 288 且与生成器常量一致",
          dim.get("height") == 288 and f"HEIGHT = {dim.get('height')}" in generator_src,
          str(dim.get("height")))
    check("12 维度 min_y = -16 且与生成器常量一致",
          dim.get("min_y") == -16 and f"MIN_Y = {dim.get('min_y')}" in generator_src,
          str(dim.get("min_y")))
    check("13 logical_height = height", dim.get("logical_height") == dim.get("height"))
    check("14 可建范围 -16..271 包含 256",
          dim.get("min_y", 0) + dim.get("height", 0) - 1 >= 256)
    check("15 fixed_time = 6000（固定中午）", dim.get("fixed_time") == 6000)
    check("16 has_skylight = true / has_ceiling = false",
          dim.get("has_skylight") is True and dim.get("has_ceiling") is False)
    check("17 natural = true / ultrawarm = false",
          dim.get("natural") is True and dim.get("ultrawarm") is False)
    check("18 bed_works / respawn_anchor_works = true",
          dim.get("bed_works") is True and dim.get("respawn_anchor_works") is True)
    check("19 has_raids = false / piglin_safe = true",
          dim.get("has_raids") is False and dim.get("piglin_safe") is True)
    check("20 effects = minecraft:overworld", dim.get("effects") == "minecraft:overworld")

    # ---------------------------------------------------------------- 群系
    bright = load(DATA / "worldgen/biome/bright.json")
    dark = load(DATA / "worldgen/biome/dark.json")
    for name, biome in (("bright", bright), ("dark", dark)):
        # 两个群系共用同一组检查项；后缀 b/d 让 66 项编号唯一，P7 追条目时不会撞号
        tag = name[0]
        check(f"21{tag} {name} precipitation = none", biome.get("precipitation") == "none", str(biome.get("precipitation")))
        check(f"22{tag} {name} category = none", biome.get("category") == "none", str(biome.get("category")))
        features = biome.get("features", [])
        check(f"23{tag} {name} features 是 11 个数组",
              isinstance(features, list) and len(features) == 11
              and all(isinstance(item, list) for item in features), str(len(features)))
        spawners = biome.get("spawners", {})
        check(f"24{tag} {name} 所有 spawner 类别为空",
              isinstance(spawners, dict) and len(spawners) >= 8
              and all(value == [] for value in spawners.values()), str(len(spawners)))
        effects = biome.get("effects", {})
        check(f"25{tag} {name} 雾色 / 天色是主世界晴天值",
              effects.get("fog_color") == 12638463 and effects.get("sky_color") == 7907327, str(effects))
    check("26 bright/dark 温度 / 湿度 = 0.8 / 0.4",
          bright.get("temperature") == 0.8 and bright.get("downfall") == 0.4
          and dark.get("temperature") == 0.8 and dark.get("downfall") == 0.4)
    check("27 dark 草色 = 10170623", dark.get("effects", {}).get("grass_color") == 10170623)
    check("28 两个群系 carvers = {} 且 spawn_costs = {}",
          bright.get("carvers") == {} and dark.get("carvers") == {}
          and bright.get("spawn_costs") == {} and dark.get("spawn_costs") == {})

    # ---------------------------------------------------------------- 语言 / 音效 / 贴图
    en = load(ASSETS / "lang/en_us.json")
    zh = load(ASSETS / "lang/zh_cn.json")
    check("29 en_us / zh_cn 键集合一致", set(en) == set(zh), f"{len(en)} / {len(zh)}")

    java_text = "\n".join(path.read_text(encoding="utf-8", errors="replace")
                          for path in JAVA.rglob("*.java"))
    used_keys = set(re.findall(r'new TranslatableComponent\("([^"]+)"', java_text))
    used_keys.update(re.findall(r'subtitles\.build_dimension\.[a-z_]+', java_text))
    sounds = load(ASSETS / "sounds.json")
    used_keys.update(re.findall(r'"subtitle"\s*:\s*"([^"]+)"', json.dumps(sounds)))
    missing_keys = sorted(key for key in used_keys if key not in en or key not in zh)
    check("30 代码 / sounds.json 里的翻译键都在两个 lang 文件里",
          not missing_keys, ", ".join(missing_keys[:5]))

    check("31 传送音效使用 1.18.2 的 mob/endermen/portal + portal2",
          [entry.get("name") for entry in sounds.get("teleporter_teleport", {}).get("sounds", [])]
          == ["minecraft:mob/endermen/portal", "minecraft:mob/endermen/portal2"])
    check("32 绑定音效使用 1.18.2 的 random/orb",
          [entry.get("name") for entry in sounds.get("teleporter_bind", {}).get("sounds", [])]
          == ["minecraft:random/orb"])

    asset_index = Path(os.environ.get(
        "MC_ASSETS_INDEX", r"E:\AppGM\MC\MineCraft\.minecraft\assets\indexes\1.18.json"))
    if asset_index.is_file():
        objects = load(asset_index).get("objects", {})
        required = {
            "minecraft/sounds/mob/endermen/portal.ogg",
            "minecraft/sounds/mob/endermen/portal2.ogg",
            "minecraft/sounds/random/orb.ogg",
        }
        check("33 三条原版音效文件在 1.18.2 assets index 里", required <= set(objects),
              ", ".join(sorted(required - set(objects))))
    else:
        check("33 三条原版音效文件（外部 assets 不可用，跳过；可设 MC_ASSETS_INDEX）", True)

    for name, size in (("build_teleporter", (16, 16)),
                       ("build_teleporter_inactive", (16, 16)),
                       ("build_teleporter_current", (16, 16))):
        actual = png_size(ASSETS / f"textures/item/{name}.png")
        check(f"34 {name}.png 是 {size[0]}x{size[1]}", actual == size, str(actual))
    models = {name: load(ASSETS / f"models/item/{name}.json")
              for name in ("build_teleporter", "build_teleporter_bound", "build_teleporter_current")}
    check("35 三个物品模型 parent = item/generated",
          all(model.get("parent") in ("item/generated", "minecraft:item/generated")
              for model in models.values()))
    overrides = models["build_teleporter"].get("overrides", [])
    thresholds = [entry.get("predicate", {}).get("build_dimension:state") for entry in overrides]
    check("36 三态模型 override 阈值包含 0.5 / 1.0", 0.5 in thresholds and 1.0 in thresholds, str(thresholds))

    # ---------------------------------------------------------------- 天气 mixin
    mixin_path = RES / "build_dimension.mixins.json"
    check("37 build_dimension.mixins.json 存在且合法", mixin_path.is_file())
    mixin = load(mixin_path)
    check("38 mixin 配置包名 / Java 17 / 两个 mixin",
          mixin.get("package") == "org.ibeet.builddimension.mixin"
          and mixin.get("compatibilityLevel") == "JAVA_17"
          and set(mixin.get("mixins", [])) == {"LevelWeatherMixin", "ServerLevelWeatherMixin"}, str(mixin))
    check("39 不使用 refmap（SRG 回退用 remap=false）", "refmap" not in mixin)
    level_mixin = read(JAVA / "mixin/LevelWeatherMixin.java")
    server_mixin = read(JAVA / "mixin/ServerLevelWeatherMixin.java")
    check("40 LevelWeatherMixin 覆盖雨/雷 getter",
          all(token in level_mixin for token in
              ("getRainLevel", "m_46722_", "getThunderLevel", "m_46661_", "remap = false", "require = 0")))
    check("41 ServerLevelWeatherMixin 覆盖 advanceWeatherCycle",
          all(token in server_mixin for token in
              ("advanceWeatherCycle", "m_184096_", "remap = false", "require = 0")))
    build_gradle = read(ROOT / "build.gradle")
    check("42 jar manifest 声明 MixinConfigs",
          "MixinConfigs" in build_gradle and "build_dimension.mixins.json" in build_gradle)

    # ---------------------------------------------------------------- 命令（作弊/权限门）
    command_dir = JAVA / "command"
    command_path = command_dir / "BuildDimensionCommand.java"
    command_src = read(command_path) if command_path.is_file() else ""
    check("43 恢复 BuildDimensionCommand（new / list / goto + goto id 的 Tab 补全）",
          command_path.is_file()
          and all(token in command_src for token in (
              'literal("builddim")', 'literal("new")', 'literal("list")', 'literal("goto")',
              ".suggests(", "buildDimensions")))
    check("44 /builddim 根命令有 hasPermission(2) 权限门",
          ".requires(" in command_src and "hasPermission(2)" in command_src)
    main_java = read(JAVA / "BuildDimension.java")
    check("45 主类注册 RegisterCommandsEvent",
          "RegisterCommandsEvent" in main_java and "onRegisterCommands" in main_java)

    # ---------------------------------------------------------------- 物品 / 配方
    item = read(JAVA / "item/BuildTeleporterItem.java")
    check("46 传送器单件不可堆叠", "stacksTo(1)" in read(JAVA / "registry/ModItems.java"))
    check("47 蓄力 32 tick + 拉弓动画",
          "CHARGE_TICKS = 32" in item and "UseAnim.BOW" in item)
    check("48 传送器三态 / 光效 / 创造栏 / 模板补回钩子",
          all(token in item for token in ("isFoil", "fillItemCategory", "onCraftedBy", "CreativeModeTab.TAB_TOOLS")))

    recipe = load(DATA / "recipes/build_teleporter.json")
    check("49 工作台配方是 shaped 且结果为传送器",
          recipe.get("type") == "minecraft:crafting_shaped"
          and recipe.get("pattern") == ["III", "IRI", "BQB"]
          and recipe.get("result", {}).get("item") == "build_dimension:build_teleporter"
          and recipe.get("result", {}).get("count") == 1, str(recipe.get("pattern")))
    check("50 锻造台复制 / 去绑定配方类型正确",
          load(DATA / "recipes/teleporter_binding_copy.json").get("type")
          == "build_dimension:teleporter_binding_copy"
          and load(DATA / "recipes/teleporter_unbind.json").get("type")
          == "build_dimension:teleporter_unbind")
    advancement = load(DATA / "advancements/recipes/build_teleporter.json")
    check("51 进度奖励解锁工作台配方",
          advancement.get("rewards", {}).get("recipes") == ["build_dimension:build_teleporter"])
    smithing = read(JAVA / "recipe/TeleporterSmithingRecipe.java")
    check("52 锻造配方继承 UpgradeRecipe（1.18.2 硬转）",
          "extends UpgradeRecipe" in smithing and "RecipeType.SMITHING" in smithing)
    check("53 配方的两个 serializer 都注册",
          "TELEPORTER_BINDING_COPY" in read(JAVA / "registry/ModRecipes.java")
          and "TELEPORTER_UNBIND" in read(JAVA / "registry/ModRecipes.java"))

    # ---------------------------------------------------------------- jar（已构建时）
    jar_path = BUILD_LIBS / f"build_dimension-{version}.jar"
    if jar_path.is_file():
        with zipfile.ZipFile(jar_path) as jar:
            names = set(jar.namelist())
            manifest = jar.read("META-INF/MANIFEST.MF").decode("utf-8", errors="replace")
            jar_pack = json.loads(jar.read("pack.mcmeta").decode("utf-8"))["pack"]
            check("54 jar 含 mixin 配置与两个 mixin 类",
                  "build_dimension.mixins.json" in names
                  and "org/ibeet/builddimension/mixin/LevelWeatherMixin.class" in names
                  and "org/ibeet/builddimension/mixin/ServerLevelWeatherMixin.class" in names)
            check("55 jar manifest 含 MixinConfigs",
                  "MixinConfigs: build_dimension.mixins.json" in manifest.replace("\r", ""))
            check("56 jar 含 BuildDimensionCommand 类",
                  "org/ibeet/builddimension/command/BuildDimensionCommand.class" in names)
            check("57 jar 的 pack.mcmeta 是数据包 9 / 资源包 8",
                  jar_pack.get("pack_format") == 9
                  and jar_pack.get("forge:resource_pack_format") == 8)
            check("58 jar 含传送器物品 / 配方 / 群系 / 维度类型",
                  all(any(name.endswith(suffix) for name in names) for suffix in (
                      "item/BuildTeleporterItem.class",
                      "recipe/TeleporterSmithingRecipe.class",
                      "worldgen/biome/bright.json",
                      "dimension_type/build.json")))
            check("59 jar 没有把源码或测试文件打进去",
                  not any(name.endswith((".java", "test_offline.py")) for name in names))
    else:
        for idx in range(54, 60):
            check(f"{idx} jar 检查（尚未构建，跳过）", True)

    print()
    print(f"结果：{PASSED} PASS / {FAILED} FAIL（共 {PASSED + FAILED} 项）")
    return 1 if FAILED else 0


if __name__ == "__main__":
    sys.exit(main())
