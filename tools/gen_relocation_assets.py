#!/usr/bin/env python3
"""Generates the Base Teleporter's assets for BSP-Core (RL-6; no third-party dependencies).

  python3 tools/gen_relocation_assets.py

Writes: textures, block and item models, blockstates, loot tables and tags for the parts (Relocation Core, Energy Cell,
Plasma Reservoir, Stability Anchor, Warp Coil, Trigger, Upgrade Bay, Display Panel, Conduit, Frame) and the item sprites of the
six upgrade chips. These are working looks in the approved colours (RL-0, tools/preview/relocation_round1c.html and
relocation_round2.html); the final models, the shared casing that joins neighbours and the renderers are RL-13.
Recipes (RL-13a, the owner's approved table; the Relocation Armour's with its block, RL-13c). Never hand-edit the outputs.
"""
import json

from gen_factory_assets import loot
from gen_material_assets import ASSETS, CLEAR, hexc, hsh, write_png
from gen_projector_assets import DATA, write

HULL, HULL2, PLATE, TRIM, DARK, TQ, VIO, RED, ORANGE, ION, GOLD, STEEL, COPPER, RS = (
    "#2A2F3A", "#353B48", "#444C5C", "#9AA0AC", "#0C0E12", "#19D3B0", "#B58CFF", "#FF3B2F", "#F9801D", "#4FB8FF", "#FFD23A", "#7A8394", "#C87A3C", "#FF2A1A")


def shade(colour, x, y, seed=0):
    """A panel colour with a top-to-bottom gradient and a little grain."""
    r, g, b, a = hexc(colour)
    k = 1.12 - y * 0.018 + (hsh(x, y, seed) - 0.5) * 0.08
    return (max(0, min(255, int(r * k))), max(0, min(255, int(g * k))), max(0, min(255, int(b * k))), a)


def casing(x, y, seed=0):
    """The shared skin: corner posts, a plinth with the turquoise line at the foot, a cornice at the top, a panel between."""
    if x in (0, 15) or y in (0, 15):
        return shade(HULL2, x, y, seed) if (x + y) % 2 else shade(HULL, x, y, seed)
    if y == 13:
        return hexc(TQ)
    if y >= 14 or y <= 1:
        return shade(HULL, x, y, seed)
    if x in (1, 14):
        return shade(HULL2, x, y, seed)
    if (x, y) in ((2, 2), (13, 2), (2, 12), (13, 12)):
        return hexc(TRIM)
    return shade(PLATE, x, y, seed)


def window(inner):
    """The casing with a window from (4,3) to (11,11) showing {inner}."""
    def px(x, y):
        if 4 <= x <= 11 and 3 <= y <= 11:
            if x in (4, 11) or y in (3, 11):
                return hexc(STEEL)
            return inner(x, y)
        return casing(x, y)
    return px


def energy(x, y):
    d = abs(x - 7.5) + abs(y - 7)
    return hexc("#FFD09A") if d < 1.6 else hexc(RED) if d < 3.2 else hexc(ORANGE) if (x + y) % 3 == 0 else hexc("#5A0A06")


def plasma(x, y):
    v = hsh(x, y, 9)
    return hexc("#D8F1FF") if v > 0.85 else hexc(ION) if v > 0.4 else hexc("#124F9C")


def void(x, y):
    d = ((x - 7.5) ** 2 + (y - 7) ** 2) ** 0.5
    return hexc("#E8C8FF") if d < 1.2 else hexc(VIO) if d < 2.4 else hexc("#3A1A6A") if d < 3.6 else hexc("#0A0414")


