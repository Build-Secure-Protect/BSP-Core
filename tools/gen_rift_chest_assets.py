#!/usr/bin/env python3
"""Generates the Rift Chest's textures, models, block state, loot table, tag and recipe (no third-party dependencies).

  python3 tools/gen_rift_chest_assets.py

The look is the owner's pick from tools/preview/rift_chest_concepts_2.html, "3. Core Panel": a Magnatite frame holding sunk panels in
the vanilla ender chest's texture (its own colours, read from ender.png: near-black blue-green, pale studs, dashed lines), a stepped lid
with a glass dome on its upper step, a latch across the seam, three team lights under it and hinge barrels at the back. The body is the
block model; the lid (with its dome) is its own model that RiftChestRenderer swings open, and the renderer draws what glows and moves:
the lit seam, the latch's eye, the team lights, the Illyrium ring under the dome, the rift inside while open and the Dimensional Core
turning in the dome. tools/gen_rift_chest_preview.py draws these files in a page (tools/preview/rift_chest_final.html) to check by eye.
Rerun after changing anything; never hand-edit the outputs.
"""
from gen_lead_assets import FACES, el as lead_el, tag, write
from gen_material_assets import ASSETS, CLEAR, hexc, hsh, write_png

ROOT_DATA = ASSETS.parent.parent / "data"


def auto_uv(face, frm, to):
    """The UVs Minecraft works out from an element's coordinates when a face gives none."""
    x1, y1, z1 = frm
    x2, y2, z2 = to
    return {"down": [x1, 16 - z2, x2, 16 - z1], "up": [x1, z1, x2, z2], "north": [16 - x2, 16 - y2, 16 - x1, 16 - y1],
            "south": [x1, 16 - y2, x2, 16 - y1], "west": [z1, 16 - y2, z2, 16 - y1], "east": [16 - z2, 16 - y2, 16 - z1, 16 - y1]}[face]


def el(frm, to, tex, up=None, north=None, rot=None, uv_up=None, full=()):
    """An element whose faces never reach outside their texture: Minecraft does not clamp worked-out UVs, so an element outside the
    0-16 block (the dome, the ports) would sample the next texture in the atlas. Such faces, and the ones named in {@code full}, take the
    whole texture."""
    e = lead_el(frm, to, tex, up=up, north=north, rot=rot, uv_up=uv_up)
    for face, f in e["faces"].items():
        if "uv" not in f and (face in full or any(v < 0 or v > 16 for v in auto_uv(face, frm, to))):
            f["uv"] = [0, 0, 16, 16]
    return e


FULL = [0, 0, 16, 16]

ENDER = [hexc(c) for c in ("#020E14", "#05151C", "#10232D", "#192328")]
STUD, STUD2, DASH = hexc("#4B645C"), hexc("#34494B"), hexc("#163035")
MAG = [hexc(c) for c in ("#12161C", "#232831", "#39414F", "#5C6B85")]
TET = [hexc(c) for c in ("#241843", "#3B2A66", "#6B4FA3", "#B49CE6")]
ILL = [hexc(c) for c in ("#064E44", "#0B8F78", "#19D3B0", "#8CFFE6")]
GLASS, GLASS_HI = hexc("#9FD8E8"), hexc("#E6FBFF")


def noise(pal, x, y, seed):
    v = hsh(x, y, seed)
    return pal[0] if v < 0.15 else pal[1] if v < 0.78 else pal[2] if v < 0.97 else pal[3]


def frame(x, y):
    """Magnatite, lit along the top and left edge, shadowed along the bottom and right, as the concept's frame."""
    if y == 0 or x == 0:
        return MAG[2]
    if y == 15 or x == 15:
        return MAG[0]
    return noise(MAG, x, y, 41)


def panel(x, y):
    """The ender chest's texture: pale studs round the face and dashed lines down it."""
    ring = (y in (1, 14) and x % 2 == 1 and 1 <= x <= 14) or (x in (1, 14) and y % 2 == 1 and 3 <= y <= 12)
    if ring:
        return STUD
    if x in (4, 7, 10, 13) and 3 <= y <= 12 and (x + y) % 4 < 2:
        return DASH
    return noise(ENDER, x, y, 42)


