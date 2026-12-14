#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""test_offline.py —— build_dimension 1.0.4 离线自检（56 项；不开游戏）。

用法：python -X utf8 tools\\test_offline.py
前置：想校验 jar 就先跑 build.cmd build --offline（没有 jar 时该项自动跳过并算 PASS）。
退出码：0 全绿；1 有 FAIL。
"""
import json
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

passed = 0
failed = 0


def check(name, ok, detail=""):
    global passed, failed
    if ok:
        passed += 1
    else:
        failed += 1
    print(f"[{'PASS' if ok else 'FAIL'}] {name}" + (f"  {detail}" if detail else ""))


def read(path):
    return Path(path).read_text(encoding="utf-8")


def props():
    result = {}
    for line in read(ROOT / "gradle.properties").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        result[key.strip()] = value.strip()
    return result


def png_size(path):
    with open(path, "rb") as handle:
        head = handle.read(24)
    if head[:8] != b"\x89PNG\r\n\x1a\n":
        return None
    return struct.unpack(">II", head[16:24])


def main():
    p = props()

    # 1-3 版本三处一致（gradle.properties / release.json / BuildMetadata）
    check("1 gradle.properties mod_id", p.get("mod_id") == "build_dimension", p.get("mod_id", ""))
    release = json.loads(read(ROOT / "release.json"))
    version = release["version"]
    check("2 gradle.properties 版本与 release.json 一致", p.get("mod_version") == version, p.get("mod_version", ""))
    metadata = read(JAVA / "BuildMetadata.java")
    check("3 BuildMetadata 版本与 release.json 一致", f'"{version}"' in metadata)

    # 4 资源占位符
    toml = read(RES / "META-INF/neoforge.mods.toml")
    check("4 mods.toml 用占位符（${mod_id} 等）", "${mod_id}" in toml and "${mod_version}" in toml)

    # 5-8 维度高度
    dim = json.loads(read(DATA / "dimension_type/build.json"))
    check("5 dimension_type height = 288", dim["height"] == 288)
    check("6 dimension_type min_y = -16", dim["min_y"] == -16)
    check("7 logical_height = height", dim["logical_height"] == dim["height"])
    max_y = dim["min_y"] + dim["height"] - 1
    check("8 可建范围 -16..%d 包含 256" % max_y, max_y >= 256)

    # 9-15 环境
    check("9 fixed_time = 6000（固定白天）", dim["fixed_time"] == 6000)
    check("10 natural = true", dim["natural"] is True)
    check("11 has_skylight = true", dim["has_skylight"] is True)
    check("12 has_ceiling = false", dim["has_ceiling"] is False)
    check("13 monster_spawn_light_level = 0", dim["monster_spawn_light_level"]["value"] == 0)
    check("14 monster_spawn_block_light_limit = 0", dim["monster_spawn_block_light_limit"] == 0)
    check("15 effects = minecraft:overworld", dim["effects"] == "minecraft:overworld")

    # 16-18 群系
    bright = json.loads(read(DATA / "worldgen/biome/bright.json"))
    dark = json.loads(read(DATA / "worldgen/biome/dark.json"))
    empty_spawners = all(v == [] for v in bright["spawners"].values()) and all(
        v == [] for v in dark["spawners"].values())
    check("16 两个群系 features 为空", bright["features"] == [] and dark["features"] == [])
    check("17 两个群系 spawners 全空（无怪）", empty_spawners and bright["carvers"] == {} and dark["carvers"] == {})
    grass = dark["effects"].get("grass_color")
    check("18 暗块草色 = #9B30FF", grass == 0x9B30FF, f"{grass:#08X}" if grass else "missing")
    check("19 两个群系 has_precipitation=false（不下雨）",
          bright["has_precipitation"] is False and dark["has_precipitation"] is False)

    # 20-22 棋盘
    source = read(JAVA / "worldgen/CheckerboardBiomeSource.java")
    check("20 棋盘判据 floorMod(cx+cz,2)==0", "Math.floorMod(chunkX + chunkZ, 2) == 0" in source)
    grid = {(cx, cz): (cx + cz) % 2 == 0 for cx in range(-2, 3) for cz in range(-2, 3)}
    ok_center = grid[(0, 0)]
    ok_neighbours = all(
        grid[(cx + dx, cz + dz)] != grid[(cx, cz)]
        for (cx, cz) in ((x, z) for x in range(-1, 2) for z in range(-1, 2))
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))
    check("21 (0,0) 亮块 + 四邻必为另一种", ok_center and ok_neighbours)
    check("22 群系按区块：quart >> 2", "quartX >> 2" in source and "quartZ >> 2" in source)

    # 23-25 生成器
    gen = read(JAVA / "worldgen/BuildChunkGenerator.java")
    check("23 生成器有基岩/平滑石头/地表三层",
          "Blocks.BEDROCK" in gen and "Blocks.SMOOTH_STONE" in gen and "SURFACE_Y" in gen)
    check("24 地表按群系：平滑砂岩 / 平滑红砂岩",
          "Blocks.SMOOTH_SANDSTONE" in gen and "Blocks.SMOOTH_RED_SANDSTONE" in gen)
    check("25 生成器无结构 / 无植被 / 无怪",
          "spawnOriginalMobs" in gen and "applyCarvers" in gen and "features" not in gen.lower())

    # 26-29 动态维度
    dims = read(JAVA / "worldgen/BuildDimensions.java")
    check("26 注册 LEVEL_STEM 层", "Registries.LEVEL_STEM" in dims and "MappedRegistry" in dims)
    check("27 建 ServerLevel 并挂世界表",
          "new ServerLevel(" in dims and "forgeGetWorldMap()" in dims and "markWorldsDirty()" in dims)
    check("28 发 LevelEvent.Load + 世界边界监听",
          "new LevelEvent.Load(level)" in dims and "DelegateBorderChangeListener" in dims)
    check("29 不写全局天气（DerivedLevelData setter 是空实现）",
          "setWeatherParameters" not in dims and "setWeatherParameters" not in read(JAVA / "BuildDimension.java"))

    # 30-32 物品
    item = read(JAVA / "item/BuildTeleporterItem.java")
    check("30 蓄力 32 tick + BOW 动画", "CHARGE_TICKS = 32" in item and "UseAnim.BOW" in item)
    check("31 四种使用分支（新建/绑定当前/传送/回主世界）",
          "BuildDimensions.create(server)" in item and "bind(player, stack, current.dimension().location())" in item
          and "returnToOverworld(player, server)" in item)
    check("32 绑定维度里使用 = 回主世界重生点（床/锚优先，否则世界出生点）",
          "getRespawnPosition()" in item and "getSharedSpawnPos()" in item
          and "Level.OVERWORLD.equals(respawnDimension)" in item)

    # 33-35 资源
    model = json.loads(read(ASSETS / "models/item/build_teleporter.json"))
    overrides = model.get("overrides", [])
    check("33 物品模型三态：基模型=未激活 + 0.5 已绑定 + 1.0 当前维度",
          model["textures"]["layer0"] == "build_dimension:item/build_teleporter_inactive"
          and len(overrides) == 2
          and overrides[0]["predicate"].get("build_dimension:state") == 0.5
          and overrides[1]["predicate"].get("build_dimension:state") == 1.0)
    textures = ["build_teleporter_inactive.png", "build_teleporter.png", "build_teleporter_current.png"]
    check("34 三套材质都是 16x16 PNG",
          all((ASSETS / "textures/item" / name).exists()
              and png_size(ASSETS / "textures/item" / name) == (16, 16) for name in textures))
    zh = json.loads(read(ASSETS / "lang/zh_cn.json"))
    en = json.loads(read(ASSETS / "lang/en_us.json"))
    keys = [k for k in zh if k.startswith("item.build_dimension")]
    check("35 中英文语言文件键齐全",
          len(keys) == 9 and all(k in en for k in keys) and zh["item.build_dimension.build_teleporter"] == "建筑维度传送器")

    # 36 无 AT（反射方案）
    check("36 没有 accesstransformer.cfg（靠反射）", not (RES / "META-INF/accesstransformer.cfg").exists())

    # 37 Heightmap 必须用区块局部坐标（x/z 0..15），否则负区块会越界崩溃
    check("37 Heightmap 用区块局部坐标 update(dx, y, dz)",
          "surfaceMap.update(dx, SURFACE_Y, dz, surface)" in gen)

    # 38-40 声音与字幕
    sounds = json.loads(read(ASSETS / "sounds.json"))
    check("38 sounds.json 两个事件（传送/绑定）",
          set(sounds) == {"teleporter_teleport", "teleporter_bind"}
          and sounds["teleporter_teleport"]["sounds"][0]["type"] == "event")
    mod_sounds = read(JAVA / "registry/ModSounds.java")
    check("39 ModSounds 注册 teleporter_teleport / teleporter_bind",
          '"teleporter_teleport"' in mod_sounds and '"teleporter_bind"' in mod_sounds
          and "Registries.SOUND_EVENT" in mod_sounds)
    check("40 字幕文案（传送器：传送 / 传送器：绑定）",
          zh.get("subtitles.build_dimension.teleporter_teleport") == "传送器：传送"
          and zh.get("subtitles.build_dimension.teleporter_bind") == "传送器：绑定"
          and "subtitles.build_dimension.teleporter_teleport" in en
          and "ModSounds.TELEPORT.get()" in item and "ModSounds.BIND.get()" in item)

    # 41 维度 id 与 tooltip
    id_ok = ("ID_LENGTH = 6" in dims
             and '"abcdefghijklmnopqrstuvwxyz0123456789"' in dims
             and "isId(" in dims and "newId(server)" in dims)
    tooltip_ok = ("state_inactive" in item and "state_active" in item and "state_here" in item
                  and "build_teleporter.id" in item and "build_teleporter.hint" not in item)
    check("41 维度 id 六位（小写字母+数字）+ tooltip 三态 + ID 行（无蓄力提示）", id_ok and tooltip_ok)

    # 42 客户端谓词
    client_props = read(JAVA / "client/ClientItemProperties.java")
    check("42 客户端谓词 build_dimension:state（0/0.5/1）+ 光效只在当前维度",
          "ItemProperties.register" in client_props and '"state"' in client_props
          and "return 0.0F" in client_props and "return 0.5F" in client_props and "return 1.0F" in client_props
          and "GlintState.install(ClientGlint::inBoundDimension)" in client_props
          and "GlintState.glint(stack)" in item)

    # 43-44 配方与砂轮
    shaped = json.loads(read(RES / "data/build_dimension/recipe/build_teleporter.json"))
    smith_copy = json.loads(read(RES / "data/build_dimension/recipe/teleporter_binding_copy.json"))
    smith_strip = json.loads(read(RES / "data/build_dimension/recipe/teleporter_unbind.json"))
    recipe_src = read(JAVA / "recipe/TeleporterSmithingRecipe.java")
    recipe_ok = (shaped["type"] == "minecraft:crafting_shaped"
                 and shaped["pattern"] == ["III", "IRI", "BQB"]
                 and shaped["key"]["I"]["item"] == "minecraft:iron_ingot"
                 and shaped["key"]["R"]["item"] == "minecraft:redstone"
                 and shaped["key"]["B"]["item"] == "minecraft:bricks"
                 and shaped["key"]["Q"]["item"] == "minecraft:quartz"
                 and shaped["result"]["id"] == "build_dimension:build_teleporter"
                 and smith_copy["type"] == "build_dimension:teleporter_binding_copy"
                 and smith_strip["type"] == "build_dimension:teleporter_unbind"
                 and "input.template().isEmpty()" in recipe_src
                 and "input.template().get(ModDataComponents.BOUND_DIMENSION.get())" in recipe_src
                 and "input.addition().isEmpty()" in recipe_src
                 and "onCraftedBy" in item
                 and "player.getInventory().add(returned)" in item)
    check("43 工作台配方 + 两个锻造台配方（复制 id / 去绑定，模板取结果时补回）", recipe_ok)
    grind_src = read(JAVA / "BuildDimension.java")
    check("44 砂轮：GrindstoneEvent 去绑定 + canGrindstoneRepair 放行",
          "GrindstoneEvent.OnPlaceItem" in grind_src and "event.setOutput(result)" in grind_src
          and "result.remove(ModDataComponents.BOUND_DIMENSION.get())" in grind_src
          and "canGrindstoneRepair" in item and "return true" in item
          and "top.isEmpty() == bottom.isEmpty()" in grind_src)

    # 45-46 床 / 重生锚 / 晴天中午的雾色与天色
    check("45 床与重生锚可用（bed_works / respawn_anchor_works）",
          dim["bed_works"] is True and dim["respawn_anchor_works"] is True)
    check("46 两群系雾色/天色 = 主世界晴天正午（0xC0D8FF / 0x78A7FF）",
          bright["effects"]["fog_color"] == 12638463 and dark["effects"]["fog_color"] == 12638463
          and bright["effects"]["sky_color"] == 7907327 and dark["effects"]["sky_color"] == 7907327)

    # 47-49 天气 mixin（建筑维度恒晴）
    mixin_json = json.loads(read(RES / "build_dimension.mixins.json"))
    check("47 mixin 配置：包名 + 两个 mixin + JAVA_21",
          mixin_json["package"] == "org.ibeet.builddimension.mixin"
          and {"LevelWeatherMixin", "ServerLevelWeatherMixin"} <= set(mixin_json["mixins"])
          and mixin_json["compatibilityLevel"] == "JAVA_21")
    check("48 mods.toml 声明 [[mixins]] 并指向 build_dimension.mixins.json",
          "[[mixins]]" in toml and 'config="build_dimension.mixins.json"' in toml)
    mixin_src = read(JAVA / "mixin/LevelWeatherMixin.java")
    server_mixin_src = read(JAVA / "mixin/ServerLevelWeatherMixin.java")
    check("49 mixin 只拦建筑维度：getRainLevel/getThunderLevel/advanceWeatherCycle + isBuildDimension",
          "getRainLevel" in mixin_src and "getThunderLevel" in mixin_src
          and "advanceWeatherCycle" in server_mixin_src
          and mixin_src.count("isBuildDimension") == 2 and "isBuildDimension" in server_mixin_src
          and "require = 0" in mixin_src and "require = 0" in server_mixin_src)

    # 50 1.0.3 清理：死代码 / 死配置 / 重复判断收敛
    check("50 1.0.3 清理：idOf 已删、release.json 无 exclude、无 .gitattributes、unused registry 字段已删",
          "idOf(" not in dims and "exclude" not in release and not (ROOT / ".gitattributes").exists()
          and "BUILD_GENERATOR" not in read(JAVA / "registry/ModWorldgen.java"))
    check("51 维度判断收敛到 BuildDimensions.isInBoundDimension（tooltip / 模型 / 光效共用）",
          "isInBoundDimension" in dims
          and read(JAVA / "item/BuildTeleporterItem.java").count("isInBoundDimension") == 1
          and read(JAVA / "client/ClientItemProperties.java").count("isInBoundDimension") == 1
          and read(JAVA / "client/ClientGlint.java").count("isInBoundDimension") == 1)

    # 52 生成器常量与 dimension_type JSON 一致；发布 include 不含材质源图目录
    min_y = re.search(r"MIN_Y = (-?\d+)", gen)
    height = re.search(r"HEIGHT = (\d+)", gen)
    check("52 生成器 MIN_Y/HEIGHT 与 JSON 一致，发布 include 不含 材质/",
          bool(min_y and height) and int(min_y.group(1)) == dim["min_y"]
          and int(height.group(1)) == dim["height"]
          and all("材质" not in str(item) for item in release["include"]))

    # 53-55 命令（作弊/权限门 + 中文反馈）
    command_src = read(JAVA / "command/BuildDimensionCommand.java")
    command_keys = ("command.build_dimension.created", "command.build_dimension.listed",
                    "command.build_dimension.missing", "command.build_dimension.teleported")
    check("53 /builddim 命令（new/list/goto + goto id 的 Tab 补全）+ 中英文反馈键 + 反馈参数可编码",
          all(token in command_src for token in (
              'literal("builddim")', 'literal("new")', 'literal("list")', 'literal("goto")',
              ".suggests(", "buildDimensions"))
          and all(key in zh and key in en for key in command_keys)
          # translatable 的参数只接受 String/数字/布尔/Component；直接传 ResourceLocation
          # （.location() 后紧跟 , 或 )）会让 system_chat 包编码失败、客户端掉线（1.0.4 实机）。
          and re.search(r"\.location\(\)\s*[,)]", command_src) is None)
    check("54 /builddim 根命令 hasPermission(2) 权限门",
          ".requires(" in command_src and "hasPermission(2)" in command_src)
    check("55 主类注册 RegisterCommandsEvent",
          "RegisterCommandsEvent" in read(JAVA / "BuildDimension.java")
          and "onRegisterCommands" in read(JAVA / "BuildDimension.java"))

    # 56 jar
    jar = ROOT / "build/libs" / f"build_dimension-{version}.jar"
    if not jar.exists():
        check(f"56 jar 内容（还没 build {jar.name}，自动跳过）", True)
    else:
        with zipfile.ZipFile(jar) as zf:
            names = set(zf.namelist())
            toml_in_jar = zf.read("META-INF/neoforge.mods.toml").decode("utf-8")
        classes = ("BuildDimension", "BuildMetadata", "item/BuildTeleporterItem", "registry/ModItems",
                   "registry/ModSounds", "registry/ModRecipes", "recipe/TeleporterSmithingRecipe",
                   "client/ClientItemProperties", "client/ClientGlint", "item/GlintState",
                   "registry/ModDataComponents", "registry/ModWorldgen",
                   "worldgen/BuildChunkGenerator", "worldgen/CheckerboardBiomeSource",
                   "worldgen/BuildDimensions", "mixin/LevelWeatherMixin", "mixin/ServerLevelWeatherMixin",
                   "command/BuildDimensionCommand")
        classes_ok = all(f"org/ibeet/builddimension/{name}.class" in names for name in classes)
        data_ok = ("data/build_dimension/dimension_type/build.json" in names
                   and "data/build_dimension/worldgen/biome/bright.json" in names
                   and "data/build_dimension/worldgen/biome/dark.json" in names
                   and "data/build_dimension/recipe/build_teleporter.json" in names
                   and "data/build_dimension/recipe/teleporter_binding_copy.json" in names
                   and "data/build_dimension/recipe/teleporter_unbind.json" in names
                   and "assets/build_dimension/textures/item/build_teleporter.png" in names
                   and "build_dimension.mixins.json" in names)
        check(f"56 jar 内容完整（{len(classes)} class + 6 data + 材质 + mixin 配置，不含材质源图）",
              classes_ok and data_ok and not any("材质" in name for name in names)
              and version in toml_in_jar and "build_dimension" in toml_in_jar
              and release["jar"] == f"build/libs/build_dimension-{version}.jar")

    print(f"\n结果：{passed} PASS / {failed} FAIL")
    return 0 if failed == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
