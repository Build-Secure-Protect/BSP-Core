#!/usr/bin/env python3
"""Generates the nine material storage blocks (Block of Tetrium, Raw Tetrium, Tetrium Slag and so on):
textures, models, blockstates, loot tables, the 9-to-1 and 1-to-9 recipes, block tags and names.

  python3 tools/gen_storage_block_assets.py

Each block is a plain full cube with one 16x16 texture on all six faces, like vanilla storage blocks.
The textures are the looks the owner picked from tools/preview/storage_block_concepts.html (all
look A, 2026-12-12). The patterns here are ports of that page's script, with the same seeded random
numbers, so the pixels match the mock-up exactly; the page key ("tetrium:0") is the seed.

Tags: every block is pickaxe-mineable; the Block of Illyrium needs a diamond pickaxe and the others an
iron one; the three ingot blocks are beacon bases. On purpose the blocks get no forge:storage_blocks
tags: BSP materials stay off the Forge material tags (see gen_raw_ore_assets.py) so other mods cannot
build processing chains from them. They also stay out of the bsp_core:*_ores tags, so the machines
refuse them.
"""
import json
import math

from gen_magnatite_assets import add_tag
from gen_material_assets import ASSETS, ROOT, hexc, write_png

DATA = ROOT / "src/main/resources/data"
LANG = ASSETS / "lang/en_us.json"

PAL = {
    "TET": ["#241843", "#3B2A66", "#6B4FA3", "#B49CE6", "#E9DCFF"],
    "ILL": ["#064E44", "#0B8F78", "#19D3B0", "#8CFFE6", "#EFFFFB"],
    "MAG": ["#12161C", "#232831", "#39414F", "#5C6B85", "#7FB3FF"],
    "DIRTY": ["#1B2C26", "#2E4A40", "#4F7A6A", "#7FA896", "#B7CFC4", "#8A5A3A"],
    "SLAG": ["#15121A", "#221D27", "#3A3340", "#5A5062", "#8A7F93", "#FF8A3A"],
    "CARBON": ["#0B0C0E", "#17191C", "#2A2C30", "#44474D", "#6A6E76"],
}

# block id: (name, page key, pattern, palette, what 9 of make it, beacon base)
BLOCKS = {
    "tetrium_block": ("Block of Tetrium", "tetrium:0", "plate", "TET", "tetrium_ingot", True),
    "illyrium_block": ("Block of Illyrium", "illyrium:0", "plate", "ILL", "illyrium_ingot", True),
    "magnatite_block": ("Block of Magnatite", "magnatite:0", "plate", "MAG", "magnatite_ingot", True),
    "raw_tetrium_block": ("Block of Raw Tetrium", "raw_tetrium:0", "chunks", "TET", "raw_tetrium", False),
    "raw_illyrium_block": ("Block of Raw Illyrium", "raw_illyrium:0", "chunks", "ILL", "raw_illyrium", False),
    "raw_magnatite_block": ("Block of Raw Magnatite", "raw_magnatite:0", "chunks", "MAG", "raw_magnatite", False),
    "dirty_illyrium_block": ("Block of Dirty Illyrium", "dirty_illyrium:0", "rusty", "DIRTY", "dirty_illyrium_ingot", False),
    "tetrium_slag_block": ("Block of Tetrium Slag", "tetrium_slag:0", "cinder", "SLAG", "tetrium_slag", False),
    "carbon_block": ("Block of Carbon", "carbon:0", "bevel_grain", "CARBON", "carbon_dust", False),
}
DIAMOND_TOOL = ["illyrium_block"]


# ----------------------------------------------------------------------------- the page's maths, ported
def js_round(v):
    return math.floor(v + 0.5)


def page_hash(s):
    h = 2166136261
    for ch in s:
        h ^= ord(ch)
        h = (h * 16777619) & 0xFFFFFFFF
    return h % 2147483646 + 1


def rng(seed):
    state = [seed]

    def r():
        state[0] = state[0] * 16807 % 2147483647
        return state[0] / 2147483647
    return r


def pn(seed, cell):
    """Smooth value noise that tiles every 16 pixels."""
    n, r = 16 // cell, rng(seed)
    lattice = [r() for _ in range(n * n)]

    def at(i, j):
        return lattice[(j % n) * n + (i % n)]

    def f(x, y):
        fx, fy = x / cell, y / cell
        i, j = math.floor(fx), math.floor(fy)
        tx, ty = fx - i, fy - j
        sx, sy = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
        a = at(i, j) + (at(i + 1, j) - at(i, j)) * sx
        b = at(i, j + 1) + (at(i + 1, j + 1) - at(i, j + 1)) * sx
        return a + (b - a) * sy
    return f


def grid(f):
    return [f(x, y) for y in range(16) for x in range(16)]


def put(g, x, y, v):
    g[(y % 16) * 16 + (x % 16)] = v


def bevel(g):
    for i in range(16):
        put(g, i, 0, 4)
        put(g, 0, i, 4)
        put(g, i, 15, 1)
        put(g, 15, i, 1)
    put(g, 15, 0, 2)
    put(g, 0, 15, 2)


def base(seed):
    n, r = pn(seed, 2), rng(seed + 7)
    row = [1 if r() < .25 else 0 for _ in range(16)]

    def px(x, y):
        v = n(x, y) * .6 + row[y] * .12 + (r() - .5) * .25
        return 3 if v > .58 else 1 if v < .04 else 2
    return grid(px)