def lid_top(x, y):
    """The lid's upper step: the studded ring and, inside it, a dotted square round where the dome stands."""
    if (y in (1, 14) and x % 2 == 1) or (x in (1, 14) and y % 2 == 1):
        return STUD
    if (y in (3, 12) and 3 <= x <= 12 and x % 2 == 1) or (x in (3, 12) and 3 <= y <= 12 and y % 2 == 1):
        return STUD2
    return noise(ENDER, x, y, 46)


def dark(x, y):
    return noise(ENDER[:2] + ENDER[:2], x, y, 43)


def tetrium(x, y):
    if y == 0 or x == 0:
        return TET[2]
    if y == 15 or x == 15:
        return TET[0]
    return noise(TET, x, y, 32)


def inside(x, y):
    """The inside under the lid: the dark texture with a few Illyrium motes."""
    return ILL[1] if hsh(x, y, 7) > 0.95 else noise(ENDER[:3] + ENDER[:1], x, y, 47)


def glass(x, y):
    """The dome's pane: a pale frame, a glint in one corner, clear inside (cut out)."""
    if x in (0, 15) or y in (0, 15):
        return GLASS
    if (x, y) in ((2, 2), (3, 2), (2, 3), (4, 2)):
        return GLASS_HI
    return CLEAR


def core(x, y):
    """The Dimensional Core turning in the dome (each face of its small cube): an Illyrium eye with a dark pupil in a Tetrium rim."""
    if x in (0, 15) or y in (0, 15):
        return TET[1]
    d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
    return MAG[0] if d < 2.2 else ILL[3] if d < 3.4 else ILL[2] if d < 5.6 else ILL[1]


def white(x, y):
    return (255, 255, 255, 255)


def hinge(x, y):
    """The hinge barrels: light Magnatite turned on a lathe. Rows are the way round the barrel (0-3 its lit top, 4-11 its sides, 12-15 its
    underside: HINGE_UV picks them per face); columns run along it, with a groove ring at columns 4 and 11."""
    if x in (4, 11):
        return MAG[2]
    return hexc("#A3B1C6") if y < 2 else hexc("#7F8FA8") if y < 4 else MAG[3] if y < 12 else MAG[2]


def membrane(x, y):
    """The fluid port's membrane, sunk in its socket: blue, with two ripples round the middle (not lit: only the Illyrium parts glow).
    Pixel centres sit on half pixels, so d is 0.5, 1.5, ... 7.5."""
    d = max(abs(x - 7.5), abs(y - 7.5))
    return PORT_FLUID[0] if d in (2.5, 5.5) else PORT_FLUID[1] if d < 7 else PORT_FLUID[2]


# the hinge barrels' faces (an x-axis barrel): the lit top, the sides, the underside; the ends a plain patch of the sides
HINGE_UV = {"up": [0, 0, 16, 4], "north": [0, 4, 16, 12], "south": [0, 4, 16, 12], "down": [0, 12, 16, 16], "east": [5, 5, 10, 10], "west": [5, 5, 10, 10]}


def rounded(cx, cy, cz, w, h, d, tex, axis):
    """A round part as Minecraft models draw one: two crossed boxes (along {@code axis}), each cut back at the corners, so its end reads as
    a disc rather than a square. w, h, d are the full size along x, y, z."""
    a, b = (h, d) if axis == "x" else (w, d) if axis == "y" else (w, h)
    out = []
    for fa, fb in ((1, 0.62), (0.62, 1)):
        sa, sb = a * fa / 2, b * fb / 2
        if axis == "x":
            out.append(el((cx - w / 2, cy - sa, cz - sb), (cx + w / 2, cy + sa, cz + sb), tex))
        elif axis == "y":
            out.append(el((cx - sa, cy - h / 2, cz - sb), (cx + sa, cy + h / 2, cz + sb), tex))
        else:
            out.append(el((cx - sa, cy - sb, cz - d / 2), (cx + sa, cy + sb, cz + d / 2), tex))
    return out


def collar(colour):
    """The port's coupling collar: the item (teal) or fluid (blue) colour, lit along the top edge, with a seam every four pixels."""
    hi, base, lo = colour
    return lambda x, y: hi if y == 0 else lo if y == 15 or x % 4 == 0 else base


PORT_ITEM = (ILL[3], ILL[1], ILL[0])
PORT_FLUID = (hexc("#6CC4FF"), hexc("#1F6FB0"), hexc("#0C3557"))


