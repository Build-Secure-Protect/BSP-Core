#!/usr/bin/env python3
"""Writes the Illyrium yield modules (look A, vault note "Illyrium Yield - 2026-12-19"): the Alloy Yield Module (Illyrium
Crucible) and the Refining Yield Module (Illyrium Refinery). Their 16 x 16 textures (circuit boards in the family of the
Crucible Yield Upgrade), item models, crafting recipes and English lines.

  python3 tools/gen_yield_module_assets.py

Edit here and rerun. The pixel grids are the ones in tools/preview/illyrium_yield_module_concepts.html, option A.
"""
import json
from pathlib import Path

from gen_material_assets import ASSETS, ROOT, write_png

DATA = ROOT / "src/main/resources/data/bsp_core"
LANG = ASSETS / "lang/en_us.json"

PAL = {
    "g": (0xA3, 0xAB, 0xB5), "p": (0xC9, 0xCF, 0xD6), "k": (0x1B, 0x20, 0x28), "K": (0x0E, 0x11, 0x16), "r": (0xD6, 0x3B, 0x2F),
    "t": (0x19, 0xD3, 0xB0), "T": (0x0E, 0x8F, 0x78), "l": (0x9A, 0xF2, 0xE0), "v": (0xB5, 0x8C, 0xFF), "V": (0x6A, 0x47, 0xB8),
    "w": (0xE3, 0xD4, 0xFF), "d": (0xE9, 0xF5, 0xF2), "D": (0x9F, 0xB3, 0xAE),
}

ICONS = {
    "alloy_yield_module": [
        "...p..p..p..p...",
        ".gggggggggggggg.",
        ".gKKKKKKKKKKKKg.",
        ".gKrkkkttkkkrKg.",
        ".gKkkkttttkkkKg.",
        ".gKkkkkkkkkkkKg.",
        ".gKkkkkwwkkkkKg.",
        ".gKkkkwvvwkkkKg.",
        ".gKkwwvvvvwwkKg.",
        ".gKwvvVvvVvvwKg.",
        ".gKvvvvVvvvvVKg.",
        ".gKkVVVVVVVVkKg.",
        ".gKrkkkkkkkkrKg.",
        ".gKKKKKKKKKKKKg.",
        ".gggggggggggggg.",
        "...p..p..p..p..."],
    "refining_yield_module": [
        "...p..p..p..p...",
        ".gggggggggggggg.",
        ".gKKKKKKKKKKKKg.",
        ".gKrkkkllkkkrKg.",
        ".gKkkkkttkkkkKg.",
        ".gKkkkttttkkkKg.",
        ".gKkkkTttTkkkKg.",
        ".gKkkkkTTkkkkKg.",
        ".gKkkkkkkkkkkKg.",
        ".gKkkkkddkkkkKg.",
        ".gKkkkdDDdkkkKg.",
        ".gKkkdDDDDdkkKg.",
        ".gKrdDDDDDDdrKg.",
        ".gKKKKKKKKKKKKg.",
        ".gggggggggggggg.",
        "...p..p..p..p..."],
}

RECIPES = {
    "alloy_yield_module": (["IPI", "PXP", "IPI"], {"I": "bsp_core:illyrium_ingot", "P": "bsp_core:tetrium_plate", "X": "bsp_core:illyrium_processor"}),
    "refining_yield_module": (["IDI", "DFD", "IDI"], {"I": "bsp_core:illyrium_ingot", "D": "minecraft:diamond", "F": "bsp_core:illyrium_filter"}),
}

KEYS = {
    "item.bsp_core.alloy_yield_module": "Alloy Yield Module",
    "item.bsp_core.alloy_yield_module.tip": "+%s Illyrium Nuggets per alloy job",
    "item.bsp_core.alloy_yield_module.tip2": "Fits an Illyrium Crucible, up to three",
    "item.bsp_core.refining_yield_module": "Refining Yield Module",
    "item.bsp_core.refining_yield_module.tip": "+%s%% chance of a second Pure Illyrium Dust per job",
    "item.bsp_core.refining_yield_module.tip2": "Fits an Illyrium Refinery, up to three",
    "hint.bsp_core.alloy_module": "Alloy Yield Module: more Illyrium Nuggets per alloy job, up to three",
    "hint.bsp_core.refining_module": "Refining Yield Module: a chance of a second Pure Illyrium Dust, up to three",
    "gui.bsp_core.hud.modules": "MODULES",
    "gui.bsp_core.hud.filter": "FILTER",
    "gui.bsp_core.illyrium_crucible.status": "Alloy: %s Illyrium Nuggets a job",
    "gui.bsp_core.refinery.status": "Second Pure Dust: %s%% a job",
    "jei.bsp_core.alloy_module_note": "+%s nuggets for each Alloy Yield Module, up to three",
    "jei.bsp_core.refining_module_note": "+%s%% chance of a second dust for each Refining Yield Module, up to three",
}


def pixel_of(rows):
    def px(x, y):
        ch = rows[y][x] if x < len(rows[y]) else "."
        if ch == ".":
            return (0, 0, 0, 0)
        return PAL[ch] + (255,)
    return px


def main():
    for name, rows in ICONS.items():
        assert len(rows) == 16 and all(len(r) == 16 for r in rows), name
        write_png(ASSETS / f"textures/item/{name}.png", 16, 16, pixel_of(rows))
        model = ASSETS / f"models/item/{name}.json"
        model.write_text(json.dumps({"parent": "minecraft:item/generated", "textures": {"layer0": f"bsp_core:item/{name}"}}, indent=2) + "\n")
    for name, (pattern, key) in RECIPES.items():
        recipe = {"type": "minecraft:crafting_shaped", "pattern": pattern, "key": {k: {"item": v} for k, v in key.items()}, "result": {"item": f"bsp_core:{name}"}}
        (DATA / f"recipes/{name}.json").write_text(json.dumps(recipe, indent=2) + "\n")
    lang = json.loads(LANG.read_text())
    lang.update(KEYS)
    LANG.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n")
    print(f"wrote {len(ICONS)} module textures and models, {len(RECIPES)} recipes, {len(KEYS)} lang lines")


if __name__ == "__main__":
    main()
