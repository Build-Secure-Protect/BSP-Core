#!/usr/bin/env python3
"""Generates the Raid Kit Shop's assets for BSP-Core (no third-party dependencies).

  python3 tools/gen_raid_assets.py

The Raid Kit Shop, "Kit Vendor" (owner's pick 2C, 2026-12-09): a two-block steel vending machine in the 9C family (BSP-Core's
steel with turquoise lights). The lower half carries the whole model (elements run from y 0 to 32); the upper half is an empty model.
Every word on it (RAID KIT SHOP, RAID KITS on the side screen, BUY, CANCEL, PACKS) and the kits' icons on the coils are drawn by
RaidShopRenderer with the game font, so no text is ever a blurry baked texture. The front faces north (z 0), as the blockstate
turns it. Run gen_material_assets.py first when the atlas materials change. Never hand-edit the outputs.
"""
import json

from gen_material_assets import ASSETS, mbox


def rot(el, origin, axis, angle):
    el["rotation"] = {"origin": origin, "axis": axis, "angle": angle}
    return el


# where the renderer draws (model pixels, front face at z 0): kept in step with RaidShopRenderer
COIL_X = (2.0, 6.4)        # each coil column's left edge; a coil is 3.2 wide
COIL_Y0, COIL_DY = 13.0, 5.6


def ring(cx, cy, z0, z1, half, t, mat):
    """A square coil turn around the z axis, centred on (cx, cy)."""
    return [mbox([cx - half, cy + half - t, z0], [cx + half, cy + half, z1], mat), mbox([cx - half, cy - half, z0], [cx + half, cy - half + t, z1], mat),
            mbox([cx - half, cy - half + t, z0], [cx - half + t, cy + half - t, z1], mat), mbox([cx + half - t, cy - half + t, z0], [cx + half, cy + half - t, z1], mat)]


