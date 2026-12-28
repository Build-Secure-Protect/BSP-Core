#!/usr/bin/env python3
"""Generates the Base Teleporter Guide, the Patchouli book for the Base Teleporter and its blocks (no third-party dependencies).

  python3 tools/gen_teleporter_book.py

Writes the book (data pack and resource pack), its recipe, its item model and its cover. Edit the text here and rerun; never
hand-edit the outputs. The page helpers and the checks are the BSP Field Guide's (tools/gen_guide_book.py). The machine on
the "small machine" page is the Tower of relocation/machine/ExampleMachines.java, which the GameTests build.
"""
import json

from gen_guide_book import ROOT, craft, multiblock, spot, text, write_book
from gen_material_assets import write_png

RES = ROOT / "src/main/resources"
BOOK = RES / "data/bsp_core/patchouli_books/teleporter_guide"
CONTENT = RES / "assets/bsp_core/patchouli_books/teleporter_guide/en_us"

# X = the core's lower half, U its upper half; layers bottom to top, rows back to front
BLOCKS = {"A": "bsp_core:stability_anchor", "I": "bsp_core:relocation_energy_cell", "V": "bsp_core:relocation_plasma_reservoir", "L": "bsp_core:warp_coil",
          "U": "bsp_core:relocation_core[facing=north,half=upper]", "D": "bsp_core:relocation_conduit", "B": "bsp_core:upgrade_bay[facing=north]",
          "E": "bsp_core:relocation_input_port[type=energy]", "P": "bsp_core:relocation_input_port[type=plasma]"}
TOWER = [[" A ", "AXA", " A "], ["PE ", "LUL", "   "], [" V ", "IDI", " V "], ["   ", " B ", "   "]]

CATEGORIES = [
    ("start", "Moving a Base", "From an empty floor to your first jump, step by step.", "bsp_core:relocation_core"),
    ("blocks", "The Blocks", "Every block of the Base Teleporter: what it does and how it is made.", "bsp_core:relocation_energy_cell"),
]


def block(sort, eid, name, item, *pages):
    """One block's entry: what it does, then its recipe."""
    return ("blocks", eid, name, f"bsp_core:{item}", sort, [spot(f"bsp_core:{item}", pages[0], name), *[text(p) for p in pages[1:]], craft(item, title=name)])