TEXTURES = {"particle": "bsp_core:block/rift_chest_frame", "frame": "bsp_core:block/rift_chest_frame", "panel": "bsp_core:block/rift_chest_panel",
            "top": "bsp_core:block/rift_chest_lid_top", "dark": "bsp_core:block/rift_chest_dark", "tet": "bsp_core:block/rift_chest_tetrium",
            "inside": "bsp_core:block/rift_chest_inside", "glass": "bsp_core:block/rift_chest_glass", "core": "bsp_core:block/rift_chest_core",
            "membrane": "bsp_core:block/rift_chest_membrane", "hinge": "bsp_core:block/rift_chest_hinge"}
SPRITES = {"rift_chest_port_item": collar(PORT_ITEM), "rift_chest_port_fluid": collar(PORT_FLUID), "rift_chest_frame": frame, "rift_chest_panel": panel, "rift_chest_lid_top": lid_top, "rift_chest_dark": dark,
           "rift_chest_tetrium": tetrium, "rift_chest_inside": inside, "rift_chest_glass": glass, "rift_chest_core": core,
           "rift_chest_white": white, "rift_chest_membrane": membrane, "rift_chest_hinge": hinge}

# where the renderer draws (model pixels, the chest facing north): keep RiftChestRenderer's numbers in step
LIGHTS_X, LIGHTS_Y = (5.5, 8.0, 10.5), (4.0, 5.2)


def body():
    e = [el((0.6, 0, 0.6), (15.4, 1, 15.4), "frame"),
         el((1, 1, 1), (15, 10, 15), "frame", up="inside"),
         # the sunk ender panels: the front, and one on each side
         el((2, 1, 0.7), (14, 8.5, 1), "frame", north="panel", full=("north",)),  # the whole studded texture on each panel
         {**el((0.7, 1, 2), (1, 8.5, 14), "frame"), "faces": {**el((0.7, 1, 2), (1, 8.5, 14), "frame")["faces"], "west": {"texture": "#panel", "uv": FULL}}},
         {**el((15, 1, 2), (15.3, 8.5, 14), "frame"), "faces": {**el((15, 1, 2), (15.3, 8.5, 14), "frame")["faces"], "east": {"texture": "#panel", "uv": FULL}}},
         ]
    for x in (3.5, 12.5):  # round hinge barrels at the back, centred on the lid's hinge line (y 10, z 15), on a Tetrium pin
        for b in rounded(x, 10, 15, 3, 1.6, 1.6, "hinge", "x"):
            for face, f in b["faces"].items():
                f["uv"] = HINGE_UV[face]  # the same mapping on both boxes, so their shared end faces match
            e.append(b)
        e.append(el((x - 1.9, 9.65, 14.65), (x + 1.9, 10.35, 15.35), "tet"))
    for x in LIGHTS_X:  # the three team lights' round sockets; the renderer lights them
        e += rounded(x, sum(LIGHTS_Y) / 2, 0.625, 1.5, 1.5, 0.15, "dark", "z")
    return e


def lid():
    return [el((1, 10, 1), (15, 13, 15), "frame"),
            {**el((2, 13, 2), (14, 15, 14), "panel"), "faces": {**el((2, 13, 2), (14, 15, 14), "panel")["faces"], "up": {"texture": "#top", "uv": FULL}}},
            el((1.3, 10, 0.85), (14.7, 10.4, 1), "dark"),  # the seam's groove; the renderer lights it while the lid is shut
            el((7, 7, 0), (9, 11, 1), "tet"),  # the latch across the seam; its eye is the renderer's
            *rounded(8, 15.3, 8, 8, 0.6, 8, "frame", "y"),  # the dome's round Magnatite base; the renderer lights the Illyrium ring on it
            *rounded(8, 15.75, 8, 8.6, 0.3, 8.6, "tet", "y"),  # the Tetrium lip round the base
            # the dome, stepped in three so it reads round; each pane framed; the core turns inside it
            el((4.4, 15.9, 4.4), (11.6, 17.8, 11.6), "glass", full=FACES),
            el((5, 17.8, 5), (11, 19.3, 11), "glass", full=FACES),
            el((6, 19.3, 6), (10, 20.3, 10), "glass", full=FACES)]