def kit_vendor():
    e = []
    # plinth, feet and a vent grille along its front
    e.append(mbox([0, 0.8, 0], [16, 2, 16], "hull2"))
    for x, z in ((0.4, 0.4), (13.6, 0.4), (0.4, 13.6), (13.6, 13.6)):
        e.append(mbox([x, 0, z], [x + 2, 0.8, z + 2], "trim"))
    for i in range(6):
        x = 2.2 + i * 2
        e.append(mbox([x, 1.05, -0.2], [x + 1.2, 1.75, 0], "screen"))
    # the body: a solid lower part, the walls around the window, the side column, the back
    # the lower part is hollow where the pickup bay goes in (x 1..11.2, y 2.4..8.2, back at z 7.6)
    e.append(mbox([0, 2, 1], [1, 8.6, 16], "steel"))
    e.append(mbox([11.2, 2, 1], [16, 8.6, 16], "steel"))
    e.append(mbox([1, 2, 7.6], [11.2, 8.6, 16], "steel"))
    e.append(mbox([1, 2, 1], [11.2, 2.4, 7.6], "steel"))
    e.append(mbox([1, 8.2, 1], [11.2, 8.6, 7.6], "steel"))
    e.append(mbox([0, 8.6, 1], [16, 11.5, 16], "steel"))
    e.append(mbox([0, 11.5, 1], [1, 30, 16], "steel"))
    e.append(mbox([10.5, 11.5, 1], [16, 30, 16], "steel"))
    e.append(mbox([1, 11.5, 15], [10.5, 30, 16], "steel"))
    # the crown: a header sign (RAID KIT SHOP, drawn by the renderer) between two turquoise strips
    e.append(mbox([0, 30, 0], [16, 32, 16], "hull2"))
    e.append(mbox([0.6, 30.35, -0.3], [15.4, 31.65, 0], "screen"))
    e.append(mbox([0.6, 31.65, -0.4], [15.4, 31.9, 0], "turq"))
    e.append(mbox([0.6, 30.1, -0.4], [15.4, 30.35, 0], "turq"))
    # the window: a dark back wall, a floor, a frame, two glare streaks (the glass itself is left open, as glass reads in a cutout model)
    e.append(mbox([1, 12.2, 12.8], [10.5, 29.8, 13], "screen"))
    e.append(mbox([1, 13, 13], [10.5, 29.8, 15], "mid"))
    e.append(mbox([1, 11.5, 1], [10.5, 12.2, 15], "trim"))
    e.append(mbox([0.4, 11.5, 0], [1.2, 30, 1], "hull"))
    e.append(mbox([10.3, 11.5, 0], [11.1, 30, 1], "hull"))
    e.append(mbox([1.2, 29.4, 0], [10.3, 30, 1], "hull"))
    e.append(mbox([1.2, 11.5, 0], [10.3, 12.2, 1], "hull"))
    e.append(rot(mbox([3, 17, 0.6], [3.3, 25, 0.7], "panel"), [3.15, 21, 0.65], "z", 45))
    e.append(rot(mbox([5.2, 18, 0.6], [5.4, 23, 0.7], "panel"), [5.3, 20.5, 0.65], "z", 45))
    # three shelves of two coils each; the renderer stands a kit's icon at the front of each coil
    for row in range(3):
        yb = COIL_Y0 + row * COIL_DY
        e.append(mbox([1, yb, 2.6], [10.5, yb + 0.6, 13], "trim"))
        e.append(mbox([1, yb - 0.3, 2.4], [10.5, yb + 0.1, 2.8], "turq"))   # shelf lip, lit
        for x0 in COIL_X:
            cx, cy = x0 + 1.6, yb + 2.2
            for k in range(3):
                z = 5 + k * 2.4
                e += ring(cx, cy, z, z + 0.5, 1.5, 0.35, "mid")
            e.append(mbox([cx - 0.25, cy - 0.25, 5], [cx + 0.25, cy + 0.25, 12.4], "trim"))   # the coil's spine
    # the side column: the RAID KITS screen with its bezel, a card slot, the keypad
    e.append(mbox([11.1, 12.2, 0], [15.6, 29.8, 1], "hull2"))
    e.append(mbox([11.4, 24.4, -0.2], [15.3, 29.2, 0], "hull"))
    e.append(mbox([11.7, 24.7, -0.3], [15.0, 28.9, -0.2], "screen"))
    e.append(mbox([12.2, 22.6, -0.3], [14.5, 23.1, 0], "amber"))
    e.append(mbox([12.0, 22.3, -0.1], [14.7, 23.4, 0], "hull"))
    for r in range(4):
        for c in range(3):
            x = 11.8 + c * 1.15
            y = 14.2 + r * 1.9
            e.append(mbox([x, y, -0.4], [x + 0.9, y + 1.3, 0], "trim"))
    e.append(mbox([11.6, 13.2, -0.2], [15.0, 13.6, 0], "turq"))
    # the key strip under the window: BUY and CANCEL, labelled by the renderer
    e.append(mbox([0.6, 8.6, 0.2], [15.4, 11.4, 1], "hull2"))
    e.append(mbox([1.2, 8.9, -0.5], [6.2, 11.1, 0.2], "turq"))
    e.append(mbox([6.8, 8.9, -0.5], [14.8, 11.1, 0.2], "red"))
    # the pickup bay: a framed recess with a half-open flap, a pack crate and a duffel inside
    e.append(mbox([1, 2.4, 0], [1.6, 8.2, 1], "hull"))
    e.append(mbox([10.6, 2.4, 0], [11.2, 8.2, 1], "hull"))
    e.append(mbox([1, 2.4, 0], [11.2, 2.9, 1], "trim"))
    e.append(mbox([1, 7.7, 0], [11.2, 8.2, 1], "hull"))
    e.append(mbox([1.6, 2.9, 7.4], [10.6, 7.7, 7.6], "screen"))      # the bay's dark back
    e.append(mbox([1.6, 2.9, 1], [10.6, 3.1, 7.4], "trim"))         # its floor
    e.append(mbox([1.6, 7.5, 1], [10.6, 7.7, 7.4], "hull"))         # its ceiling
    e.append(rot(mbox([1.8, 7.2, -0.4], [10.4, 7.6, 2.6], "steel"), [6.1, 7.6, -0.4], "x", 22.5))   # the flap, swung half open
    e.append(rot(mbox([1.8, 7.0, -0.45], [10.4, 7.2, -0.2], "turq"), [6.1, 7.6, -0.4], "x", 22.5))  # its lit edge
    e.append(mbox([2.4, 3.1, 2.6], [6.4, 6.3, 6.2], "steel"))       # the pack crate
    e.append(mbox([2.4, 4.4, 2.5], [6.4, 4.8, 6.3], "trim"))
    e.append(mbox([4.0, 5.0, 2.4], [4.8, 5.8, 2.6], "amber"))       # its latch
    e.append(mbox([7.0, 3.1, 3.2], [10.2, 5.4, 6.6], "mid"))        # a duffel
    e.append(mbox([8.3, 5.4, 4.4], [8.9, 6.2, 5.4], "trim"))        # its handle
    e.append(mbox([7.0, 3.9, 3.1], [10.2, 4.2, 6.7], "trim"))       # its strap
    # the PACKS plate (labelled by the renderer) and three tier lamps beside the bay, on a panel flush with the front
    e.append(mbox([11.2, 2.2, 0], [15.8, 8.6, 1], "hull2"))
    e.append(mbox([11.6, 5.2, -0.2], [15.2, 7.9, 0.2], "hull"))
    e.append(mbox([11.8, 5.4, -0.3], [15.0, 7.7, -0.2], "screen"))
    for i in range(3):
        x = 12.0 + i * 1.1
        e.append(mbox([x, 3.4, -0.3], [x + 0.8, 4.2, 0], "amber"))
    e.append(mbox([11.6, 2.6, -0.1], [15.2, 2.9, 0], "trim"))
    return e


def model(elements, gui_scale=None):
    m = {"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "ambientocclusion": False,
         "textures": {"atlas": "bsp_core:block/machine_atlas", "particle": "bsp_core:block/machine_atlas"}, "elements": elements}
    if gui_scale:
        m["display"] = {"gui": {"rotation": [30, 225, 0], "translation": [0, -4, 0], "scale": [gui_scale] * 3},
                        "ground": {"scale": [0.25, 0.25, 0.25]}, "fixed": {"scale": [0.5, 0.5, 0.5]},
                        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.2, 0.2, 0.2]},
                        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, -1, 0], "scale": [0.25, 0.25, 0.25]}}
    return m


def blockstate(name):
    variants = {}
    for half in ("lower", "upper"):
        for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
            v = {"model": f"bsp_core:block/{name}" + ("" if half == "lower" else "_upper")}
            if y:
                v["y"] = y
            variants[f"facing={facing},half={half}"] = v
    return {"variants": variants}


if __name__ == "__main__":
    (ASSETS / "models/block/raid_kit_shop.json").write_text(json.dumps(model(kit_vendor()), indent=1))
    (ASSETS / "models/block/raid_kit_shop_upper.json").write_text(json.dumps(model([]), indent=1))
    (ASSETS / "models/item/raid_kit_shop.json").write_text(json.dumps(model(kit_vendor(), 0.3), indent=1))
    (ASSETS / "blockstates/raid_kit_shop.json").write_text(json.dumps(blockstate("raid_kit_shop"), indent=2))
    print(f"raid kit shop assets written ({len(kit_vendor())} elements)")