def hexes(x, y):
    """The reservoir side: raised hexagons round a column of glass portholes onto the plasma (RL-0 round 1c)."""
    if 6 <= x <= 9 and 2 <= y <= 12:
        return plasma(x, y) if (y % 3) else hexc(STEEL)
    if x in (0, 15) or y in (0, 15) or y >= 13 or y <= 1:
        return casing(x, y)
    cx = (x + (2 if (y // 3) % 2 else 0)) % 4
    return hexc(TRIM) if cx == 1 and y % 3 == 1 else shade(PLATE if cx else HULL2, x, y, 3)


def port(x, y):
    """The input port's particles: a bolted square flange round a dark socket, the glass chamber's bright bars above and below."""
    if 4 <= x <= 11 and 4 <= y <= 11:
        if (x, y) in ((4, 4), (11, 4), (4, 11), (11, 11)):
            return hexc(TRIM)
        return hexc(DARK) if 6 <= x <= 9 and 6 <= y <= 9 else shade(HULL2, x, y, 13)
    if x in (6, 9) and (y in (2, 3, 12)):
        return hexc(COPPER)
    return casing(x, y, 13)


def anchor(x, y):
    if 2 <= x <= 13 and 6 <= y <= 8:
        return hexc(TQ) if x % 3 == 0 else shade("#C4C9D2", x, y, 5)
    if x in (7, 8) and 2 <= y <= 12:
        return hexc(COPPER) if y in (2, 12) else hexc(TRIM)
    return casing(x, y, 5)


def coil(x, y):
    if 3 <= x <= 12 and 2 <= y <= 12 and y % 2 == 0:
        return hexc(COPPER) if x % 3 == 0 else hexc(VIO)
    if 6 <= x <= 9 and 2 <= y <= 12:
        return hexc("#E8E2D0")
    return casing(x, y, 6)


def trigger(x, y):
    if x in (7, 8) and 2 <= y <= 12:
        return hexc(RS)
    if y in (5, 9) and 4 <= x <= 11:
        return hexc(RS)
    if 6 <= x <= 9 and y >= 14:
        return hexc(DARK)
    return casing(x, y, 7)


def bay_top(x, y):
    """The bay's slant: four slots, two by two, each a dark hole with steel lips."""
    for sx, sy in ((3, 3), (9, 3), (3, 9), (9, 9)):
        if sx <= x <= sx + 3 and sy <= y <= sy + 3:
            return hexc(STEEL) if y in (sy, sy + 3) else hexc(DARK)
    return shade(PLATE, x, y, 8)


def bay_back(x, y):
    if 1 <= x <= 14 and y in (3, 6, 9, 12):
        return hexc(TQ)
    return casing(x, y, 9)


def display(x, y):
    if 1 <= x <= 14 and 1 <= y <= 14:
        return hexc("#06080B") if (x + y) % 7 else hexc("#10151C")
    return shade(HULL, x, y, 10)


def conduit(x, y):
    """A duct face: a square port with a bolted collar and the turquoise stripe across."""
    if 4 <= x <= 11 and 4 <= y <= 11:
        if x in (4, 11) or y in (4, 11):
            return hexc(PLATE)
        return hexc(TQ) if y == 7 else shade(HULL2, x, y, 11)
    if (x, y) in ((3, 3), (12, 3), (3, 12), (12, 12)):
        return hexc(TRIM)
    return shade(HULL, x, y, 11)


def frame(x, y):
    if x <= 1 or x >= 14 or y <= 1 or y >= 14 or abs(x - y) <= 0 or abs(x + y - 15) <= 0:
        return shade("#5D6474", x, y, 12)
    return CLEAR


def pylon(x, y):
    """The Teleport Pylon's working look: a tapering needle with gold bands and turquoise light lines on a stone foot."""
    w = max(1, 4 - y // 4)
    if y >= 13:
        return shade("#6E6E6E", x, y, 13)
    if abs(x - 7.5) <= w:
        if y % 4 == 1:
            return hexc(GOLD)
        return hexc(TQ) if x in (7, 8) else shade(HULL, x, y, 13)
    return CLEAR


def pad_top(x, y):
    """The Landing Beacon's pad from above: a gold ring, four arrows to the centre, rim lights, the emitter in the middle."""
    d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
    if d >= 7.6:
        return shade(HULL2, x, y, 14)
    if d >= 6.8:
        return hexc(TQ) if (x + y) % 3 == 0 else shade(HULL, x, y, 14)
    if 5.0 <= d < 5.8:
        return hexc(GOLD)
    if d < 1.5:
        return hexc("#B8FFF0")
    if (x in (7, 8) and (y in (2, 3) or y in (12, 13))) or (y in (7, 8) and (x in (2, 3) or x in (12, 13))):
        return hexc(TQ)
    return shade(PLATE, x, y, 14)


def chip(colour, glyph):
    """The bay's glass chip as an item (RL-0 round 2): sea-green glass, teal traces, a gold edge, the family's symbol on the die."""
    def px(x, y):
        if 4 <= x <= 11 and y >= 13:
            return hexc("#B8860B") if y == 14 and x % 2 == 1 else hexc(GOLD)
        if 6 <= x <= 10 and 5 <= y <= 9:
            return hexc(colour) if (x - 6, y - 5) in glyph else hexc("#0C1418")
        if 4 <= x <= 11 and 1 <= y <= 12:
            if y == 1 or x == 4:
                return (180, 255, 240, 140)
            if (y, x) in ((3, 5), (3, 6), (3, 7), (4, 8), (4, 9), (4, 10), (9, 5), (10, 9), (10, 10)) or (x == 7 and y in (3, 4)):
                return hexc("#5FF5D6")
            return (20, 60, 70, 210)
        if x in (3, 12) and 1 <= y <= 12:
            return (95, 245, 214, 70)
        return CLEAR
    return px


GLYPHS = {
    "range_upgrade": (TQ, {(i, 2) for i in range(5)} | {(3, 1), (3, 3), (0, 1), (0, 3)}),
    "overwrite_upgrade": ("#FF6B5C", {(i, i) for i in range(5)} | {(4 - i, i) for i in range(5)}),
    "allegiance_filter": (GOLD, {(1, 0), (2, 0), (3, 0)} | {(i, j) for i in range(5) for j in (1, 2)} | {(1, 3), (2, 3), (3, 3), (2, 4)}),
}
for n in (1, 2, 3):
    GLYPHS[f"shock_dampener_{n}"] = (ION, {(i * 2, j) for i in range(n) for j in (1, 2, 3)} | {(i, 4) for i in range(5)})


def cube(name, tex, render=None, top=None, bottom=None):
    if top or bottom:
        m = {"parent": "minecraft:block/cube_bottom_top", "textures": {"side": tex, "top": top or tex, "bottom": bottom or tex}}
    else:
        m = {"parent": "minecraft:block/cube_all", "textures": {"all": tex}}
    if render:
        m["render_type"] = render
    write(ASSETS / f"models/block/{name}.json", m)


def simple(name, tex=None, render=None, top=None):
    cube(name, f"bsp_core:block/{tex or name}", render, f"bsp_core:block/{top}" if top else None)
    write(ASSETS / f"models/item/{name}.json", {"parent": f"bsp_core:block/{name}"})
    write(ASSETS / f"blockstates/{name}.json", {"variants": {"": {"model": f"bsp_core:block/{name}"}}})
    loot(name)


def g(v, a=255):
    v = max(0, min(255, int(v)))
    return (v, v, v, a)


def panel(x, y):
    """The baked models' panel (RL-13b1, tinted per part): light at the top fading down, a bevel round the edge, a seam and rivets."""
    v = 236 - y * 3.2 + (hsh(x, y, 11) - 0.5) * 14
    if x == 0 or y == 0:
        v += 18
    elif x == 15 or y == 15:
        v -= 46
    elif y == 8:
        v -= 28
    elif y == 9:
        v += 10
    if (x, y) in ((2, 2), (13, 2), (2, 13), (13, 13)):
        v = 255
    elif (x, y) in ((3, 3), (14, 3), (3, 14), (14, 14)):
        v -= 50
    return g(v)


def brushed(x, y):
    """Brushed metal for small parts (tinted to steel, iron, copper, gold): streaks along the grain and a soft highlight band."""
    v = 210 + (hsh(0, y, 7) - 0.5) * 40 + (hsh(x // 4, y, 9) - 0.5) * 16 + (24 if 5 <= y <= 7 else 0) - (20 if y >= 14 else 0)
    return g(v)


def glass(x, y):
    """Glass (drawn see-through): faint with two bright diagonal streaks and a lighter rim."""
    if x in (0, 15) or y in (0, 15):
        return g(250, 210)
    if (x + y) in (9, 10, 19):
        return g(255, 190)
    return g(225, 110)


def glow(x, y):
    """A glowing part (tinted, full bright): white in the middle, a little dimmer at the edge."""
    d = max(abs(x - 7.5), abs(y - 7.5))
    return g(255 - max(0, d - 4) * 9)


def main():
    (ASSETS / "textures/block/relocation").mkdir(parents=True, exist_ok=True)
    for name, fn in {"panel": panel, "brushed": brushed, "glass": glass, "glow": glow}.items():
        write_png(ASSETS / f"textures/block/relocation/{name}.png", 16, 16, fn)
    tex = {"relocation_casing": casing, "relocation_energy_cell": window(energy), "relocation_plasma_reservoir": hexes, "relocation_input_port": port,
           "stability_anchor": anchor, "warp_coil": coil, "relocation_trigger": trigger, "upgrade_bay_top": bay_top,
           "upgrade_bay_back": bay_back, "display_panel": display, "relocation_conduit": conduit,
           "relocation_frame": frame, "teleport_pylon": pylon, "landing_beacon_top": pad_top, "relocation_core_lower": window(lambda x, y: hexc(GOLD) if (x + y) % 4 == 0 else shade(STEEL, x, y, 2)),
           "relocation_core_upper": window(void)}
    for name, fn in tex.items():
        write_png(ASSETS / f"textures/block/{name}.png", 16, 16, fn)
    simple("relocation_energy_cell", top="relocation_casing")
    simple("relocation_plasma_reservoir", render="minecraft:cutout", top="relocation_casing")
    simple("relocation_input_port", top="relocation_casing")
    simple("stability_anchor", top="relocation_casing")
    simple("warp_coil", top="relocation_casing")
    simple("relocation_trigger", top="relocation_casing")
    simple("display_panel")
    simple("relocation_conduit")
    simple("relocation_frame", render="minecraft:cutout")
    simple("teleport_pylon", render="minecraft:cutout")
    # the Upgrade Bay: a wedge, half height at the front to nearly full at the back, four slots in the slant (RL-0: B's slope, C's back)
    bay = {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
           "textures": {"top": "bsp_core:block/upgrade_bay_top", "back": "bsp_core:block/upgrade_bay_back",
                        "casing": "bsp_core:block/relocation_casing", "particle": "bsp_core:block/relocation_casing"},
           "elements": [  # four steps from half height at the front to nearly full at the back; the slot plate runs over their tops
               {"from": [0, 0, 0], "to": [16, 8, 16], "faces": dict({d: {"texture": "#casing"} for d in ("north", "east", "south", "west", "down")}, up={"uv": [0, 0, 16, 4], "texture": "#top"})},
               {"from": [0, 8, 4], "to": [16, 10, 16], "faces": dict({d: {"texture": "#casing"} for d in ("north", "east", "west")}, up={"uv": [0, 4, 16, 8], "texture": "#top"})},
               {"from": [0, 10, 8], "to": [16, 12, 16], "faces": dict({d: {"texture": "#casing"} for d in ("north", "east", "west")}, up={"uv": [0, 8, 16, 12], "texture": "#top"})},
               {"from": [0, 12, 12], "to": [16, 15, 16], "faces": dict({d: {"texture": "#casing"} for d in ("north", "east", "west")}, up={"uv": [0, 12, 16, 16], "texture": "#top"})},
               {"from": [0, 0, 15.9], "to": [16, 15, 16], "faces": {"south": {"texture": "#back"}}}]}
    write(ASSETS / "models/block/upgrade_bay.json", bay)
    write(ASSETS / "models/item/upgrade_bay.json", {"parent": "bsp_core:block/upgrade_bay"})
    write(ASSETS / "blockstates/upgrade_bay.json", {"variants": {f"facing={f}": dict({"model": "bsp_core:block/upgrade_bay"}, **({"y": r} if r else {}))
                                                                 for f, r in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
    loot("upgrade_bay")
    # the core: two blocks high, facing; the lower half shows the geared rings, the upper the void heart behind glass
    for half in ("lower", "upper"):
        write(ASSETS / f"models/block/relocation_core_{half}.json", {"parent": "minecraft:block/orientable",
              "textures": {"front": f"bsp_core:block/relocation_core_{half}", "side": f"bsp_core:block/relocation_core_{half}", "top": "bsp_core:block/relocation_casing"}})
    write(ASSETS / "blockstates/relocation_core.json", {"variants": {f"facing={f},half={h}": {"model": f"bsp_core:block/relocation_core_{h}", **({"y": r} if r else {})}
                                                                    for f, r in (("north", 0), ("east", 90), ("south", 180), ("west", 270)) for h in ("lower", "upper")}})
    write(ASSETS / "models/item/relocation_core.json", {"parent": "bsp_core:block/relocation_core_upper"})
    # only the lower half drops the core
    (DATA / "bsp_core/loot_tables/blocks/relocation_core.json").write_text(json.dumps({"type": "minecraft:block", "pools": [{
        "rolls": 1, "entries": [{"type": "minecraft:item", "name": "bsp_core:relocation_core"}],
        "conditions": [{"condition": "minecraft:survives_explosion"},
                       {"condition": "minecraft:block_state_property", "block": "bsp_core:relocation_core", "properties": {"half": "lower"}}]}]}, indent=2))
    # the Landing Beacon: a low round-cornered pad (RL-0 Landing Pad); its hologram is the renderer's (RL-13)
    pad = {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
           "textures": {"top": "bsp_core:block/landing_beacon_top", "side": "bsp_core:block/relocation_casing", "particle": "bsp_core:block/relocation_casing"},
           "elements": [{"from": [0, 0, 0], "to": [16, 2, 16], "faces": dict({d: {"uv": [0, 13, 16, 15], "texture": "#side"} for d in ("north", "east", "south", "west")},
                                                                         up={"texture": "#top"}, down={"texture": "#side"})},
                        {"from": [6.5, 2, 6.5], "to": [9.5, 3, 9.5], "faces": {d: {"texture": "#top", "uv": [6.5, 6.5, 9.5, 9.5]} for d in ("north", "east", "south", "west", "up")}}]}
    write(ASSETS / "models/block/landing_beacon.json", pad)
    write(ASSETS / "models/item/landing_beacon.json", {"parent": "bsp_core:block/landing_beacon"})
    write(ASSETS / "blockstates/landing_beacon.json", {"variants": {"": {"model": "bsp_core:block/landing_beacon"}}})
    loot("landing_beacon")
    # the Relocation Armour: drawn in code (RL-13c); this cube gives its particles and stands in until the code model loads
    simple("relocation_armour", tex="relocation_casing")
    for name, (colour, glyph) in GLYPHS.items():
        write_png(ASSETS / f"textures/item/{name}.png", 16, 16, chip(colour, glyph))
        write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"bsp_core:item/{name}"}})
    blocks = ["relocation_core", "relocation_energy_cell", "relocation_plasma_reservoir", "stability_anchor", "warp_coil", "relocation_trigger",
              "upgrade_bay", "display_panel", "relocation_conduit", "relocation_frame", "relocation_armour", "teleport_pylon", "landing_beacon", "relocation_input_port"]
    for tag in ("mineable/pickaxe", "needs_iron_tool"):
        path = DATA / f"minecraft/tags/blocks/{tag}.json"
        data = json.loads(path.read_text())
        for b in blocks:
            if f"bsp_core:{b}" not in data["values"]:
                data["values"].append(f"bsp_core:{b}")
        path.write_text(json.dumps(data, indent=2) + "\n")
    recipes()
    print("relocation assets written")


KEY = {"T": "bsp_core:tetrium_plate", "M": "bsp_core:charged_magnatite_ingot", "P": "bsp_core:illyrium_processor", "H": "bsp_core:machine_chassis",
       "C": "bsp_core:reinforced_casing", "Z": "bsp_core:magnet_core", "K": "bsp_core:teleport_core", "D": "bsp_core:dimensional_core",
       "X": "bsp_core:charged_resonance_crystal", "W": "bsp_core:copper_tetrium_coil", "G": "bsp_core:illyrium_glass",
       "S": "bsp_core:circuit_substrate", "B": "bsp_core:slag_brick"}

# name: (pattern, extra key letters, count): the owner's approved table (2026-12-19, brief "RL-13 recipe draft")
SHAPED = {
    "relocation_core": (["MKM", "PHP", "CZC"], {}, 1),
    "relocation_energy_cell": (["TRT", "WHW", "TRT"], {"R": "minecraft:redstone_block"}, 1),
    "relocation_plasma_reservoir": (["TGT", "GAG", "TGT"], {"A": "bsp_core:tank_casing"}, 1),
    "stability_anchor": (["TZT", "MHM", "OOO"], {"O": "minecraft:obsidian"}, 1),
    "warp_coil": (["WXW", "EHE", "WXW"], {"E": "minecraft:ender_pearl"}, 1),
    "relocation_trigger": (["TRT", "RQR", "TCT"], {"R": "minecraft:redstone", "Q": "bsp_core:basic_control_circuit", "C": "minecraft:comparator"}, 1),
    "upgrade_bay": (["GGG", "PHP", "TST"], {}, 1),
    "display_panel": (["TGT", "GQG", "TGT"], {"Q": "bsp_core:basic_control_circuit"}, 4),
    "relocation_conduit": (["TTT", "WRW", "TTT"], {"R": "minecraft:redstone"}, 8),
    "relocation_frame": (["TIT", "I I", "TIT"], {"I": "minecraft:iron_bars"}, 8),
    "teleport_pylon": ([" E ", "TXT", "TMT"], {"E": "minecraft:end_rod", "X": "bsp_core:resonance_crystal", "M": "bsp_core:magnatite_ingot"}, 2),
    "landing_beacon": (["GYG", "TDT", "TTT"], {"Y": "minecraft:ender_eye"}, 1),
    "relocation_armour": (["T  ", "BT ", "BBT"], {}, 8),
}

# The input port (owner, 2026-12-24): Tetrium is the only BSP-Core part, the rest metals from other mods. Where no mod brings steel and
# bronze, iron and copper stand in, so a machine can always be filled.
PORT_PATTERN = ["SBS", "BTB", "SBS"]
PORT_METALS = [("forge:ingots/steel", "forge:ingots/bronze"), ("forge:ingots/iron", "forge:ingots/copper")]

CHIP_BASE = ["bsp_core:illyrium_glass", "bsp_core:circuit_substrate", "bsp_core:illyrium_processor"]
SHAPELESS = {
    "range_upgrade": CHIP_BASE + ["minecraft:ender_eye", "bsp_core:charged_resonance_crystal"],
    "overwrite_upgrade": CHIP_BASE + ["bsp_core:blast_charge", "minecraft:diamond"],
    "allegiance_filter": CHIP_BASE + ["#minecraft:banners", "minecraft:lead"],
    "shock_dampener_1": CHIP_BASE + ["minecraft:slime_block"],
    "shock_dampener_2": ["bsp_core:shock_dampener_1", "bsp_core:magnet_core", "bsp_core:charged_magnatite_ingot", "bsp_core:charged_magnatite_ingot"],
    "shock_dampener_3": ["bsp_core:shock_dampener_2", "bsp_core:dimensional_core", "bsp_core:reinforced_casing", "bsp_core:reinforced_casing"],
}


def ingredient(ref):
    return {"tag": ref[1:]} if ref.startswith("#") else {"item": ref}


def recipes():
    for name, (pattern, extra, count) in SHAPED.items():
        letters = {c for row in pattern for c in row if c != " "}
        key = {c: ingredient(extra.get(c, KEY.get(c))) for c in sorted(letters)}
        result = {"item": f"bsp_core:{name}"}
        if count > 1:
            result["count"] = count
        write(DATA / f"bsp_core/recipes/{name}.json", {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": pattern, "key": key, "result": result})
    for name, items in SHAPELESS.items():
        write(DATA / f"bsp_core/recipes/{name}.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
                                                        "ingredients": [ingredient(i) for i in items], "result": {"item": f"bsp_core:{name}"}})
    ways = []
    for steel, bronze in PORT_METALS:
        conditions = [] if steel == PORT_METALS[-1][0] else [{"type": "forge:not", "value": {"type": "forge:tag_empty", "tag": t}} for t in (steel, bronze)]
        ways.append({"conditions": conditions, "recipe": {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": PORT_PATTERN,
                     "key": {"S": {"tag": steel}, "B": {"tag": bronze}, "T": {"item": "bsp_core:tetrium_ingot"}}, "result": {"item": "bsp_core:relocation_input_port"}}})
    write(DATA / "bsp_core/recipes/relocation_input_port.json", {"type": "forge:conditional", "recipes": ways})


if __name__ == "__main__":
    main()