# The picked port (round 2, "2. Coupling Socket"), on the chest's north face (z 1), centred at x 8, y PORT_CY: a Magnatite flange, a
# stepped square collar (Magnatite, then the port's colour), four Tetrium latch teeth that grip the pipe, a dark socket. RiftChestRenderer
# draws it turned to whichever face it is on, and the lit status strip under the socket. Keep PORT_CY in step with the renderer.
PORT_CY = 4.8


def port(kind):
    cy, z = PORT_CY, 1.0
    e = [el((3, cy - 4, z - 0.5), (13, cy + 4.2, z), "frame")]
    for w, z0, z1, tex in ((3.6, z - 1.4, z - 0.5, "frame"), (3.0, z - 2.6, z - 1.4, kind)):
        for (ax, ay), (bx, by) in (((-w, -w), (w, -w + 0.8)), ((-w, w - 0.8), (w, w)), ((-w, -w + 0.8), (-w + 0.8, w - 0.8)), ((w - 0.8, -w + 0.8), (w, w - 0.8))):
            e.append(el((8 + ax, cy + ay, z0), (8 + bx, cy + by, z1), tex))
    for dx, dy in ((0, -2.6), (0, 2.6), (-2.6, 0), (2.6, 0)):
        hx, hy = (0.6, 0.3) if dy else (0.3, 0.6)
        e.append(el((8 + dx - hx, cy + dy - hy, z - 2.9), (8 + dx + hx, cy + dy + hy, z - 2.6), "tet"))
    e.append(el((5.8, cy - 2.2, z - 0.7), (10.2, cy + 2.2, z - 0.5), "dark"))
    if kind == "fluid":  # the blue membrane in the fluid port's socket
        e.append(el((5.8, cy - 2.2, z - 0.85), (10.2, cy + 2.2, z - 0.7), "dark", north="membrane", full=("north",)))
    return e


def adapter_icon(kind):
    """The picked icon style A for the adapters (tools/preview/rift_chest_concepts_2.html): a Magnatite plate in a Tetrium rim with
    corner studs, and the item or fluid symbol. Ported from the page's own drawing."""
    g = [[CLEAR] * 16 for _ in range(16)]

    def rect(x0, y0, x1, y1, c):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                g[y][x] = c

    rect(1, 3, 14, 12, MAG[2])
    for x in range(1, 15):
        g[3][x] = g[12][x] = TET[2]
    for y in range(3, 13):
        g[y][1] = g[y][14] = TET[2]
    for x, y in ((1, 3), (13, 3), (1, 11), (13, 11)):
        rect(x, y, x + 1, y + 1, TET[3])
    o, q = 5, 5
    if kind == "item":
        c = ILL[2]
        rect(o, q + 3, o + 5, q + 5, c)
        rect(o + 1, q + 1, o + 4, q + 1, c)
        g[q][o + 2] = g[q][o + 3] = c
    else:
        c = hexc("#3FA9F5")
        g[q][o + 2] = g[q][o + 3] = c
        rect(o + 1, q + 1, o + 4, q + 1, c)
        rect(o, q + 2, o + 5, q + 4, c)
        rect(o + 1, q + 5, o + 4, q + 5, c)
    return lambda x, y: g[y][x]


def model(name, elements):
    write(ASSETS / f"models/block/{name}.json", {"parent": "minecraft:block/block", "textures": TEXTURES, "render_type": "minecraft:cutout",
                                                  "elements": elements})


def upgrade_icon(symbol, tier):
    """Style A cards for every Rift upgrade: the slot grid, a tank (outlined, half full) or an up arrow (capacity)."""
    base = slot_upgrade(tier) if symbol == "slot" else None
    if base:
        return base
    g = [[slot_upgrade(tier)(x, y) for x in range(16)] for y in range(16)]
    for y in range(4, 10):  # clear the slot symbol
        for x in range(5, 11):
            g[y][x] = MAG[1]
    o, q, c = 5, 4, ILL[2]
    if symbol == "tank":
        for x in range(o, o + 6):
            g[q][x] = g[q + 5][x] = c
        for y in range(q, q + 6):
            g[y][o] = g[y][o + 5] = c
        for y in (q + 3, q + 4):
            for x in range(o + 1, o + 5):
                g[y][x] = c
    else:
        for i in range(3):
            g[q + i][o + 2 - i] = g[q + i][o + 3 + i] = c
        for y in range(q + 1, q + 6):
            g[y][o + 2] = g[y][o + 3] = c
    return lambda x, y: g[y][x]