def plate(seed):
    """A bevelled plate: light top and left edge, dark bottom and right edge, a pressed panel, four rivets."""
    g = base(seed)
    bevel(g)
    for i in range(4, 12):
        put(g, i, 4, 1)
        put(g, 4, i, 1)
        put(g, i, 11, 3)
        put(g, 11, i, 3)
    put(g, 11, 4, 2)
    put(g, 4, 11, 2)
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        put(g, x, y, 4)
        put(g, x + 1, y + 1, 1)
    return g


def cells(seed, count, edge_val, crack):
    """Rounded lumps (a Voronoi pattern that tiles), lit on the upper left, with dark cracks between them."""
    r, pts = rng(seed), []
    far = max(2.4, 7.5 / math.sqrt(count))
    tries = 0
    while len(pts) < count and tries < 500:
        p = (r() * 16, r() * 16)
        ok = True
        for q in pts:
            dx, dy = p[0] - q[0], p[1] - q[1]
            dx -= 16 * js_round(dx / 16)
            dy -= 16 * js_round(dy / 16)
            if math.hypot(dx, dy) < far:
                ok = False
                break
        if ok:
            pts.append(p)
        tries += 1
    g = []
    for y in range(16):
        for x in range(16):
            d1 = d2 = 99
            bx = by = 0
            for p in pts:
                dx, dy = x + .5 - p[0], y + .5 - p[1]
                dx -= 16 * js_round(dx / 16)
                dy -= 16 * js_round(dy / 16)
                d = math.hypot(dx, dy)
                if d < d1:
                    d2, d1, bx, by = d1, d, dx, dy
                elif d < d2:
                    d2 = d
            if d2 - d1 < crack:
                g.append(edge_val)
                continue
            near = d2 - d1 < 1.9
            v = 2 - (bx + by) / 4 * 1.1 + (r() - .5) * .6
            if near and bx + by > 0:
                v -= 1
            if near and bx + by < 0:
                v += .5
            g.append(max(1, min(4, js_round(v))))
    return g


def grain(seed, with_bevel):
    """A fine speckled grain, like the redstone block."""
    n, r = pn(seed, 4), rng(seed + 9)

    def px(x, y):
        c, q = n(x, y), r()
        if q < .03:
            return 0
        if q < .07:
            return 4
        if q < .3:
            return 2 if c > .5 else 1
        return 3 if c > .62 else 2
    g = grid(px)
    if with_bevel:
        bevel(g)
    return g


def rusty(seed):
    g, n = plate(seed), pn(seed + 21, 4)
    for y in range(2, 14):
        for x in range(2, 14):
            if n(x, y) > .74:
                put(g, x, y, 5)
    return g


def cinder(seed):
    g, r = grain(seed, False), rng(seed + 23)
    for i in range(256):
        if g[i] > 0 and r() < .05:
            g[i] = 5
    return g


PATTERNS = {"plate": plate, "chunks": lambda s: cells(s, 7, 0, .75), "rusty": rusty, "cinder": cinder,
            "bevel_grain": lambda s: grain(s, True)}


def texture(block):
    _, key, pattern, palette, _, _ = BLOCKS[block]
    return [PAL[palette][v] for v in PATTERNS[pattern](page_hash(key))]


# ----------------------------------------------------------------------------- files
def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2))


def main():
    lang = json.loads(LANG.read_text())
    for block, (name, _, _, _, part, _) in BLOCKS.items():
        colours = [hexc(c) for c in texture(block)]
        write_png(ASSETS / f"textures/block/{block}.png", 16, 16, lambda x, y, c=colours: c[y * 16 + x])
        write(ASSETS / f"models/block/{block}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"bsp_core:block/{block}"}})
        write(ASSETS / f"models/item/{block}.json", {"parent": f"bsp_core:block/{block}"})
        write(ASSETS / f"blockstates/{block}.json", {"variants": {"": {"model": f"bsp_core:block/{block}"}}})
        write(DATA / f"bsp_core/loot_tables/blocks/{block}.json", {"type": "minecraft:block", "pools": [{
            "rolls": 1, "bonus_rolls": 0, "entries": [{"type": "minecraft:item", "name": f"bsp_core:{block}"}],
            "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
        write(DATA / f"bsp_core/recipes/{block}.json", {"type": "minecraft:crafting_shaped", "pattern": ["###", "###", "###"],
                                                        "key": {"#": {"item": f"bsp_core:{part}"}}, "result": {"item": f"bsp_core:{block}"}})
        write(DATA / f"bsp_core/recipes/{part}_from_{block}.json", {"type": "minecraft:crafting_shapeless",
                                                                     "ingredients": [{"item": f"bsp_core:{block}"}], "result": {"item": f"bsp_core:{part}", "count": 9}})
        lang[f"block.bsp_core.{block}"] = name
    tags = DATA / "minecraft/tags/blocks"
    add_tag(tags / "mineable/pickaxe.json", [f"bsp_core:{b}" for b in BLOCKS])
    add_tag(tags / "needs_diamond_tool.json", [f"bsp_core:{b}" for b in DIAMOND_TOOL])
    add_tag(tags / "needs_iron_tool.json", [f"bsp_core:{b}" for b in BLOCKS if b not in DIAMOND_TOOL])
    add_tag(tags / "beacon_base_blocks.json", [f"bsp_core:{b}" for b, v in BLOCKS.items() if v[5]])
    LANG.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n")
    print(f"wrote {len(BLOCKS)} storage blocks")


if __name__ == "__main__":
    main()