ENTRIES = [
    ("start", "first_jump", "Your First Jump", "bsp_core:landing_beacon", 0, [
        text("A Base Teleporter picks up your whole base and sets it down somewhere else: walls, machines, chests and all. These pages take you through one jump, in order.$(br2)Try it with a small base first."),
        text("$(li)Place a $(item)Relocation Core$() inside your base.$(li)Build the machine round it. Sneak and right-click the core with an empty hand to see each step in 3D.$(li)Right-click both $(item)Input Ports$(): one to energy, one to plasma. Run a cable to each.$(br2)$(l:start/teleporter_machine)Building the Machine$() has the details.", "1. The machine"),
        text("$(li)Right-click the core and open $(l)REGION$(). Set the size until your base fits, with Show outline on.$(li)Stand at least four $(item)Teleport Pylons$() at the outline, one or more in each quarter round the core.$(br2)$(l:start/teleporter_region)Region and Pylons$() has the details.", "2. The region"),
        text("$(li)Go to where the base should stand and place a $(item)Landing Beacon$(). The core lands exactly there, so leave room on every side, and below if your base has a cellar.$(li)Back at the core, open $(l)LANDING$() and pick the beacon. Press Check landing.$(br2)$(l:start/teleporter_landing)Where It Lands$() has the details.", "3. The landing"),
        text("$(li)Open $(l)NEEDS$(). It counts your base and shows the energy, plasma and anchors a jump takes. Add parts until every line is met.$(li)Open $(l)STATUS$() and press START.$(li)Stay inside the region to go along.$(br2)Refused? See $(l:start/wont_start)Why Won't It Start?$()", "4. The jump"),
    ]),
    ("start", "teleporter_machine", "Building the Machine", "bsp_core:relocation_core", 1, [
        spot("bsp_core:relocation_core", "The $(item)Relocation Core$() stands two blocks high, with the machine built round it. Right-click it to open its screen. Only its owner, teammates with Machines access on the owner's totem, and admins can use it. A core with no owner goes to the first player who right-clicks it. Anyone can read the countdown on its front."),
        text("$(item)Energy Cells$() hold the energy and $(item)Plasma Reservoirs$() the Wave Plasma a jump burns. $(item)Stability Anchors$() hold the base steady: one for so many blocks. $(item)Warp Coils$() shorten the charge. $(item)Upgrade Bays$() hold upgrade chips. A $(item)Relocation Trigger$() starts a jump from redstone.$(br2)Cells and reservoirs keep what they hold when broken.", "The parts"),
        spot("bsp_core:relocation_input_port", "A $(item)Relocation Input Port$() lets cables fill the machine. Right-click it and choose energy or plasma, then put a cable of that kind on any free side. A machine needs one for each. It fills every joined cell or reservoir evenly, near ones first, and gives nothing back."),
        text("Cells, reservoirs, anchors and bays join when they touch the core, a $(item)Relocation Conduit$() line that reaches it, or a joined part of their own kind, so they bank up. Input ports join like them, and also onto a joined cell or reservoir. Coils and triggers must touch the core. A part joins only cores of the team that placed it. Parts far down a long conduit line count half.", "Joining up"),
        text("$(item)Display Panels$() beside the core make its screen bigger. Parts placed together share one casing, so the machine reads as one unit.$(br2)A $(item)Relocation Frame$() is structure and joins nothing. $(item)Relocation Armour$() shapes itself against the parts beside it: a slope against one, a corner where two meet or on a diagonal. On the ground it is a low skirt; on top of parts, a full ramp. It joins nothing.", "One machine"),
        text("Mirror every part round the core, left to right and front to back, and the charge runs 15% faster. A Stability Anchor on each of the core's four sides cuts the damage from falling pylons by a further quarter. The core's NEEDS view shows which bonuses are on.", "Bonuses"),
        {"type": "patchouli:multiblock", "name": "A small machine", "multiblock": multiblock(TOWER, "bsp_core:relocation_core", BLOCKS),
         "text": "Every part a jump needs, and both bonuses. Fifteen blocks."},
        text("To see it go together step by step, sneak and right-click an unfinished core with an empty hand. With JEI, hold $(l)Shift$() over any block of the machine.", "Step by step"),
    ]),
    ("start", "teleporter_region", "Region and Pylons", "bsp_core:teleport_pylon", 2, [
        text("The core moves a region round itself: a box, a cylinder standing or lying, a sphere, or a hexagonal prism standing or lying. Set its shape, size and offset on the core's REGION view; Show outline draws it in the world.", "The region"),
        text("The core and every joined part must be inside, and the region may not reach into another team's claim, hold another player's totem or leave a zone that blocks teleporting out. Every block but air counts, fluids too.", "What it may hold"),
        spot("bsp_core:teleport_pylon", "$(item)Teleport Pylons$() hold the region together. Stand them within a block of its outer surface: one per 256 blocks of surface, at least four, and one or more in each quarter round the core, seen from above. Stacked pylons count once."),
        text("The core shows pylons standing, pylons needed and how many can fall. If more fall during a charge, the jump cancels and part of the base breaks, as if mined.$(br2)Containers are a quarter as likely to break, and spill. Shock Dampeners and anchors on all four sides make it less.", "Losing pylons"),
        text("A machine or network goes whole or stays whole. Pipes and cables of one storage or logic network, a storage controller with its storages, a Plasma Tank, a multiblock, or a line of turning shafts and belts may not cross the region's edge: START is refused and the core names the place.", "Whole machines"),
    ]),
    ("start", "teleporter_landing", "Where It Lands", "bsp_core:landing_beacon", 3, [
        spot("bsp_core:landing_beacon", "A teammate places a $(item)Landing Beacon$() where the base should go: the core lands exactly where it stood. Right-click it to name it. The core's LANDING view lists your team's beacons, greyed when out of range; pick one and the core checks the landing."),
        text("Every spot must be clear: air, grass, snow, water or lava. Land never visited, and a landing overlapping the region, are refused. So is one touching another team's claim, a zone that blocks teleporting in or a totem placed there, land past the world border, a running steal within 150 blocks or another player's totem within 48.", "The landing"),
        text("With an $(item)Overwrite Upgrade$() blocks in the way are replaced, except totems, decoys, what cannot be broken and anything that keeps items or settings.$(br2)Land claims stay where they are: a landing outside your team's claims leaves the base unclaimed there.", "In the way"),
        text("A core reaches 500 blocks in a straight line; in the Nether each block counts eight. Each $(item)Range Upgrade$() adds 500, up to 5,000.$(br2)A base may land in another world where totems are allowed, for twice the energy and plasma. The beacon goes into the core on the jump; the LANDING view hands it back.", "Range"),
    ]),
    ("start", "teleporter_jump", "Charging and Jumping", "bsp_core:warp_coil", 4, [
        text("Press START on the core's screen, or send redstone into a Trigger. The core takes the energy and plasma at once, then charges: longer for bigger bases, shorter with Warp Coils.$(br2)Everyone sees the countdown on the core's screen and the motes rising off the region; your team also gets a boss bar near the base or the landing.", "Starting"),
        text("CANCEL stops the charge with half the energy and plasma back. A broken beacon, a steal starting nearby, or a trigger losing its signal cancels it too, with no damage. Only falling pylons do damage.$(br2)After a jump the team's cores rest 30 minutes before the next, and so does any core at the landing. Blocks placed in the region during the charge are paid for as it jumps.", "Cancelling"),
        text("Players, animals and mobs in the region go with the base, riders with their mounts and leashed animals with their posts. Item frames, paintings, armour stands, minecarts, boats, parked aircraft, seats and glue always go. Dropped items, experience and arrows stay.$(br2)With an $(item)Allegiance Filter$(), only your team and its pets go; everyone else floats down where the base was.", "Who goes"),
        text("A $(item)Relocation Trigger$() touching the core reads the redstone run into it, its channels lighting with the signal. On the STATUS view pick PULSE (a signal turning on) or LEVEL (at or above a strength), and ANY (one trigger is enough) or ALL (every trigger together). With LEVEL it can also cancel the charge when the signal goes. A trigger starts a charge only while someone who may use the core is online.", "Triggers"),
    ]),
    ("start", "teleporter_upgrades", "Upgrade Chips", "bsp_core:upgrade_bay", 5, [
        spot("bsp_core:upgrade_bay", "An $(item)Upgrade Bay$() has four slots, one for each kind of chip. Right-click with a chip to stand it in its slot; right-click with an empty hand to take the last one out. Only those who may use the core can. A bay holds one chip of each kind, so more chips need more bays."),
        text("$(item)Range Upgrade$(): 500 blocks more range.$(br2)$(item)Overwrite Upgrade$(): the base lands on blocks in the way.$(br2)$(item)Allegiance Filter$(): only your team and its pets go.$(br2)$(item)Shock Dampener$() I, II and III: falling pylons break a quarter, a half or three quarters fewer blocks. The best one fitted counts.", "The chips"),
    ]),
    ("start", "teleporter_recipes", "Teleporter Recipes", "bsp_core:relocation_energy_cell", 7, [
        craft("relocation_core"),
        craft("relocation_energy_cell", title="Energy Cell"),
        craft("relocation_plasma_reservoir", title="Plasma Reservoir"),
        craft("relocation_input_port", body="Steel and bronze from any mod will do."),
        craft("stability_anchor", "warp_coil"),
        craft("relocation_trigger", "upgrade_bay"),
        craft("display_panel", "relocation_conduit"),
        craft("relocation_frame", "relocation_armour"),
        craft("teleport_pylon", "landing_beacon"),
        craft("range_upgrade", "overwrite_upgrade"),
        craft("allegiance_filter", "shock_dampener_1"),
        craft("shock_dampener_2", "shock_dampener_3"),
    ]),
    ("start", "wont_start", "Why Won't It Start?", "minecraft:redstone_torch", 6, [
        text("The core tells you what is wrong: read $(l)STATUS$() after pressing START. $(l)REGION$(), $(l)NEEDS$() and $(l)LANDING$() list their own problems. The next pages say how to put each one right."),
        text("$(li)$(l)FE or plasma short$(): wait for the cables, or add cells or reservoirs if they are full.$(li)$(l)Nothing comes in$(): check that each Input Port is set to the kind of cable on it.$(li)$(l)Anchors short$(): add Stability Anchors.$(li)$(l)A part is not counted$(): it must join the core. Coils and Triggers have to touch it.", "The machine"),
        text("$(li)$(l)More pylons needed$(): add them within a block of the region's edge.$(li)$(l)A quarter has no pylon$(): every quarter round the core needs one.$(li)$(l)Parts outside$(): make the region bigger or move it with the offset.$(li)$(l)Part is not loaded$(): walk nearer to that side.$(li)$(l)Too big$(): make the region smaller.", "The region"),
        text("$(li)$(l)Another team's claim or totem$(): make the region smaller.$(li)$(l)Cut by the edge$(): a machine or network is half in, half out. The core names the place. Take it in whole or leave it out.$(li)$(l)The move could not start$(): a block will not move. The line below names it: take it out first.", "In the base"),
        text("$(li)$(l)No beacon chosen$(): pick one on LANDING.$(li)$(l)Out of range$(): fit a Range Upgrade or land nearer.$(li)$(l)Blocks in the way$(): clear them or fit an Overwrite Upgrade.$(li)$(l)Never visited$(): walk over the whole landing once.$(li)$(l)Overlaps the region$(): put the beacon further off.", "The landing"),
        text("$(li)$(l)Cooling down$(): a team's cores rest after each jump.$(li)$(l)A steal is running nearby$(): wait until it ends.$(li)$(l)Not allowed$(): only the owner, teammates with Machines access and admins can start it.$(li)$(l)Do not work here$(): this server has them switched off.$(li)$(l)Backup could not be saved$(): nothing moved. Tell an admin.", "Waiting"),
    ]),
    block(0, "core", "Relocation Core", "relocation_core", "The heart of the machine, two blocks high. Its five views set up a jump: REGION, NEEDS, LANDING, UPGRADES and STATUS. Its front shows the countdown to everyone, so keep it clear."),
    block(1, "energy_cell", "Energy Cell", "relocation_energy_cell", "Holds the energy for a jump. Joins by touching the core, a conduit line or another joined cell. It takes nothing from a cable: an Input Port fills it. It keeps its energy when broken."),
    block(2, "plasma_reservoir", "Plasma Reservoir", "relocation_plasma_reservoir", "Holds the Wave Plasma for a jump. Joins like an Energy Cell and is filled through an Input Port. It keeps its plasma when broken."),
    ("blocks", "input_port", "Input Port", "bsp_core:relocation_input_port", 3, [
        spot("bsp_core:relocation_input_port", "The way in for energy and plasma. Right-click it to choose which. Joins by touching the core, a conduit line, a joined cell or reservoir, or another port. Put the cable on any free side.", "Input Port"),
        craft("relocation_input_port", body="Steel and bronze from any mod will do.", title="Input Port"),
    ]),
    block(4, "stability_anchor", "Stability Anchor", "stability_anchor", "Holds the base steady: a bigger base needs more. Joins like an Energy Cell. With one on each of the core's four sides, falling pylons do less damage."),
    block(5, "warp_coil", "Warp Coil", "warp_coil", "Shortens the charge. It must touch the core."),
    block(6, "upgrade_bay", "Upgrade Bay", "upgrade_bay", "Holds upgrade chips, one of each kind. Right-click with a chip to put it in, and with an empty hand to take one out. Joins like an Energy Cell."),
    block(7, "relocation_trigger", "Relocation Trigger", "relocation_trigger", "Starts a jump from redstone. It must touch the core; under it works well. Choose on the STATUS view how it reads the signal."),
    block(8, "display_panel", "Display Panel", "display_panel", "Makes the core's screen bigger. Place panels in line with the core's front, touching the core or another panel, up to five wide and three high."),
    block(9, "relocation_conduit", "Relocation Conduit", "relocation_conduit", "Joins parts that do not touch the core. Run a line of them from the core to the part. Parts at the end of a very long line count half."),
    block(10, "relocation_frame", "Relocation Frame", "relocation_frame", "For looks. It joins nothing, so it can go anywhere."),
    block(11, "relocation_armour", "Relocation Armour", "relocation_armour", "For looks. It shapes itself to the parts beside it: a slope, a corner or a block. It joins nothing."),
    block(12, "teleport_pylon", "Teleport Pylon", "teleport_pylon", "Holds the region together. Stand pylons within a block of the region's edge, one or more in each quarter round the core. The core says how many it needs."),
    block(13, "landing_beacon", "Landing Beacon", "landing_beacon", "Marks where the core will stand after the jump. Right-click it to name it. The core keeps the beacon after a jump and hands it back on the LANDING view."),
]