def slot_upgrade(tier):
    """The picked icon style A (Module Card, tools/preview/rift_chest_concepts_2.html): a dark card in a Tetrium rim with a notch, the slot
    symbol in Illyrium and one pip per tier. Ported from the page's own drawing."""
    g = [[CLEAR] * 16 for _ in range(16)]

    def rect(x0, y0, x1, y1, c):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                g[y][x] = c

    def outline(x0, y0, x1, y1, c):
        for x in range(x0, x1 + 1):
            g[y0][x] = g[y1][x] = c
        for y in range(y0, y1 + 1):
            g[y][x0] = g[y][x1] = c

    rect(2, 1, 13, 14, TET[1])
    outline(2, 1, 13, 14, TET[2])
    rect(6, 1, 9, 1, MAG[0])
    rect(3, 2, 12, 13, MAG[1])
    o, q = 5, 4
    for dx, dy in ((0, 0), (3, 0), (0, 3), (3, 3)):
        outline(o + dx, q + dy, o + dx + 2, q + dy + 2, ILL[2])
    for i in range(tier):
        rect(4 + i * 3, 12, 5 + i * 3, 12, ILL[3])
    return lambda x, y: g[y][x]


def main():
    for name, symbol in (("slot", "slot"), ("tank", "tank"), ("capacity", "cap")):
        for tier in (1, 2, 3):
            write_png(ASSETS / f"textures/item/rift_{name}_upgrade_{tier}.png", 16, 16, upgrade_icon(symbol, tier))
            write(ASSETS / f"models/item/rift_{name}_upgrade_{tier}.json", {"parent": "minecraft:item/generated",
                                                                             "textures": {"layer0": f"bsp_core:item/rift_{name}_upgrade_{tier}"}})
    for name, px in SPRITES.items():
        write_png(ASSETS / f"textures/block/{name}.png", 16, 16, px)
    model("rift_chest", body())
    for kind in ("item", "fluid"):
        write(ASSETS / f"models/block/rift_chest_port_{kind}.json", {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
              "textures": {**TEXTURES, kind: f"bsp_core:block/rift_chest_port_{kind}"}, "elements": port(kind)})
        write_png(ASSETS / f"textures/item/rift_{kind}_adapter.png", 16, 16, adapter_icon(kind))
        write(ASSETS / f"models/item/rift_{kind}_adapter.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"bsp_core:item/rift_{kind}_adapter"}})
    # Q24: the Item Adapter is 4 Tetrium Plates, 2 Hoppers, an Illyrium Processor and 2 Iron Ingots
    write(ROOT_DATA / "bsp_core/recipes/rift_item_adapter.json", {"type": "minecraft:crafting_shaped", "pattern": ["THT", "IPI", "THT"],
        "key": {"T": {"item": "bsp_core:tetrium_plate"}, "H": {"item": "minecraft:hopper"}, "I": {"item": "minecraft:iron_ingot"},
                "P": {"item": "bsp_core:illyrium_processor"}}, "result": {"item": "bsp_core:rift_item_adapter"}})
    # Q24: the Fluid Adapter is the same with 2 Buckets for the Hoppers
    write(ROOT_DATA / "bsp_core/recipes/rift_fluid_adapter.json", {"type": "minecraft:crafting_shaped", "pattern": ["TBT", "IPI", "TBT"],
        "key": {"T": {"item": "bsp_core:tetrium_plate"}, "B": {"item": "minecraft:bucket"}, "I": {"item": "minecraft:iron_ingot"},
                "P": {"item": "bsp_core:illyrium_processor"}}, "result": {"item": "bsp_core:rift_fluid_adapter"}})
    model("rift_chest_lid", lid())  # not in the block state: RiftChestRenderer draws it, swung open
    # the item has no renderer: the core sits still in its dome, turned a quarter
    item_core = el((6.7, 16.3, 6.7), (9.3, 18.9, 9.3), "core", rot={"origin": [8, 17.6, 8], "axis": "y", "angle": 45}, full=FACES)
    write(ASSETS / "models/item/rift_chest.json", {"parent": "minecraft:block/block", "textures": TEXTURES, "render_type": "minecraft:cutout",
                                                   "elements": body() + lid() + [item_core]})
    variants = {}
    for facing, rot in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        for wet in ("false", "true"):
            v = {"model": "bsp_core:block/rift_chest"}
            if rot:
                v["y"] = rot
            variants[f"facing={facing},waterlogged={wet}"] = v
    write(ASSETS / "blockstates/rift_chest.json", {"variants": variants})
    # the chest drops itself; the store is the team's, kept apart from the block
    write(ROOT_DATA / "bsp_core/loot_tables/blocks/rift_chest.json", {"type": "minecraft:block", "pools": [{
        "rolls": 1, "entries": [{"type": "minecraft:item", "name": "bsp_core:rift_chest"}],
        "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    tag("mineable/pickaxe", ["rift_chest"])
    # A Rift Chest is never an Entangled target (EC-9). Entangled reads this tag as a blacklist unless its `useWhitelist` is on;
    # data only, nothing needs the mod.
    write(ROOT_DATA / "entangled/tags/blocks/invalid_targets.json", {"replace": False, "values": ["bsp_core:rift_chest"]})
    # Q24: a Dimensional Core over an Ender Chest, a Charged Magnatite Ingot on top, Tetrium Plates in the corners, Illyrium Ingots beside the core
    # Slot Upgrades (Q24 table, "Tank Upgrade" style): Tetrium Plates round a chest, with 1, 2 then 4 Illyrium Ingots
    for tier, ill in ((1, 1), (2, 2), (3, 4)):
        rows = {1: ["TCT", "PIP", "TPT"], 2: ["TCT", "IPI", "TPT"], 3: ["ICI", "IPI", "TPT"]}[tier]
        key = {"T": {"item": "bsp_core:tetrium_plate"}, "C": {"item": "minecraft:chest"}, "P": {"item": "bsp_core:tetrium_plate"},
               "I": {"item": "bsp_core:illyrium_ingot"}}
        write(ROOT_DATA / f"bsp_core/recipes/rift_slot_upgrade_{tier}.json", {"type": "minecraft:crafting_shaped", "pattern": rows, "key": key,
                                                                             "result": {"item": f"bsp_core:rift_slot_upgrade_{tier}"}})
    # Q24: Tank Upgrades are Glass, Tetrium Plates, a Bucket and 1, 2 then 4 Illyrium Ingots; Capacity Upgrades twice the ingots,
    # round a Bucket with Tetrium Coils, and a Dimensional Core at III (Claude's layout of the default, the patterns kept apart)
    common = {"G": {"item": "minecraft:glass"}, "T": {"item": "bsp_core:tetrium_plate"}, "B": {"item": "minecraft:bucket"},
              "I": {"item": "bsp_core:illyrium_ingot"}, "C": {"item": "bsp_core:tetrium_coil"}, "D": {"item": "bsp_core:dimensional_core"}}
    shapes = {"tank_upgrade_1": ["GTG", "TBT", "GIG"], "tank_upgrade_2": ["GTG", "IBI", "GTG"], "tank_upgrade_3": ["ITI", "TBT", "ITI"],
              "capacity_upgrade_1": [" I ", "CBC", " I "], "capacity_upgrade_2": ["I I", "CBC", "I I"], "capacity_upgrade_3": ["ICI", "IDI", "ICI"]}
    for name, rows in shapes.items():
        used = set("".join(rows)) - {" "}
        write(ROOT_DATA / f"bsp_core/recipes/rift_{name}.json", {"type": "minecraft:crafting_shaped", "pattern": rows,
              "key": {k: v for k, v in common.items() if k in used}, "result": {"item": f"bsp_core:rift_{name}"}})
    write(ROOT_DATA / "bsp_core/recipes/rift_chest.json", {"type": "minecraft:crafting_shaped", "pattern": ["TMT", "IDI", "TET"],
        "key": {"T": {"item": "bsp_core:tetrium_plate"}, "M": {"item": "bsp_core:charged_magnatite_ingot"}, "I": {"item": "bsp_core:illyrium_ingot"},
                "D": {"item": "bsp_core:dimensional_core"}, "E": {"item": "minecraft:ender_chest"}},
        "result": {"item": "bsp_core:rift_chest"}})
    print("rift chest assets written:", len(SPRITES), "textures")


if __name__ == "__main__":
    main()
