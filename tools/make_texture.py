#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""生成 16x16 的「遥控器」物品材质。

用法：python -X utf8 tools/make_texture.py
输出：src/main/resources/assets/build_dimension/textures/item/build_teleporter.png
"""
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "src/main/resources/assets/build_dimension/textures/item/build_teleporter.png"

BODY_DARK = (43, 47, 51, 255)
BODY = (74, 80, 88, 255)
BODY_LIGHT = (96, 103, 112, 255)
SCREEN = (33, 58, 74, 255)
SCREEN_GLOW = (86, 196, 214, 255)
RED = (201, 52, 43, 255)
RED_LIGHT = (238, 96, 84, 255)
GREEN = (86, 178, 110, 255)
YELLOW = (214, 178, 74, 255)
WHITE = (226, 230, 235, 255)


def main() -> None:
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)

    # 机身（x 4..11, y 1..14），先描边再填内部
    draw.rectangle((4, 1, 11, 14), fill=BODY_DARK)
    draw.rectangle((5, 2, 10, 13), fill=BODY)
    draw.line((5, 2, 10, 2), fill=BODY_LIGHT)
    draw.line((5, 2, 5, 13), fill=BODY_LIGHT)
    draw.line((10, 3, 10, 13), fill=BODY_DARK)

    # 顶部小屏幕
    draw.rectangle((6, 3, 9, 5), fill=SCREEN)
    draw.line((6, 3, 8, 3), fill=SCREEN_GLOW)
    draw.point((7, 4), fill=SCREEN_GLOW)

    # 红色主按钮（发射键）
    draw.rectangle((6, 7, 9, 8), fill=RED)
    draw.line((6, 7, 9, 7), fill=RED_LIGHT)

    # 两排小按键
    draw.rectangle((6, 10, 6, 10), fill=GREEN)
    draw.rectangle((8, 10, 9, 10), fill=YELLOW)
    draw.rectangle((6, 12, 7, 12), fill=WHITE)
    draw.rectangle((9, 12, 9, 12), fill=WHITE)

    OUT.parent.mkdir(parents=True, exist_ok=True)
    image.save(OUT)
    print(f"wrote {OUT.relative_to(ROOT)} ({OUT.stat().st_size} bytes)")


if __name__ == "__main__":
    main()