# the cover: the item's 16 x 16 picture, one letter per pixel
COLOURS = {".": (0, 0, 0, 0), "k": (0x16, 0x0B, 0x28, 255), "s": (0x2A, 0x14, 0x50, 255), "c": (0x3A, 0x1A, 0x6A, 255), "h": (0x54, 0x30, 0x9A, 255),
           "t": (0x19, 0xD3, 0xB0, 255), "v": (0x0F, 0x8F, 0x78, 255), "w": (255, 255, 255, 255), "y": (0xFF, 0xD2, 0x3A, 255),
           "p": (0xE8, 0xE2, 0xD0, 255), "q": (0xB9, 0xB1, 0x9C, 255)}
COVER = ["................", "..kkkkkkkkkkkk..", ".kshhhhhhhhhhhk.",
         ".kshccccyycccck.", ".kshcccyyyyccck.", ".kshccyyyyyycck.", ".kshccywyywycck.", ".kshccyyyyyycck.", ".kshccyyvvyycck.",
         ".kshccctcctccck.", ".kshcctcttctcck.", ".kshcttttttttck.",
         ".kspppppppppppk.", ".ksqqqqqqqqqqqk.", "..kkkkkkkkkkkk..", "................"]


def main():
    write_book(BOOK, CONTENT, {
        "name": "Base Teleporter Guide", "landing_text": "Move your whole base in one jump. Start with $(l:start/first_jump)Your First Jump$().",
        "version": 1, "model": "bsp_core:teleporter_guide", "book_texture": "patchouli:textures/gui/book_purple.png", "subtitle": "BSP-Core",
        "creative_tab": "bsp_core:bsp", "show_progress": False, "use_resource_pack": True, "i18n": False},
        ROOT / "docs/TELEPORTER_GUIDE_TEXT.md", "gen_teleporter_book.py", CATEGORIES, ENTRIES)
    assert len(COVER) == 16 and all(len(r) == 16 for r in COVER)
    write_png(RES / "assets/bsp_core/textures/item/teleporter_guide.png", 16, 16, lambda x, y: COLOURS[COVER[y][x]])
    (RES / "assets/bsp_core/models/item/teleporter_guide.json").write_text(json.dumps({"parent": "item/generated", "textures": {"layer0": "bsp_core:item/teleporter_guide"}}, indent=2))
    (RES / "data/bsp_core/recipes/teleporter_guide.json").write_text(json.dumps({
        "type": "minecraft:crafting_shapeless", "conditions": [{"type": "forge:mod_loaded", "modid": "patchouli"}],
        "ingredients": [{"item": "minecraft:book"}, {"item": "bsp_core:relocation_conduit"}],
        "result": {"item": "patchouli:guide_book", "nbt": {"patchouli:book": "bsp_core:teleporter_guide"}}}, indent=2))


if __name__ == "__main__":
    main()
